package dev.fediim.anysdui.sample.xr

import dev.fediim.anysdui.compose.foundation.anysdui.generated.ComposeFoundationRenderer
import dev.fediim.anysdui.compose.xr.anysdui.generated.ComposeXrRenderer
import dev.fediim.anysdui.protocol.A2uiJson
import dev.fediim.anysdui.protocol.A2uiMessage
import dev.fediim.anysdui.protocol.A2uiMessageSerializer
import dev.fediim.anysdui.protocol.A2uiMetadata
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.runtime.SurfaceHost
import dev.fediim.anysdui.validation.CatalogRegistration
import dev.fediim.anysdui.validation.CatalogValidator
import dev.fediim.anysdui.validation.ThemeMode
import dev.fediim.anysdui.validation.ValidationMode
import dev.fediim.anysdui.validation.XrOffsetDp
import dev.fediim.anysdui.validation.XrPanelSpec
import dev.fediim.anysdui.validation.XrPassthroughPolicy
import dev.fediim.anysdui.validation.decodeXrPanelSpec
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** The surfaces the app ships pass STRICT ingress, and the panel key decodes as the app shows it. */
class IngressTest {
    private val repository =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "contract/catalogs").isDirectory }

    private fun read(path: String) = File(repository, path).readText()

    private fun host() =
        SurfaceHost(
            registrations =
                listOf(
                    CatalogRegistration(
                        ComposeFoundationRenderer,
                        CatalogValidator.fromJsonString(read("contract/catalogs/compose-basic-catalog.json")),
                    ),
                    CatalogRegistration(
                        ComposeXrRenderer,
                        CatalogValidator.fromJsonString(read("contract/catalogs/compose-xr-catalog.json")),
                    ),
                ),
            validationMode = ValidationMode.STRICT,
        )

    private val extensions =
        Json.parseToJsonElement(read("android-xr/app/src/main/assets/xr-extensions.json")).jsonObject

    private fun basicWith(extensions: JsonObject): CreateSurface =
        (A2uiJson.decodeFromString(A2uiMessageSerializer, read("contract/fixtures/basic-all-components.json"))
                as CreateSurface)
            .copy(metadata = A2uiMetadata(extensions))

    @Test
    fun panelKeyPassesStrictIngressBesideTheTheme() {
        val host = host()
        val message = basicWith(extensions)

        host.apply(message)

        assertEquals(emptyList(), host.emittedErrors.toList())
        val surface = assertNotNull(host.getSurface(message.surfaceId))
        assertEquals(ThemeMode.DARK, surface.theme?.mode)
        assertEquals(
            XrPanelSpec(
                widthDp = 1024,
                heightDp = 720,
                offsetDp = XrOffsetDp(),
                movable = true,
                resizable = true,
                passthrough = XrPassthroughPolicy.INHERIT,
            ),
            decodeXrPanelSpec(surface.extensions.getValue(CreateSurface.ANYSDUI_XR_PANEL).jsonObject)
                .getOrThrow(),
        )
    }

    @Test
    fun panelOutsideTheSchemaIsRefused() {
        val host = host()
        val tooWide = Json.parseToJsonElement("""{"widthDp": 9000}""")

        host.apply(basicWith(JsonObject(extensions + (CreateSurface.ANYSDUI_XR_PANEL to tooWide))))

        assertTrue(host.emittedErrors.isNotEmpty(), "a 9000 dp panel must be refused")
    }

    @Test
    fun orbiterToolbarPassesStrictIngress() {
        val host = host()

        A2uiJson.decodeFromString<List<A2uiMessage>>(
                read("contract/catalogs/compose-xr/examples/xr-orbiter-toolbar.json")
            )
            .forEach(host::apply)

        assertEquals(emptyList(), host.emittedErrors.toList())
        assertTrue(SURFACE_IDS.last() in host.surfaces.keys)
    }
}
