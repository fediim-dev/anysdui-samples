# AnySDUI Best Practices: Authoring Modes, Prompt Optimization, Styling & Deployment

A practical guide for getting fast, reliable, `ValidationMode.STRICT` generative UIs from AnySDUI (`1.0.0-alpha06+`) across both **server LLMs** (Gemini, Claude) and **on-device models** (Gemma 4 on Google Tensor NPU via LiteRT-LM, Gemini Nano via AICore).

---

## 1. Choosing the Right Authoring Mode (`InferenceFormatFactory`)

Raw A2UI JSON (`DirectJsonFormatFactory`) works as a universal wire protocol, but generating flat component ID graphs and full JSON Schemas directly from an LLM consumes large prompt and output token budgets. `anysdui-agent` ships specialized authoring formats that compile deterministically to `ValidationMode.STRICT` A2UI v1.0:

| Authoring Format | Best For | Prompt Size | Output Size | Layout Freedom |
|---|---|---|---|---|
| **`CallSyntaxFormatFactory`** (`<a2ui-call>`) | **Server LLMs building bespoke Material 3 UIs** (`thai-food-semantic`) | Medium (~2.3× smaller than full M3 DirectJson, even with `DesignGuides`) | Compact (~1.3–1.5× smaller than raw A2UI) | **Full** — native `M3*` components, `Modifier` chains, filter chips, tabs, forms, in-place edits |
| **`SemanticSpecFormatFactory`** (`<a2ui-semantic>`) | **On-device models** (`booking-ondevice`) & **high-speed transactional flows** (`booking-server`) | Very small (~9.5× smaller than raw A2UI; ~75–180 tok per stage on-device) | Minimal (~2–5× smaller than raw A2UI) | Structured sections (`header`, `list`, `fields`, `content`, `tabs`, `actions`, `metrics`, `custom`, `archetype`) |
| **`TsxFormatFactory`** (`<a2ui-tsx>`) | Server LLMs accustomed to JSX/TSX with `.d.ts` catalog prompts | Medium | Compact | **Full** (atomic, non-streaming) |
| **`DirectJsonFormatFactory`** | Universal baseline or custom non-standard pipelines (pair with pruning) | Large (full catalog schema) | Verbose | **Full** |

### Rule of Thumb
- **Need bespoke, creative Material 3 screens with interactive filters, rich cards, and `DesignGuides`?** Use **`CallSyntaxFormatFactory`** with a pruned Material 3 catalog (`catalog-material3.json`).
- **Running on-device (Gemma 4 NPU / Gemini Nano) or optimizing a fixed multi-step flow for sub-2 s latency?** Use **`SemanticSpecFormatFactory`** with compact stage prompts (and stage-tight JSON Schemas on-device).

---

## 2. Prompt Optimization (Eliminating Large A2UI System Prompts)

Full component catalogs with complete JSON Schemas can easily exceed **20,000+ prompt tokens** in raw A2UI, slowing down time-to-first-token (TTFT) and crowding out model attention. Use these four techniques to keep prompts fast and focused:

### A. Prune the Catalog to Your Domain (`ComponentPruningTransformer`)
Instead of sending all 66+ components of `catalog-material3.json` on every request, narrow the catalog to the 15–20 components relevant to your experience:

```kotlin
val allowedComponents = listOf(
    "Column", "Row", "Text", "Image", "Video", "Tabs",
    "Slider", "TextField", "ChoicePicker", "DateTimeInput", "Button",
    "M3OutlinedCard", "M3ElevatedCard", "M3ListItem", "M3FilterChip",
    "M3FilledTonalButton", "M3OutlinedButton", "M3TextButton",
    "M3OutlinedTextField", "M3HorizontalDivider",
)

val prunedM3 = ComponentPruningTransformer(allowedComponents).transform(material3Catalog)
```

For open-ended screens with large design systems, pair `LexicalComponentSearch` with `ComponentPruningTransformer` and `FunctionPruningTransformer` to shortlist only the components matching the user's intent.

