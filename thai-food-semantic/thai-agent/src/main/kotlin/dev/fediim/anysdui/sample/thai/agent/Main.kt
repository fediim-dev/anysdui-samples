package dev.fediim.anysdui.sample.thai.agent

import dev.fediim.anysdui.agent.AgentLimits
import dev.fediim.anysdui.agent.format.callsyntax.CallSyntaxFormatFactory
import dev.fediim.anysdui.agent.format.callsyntax.CallSyntaxOptions
import dev.fediim.anysdui.agent.parser.A2uiPart
import dev.fediim.anysdui.agent.parser.ResponsePart
import dev.fediim.anysdui.agent.parser.TextPart
import dev.fediim.anysdui.agent.processor.A2uiGenerator
import dev.fediim.anysdui.agent.processor.A2uiRendererCapabilities
import dev.fediim.anysdui.agent.processor.CatalogConfig
import dev.fediim.anysdui.protocol.A2uiJson
import dev.fediim.anysdui.protocol.A2uiMessageSerializer
import dev.fediim.anysdui.protocol.AnysduiPlatform
import dev.fediim.anysdui.sample.thai.wire.BotPart
import dev.fediim.anysdui.sample.thai.wire.ClientFrame
import dev.fediim.anysdui.sample.thai.wire.ServerFrame
import dev.fediim.anysdui.sample.thai.wire.TurnMetrics
import dev.fediim.anysdui.sample.thai.wire.decodeClientFrame
import dev.fediim.anysdui.sample.thai.wire.encodeServerFrame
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
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

fun loadCatalog(path: String): RcCatalog {
    val catalogJson = Json.parseToJsonElement(resourceText(path)).jsonObject
    val declared = (catalogJson["protocolVersion"] as? JsonPrimitive)?.content
    return RcCatalog.fromJson(
        catalogJson,
        protocolVersion = if (declared.isNullOrEmpty()) "1.0" else null,
    )
}

fun loadThaiGenerator(): A2uiGenerator {
    val material3Catalog = pruneMaterial3Catalog(loadCatalog("/catalog-material3.json"))
    val customCatalog = loadCatalog("/thai-custom-catalog.json")
    return A2uiGenerator(
        catalogs = listOf(CatalogConfig(material3Catalog), CatalogConfig(customCatalog)),
        inferenceFormatFactory =
            CallSyntaxFormatFactory(
                referencedDocuments = material3ReferencedDocuments(),
                designGuides = DEFAULT_THAI_DESIGN_GUIDES,
                platform = AnysduiPlatform.ANDROID,
                options = CallSyntaxOptions(catalogId = ThaiFoodCatalog.MATERIAL3_CATALOG_ID),
            ),
    )
}

private fun resourceText(path: String): String =
    requireNotNull(ThaiFoodSession::class.java.getResourceAsStream(path)) {
            "Missing classpath resource $path"
        }
        .bufferedReader()
        .use { it.readText() }

