package dev.fediim.anysdui.sample.booking.agent

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import java.io.IOException
import kotlinx.coroutines.delay

enum class Role {
    User,
    Assistant,
}

data class BookingTurn(val role: Role, val text: String)

typealias BookingModel = suspend (systemPrompt: String, turns: List<BookingTurn>) -> String

class ModelCallException(message: String) : RuntimeException(message)

class ModelChoice(val description: String, val model: BookingModel)

internal const val DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite"
internal const val DEFAULT_CLAUDE_MODEL = "claude-haiku-5-5"
private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val ANTHROPIC_URL = "https://api.anthropic.com/v1/messages"
private const val ANTHROPIC_VERSION = "2026-10-21"
private const val ATTEMPTS = 3

/**
 * Calls the Google Gemini GenerateContent REST API (`GEMINI_API_KEY`) in JSON mode with minimal
 * thinking (`thinkingLevel = "minimal"`) to emit compact `ScreenSpec` JSON for `SemanticSpecFormat`.
 */
fun geminiModel(apiKey: String, modelId: String, client: HttpClient): BookingModel =
    { systemPrompt, turns ->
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
                        maxOutputTokens = 1024,
                        responseMimeType = "application/json",
                        thinkingConfig = thinking,
                    ),
            )
        val url = "$GEMINI_BASE_URL/$modelId:generateContent?key=$apiKey"
        val raw =
            postWithRetry("Gemini") {
                client.post(url) {
                    contentType(ContentType.Application.Json)
                    setBody(BookingLlmJson.encodeToString(GeminiGenerateRequest.serializer(), request))
                }
            }
        BookingLlmJson.decodeFromString<GeminiGenerateResponse>(raw).joinedText()
    }

/** Calls Anthropic Messages API (`ANTHROPIC_API_KEY`) as an alternate server model. */
fun claudeModel(apiKey: String, modelId: String, client: HttpClient): BookingModel =
    { systemPrompt, turns ->
        val request =
            ClaudeMessageRequest(
                model = modelId,
                maxTokens = 2048,
                system = systemPrompt,
                messages = turns.map { ClaudeMessage(role = it.role.name.lowercase(), content = it.text) },
            )
        val raw =
            postWithRetry("Claude") {
                client.post(ANTHROPIC_URL) {
                    header("x-api-key", apiKey)
                    header("anthropic-version", ANTHROPIC_VERSION)
                    contentType(ContentType.Application.Json)
                    setBody(BookingLlmJson.encodeToString(ClaudeMessageRequest.serializer(), request))
                }
            }
        BookingLlmJson.decodeFromString<ClaudeMessageResponse>(raw).joinedText()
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

fun selectBookingModel(
    env: Map<String, String>,
    newClient: () -> HttpClient = {
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 90_000
                requestTimeoutMillis = 90_000
            }
        }
    },
): ModelChoice {
    val geminiKey = env["GEMINI_API_KEY"]
    if (!geminiKey.isNullOrBlank()) {
        val modelId = env["GEMINI_MODEL"]?.takeIf { it.isNotBlank() } ?: DEFAULT_GEMINI_MODEL
        return ModelChoice("Gemini $modelId (semantic)", geminiModel(geminiKey, modelId, newClient()))
    }
    val anthropicKey = env["ANTHROPIC_API_KEY"]
    if (!anthropicKey.isNullOrBlank()) {
        val modelId = env["AI_CLAUDE_MODEL"]?.takeIf { it.isNotBlank() } ?: DEFAULT_CLAUDE_MODEL
        return ModelChoice("Claude $modelId (semantic)", claudeModel(anthropicKey, modelId, newClient()))
    }
    return ModelChoice("scripted booking model (semantic)", scriptedBookingModel())
}
