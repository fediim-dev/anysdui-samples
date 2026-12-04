package dev.fediim.anysdui.designsystem

import dev.fediim.anysdui.designsystem.anysdui.generated.SampleDesignsystemRenderer
import dev.fediim.anysdui.protocol.A2uiJson
import dev.fediim.anysdui.protocol.A2uiMessage
import dev.fediim.anysdui.runtime.SurfaceHost
import dev.fediim.anysdui.validation.CatalogRegistration
import dev.fediim.anysdui.validation.CatalogValidator
import dev.fediim.anysdui.validation.ValidationMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The processor checks `@SduiExample` structure only; this runs every generated example, and the
 * `@checks` fixture the examples cannot hold yet, through STRICT validation.
 */
class ShippedExamplesStrictTest {
    private val generated = File("build/generated/ksp/metadata/commonMain/resources")

    private fun strictHost() =
        SurfaceHost(
            registrations =
                listOf(
                    CatalogRegistration(
                        SampleDesignsystemRenderer,
                        CatalogValidator.fromJsonString(
                            File(generated, "catalog.json").readText(),
                            File(generated, "anysdui_types.sample-designsystem.json").readText(),
                        ),
                    )
                ),
            validationMode = ValidationMode.STRICT,
        )

    private fun errorsOf(json: String): List<Any> {
        val host = strictHost()
        A2uiJson.decodeFromString<List<A2uiMessage>>(json).forEach { host.apply(it) }
        return host.emittedErrors.toList()
    }

    @Test
    fun everyGeneratedExampleIsStrictValid() {
        val examples = File(generated, "examples").listFiles().orEmpty().sortedBy { it.name }
        assertEquals(12, examples.size, "examples: ${examples.map { it.name }}")
        examples.forEach { file ->
            assertEquals(emptyList(), errorsOf(file.readText()), "${file.name} is not STRICT-valid")
        }
    }

    @Test
    fun checksFixtureIsStrictValid() {
        val json = javaClass.getResource("/checks/sign-in.json")!!.readText()
        assertEquals(emptyList(), errorsOf(json))
    }

    @Test
    fun sduiSchemaMakesProgressALiteralNumber() {
        val progress =
            """[
              {"version": "1.0", "createSurface": {"surfaceId": "s", "catalogId": "urn:anysdui:sample-designsystem:1.0.0"}},
              {"version": "1.0", "updateComponents": {"surfaceId": "s", "components": [
                {"id": "root", "component": "DsProgressBar", "progress": VALUE}
              ]}}
            ]"""
        assertEquals(emptyList(), errorsOf(progress.replace("VALUE", "0.4")))
        // The hand-written schema is a plain number, so a binding or a string is refused.
        assertTrue(errorsOf(progress.replace("VALUE", "{\"@path\": \"/p\"}")).isNotEmpty())
        assertTrue(errorsOf(progress.replace("VALUE", "\"half\"")).isNotEmpty())
        // ponytail: 1.0.0-alpha04 STRICT does not check minimum/maximum; the range only guides the
        // agent and the component clamps. Assert a refusal here once the validator checks ranges.
        assertEquals(emptyList(), errorsOf(progress.replace("VALUE", "1.5")))
    }
}