### B. Register Referenced Schema Documents for `CallSyntax`
When using `CallSyntaxFormatFactory` with Material 3 (or custom design-system catalogs that reference external type files like `anysdui_types.compose-material3.json`), pass those documents in `referencedDocuments` so `CallSyntaxModifierLowering` resolves `ModifierOps` cleanly:

```kotlin
val referencedDocs = protocolReferencedDocuments + (
    "anysdui_types.compose-material3.json" to material3TypesJsonObject
)

CallSyntaxFormatFactory(
    referencedDocuments = referencedDocs,
    designGuides = DesignGuides(builtIn = builtInDesignGuides()),
    platform = AnysduiPlatform.ANDROID,
    options = CallSyntaxOptions(catalogId = "urn:anysdui:compose-material3:1.13.0"),
)
```

### C. Align Few-Shot Examples with Your Active Format
When enabling `DesignGuides`, include **1–2 concise format-matched examples** (`<a2ui-call>...</a2ui-call>` or `<a2ui-semantic>...</a2ui-semantic>`) in your domain instructions so the model anchors on the exact syntax:
- For `CallSyntax`:
  - Named parameters (`surfaceId`, `catalogId`, `modifier`, `tabs`, `value`, `onClick`) go inside `(...)`; child blocks `{ ... }` contain only component calls.
  - `Modifier` chains apply to `M3*` components (`M3OutlinedCard`, `M3ListItem`, `M3FilterChip`, `M3FilledTonalButton`, `M3OutlinedButton`, `M3TextButton`).
  - `Text` uses `variant = "body"` or `variant = "caption"`, with Markdown (`## Heading`, `**bold**`, `- list`) for typographic hierarchy.

### D. Declare Semantic Traits via `OntologyOverlay` (for `SemanticSpec`)
When using `SemanticSpecFormatFactory` with a raw A2UI catalog whose JSON schema omits `anysdui_ontology` metadata, pass an `OntologyOverlay` declaring semantic roles and traits (`media_image`, `media_video`, `media_audio`, `card_container`, `navigation` + `has_children`, `dialog_overlay`, `slider_input`, `choice_input`, `date_input`, `checkbox_input`) so `SemanticLayoutSynthesizer` resolves every section type natively.

---

## 3. Server Model Best Practices (Gemini & Claude)

### Model & Generation Config
- **Prefer fast structured models**: `gemini-3.5-flash-lite` produces rich, `ValidationMode.STRICT` screens in **~1.0–2.7 s** when paired with `CallSyntaxFormatFactory` or `SemanticSpecFormatFactory` (no need to upgrade to heavier, higher-latency models just to get multi-component UIs).
- **Tune `generationConfig`**:
  - `temperature = 0.2` for deterministic schema adherence.
  - `maxOutputTokens`: `1024–4096` for `SemanticSpec`, `4096–8192` for `CallSyntax` (avoids mid-block truncation on multi-card screens).
  - `responseMimeType = "application/json"` for `SemanticSpec` (leave unset for `CallSyntax`, which emits `<a2ui-call>` blocks).
- **Control thinking tokens by model family**:
  ```kotlin
  putJsonObject("thinkingConfig") {
      if (modelId.contains("3.8")) {
          put("thinkingBudget", 0)
      } else {
          put("thinkingLevel", "minimal")
      }
  }
  ```

### Pure Agentic Action Loop & In-Place Editing
- **Forward actions verbatim**: Route UI clicks (`Action.name`, `Action.surfaceId`, and bound `Action.context`) directly back to the LLM instead of mapping clicks through a rigid stage enum. Every LLM-generated control (filter chips, booking triggers, rating submissions, follow-up refinements) then works naturally.
- **Keep client shortcuts strictly for OS intents**: Handle external URL launches (`Intent.ACTION_VIEW` for YouTube/web links) and native device actions (calendar, share) on explicit action names.
- **Support in-place surface updates**: Track active `surfaceId`s in your session. When the user refines an existing screen (e.g., *"Make a maximum of four servings"* or tapping a filter chip) and the model reuses that `surfaceId`, convert `CreateSurface(components = ...)` into `UpdateComponents` (dropping duplicate `CreateSurface`) so `SurfaceHost` updates the live widget in-place under `ValidationMode.STRICT`.
- **Single-turn self-repair**: Catch `A2uiValidationException`, `A2uiParseException`, and text-only replies (no `A2uiPart`), send `refused.readable.toPromptText(limits)` or the parse error back for one repair turn, and fall back gracefully on failure.

