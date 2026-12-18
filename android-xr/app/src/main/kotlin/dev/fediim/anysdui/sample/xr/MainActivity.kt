package dev.fediim.anysdui.sample.xr

import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import dev.fediim.anysdui.runtime.RenderScope
import dev.fediim.anysdui.runtime.SurfaceHost
import dev.fediim.anysdui.validation.CatalogRegistration
import dev.fediim.anysdui.validation.CatalogValidator
import dev.fediim.anysdui.validation.ComponentNode
import dev.fediim.anysdui.validation.ModelSourcePolicy
import dev.fediim.anysdui.validation.ValidationMode
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val TAG = "anysdui-xr"

/** The surfaces the app shows, in order: the basic catalog tour, a 3D model, an orbiter toolbar. */
internal val SURFACE_IDS = listOf("surf_basic_all", "surf_model3d", "xr_workspace")

private val PANEL_LABELS =
    mapOf(
        "surf_model3d" to "3D Model (glTF)",
        "xr_workspace" to "XR Orbiter Toolbar",
        "surf_basic_all" to "Basic Catalog",
    )

/**
 * Wraps [ComposeFoundationRenderer] to add balanced 16dp inner card padding and 10dp vertical
 * column spacing so unstyled basic-catalog fixtures have clean Material 3 rhythm on mobile & XR.
 */
private object SpacedFoundationRenderer : CatalogRenderer by ComposeFoundationRenderer {
    @Composable
    override fun Render(node: ComponentNode, scope: RenderScope) {
        when (node.component) {
            "Card" -> {
                val childId = node.props["child"]?.jsonPrimitive?.contentOrNull
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Box(Modifier.fillMaxWidth().padding(16.dp)) {
                        if (childId != null) scope.RenderChild(childId)
                    }
                }
            }
            "Column" -> {
                val children = node.props["children"] as? JsonArray
                if (children != null) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        children.forEach { child ->
                            child.jsonPrimitive.contentOrNull?.let { scope.RenderChild(it) }
                        }
                    }
                } else {
                    ComposeFoundationRenderer.Render(node, scope)
                }
            }
            else -> ComposeFoundationRenderer.Render(node, scope)
        }
    }
}

/**
 * Renders three AnySDUI surfaces with [XrSpatialSurface]: each becomes its own `SpatialPanel` when
 * spatial UI is on, sized from its `anysdui_xr_panel` extension, and a padded card otherwise. The
 * orbiter fixture shows `XrOrbiter` anchoring a toolbar to the panel's top edge.
 */
class MainActivity : ComponentActivity() {
    private fun asset(name: String) = assets.open(name).bufferedReader().use { it.readText() }

    private fun registration(renderer: CatalogRenderer, catalog: String) =
        CatalogRegistration(renderer, CatalogValidator.fromJsonString(asset(catalog)))

    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lightBar = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = lightBar, navigationBarStyle = lightBar)
        val modelPolicy = ModelSourcePolicy(allowedOrigins = setOf("raw.githubusercontent.com"))
        val host =
            SurfaceHost(
                registrations =
                    listOf(
                        registration(SpacedFoundationRenderer, "compose-basic-catalog.json"),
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
            CompositeCatalogRenderer(listOf(SpacedFoundationRenderer, Compose3dRenderer, ComposeXrRenderer))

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
                        var selectedPanel by remember { mutableStateOf<String?>(null) }
                        val orderedIds = listOf("surf_model3d", "xr_workspace", "surf_basic_all")
                        val visibleIds =
                            if (spatial || selectedPanel == null) orderedIds
                            else listOf(selectedPanel!!)

                        Column(
                            modifier =
                                Modifier.fillMaxSize()
                                    .systemBarsPadding()
                                    .verticalScroll(rememberScrollState())
                                    .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("AnySDUI XR", style = MaterialTheme.typography.titleLarge)
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                ) {
                                    Text(
                                        text = if (spatial) "Spatial mode" else "Flat 2D mode",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = { scope.launch { Log.i(TAG, "space ${requestFullSpace()}") } },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Full space")
                                }
                                OutlinedButton(
                                    onClick = { scope.launch { Log.i(TAG, "space ${requestHomeSpace()}") } },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Home space")
                                }
                            }

                            if (!spatial) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    FilterChip(
                                        selected = selectedPanel == null,
                                        onClick = { selectedPanel = null },
                                        label = { Text("All Panels") },
                                    )
                                    orderedIds.forEach { id ->
                                        FilterChip(
                                            selected = selectedPanel == id,
                                            onClick = { selectedPanel = id },
                                            label = { Text(PANEL_LABELS[id] ?: id) },
                                        )
                                    }
                                }
                            }

                            visibleIds.forEach { id ->
                                host.getSurface(id)?.let { surfaceState ->
                                    if (spatial) {
                                        XrSpatialSurface(state = surfaceState, renderer = renderer)
                                    } else {
                                        OutlinedCard(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(16.dp),
                                        ) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                Text(
                                                    text = PANEL_LABELS[id] ?: id,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                                XrSpatialSurface(state = surfaceState, renderer = renderer)
                                            }
                                        }
                                    }
                                }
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
