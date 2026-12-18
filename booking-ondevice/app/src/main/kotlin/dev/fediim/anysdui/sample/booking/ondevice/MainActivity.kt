package dev.fediim.anysdui.sample.booking.ondevice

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.fediim.anysdui.compose.foundation.anysdui.generated.ComposeFoundationRenderer
import dev.fediim.anysdui.compose.material3.anysdui.generated.ComposeMaterial3Renderer
import dev.fediim.anysdui.protocol.Action
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.runtime.ActionInterceptor
import dev.fediim.anysdui.runtime.CatalogRenderer
import dev.fediim.anysdui.runtime.SduiSurface
import dev.fediim.anysdui.runtime.SurfaceHost
import dev.fediim.anysdui.validation.CatalogRegistration
import dev.fediim.anysdui.validation.CatalogValidator
import dev.fediim.anysdui.validation.ValidationMode
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

private const val TAG = "BookingOnDevice"

/**
 * Android app replicating Google's A2UI `restaurant_finder` booking flow 100% on-device.
 *
 * Pick Gemini Nano (AICore), LiteRT-LM (`.litertlm`), or `local-demo` (offline deterministic
 * fallback). Every A2UI action (`book_restaurant`, `submit_booking`, `new_search`) is intercepted
 * locally and fed into the on-device model with a stage-pruned `anysdui-agent` prompt.
 */
class MainActivity : ComponentActivity() {
    private fun asset(name: String) = assets.open(name).bufferedReader().use { it.readText() }

    private val material3Catalog by lazy { asset("catalog-material3.json") }
    private val basicCatalog by lazy { asset("compose-basic-catalog.json") }
    private val prompts by lazy {
        OnDeviceBookingPrompts(
            basicCatalog = Json.parseToJsonElement(basicCatalog).jsonObject,
            commonTypes = Json.parseToJsonElement(asset("common_types.json")).jsonObject,
            material3Catalog = Json.parseToJsonElement(material3Catalog).jsonObject,
        )
    }
    private val controller by lazy { OnDeviceBookingController(prompts) }
    private val engines = mutableMapOf<String, BookingEngine>()
    private val opened = mutableSetOf<String>()

    private fun findGemmaModel(): File {
        val out = requireNotNull(getExternalFilesDir(null))
        val explicit =
            listOf(
                File("/data/local/tmp/anysdui-models/gemma-4-E2B-it_Google_Tensor_G6.litertlm"),
                File("/data/local/tmp/booking-ondevice/model.litertlm"),
                File(out, "model.litertlm"),
            )
        explicit.firstOrNull { it.canRead() }?.let { return it }
        val dirs =
            listOf(
                File("/data/local/tmp/anysdui-models"),
                File("/data/local/tmp/booking-ondevice"),
                out,
            )
        dirs.forEach { dir ->
            dir.listFiles()
                ?.firstOrNull { it.extension == "litertlm" && it.canRead() }
                ?.let { return it }
        }
        return explicit.first()
    }

    private fun engine(name: String): BookingEngine =
        engines.getOrPut(name) {
            when (name) {
                "gemma-4" ->
                    LiteRtBookingEngine(
                        modelFile = findGemmaModel(),
                        cacheDir = cacheDir,
                        nativeLibraryDir = applicationInfo.nativeLibraryDir,
                        name = "gemma-4",
                    )
                "gemini-nano" -> NanoBookingEngine()
                else -> ScriptedOnDeviceEngine()
            }
        }

