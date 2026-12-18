package dev.fediim.anysdui.sample.booking.server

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
import dev.fediim.anysdui.sample.booking.wire.BotPart
import dev.fediim.anysdui.sample.booking.wire.ClientFrame
import dev.fediim.anysdui.sample.booking.wire.ServerFrame
import dev.fediim.anysdui.sample.booking.wire.decodeServerFrame
import dev.fediim.anysdui.sample.booking.wire.encodeClientFrame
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

private const val TAG = "BookingServer"

/** Works on both physical phones and emulators when `adb reverse tcp:8091 tcp:8091` is active. */
const val DEFAULT_BOOKING_AGENT_URL = "ws://127.0.0.1:8091/chat"

sealed interface BookingFeedItem {
    data class FromUser(val text: String) : BookingFeedItem

    data class FromBot(val text: String) : BookingFeedItem

    data class BotSurface(val surfaceId: String) : BookingFeedItem
}

class BookingClient(
    material3CatalogJson: String,
    basicCatalogJson: String,
    private val scope: CoroutineScope,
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
        )
    private var pending = Channel<String>(Channel.UNLIMITED)
    private var socketJob: Job? = null

    val items = mutableStateListOf<BookingFeedItem>()
    var connectionStatus by mutableStateOf("Connecting…")
        private set
    var serverModel by mutableStateOf("")
        private set
    var waitingForReply by mutableStateOf(false)
        private set
    var lastDurationMs by mutableStateOf<Long?>(null)
        private set
    private var requestStartNs: Long = 0L

    val host =
        SurfaceHost(
            registrations = registrations,
            validationMode = ValidationMode.STRICT,
            actionInterceptors =
                listOf(
                    ActionInterceptor { action ->
                        Log.i(TAG, "action ${action.name} context=${action.context}")
                        requestStartNs = System.nanoTime()
                        waitingForReply = true
                        val actionJson =
                            A2uiJson.encodeToJsonElement(A2uiMessageSerializer, action).jsonObject
                        pending.trySend(encodeClientFrame(ClientFrame.ActionTaken(actionJson)))
                        null
                    }
                ),
        )

    fun connect(url: String = DEFAULT_BOOKING_AGENT_URL) {
        socketJob?.cancel()
        pending = Channel(Channel.UNLIMITED)
        connectionStatus = "Connecting to $url…"
        socketJob =
            scope.launch {
                val http =
                    HttpClient(OkHttp) {
                        install(WebSockets) { pingIntervalMillis = 15_000 }
                    }
                try {
                    http.webSocket(url) {
                        connectionStatus = "Connected"
                        Log.i(TAG, "Connected to $url")
                        send(Frame.Text(encodeClientFrame(ClientFrame.Hello(capabilities()))))
                        val sender = launch {
                            for (frame in pending) {
                                send(Frame.Text(frame))
                            }
                        }
                        try {
                            for (frame in incoming) {
                                val text = (frame as? Frame.Text)?.readText() ?: continue
                                if (waitingForReply && requestStartNs > 0L) {
                                    lastDurationMs = (System.nanoTime() - requestStartNs) / 1_000_000
                                }
                                waitingForReply = false
                                try {
                                    show(decodeServerFrame(text))
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Log.e(TAG, "Render error", e)
                                    items +=
                                        BookingFeedItem.FromBot(
                                            "Could not render reply: ${e.message}"
                                        )
                                }
                            }
                        } finally {
                            sender.cancel()
                        }
                    }
                    connectionStatus = "Disconnected"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    waitingForReply = false
                    connectionStatus = "Error: ${e.message}"
                    Log.e(TAG, "Socket failed", e)
                    items +=
                        BookingFeedItem.FromBot(
                            "Booking server at $url is not reachable: ${e.message}"
                        )
                } finally {
                    waitingForReply = false
                    http.close()
                }
            }
    }

    fun sendQuery(text: String) {
        items += BookingFeedItem.FromUser(text)
        requestStartNs = System.nanoTime()
        waitingForReply = true
        pending.trySend(encodeClientFrame(ClientFrame.User(text)))
    }

    private fun capabilities() = buildJsonObject {
        put(
            "1.0",
            buildJsonObject {
                putJsonArray("supportedCatalogIds") {
                    registrations.forEach { add(it.catalogId) }
                }
            },
        )
    }

    private fun show(frame: ServerFrame?) {
        when (frame) {
            is ServerFrame.Error -> items += BookingFeedItem.FromBot(frame.text)
            is ServerFrame.Bot -> {
                if (frame.model.isNotBlank()) serverModel = frame.model
                frame.parts.forEach(::showPart)
            }
            null -> items += BookingFeedItem.FromBot("Received an unknown frame from the server.")
        }
    }

    private fun showPart(part: BotPart) {
        when (part) {
            is BotPart.Text -> items += BookingFeedItem.FromBot(part.text)
            is BotPart.A2ui -> {
                val errorsBefore = host.emittedErrors.size
                part.messages.forEach { json ->
                    val message = A2uiJson.decodeFromJsonElement(A2uiMessageSerializer, json)
                    host.apply(message)
                    if (message is CreateSurface) {
                        items += BookingFeedItem.BotSurface(message.surfaceId)
                    }
                }
                if (host.emittedErrors.size > errorsBefore) {
                    val newest = host.emittedErrors.drop(errorsBefore)
                    Log.w(TAG, "STRICT errors: $newest")
                    items += BookingFeedItem.FromBot("STRICT validation issues: $newest")
                }
            }
        }
    }
}
