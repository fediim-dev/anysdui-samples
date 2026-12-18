---
name: anysdui-llm-optimization
description: >-
  Use when optimizing AnySDUI (1.0.0-alpha06+) A2UI UI generation latency, reliability, token
  budget, or Material 3 visual layout for either server LLMs (Gemini / Claude) or on-device models
  (Gemma 4 / LiteRT-LM on Google Tensor NPU, Gemini Nano via AICore). Covers SemanticSpecFormatFactory,
  Gemini thinkingLevel/thinkingBudget and JSON mode, Tensor G6 NPU KV-cache buckets, stage-tight
  ScreenSpec JSON Schemas, repetition penalty, Material 3 catalog synthesis and card padding, and
  diagnosing blank, looping, or invalid A2UI screens.
---

# Optimizing AnySDUI LLM UI Generation (Server & On-Device)

Production-tested playbook for fast, reliable, `ValidationMode.STRICT` A2UI v1.0 generation with `anysdui-agent` (`1.0.0-alpha06+`) on both server models and Android on-device runtimes. Full copy-pasteable Kotlin, Gradle, and JSON Schema snippets live in [`references/patterns-and-schemas.md`](./references/patterns-and-schemas.md).

---

## 1. Choose the Right Generation Pipeline

| Scenario | Recommended Pipeline | Typical Latency | Why |
|---|---|---|---|
| **Server LLM (interactive UI / chat)** | `SemanticSpecFormatFactory` + `gemini-3.5-flash-lite` (JSON mode, minimal thinking) | **~2.1 s** | ~5× fewer output tokens than raw A2UI DirectJson (~14 s); deterministic STRICT synthesis. |
| **On-device Gemma 4 (Tensor G6 NPU)** | `SemanticSpecFormatFactory` + ~75–180 tok stage prompts + stage-tight `ResponseFormat.json` schema + `no-think` + `repetitionPenalty = 1.15f` | **Fast `cache_640` decode** | Avoids Tensor NPU's 1,536-token KV-cache cliff (~4× slowdown) and constrained whitespace loops. |
| **On-device Gemini Nano (AICore)** | `SemanticSpecFormatFactory` + compact stage prompts (or `LexicalComponentSearch` + `ComponentPruningTransformer` for open-ended screens) | **~3–5 s** | Fits tight context/output budgets; avoids truncated `"last block is not closed"` raw JSON. |
| **Custom non-standard layouts requiring raw A2UI** | DirectJson + `ComponentPruningTransformer` + `FunctionPruningTransformer` (6–10 components only) | **~6.5 s** (server) | Cuts prompt size >50% vs full catalog; never feed full 66-component catalogs or 22 KB design guides verbatim. |

---

## 2. Server-Side Optimizations (Gemini / Claude)

1. **Switch from raw A2UI DirectJson to `SemanticSpecFormatFactory`**
   - Have the model emit a single compact `ScreenSpec` JSON object (no prose, no markdown fences).
   - Unwrap accidental code fences and wrap raw `{...}` JSON in `<a2ui-semantic>\n...\n</a2ui-semantic>` before calling `A2uiRequestProcessor.parseResponse(...)`.
   - Keep `BookingSession`-style repair fallback: on `A2uiValidationException`, send `refused.readable.toPromptText(limits)` back for a single retry.
