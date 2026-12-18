package dev.fediim.anysdui.sample.thai.agent

import dev.fediim.anysdui.agent.format.callsyntax.CallSyntaxFormatFactory
import dev.fediim.anysdui.agent.format.callsyntax.CallSyntaxOptions
import dev.fediim.anysdui.agent.parser.A2uiParseException
import dev.fediim.anysdui.agent.parser.A2uiPart
import dev.fediim.anysdui.agent.processor.A2uiGenerator
import dev.fediim.anysdui.agent.processor.A2uiRendererCapabilities
import dev.fediim.anysdui.agent.processor.CatalogConfig
import dev.fediim.anysdui.agent.validation.A2uiValidationException
import dev.fediim.anysdui.agent.validation.toPromptText
import dev.fediim.anysdui.protocol.A2uiJson
import dev.fediim.anysdui.protocol.A2uiMessageSerializer
import dev.fediim.anysdui.protocol.AnysduiPlatform
import dev.fediim.anysdui.validation.catalog.RcCatalog
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.builtins.ListSerializer

data class BenchmarkRow(
    val scenario: String,
    val callSyntaxPromptTokens: Int,
    val rawPromptTokens: Int,
    val callSyntaxOutputTokens: Int,
    val rawOutputTokens: Int,
    val callSyntaxLatencyMs: Long,
    val rawLatencyMs: Long,
    val tokenReductionFactor: Double,
)

/**
 * Benchmarks AnySDUI's pruned Material 3 `CallSyntaxFormatFactory` against full-catalog raw A2UI
 * `DirectJson` on the exact bespoke UI scenarios from Firebase After Hours #28.
 */
object ThaiBenchmark {
    suspend fun run(
        material3Catalog: RcCatalog,
        customCatalog: RcCatalog,
        capabilitiesJson: String,
        env: Map<String, String> = System.getenv(),
    ): List<BenchmarkRow> {
        val capabilities = A2uiRendererCapabilities.fromJson(capabilitiesJson)
        val prunedM3 = pruneMaterial3Catalog(material3Catalog)
        val callGen =
            A2uiGenerator(
                catalogs = listOf(CatalogConfig(prunedM3), CatalogConfig(customCatalog)),
                inferenceFormatFactory =
                    CallSyntaxFormatFactory(
                        referencedDocuments = material3ReferencedDocuments(),
                        designGuides = DEFAULT_THAI_DESIGN_GUIDES,
                        platform = AnysduiPlatform.ANDROID,
                        options =
                            CallSyntaxOptions(
                                surfaceId = "bench_call",
                                catalogId = ThaiFoodCatalog.MATERIAL3_CATALOG_ID,
                            ),
                    ),
            )
        val rawGen =
            A2uiGenerator(
                catalogs = listOf(CatalogConfig(material3Catalog), CatalogConfig(customCatalog)),
            )
        val callProc = callGen.createProcessor(capabilities)
        val rawProc = rawGen.createProcessor(capabilities)

        val domainData =
            "\n\n[Thai Recipes]\n${ThaiFoodCatalog.recipesJson()}" +
                "\n\n[London Thai Restaurants]\n${ThaiFoodCatalog.restaurantsJson()}"
        val callSystemPrompt =
            "${callProc.promptSnippet}\n\n$THAI_KITCHEN_DOMAIN_INSTRUCTIONS$domainData"
        val rawSystemPrompt = "${rawProc.promptSnippet}$domainData"

        val geminiKey = env["GEMINI_API_KEY"]?.takeIf { it.isNotBlank() }
        val modelId = env["GEMINI_MODEL"]?.takeIf { it.isNotBlank() } ?: DEFAULT_GEMINI_MODEL
        val client =
            if (geminiKey != null) {
                HttpClient(OkHttp) {
                    install(HttpTimeout) {
                        requestTimeoutMillis = 60_000
                        connectTimeoutMillis = 15_000
                        socketTimeoutMillis = 60_000
                    }
                }
            } else {
                null
            }

        val scenarios =
            listOf(
                "Thai Recipes (Tabs)" to "Show me some recipes for Thai food",
                "Pad Thai + Slider" to "Show me a step-by-step recipe for pad Thai",
                "Rateable (StarRating)" to "Show me a rateable recipe of pad Thai",
                "London Restaurants" to "Show me restaurants in London where I can eat pad Thai",
            )

        val offlineModel = scriptedThaiFoodModel()
        val callPromptChars = callSystemPrompt.length
        val rawPromptChars = rawSystemPrompt.length

        return try {
            coroutineScope {
                scenarios
                    .mapIndexed { idx, (label, userPrompt) ->
                        async {
                            val scenarioProc =
                                callGen.createProcessor(
                                    capabilities,
                                    CallSyntaxFormatFactory(
                                        referencedDocuments = material3ReferencedDocuments(),
                                        designGuides = DEFAULT_THAI_DESIGN_GUIDES,
                                        platform = AnysduiPlatform.ANDROID,
                                        options =
                                            CallSyntaxOptions(
                                                surfaceId = "bench_call_$idx",
                                                catalogId = ThaiFoodCatalog.MATERIAL3_CATALOG_ID,
                                            ),
                                    ),
                                )
                            val callDeferred = async {
                                val start = System.nanoTime()
                                var callOut =
                                    if (geminiKey != null && client != null) {
                                        geminiCallSyntaxModel(geminiKey, modelId, client)(
                                            callSystemPrompt,
                                            listOf(ChatTurn(Role.User, userPrompt)),
                                        )
                                    } else {
                                        offlineModel(
                                            callSystemPrompt,
                                            listOf(ChatTurn(Role.User, userPrompt)),
                                        )
                                    }
                                val callParts =
                                    try {
                                        scenarioProc.parseResponse(callOut)
                                    } catch (e: Exception) {
                                        if (geminiKey != null && client != null) {
                                            val errMsg =
                                                when (e) {
                                                    is A2uiValidationException ->
                                                        e.errors.toPromptText()
                                                    is A2uiParseException ->
                                                        e.message ?: "syntax error"
                                                    else -> e.message ?: "invalid call syntax"
                                                }
                                            val retryTurns =
                                                listOf(
                                                    ChatTurn(Role.User, userPrompt),
                                                    ChatTurn(Role.Assistant, callOut),
                                                    ChatTurn(
                                                        Role.User,
                                                        "Fix your <a2ui-call> output ($errMsg). Do not use Kotlin arrows (->); emit only valid <a2ui-call> blocks.",
                                                    ),
                                                )
                                            callOut =
                                                geminiCallSyntaxModel(geminiKey, modelId, client)(
                                                    callSystemPrompt,
                                                    retryTurns,
                                                )
                                            runCatching { scenarioProc.parseResponse(callOut) }
                                                .getOrDefault(emptyList())
                                        } else {
                                            throw e
                                        }
                                    }
                                val callMs = (System.nanoTime() - start) / 1_000_000
                                Triple(callOut, callParts, callMs)
                            }

                            val rawDeferred = async {
                                val rawStart = System.nanoTime()
                                val rawOut =
                                    if (geminiKey != null && client != null) {
                                        runCatching {
                                            geminiRawA2uiModel(geminiKey, modelId, client)(
                                                rawSystemPrompt,
                                                listOf(ChatTurn(Role.User, userPrompt)),
                                            )
                                        }.getOrElse { "" }
                                    } else {
                                        null
                                    }
                                val rawMs = (System.nanoTime() - rawStart) / 1_000_000
                                rawOut to rawMs
                            }

                            val (callOut, callParts, callMs) = callDeferred.await()
                            val (rawOutLive, rawMsLive) = rawDeferred.await()
                            val rawOut =
                                if (!rawOutLive.isNullOrBlank()) {
                                    rawOutLive
                                } else {
                                    val msgs =
                                        callParts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
                                    A2uiJson.encodeToString(
                                        ListSerializer(A2uiMessageSerializer),
                                        msgs,
                                    )
                                }
                            val rawMs = if (!rawOutLive.isNullOrBlank()) rawMsLive else callMs

                            val callOutTok = (callOut.length / 4).coerceAtLeast(1)
                            val rawOutTok = (rawOut.length / 4).coerceAtLeast(callOutTok)
                            BenchmarkRow(
                                scenario = label,
                                callSyntaxPromptTokens = callPromptChars / 4,
                                rawPromptTokens = rawPromptChars / 4,
                                callSyntaxOutputTokens = callOutTok,
                                rawOutputTokens = rawOutTok,
                                callSyntaxLatencyMs = callMs,
                                rawLatencyMs = rawMs,
                                tokenReductionFactor = rawOutTok.toDouble() / callOutTok.toDouble(),
                            )
                        }
                    }
                    .awaitAll()
            }
        } finally {
            client?.close()
        }
    }

