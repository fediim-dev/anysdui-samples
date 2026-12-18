package dev.fediim.anysdui.sample.thai.agent

import dev.fediim.anysdui.agent.catalog.ComponentPruningTransformer
import dev.fediim.anysdui.agent.design.DesignGuides
import dev.fediim.anysdui.agent.design.builtInDesignGuides
import dev.fediim.anysdui.agent.format.directjson.protocolReferencedDocuments
import dev.fediim.anysdui.agent.ontology.CatalogOverlay
import dev.fediim.anysdui.agent.ontology.ComponentOverride
import dev.fediim.anysdui.agent.ontology.OntologyOverlay
import dev.fediim.anysdui.protocol.AnysduiPlatform
import dev.fediim.anysdui.validation.catalog.RcCatalog
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Focused Material 3 + Foundation component set pruned via [ComponentPruningTransformer] so the
 * CallSyntax prompt stays compact while allowing rich editorial Material 3 layouts.
 */
val PRUNED_MATERIAL3_COMPONENTS: List<String> =
    listOf(
        "Column",
        "Row",
        "Text",
        "Image",
        "Video",
        "Tabs",
        "Slider",
        "TextField",
        "ChoicePicker",
        "DateTimeInput",
        "Button",
        "M3OutlinedCard",
        "M3ElevatedCard",
        "M3ListItem",
        "M3FilterChip",
        "M3FilledTonalButton",
        "M3OutlinedButton",
        "M3TextButton",
        "M3OutlinedTextField",
        "M3HorizontalDivider",
    )

/**
 * Ontology overlay declaring semantic roles/traits for `compose-basic-catalog.json` components
 * used by the `SemanticSpec` benchmark comparison.
 */
val BASIC_CATALOG_ONTOLOGY_OVERLAY =
    OntologyOverlay(
        catalogs =
            mapOf(
                ThaiFoodCatalog.BASIC_CATALOG_ID to
                    CatalogOverlay(
                        catalogId = ThaiFoodCatalog.BASIC_CATALOG_ID,
                        overrides =
                            mapOf(
                                "Image" to ComponentOverride(role = "display", addTraits = setOf("media_image")),
                                "Video" to ComponentOverride(role = "display", addTraits = setOf("media_video")),
                                "AudioPlayer" to ComponentOverride(role = "display", addTraits = setOf("media_audio")),
                                "Tabs" to ComponentOverride(role = "navigation", addTraits = setOf("has_children")),
                                "Card" to ComponentOverride(role = "container", addTraits = setOf("card_container")),
                                "Modal" to ComponentOverride(role = "overlay", addTraits = setOf("dialog_overlay")),
                                "Slider" to ComponentOverride(role = "input", addTraits = setOf("slider_input")),
                                "ChoicePicker" to ComponentOverride(role = "input", addTraits = setOf("choice_input")),
                                "DateTimeInput" to ComponentOverride(role = "input", addTraits = setOf("date_input")),
                            ),
                    )
            )
    )

/** Built-in AnySDUI design guides (`anysdui-design-core` + `anysdui-design-android`). */
val DEFAULT_THAI_DESIGN_GUIDES: DesignGuides = DesignGuides(builtIn = builtInDesignGuides())

/**
 * Referenced schema documents (`common_types.json` + `anysdui_types.compose-material3.json`) so
 * `CallSyntaxModifierLowering` resolves Material 3 `ModifierOps`.
 */
fun material3ReferencedDocuments(): Map<String, JsonObject> {
    val m3Types =
        requireNotNull(ThaiFoodSession::class.java.getResourceAsStream("/anysdui_types.compose-material3.json")) {
                "Missing /anysdui_types.compose-material3.json"
            }
            .bufferedReader()
            .use { Json.parseToJsonElement(it.readText()).jsonObject }
    return protocolReferencedDocuments + ("anysdui_types.compose-material3.json" to m3Types)
}

fun pruneMaterial3Catalog(catalog: RcCatalog) =
    ComponentPruningTransformer(PRUNED_MATERIAL3_COMPONENTS).transform(catalog)

