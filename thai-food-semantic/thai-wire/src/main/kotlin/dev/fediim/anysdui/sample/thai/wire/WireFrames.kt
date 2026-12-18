package dev.fediim.anysdui.sample.thai.wire

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

val WireJson = Json {
    ignoreUnknownKeys = true
    classDiscriminator = "type"
}

/** Frames sent from the client app to the Thai food server agent over WebSocket. */
@Serializable
sealed interface ClientFrame {
    @Serializable
    @SerialName("hello")
    data class Hello(val capabilities: JsonObject) : ClientFrame

    @Serializable
    @SerialName("user")
    data class User(val text: String, val streaming: Boolean = false) : ClientFrame

    @Serializable
    @SerialName("action")
    data class ActionTaken(val action: JsonObject, val streaming: Boolean = false) : ClientFrame
}

/** One piece of a bot turn: either conversational text or validated A2UI v1.0 messages. */
@Serializable
sealed interface BotPart {
    @Serializable
    @SerialName("text")
    data class Text(val text: String) : BotPart

    @Serializable
    @SerialName("a2ui")
    data class A2ui(val messages: List<JsonObject>) : BotPart
}

/** Telemetry for comparing SemanticSpec synthesis vs raw A2UI DirectJson. */
@Serializable
data class TurnMetrics(
    val format: String = "SemanticSpec",
    val latencyMs: Long = 0L,
    val firstFrameMs: Long? = null,
    val promptTokensApprox: Int = 0,
    val outputTokensApprox: Int = 0,
    val synthesizedMessages: Int = 0,
)

/** Frames sent from the Thai food server agent to the client app over WebSocket. */
@Serializable
sealed interface ServerFrame {
    @Serializable
    @SerialName("bot")
    data class Bot(
        val parts: List<BotPart>,
        val model: String = "",
        val metrics: TurnMetrics? = null,
    ) : ServerFrame

    @Serializable
    @SerialName("bot_chunk")
    data class BotChunk(
        val parts: List<BotPart>,
        val isFinal: Boolean = false,
        val model: String = "",
        val metrics: TurnMetrics? = null,
    ) : ServerFrame

    @Serializable
    @SerialName("error")
    data class Error(val text: String) : ServerFrame
}

fun encodeClientFrame(frame: ClientFrame): String =
    WireJson.encodeToString(ClientFrame.serializer(), frame)

fun decodeClientFrame(text: String): ClientFrame? =
    runCatching { WireJson.decodeFromString(ClientFrame.serializer(), text) }.getOrNull()

fun encodeServerFrame(frame: ServerFrame): String =
    WireJson.encodeToString(ServerFrame.serializer(), frame)

fun decodeServerFrame(text: String): ServerFrame? =
    runCatching { WireJson.decodeFromString(ServerFrame.serializer(), text) }.getOrNull()