---

## 4. On-Device Model Best Practices (Gemma 4 Tensor NPU & Gemini Nano)

On-device inference brings zero network latency and full privacy, but requires strict token-budget discipline (`booking-ondevice`, `edge-ai`):

### A. Gemma 4 via LiteRT-LM on Google Tensor NPU
1. **Dependencies & Packaging**:
   - Use `litertlm-android:0.20.1` + `com.google.ai.edge.litert:litert-npu-runtime-google-tensor:2.4.1`.
   - Set `packaging.jniLibs.useLegacyPackaging = true` in `app/build.gradle.kts` so `libLiteRtDispatch_GoogleTensor.so` extracts to `applicationInfo.nativeLibraryDir`.
   - Add `android:largeHeap="true"` to `<application>` in `AndroidManifest.xml`.
   - Initialize `Backend.NPU(applicationInfo.nativeLibraryDir)` first (with GPU/CPU fallback for non-SoC-specific bundles).
2. **Stay Below the Tensor G6 NPU KV-Cache Cliff (`1,536` tokens)**:
   - Tensor G6 pre-compiles KV-cache buckets at `640 → 1024 → 1536 → 4096`; crossing `1,536` total tokens slows decode by ~4×.
   - Set `EngineConfig(maxNumTokens = 1_536)` and `ConversationConfig(maxOutputToken = 512)`.
   - Keep per-stage system prompts ultra-compact (**~75–180 tokens**) describing only the 2–3 `ScreenSpec` sections needed for the active stage.
3. **Constrained Decoding Without Loops**:
   - Pass a **stage-tight `ScreenSpec` JSON Schema** to `ResponseFormat.json(stageSchemaJson)` with `"additionalProperties": false`, bounded arrays (`minItems`/`maxItems`), bounded strings (`maxLength`), and `"const"` for fixed values.
   - Disable thinking tokens (`ThinkingConfig(enableThinking = false)`) on both `ConversationConfig` and `sendMessageAsync(...)`.
   - Enable repetition penalty (`RepetitionPenaltyConfig(repetitionPenalty = 1.15f)`) alongside `SamplerConfig(topK = 40, topP = 0.95, temperature = 0.2, seed = 0)`.

### B. Gemini Nano via ML Kit GenAI Prompt API (AICore)
- Pair Gemini Nano with `SemanticSpecFormatFactory` and compact stage prompts for ~3–5 s deterministic STRICT screens.
- For open-ended screens, prune catalogs dynamically with `LexicalComponentSearch` + `ComponentPruningTransformer` so the total prompt stays well under ~3,500 tokens.

---

## 5. Styling, Design Guides & Material 3 Composition

### Enable Built-in AnySDUI `DesignGuides`
AnySDUI ships Material 3 Core (`anysdui-design-core`) and platform overlays (`anysdui-design-android`, `ios`, `desktop`, `web`) directly in `anysdui-agent`:

```kotlin
val designGuides = DesignGuides(builtIn = builtInDesignGuides())
```

Pass `designGuides` and `platform = AnysduiPlatform.ANDROID` to `CallSyntaxFormatFactory` or `SemanticSpecFormatFactory` to give the model the 8dp spacing scale, card/dialog/list spacing rules, button emphasis hierarchy, and accessibility guidance. You can also layer custom brand rules with `DesignGuideCombine.LAYER`.

### High-Craft Material 3 Layout Patterns
- **Vertical editorial cards**: Compose showcase items with `M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 8))` containing:
  1. Full-width `Image(fit = "cover", variant = "largeFeature")`
  2. Padded `M3ListItem(headlineContent = { Text("### Title") }, supportingContent = { Text("Description") })`
  3. Full-width pill CTA `M3FilledTonalButton(modifier = Modifier.fillMaxWidth().padding(horizontal = 16, vertical = 12), onClick = event(...))`
