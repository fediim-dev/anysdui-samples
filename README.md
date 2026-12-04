# AnySDUI Samples

Standalone sample projects built on the AnySDUI KMP SDK, all on the latest release, `1.0.0-alpha04`. They moved here from `samples/` in anysdui-kmp (#1962).

| Sample | Focus | Description |
|---|---|---|
| [`compose-quickstart`](./compose-quickstart) | Compose Multiplatform (Desktop + Web Wasm) | Multi-catalog registration (`material3`, `basic`, `charts`, `markdown`), offline A2UI v1.0 fixtures, strict validation, and DTCG brand theme swapping. |
| [`brand-chatbot`](./brand-chatbot) | Design system + `anysdui-agent` | Wraps an unannotated Android/KMP design system, hosts an A2UI v1.0 chatbot agent, and renders surfaces in a Compose Android app. Walkthrough: [Design-System Chatbot Tutorial](./docs/tutorials/design-system-chatbot.md). |
| [`sample-designsystem`](./sample-designsystem) | Annotated KMP design system | A Compose Multiplatform design system that uses every AnySDUI annotation, with 19 components (11 of them custom: inputs with two-way bindings, list items, avatars, badges, progress, empty states), shape and string tokens, and KDoc-driven catalog descriptions. Its 12 generated examples pass STRICT validation. |
| [`adk-a2ui-agent`](./adk-a2ui-agent) | Python ADK + A2A | Scripted Google ADK agent emitting A2UI v1.0 parts over A2A 0.3 via `a2ui-agent-sdk`. |
| [`edge-ai`](./edge-ai) | On-device AI (Android) | Gemini Nano or a LiteRT-LM model designs a screen from a sentence; the agent SDK prunes the prompt and checks the answer, and `SduiSurface` renders it. Includes the benchmark harness and its recorded run. |
| [`android-xr`](./android-xr) | Android XR | Surfaces as spatial panels with `anysdui-compose-xr`: `XrSpatialSurface` sized from `anysdui_xr_panel`, and an `XrOrbiter` toolbar. |
| [`swiftui-renderer`](./swiftui-renderer) | SwiftUI (macOS, iOS, visionOS) | A dependency-free A2UI v1.0 renderer in Swift: every basic-catalog component, functions and checks, catalog validation (78 of 78 conformance cases) and a runnable demo app. |

## Getting the AnySDUI artifacts

The Gradle samples resolve `dev.fediim:anysdui-*:1.0.0-alpha04` from `mavenCentral()` and then `mavenLocal()`. Until the release is visible on Maven Central, publish it locally first, in a clone of anysdui-kmp at the `v1.0.0-alpha04` tag:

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
```

The Python and Swift samples have their own instructions in their READMEs (`uv` and `swift test` / `swift run A2UIDemo`).

## Shared files

- `gradle/libs.versions.toml` — the version catalog the Gradle samples read, copied from anysdui-kmp.
- `contract/` — the A2UI schemas, catalogs and fixtures the samples read, copied from anysdui-kmp (see `contract/README.md`).
- `docs/tutorials/design-system-chatbot.md` — the tutorial `brand-chatbot`'s snippet test checks; it is a copy of the anysdui-kmp docs page and must stay identical to it.
