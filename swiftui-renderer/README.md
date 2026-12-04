# A2UI v1.0 renderer in SwiftUI (`swiftui-renderer`)

A pure-Swift renderer for the A2UI v1.0 wire that AnySDUI agents emit: it decodes messages, keeps each surface's components and data model, and draws them with SwiftUI on macOS, iOS and visionOS. It has no dependencies beyond Foundation, SwiftUI and Observation.

| Piece | Role |
|---|---|
| `MessageProcessor` | applies `createSurface`, `updateComponents`, `updateDataModel` and `deleteSurface`; checks components and function calls against the catalogs it is given, and the topology (dangling children, orphans) in strict mode or per call with a `ValidationConfig` |
| `Catalog` | a catalog document's component and function schemas |
| `DataModel` | JSON Pointer reads and writes, with `~0`/`~1` escapes, array index and append |
| `buildRenderTree` → `RenderNode` | the renderable tree from component `root`, with bindings and functions evaluated, List templates expanded and `@checks` run |
| `RenderNodeView` | SwiftUI for each node; inputs write back through `SurfaceStore.write` |
| `SurfaceStore` | `@Observable` holder that re-derives the tree after every write and forwards button actions |
| `A2UIDemo` | a macOS app window rendering any message file |

All 18 basic-catalog components are drawn natively: `Text`, `Column`, `Row`, `List` (a template is built once per item, relative paths read from that item), `Card`, `Tabs` (a segmented picker), `Modal` (a sheet), `Divider`, `Icon` (common names mapped to SF Symbols), `Image`, `Video` and `AudioPlayer` (AVKit), `Button`, `TextField`, `CheckBox`, `ChoicePicker`, `Slider` and `DateTimeInput`. Inputs are two-way bound through `{"@path": ...}`. A component from another catalog is drawn as a bordered placeholder that still renders its children.

The basic catalog's functions are evaluated: `formatString` (`${/pointer}` interpolation), `formatNumber`, `formatCurrency`, `formatDate`, `pluralize`, `required`, `regex`, `length`, `numeric`, `email`, `and`, `or`, `not`, `openUrl` as a button action, and `@index` inside a List template. An input whose `@checks` fail shows the first message, and a button whose checks fail is disabled. Limits: `pluralize` knows the English categories only, and `formatString` reads paths but not function calls inside `${}`.

## Run

```bash
cd swiftui-renderer
swift test
swift run A2UIDemo                                  # contract/fixtures/basic-all-components.json
swift run A2UIDemo path/to/messages.json            # a single message or a JSON array of them
```

The demo checks the surface against `contract/a2ui/basic_catalog.json` in strict mode, prints `action <name> <context>` for every tapped button and shows the last one under the surface.

## Use it in an app

```swift
let basic = Catalog(try JSONDecoder().decode(JSONValue.self, from: basicCatalogData))!
let processor = MessageProcessor(strictMode: true, catalogs: [basic])
try processor.process(messages)                     // [JSONValue] decoded from the agent
let store = try SurfaceStore(processor: processor, surfaceId: "main") { action in
    if case .event(let name, let context) = action { send(name, context) }
}
RenderNodeView(node: store.tree, store: store)
```

## Conformance

`ConformanceTests` runs the `process_messages` cases of `contract/a2ui-conformance/core/message_processor_v1_0.yaml` (the AnySDUI 1.0.0-alpha04 copy), with each case's catalogs (`catalogs/basic/v1/catalog.json` is read from `contract/a2ui/basic_catalog.json`) and per-step `validationConfig`, and checks the error category and message. All 78 pass. Catalog checking covers component names and function arguments with a small JSON Schema subset (`const`, `type`, `properties`, `required`, `additionalProperties: false`); component properties are not checked against their schemas. The test converts the YAML with `/usr/bin/ruby`, and the tests and the demo read `contract/` through `#filePath`, so run them from a checkout.

Only the macOS build and tests have been run; the package also declares iOS 17 and visionOS 1.
