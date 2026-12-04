package dev.fediim.anysdui.sample.edgeai

import dev.fediim.anysdui.compose.basic.anysdui.generated.ComposeBasicRenderer
import dev.fediim.anysdui.runtime.SurfaceHost
import dev.fediim.anysdui.validation.CatalogRegistration
import dev.fediim.anysdui.validation.CatalogValidator
import dev.fediim.anysdui.validation.ValidationMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** Runs the app's answer-to-screen step over every recorded device answer. */
class GenerationTest {
    private val repository =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "contract/catalogs").isDirectory }

    private val catalog = File(repository, "contract/catalogs/compose-basic-catalog.json").readText()
    private val prompts =
        EdgePrompts(
            Json.parseToJsonElement(catalog).jsonObject,
            Json.parseToJsonElement(File(repository, "contract/a2ui/common_types.json").readText()).jsonObject,
            EdgePrompts.SMALL,
        )

    @Test
    fun everyAcceptedAnswerRendersWithoutStrictErrors() {
        val answers = File(repository, "edge-ai/benchmark/answers").listFiles().orEmpty().sortedBy { it.name }
        assertEquals(40, answers.size)
        var screens = 0
        var flattened = 0
        answers.forEach { file ->
            val generated = Generation.prepare(prompts::whole, file.readText())
            if (generated !is Generated.Screen) return@forEach
            screens++
            if ("flatten" in generated.repairs) flattened++
            val host =
                SurfaceHost(
                    registrations =
                        listOf(CatalogRegistration(ComposeBasicRenderer, CatalogValidator.fromJsonString(catalog))),
                    validationMode = ValidationMode.STRICT,
                )
            generated.messages.forEach(host::apply)
            assertEquals(emptyList(), host.emittedErrors.toList(), "${file.name} was accepted but STRICT refuses it")
        }
        println("generation | ${answers.size} answers | $screens screens | $flattened flattened")
        // The Pixel 11 run of 2026-12-04 (Gemini Nano, alpha04): 20 small-prompt and 20 whole-catalog
        // answers. 15 render; 14 of them only after the flatten repair, since Nano keeps writing children inline.
        assertEquals(15, screens)
        assertEquals(14, flattened)
    }
}
