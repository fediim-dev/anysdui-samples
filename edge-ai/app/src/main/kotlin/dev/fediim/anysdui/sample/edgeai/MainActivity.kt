package dev.fediim.anysdui.sample.edgeai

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.fediim.anysdui.compose.foundation.anysdui.generated.ComposeFoundationRenderer
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.runtime.ActionInterceptor
import dev.fediim.anysdui.runtime.SduiSurface
import dev.fediim.anysdui.runtime.SurfaceHost
import dev.fediim.anysdui.validation.CatalogRegistration
import dev.fediim.anysdui.validation.CatalogValidator
import dev.fediim.anysdui.validation.ValidationMode
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

private const val TAG = "EdgeAi"

/**
 * Asks an on-device model for a screen and renders it: the prompt describes only the basic-catalog
 * components a lexical search picks for the request, the agent SDK checks the answer against the
 * whole catalog, inline children are flattened when that is all that is wrong, and the result is
 * drawn by `SduiSurface` in STRICT mode. Nothing leaves the device.
 */
class MainActivity : ComponentActivity() {
    private fun asset(name: String) = assets.open(name).bufferedReader().use { it.readText() }

    private val basicCatalog by lazy { asset("compose-basic-catalog.json") }
    private val prompts by lazy {
        EdgePrompts(
            Json.parseToJsonElement(basicCatalog).jsonObject,
            Json.parseToJsonElement(asset("common_types.json")).jsonObject,
            EdgePrompts.SMALL,
        )
    }
    private val engines = mutableMapOf<String, EdgeEngine>()
    private val opened = mutableSetOf<String>()

    private fun engine(name: String): EdgeEngine =
        engines.getOrPut(name) {
            when (name) {
                "gemini-nano" -> NanoEngine()
                else -> {
                    val out = requireNotNull(getExternalFilesDir(null))
                    val model =
                        listOf(File(out, "model.litertlm"), File("/data/local/tmp/edge-ai/model.litertlm"))
                            .firstOrNull { it.canRead() } ?: File(out, "model.litertlm")
                    LiteRtEngine(model, cacheDir)
                }
            }
        }

    private fun newHost() =
        SurfaceHost(
            registrations =
                listOf(
                    CatalogRegistration(ComposeFoundationRenderer, CatalogValidator.fromJsonString(basicCatalog))
                ),
            validationMode = ValidationMode.STRICT,
            actionInterceptors =
                listOf(
                    ActionInterceptor { action ->
                        Log.i(TAG, "action ${action.name} context=${action.context}")
                        action
                    }
                ),
        )

    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lightBar = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = lightBar, navigationBarStyle = lightBar)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    val scope = rememberCoroutineScope()
                    var engineName by remember { mutableStateOf("gemini-nano") }
                    var request by remember {
                        mutableStateOf("Create a sign-in form with an email field, a password field and a Sign in button")
                    }
                    var status by remember { mutableStateOf("") }
                    var busy by remember { mutableStateOf(false) }
                    var shown by remember { mutableStateOf<Pair<SurfaceHost, String>?>(null) }

                    Column(
                        Modifier.fillMaxSize()
                            .systemBarsPadding()
                            .imePadding()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("AnySDUI Edge AI", style = MaterialTheme.typography.titleLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf("gemini-nano", "litert-lm").forEach { name ->
                                FilterChip(
                                    selected = engineName == name,
                                    onClick = { engineName = name },
                                    label = { Text(name) },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = request,
                            onValueChange = { request = it },
                            label = { Text("Describe a screen") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            enabled = !busy && request.isNotBlank(),
                            onClick = {
                                busy = true
                                scope.launch {
                                    status = generate(engineName, request) { shown = it }
                                    busy = false
                                }
                            },
                        ) {
                            Text(if (busy) "Generating…" else "Generate")
                        }
                        if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
                        shown?.let { (host, id) ->
                            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                                Box(Modifier.fillMaxWidth().padding(16.dp)) {
                                    SduiSurface(host = host, surfaceId = id)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** One request: returns the status line, and hands a rendered surface to [show]. */
    private suspend fun generate(
        engineName: String,
        request: String,
        show: (Pair<SurfaceHost, String>?) -> Unit,
    ): String {
        val engine = engine(engineName)
        return try {
            if (opened.add(engineName)) Log.i(TAG, engine.open { Log.i(TAG, it) })
            val output = engine.generate(EdgePrompts.system(prompts.pruned(request)), request)
            when (val generated = Generation.prepare(prompts::whole, output.text)) {
                is Generated.Refused -> {
                    show(null)
                    "${generated.outcome}: ${generated.reason}"
                }
                is Generated.Screen -> {
                    val host = newHost()
                    generated.messages.forEach(host::apply)
                    val id = generated.messages.filterIsInstance<CreateSurface>().first().surfaceId
                    show(host to id)
                    buildString {
                        append("${output.totalMs} ms")
                        if (generated.repairs.isNotEmpty()) append(", repaired: ${generated.repairs}")
                        if (host.emittedErrors.isNotEmpty()) append(", refused: ${host.emittedErrors}")
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            opened.remove(engineName)
            show(null)
            "$engineName failed: $failure"
        }
    }

    override fun onDestroy() {
        engines.values.forEach { runCatching { it.close() } }
        super.onDestroy()
    }
}