fun Application.thaiAgentModule(
    generator: A2uiGenerator = loadThaiGenerator(),
    modelChoice: ModelChoice = selectThaiModel(System.getenv()),
    limits: AgentLimits = AgentLimits(),
) {
    val fullMaterial3Catalog = loadCatalog("/catalog-material3.json")
    val customCatalog = loadCatalog("/thai-custom-catalog.json")
    val benchCounter = AtomicInteger(1)
    install(WebSockets)
    routing {
        webSocket("/chat") {
            var session: ThaiFoodSession? = null
            var clientCapsJson = ""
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
                                clientCapsJson = clientFrame.capabilities.toString()
                                session =
                                    ThaiFoodSession(
                                        generator = generator,
                                        model = modelChoice.model,
                                        capabilitiesJson = clientCapsJson,
                                        limits = limits,
                                        streamingModel = modelChoice.streamingModel,
                                    )
                                ServerFrame.Bot(
                                    parts =
                                        listOf(
                                            BotPart.Text(
                                                "Welcome to AnySDUI Thai Kitchen (CallSyntax + Material 3 + DesignGuides)! Try \"London restaurants\", \"Thai recipes\", \"Step-by-step Pad Thai\", \"Pad Thai video\", \"Rateable Pad Thai\", or \"Benchmark\"."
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
                                if (clientFrame.text.lowercase().contains("benchmark")) {
                                    val startNs = System.nanoTime()
                                    val rows =
                                        ThaiBenchmark.run(
                                            material3Catalog = fullMaterial3Catalog,
                                            customCatalog = customCatalog,
                                            capabilitiesJson = clientCapsJson,
                                        )
                                    val isLive =
                                        !System.getenv("GEMINI_API_KEY").isNullOrBlank()
                                    val benchId = "bench_result_${benchCounter.getAndIncrement()}"
                                    val callText =
                                        ThaiBenchmark.toCallSyntax(rows, isLive, surfaceId = benchId)
                                    val proc =
                                        generator.createProcessor(
                                            A2uiRendererCapabilities.fromJson(
                                                clientCapsJson,
                                                limits,
                                            ),
                                            CallSyntaxFormatFactory(
                                                referencedDocuments = material3ReferencedDocuments(),
                                                options =
                                                    CallSyntaxOptions(
                                                        surfaceId = benchId,
                                                        catalogId = ThaiFoodCatalog.MATERIAL3_CATALOG_ID,
                                                    )
                                            ),
                                        )
                                    val parts = proc.parseResponse(callText)
                                    val totalMs = (System.nanoTime() - startNs) / 1_000_000
                                    ServerFrame.Bot(
                                        parts = parts.toBotParts(),
                                        model = modelChoice.description,
                                        metrics =
                                            TurnMetrics(
                                                format = "Benchmark",
                                                latencyMs = totalMs,
                                                promptTokensApprox =
                                                    rows.firstOrNull()?.callSyntaxPromptTokens ?: 0,
                                                outputTokensApprox =
                                                    rows.map { it.callSyntaxOutputTokens }.average().toInt(),
                                                synthesizedMessages =
                                                    parts.filterIsInstance<A2uiPart>().sumOf {
                                                        it.a2ui.size
                                                    },
                                            ),
                                    )
                                } else if (clientFrame.streaming) {
                                    val res =
                                        active.onUserTextStreaming(clientFrame.text) { chunkParts, _ ->
                                            send(
                                                Frame.Text(
                                                    encodeServerFrame(
                                                        ServerFrame.BotChunk(
                                                            parts = chunkParts.toBotParts(),
                                                            isFinal = false,
                                                            model = modelChoice.description,
                                                        )
                                                    )
                                                )
                                            )
                                        }
                                    ServerFrame.BotChunk(
                                        parts = emptyList(),
                                        isFinal = true,
                                        model = modelChoice.description,
                                        metrics = res.metrics,
                                    )
                                } else {
                                    val res = active.onUserText(clientFrame.text)
                                    ServerFrame.Bot(
                                        parts = res.parts.toBotParts(),
                                        model = modelChoice.description,
                                        metrics = res.metrics,
                                    )
                                }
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
                                if (clientFrame.streaming) {
                                    val res =
                                        active.onActionStreaming(clientFrame.action) { chunkParts, _ ->
                                            send(
                                                Frame.Text(
                                                    encodeServerFrame(
                                                        ServerFrame.BotChunk(
                                                            parts = chunkParts.toBotParts(),
                                                            isFinal = false,
                                                            model = modelChoice.description,
                                                        )
                                                    )
                                                )
                                            )
                                        }
                                    ServerFrame.BotChunk(
                                        parts = emptyList(),
                                        isFinal = true,
                                        model = modelChoice.description,
                                        metrics = res.metrics,
                                    )
                                } else {
                                    val res = active.onAction(clientFrame.action)
                                    ServerFrame.Bot(
                                        parts = res.parts.toBotParts(),
                                        model = modelChoice.description,
                                        metrics = res.metrics,
                                    )
                                }
                            }
                        }
                    } catch (e: Exception) {
                        ServerFrame.Error("Agent failed: ${e.message ?: e::class.simpleName}")
                    }
                send(Frame.Text(encodeServerFrame(reply)))
            }
        }
    }
}

private fun List<ResponsePart>.toBotParts(): List<BotPart> = map { part ->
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
    val port = System.getenv("THAI_AGENT_PORT")?.toIntOrNull() ?: 8092
    val choice = selectThaiModel(System.getenv())
    println("Starting thai-agent on ws://0.0.0.0:$port/chat using ${choice.description}")
    embeddedServer(CIO, host = "0.0.0.0", port = port) {
        thaiAgentModule(modelChoice = choice)
    }.start(wait = true)
}