2. **Tune Gemini `generationConfig` + `thinkingConfig`**
   - Default to `gemini-3.5-flash-lite` (faster than `gemini-3.8-flash` for structured UI specs).
   - Always set `responseMimeType = "application/json"`, `temperature = 0.2`, `maxOutputTokens = 1024`.
   - **Critical Gemini version quirk**:
     - `gemini-3.5-flash-lite` / `gemini-3.5-flash`: use `"thinkingLevel": "minimal"` (`"thinkingBudget": 0` returns **HTTP 400**).
     - `gemini-3.8-flash`: use `"thinkingBudget": 0` (`"thinkingLevel": "minimal"` returns **HTTP 400**).
   - See [`references/patterns-and-schemas.md`](./references/patterns-and-schemas.md#1-gemini-generationconfig--thinking-control).
3. **Avoid nested scrolling crashes in chat feeds**
   - Never render a vertical A2UI `List` (`LazyColumn`) inside an outer Compose `LazyColumn` chat feed (throws unbounded-height crash). Synthesize or emit `Column` containers with card rows instead.
4. **Physical device dev loop**
   - Point the Android client at `ws://127.0.0.1:<port>/chat` and run `adb reverse tcp:<port> tcp:<port>` so both USB phones and emulators work without LAN IP drift.

---

## 3. On-Device Optimizations (Gemma 4 LiteRT-LM Tensor NPU & Gemini Nano)

### A. Android Gradle & Manifest Setup for Tensor NPU
1. Use `litertlm-android:0.20.1` + `com.google.ai.edge.litert:litert-npu-runtime-google-tensor:2.4.1` (and `compileSdk = 37`, `compileSdkMinor = 2` for `anysdui-*:1.0.0-alpha06` Android AARs).
2. Set `packaging.jniLibs.useLegacyPackaging = true` in `app/build.gradle.kts` so `libLiteRtDispatch_GoogleTensor.so` is extracted to `applicationInfo.nativeLibraryDir`.
3. Add `android:largeHeap="true"` to `<application>` in `AndroidManifest.xml` to avoid NPU tensor allocation failures.
4. Initialize `Backend.NPU(applicationInfo.nativeLibraryDir)` first, falling back to `Backend.GPU()` -> `Backend.CPU()`.
   - Note: SoC-compiled NPU bundles (e.g. `gemma-4-E2B-it_Google_Tensor_G6.litertlm`) are **NPU-only** — GPU/CPU fallback will fail with `Signature not found: decode` if NPU initialization fails.

### B. Stay Below Tensor G6 NPU's KV-Cache Cliff
- Tensor G6 NPU pre-compiles KV-cache buckets at `640 -> 1024 -> 1536 -> 4096`.
- Crossing `1,536` total tokens triggers `decode_cache_4096`, slowing token generation by **~4×** (e.g. `0.5 s` -> `2.0 s` per 80 chars).
- **Mandatory rules**:
  - Set `EngineConfig(maxNumTokens = 1_536)` and `ConversationConfig(maxOutputToken = 512)`.
  - Write ultra-compact per-stage system prompts (**~75–180 tokens**) listing only the exact `ScreenSpec` sections needed for the current workflow stage. Do **not** inject the full 12-section ontology prompt or multi-kilobyte design guides into on-device prompts.

### C. Prevent Constrained Decoding Loops
The generic 12-branch `SemanticSpecSchema` allows small on-device models to loop whitespace or optional fields until hitting the output cap, yielding truncated invalid JSON. Fix with all three together:
1. **Stage-tight `ScreenSpec` JSON Schemas** passed to `ResponseFormat.json(schema)`:
   - Include only the 2–3 section branches valid for that stage.
   - Set `"additionalProperties": false` on every object.
   - Bound every array (`minItems`/`maxItems`) and string (`maxLength`), and pin fixed fields with `"const"`.
2. **Disable thinking tokens**: `ThinkingConfig(enableThinking = false)` on both `ConversationConfig` and `sendMessageAsync(...)`.
3. **Add repetition penalty**: `RepetitionPenaltyConfig(repetitionPenalty = 1.15f)` on `sendMessageAsync(...)` alongside `SamplerConfig(topK = 40, topP = 0.95, temperature = 0.2, seed = 0)`.

See [`references/patterns-and-schemas.md`](./references/patterns-and-schemas.md#2-litert-lm-tensor-g6-npu-configuration) for the exact code and schema template.

---

## 4. Material 3 Catalog & Layout Synthesis (`1.0.0-alpha06+`)

1. **Keep the Basic catalog primary in `SemanticSpecFormatFactory`**
   - In `1.0.0-alpha06`, `anysdui-compose-basic` was renamed to `anysdui-compose-foundation` (`ComposeFoundationRenderer`), and `anysdui-compose-material3` (`urn:anysdui:compose-material3:1.13.0`) removed the 12 duplicate `M3*` wrappers (`M3Column`, `M3Row`, `M3Card`, `M3Text`, `M3Button`, `M3Box`, `M3Checkbox`, `M3Divider`, `M3Icon`, `M3Slider`, `M3TextField`, `M3VerticalDivider`).
   - **Pitfall**: Passing a Material 3 catalog lacking `Column`/`Row`/`Text`/`Button` as the primary catalog to `SemanticSpecFormatFactory` causes `SemanticCatalogAdapter` to synthesize invisible `M3DropdownMenu` and `M3PlainTooltip` components!
   - **Fix**: Pass `compose-basic-catalog.json` as `SemanticSpecFormatFactory`'s primary catalog so synthesis emits valid `Column`/`Row`/`Text`/`Button`/`TextField`/`DateTimeInput`.
2. **Register both renderers in `SurfaceHost` (`ValidationMode.STRICT`)**
   - Register `ComposeMaterial3Renderer` (`catalog-material3.json`, `urn:anysdui:compose-material3:1.13.0`) **and** `ComposeFoundationRenderer` (`compose-basic-catalog.json`).
   - Ensure `catalog-material3.json` includes the 18 foundation components (with inlined `$defs` from `common_types.json`) and lists all 66 supported `1.13.0` components in `$defs.anyComponent.oneOf`.
3. **Upgrade synthesized rows to Material 3 cards post-synthesis (zero prompt tokens)**
   - After `processor.parseResponse(...)`, rewrite synthesized `_item_row` `Row` components into `@catalogId = "urn:anysdui:compose-material3:1.13.0"` `M3ElevatedCard` wrapping `M3ListItem` (`headlineContent`, `supportingContent`, `trailingContent`), and remove `weight` from `_item_title` / `_item_sub`.
   - This gives native Material 3 16 dp / 12 dp padding, elevation, and typography alignment without adding a single token to the LLM prompt or output.
   - See [`references/patterns-and-schemas.md`](./references/patterns-and-schemas.md#4-post-synthesis-material-3-card-upgrade--renderer-guard-test).

---

## 5. Diagnostic & Verification Checklist

### Common Failure Modes

| Symptom | Root Cause | Fix |
|---|---|---|
| Gemini returns `HTTP 404` | Retired/unavailable model ID (e.g. `gemini-2.5-flash`) | Use `gemini-3.5-flash-lite` or `gemini-3.8-flash`. |
| Gemini returns `HTTP 400` on `thinkingConfig` | `thinkingBudget` sent to `3.5-flash-lite`, or `thinkingLevel` sent to `3.8-flash` | Switch by model family (`thinkingLevel = "minimal"` vs `thinkingBudget = 0`). |
| `LiteRT-LM failed on all backends` (`Failed to allocate tensors` on NPU, `Signature not found: decode` on GPU/CPU) | Missing Tensor NPU dispatch `.so` or heap/context cap exceeded on NPU-only `.litertlm` | Add `litert-npu-runtime-google-tensor:2.4.1`, `useLegacyPackaging = true`, `Backend.NPU(applicationInfo.nativeLibraryDir)`, `largeHeap = true`, `maxNumTokens = 1536`. |
| On-device takes 25–40 s and ends with `Invalid JSON in semantic payload` | Crossed 1,536-token NPU cliff (`decode_cache_4096`) and/or looped under generic 12-branch schema | Trim prompt to ~75–180 tok, use stage-tight JSON Schema (`additionalProperties: false`, `maxLength`), set `RepetitionPenaltyConfig(1.15f)` and `ThinkingConfig(enableThinking = false)`. |
| Screen renders blank or only a header (`UnknownComponent` / `M3DropdownMenu`) | Stale `alpha04` `M3*` names or M3 catalog passed as primary to `SemanticSpecFormatFactory` | Keep Basic catalog primary for synthesis; sync `catalog-material3.json` to `1.13.0`; run `assertAllComponentsSupported` in unit tests. |
| `unparsed — the last block is not closed` on Gemini Nano | Raw A2UI DirectJson exceeded output token cap | Switch to `SemanticSpecFormatFactory` with compact stage prompts. |

### Mandatory Automated Verification
Before shipping any prompt, schema, or catalog change, verify with JVM unit tests:
1. **Prompt size budget**: Assert `systemPrompt.length / 4` stays within target (`< 250` tok for Tensor G6 NPU stage prompts; `< 3,500` tok for Gemini Nano pruned DirectJson).
2. **STRICT `SurfaceHost` replay**: Replay every workflow stage through `SurfaceHost(..., validationMode = ValidationMode.STRICT)` and assert `host.emittedErrors.isEmpty()`.
3. **Renderer support guard**: Assert every emitted component name exists in `ComposeMaterial3Renderer.supportedComponentNames + ComposeFoundationRenderer.supportedComponentNames` so silent `UnknownComponent` regressions fail CI immediately.
