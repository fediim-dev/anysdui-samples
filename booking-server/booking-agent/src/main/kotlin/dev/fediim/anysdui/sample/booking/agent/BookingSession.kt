package dev.fediim.anysdui.sample.booking.agent

import dev.fediim.anysdui.agent.AgentLimits
import dev.fediim.anysdui.agent.format.semantic.SemanticSpecFormatFactory
import dev.fediim.anysdui.agent.format.semantic.SemanticSpecOptions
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
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.protocol.UpdateComponents
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

private const val SEMANTIC_BOOKING_PREAMBLE =
    """You are a fast restaurant finder and table booking assistant matching Google's A2UI restaurant_finder workflow.
Emit ONLY a single valid compact ScreenSpec JSON object (no markdown fences, no extra prose) following these exact stage rules:
1. Restaurant search ([TOOL get_restaurants]): kind="list", sections=[header(title,subtitle,badge), list(dataPath="/restaurants",titlePath="title",subtitlePath="subtitle",trailingAction="Book Now",sampleItems=[{title:"<Name> · <Rating>",subtitle:"<Address> — <Short highlight>"}])]. Do NOT add an extra actions section.
2. Booking form (USER_WANTS_TO_BOOK): kind="form", sections=[header(title="Book a Table at <Name>",subtitle="<Address>",badge="Reservation"), fields(fields=[{id:"partySize",label:"Party Size",kind:"number",placeholder:"2",required:true},{id:"reservationDate",label:"Date",kind:"date",placeholder:"2026-12-18",required:true},{id:"reservationTime",label:"Time",kind:"time",placeholder:"19:00",required:true},{id:"dietary",label:"Dietary Requirements",kind:"text",placeholder:"e.g. vegetarian",required:false}]), actions(items=[{label:"Submit Reservation",emphasis:"primary",submitsForm:true}])].
3. Confirmation (USER_SUBMITTED_BOOKING): kind="detail", sections=[header(title="Booking Confirmed at <Name>",subtitle="<Address>",icon:"check",badge="RES-4821"), list(dataPath="/summary",titlePath="title",subtitlePath="subtitle",sampleItems=[{title:"Party Size",subtitle:"<N> guests"},{title:"Date & Time",subtitle:"<Date Time>"},{title:"Dietary Requirements",subtitle:"<Dietary or None>"}]), actions(items=[{label:"Find Another Restaurant",emphasis:"secondary",submitsForm:false}])]."""

private const val MAX_USER_CHARS = 4_000
private const val MAX_HISTORY_TURNS = 10
private const val APOLOGY =
    "Sorry, I could not render that booking screen right now. Please try again."

private enum class ServerBookingStage {
    SEARCH_LIST,
    BOOKING_FORM,
    CONFIRMATION,
}

/**
 * Server-model restaurant booking session powered by `SemanticSpecFormatFactory` +
 * `SemanticLayoutSynthesizer` (`anysdui-agent` 1.0.0-alpha06).
 *
 * Cuts output size by ~5x compared to raw A2UI JSON and upgrades synthesized list items into
 * Material 3 `M3ElevatedCard` -> `M3ListItem` cards for native padding.
 */
