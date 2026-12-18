package dev.fediim.anysdui.sample.thai.agent

import dev.fediim.anysdui.agent.AgentLimits
import dev.fediim.anysdui.agent.catalog.ComponentPruningTransformer
import dev.fediim.anysdui.agent.design.DesignGuides
import dev.fediim.anysdui.agent.design.builtInDesignGuides
import dev.fediim.anysdui.agent.format.callsyntax.CallSyntaxFormatFactory
import dev.fediim.anysdui.agent.format.callsyntax.CallSyntaxOptions
import dev.fediim.anysdui.agent.format.directjson.protocolReferencedDocuments
import dev.fediim.anysdui.agent.ontology.CatalogOverlay
import dev.fediim.anysdui.agent.ontology.ComponentOverride
import dev.fediim.anysdui.agent.ontology.OntologyOverlay
import dev.fediim.anysdui.agent.parser.A2uiParseException
import dev.fediim.anysdui.agent.parser.A2uiPart
import dev.fediim.anysdui.agent.parser.ResponsePart
import dev.fediim.anysdui.agent.parser.TextPart
import dev.fediim.anysdui.agent.processor.A2uiGenerator
import dev.fediim.anysdui.agent.processor.A2uiRendererCapabilities
import dev.fediim.anysdui.agent.validation.A2uiValidationException
import dev.fediim.anysdui.agent.validation.toPromptText
import dev.fediim.anysdui.protocol.A2uiJson
import dev.fediim.anysdui.protocol.A2uiMessage
import dev.fediim.anysdui.protocol.A2uiMessageSerializer
import dev.fediim.anysdui.protocol.Action
import dev.fediim.anysdui.protocol.AnysduiPlatform
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.protocol.UpdateComponents
import dev.fediim.anysdui.sample.thai.wire.TurnMetrics
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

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
                                "Image" to
                                    ComponentOverride(
                                        role = "display",
                                        addTraits = setOf("media_image"),
                                    ),
                                "Video" to
                                    ComponentOverride(
                                        role = "display",
                                        addTraits = setOf("media_video"),
                                    ),
                                "AudioPlayer" to
                                    ComponentOverride(
                                        role = "display",
                                        addTraits = setOf("media_audio"),
                                    ),
                                "Tabs" to
                                    ComponentOverride(
                                        role = "navigation",
                                        addTraits = setOf("has_children"),
                                    ),
                                "Card" to
                                    ComponentOverride(
                                        role = "container",
                                        addTraits = setOf("card_container"),
                                    ),
                                "Modal" to
                                    ComponentOverride(
                                        role = "overlay",
                                        addTraits = setOf("dialog_overlay"),
                                    ),
                                "Slider" to
                                    ComponentOverride(
                                        role = "input",
                                        addTraits = setOf("slider_input"),
                                    ),
                                "ChoicePicker" to
                                    ComponentOverride(
                                        role = "input",
                                        addTraits = setOf("choice_input"),
                                    ),
                                "DateTimeInput" to
                                    ComponentOverride(
                                        role = "input",
                                        addTraits = setOf("date_input"),
                                    ),
                                "CheckBox" to
                                    ComponentOverride(
                                        role = "input",
                                        addTraits = setOf("checkbox_input"),
                                    ),
                            ),
                    )
            )
    )

/** Built-in AnySDUI Material 3 Core + Android design guides (`anysdui-design-core` + `anysdui-design-android`). */
val DEFAULT_THAI_DESIGN_GUIDES: DesignGuides = DesignGuides(builtIn = builtInDesignGuides())

/** Referenced schema documents (`common_types.json` + `anysdui_types.compose-material3.json`) so `CallSyntaxModifierLowering` resolves Material 3 `ModifierOps`. */
fun material3ReferencedDocuments(): Map<String, JsonObject> {
    val m3Types =
        requireNotNull(ThaiFoodSession::class.java.getResourceAsStream("/anysdui_types.compose-material3.json")) {
                "Missing /anysdui_types.compose-material3.json"
            }
            .bufferedReader()
            .use { Json.parseToJsonElement(it.readText()).jsonObject }
    return protocolReferencedDocuments + ("anysdui_types.compose-material3.json" to m3Types)
}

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

private const val APOLOGY =
    "Sorry, I could not render that screen right now. Please try again."

data class SessionResult(
    val parts: List<ResponsePart>,
    val metrics: TurnMetrics,
)

/**
 * Pure agentic Thai Kitchen session powered by AnySDUI's native `CallSyntaxFormatFactory` +
 * pruned `catalog-material3.json` + built-in `DesignGuides` (`anysdui-design-core` +
 * `anysdui-design-android`).
 *
 * Zero hardcoded stage state machines and zero post-synthesis component hacks: Gemini authors
 * bespoke Material 3 layouts directly in compact Compose-style CallSyntax, compiled to
 * `ValidationMode.STRICT` A2UI v1.0.
 */
