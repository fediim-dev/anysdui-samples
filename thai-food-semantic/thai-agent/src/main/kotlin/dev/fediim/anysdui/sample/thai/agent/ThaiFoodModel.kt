package dev.fediim.anysdui.sample.thai.agent

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readLine
import java.io.IOException
import kotlinx.coroutines.delay

enum class Role {
    User,
    Assistant,
}

data class ChatTurn(val role: Role, val text: String)

typealias ThaiModel = suspend (systemPrompt: String, turns: List<ChatTurn>) -> String

typealias ThaiStreamingModel =
    suspend (systemPrompt: String, turns: List<ChatTurn>, onChunk: suspend (String) -> Unit) -> String

class ModelCallException(message: String) : RuntimeException(message)

class ModelChoice(
    val description: String,
    val model: ThaiModel,
    val streamingModel: ThaiStreamingModel = chunkedFallbackStreamingModel(model),
)

internal const val DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite"
internal const val DEFAULT_CLAUDE_MODEL = "claude-haiku-5-5"
private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val ANTHROPIC_URL = "https://api.anthropic.com/v1/messages"
private const val ANTHROPIC_VERSION = "2026-10-21"
private const val ATTEMPTS = 3

/** Adapts any batch [ThaiModel] to [ThaiStreamingModel] by slicing its response into chunks. */
fun chunkedFallbackStreamingModel(
    model: ThaiModel,
    chunkSize: Int = 80,
    delayMs: Long = 0L,
): ThaiStreamingModel = { systemPrompt, turns, onChunk ->
    val full = model(systemPrompt, turns)
    var offset = 0
    while (offset < full.length) {
        val end = (offset + chunkSize).coerceAtMost(full.length)
        onChunk(full.substring(offset, end))
        offset = end
        if (delayMs > 0L && offset < full.length) delay(delayMs)
    }
    full
}

/**
 * Calls the Google Gemini GenerateContent REST API (`GEMINI_API_KEY`) with minimal thinking to
 * emit concise Compose-style `<a2ui-call>...</a2ui-call>` Material 3 UIs.
 */
fun geminiCallSyntaxModel(apiKey: String, modelId: String, client: HttpClient): ThaiModel =
    { systemPrompt, turns ->
        callGemini(
            apiKey = apiKey,
            modelId = modelId,
            client = client,
            systemPrompt = systemPrompt,
            turns = turns,
            jsonMode = false,
            maxOutputTokens = 8192,
        )
    }

/** Calls Gemini in JSON mode (used for `SemanticSpec` comparison). */
fun geminiSemanticModel(apiKey: String, modelId: String, client: HttpClient): ThaiModel =
    { systemPrompt, turns ->
        callGemini(
            apiKey = apiKey,
            modelId = modelId,
            client = client,
            systemPrompt = systemPrompt,
            turns = turns,
            jsonMode = true,
            maxOutputTokens = 4096,
        )
    }

/** Calls Gemini for raw A2UI DirectJson (used by [ThaiBenchmark] baseline comparison). */
fun geminiRawA2uiModel(apiKey: String, modelId: String, client: HttpClient): ThaiModel =
    { systemPrompt, turns ->
        callGemini(
            apiKey = apiKey,
            modelId = modelId,
            client = client,
            systemPrompt = systemPrompt,
            turns = turns,
            jsonMode = false,
            maxOutputTokens = 8192,
        )
    }

/**
 * Streams token deltas from Google Gemini's SSE endpoint (`streamGenerateContent?alt=sse`) so
 * AnySDUI's `CallSyntaxParser` can progressively build and emit Material 3 UI components.
 */
fun geminiCallSyntaxStreamingModel(
    apiKey: String,
    modelId: String,
    client: HttpClient,
): ThaiStreamingModel = { systemPrompt, turns, onChunk ->
    val body = encodeGeminiRequest(modelId, systemPrompt, turns, jsonMode = false, maxOutputTokens = 8192)
    val url = "$GEMINI_BASE_URL/$modelId:streamGenerateContent?alt=sse&key=$apiKey"
    val full = StringBuilder()
    client.preparePost(url) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.execute { response ->
        if (!response.status.isSuccess()) {
            throw ModelCallException("Gemini stream answered HTTP ${response.status.value}")
        }
        val channel = response.bodyAsChannel()
        while (!channel.isClosedForRead) {
            val line = channel.readLine() ?: break
            if (!line.startsWith("data:")) continue
            val payload = line.removePrefix("data:").trim()
            if (payload.isEmpty() || payload == "[DONE]") continue
            val delta =
                runCatching {
                    LlmJson.decodeFromString<GeminiGenerateResponse>(payload).joinedText()
                }.getOrDefault("")
            if (delta.isNotEmpty()) {
                full.append(delta)
                onChunk(delta)
            }
        }
    }
    full.toString()
}

