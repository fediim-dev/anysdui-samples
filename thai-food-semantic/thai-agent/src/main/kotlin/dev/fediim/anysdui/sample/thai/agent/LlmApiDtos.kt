package dev.fediim.anysdui.sample.thai.agent

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val LlmJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

// --- Google Gemini GenerateContent / SSE Streaming DTOs ---

@Serializable
internal data class GeminiGenerateRequest(
    val systemInstruction: GeminiContent,
    val contents: List<GeminiContent>,
    val generationConfig: GeminiGenerationConfig,
)

@Serializable
internal data class GeminiContent(
    val role: String? = null,
    val parts: List<GeminiPart>,
)

@Serializable
internal data class GeminiPart(
    val text: String? = null,
)

@Serializable
internal data class GeminiGenerationConfig(
    val temperature: Double = 0.2,
    val maxOutputTokens: Int = 8192,
    val responseMimeType: String? = null,
    val thinkingConfig: GeminiThinkingConfig? = null,
)

@Serializable
internal data class GeminiThinkingConfig(
    val thinkingBudget: Int? = null,
    val thinkingLevel: String? = null,
)

@Serializable
internal data class GeminiGenerateResponse(
    val candidates: List<GeminiCandidate> = emptyList(),
) {
    fun joinedText(): String =
        candidates
            .firstOrNull()
            ?.content
            ?.parts
            ?.mapNotNull { it.text }
            ?.joinToString("")
            .orEmpty()
}

@Serializable
internal data class GeminiCandidate(
    val content: GeminiContent? = null,
)

// --- Anthropic Messages API DTOs ---

@Serializable
internal data class ClaudeMessageRequest(
    val model: String,
    @SerialName("max_tokens") val maxTokens: Int = 4096,
    val system: String,
    val messages: List<ClaudeMessage>,
)

@Serializable
internal data class ClaudeMessage(
    val role: String,
    val content: String,
)

@Serializable
internal data class ClaudeMessageResponse(
    val content: List<ClaudeContentBlock> = emptyList(),
) {
    fun joinedText(): String =
        content
            .filter { it.type == "text" }
            .mapNotNull { it.text }
            .joinToString("")
}

@Serializable
internal data class ClaudeContentBlock(
    val type: String,
    val text: String? = null,
)
