package dev.fediim.anysdui.sample.booking.ondevice

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.RepetitionPenaltyConfig
import com.google.ai.edge.litertlm.ResponseFormat
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

data class OnDeviceOutput(val text: String, val totalMs: Long, val tokens: Int?)

interface BookingEngine {
    val name: String

    suspend fun open(log: (String) -> Unit): String

    suspend fun generate(
        system: String,
        user: String,
        responseSchema: String? = null,
        onProgress: (String) -> Unit = {},
    ): OnDeviceOutput

    fun close() {}
}

private const val TEMPERATURE = 0.2
private const val MAX_OUTPUT_TOKENS = 512

/** On-device Gemini Nano through AICore (ML Kit GenAI Prompt API). */
class NanoBookingEngine : BookingEngine {
    override val name = "gemini-nano"
    private lateinit var model: GenerativeModel

    override suspend fun open(log: (String) -> Unit): String {
        model = Generation.getClient()
        when (val status = model.checkStatus()) {
            FeatureStatus.UNAVAILABLE ->
                error("AICore reports Gemini Nano UNAVAILABLE on this device")
            FeatureStatus.DOWNLOADABLE,
            FeatureStatus.DOWNLOADING -> {
                model.download().collect { event -> log("download: $event") }
            }
            FeatureStatus.AVAILABLE -> Unit
            else -> error("Unknown feature status $status")
        }
        model.warmup()
        return "model=${model.getBaseModelName()} tokenLimit=${model.getTokenLimit()}"
    }

    private fun request(system: String, user: String) =
        generateContentRequest(TextPart("$system\n\nRequest: $user")) {
            temperature = TEMPERATURE.toFloat()
            topK = 40
            maxOutputTokens = MAX_OUTPUT_TOKENS
        }

    override suspend fun generate(
        system: String,
        user: String,
        responseSchema: String?,
        onProgress: (String) -> Unit,
    ): OnDeviceOutput {
        val req = request(system, user)
        val tokens = model.countTokens(req).totalTokens
        onProgress("Gemini Nano: counting tokens=$tokens, streaming...")
        val text = StringBuilder()
        val start = System.nanoTime()
        var firstLogged = false
        var lastReported = 0
        model.generateContentStream(req).collect { chunk ->
            val piece = chunk.candidates.firstOrNull()?.text.orEmpty()
            text.append(piece)
            val elapsedMs = (System.nanoTime() - start) / 1_000_000
            if (!firstLogged && text.isNotEmpty()) {
                firstLogged = true
                onProgress("Gemini Nano: first token in ${elapsedMs} ms")
            } else if (text.length - lastReported >= 120) {
                lastReported = text.length
                onProgress("Gemini Nano: streaming ${text.length} chars (${elapsedMs} ms)")
            }
        }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        onProgress("Gemini Nano: done (${text.length} chars in ${elapsedMs} ms)")
        return OnDeviceOutput(text.toString(), elapsedMs, tokens)
    }

    override fun close() {
        if (::model.isInitialized) model.close()
    }
}

/**
 * On-device Gemma `.litertlm` model through LiteRT-LM with eval optimizations (`semantic_c`):
 * - NPU -> GPU -> CPU backend selection
 * - `ThinkingConfig(enableThinking = false)` so Gemma 4 skips thinking tokens
 * - `ResponseFormat.json(responseSchema)` constrained decoding when a JSON Schema is provided
 */