    private fun newHost(onAction: (Action) -> Unit) =
        SurfaceHost(
            registrations =
                listOf<CatalogRegistration<CatalogRenderer>>(
                    CatalogRegistration(
                        ComposeMaterial3Renderer,
                        CatalogValidator.fromJsonString(material3Catalog),
                    ),
                    CatalogRegistration(
                        ComposeFoundationRenderer,
                        CatalogValidator.fromJsonString(basicCatalog),
                    ),
                ),
            validationMode = ValidationMode.STRICT,
            actionInterceptors =
                listOf(
                    ActionInterceptor { action ->
                        Log.i(TAG, "on-device action ${action.name} context=${action.context}")
                        onAction(action)
                        null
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
                    var engineName by remember { mutableStateOf("gemma-4") }
                    var query by remember {
                        mutableStateOf("Top 3 Chinese restaurants in New York")
                    }
                    var status by remember { mutableStateOf("") }
                    var busy by remember { mutableStateOf(false) }
                    var elapsedMs by remember { mutableLongStateOf(0L) }
                    var activeJob by remember { mutableStateOf<Job?>(null) }
                    var shown by remember { mutableStateOf<Pair<SurfaceHost, String>?>(null) }

                    LaunchedEffect(busy) {
                        if (busy) {
                            val startNs = System.nanoTime()
                            elapsedMs = 0L
                            while (busy) {
                                elapsedMs = (System.nanoTime() - startNs) / 1_000_000
                                delay(100)
                            }
                        }
                    }

                    lateinit var dispatchAction: (Action) -> Unit

                    fun applyStep(turnStartNs: Long, step: OnDeviceStepResult): String {
                        val totalMs = (System.nanoTime() - turnStartNs) / 1_000_000
                        Log.i(TAG, "${step.stage} raw (${step.output.text.length} chars): ${step.output.text.take(600)}")
                        return when (val prepared = step.prepared) {
                            is PreparedBookingScreen.Refused -> {
                                shown = null
                                val msg = "${step.stage}: ${prepared.outcome} — ${prepared.reason}"
                                Log.w(TAG, msg)
                                msg
                            }
                            is PreparedBookingScreen.Screen -> {
                                val host = newHost { action -> dispatchAction(action) }
                                prepared.messages.forEach(host::apply)
                                val id =
                                    prepared.messages
                                        .filterIsInstance<CreateSurface>()
                                        .first()
                                        .surfaceId
                                shown = host to id
                                val secs = String.format("%.1f s", totalMs / 1000.0)
                                buildString {
                                    append("Done in $secs")
                                    if (host.emittedErrors.isNotEmpty()) {
                                        append(" · refused=${host.emittedErrors}")
                                    }
                                }
                            }
                        }
                    }

                    fun runTurn(
                        block: suspend (BookingEngine, (String) -> Unit) -> OnDeviceStepResult
                    ) {
                        activeJob?.cancel()
                        busy = true
                        status = ""
                        val turnStartNs = System.nanoTime()
                        activeJob =
                            scope.launch {
                                status =
                                    try {
                                        val active = engine(engineName)
                                        if (opened.add(engineName)) {
                                            Log.i(TAG, active.open { Log.i(TAG, it) })
                                        }
                                        applyStep(
                                            turnStartNs,
                                            block(active) { Log.i(TAG, it) },
                                        )
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (failure: Exception) {
                                        opened.remove(engineName)
                                        "$engineName failed: ${failure.message}"
                                    } finally {
                                        busy = false
                                    }
                            }
                    }

                    dispatchAction = { action ->
                        runTurn { active, log -> controller.handleAction(active, action, log) }
                    }

                    Column(
                        Modifier.fillMaxSize()
                            .systemBarsPadding()
                            .imePadding()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            "A2UI Restaurant Booking (On-Device)",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf("gemma-4", "gemini-nano", "local-demo").forEach { name ->
                                FilterChip(
                                    selected = engineName == name,
                                    onClick = { engineName = name },
                                    label = { Text(name) },
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "Top 3 Chinese restaurants in New York",
                                "Italian restaurants in New York",
                                "Top 5 Chinese restaurants in New York",
                            ).forEach { suggestion ->
                                AssistChip(
                                    onClick = {
                                        query = suggestion
                                        runTurn { active, log ->
                                            controller.search(active, suggestion, log)
                                        }
                                    },
                                    label = { Text(suggestion) },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text("Search restaurants") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !busy && query.isNotBlank(),
                                onClick = {
                                    val text = query.trim()
                                    runTurn { active, log -> controller.search(active, text, log) }
                                },
                            ) {
                                Text(if (busy) "Generating on-device…" else "Find Restaurants")
                            }
                            if (busy) {
                                OutlinedButton(onClick = { activeJob?.cancel() }) {
                                    Text("Cancel")
                                }
                            }
                        }
                        if (busy) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    String.format("Loading… %.1f s", elapsedMs / 1000.0),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        } else if (status.isNotEmpty()) {
                            Text(status, style = MaterialTheme.typography.bodySmall)
                        }
                        shown?.let { (host, id) ->
                            Box(Modifier.fillMaxWidth()) {
                                SduiSurface(host = host, surfaceId = id)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        engines.values.forEach { runCatching { it.close() } }
        super.onDestroy()
    }
}