class ThaiFoodSession(
    private val generator: A2uiGenerator,
    private val model: ThaiModel,
    capabilitiesJson: String,
    private val designGuides: DesignGuides = DEFAULT_THAI_DESIGN_GUIDES,
    private val platform: AnysduiPlatform = AnysduiPlatform.ANDROID,
    private val limits: AgentLimits = AgentLimits(),
    private val streamingModel: ThaiStreamingModel = chunkedFallbackStreamingModel(model),
) {
    private val capabilities = A2uiRendererCapabilities.fromJson(capabilitiesJson, limits)
    private val surfaceCounter = AtomicInteger(1)
    private val baseProcessor = newProcessor()
    val systemPrompt: String =
        baseProcessor.promptSnippet +
            "\n\n" +
            THAI_KITCHEN_DOMAIN_INSTRUCTIONS +
            "\n\n[Thai Recipes]\n" +
            ThaiFoodCatalog.recipesJson() +
            "\n\n[London Thai Restaurants]\n" +
            ThaiFoodCatalog.restaurantsJson()

    private val history = mutableListOf<ChatTurn>()
    private val activeSurfaceIds = mutableSetOf<String>()
    private var lastSurfaceId: String? = null

    private fun newProcessor() =
        generator.createProcessor(
            capabilities,
            CallSyntaxFormatFactory(
                referencedDocuments = material3ReferencedDocuments(),
                designGuides = designGuides,
                platform = platform,
                options = CallSyntaxOptions(catalogId = ThaiFoodCatalog.MATERIAL3_CATALOG_ID),
            ),
        )

    suspend fun onUserText(text: String): SessionResult {
        return answer(buildUserPrompt(text))
    }

    suspend fun onUserTextStreaming(
        text: String,
        onChunkParts: suspend (parts: List<ResponsePart>, isFinal: Boolean) -> Unit,
    ): SessionResult {
        return answerStreaming(buildUserPrompt(text), onChunkParts)
    }

    private fun buildUserPrompt(text: String): String {
        val trimmed = text.trim()
        return if (lastSurfaceId != null) {
            "$trimmed\n(Active surfaceId if editing in-place: \"$lastSurfaceId\")"
        } else {
            trimmed
        }
    }

    /**
     * Pure agentic action handler: forwards the real action name, surfaceId, and resolved context
     * back to Gemini so every LLM-generated button (filter chips, reserve buttons, forms, ratings)
     * works as labeled without hardcoded stage hijacking.
     */
    suspend fun onAction(action: JsonObject): SessionResult {
        val resolved = resolveClientAction(action)
        return resolved.localResult ?: answer(resolved.actionPrompt!!)
    }

    suspend fun onActionStreaming(
        action: JsonObject,
        onChunkParts: suspend (parts: List<ResponsePart>, isFinal: Boolean) -> Unit,
    ): SessionResult {
        val resolved = resolveClientAction(action)
        val local = resolved.localResult
        if (local != null) {
            onChunkParts(local.parts, true)
            return local
        }
        return answerStreaming(resolved.actionPrompt!!, onChunkParts)
    }

    private data class ResolvedAction(
        val localResult: SessionResult? = null,
        val actionPrompt: String? = null,
    )

    private fun resolveClientAction(action: JsonObject): ResolvedAction {
        val tapped =
            A2uiJson.decodeFromJsonElement(A2uiMessageSerializer, action) as? Action
                ?: throw IllegalArgumentException("The frame is not an A2UI action message")

        val actionName = tapped.name
        val lowerName = actionName.lowercase()
        val explicitUrl = tapped.context["url"]?.jsonPrimitive?.contentOrNull

        if (lowerName.contains("open_video") ||
            lowerName.contains("youtube") ||
            (explicitUrl != null && explicitUrl.startsWith("https://www.youtube.com/"))
        ) {
            val url = explicitUrl ?: ThaiFoodCatalog.recipes.first().videoSearchUrl
            return ResolvedAction(
                localResult =
                    SessionResult(
                        parts = listOf(TextPart("Opening video tutorial: $url")),
                        metrics = TurnMetrics(format = "ClientAction"),
                    )
            )
        }
        if (lowerName.contains("calendar")) {
            val venue =
                tapped.context["restaurantName"]?.jsonPrimitive?.contentOrNull ?: "your restaurant"
            return ResolvedAction(
                localResult =
                    SessionResult(
                        parts = listOf(TextPart("Added reservation at $venue to your calendar.")),
                        metrics = TurnMetrics(format = "ClientAction"),
                    )
            )
        }

        val actionPrompt =
            "User tapped action \"$actionName\" on surface \"${tapped.surfaceId}\" " +
                "with context: ${tapped.context}. " +
                "Respond with the appropriate updated or next UI screen."
        return ResolvedAction(actionPrompt = actionPrompt)
    }

    /**
     * Streams token chunks through AnySDUI's `CallSyntaxParser.parseChunk`
     * (`PartialCallSyntaxSnapshot`) so incremental Material 3 UI snapshots render live on the
     * device as each component arrives, then verifies the completed surface with
     * `A2uiRequestProcessor` (with automatic 1-shot repair on any error).
     */
    private suspend fun answerStreaming(
        userPrompt: String,
        onChunkParts: suspend (parts: List<ResponsePart>, isFinal: Boolean) -> Unit,
    ): SessionResult {
        val processor = newProcessor()
        val formatFactory =
            CallSyntaxFormatFactory(
                referencedDocuments = material3ReferencedDocuments(),
                designGuides = designGuides,
                platform = platform,
                options = CallSyntaxOptions(catalogId = ThaiFoodCatalog.MATERIAL3_CATALOG_ID),
            )
        val parser =
            formatFactory
                .createFormat(processor.activeCatalogs, processor.examples, limits)
                .createParser()
        val asked = history + ChatTurn(Role.User, userPrompt)
        val startNs = System.nanoTime()
        var firstFrameMs: Long? = null
        var emittedA2uiCount = 0
        var streamError: Throwable? = null
        val accumulatedParts = mutableListOf<ResponsePart>()

        suspend fun emitNormalized(rawParts: List<ResponsePart>, isFinal: Boolean) {
            val normalized =
                rawParts.mapNotNull { part ->
                    when (part) {
                        is A2uiPart -> {
                            if (part.a2ui.isEmpty()) null
                            else {
                                val msgs = handleInPlaceSurfaceUpdates(part.a2ui)
                                if (msgs.isEmpty()) null
                                else A2uiPart(msgs, isFinal = part.isFinal)
                            }
                        }
                        is TextPart -> if (part.text.isBlank()) null else part
                    }
                }
            if (normalized.isEmpty()) return
            if (normalized.any { it is A2uiPart }) {
                if (firstFrameMs == null) {
                    firstFrameMs = (System.nanoTime() - startNs) / 1_000_000
                }
                emittedA2uiCount += normalized.filterIsInstance<A2uiPart>().sumOf { it.a2ui.size }
            }
            accumulatedParts += normalized
            onChunkParts(normalized, isFinal)
        }

        val rawFull =
            streamingModel(systemPrompt, asked) { delta ->
                if (streamError != null) return@streamingModel
                try {
                    val chunkParts = parser.parseChunk(delta, wrapped = true)
                    emitNormalized(chunkParts, isFinal = false)
                } catch (e: Exception) {
                    streamError = e
                }
            }

        if (streamError == null) {
            try {
                val tail = parser.finishChunks()
                emitNormalized(tail, isFinal = true)
            } catch (e: Exception) {
                streamError = e
            }
        }

        // Validate final output strictly with A2uiRequestProcessor; if valid, we're done!
        if (streamError == null && emittedA2uiCount > 0) {
            val strictValid = runCatching { parseCallSyntax(processor, rawFull) }.isSuccess
            if (strictValid) {
                val latencyMs = (System.nanoTime() - startNs) / 1_000_000
                history += asked.last()
                history += ChatTurn(Role.Assistant, rawFull)
                return SessionResult(
                    parts = accumulatedParts,
                    metrics =
                        TurnMetrics(
                            format = "CallSyntax Stream",
                            latencyMs = latencyMs,
                            firstFrameMs = firstFrameMs,
                            promptTokensApprox = (systemPrompt.length + userPrompt.length) / 4,
                            outputTokensApprox = rawFull.length / 4,
                            synthesizedMessages = emittedA2uiCount,
                        ),
                )
            }
        }

        val repaired = repairOrParse(processor, asked, userPrompt, rawFull, startNs)
        onChunkParts(repaired.parts, true)
        return repaired.copy(
            metrics =
                repaired.metrics.copy(
                    format = "CallSyntax Stream",
                    firstFrameMs = firstFrameMs ?: repaired.metrics.latencyMs,
                )
        )
    }

    private suspend fun answer(userPrompt: String): SessionResult {
        val processor = newProcessor()
        val asked = history + ChatTurn(Role.User, userPrompt)
        val startNs = System.nanoTime()
        val firstReply = model(systemPrompt, asked)
        return repairOrParse(processor, asked, userPrompt, firstReply, startNs)
    }

    private suspend fun repairOrParse(
        processor: dev.fediim.anysdui.agent.processor.A2uiRequestProcessor,
        asked: List<ChatTurn>,
        userPrompt: String,
        firstReply: String,
        startNs: Long,
    ): SessionResult {
        var recorded = firstReply

        fun apologise(): List<ResponsePart> {
            recorded = APOLOGY
            return listOf(TextPart(APOLOGY))
        }

        val parts =
            try {
                val firstParsed = parseCallSyntax(processor, firstReply)
                if (firstParsed.none { it is A2uiPart }) {
                    val repair =
                        asked +
                            ChatTurn(Role.Assistant, firstReply) +
                            ChatTurn(
                                Role.User,
                                "You replied with text only. Emit a valid <a2ui-call>...</a2ui-call> UI block for this request.",
                            )
                    recorded = model(systemPrompt, repair)
                    parseCallSyntax(processor, recorded)
                } else {
                    firstParsed
                }
            } catch (refused: A2uiValidationException) {
                val hint =
                    refused.readable.toPromptText(limits).ifBlank {
                        refused.errors.toPromptText(limits)
                    }
                val repair =
                    asked +
                        ChatTurn(Role.Assistant, firstReply) +
                        ChatTurn(Role.User, "Fix these validation errors and re-emit <a2ui-call>:\n$hint")
                recorded = model(systemPrompt, repair)
                try {
                    parseCallSyntax(processor, recorded)
                } catch (e: Exception) {
                    System.err.println("ThaiFoodSession validation repair failed: ${e.message}\nRAW:\n${recorded.take(600)}")
                    apologise()
                }
            } catch (e: A2uiParseException) {
                val hint =
                    "CallSyntax parse error: ${e.message}. " +
                        "Remember: ONLY M3* components accept `modifier` (never `Column`, `Row`, `Text`, `Image`, `TextField`, `Slider`, `Tabs`). " +
                        "Fix the syntax and re-emit a valid <a2ui-call>...</a2ui-call> block."
                val repair =
                    asked +
                        ChatTurn(Role.Assistant, firstReply) +
                        ChatTurn(Role.User, hint)
                recorded = model(systemPrompt, repair)
                try {
                    parseCallSyntax(processor, recorded)
                } catch (e2: Exception) {
                    System.err.println("ThaiFoodSession parse repair failed: ${e2.message}\nRAW:\n${recorded.take(600)}")
                    apologise()
                }
            }

        val latencyMs = (System.nanoTime() - startNs) / 1_000_000
        history += asked.last()
        history += ChatTurn(Role.Assistant, recorded)
        val msgCount = parts.filterIsInstance<A2uiPart>().sumOf { it.a2ui.size }
        val metrics =
            TurnMetrics(
                format = "CallSyntax",
                latencyMs = latencyMs,
                promptTokensApprox = (systemPrompt.length + userPrompt.length) / 4,
                outputTokensApprox = recorded.length / 4,
                synthesizedMessages = msgCount,
            )
        return SessionResult(parts = parts, metrics = metrics)
    }

    private fun parseCallSyntax(
        processor: dev.fediim.anysdui.agent.processor.A2uiRequestProcessor,
        raw: String,
    ): List<ResponsePart> {
        val text = raw.trim()
        val wrapped =
            if (!text.contains("<a2ui-call>", ignoreCase = true) &&
                (text.startsWith("Surface(") || text.startsWith("Column"))
            ) {
                "<a2ui-call>\n$text\n</a2ui-call>"
            } else {
                text
            }
        return processor.parseResponse(wrapped).map { part ->
            when (part) {
                is A2uiPart -> A2uiPart(handleInPlaceSurfaceUpdates(part.a2ui), isFinal = part.isFinal)
                else -> part
            }
        }
    }

    /**
     * When Gemini reuses an already-active `surfaceId` (in-place widget edit), drops the redundant
     * `CreateSurface` so `SurfaceHost` applies `UpdateComponents` / `UpdateDataModel` cleanly in
     * `ValidationMode.STRICT`.
     */
    private fun handleInPlaceSurfaceUpdates(messages: List<A2uiMessage>): List<A2uiMessage> {
        val create = messages.filterIsInstance<CreateSurface>().firstOrNull() ?: return messages
        val sid = create.surfaceId
        lastSurfaceId = sid
        return if (sid in activeSurfaceIds) {
            messages
                .map { msg ->
                    if (msg is CreateSurface && msg.components != null) {
                        UpdateComponents(surfaceId = msg.surfaceId, components = msg.components!!)
                    } else {
                        msg
                    }
                }
                .filterNot { it is CreateSurface }
        } else {
            activeSurfaceIds += sid
            messages
        }
    }
}

fun pruneMaterial3Catalog(catalog: dev.fediim.anysdui.validation.catalog.RcCatalog) =
    ComponentPruningTransformer(PRUNED_MATERIAL3_COMPONENTS).transform(catalog)
