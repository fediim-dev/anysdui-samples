package dev.fediim.anysdui.sample.booking.ondevice

import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.fediim.anysdui.compose.foundation.anysdui.generated.ComposeFoundationRenderer
import dev.fediim.anysdui.compose.material3.anysdui.generated.ComposeMaterial3Renderer
import dev.fediim.anysdui.protocol.Action
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.runtime.ActionInterceptor
import dev.fediim.anysdui.runtime.CatalogRenderer
import dev.fediim.anysdui.runtime.SurfaceHost
import dev.fediim.anysdui.sample.booking.ondevice.ui.OnDeviceBookingScreen
import dev.fediim.anysdui.validation.CatalogRegistration
import dev.fediim.anysdui.validation.CatalogValidator
import dev.fediim.anysdui.validation.ValidationMode
import java.io.File
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

private const val TAG = "BookingOnDevice"

/**
 * Android app replicating Google's A2UI `restaurant_finder` booking flow 100% on-device.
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
        listOf(File("/data/local/tmp/anysdui-models"), File("/data/local/tmp/booking-ondevice"), out)
            .forEach { dir ->
                dir.listFiles()?.firstOrNull { it.extension == "litertlm" && it.canRead() }?.let {
                    return it
                }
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lightBar = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = lightBar, navigationBarStyle = lightBar)
        setContent {
            MaterialTheme {
                val scope = rememberCoroutineScope()
                var engineName by remember { mutableStateOf("gemma-4") }
                var query by remember { mutableStateOf("Top 3 Chinese restaurants in New York") }
                var status by remember { mutableStateOf("") }
                var busy by remember { mutableStateOf(false) }
                var elapsedMs by remember { mutableLongStateOf(0L) }
                var activeJob by remember { mutableStateOf<Job?>(null) }
                var shown by remember { mutableStateOf<Pair<SurfaceHost, String>?>(null) }

                LaunchedEffect(busy) {
                    if (busy) {
                        val started = TimeSource.Monotonic.markNow()
                        elapsedMs = 0L
                        while (busy) {
                            elapsedMs = started.elapsedNow().inWholeMilliseconds
                            delay(100)
                        }
                    }
                }

                lateinit var dispatchAction: (Action) -> Unit

                fun applyStep(started: TimeMark, step: OnDeviceStepResult): String {
                    val totalMs = started.elapsedNow().inWholeMilliseconds
                    Log.i(TAG, "${step.stage} raw (${step.output.text.length} chars): ${step.output.text.take(600)}")
                    return when (val prepared = step.prepared) {
                        is PreparedBookingScreen.Refused -> {
                            shown = null
                            "${step.stage}: ${prepared.outcome} — ${prepared.reason}".also {
                                Log.w(TAG, it)
                            }
                        }
                        is PreparedBookingScreen.Screen -> {
                            val host = newHost { action -> dispatchAction(action) }
                            prepared.messages.forEach(host::apply)
                            val id =
                                prepared.messages.filterIsInstance<CreateSurface>().first().surfaceId
                            shown = host to id
                            val tenths = (totalMs / 100).coerceAtLeast(0)
                            buildString {
                                append("Done in ${tenths / 10}.${tenths % 10} s")
                                if (host.emittedErrors.isNotEmpty()) {
                                    append(" · refused=${host.emittedErrors}")
                                }
                            }
                        }
                    }
                }

                fun runTurn(block: suspend (BookingEngine, (String) -> Unit) -> OnDeviceStepResult) {
                    activeJob?.cancel()
                    busy = true
                    status = ""
                    val started = TimeSource.Monotonic.markNow()
                    activeJob =
                        scope.launch {
                            status =
                                try {
                                    val active = engine(engineName)
                                    if (opened.add(engineName)) {
                                        Log.i(TAG, active.open { Log.i(TAG, it) })
                                    }
                                    applyStep(started, block(active) { Log.i(TAG, it) })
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

                OnDeviceBookingScreen(
                    engineName = engineName,
                    query = query,
                    status = status,
                    busy = busy,
                    elapsedMs = elapsedMs,
                    shown = shown,
                    onSelectEngine = { engineName = it },
                    onQueryChange = { query = it },
                    onSearch = { text -> runTurn { active, log -> controller.search(active, text, log) } },
                    onCancel = { activeJob?.cancel() },
                )
            }
        }
    }

    override fun onDestroy() {
        engines.values.forEach { runCatching { it.close() } }
        super.onDestroy()
    }
}
