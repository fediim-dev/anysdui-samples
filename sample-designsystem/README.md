# Sample Design System (`sample-designsystem`)

A Kotlin Multiplatform design system annotated for the AnySDUI KSP processor (`1.0.0-alpha04`). It is the reference for **every annotation** in `dev.fediim.anysdui.annotations`: each one is used on a real component below, with the KDoc conventions the processor turns into catalog descriptions.

- **Catalog ID**: `urn:anysdui:sample-designsystem:1.0.0` (`@SduiCatalog` on `DsTheme`)
- **Targets**: Android, JVM (Desktop), iOS (`iosArm64`, `iosSimulatorArm64`), Web (`js`, `wasmJs`)
- **Generated**: `SampleDesignsystemRenderer`, `catalog.json`, `catalog.bundle.json`, `anysdui_types.sample-designsystem.json`, `sample-designsystem.generation-profile.json` and `examples/*.json` under `build/generated/ksp/metadata/commonMain/`

## Components

| Component | Kind | Shows |
|---|---|---|
| `DsText` | core, preferred | `SduiTextAlign`, `SduiTextOverflow`, TYPOGRAPHY and COLOR refs |
| `DsButton` | core, preferred | `@SduiUserGesture`, `@SduiAction`, a preferred property, an enum with per-entry KDoc |
| `DsCard` | core, preferred | `@SduiChildren`, SHAPE and COLOR refs |
| `DsColumn`, `DsRow` | core, preferred | `SduiVerticalArrangement`, `SduiHorizontalAlignment`, … |
| `DsIcon` | core, preferred | ICON ref |
| `DsTextField` | core, preferred | two-way `String`, `@SduiCheckable`, a preferred property |
| `MaterialSymbol` | core | glyph by ligature name |
| `DsSwitch` | custom | two-way `Boolean` |
| `DsCheckbox` | custom | two-way `Boolean`, `@SduiCheckable` |
| `DsSlider` | custom | two-way `Double` |
| `DsChipGroup` | custom | two-way `List<String>`, `@SduiSchema` for a string array |
| `DsBox` | custom | `SduiAlignment`, `BoxScope` children |
| `DsListItem` | custom | `@SduiChild` (exactly one child) |
| `DsAvatar` | custom | `@SduiReadyWhenResolved`, SHAPE ref, `@SduiIgnore` |
| `DsBadge` | custom | numeric binding, COLOR ref |
| `DsProgressBar` | custom | `@SduiSchema` for a literal-only number |
| `DsEmptyState` | custom | STRING and ICON refs, `@SduiChildren` actions |
| `DsLinkButton` | custom | `@Deprecated` → `deprecated` + `x-deprecated-reason` |

## Annotation reference

| Annotation | Where | What it produces |
|---|---|---|
| `@SduiCatalog` | `DsTheme` | catalog `catalogId`, `title`, `description` (beats the `anysdui.catalogId` option) |
| `@SduiComponent` | every component | a catalog component and a renderer branch |
| `@SduiDefault` | every optional parameter | the renderer's fallback and the schema `default` |
| `@SduiUsage` | all but `DsLinkButton` | `x-usage`: when an agent should pick it |
| `@SduiExample` | 12 components, one example each | `examples/<name>.json` and each component's `x-example` |
| `@SduiPreferred` | 7 core components; `DsButton.variant`, `DsTextField.placeholder` | `x-preferred`; the generation profile lists only the preferred components and properties |
| `@SduiChildren` | `DsCard`, `DsColumn`, `DsRow`, `DsBox`, `DsButton`, `DsEmptyState` | a `ChildList` slot |
| `@SduiChild` | `DsListItem.leading` | a single `Child` slot |
| `@SduiUserGesture` | `DsButton`, `DsListItem`, `DsLinkButton` | the action counts as a user activation (may run `openUrl`) |
| `@SduiAction` | `DsButton.onClick` | names the action; **not read by 1.0.0-alpha04**, keep it equal to the parameter name |
| `@SduiCheckable` | `DsTextField`, `DsCheckbox` | the component accepts `@checks` |
| `@SduiReadyWhenResolved` | `DsAvatar.name` | the surface shows its loading slot until the bound name arrives |
| `@SduiSchema` | `DsChipGroup.options`, `DsProgressBar.progress` | the property schema, verbatim |
| `@SduiRes` + `@SduiTheme` | COLOR `DsColors`, TYPOGRAPHY `DsTypography`, ICON `DsIcons`, SHAPE `DsShapes`, STRING `DsStrings` | `ColorRef`, `TypographyRef`, `IconRef`, `ShapeRef` token enums in the types file |
| `@SduiIgnore` | `DsAvatar.debugOutline` | meant to hide a property; **not read by 1.0.0-alpha04**, so it is still listed |
| `@Deprecated` | `DsLinkButton` | `deprecated: true`, `x-deprecated-reason`; left out of the generation profile |
| `Sdui*` enums | `DsText`, `DsColumn`, `DsRow`, `DsBox` | shared layout and text enums |

Two-way binding needs no annotation: a `value` + `onValueChange` pair of `String`, `Boolean`, `Double` (or `Float`) or `List<String>` is bound to the data model (`DsTextField`, `DsSwitch`/`DsCheckbox`, `DsSlider`, `DsChipGroup`).

### Descriptions come from KDoc

The processor reads the KDoc of components, parameters and enum entries:

| KDoc | Catalog |
|---|---|
| first paragraph | component `description` |
| `@param name …` | property `description` |
| `[Invariant] …` | `x-invariants` |
| `[Anti-Pattern] …` | `x-antiPatterns` |
| KDoc on an enum entry | `x-enumDescriptions` |

Code blocks are dropped and `[links]` are reduced to their text.

### Known 1.0.0-alpha04 limits shown here

- `ResType.STRING` produces no `StringRef`: `DsEmptyState.message` is a plain string that the component looks up in `DsStrings` itself.
- The `@SduiExample` checker refuses `@checks`, so the checks live in `src/jvmTest/resources/checks/sign-in.json` instead.
- STRICT validation enforces an `@SduiSchema` type (a binding or a string for `progress` is refused) but not `minimum`/`maximum`.

## Theme

`DsTheme` provides `DsColors` (light and dark), `DsTypography`, `DsShapes` and the content colour through `CompositionLocal`s. Inside an AnySDUI surface each colour role follows the surface theme when it sets one.

## Build and test

```bash
./gradlew -p sample-designsystem jvmTest                # MappersTest, DsThemeTest, ResourceResolutionTest, ShippedExamplesStrictTest
./gradlew -p sample-designsystem kspCommonMainKotlinMetadata
./gradlew -p sample-designsystem syncContractCatalog    # refresh contract/catalogs/sample-designsystem*
```

`ShippedExamplesStrictTest` runs every generated example and the `@checks` fixture through `SurfaceHost` in `ValidationMode.STRICT`; the processor itself only checks example structure.
