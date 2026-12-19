# A2UI Restaurant Booking — On-Device Model (`booking-ondevice`)

An Android Jetpack Compose sample replicating Google's A2UI `restaurant_finder` table-booking workflow **100% on-device** using AnySDUI (`1.0.0-alpha06`). No server and no network calls are required to generate the UI.

## Screenshots & Demo Video

<p>
  <img src="../screenshots/booking-ondevice-list.png" width="240" alt="Booking On-Device Restaurant List" />
</p>

- **On-Device Generation Demo (Gemma 4 E2B on Pixel 11 Tensor G6 NPU — Search → Form → Confirmation)**: [booking-ondevice-generation.mp4](../screenshots/booking-ondevice-generation.mp4)

## How it works

1. **Choose an on-device engine**:
   - `gemma-4` (default): Gemma 4 `.litertlm` model via LiteRT-LM (`litertlm-android:0.20.1`) + Google Tensor NPU runtime (`litert-npu-runtime-google-tensor:2.4.1`), attempting `Backend.NPU(applicationInfo.nativeLibraryDir)` -> `GPU` -> `CPU`. Auto-discovers `/data/local/tmp/anysdui-models/gemma-4-E2B-it_Google_Tensor_G6.litertlm`, `/data/local/tmp/booking-ondevice/model.litertlm`, any `*.litertlm` in those folders, or app external files.
   - `gemini-nano`: Gemini Nano via ML Kit GenAI Prompt API (`genai-prompt:1.0.0-beta4`, AICore).
   - `local-demo`: Deterministic local `ScreenSpec` engine exercising the exact same `SemanticSpecFormatFactory` + `SemanticLayoutSynthesizer` + STRICT Compose pipeline (useful on emulators or devices without a local model).
2. **Exact Google A2UI booking flow (100% local)**:
   - **Search (`SEARCH_LIST`)**: Local `OnDeviceRestaurantCatalog.getRestaurants` supplies matches; the on-device model emits a `ScreenSpec` (`kind = "list"`) synthesized into Material 3 `M3ElevatedCard` -> `M3ListItem` cards with **"Book Now"** actions.
   - **Booking Form (`BOOKING_FORM`)**: Tapping **"Book Now"** is intercepted locally via `ActionInterceptor` and asks the on-device model for a `ScreenSpec` (`kind = "form"`) with Party Size, Date, Time, Dietary Requirements, and **"Submit Reservation"**.
   - **Confirmation (`CONFIRMATION`)**: Submitting the form triggers the on-device model to generate a `ScreenSpec` (`kind = "detail"`) confirmation screen with a reservation code (`RES-...`), summary rows, and **"Find Another Restaurant"**.
3. **Live status UI**: Displays a loading indicator with elapsed seconds while generating and `Done in X.X s` on completion (detailed step logs go to `adb logcat -s BookingOnDevice`).

## On-Device & Tensor G6 NPU Optimizations (`semantic_c`)

- **Ultra-compact stage prompts (~75–85 tokens, `OnDeviceBookingPrompts`)**: Replaces the verbose multi-kilobyte ontology prompt with minimal per-stage instructions (`SEARCH_LIST`, `BOOKING_FORM`, `CONFIRMATION`). Keeping `input + output` under 640–1,536 tokens (`MAX_CONTEXT_TOKENS = 1536`, `MAX_OUTPUT_TOKENS = 512`) keeps Gemma 4 inside Tensor G6 NPU's fast `cache_640` / `cache_1024` / `cache_1536` KV-cache buckets instead of crossing into the ~4× slower `decode_cache_4096` bucket.
- **Stage-tight `ScreenSpec` JSON Schemas (`ResponseFormat.json`)**: Each stage supplies a strict, bounded subset of the `ScreenSpec` schema (`additionalProperties: false`, `minItems`/`maxItems`, `maxLength`, `const` discriminators) so constrained decoding produces valid `ScreenSpec` JSON without looping across unused section branches.
- **LiteRT-LM decoding config (`LiteRtBookingEngine`)**:
  - `ThinkingConfig(enableThinking = false)` disables Gemma 4 thought tokens.
  - `RepetitionPenaltyConfig(repetitionPenalty = 1.15f)` prevents constrained whitespace/field loops.
  - `SamplerConfig(topK = 40, topP = 0.95, temperature = 0.2, seed = 0)`.
- **Android Tensor NPU packaging**: `packaging.jniLibs.useLegacyPackaging = true` in `app/build.gradle.kts` extracts `libLiteRtDispatch_GoogleTensor.so` to `applicationInfo.nativeLibraryDir`, and `android:largeHeap="true"` in `AndroidManifest.xml` prevents allocation failures when initializing NPU tensors.
- **Material 3 card synthesis (`OnDeviceBookingJudge`)**: Strips fences/trailing commas, wraps raw JSON in `<a2ui-semantic>...</a2ui-semantic>`, synthesizes STRICT A2UI v1.0 against the Basic catalog (`ComposeFoundationRenderer`), and upgrades `_item_row` rows post-synthesis to `M3ElevatedCard` -> `M3ListItem` (`ComposeMaterial3Renderer`, `urn:anysdui:compose-material3:1.13.0`) for native Material 3 padding.

## Running & Testing

```bash
export ANDROID_HOME=~/Library/Android/sdk

# 1. Run prompt budget, STRICT validation, and renderer-support unit tests
./gradlew -p booking-ondevice :app:testDebugUnitTest

# 2. Build and install on a connected Android device
./gradlew -p booking-ondevice :app:assembleDebug
adb install -r booking-ondevice/app/build/outputs/apk/debug/app-debug.apk

# 3. Push a Gemma 4 LiteRT-LM model (LiteRT-LM engine only; NPU-compiled models require matching SoC)
adb shell mkdir -p /data/local/tmp/anysdui-models
adb push gemma-4-E2B-it_Google_Tensor_G6.litertlm /data/local/tmp/anysdui-models/

# 4. Launch and follow logs
adb shell am start -n dev.fediim.anysdui.sample.booking.ondevice/.MainActivity
adb logcat -s BookingOnDevice
```

| Test | Checks |
|---|---|
| `BookingPromptSizeTest` | Every stage prompt fits comfortably inside on-device context budgets |
| `OnDeviceBookingFlowTest` | Full Search -> Booking Form -> Confirmation `ScreenSpec` flow passes `ValidationMode.STRICT` with zero errors and every emitted component is supported by `ComposeMaterial3Renderer` / `ComposeFoundationRenderer` |
