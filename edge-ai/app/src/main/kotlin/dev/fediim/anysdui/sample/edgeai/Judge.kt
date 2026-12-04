package dev.fediim.anysdui.sample.edgeai

import dev.fediim.anysdui.agent.parser.A2uiParseException
import dev.fediim.anysdui.agent.parser.A2uiPart
import dev.fediim.anysdui.agent.processor.A2uiRequestProcessor
import dev.fediim.anysdui.agent.validation.A2uiValidationException
import dev.fediim.anysdui.protocol.CreateSurface
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * How one answer is judged. No Android import: the device run and the offline re-judge share it.
 */
object Judge {
    /**
     * `valid`, `nested`, `invalid`, `unparsed` or `no-a2ui`, with the first error.
     *
     * `valid` needs the agent SDK's check over [processor]'s catalog, a component with id `root`,
     * and every child written as a component id. The SDK check alone accepts a `children` array of
     * inline component objects (and an object in `tabs[].child`), which a renderer does not draw;
     * such an answer is `nested`.
     */
    fun judge(processor: A2uiRequestProcessor, answer: String): Pair<String, String> =
        try {
            val messages =
                processor.parseResponse(answer).filterIsInstance<A2uiPart>().flatMap { it.a2ui }
            val first = messages.filterIsInstance<CreateSurface>().firstOrNull()
            val components = first?.components.orEmpty()
            val inline = components.firstOrNull(::hasInlineChild)
            when {
                messages.isEmpty() -> "no-a2ui" to ""
                first == null -> "invalid" to "no createSurface message"
                components.none { it.id() == "root" } -> "invalid" to "no component with id root"
                inline != null -> "nested" to "child components written inline in '${inline.id()}'"
                else -> "valid" to ""
            }
        } catch (refused: A2uiValidationException) {
            "invalid" to refused.message.orEmpty()
        } catch (unread: A2uiParseException) {
            "unparsed" to unread.message.orEmpty()
        }

    /**
     * [answer] with every inline child component moved into the flat component list and replaced by
     * its id, or null when the block is not JSON. A mechanical repair an app could apply before
     * validating.
     */
    fun flatten(answer: String): String? {
        val body = answer.substringAfter("<a2ui-json>", "").substringBefore("</a2ui-json>").trim()
        val parsed =
            try {
                Json.parseToJsonElement(body)
            } catch (_: Exception) {
                return null
            }
        val messages =
            (parsed as? JsonArray ?: JsonArray(listOf(parsed))).map { message ->
                val surface = (message as? JsonObject)?.get("createSurface") as? JsonObject
                val components = surface?.get("components") as? JsonArray ?: return@map message
                val flat = mutableListOf<JsonObject>()
                components.filterIsInstance<JsonObject>().forEach { hoist(it, flat) }
                JsonObject(
                    message +
                        ("createSurface" to JsonObject(surface + ("components" to JsonArray(flat))))
                )
            }
        return "<a2ui-json>\n${JsonArray(messages)}\n</a2ui-json>"
    }

    /**
     * [answer] with every `"version": "v1.0"` written as `"1.0"`. Models that learnt A2UI from older
     * prompts write the `v`, which AnySDUI 1.0.0-alpha04 refuses ("Only '1.0' is supported").
     */
    fun normalizeVersion(answer: String): String =
        VERSION_V10.replace(answer, "\"version\": \"1.0\"")

    private val VERSION_V10 = Regex(""""version"\s*:\s*"v1\.0"""")

    /**
     * Adds [component] to [flat] with its inline children replaced by ids, the children after it.
     */
    private fun hoist(component: JsonObject, flat: MutableList<JsonObject>) {
        val slot = flat.size
        flat += component
        fun idOf(child: JsonElement): JsonElement =
            if (child is JsonObject && child.id() != null)
                JsonPrimitive(child.id()).also { hoist(child, flat) }
            else child
        flat[slot] =
            JsonObject(
                component.mapValues { (key, value) ->
                    when {
                        key == "children" && value is JsonArray -> JsonArray(value.map(::idOf))
                        key == "child" -> idOf(value)
                        key == "tabs" && value is JsonArray ->
                            JsonArray(
                                value.map { tab ->
                                    if (tab is JsonObject && tab["child"] != null)
                                        JsonObject(tab + ("child" to idOf(tab.getValue("child"))))
                                    else tab
                                }
                            )
                        else -> value
                    }
                }
            )
    }

    private fun hasInlineChild(component: JsonObject): Boolean =
        (component["children"] as? JsonArray)?.any { it is JsonObject } == true ||
            component["child"] is JsonObject ||
            (component["tabs"] as? JsonArray)?.any {
                (it as? JsonObject)?.get("child") is JsonObject
            } == true

    private fun JsonObject.id(): String? =
        (this["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content
}