class LiteRtBookingEngine(
    private val modelFile: File,
    private val cacheDir: File,
    private val nativeLibraryDir: String? = null,
    override val name: String = "gemma-4",
) : BookingEngine {
    private lateinit var engine: Engine

    override suspend fun open(log: (String) -> Unit): String =
        withContext(Dispatchers.IO) {
            require(modelFile.canRead()) { "No readable model at $modelFile" }
            val candidates =
                listOf(
                    "NPU" to {
                        if (nativeLibraryDir != null) Backend.NPU(nativeLibraryDir)
                        else Backend.NPU()
                    },
                    "GPU" to { Backend.GPU() },
                    "CPU" to { Backend.CPU() },
                )
            val failures = mutableListOf<String>()
            var chosen = ""
            for ((label, makeBackend) in candidates) {
                try {
                    engine = start(makeBackend())
                    chosen = label
                    break
                } catch (e: Exception) {
                    failures += "$label: ${e.message}"
                    log("$label backend unavailable: ${e.message}")
                }
            }
            check(chosen.isNotEmpty()) {
                "LiteRT-LM failed on all backends (${failures.joinToString("; ")})"
            }
            "model=${modelFile.name} backend=$chosen (constrained+no-think)"
        }

    private fun start(backend: Backend): Engine =
        Engine(
                EngineConfig(
                    modelPath = modelFile.path,
                    backend = backend,
                    maxNumTokens = MAX_CONTEXT_TOKENS,
                    cacheDir = cacheDir.path,
                )
            )
            .also { it.initialize() }

    override suspend fun generate(
        system: String,
        user: String,
        responseSchema: String?,
        onProgress: (String) -> Unit,
    ): OnDeviceOutput =
        withContext(Dispatchers.IO) {
            val useConstraint = !responseSchema.isNullOrBlank()
            onProgress("LiteRT-LM: creating conversation (constrained=$useConstraint, no-think)...")
            val config =
                ConversationConfig(
                    systemInstruction = Contents.of(system),
                    samplerConfig =
                        SamplerConfig(topK = 40, topP = 0.95, temperature = TEMPERATURE, seed = 0),
                    maxOutputToken = MAX_OUTPUT_TOKENS,
                    thinkingConfig = ThinkingConfig(enableThinking = false),
                    enableResponseFormat = useConstraint,
                )
            val responseFormat = responseSchema?.takeIf { it.isNotBlank() }?.let { ResponseFormat.json(it) }
            val text = StringBuilder()
            val start = System.nanoTime()
            var firstLogged = false
            var lastReported = 0
            engine.createConversation(config).use { conversation ->
                onProgress("LiteRT-LM: prefilling prompt (${(system.length + user.length) / 4} est. tokens)...")
                val flow =
                    if (responseFormat != null) {
                        conversation.sendMessageAsync(
                            user,
                            repetitionPenaltyConfig = RepetitionPenaltyConfig(repetitionPenalty = 1.15f),
                            thinkingConfig = ThinkingConfig(enableThinking = false),
                            responseFormat = responseFormat,
                        )
                    } else {
                        conversation.sendMessageAsync(
                            user,
                            repetitionPenaltyConfig = RepetitionPenaltyConfig(repetitionPenalty = 1.15f),
                        )
                    }
                flow.collect { message ->
                    text.append(message.toString())
                    val elapsedMs = (System.nanoTime() - start) / 1_000_000
                    if (!firstLogged && text.isNotEmpty()) {
                        firstLogged = true
                        onProgress("LiteRT-LM: first token in ${elapsedMs} ms")
                    } else if (text.length - lastReported >= 80) {
                        lastReported = text.length
                        onProgress("LiteRT-LM: streaming ${text.length} chars (${elapsedMs} ms)")
                    }
                }
            }
            val elapsedMs = (System.nanoTime() - start) / 1_000_000
            onProgress("LiteRT-LM: finished ${text.length} chars in ${elapsedMs} ms")
            OnDeviceOutput(text.toString(), elapsedMs, null)
        }

    override fun close() {
        if (::engine.isInitialized) engine.close()
    }

    private companion object {
        /** Stays inside Tensor G6 NPU's fast cache_640 / cache_1024 / cache_1536 buckets. */
        const val MAX_CONTEXT_TOKENS = 1_536
    }
}

/**
 * Deterministic local fallback engine emitting `ScreenSpec` JSON so it exercises the exact same
 * `SemanticSpecFormatFactory` + `SemanticLayoutSynthesizer` pipeline as Gemma 4 and Gemini Nano.
 */
class ScriptedOnDeviceEngine : BookingEngine {
    override val name = "local-demo"

    override suspend fun open(log: (String) -> Unit): String = "local ScreenSpec booking engine"

