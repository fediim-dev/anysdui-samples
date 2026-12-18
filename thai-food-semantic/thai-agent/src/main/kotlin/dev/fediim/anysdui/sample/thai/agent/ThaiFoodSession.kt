package dev.fediim.anysdui.sample.thai.agent

import dev.fediim.anysdui.agent.AgentLimits
import dev.fediim.anysdui.agent.design.DesignGuides
import dev.fediim.anysdui.agent.format.callsyntax.CallSyntaxFormatFactory
import dev.fediim.anysdui.agent.format.callsyntax.CallSyntaxOptions
import dev.fediim.anysdui.agent.parser.A2uiParseException
import dev.fediim.anysdui.agent.parser.A2uiPart
import dev.fediim.anysdui.agent.parser.ResponsePart
import dev.fediim.anysdui.agent.parser.TextPart
import dev.fediim.anysdui.agent.processor.A2uiGenerator
import dev.fediim.anysdui.agent.processor.A2uiRendererCapabilities
import dev.fediim.anysdui.agent.processor.A2uiRequestProcessor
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
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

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

    private fun callSyntaxFactory(): CallSyntaxFormatFactory =
        CallSyntaxFormatFactory(
            referencedDocuments = material3ReferencedDocuments(),
            designGuides = designGuides,
            platform = platform,
            options = CallSyntaxOptions(catalogId = ThaiFoodCatalog.MATERIAL3_CATALOG_ID),
        )

    private fun newProcessor(): A2uiRequestProcessor =
        generator.createProcessor(capabilities, callSyntaxFactory())

    suspend fun onUserText(text: String): SessionResult = answer(buildUserPrompt(text))

    suspend fun onUserTextStreaming(
        text: String,
        onChunkParts: suspend (parts: List<ResponsePart>, isFinal: Boolean) -> Unit,
    ): SessionResult = answerStreaming(buildUserPrompt(text), onChunkParts)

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

    private fun buildUserPrompt(text: String): String {
        val trimmed = text.trim()
        return if (lastSurfaceId != null) {
            "$trimmed\n(Active surfaceId if editing in-place: \"$lastSurfaceId\")"
        } else {
            trimmed
        }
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

    private suspend fun answerStreaming(
        userPrompt: String,
        onChunkParts: suspend (parts: List<ResponsePart>, isFinal: Boolean) -> Unit,
    ): SessionResult {
        val processor = newProcessor()
        val parser =
            callSyntaxFactory()
                .createFormat(processor.activeCatalogs, processor.examples, limits)
                .createParser()
        val asked = history + ChatTurn(Role.User, userPrompt)
        val started = TimeSource.Monotonic.markNow()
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
                if (firstFrameMs == null) firstFrameMs = started.elapsedNow().inWholeMilliseconds
                emittedA2uiCount += normalized.filterIsInstance<A2uiPart>().sumOf { it.a2ui.size }
            }
            accumulatedParts += normalized
            onChunkParts(normalized, isFinal)
        }

        val rawFull =
            streamingModel(systemPrompt, asked) { delta ->
                if (streamError != null) return@streamingModel
                try {
                    emitNormalized(parser.parseChunk(delta, wrapped = true), isFinal = false)
                } catch (e: Exception) {
                    streamError = e
                }
            }

        if (streamError == null) {
            try {
                emitNormalized(parser.finishChunks(), isFinal = true)
            } catch (e: Exception) {
                streamError = e
            }
        }

        if (streamError == null && emittedA2uiCount > 0) {
            val strictValid = runCatching { parseCallSyntax(processor, rawFull) }.isSuccess
            if (strictValid) {
                val latencyMs = started.elapsedNow().inWholeMilliseconds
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

        val repaired = repairOrParse(processor, asked, userPrompt, rawFull, started)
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
        val started = TimeSource.Monotonic.markNow()
        val firstReply = model(systemPrompt, asked)
        return repairOrParse(processor, asked, userPrompt, firstReply, started)
    }

    private suspend fun repairOrParse(
        processor: A2uiRequestProcessor,
        asked: List<ChatTurn>,
        userPrompt: String,
        firstReply: String,
        started: TimeMark,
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
                runCatching { parseCallSyntax(processor, recorded) }.getOrElse { apologise() }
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
                runCatching { parseCallSyntax(processor, recorded) }.getOrElse { apologise() }
            }

        val latencyMs = started.elapsedNow().inWholeMilliseconds
        history += asked.last()
        history += ChatTurn(Role.Assistant, recorded)
        val msgCount = parts.filterIsInstance<A2uiPart>().sumOf { it.a2ui.size }
        return SessionResult(
            parts = parts,
            metrics =
                TurnMetrics(
                    format = "CallSyntax",
                    latencyMs = latencyMs,
                    promptTokensApprox = (systemPrompt.length + userPrompt.length) / 4,
                    outputTokensApprox = recorded.length / 4,
                    synthesizedMessages = msgCount,
                ),
        )
    }

    private fun parseCallSyntax(
        processor: A2uiRequestProcessor,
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
