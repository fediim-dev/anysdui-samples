package dev.fediim.anysdui.sample.booking.wire

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

val WireJson = Json {
    ignoreUnknownKeys = true
    classDiscriminator = "type"
}

/** Typed A2UI v1.0 renderer capabilities payload sent inside [ClientFrame.Hello]. */
@Serializable
data class ClientCapabilities(
    @SerialName("1.0") val v1: CatalogCapabilities,
) {
    fun toJsonObject(): JsonObject =
        WireJson.encodeToJsonElement(serializer(), this).jsonObject
}

@Serializable
data class CatalogCapabilities(
    val supportedCatalogIds: List<String>,
)

/** Frames sent from the client app to the booking server agent over WebSocket. */
@Serializable
sealed interface ClientFrame {
    @Serializable
    @SerialName("hello")
    data class Hello(val capabilities: JsonObject) : ClientFrame

    @Serializable
    @SerialName("user")
    data class User(val text: String) : ClientFrame

    @Serializable
    @SerialName("action")
    data class ActionTaken(val action: JsonObject) : ClientFrame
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

/** Frames sent from the booking server agent to the client app over WebSocket. */
@Serializable
sealed interface ServerFrame {
    @Serializable
    @SerialName("bot")
    data class Bot(val parts: List<BotPart>, val model: String = "") : ServerFrame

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