    override suspend fun generate(
        system: String,
        user: String,
        responseSchema: String?,
        onProgress: (String) -> Unit,
    ): OnDeviceOutput {
        onProgress("local-demo: generating ScreenSpec...")
        val start = System.nanoTime()
        val spec =
            when {
                user.startsWith("USER_WANTS_TO_BOOK:") -> {
                    val ctx = parseJson(user.substringAfter("USER_WANTS_TO_BOOK:").trim())
                    val name =
                        ctx["restaurantName"]?.jsonPrimitive?.contentOrNull ?: "Xi'an Famous Foods"
                    val address =
                        ctx["address"]?.jsonPrimitive?.contentOrNull
                            ?: OnDeviceRestaurantCatalog.findByName(name)?.address
                            ?: "New York, NY"
                    buildBookingFormSpec(name, address)
                }
                user.startsWith("USER_SUBMITTED_BOOKING:") -> {
                    val ctx = parseJson(user.substringAfter("USER_SUBMITTED_BOOKING:").trim())
                    val name =
                        ctx["restaurantName"]?.jsonPrimitive?.contentOrNull ?: "Xi'an Famous Foods"
                    val address =
                        ctx["address"]?.jsonPrimitive?.contentOrNull
                            ?: OnDeviceRestaurantCatalog.findByName(name)?.address
                            ?: "New York, NY"
                    val partySize = ctx["partySize"]?.jsonPrimitive?.contentOrNull ?: "2"
                    val date = ctx["reservationDate"]?.jsonPrimitive?.contentOrNull ?: "2026-12-18"
                    val time = ctx["reservationTime"]?.jsonPrimitive?.contentOrNull ?: "19:00"
                    val dietary = ctx["dietary"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val code = "RES-${1000 + (name.hashCode() and 0x1FFF)}"
                    buildConfirmationSpec(name, address, partySize, "$date $time", dietary, code)
                }
                else -> {
                    val query = user.substringBefore("\n\nRestaurants").trim()
                    val restaurants = OnDeviceRestaurantCatalog.getRestaurants(query)
                    buildSearchListSpec(restaurants)
                }
            }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        return OnDeviceOutput(spec.toString(), elapsedMs, null)
    }

    private fun buildSearchListSpec(restaurants: List<Restaurant>): JsonObject {
        val title =
            if (restaurants.map { it.cuisine }.distinct().size == 1) {
                "Top ${restaurants.size} ${restaurants.first().cuisine} Restaurants"
            } else {
                "Top ${restaurants.size} Restaurants in New York"
            }
        return buildJsonObject {
            put("title", title)
            put("kind", "list")
            putJsonArray("sections") {
                add(
                    buildJsonObject {
                        put("type", "header")
                        put("title", title)
                        put("subtitle", "Tap a restaurant below to reserve a table")
                        put("icon", "")
                        put("avatarUrl", "")
                        put("badge", "${restaurants.size} found")
                    }
                )
                add(
                    buildJsonObject {
                        put("type", "list")
                        put("dataPath", "/restaurants")
                        put("titlePath", "title")
                        put("subtitlePath", "subtitle")
                        put("trailingAction", "Book Now")
                        put(
                            "sampleItems",
                            buildJsonArray {
                                restaurants.forEach { r ->
                                    add(
                                        buildJsonObject {
                                            put("title", "${r.name} · ${r.rating}")
                                            put("subtitle", "${r.address} — ${r.detail}")
                                        }
                                    )
                                }
                            },
                        )
                    }
                )
            }
        }
    }

    private fun buildBookingFormSpec(name: String, address: String): JsonObject = buildJsonObject {
        put("title", "Book a Table at $name")
        put("kind", "form")
        putJsonArray("sections") {
            add(
                buildJsonObject {
                    put("type", "header")
                    put("title", "Book a Table at $name")
                    put("subtitle", address)
                    put("icon", "")
                    put("avatarUrl", "")
                    put("badge", "Reservation")
                }
            )
            add(
                buildJsonObject {
                    put("type", "fields")
                    put(
                        "fields",
                        buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("id", "partySize")
                                    put("label", "Party Size")
                                    put("kind", "number")
                                    put("placeholder", "2")
                                    put("required", true)
                                    put("options", buildJsonArray {})
                                }
                            )
                            add(
                                buildJsonObject {
                                    put("id", "reservationDate")
                                    put("label", "Date")
                                    put("kind", "date")
                                    put("placeholder", "2026-12-18")
                                    put("required", true)
                                    put("options", buildJsonArray {})
                                }
                            )
                            add(
                                buildJsonObject {
                                    put("id", "reservationTime")
                                    put("label", "Time")
                                    put("kind", "time")
                                    put("placeholder", "19:00")
                                    put("required", true)
                                    put("options", buildJsonArray {})
                                }
                            )
                            add(
                                buildJsonObject {
                                    put("id", "dietary")
                                    put("label", "Dietary Requirements")
                                    put("kind", "text")
                                    put("placeholder", "e.g., vegetarian, nut allergy")
                                    put("required", false)
                                    put("options", buildJsonArray {})
                                }
                            )
                        },
                    )
                }
            )
            add(
                buildJsonObject {
                    put("type", "actions")
                    put(
                        "items",
                        buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("label", "Submit Reservation")
                                    put("emphasis", "primary")
                                    put("submitsForm", true)
                                    put("disabled", false)
                                    put("icon", "check")
                                }
                            )
                        },
                    )
                }
            )
        }
    }

    private fun buildConfirmationSpec(
        name: String,
        address: String,
        partySize: String,
        dateTime: String,
        dietary: String,
        code: String,
    ): JsonObject = buildJsonObject {
        put("title", "Booking Confirmed at $name")
        put("kind", "detail")
        putJsonArray("sections") {
            add(
                buildJsonObject {
                    put("type", "header")
                    put("title", "Booking Confirmed at $name")
                    put("subtitle", address)
                    put("icon", "check")
                    put("avatarUrl", "")
                    put("badge", code)
                }
            )
            add(
                buildJsonObject {
                    put("type", "list")
                    put("dataPath", "/summary")
                    put("titlePath", "title")
                    put("subtitlePath", "subtitle")
                    put(
                        "sampleItems",
                        buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("title", "Party Size")
                                    put("subtitle", "$partySize guests")
                                }
                            )
                            add(
                                buildJsonObject {
                                    put("title", "Date & Time")
                                    put("subtitle", dateTime)
                                }
                            )
                            add(
                                buildJsonObject {
                                    put("title", "Dietary Requirements")
                                    put("subtitle", dietary.ifBlank { "None specified" })
                                }
                            )
                        },
                    )
                }
            )
            add(
                buildJsonObject {
                    put("type", "actions")
                    put(
                        "items",
                        buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("label", "Find Another Restaurant")
                                    put("emphasis", "secondary")
                                    put("submitsForm", false)
                                    put("disabled", false)
                                    put("icon", "")
                                }
                            )
                        },
                    )
                }
            )
        }
    }

    private fun parseJson(raw: String): JsonObject =
        runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrDefault(JsonObject(emptyMap()))
}
