package dev.fediim.anysdui.sample.edgeai

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One answer: [tokens] is what the engine itself counted for the prompt, or for prompt and answer;
 * null when it has no count.
 */
class Output(val text: String, val firstChunkMs: Long, val totalMs: Long, val tokens: Int?)

interface EdgeEngine {
    val name: String

    /**
     * Makes the model ready; returns a line describing it (model, backend, limits). Throws when it
     * cannot be used.
     */
    suspend fun open(log: (String) -> Unit): String

    /** Input limit in tokens, or null when the engine states none. */
    val inputLimit: Int?

    /** The engine's own count of the prompt, or null when it cannot count before generating. */
    suspend fun countTokens(system: String, user: String): Int?

    suspend fun generate(system: String, user: String): Output

    fun close()
}

private const val TEMPERATURE = 0.2
private const val MAX_OUTPUT_TOKENS = 1024

/**
 * Gemini Nano through AICore (ML Kit GenAI Prompt API). The system text is sent first in the one
 * text part.
 */
class NanoEngine : EdgeEngine {
    override val name = "gemini-nano"
    override var inputLimit: Int? = null
    private lateinit var model: GenerativeModel

    override suspend fun open(log: (String) -> Unit): String {
        model = Generation.getClient()
        val status = model.checkStatus()
        log("checkStatus=$status (0 unavailable, 1 downloadable, 2 downloading, 3 available)")
        when (status) {
            FeatureStatus.UNAVAILABLE ->
                error("AICore reports Gemini Nano UNAVAILABLE on this device")
            FeatureStatus.DOWNLOADABLE,
            FeatureStatus.DOWNLOADING -> {
                var last = ""
                model.download().collect { event ->
                    val kind = event::class.simpleName.orEmpty()
                    if (kind != last) log("download: $event")
                    last = kind
                }
            }
            FeatureStatus.AVAILABLE -> Unit
            else -> error("Unknown feature status $status")
        }
        log("warmup")
        model.warmup()
        inputLimit = model.getTokenLimit()
        return "model=${model.getBaseModelName()} tokenLimit=$inputLimit systemPromptAvailable=${model.isSystemPromptAvailable()} " +
            "structuredOutputAvailable=${model.isStructuredOutputFeatureAvailable()}"
    }

    private fun request(system: String, user: String) =
        generateContentRequest(TextPart("$system\n\nRequest: $user")) {
            temperature = TEMPERATURE.toFloat()
            topK = 40
            maxOutputTokens = MAX_OUTPUT_TOKENS
        }

    override suspend fun countTokens(system: String, user: String): Int =
        model.countTokens(request(system, user)).totalTokens

    override suspend fun generate(system: String, user: String): Output {
        val tokens = countTokens(system, user)
        val text = StringBuilder()
        val start = System.nanoTime()
        var first = -1L
        model.generateContentStream(request(system, user)).collect { chunk ->
            if (first < 0) first = System.nanoTime()
            text.append(chunk.candidates.firstOrNull()?.text.orEmpty())
        }
        val end = System.nanoTime()
        return Output(
            text.toString(),
            (first.coerceAtLeast(start) - start) / 1_000_000,
            (end - start) / 1_000_000,
            tokens,
        )
    }

    override fun close() = model.close()
}

/**
 * A `.litertlm` model through LiteRT-LM, on the GPU, or on the CPU when the GPU engine does not
 * start.
 */
class LiteRtEngine(
    private val modelFile: File,
    private val cacheDir: File,
    private val cpuOnly: Boolean = false,
) : EdgeEngine {
    override val name = if (cpuOnly) "litert-lm-cpu" else "litert-lm"
    override val inputLimit: Int = MAX_CONTEXT_TOKENS - MAX_OUTPUT_TOKENS
    private lateinit var engine: Engine

    override suspend fun open(log: (String) -> Unit): String =
        withContext(Dispatchers.IO) {
            require(modelFile.canRead()) { "No readable model at $modelFile" }
            val backend =
                try {
                    if (cpuOnly) throw IllegalStateException("CPU was asked for")
                    engine = start(Backend.GPU())
                    "GPU"
                } catch (gpu: Exception) {
                    engine = start(Backend.CPU())
                    "CPU (GPU failed: ${gpu.message})"
                }
            "model=${modelFile.name} bytes=${modelFile.length()} backend=$backend maxNumTokens=$MAX_CONTEXT_TOKENS"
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

    override suspend fun countTokens(system: String, user: String): Int? = null

    override suspend fun generate(system: String, user: String): Output =
        withContext(Dispatchers.IO) {
            val config =
                ConversationConfig(
                    systemInstruction = Contents.of(system),
                    samplerConfig =
                        SamplerConfig(topK = 40, topP = 0.95, temperature = TEMPERATURE, seed = 0),
                    maxOutputToken = MAX_OUTPUT_TOKENS,
                )
            val text = StringBuilder()
            val start = System.nanoTime()
            var first = -1L
            engine.createConversation(config).use { conversation ->
                conversation.sendMessageAsync(user).collect { message ->
                    if (first < 0) first = System.nanoTime()
                    text.append(message.toString())
                }
                val end = System.nanoTime()
                // 0.18.0 exposes no token count to Kotlin callers; the report estimates from
                // characters.
                Output(
                    text.toString(),
                    (first.coerceAtLeast(start) - start) / 1_000_000,
                    (end - start) / 1_000_000,
                    null,
                )
            }
        }

    override fun close() = engine.close()

    private companion object {
        /** Room for the whole-catalog prompt (about 7 500 tokens) and the answer. */
        const val MAX_CONTEXT_TOKENS = 10_240
    }
}