private fun encodeGeminiRequest(
    modelId: String,
    systemPrompt: String,
    turns: List<ChatTurn>,
    jsonMode: Boolean,
    maxOutputTokens: Int,
): String {
    val thinking =
        if (modelId.contains("3.8")) GeminiThinkingConfig(thinkingBudget = 0)
        else GeminiThinkingConfig(thinkingLevel = "minimal")
    val request =
        GeminiGenerateRequest(
            systemInstruction = GeminiContent(parts = listOf(GeminiPart(text = systemPrompt))),
            contents =
                turns.map { turn ->
                    GeminiContent(
                        role = if (turn.role == Role.User) "user" else "model",
                        parts = listOf(GeminiPart(text = turn.text)),
                    )
                },
            generationConfig =
                GeminiGenerationConfig(
                    temperature = 0.2,
                    maxOutputTokens = maxOutputTokens,
                    responseMimeType = if (jsonMode) "application/json" else null,
                    thinkingConfig = thinking,
                ),
        )
    return LlmJson.encodeToString(GeminiGenerateRequest.serializer(), request)
}

private suspend fun callGemini(
    apiKey: String,
    modelId: String,
    client: HttpClient,
    systemPrompt: String,
    turns: List<ChatTurn>,
    jsonMode: Boolean,
    maxOutputTokens: Int,
): String {
    val body = encodeGeminiRequest(modelId, systemPrompt, turns, jsonMode, maxOutputTokens)
    val url = "$GEMINI_BASE_URL/$modelId:generateContent?key=$apiKey"
    val raw =
        postWithRetry("Gemini") {
            client.post(url) {
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }
    return LlmJson.decodeFromString<GeminiGenerateResponse>(raw).joinedText()
}

/** Calls Anthropic Messages API (`ANTHROPIC_API_KEY`) as an alternate server model. */
fun claudeModel(apiKey: String, modelId: String, client: HttpClient): ThaiModel =
    { systemPrompt, turns ->
        val request =
            ClaudeMessageRequest(
                model = modelId,
                maxTokens = 4096,
                system = systemPrompt,
                messages = turns.map { ClaudeMessage(role = it.role.name.lowercase(), content = it.text) },
            )
        val raw =
            postWithRetry("Claude") {
                client.post(ANTHROPIC_URL) {
                    header("x-api-key", apiKey)
                    header("anthropic-version", ANTHROPIC_VERSION)
                    contentType(ContentType.Application.Json)
                    setBody(LlmJson.encodeToString(ClaudeMessageRequest.serializer(), request))
                }
            }
        LlmJson.decodeFromString<ClaudeMessageResponse>(raw).joinedText()
    }

private suspend fun postWithRetry(
    provider: String,
    call: suspend () -> HttpResponse,
): String {
    var failure: Exception? = null
    for (attempt in 1..ATTEMPTS) {
        try {
            val response = call()
            if (response.status.isSuccess()) return response.bodyAsText()
            failure = ModelCallException("$provider answered HTTP ${response.status.value}")
            val retryable = response.status.value == 429 || response.status.value >= 500
            if (!retryable) break
        } catch (e: IOException) {
            failure = ModelCallException("$provider could not be reached: ${e::class.simpleName}")
        }
        if (attempt < ATTEMPTS) delay(500L * attempt)
    }
    throw failure!!
}

fun selectThaiModel(env: Map<String, String>): ModelChoice {
    val client =
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                requestTimeoutMillis = 60_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 60_000
            }
        }
    val geminiKey = env["GEMINI_API_KEY"]?.takeIf { it.isNotBlank() }
    if (geminiKey != null) {
        val modelId = env["GEMINI_MODEL"]?.takeIf { it.isNotBlank() } ?: DEFAULT_GEMINI_MODEL
        return ModelChoice(
            description = "Gemini ($modelId · CallSyntax)",
            model = geminiCallSyntaxModel(geminiKey, modelId, client),
            streamingModel = geminiCallSyntaxStreamingModel(geminiKey, modelId, client),
        )
    }
    val claudeKey = env["ANTHROPIC_API_KEY"]?.takeIf { it.isNotBlank() }
    if (claudeKey != null) {
        val modelId = env["AI_CLAUDE_MODEL"]?.takeIf { it.isNotBlank() } ?: DEFAULT_CLAUDE_MODEL
        return ModelChoice("Claude ($modelId · CallSyntax)", claudeModel(claudeKey, modelId, client))
    }
    val offline = scriptedThaiFoodModel()
    return ModelChoice(
        description = "Scripted Offline (CallSyntax)",
        model = offline,
        streamingModel = chunkedFallbackStreamingModel(offline, chunkSize = 70, delayMs = 20L),
    )
}
