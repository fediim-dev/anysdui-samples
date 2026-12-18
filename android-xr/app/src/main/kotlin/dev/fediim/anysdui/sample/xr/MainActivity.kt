package dev.fediim.anysdui.sample.xr

import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.xr.compose.platform.LocalSpatialCapabilities
import androidx.xr.compose.platform.requestFullSpace
import androidx.xr.compose.platform.requestHomeSpace
import dev.fediim.anysdui.compose.foundation.anysdui.generated.ComposeFoundationRenderer
import dev.fediim.anysdui.compose.threed.LocalModelSourcePolicy
import dev.fediim.anysdui.compose.threed.anysdui.generated.Compose3dRenderer
import dev.fediim.anysdui.compose.xr.XrSpatialSurface
import dev.fediim.anysdui.compose.xr.anysdui.generated.ComposeXrRenderer
import dev.fediim.anysdui.protocol.A2uiJson
import dev.fediim.anysdui.protocol.A2uiMessage
import dev.fediim.anysdui.protocol.A2uiMessageSerializer
import dev.fediim.anysdui.protocol.A2uiMetadata
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.runtime.ActionInterceptor
import dev.fediim.anysdui.runtime.CatalogRenderer
import dev.fediim.anysdui.runtime.CompositeCatalogRenderer
import dev.fediim.anysdui.runtime.ModelSourcePolicy
import dev.fediim.anysdui.runtime.SurfaceHost
import dev.fediim.anysdui.validation.CatalogRegistration
import dev.fediim.anysdui.validation.CatalogValidator
import dev.fediim.anysdui.validation.ValidationMode
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private const val TAG = "anysdui-xr"

/** The surfaces the app shows, in order: the basic catalog tour, a 3D model, an orbiter toolbar. */
internal val SURFACE_IDS = listOf("surf_basic_all", "surf_model3d", "xr_workspace")

/**
 * Renders three AnySDUI surfaces with [XrSpatialSurface]: each becomes its own `SpatialPanel` when
 * spatial UI is on, sized from its `anysdui_xr_panel` extension, and a plain surface otherwise. The
 * orbiter fixture shows `XrOrbiter` anchoring a toolbar to the panel's top edge.
 *
 * The intent string extra `panel` replaces the basic surface's `anysdui_xr_panel` value; STRICT
 * validation refuses one outside the schema in `contract/catalogs/anysdui_xr_panel.schema.json`.
 */
class MainActivity : ComponentActivity() {
    private fun asset(name: String) = assets.open(name).bufferedReader().use { it.readText() }

    private fun registration(renderer: CatalogRenderer, catalog: String) =
        CatalogRegistration(renderer, CatalogValidator.fromJsonString(asset(catalog)))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lightBar = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = lightBar, navigationBarStyle = lightBar)
        val modelPolicy = ModelSourcePolicy(allowedOrigins = setOf("raw.githubusercontent.com"))
        val host =
            SurfaceHost(
                registrations =
                    listOf(
                        registration(ComposeFoundationRenderer, "compose-basic-catalog.json"),
                        registration(Compose3dRenderer, "compose-3d-catalog.json"),
                        registration(ComposeXrRenderer, "compose-xr-catalog.json"),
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
        val renderer =
            CompositeCatalogRenderer(listOf(ComposeFoundationRenderer, Compose3dRenderer, ComposeXrRenderer))

        val basic =
            A2uiJson.decodeFromString(A2uiMessageSerializer, asset("basic-all-components.json"))
                as CreateSurface
        host.apply(basic.copy(metadata = A2uiMetadata(panelExtensions(intent.getStringExtra("panel")))))
        host.apply(A2uiJson.decodeFromString(A2uiMessageSerializer, asset("model3d.json")))
        A2uiJson.decodeFromString<List<A2uiMessage>>(asset("xr-orbiter-toolbar.json")).forEach(host::apply)
        host.emittedErrors.forEach { Log.w(TAG, "refused: $it") }

        setContent {
            CompositionLocalProvider(LocalModelSourcePolicy provides modelPolicy) {
                MaterialTheme {
                    Surface(Modifier.fillMaxSize()) {
                        val spatial = LocalSpatialCapabilities.current.isSpatialUiEnabled
                        val scope = rememberCoroutineScope()
                        Column(
                            modifier =
                                Modifier.fillMaxSize()
                                    .systemBarsPadding()
                                    .verticalScroll(rememberScrollState())
                                    .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // Entering full space is the app's job; the result goes to Logcat.
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button({ scope.launch { Log.i(TAG, "space ${requestFullSpace()}") } }) {
                                    Text("Full space")
                                }
                                Button({ scope.launch { Log.i(TAG, "space ${requestHomeSpace()}") } }) {
                                    Text("Home space")
                                }
                            }
                            Text(
                                "mode=${if (spatial) "spatial" else "flat"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            SURFACE_IDS.forEach { id ->
                                host.getSurface(id)?.let { XrSpatialSurface(state = it, renderer = renderer) }
                            }
                        }
                    }
                }
            }
        }
    }

    /** `xr-extensions.json`, with its `anysdui_xr_panel` replaced by [panel] when given. */
    private fun panelExtensions(panel: String?): JsonObject {
        val extensions = Json.parseToJsonElement(asset("xr-extensions.json")).jsonObject
        return if (panel == null) extensions
        else JsonObject(extensions + (CreateSurface.ANYSDUI_XR_PANEL to Json.parseToJsonElement(panel)))
    }
}
