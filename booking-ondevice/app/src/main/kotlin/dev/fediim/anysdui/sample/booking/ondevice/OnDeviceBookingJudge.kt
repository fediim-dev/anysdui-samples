package dev.fediim.anysdui.sample.booking.ondevice

import dev.fediim.anysdui.agent.parser.A2uiParseException
import dev.fediim.anysdui.agent.parser.A2uiPart
import dev.fediim.anysdui.agent.processor.A2uiRequestProcessor
import dev.fediim.anysdui.agent.validation.A2uiValidationException
import dev.fediim.anysdui.protocol.A2uiMessage
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.protocol.UpdateComponents
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

sealed interface PreparedBookingScreen {
    data class Screen(val messages: List<A2uiMessage>, val repairs: List<String>) :
        PreparedBookingScreen

    data class Refused(val outcome: String, val reason: String) : PreparedBookingScreen
}

/**
 * Parses and validates on-device `ScreenSpec` JSON via `SemanticSpecFormat`'s
 * [A2uiRequestProcessor] (`SemanticSpecParser` -> `SemanticLayoutSynthesizer` -> STRICT validator).
 */
object OnDeviceBookingJudge {
    fun prepare(processor: () -> A2uiRequestProcessor, answer: String): PreparedBookingScreen {
        val cleaned = stripFences(answer)
        val repairs = if (cleaned != answer) listOf("unfenced") else emptyList()
        val wrapped =
            if (!cleaned.contains("<a2ui-semantic>", ignoreCase = true) && cleaned.startsWith("{")) {
                "<a2ui-semantic>\n$cleaned\n</a2ui-semantic>"
            } else {
                cleaned
            }
        return try {
            val messages =
                processor()
                    .parseResponse(wrapped)
                    .filterIsInstance<A2uiPart>()
                    .flatMap { it.a2ui }
            val surface = messages.filterIsInstance<CreateSurface>().firstOrNull()
            when {
                messages.isEmpty() -> PreparedBookingScreen.Refused("no-a2ui", "No screen emitted")
                surface == null ->
                    PreparedBookingScreen.Refused("invalid", "No createSurface message")
                else -> PreparedBookingScreen.Screen(applyDesignPadding(messages), repairs)
            }
        } catch (refused: A2uiValidationException) {
            PreparedBookingScreen.Refused("invalid", refused.message.orEmpty())
        } catch (unread: A2uiParseException) {
            PreparedBookingScreen.Refused("unparsed", unread.message.orEmpty())
        }
    }

    private val TRAILING_COMMA = Regex(""",\s*([}\]])""")

    internal fun stripFences(answer: String): String {
        var text = answer.trim()
        if (text.startsWith("```")) {
            val withoutOpen = text.substringAfter("\n", text)
            text = withoutOpen.substringBeforeLast("```").trim()
        }
        return TRAILING_COMMA.replace(text, "$1")
    }

    /**
     * Applies Material 3 8dp-scale container padding (`16dp` on M3 cards, `6dp/8dp` on M3
     * inputs/items/buttons) and wraps synthesized list-item rows in padded `M3ElevatedCard`s with
     * vertical stacking so restaurant cards match Google's A2UI booking layout.
     */
    internal fun applyDesignPadding(messages: List<A2uiMessage>): List<A2uiMessage> =
        messages.map { msg ->
            when (msg) {
                is CreateSurface ->
                    msg.components?.let { comps ->
                        msg.copy(components = enhanceComponents(comps))
                    } ?: msg
                is UpdateComponents ->
                    msg.copy(components = enhanceComponents(msg.components))
                else -> msg
            }
        }

    private fun enhanceComponents(components: List<JsonObject>): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        for (raw in components) {
            val id = raw["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val name = raw["component"]?.jsonPrimitive?.contentOrNull.orEmpty()
            // Upgrade horizontal list-item rows into Material 3 ElevatedCards wrapping M3ListItem
            // (native 16dp horizontal / 12dp vertical padding, headline + supporting + trailing CTA).
            if (id.endsWith("_item_row") && name == "Row") {
                val children = raw["children"] as? JsonArray
                if (children != null && children.isNotEmpty()) {
                    val itemIds = children.mapNotNull { it.jsonPrimitive.contentOrNull }
                    val listItemId = "${id}_m3item"
                    out +=
                        buildJsonObject {
                            put("id", id)
                            put("@catalogId", "urn:anysdui:compose-material3:1.13.0")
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
                    out +=
                        buildJsonObject {
                            put("id", listItemId)
                            put("@catalogId", "urn:anysdui:compose-material3:1.13.0")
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
            out += padM3Component(cleaned)
        }
        return out
    }

    private fun padM3Component(component: JsonObject): JsonObject {
        val name = component["component"]?.jsonPrimitive?.contentOrNull ?: return component
        if (!name.startsWith("M3") || "modifier" in component) return component
        val modifierArray: JsonArray =
            when {
                name.endsWith("Card") ->
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("type", "padding")
                                put("vertical", 6)
                            }
                        )
                        add(buildJsonObject { put("type", "fillMaxWidth") })
                    }
                name.endsWith("TextField") || name.endsWith("Button") || name == "M3ListItem" ->
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("type", "padding")
                                put("vertical", 6)
                                put("horizontal", 8)
                            }
                        )
                    }
                else -> return component
            }
        return JsonObject(component + ("modifier" to modifierArray))
    }
}
