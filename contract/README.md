# Contract copies

These files are copies from [anysdui-kmp](https://github.com/fediim-dev/anysdui-kmp) at the `v1.0.0-alpha04` release, which is their source of truth; they are identical to that tag. The exception is the sample design system's catalog (`catalogs/sample-designsystem*`, `catalogs/anysdui_types.sample-designsystem.json`), which this repository generates: refresh it with `./gradlew -p sample-designsystem syncContractCatalog`. The samples read these files at build and test time:

- `a2ui/` — the A2UI v1.0 schemas and basic catalog (edge-ai assets, adk-a2ui-agent, swiftui-renderer).
- `catalogs/` — the generated AnySDUI catalogs (brand-chatbot, edge-ai, android-xr, sample-designsystem).
- `fixtures/basic-all-components.json` — android-xr and swiftui-renderer.
- `fixtures/a2a/adk-0.3-a2ui-1.0/`, `fixtures/a2a/adk-0.3-a2ui-1.0-sdk010/` — the adk-a2ui-agent recordings. New recordings land here; copy them to the same paths in anysdui-kmp.
- `a2ui-conformance/core/message_processor_v1_0.yaml` — swiftui-renderer.

To refresh a copy, copy the file from the same path in anysdui-kmp at a newer release and update the tag above.
