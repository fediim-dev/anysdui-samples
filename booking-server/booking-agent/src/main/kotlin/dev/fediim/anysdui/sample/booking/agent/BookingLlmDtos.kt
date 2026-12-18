package dev.fediim.anysdui.sample.booking.agent

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val BookingLlmJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    classDiscriminator = "type"
}

// --- Google Gemini GenerateContent DTOs ---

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
    val maxOutputTokens: Int = 1024,
    val responseMimeType: String? = "application/json",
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
    @SerialName("max_tokens") val maxTokens: Int = 2048,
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

// --- Typed ScreenSpec DTOs for scripted offline booking responses ---

@Serializable
internal data class BookingContextPayload(
    val restaurantName: String? = null,
    val address: String? = null,
    val partySize: String? = null,
    val reservationDate: String? = null,
    val reservationTime: String? = null,
    val dietary: String? = null,
)

@Serializable
internal data class ScreenSpecDto(
    val title: String,
    val kind: String,
    val sections: List<ScreenSectionDto>,
)

@Serializable
internal sealed interface ScreenSectionDto {
    @Serializable
    @SerialName("header")
    data class Header(
        val title: String,
        val subtitle: String,
        val icon: String? = null,
        val badge: String? = null,
    ) : ScreenSectionDto

    @Serializable
    @SerialName("fields")
    data class Fields(val fields: List<FormFieldDto>) : ScreenSectionDto

    @Serializable
    @SerialName("list")
    data class ItemList(
        val dataPath: String,
        val titlePath: String,
        val subtitlePath: String,
        val trailingAction: String? = null,
        val sampleItems: List<ListItemDto>,
    ) : ScreenSectionDto

    @Serializable
    @SerialName("actions")
    data class Actions(val items: List<ActionItemDto>) : ScreenSectionDto
}

@Serializable
internal data class FormFieldDto(
    val id: String,
    val label: String,
    val kind: String,
    val placeholder: String,
    val required: Boolean,
)

@Serializable
internal data class ListItemDto(
    val title: String,
    val subtitle: String,
)

@Serializable
internal data class ActionItemDto(
    val label: String,
    val emphasis: String,
    val submitsForm: Boolean,
)
