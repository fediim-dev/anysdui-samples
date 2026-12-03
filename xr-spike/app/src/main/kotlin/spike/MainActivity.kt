package spike

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.xr.compose.platform.LocalSpatialCapabilities
import androidx.xr.compose.platform.requestFullSpace
import androidx.xr.compose.platform.requestHomeSpace
import androidx.xr.compose.spatial.Subspace
import androidx.xr.compose.subspace.SpatialPanel
import androidx.xr.compose.subspace.layout.SubspaceModifier
import androidx.xr.compose.subspace.layout.height
import androidx.xr.compose.subspace.layout.offset
import androidx.xr.compose.subspace.layout.width
import dev.fediim.anysdui.compose.basic.anysdui.generated.ComposeBasicRenderer
import dev.fediim.anysdui.compose.threed.LocalModelSourcePolicy
import dev.fediim.anysdui.compose.threed.anysdui.generated.Compose3dRenderer
import dev.fediim.anysdui.protocol.A2uiJson
import dev.fediim.anysdui.protocol.A2uiMessageSerializer
import dev.fediim.anysdui.protocol.A2uiMetadata
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.runtime.ActionInterceptor
import dev.fediim.anysdui.runtime.CatalogRenderer
import dev.fediim.anysdui.runtime.ModelSourcePolicy
import dev.fediim.anysdui.runtime.SduiSurface
import dev.fediim.anysdui.runtime.SurfaceHost
import dev.fediim.anysdui.validation.CatalogRegistration
import dev.fediim.anysdui.validation.CatalogValidator
import dev.fediim.anysdui.validation.ValidationMode
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private const val TAG = "xr-spike"
private const val BASIC_SURFACE = "surf_basic_all"
private const val MODEL_SURFACE = "surf_model3d"

/** The spike's panel size when [PanelSpec] leaves a dimension out. */
private val DEFAULT_PANEL_WIDTH = 1024.dp
private val DEFAULT_PANEL_HEIGHT = 720.dp

/**
 * Hosts the basic fixture and the Model3D fixture in one `SpatialPanel` when spatial UI is on, and
 * flat otherwise. Panel settings come from `xr-extensions.json`; the intent string extra `panel`
 * replaces only the `anysdui_xr_panel` value.
 */
class MainActivity : ComponentActivity() {
    private fun asset(name: String) = assets.open(name).bufferedReader().use { it.readText() }

    private fun registration(
        renderer: CatalogRenderer,
        catalog: String,
    ) = CatalogRegistration(renderer, CatalogValidator.fromJsonString(asset(catalog)))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val modelPolicy = ModelSourcePolicy(allowedOrigins = setOf("raw.githubusercontent.com"))
        val host =
            SurfaceHost(
                registrations =
                    listOf(
                        registration(ComposeBasicRenderer, "compose-basic-catalog.json"),
                        registration(Compose3dRenderer, "compose-3d-catalog.json"),
                    ),
                validationMode = ValidationMode.STRICT,
                modelSourcePolicy = modelPolicy,
                actionInterceptors =
                    listOf(
                        ActionInterceptor { action ->
                            Log.i(TAG, "action ${action.name} context=${action.context}")
                            action
                        }
                    ),
            )

        var extensions = Json.parseToJsonElement(asset("xr-extensions.json")).jsonObject
        intent.getStringExtra("panel")?.let {
            extensions = JsonObject(extensions + (ANYSDUI_XR_PANEL to Json.parseToJsonElement(it)))
        }
        val basic =
            (A2uiJson.decodeFromString(A2uiMessageSerializer, asset("basic-all-components.json"))
                    as CreateSurface)
                .copy(metadata = A2uiMetadata(extensions))
        val model = A2uiJson.decodeFromString(A2uiMessageSerializer, asset("model3d.json"))
        // The runtime keeps no extension but the theme, so the spec is read before apply.
        val spec = panelSpecOf(extensions)
        host.apply(basic)
        host.apply(model)
        host.emittedErrors.forEach { Log.w(TAG, "emitted error: $it") }

        setContent {
            CompositionLocalProvider(LocalModelSourcePolicy provides modelPolicy) {
                MaterialTheme {
                    val spatial = LocalSpatialCapabilities.current.isSpatialUiEnabled
                    val scope = rememberCoroutineScope()
                    val content: @Composable () -> Unit = {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                            // The space switch is the app's job on Android XR; the result goes to
                            // Logcat.
                            Row {
                                Button({
                                    scope.launch { Log.i(TAG, "space ${requestFullSpace()}") }
                                }) {
                                    Text("Full space")
                                }
                                Button({
                                    scope.launch { Log.i(TAG, "space ${requestHomeSpace()}") }
                                }) {
                                    Text("Home space")
                                }
                            }
                            Text("mode=${if (spatial) "spatial" else "flat"} spec=$spec")
                            host.getSurface(BASIC_SURFACE)?.let {
                                SduiSurface(it, ComposeBasicRenderer)
                            }
                            host.getSurface(MODEL_SURFACE)?.let {
                                SduiSurface(it, Compose3dRenderer)
                            }
                        }
                    }
                    if (spatial) {
                        Subspace {
                            SpatialPanel(
                                SubspaceModifier.width(spec?.widthDp?.dp ?: DEFAULT_PANEL_WIDTH)
                                    .height(spec?.heightDp?.dp ?: DEFAULT_PANEL_HEIGHT)
                                    .offset(
                                        (spec?.offsetXDp ?: 0f).dp,
                                        (spec?.offsetYDp ?: 0f).dp,
                                        (spec?.offsetZDp ?: 0f).dp,
                                    )
                            ) {
                                content()
                            }
                        }
                    } else {
                        content()
                    }
                }
            }
        }
    }
}
