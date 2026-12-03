package spike

import dev.fediim.anysdui.compose.basic.anysdui.generated.ComposeBasicRenderer
import dev.fediim.anysdui.protocol.A2uiJson
import dev.fediim.anysdui.protocol.A2uiMessageSerializer
import dev.fediim.anysdui.protocol.A2uiMetadata
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.runtime.SurfaceHost
import dev.fediim.anysdui.validation.CatalogRegistration
import dev.fediim.anysdui.validation.CatalogValidator
import dev.fediim.anysdui.validation.ThemeMode
import dev.fediim.anysdui.validation.ValidationMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** The XR key passes STRICT ingress and coexists with `anysdui_theme`. */
class IngressTest {
    private val repository =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "contract/catalogs").isDirectory }

    @Test
    fun xrKeyPassesStrictIngressBesideTheTheme() {
        val host =
            SurfaceHost(
                registrations =
                    listOf(
                        CatalogRegistration(
                            ComposeBasicRenderer,
                            CatalogValidator.fromJsonString(
                                File(repository, "contract/catalogs/compose-basic-catalog.json")
                                    .readText()
                            ),
                        )
                    ),
                validationMode = ValidationMode.STRICT,
            )
        val fixture =
            A2uiJson.decodeFromString(
                A2uiMessageSerializer,
                File(
                        repository,
                        "contract/fixtures/basic-all-components.json",
                    )
                    .readText(),
            ) as CreateSurface
        val extensions =
            Json.parseToJsonElement(
                    File(repository, "xr-spike/app/src/main/assets/xr-extensions.json").readText()
                )
                .jsonObject
        val message = fixture.copy(metadata = A2uiMetadata(extensions))

        host.apply(message)

        assertEquals(emptyList(), host.emittedErrors.toList())
        val surface = assertNotNull(host.getSurface(message.surfaceId))
        assertEquals(ThemeMode.DARK, surface.theme?.mode)
        assertNotNull(panelSpecOf(message.metadata?.extensions))
    }
}
