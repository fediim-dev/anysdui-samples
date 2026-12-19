# AnySDUI Samples

Standalone sample projects built on the AnySDUI KMP SDK, all on the latest release, `1.0.0-alpha06`. They moved here from `samples/` in anysdui-kmp (#1962).

| Sample | Focus | Description |
|---|---|---|
| [`compose-quickstart`](./compose-quickstart) | Compose Multiplatform (Android + Desktop + Web Wasm) | Multi-catalog registration (`material3`, `basic`, `charts`, `markdown`), offline A2UI v1.0 fixtures, strict validation, and DTCG brand theme swapping. |
| [`brand-chatbot`](./brand-chatbot) | Design system + `anysdui-agent` | Wraps an unannotated Android/KMP design system, hosts an A2UI v1.0 chatbot agent, and renders surfaces in a Compose Android app. Walkthrough: [Design-System Chatbot Tutorial](./docs/tutorials/design-system-chatbot.md). |
| [`sample-designsystem`](./sample-designsystem) | Annotated KMP design system | A Compose Multiplatform design system that uses every AnySDUI annotation, with 19 components (11 of them custom: inputs with two-way bindings, list items, avatars, badges, progress, empty states), shape and string tokens, and KDoc-driven catalog descriptions. Its 12 generated examples pass STRICT validation. |
| [`adk-a2ui-agent`](./adk-a2ui-agent) | Python ADK + A2A | Scripted Google ADK agent emitting A2UI v1.0 parts over A2A 0.3 via `a2ui-agent-sdk`. |
| [`edge-ai`](./edge-ai) | On-device AI (Android) | Gemini Nano or a LiteRT-LM model designs a screen from a sentence; the agent SDK prunes the prompt and checks the answer, and `SduiSurface` renders it. Includes the benchmark harness and its recorded run. |
| [`android-xr`](./android-xr) | Android XR | Surfaces as spatial panels with `anysdui-compose-xr`: `XrSpatialSurface` sized from `anysdui_xr_panel`, and an `XrOrbiter` toolbar. |
| [`swiftui-renderer`](./swiftui-renderer) | SwiftUI (macOS, iOS, visionOS) | A dependency-free A2UI v1.0 renderer in Swift: every basic-catalog component, functions and checks, catalog validation (78 of 78 conformance cases) and a runnable demo app. |
| [`booking-server`](./booking-server) | Server LLM + `anysdui-agent` | Replicates Google's A2UI `restaurant_finder` table-booking workflow (search list, booking form, confirmation) over WebSocket using `SemanticSpecFormatFactory`, `gemini-3.5-flash-lite` (`thinkingLevel = "minimal"`, JSON mode; Claude & scripted fallbacks), and Material 3 `M3ElevatedCard` / `M3ListItem` rendering. |
| [`booking-ondevice`](./booking-ondevice) | On-device AI (Android) | Replicates Google's A2UI `restaurant_finder` table-booking workflow 100% on-device with Gemma 4 E2B on Tensor G6 NPU (LiteRT-LM + stage-tight `ScreenSpec` JSON Schemas, no-thinking, repetition penalty) or Gemini Nano (AICore), rendering STRICT Material 3 `SduiSurface` screens. |
| [`thai-food-semantic`](./thai-food-semantic) | CallSyntax + Streaming + Material 3 + Media3 | Replicates the Firebase After Hours #28 demo (editorial London restaurant cards with `M3FilterChip` filters & booking, Thai recipes tabs, live-scaled servings slider, inline Media3 video via `anysdui-compose-media`, custom `StarRating`, live SSE streaming mode) using `CallSyntaxFormatFactory`, pruned Material 3, and built-in `DesignGuides`. |

## Screenshots

| Sample | Preview |
|---|---|
| [`compose-quickstart`](./compose-quickstart) | <img src="./screenshots/compose-quickstart-form.png" width="180" alt="Compose Quickstart Form" /> <img src="./screenshots/compose-quickstart-analytics.png" width="180" alt="Compose Quickstart Analytics" /> <img src="./screenshots/compose-quickstart-brand-dark.png" width="180" alt="Compose Quickstart Terracotta Dark" /> |
| [`thai-food-semantic`](./thai-food-semantic) | <img src="./screenshots/thai-food-semantic-restaurants.png" width="180" alt="Thai Kitchen London Restaurants" /> <img src="./screenshots/thai-food-semantic-recipe.png" width="180" alt="Thai Kitchen Pad Thai Recipe & StarRating" /> |
| [`booking-server`](./booking-server) | <img src="./screenshots/booking-server-list.png" width="180" alt="Booking Server Restaurant List" /> <img src="./screenshots/booking-server-form.png" width="180" alt="Booking Server Reservation Form" /> |
| [`booking-ondevice`](./booking-ondevice) | <img src="./screenshots/booking-ondevice-list.png" width="180" alt="Booking On-Device Restaurant List" /> |
| [`brand-chatbot`](./brand-chatbot) | <img src="./screenshots/brand-chatbot-2-product.png" width="180" alt="Brand Chatbot Product Card" /> <img src="./screenshots/brand-chatbot-3-order.png" width="180" alt="Brand Chatbot Order" /> |
| [`edge-ai`](./edge-ai) | <img src="./screenshots/edge-ai-generated.png" width="180" alt="Edge AI Generated Screen" /> |
| [`android-xr`](./android-xr) | <img src="./screenshots/android-xr.png" width="180" alt="Android XR 3D Model & Orbiter Panels" /> |
| [`sample-designsystem`](./sample-designsystem) | <img src="./screenshots/sample-designsystem-1.png" width="240" alt="Sample Design System 1" /> <img src="./screenshots/sample-designsystem-2.png" width="240" alt="Sample Design System 2" /> |
| [`swiftui-renderer`](./swiftui-renderer) | <img src="./screenshots/swiftui-renderer.png" width="260" alt="SwiftUI Renderer Demo" /> |

## Demo Videos

Click any preview thumbnail to watch the live Pixel 11 MP4 recording:

| Sample | Preview & Video | Highlights |
|---|---|---|
| [`thai-food-semantic`](./thai-food-semantic) (Full Streaming) | [<img src="./screenshots/thai-food-semantic-restaurants.png" width="160" alt="Thai Kitchen Full Streaming Walkthrough" />](./screenshots/thai-food-semantic-streaming.mp4)<br>[▶ Watch full streaming demo (34s)](./screenshots/thai-food-semantic-streaming.mp4) | Live Gemini SSE → `CallSyntaxParser.parseChunk` streaming across London restaurants, Step-by-Step Pad Thai with live servings scaling, and inline Media3 ExoPlayer video. |
| [`thai-food-semantic`](./thai-food-semantic) (Restaurants & Booking) | [<img src="./screenshots/thai-food-semantic-restaurants.png" width="160" alt="Thai Kitchen Restaurants & Booking" />](./screenshots/thai-food-semantic-restaurants.mp4)<br>[▶ Watch restaurants & booking (29s)](./screenshots/thai-food-semantic-restaurants.mp4) | Streaming London Pad Thai restaurant cards, neighborhood filter chips, and tapping **Reserve** to stream the interactive booking form. |
| [`thai-food-semantic`](./thai-food-semantic) (Recipes & Portion Scaling) | [<img src="./screenshots/thai-food-semantic-recipe.png" width="160" alt="Thai Kitchen Recipes & Live Portion Scaling" />](./screenshots/thai-food-semantic-recipes.mp4)<br>[▶ Watch recipes & slider scaling (29s)](./screenshots/thai-food-semantic-recipes.mp4) | Streaming Thai recipes into Step-by-Step Pad Thai with real-time `Servings (1–8)` slider scaling (`2` → `6` servings) and custom `StarRating`. |
| [`booking-ondevice`](./booking-ondevice) (On-Device Gemma 4 NPU) | [<img src="./screenshots/booking-ondevice-list.png" width="160" alt="Booking On-Device Gemma 4 NPU Generation" />](./screenshots/booking-ondevice-generation.mp4)<br>[▶ Watch on-device Gemma 4 demo (40s)](./screenshots/booking-ondevice-generation.mp4) | 100% on-device Gemma 4 E2B on Pixel 11 Tensor G6 NPU: search (`6.4 s`) → booking form (`8.0 s`) → confirmation (`5.4 s`). |

## Getting the AnySDUI artifacts

The Gradle samples resolve `dev.fediim:anysdui-*:1.0.0-alpha06` from `mavenCentral()` and then `mavenLocal()`. Until the release is visible on Maven Central, publish it locally first, in a clone of anysdui-kmp at the `v1.0.0-alpha06` tag:

```bash
make publish-local
```

## Running

Every Gradle sample is a standalone build. Run it from this repository's root with `-p`, and export `ANDROID_HOME` for the Android ones:

```bash
./gradlew -p compose-quickstart run
./gradlew -p brand-chatbot :chat-agent:test
./gradlew -p sample-designsystem jvmTest
./gradlew -p android-xr :app:testDebugUnitTest
./gradlew -p edge-ai :app:testDebugUnitTest
./gradlew -p booking-server :booking-agent:test
./gradlew -p booking-ondevice :app:testDebugUnitTest
./gradlew -p thai-food-semantic :thai-agent:test
```

The Python and Swift samples have their own instructions in their READMEs (`uv` and `swift test` / `swift run A2UIDemo`).

## Shared files

- `gradle/libs.versions.toml` — the version catalog the Gradle samples read, copied from anysdui-kmp.
- `contract/` — the A2UI schemas, catalogs and fixtures the samples read, copied from anysdui-kmp (see `contract/README.md`).
- `docs/best-practices.md` — production guide covering authoring modes (`CallSyntax` vs `SemanticSpec` vs `DirectJson`), prompt optimization & catalog pruning, server & on-device model tuning, `DesignGuides` & Material 3 styling, and `anysdui-compose-media` setup.
- `docs/tutorials/design-system-chatbot.md` — the tutorial `brand-chatbot`'s snippet test checks; it is a copy of the anysdui-kmp docs page and must stay identical to it.
- `.agents/skills/anysdui-llm-optimization/` — reusable agent skill documenting the server (`SemanticSpecFormatFactory`, Gemini thinking/JSON mode) and on-device (Gemma 4 Tensor G6 NPU KV-cache buckets, stage-tight JSON Schemas, Material 3 card synthesis) optimizations used in the booking samples.