- **Interactive filter bars**: Place `M3FilterChip` controls in a `Row` directly beneath the screen header, binding `onClick = event("filter_...", { ... })` so tapping a chip updates the active surface in-place.
- **Un-nested forms**: Wrap `SduiSurface` once in a padded outer `OutlinedCard` (`RoundedCornerShape(20.dp)`, `14–16.dp` inner padding). Keep `M3OutlinedCard` for hero/venue headers and place form inputs (`TextField`, `DateTimeInput`, `ChoicePicker`, `Slider`, custom inputs) directly in the root `Column` for clean edge alignment.
- **Cohesive theme roles**: Configure a complete Material 3 `ColorScheme` (light and/or dark surface containers, `outlineVariant`, `primary`, `primaryContainer`) at the app level so generated components inherit your brand palette automatically without hardcoded colors.
- **Avoid nested vertical scrolling in chat feeds**: Render vertical `Column` containers inside `SduiSurface` when hosting surfaces inside an outer Compose `LazyColumn` chat feed.
- **Maximize content viewport**: Host quick-prompt launchers or debug controls in a collapsible top overlay so generated surfaces fill the screen.

### Custom Components for 60fps Local Interactivity
Register lightweight custom `CatalogRenderer` components alongside `ComposeMaterial3Renderer` and `ComposeFoundationRenderer` in `SurfaceHost` whenever you want specialized controls or coupled reactive widgets with zero LLM round-trips:
- Define a small A2UI v1.0 catalog JSON (`urn:anysdui:<app>:1.0.0`) with `$defs.anyComponent.oneOf`.
- Read bound state with `scope.resolveValue(node.props["..."])` and write interactive changes back with `scope.writeScoped(path, value)`.
- Example: binding a `Slider` (`value = bind("/servings")`) and a custom `ScaledIngredients` component (`servings = bind("/servings")`) to the same data path recomputes ingredient quantities at 60fps locally in Compose.

---

## 6. Images & Native Media (`compose-foundation` + `compose-media`)

AnySDUI enforces deny-by-default origin policies for network images and streaming media:

```kotlin
CompositionLocalProvider(
    LocalImageSourcePolicy provides ImageSourcePolicy(
        allowedOrigins = setOf("https://www.themealdb.com"),
    ),
    LocalMediaSourcePolicy provides ImageSourcePolicy(
        allowedOrigins = setOf("https://media.w3.org"),
    ),
    LocalVideoRenderer provides PlatformVideoRenderer,
    LocalAudioPlayerRenderer provides PlatformAudioPlayerRenderer,
) {
    SduiSurface(host = host, surfaceId = surfaceId)
}
```

- **Image origins**: Always allowlist every image host in `LocalImageSourcePolicy` and verify that the host serves `HTTP 200` to standard OkHttp clients (`User-Agent: okhttp/4.x`).
- **Inline video & audio**: Add `dev.fediim:anysdui-compose-media:1.0.0-alpha06` to your Android app, provide `PlatformVideoRenderer` / `PlatformAudioPlayerRenderer` and `LocalMediaSourcePolicy`, and pass direct stream URLs (`.mp4` / `.m3u8`) to `Video`. Keep webpage links (such as YouTube search/watch URLs) for `Intent.ACTION_VIEW` button actions.

---

## 7. Verification & Dev-Loop Checklist

1. **Automated `ValidationMode.STRICT` replay**: Replay every generated surface (including in-place `UpdateComponents` turns and benchmark screens) through `SurfaceHost(..., validationMode = ValidationMode.STRICT)` in JVM Compose UI tests (`runComposeUiTest`) and assert `host.emittedErrors.isEmpty()`.
2. **Renderer support guard**: Assert every emitted component name exists in your registered renderers' `supportedComponentNames`.
3. **Token & latency benchmarking**: Measure prompt tokens, output tokens, compile/synthesis time, and live end-to-end latency side-by-side against raw A2UI `DirectJson` (`ThaiBenchmark`).
4. **USB & emulator dev loop**: Point Android clients at `ws://127.0.0.1:<port>/chat` and run `adb reverse tcp:<port> tcp:<port>` so both physical devices and emulators connect reliably without LAN IP configuration.