internal const val THAI_KITCHEN_DOMAIN_INSTRUCTIONS =
    """You are a bespoke Thai Kitchen & London Thai Restaurant assistant.
Always respond with a valid `<a2ui-call>...</a2ui-call>` UI block (NEVER reply with plain text only!) using `catalogId = "urn:anysdui:compose-material3:1.13.0"` (and `StarRating` / `ScaledIngredients` from `urn:anysdui:thai-custom:1.0.0`).

STRICT CallSyntax Rules (never violate):
- ALL named parameters (`surfaceId`, `catalogId`, `dataModel`, `modifier`, `tabs`, `url`, `label`, `value`, `onClick`, `headlineContent`, `supportingContent`) MUST go inside `(...)` parentheses.
- `{ ... }` child blocks contain ONLY child component calls (`Column`, `Row`, `Image`, `Text`, `M3OutlinedCard`, `M3ListItem`, `M3FilledTonalButton`, etc.) — NEVER `key = value`, `val ...`, or Kotlin lambda arrows (`->`) inside `{ ... }`!
- `Text` only accepts `variant = "body"` or `variant = "caption"` (use Markdown `## Heading` / `### Subheading` inside the string for headings; never pass `"h2"` or `"h3"`).
- ONLY `M3*` components (`M3OutlinedCard`, `M3ElevatedCard`, `M3ListItem`, `M3FilterChip`, `M3FilledTonalButton`, `M3OutlinedButton`, `M3TextButton`) accept `modifier = Modifier...`. NEVER pass `modifier` to `Column`, `Row`, `Text`, `Image`, `Video`, `Tabs`, `Slider`, `TextField`, `DateTimeInput`, `ChoicePicker`, or `Button`!
- Always use ONLY the exact `imageUrl` (`https://www.themealdb.com/...`) and `.mp4` `videoUrl` (`https://media.w3.org/...` or `https://interactive-examples.mdn.mozilla.net/...`) from `[Thai Recipes]` and `[London Thai Restaurants]`.
- When editing the previous screen in-place (e.g. "Make a maximum of four servings", "Filter by Soho"), reuse the SAME `surfaceId`.

Example 1 (London restaurants with filter chips + vertical editorial cards):
<a2ui-call>
Surface(surfaceId = "london_restaurants", catalogId = "urn:anysdui:compose-material3:1.13.0") {
  Column {
    Image(url = "https://www.themealdb.com/images/media/meals/rg9ze01763479093.jpg", description = "London Pad Thai", fit = "cover", variant = "header")
    M3ListItem(
      headlineContent = { Text("## London's Best Pad Thai Restaurants") },
      supportingContent = { Text("Neighborhood Filter", variant = "caption") }
    )
    Row {
      M3FilterChip(value = true, label = { Text("All Areas") }, onClick = event("filter_neighborhood", { area = "All" }), modifier = Modifier.padding(end = 8))
      M3FilterChip(value = false, label = { Text("Soho") }, onClick = event("filter_neighborhood", { area = "Soho" }), modifier = Modifier.padding(end = 8))
      M3FilterChip(value = false, label = { Text("Spitalfields") }, onClick = event("filter_neighborhood", { area = "Spitalfields" }))
    }
    M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 8)) {
      Column {
        Image(url = "https://www.themealdb.com/images/media/meals/2wx8cm1763373419.jpg", description = "Som Saa", fit = "cover", variant = "largeFeature")
        M3ListItem(
          headlineContent = { Text("### Som Saa · 4.8 ★") },
          supportingContent = { Text("Spitalfields (25 min wait) — Regional Thai wok dishes & charcoal grill") }
        )
        M3FilledTonalButton(modifier = Modifier.fillMaxWidth().padding(horizontal = 16, vertical = 12), onClick = event("book_restaurant", { restaurantName = "Som Saa" })) {
          Text("Reserve at Som Saa")
        }
      }
    }
  }
}
</a2ui-call>

Example 2 (Step-by-step recipe with live Slider + ScaledIngredients, or Rateable recipe with StarRating):
<a2ui-call>
Surface(surfaceId = "pad_thai_recipe", catalogId = "urn:anysdui:compose-material3:1.13.0", dataModel = { servings = 2, rating = 4, notes = "" }) {
  Column {
    M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 8)) {
      Column {
        Image(url = "https://www.themealdb.com/images/media/meals/rg9ze01763479093.jpg", description = "Pad Thai", fit = "cover", variant = "largeFeature")
        M3ListItem(headlineContent = { Text("## Step-by-Step Pad Thai") }, supportingContent = { Text("25 mins · Medium") })
      }
    }
    Slider(label = "Servings (1–8)", value = bind("/servings"), min = 1, max = 8)
    ScaledIngredients(title = "Ingredients", servings = bind("/servings"))
    StarRating(label = "Rate this Recipe", value = bind("/rating"), max = 5)
    M3FilledTonalButton(modifier = Modifier.fillMaxWidth().padding(vertical = 8), onClick = event("open_video", { url = "https://www.youtube.com/results?search_query=how+to+cook+pad+thai" })) {
      Text("Watch Video Tutorial")
    }
  }
}
</a2ui-call>

- NEVER wrap form inputs (`TextField`, `DateTimeInput`, `ChoicePicker`, `Slider`, `StarRating`) inside an `M3OutlinedCard` (the outer surface already has a padded card container; nesting inputs in another card makes them touch borders). Put inputs directly in the root `Column`, and use `M3OutlinedCard` only for hero/restaurant cards whose children are `Image`, `M3ListItem`, and padded `M3FilledTonalButton`.
- Booking form: put the venue `Image` + `M3ListItem` in a top header `M3OutlinedCard`, then place `TextField(label = "Party Size", value = bind("/partySize"))`, `DateTimeInput(label = "Date", value = bind("/reservationDate"), enableDate = true, enableTime = false)`, `TextField(label = "Time", value = bind("/reservationTime"))`, `ChoicePicker` for `seating`, and `M3FilledTonalButton(modifier = Modifier.fillMaxWidth().padding(vertical = 12), onClick = event("submit_booking", ...))` directly in the root `Column`.
- Follow the same style for:
  - Thai recipes overview (`Tabs` with `tabs = [{ title = "Pad Thai", child = M3OutlinedCard(...) { ... } }, ...]`)
  - Cooking video (include inline `Video(url = "<recipe.videoUrl>")` plus a YouTube button)
  - Reservation Confirmed card (`#LDN-4821` + `Add to Calendar` button)."""
