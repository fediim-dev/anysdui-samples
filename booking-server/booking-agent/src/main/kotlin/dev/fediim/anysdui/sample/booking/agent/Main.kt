package dev.fediim.anysdui.sample.booking.agent

import dev.fediim.anysdui.agent.AgentLimits
import dev.fediim.anysdui.agent.format.semantic.SemanticSpecFormatFactory
import dev.fediim.anysdui.agent.parser.A2uiPart
import dev.fediim.anysdui.agent.parser.ResponsePart
import dev.fediim.anysdui.agent.parser.TextPart
import dev.fediim.anysdui.agent.processor.A2uiGenerator
import dev.fediim.anysdui.agent.processor.CatalogConfig
import dev.fediim.anysdui.protocol.A2uiJson
import dev.fediim.anysdui.protocol.A2uiMessageSerializer
import dev.fediim.anysdui.sample.booking.wire.BotPart
import dev.fediim.anysdui.sample.booking.wire.ClientFrame
import dev.fediim.anysdui.sample.booking.wire.ServerFrame
import dev.fediim.anysdui.sample.booking.wire.decodeClientFrame
import dev.fediim.anysdui.sample.booking.wire.encodeServerFrame
import dev.fediim.anysdui.validation.catalog.RcCatalog
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

fun loadBookingGenerator(): A2uiGenerator {
    val basicCatalogJson =
        Json.parseToJsonElement(resourceText("/compose-basic-catalog.json")).jsonObject
    val declared = (basicCatalogJson["protocolVersion"] as? JsonPrimitive)?.content
    val basicCatalog =
        RcCatalog.fromJson(
            basicCatalogJson,
            protocolVersion = if (declared.isNullOrEmpty()) "1.0" else null,
        )
    return A2uiGenerator(
        catalogs = listOf(CatalogConfig(basicCatalog)),
        inferenceFormatFactory = SemanticSpecFormatFactory(),
    )
}

private fun resourceText(path: String): String =
    requireNotNull(BookingSession::class.java.getResourceAsStream(path)) {
            "Missing classpath resource $path"
        }
        .bufferedReader()
        .use { it.readText() }

fun Application.bookingAgentModule(
    generator: A2uiGenerator = loadBookingGenerator(),
    modelChoice: ModelChoice = selectBookingModel(System.getenv()),
    limits: AgentLimits = AgentLimits(),
) {
    install(WebSockets)
    routing {
        webSocket("/chat") {
            var session: BookingSession? = null
            for (frame in incoming) {
                val text = (frame as? Frame.Text)?.readText() ?: continue
                val clientFrame = decodeClientFrame(text)
                if (clientFrame == null) {
                    send(Frame.Text(encodeServerFrame(ServerFrame.Error("Unreadable frame"))))
                    continue
                }
                val reply =
                    try {
                        when (clientFrame) {
                            is ClientFrame.Hello -> {
                                session =
                                    BookingSession(
                                        generator = generator,
                                        model = modelChoice.model,
                                        capabilitiesJson = clientFrame.capabilities.toString(),
                                        limits = limits,
                                    )
                                ServerFrame.Bot(
                                    parts =
                                        listOf(
                                            BotPart.Text(
                                                "Welcome to A2UI Restaurant Booking! Ask for restaurants (e.g. \"Top 3 Chinese restaurants in New York\")."
                                            )
                                        ),
                                    model = modelChoice.description,
                                )
                            }
                            is ClientFrame.User -> {
                                val active =
                                    session
                                        ?: return@webSocket send(
                                            Frame.Text(
                                                encodeServerFrame(
                                                    ServerFrame.Error("Send Hello first")
                                                )
                                            )
                                        )
                                ServerFrame.Bot(
                                    parts = active.onUserText(clientFrame.text).toWireParts(),
                                    model = modelChoice.description,
                                )
                            }
                            is ClientFrame.ActionTaken -> {
                                val active =
                                    session
                                        ?: return@webSocket send(
                                            Frame.Text(
                                                encodeServerFrame(
                                                    ServerFrame.Error("Send Hello first")
                                                )
                                            )
                                        )
                                ServerFrame.Bot(
                                    parts = active.onAction(clientFrame.action).toWireParts(),
                                    model = modelChoice.description,
                                )
                            }
                        }
                    } catch (e: Exception) {
                        ServerFrame.Error("Booking agent error: ${e.message}")
                    }
                send(Frame.Text(encodeServerFrame(reply)))
            }
        }
    }
}

private fun List<ResponsePart>.toWireParts(): List<BotPart> = map { part ->
    when (part) {
        is TextPart -> BotPart.Text(part.text)
        is A2uiPart ->
            BotPart.A2ui(
                part.a2ui.map { msg ->
                    A2uiJson.encodeToJsonElement(A2uiMessageSerializer, msg).jsonObject
                }
            )
    }
}

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8091
    val choice = selectBookingModel(System.getenv())
    val generator = loadBookingGenerator()
    println("Starting booking-server agent on ws://0.0.0.0:$port/chat using ${choice.description}")
    embeddedServer(CIO, port = port) { bookingAgentModule(generator, choice) }
        .start(wait = true)
}
