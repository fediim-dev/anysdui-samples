package dev.fediim.anysdui.sample.booking.ondevice

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/**
 * Verifies that every stage-pruned system prompt fits comfortably inside on-device context windows
 * (e.g., Gemini Nano's ~4,096 token budget).
 */
class BookingPromptSizeTest {
    private fun contractFile(relative: String): File =
        File(System.getProperty("user.dir")).parentFile.parentFile.resolve("contract/$relative")

    @Test
    fun stagePrunedPromptsFitOnDeviceBudget() {
        val basicCatalog =
            Json.parseToJsonElement(contractFile("catalogs/compose-basic-catalog.json").readText())
                .jsonObject
        val commonTypes =
            Json.parseToJsonElement(contractFile("a2ui/common_types.json").readText()).jsonObject
        val prompts = OnDeviceBookingPrompts(basicCatalog, commonTypes)

        for (stage in BookingStage.entries) {
            val text = prompts.systemPrompt(stage)
            val estTokens = text.length / 4
            println("booking-ondevice | $stage | ${text.length} chars | ~$estTokens tokens")
            assertTrue(
                estTokens < 3_500,
                "$stage prompt too large for on-device model: ~$estTokens tokens",
            )
        }
    }
}
