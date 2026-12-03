# Contract copies

These files are copies from [anysdui-kmp](https://github.com/fediim-dev/anysdui-kmp) at commit `5d06eced04607ceaf5d059bdf09090e9bc8ec4f1`, which is their source of truth. The samples read them at build and test time:

- `a2ui/` — the A2UI v1.0 schemas and basic catalog (edge-ai-spike assets, adk-a2ui-agent).
- `catalogs/` — the generated AnySDUI catalogs (brand-chatbot, edge-ai-spike, xr-spike).
- `fixtures/basic-all-components.json` — xr-spike and swiftui-renderer-spike.
- `fixtures/a2a/adk-0.3-a2ui-1.0/`, `fixtures/a2a/adk-0.3-a2ui-1.0-sdk010/` — the adk-a2ui-agent recordings. New recordings land here; copy them to the same paths in anysdui-kmp.
- `a2ui-conformance/core/message_processor_v1_0.yaml` — swiftui-renderer-spike.

To refresh a copy, copy the file from the same path in anysdui-kmp and update the commit above.