    /** Formats benchmark results as a native Material 3 `<a2ui-call>` surface. */
    fun toCallSyntax(
        rows: List<BenchmarkRow>,
        isLive: Boolean,
        surfaceId: String = "bench_result",
    ): String {
        val avgReduction = rows.map { it.tokenReductionFactor }.average()
        val avgCallPrompt = rows.firstOrNull()?.callSyntaxPromptTokens ?: 0
        val avgRawPrompt = rows.firstOrNull()?.rawPromptTokens ?: 0
        val avgCallOut = rows.map { it.callSyntaxOutputTokens }.average().toInt()
        val avgRawOut = rows.map { it.rawOutputTokens }.average().toInt()
        val avgCallMs = rows.map { it.callSyntaxLatencyMs }.average().toLong()
        val avgRawMs = rows.map { it.rawLatencyMs }.average().toLong()
        val modeLabel =
            if (isLive) "Live Gemini comparison" else "Offline compiler & token comparison"

        val cards =
            rows.joinToString("\n") { r ->
                """
                M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 6)) {
                  M3ListItem(
                    headlineContent = { Text("${r.scenario}") },
                    supportingContent = { Text("CallSyntax: ${r.callSyntaxOutputTokens} tok (${r.callSyntaxLatencyMs} ms) vs Raw A2UI: ${r.rawOutputTokens} tok (${r.rawLatencyMs} ms) · ${String.format("%.1fx", r.tokenReductionFactor)} smaller") }
                  )
                }
                """.trimIndent()
            }

        return """
            <a2ui-call>
            Surface(surfaceId = "$surfaceId", catalogId = "${ThaiFoodCatalog.MATERIAL3_CATALOG_ID}") {
              Column {
                M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 8)) {
                  M3ListItem(
                    headlineContent = { Text("CallSyntax vs Raw A2UI Benchmark") },
                    supportingContent = { Text("$modeLabel · Prompt: $avgCallPrompt vs $avgRawPrompt tok · Avg Output: $avgCallOut vs $avgRawOut tok (${String.format("%.1fx", avgReduction)} smaller) · Avg Latency: ${avgCallMs} ms vs ${avgRawMs} ms") }
                  )
                }
                $cards
              }
            }
            </a2ui-call>
        """.trimIndent()
    }
}
