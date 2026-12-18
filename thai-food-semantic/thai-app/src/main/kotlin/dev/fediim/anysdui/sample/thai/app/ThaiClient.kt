package dev.fediim.anysdui.sample.thai.app

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.fediim.anysdui.compose.foundation.anysdui.generated.ComposeFoundationRenderer
import dev.fediim.anysdui.compose.material3.anysdui.generated.ComposeMaterial3Renderer
import dev.fediim.anysdui.protocol.A2uiJson
import dev.fediim.anysdui.protocol.A2uiMessageSerializer
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.runtime.ActionInterceptor
import dev.fediim.anysdui.runtime.CatalogRenderer
import dev.fediim.anysdui.runtime.SurfaceHost
import dev.fediim.anysdui.sample.thai.wire.BotPart
import dev.fediim.anysdui.sample.thai.wire.ClientFrame
import dev.fediim.anysdui.sample.thai.wire.ServerFrame
import dev.fediim.anysdui.sample.thai.wire.TurnMetrics
import dev.fediim.anysdui.sample.thai.wire.decodeServerFrame
import dev.fediim.anysdui.sample.thai.wire.encodeClientFrame
import dev.fediim.anysdui.validation.CatalogRegistration
import dev.fediim.anysdui.validation.CatalogValidator
import dev.fediim.anysdui.validation.ValidationMode
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

private const val TAG = "ThaiApp"

/** Works on both physical phones and emulators when `adb reverse tcp:8092 tcp:8092` is active. */
const val DEFAULT_THAI_AGENT_URL = "ws://127.0.0.1:8092/chat"

sealed interface ThaiFeedItem {
    data class FromUser(val text: String) : ThaiFeedItem

    data class FromBot(val text: String) : ThaiFeedItem

    data class BotSurface(val surfaceId: String) : ThaiFeedItem
}