class BookingSession(
    private val generator: A2uiGenerator,
    private val model: BookingModel,
    capabilitiesJson: String,
    private val limits: AgentLimits = AgentLimits(),
) {
    private val capabilities = A2uiRendererCapabilities.fromJson(capabilitiesJson, limits)
    private val surfaceCounter = AtomicInteger(1)
    private val baseProcessor = newProcessor("booking_base")
    private val systemPrompt = SEMANTIC_BOOKING_PREAMBLE + "\n\n" + baseProcessor.promptSnippet
    private val history = mutableListOf<BookingTurn>()

    private var currentStage: ServerBookingStage = ServerBookingStage.SEARCH_LIST
    private var lastRestaurants: List<Restaurant> = emptyList()
    private var selectedRestaurant: Restaurant? = null

    private fun newProcessor(surfaceId: String) =
        generator.createProcessor(
            capabilities,
            SemanticSpecFormatFactory(
                options =
                    SemanticSpecOptions(
                        surfaceId = surfaceId,
                        catalogId = BookingExamples.BASIC_CATALOG_ID,
                    )
            ),
        )

    suspend fun onUserText(text: String): List<ResponsePart> {
        currentStage = ServerBookingStage.SEARCH_LIST
        val trimmed = text.take(MAX_USER_CHARS)
        val restaurants = RestaurantCatalog.getRestaurants(trimmed)
        lastRestaurants = restaurants
        val enriched =
            "$trimmed\n\n[TOOL get_restaurants -> ${restaurants.size} results]\n" +
                RestaurantCatalog.toJson(restaurants)
        return answer(enriched)
    }

    suspend fun onAction(action: JsonObject): List<ResponsePart> {
        val tapped =
            A2uiJson.decodeFromJsonElement(A2uiMessageSerializer, action) as? Action
                ?: throw IllegalArgumentException("The frame is not an A2UI action message")
        val targetStage =
            when {
                tapped.name == "book_restaurant" -> ServerBookingStage.BOOKING_FORM
                tapped.name == "submit_booking" || tapped.name.startsWith("submit_") ->
                    ServerBookingStage.CONFIRMATION
                tapped.name == "new_search" -> ServerBookingStage.SEARCH_LIST
                currentStage == ServerBookingStage.SEARCH_LIST -> ServerBookingStage.BOOKING_FORM
                currentStage == ServerBookingStage.BOOKING_FORM -> ServerBookingStage.CONFIRMATION
                else -> ServerBookingStage.SEARCH_LIST
            }

        return when (targetStage) {
            ServerBookingStage.BOOKING_FORM -> {
                currentStage = ServerBookingStage.BOOKING_FORM
                val chosen = resolveChosenRestaurant(tapped)
                selectedRestaurant = chosen
                val ctx = buildJsonObject {
                    put("restaurantName", chosen.name)
                    put("address", chosen.address)
                }
                answer("USER_WANTS_TO_BOOK: $ctx")
            }
            ServerBookingStage.CONFIRMATION -> {
                currentStage = ServerBookingStage.CONFIRMATION
                val chosen =
                    selectedRestaurant
                        ?: lastRestaurants.firstOrNull()
                        ?: RestaurantCatalog.all.first()
                val merged = buildJsonObject {
                    put("restaurantName", chosen.name)
                    put("address", chosen.address)
                    tapped.context.forEach { (k, v) -> put(k, v) }
                }
                answer("USER_SUBMITTED_BOOKING: $merged")
            }
            ServerBookingStage.SEARCH_LIST -> onUserText("Top 3 restaurants in New York")
        }
    }

    private fun resolveChosenRestaurant(action: Action): Restaurant {
        val explicitName = action.context["restaurantName"]?.jsonPrimitive?.contentOrNull
        if (!explicitName.isNullOrBlank()) {
            RestaurantCatalog.findByName(explicitName)?.let { return it }
        }
        val idx =
            Regex("""_act_(\d+)""")
                .find(action.sourceComponentId)
                ?.groupValues
                ?.get(1)
                ?.toIntOrNull()
        if (idx != null && idx in lastRestaurants.indices) return lastRestaurants[idx]
        return lastRestaurants.firstOrNull() ?: RestaurantCatalog.all.first()
    }

    private suspend fun answer(userPrompt: String): List<ResponsePart> {
        val surfaceId =
            "booking_${currentStage.name.lowercase()}_${surfaceCounter.getAndIncrement()}"
        val processor = newProcessor(surfaceId)
        val asked = history.takeLast(MAX_HISTORY_TURNS) + BookingTurn(Role.User, userPrompt)
        var recorded = model(systemPrompt, asked)
        val firstReply = recorded
        fun apologise(): List<ResponsePart> {
            recorded = APOLOGY
            return listOf(TextPart(APOLOGY))
        }
        val parts =
            try {
                parseSemantic(processor, firstReply)
            } catch (refused: A2uiValidationException) {
                val hint =
                    refused.readable.toPromptText(limits).ifBlank {
                        refused.errors.toPromptText(limits)
                    }
                val repair =
                    asked +
                        BookingTurn(Role.Assistant, firstReply) +
                        BookingTurn(Role.User, hint)
                recorded = model(systemPrompt, repair)
                try {
                    parseSemantic(processor, recorded)
                } catch (_: Exception) {
                    apologise()
                }
            } catch (e: A2uiParseException) {
                val repair =
                    asked +
                        BookingTurn(Role.Assistant, firstReply) +
                        BookingTurn(
                            Role.User,
                            "Your JSON could not be parsed (${e.message}). Return ONLY a single valid ScreenSpec JSON object with no markdown fences or extra text.",
                        )
                recorded = model(systemPrompt, repair)
                try {
                    parseSemantic(processor, recorded)
                } catch (_: Exception) {
                    apologise()
                }
            }
        history += asked.last()
        history += BookingTurn(Role.Assistant, recorded)
        return parts
    }

    private fun parseSemantic(
        processor: dev.fediim.anysdui.agent.processor.A2uiRequestProcessor,
        raw: String,
    ): List<ResponsePart> {
        var text = raw.trim()
        if (text.startsWith("```")) {
            text = text.substringAfter("\n", text).substringBeforeLast("```").trim()
        }
        val wrapped =
            if (!text.contains("<a2ui-semantic>", ignoreCase = true) && text.startsWith("{")) {
                "<a2ui-semantic>\n$text\n</a2ui-semantic>"
            } else {
                text
            }
        return processor.parseResponse(wrapped).map { part ->
            when (part) {
                is A2uiPart -> A2uiPart(upgradeToMaterial3Cards(part.a2ui), isFinal = part.isFinal)
                else -> part
            }
        }
    }

    /** Upgrades synthesized Basic list rows into padded Material 3 `M3ElevatedCard` -> `M3ListItem`. */
    private fun upgradeToMaterial3Cards(messages: List<A2uiMessage>): List<A2uiMessage> =
        messages.map { msg ->
            when (msg) {
                is CreateSurface ->
                    msg.components?.let { msg.copy(components = enhanceComponents(it)) } ?: msg
                is UpdateComponents -> msg.copy(components = enhanceComponents(msg.components))
                else -> msg
            }
        }

    private fun enhanceComponents(components: List<JsonObject>): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        for (raw in components) {
            val id = raw["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val name = raw["component"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (id.endsWith("_item_row") && name == "Row") {
                val children = raw["children"] as? JsonArray
                if (children != null && children.isNotEmpty()) {
                    val itemIds = children.mapNotNull { it.jsonPrimitive.contentOrNull }
                    val listItemId = "${id}_m3item"
                    out += buildJsonObject {
                        put("id", id)
                        put("@catalogId", BookingExamples.MATERIAL3_CATALOG_ID)
                        put("component", "M3ElevatedCard")
                        put("content", buildJsonArray { add(JsonPrimitive(listItemId)) })
                        put(
                            "modifier",
                            buildJsonArray {
                                add(
                                    buildJsonObject {
                                        put("type", "padding")
                                        put("vertical", 6)
                                    }
                                )
                                add(buildJsonObject { put("type", "fillMaxWidth") })
                            },
                        )
                    }
                    out += buildJsonObject {
                        put("id", listItemId)
                        put("@catalogId", BookingExamples.MATERIAL3_CATALOG_ID)
                        put("component", "M3ListItem")
                        put("headlineContent", itemIds[0])
                        if (itemIds.size >= 2) put("supportingContent", itemIds[1])
                        if (itemIds.size >= 3) put("trailingContent", itemIds[2])
                    }
                    continue
                }
            }
            val cleaned =
                if (id.endsWith("_item_title") || id.endsWith("_item_sub")) {
                    JsonObject(raw - "weight")
                } else {
                    raw
                }
            out += cleaned
        }
        return out
    }
}
