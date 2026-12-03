# AnySDUI Samples

Standalone sample projects built on the AnySDUI KMP SDK (`1.0.0-alpha04`). They moved here from `samples/` in anysdui-kmp (#1962).

| Sample | Focus | Description |
|---|---|---|
| [`compose-quickstart`](./compose-quickstart) | Compose Multiplatform (Desktop + Web Wasm) | Multi-catalog registration (`material3`, `basic`, `charts`, `markdown`), offline A2UI v1.0 fixtures, strict validation, and DTCG brand theme swapping. |
| [`brand-chatbot`](./brand-chatbot) | Design system + `anysdui-agent` | Wraps an unannotated Android/KMP design system, hosts an A2UI v1.0 chatbot agent, and renders surfaces in a Compose Android app. Walkthrough: [Design-System Chatbot Tutorial](./docs/tutorials/design-system-chatbot.md). |
| [`sample-designsystem`](./sample-designsystem) | Annotated KMP design system | A Compose Multiplatform design system annotated for the AnySDUI KSP processor, which generates its catalog. |
| [`adk-a2ui-agent`](./adk-a2ui-agent) | Python ADK + A2A | Scripted Google ADK agent emitting A2UI v1.0 parts over A2A 0.3 via `a2ui-agent-sdk`. |
| [`edge-ai-spike`](./edge-ai-spike) | On-device model spike | Throwaway spike: on-device models writing A2UI, checked with the agent SDK. |
| [`xr-spike`](./xr-spike) | Android XR spike | Throwaway spike: AnySDUI surfaces on Android XR panels. |
| [`swiftui-renderer-spike`](./swiftui-renderer-spike) | SwiftUI spike | Throwaway spike: an A2UI v1.0 renderer in SwiftUI. |

## Getting the AnySDUI artifacts

The Gradle samples resolve `dev.fediim:anysdui-*:1.0.0-alpha04` from `mavenCentral()` and then `mavenLocal()`. Until AnySDUI is on Maven Central, publish it locally first, in a clone of anysdui-kmp:

```bash
make publish-local
```

## Running

Every Gradle sample is a standalone build. Run it from this repository's root with `-p`, and export `ANDROID_HOME` for the Android ones:

```bash
./gradlew -p compose-quickstart run
./gradlew -p brand-chatbot :chat-agent:test
./gradlew -p sample-designsystem compileKotlinJvm
```

The Python and Swift samples have their own instructions in their READMEs (`uv` and `swift test`).

## Shared files

- `gradle/libs.versions.toml` — the version catalog the Gradle samples read, copied from anysdui-kmp.
- `contract/` — the A2UI schemas, catalogs and fixtures the samples read, copied from anysdui-kmp (see `contract/README.md`).
- `docs/plans/spike-edge-ai-results.csv` — the edge-ai-spike device results its `RejudgeTest` re-judges, copied from anysdui-kmp.
- `docs/tutorials/design-system-chatbot.md` — the tutorial `brand-chatbot`'s snippet test checks; it is a copy of the anysdui-kmp docs page and must stay identical to it.
