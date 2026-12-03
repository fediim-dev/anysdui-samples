# SwiftUI renderer spike (#1283) — throwaway

A pure-Swift prototype that decodes the A2UI v1.0 wire, keeps surface and data-model state, and renders a subset
(Text, Column, Row, Button, TextField, CheckBox) in SwiftUI; every other component is a bordered placeholder. The
report is `docs/plans/spike-swiftui-renderer.md` in anysdui-kmp. Nothing here is part
of the product or of the Gradle build ; delete the directory when
the report is no longer being reproduced.

```
cd swiftui-renderer-spike
swift build && swift test
```

- The package has zero dependencies: Foundation, SwiftUI, Observation and XCTest only.
- `ConformanceTests` runs the 57 `process_messages` cases of `contract/a2ui-conformance/core/message_processor_v1_0.yaml`
  and prints each failing case. It converts the YAML to JSON with `/usr/bin/ruby` (stdlib `yaml`/`json`), so it fails
  if ruby is missing. It pins the pass count; update `expectedPassed` when the processor changes.
- Catalogs, functions, checks, themes and STRICT catalog validation are not implemented, so the catalog and function
  cases fail by design.
- Tests read the fixture and YAML from this repository's `contract/` copies through `#filePath`, so run them from a checkout.
- The package declares visionOS 1, but only the macOS build and tests run here. Running it on visionOS belongs to the
  operator.