class ThaiClient(
    material3CatalogJson: String,
    basicCatalogJson: String,
    customCatalogJson: String,
    private val scope: CoroutineScope,
    private val onOpenUrl: (String) -> Unit = {},
) {
    private val registrations: List<CatalogRegistration<CatalogRenderer>> =
        listOf(
            CatalogRegistration(
                ComposeMaterial3Renderer,
                CatalogValidator.fromJsonString(material3CatalogJson),
            ),
            CatalogRegistration(
                ComposeFoundationRenderer,
                CatalogValidator.fromJsonString(basicCatalogJson),
            ),
            CatalogRegistration(
                StarRatingRenderer,
                CatalogValidator.fromJsonString(customCatalogJson),
            ),
        )
    private var pending = Channel<String>(Channel.UNLIMITED)
    private var socketJob: Job? = null

    val items = mutableStateListOf<ThaiFeedItem>()
    var connectionStatus by mutableStateOf("Connecting…")
        private set
    var serverModel by mutableStateOf("")
        private set
    var waitingForReply by mutableStateOf(false)
        private set
    var streamingEnabled by mutableStateOf(true)
        private set
    var isStreamingActive by mutableStateOf(false)
        private set
    var lastMetrics by mutableStateOf<TurnMetrics?>(null)
        private set
    var lastRoundTripMs by mutableStateOf<Long?>(null)
        private set
    var lastFirstFrameMs by mutableStateOf<Long?>(null)
        private set
    private var requestStartNs: Long = 0L

    fun toggleStreaming() {
        streamingEnabled = !streamingEnabled
    }

    val host =
        SurfaceHost(
            registrations = registrations,
            validationMode = ValidationMode.STRICT,
            actionInterceptors =
                listOf(
                    ActionInterceptor { action ->
                        val payload =
                            A2uiJson.encodeToJsonElement(A2uiMessageSerializer, action).jsonObject
                        requestStartNs = System.nanoTime()
                        lastFirstFrameMs = null
                        waitingForReply = true
                        isStreamingActive = streamingEnabled
                        pending.trySend(
                            encodeClientFrame(
                                ClientFrame.ActionTaken(payload, streaming = streamingEnabled)
                            )
                        )
                        null
                    }
                ),
        )

    private val client = HttpClient(OkHttp) { install(WebSockets) }

    fun connect(url: String = DEFAULT_THAI_AGENT_URL) {
        socketJob?.cancel()
        pending.close()
        pending = Channel(Channel.UNLIMITED)
        connectionStatus = "Connecting…"
        waitingForReply = false
        socketJob =
            scope.launch {
                try {
                    client.webSocket(url) {
                        connectionStatus = "Connected"
                        send(Frame.Text(encodeClientFrame(ClientFrame.Hello(capabilities()))))
                        val sender = launch {
                            for (msg in pending) send(Frame.Text(msg))
                        }
                        try {
                            for (frame in incoming) {
                                val text = (frame as? Frame.Text)?.readText() ?: continue
                                handleServerFrame(text)
                            }
                        } finally {
                            sender.cancel()
                        }
                        connectionStatus = "Disconnected"
                    }
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    Log.w(TAG, "WebSocket disconnected", e)
                    waitingForReply = false
                    connectionStatus = "Disconnected"
                    items +=
                        ThaiFeedItem.FromBot(
                            "Could not reach $url (${e::class.simpleName}). " +
                                "Run `adb reverse tcp:8092 tcp:8092` and start `:thai-agent:run`, then tap Reconnect."
                        )
                }
            }
    }

    fun sendText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        items += ThaiFeedItem.FromUser(trimmed)
        requestStartNs = System.nanoTime()
        lastFirstFrameMs = null
        waitingForReply = true
        val useStream = streamingEnabled && !trimmed.lowercase().contains("benchmark")
        isStreamingActive = useStream
        pending.trySend(encodeClientFrame(ClientFrame.User(trimmed, streaming = useStream)))
    }

    private fun handleServerFrame(raw: String) {
        val frame = decodeServerFrame(raw) ?: return
        when (frame) {
            is ServerFrame.Error -> {
                waitingForReply = false
                isStreamingActive = false
                items += ThaiFeedItem.FromBot("Error: ${frame.text}")
            }
            is ServerFrame.Bot -> {
                waitingForReply = false
                isStreamingActive = false
                if (requestStartNs != 0L) {
                    lastRoundTripMs = (System.nanoTime() - requestStartNs) / 1_000_000
                }
                if (frame.model.isNotBlank()) serverModel = frame.model
                if (frame.metrics != null) lastMetrics = frame.metrics
                applyBotParts(frame.parts)
            }
            is ServerFrame.BotChunk -> {
                if (frame.model.isNotBlank()) serverModel = frame.model
                if (frame.parts.isNotEmpty()) {
                    if (lastFirstFrameMs == null && requestStartNs != 0L &&
                        frame.parts.any { it is BotPart.A2ui }
                    ) {
                        lastFirstFrameMs = (System.nanoTime() - requestStartNs) / 1_000_000
                    }
                    applyBotParts(frame.parts)
                }
                if (frame.isFinal) {
                    waitingForReply = false
                    isStreamingActive = false
                    if (requestStartNs != 0L) {
                        lastRoundTripMs = (System.nanoTime() - requestStartNs) / 1_000_000
                    }
                    if (frame.metrics != null) lastMetrics = frame.metrics
                }
            }
        }
    }

    private fun applyBotParts(parts: List<BotPart>) {
        parts.forEach { part ->
            when (part) {
                is BotPart.Text -> {
                    if (part.text.isNotBlank()) {
                        items += ThaiFeedItem.FromBot(part.text)
                        val urlMatch = Regex("""https://\S+""").find(part.text)
                        if (urlMatch != null) {
                            onOpenUrl(urlMatch.value.trimEnd('.', ',', ')'))
                        }
                    }
                }
                is BotPart.A2ui -> {
                    val messages =
                        part.messages.map {
                            A2uiJson.decodeFromJsonElement(A2uiMessageSerializer, it)
                        }
                    messages.forEach(host::apply)
                    messages.filterIsInstance<CreateSurface>().forEach { create ->
                        if (items.none { it is ThaiFeedItem.BotSurface && it.surfaceId == create.surfaceId }) {
                            items += ThaiFeedItem.BotSurface(create.surfaceId)
                        }
                    }
                }
            }
        }
    }

    private fun capabilities() = buildJsonObject {
        putJsonObjectCompat("1.0")
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putJsonObjectCompat(key: String) {
        put(
            key,
            buildJsonObject {
                putJsonArray("supportedCatalogIds") {
                    registrations.map { it.catalogId }.distinct().forEach { add(it) }
                }
            },
        )
    }
}
