package dev.fediim.anysdui.sample.edgeai

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import android.widget.ScrollView
import android.widget.TextView
import dev.fediim.anysdui.agent.processor.A2uiRequestProcessor
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Runs the whole measurement when started and writes `results.csv`, `run.log` and one file per
 * answer to the app's external files directory. Start it with `--es series
 * nano-small,nano-whole,litert-small,litert-whole` to choose what runs.
 */
private const val QUOTA_ATTEMPTS = 5

class BenchmarkActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var view: TextView
    private lateinit var out: File

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // The run takes minutes and the phone may be locked: stay visible over the lock screen,
        // without unlocking it.
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        view = TextView(this).apply { setPadding(24, 96, 24, 24) }
        setContentView(ScrollView(this).apply { addView(view) })
        out = requireNotNull(getExternalFilesDir(null))
        val series =
            (intent.getStringExtra("series") ?: "nano-small,litert-small,litert-whole").split(',')
        scope.launch {
            try {
                run(series)
            } catch (failure: Throwable) {
                say("FAILED: $failure")
            }
            File(out, "done").writeText(series.joinToString(","))
            say("done")
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun say(line: String) {
        Log.i("EdgeAi", line)
        File(out, "run.log").appendText(line + "\n")
        view.append(line + "\n")
    }

    private fun asset(name: String): String =
        assets.open(name).bufferedReader().use { it.readText() }

    private suspend fun run(series: List<String>) {
        val prompts =
            EdgePrompts(
                Json.parseToJsonElement(asset("compose-basic-catalog.json")).jsonObject,
                Json.parseToJsonElement(asset("common_types.json")).jsonObject,
                EdgePrompts.SMALL,
            )
        val requests =
            Json.parseToJsonElement(asset("requests.json")).jsonArray.map {
                it.jsonObject.getValue("id").jsonPrimitive.content to
                    it.jsonObject.getValue("prompt").jsonPrimitive.content
            }
        val csv = File(out, "results.csv")
        if (!csv.exists()) {
            csv.writeText(
                "engine,variant,request,system_chars,engine_tokens,output_chars,first_chunk_ms,total_ms,outcome,pruned_refuses,error\n"
            )
        }
        File(out, "answers").mkdirs()

        val nano = NanoEngine()
        val modelFile =
            listOf(File(out, "model.litertlm"), File("/data/local/tmp/edge-ai/model.litertlm"))
                .firstOrNull { it.canRead() } ?: File(out, "model.litertlm")
        val liteRt = LiteRtEngine(modelFile, cacheDir)
        val liteRtCpu = LiteRtEngine(modelFile, cacheDir, cpuOnly = true)
        for (name in series) {
            val (engine, whole) =
                when (name) {
                    "nano-small" -> nano to false
                    "nano-whole" -> nano to true
                    "litert-small" -> liteRt to false
                    "litert-whole" -> liteRt to true
                    "litert-cpu-small" -> liteRtCpu to false
                    "nano-status" -> {
                        say("gemini-nano: " + nano.open {})
                        nano.close()
                        continue
                    }
                    else -> error("Unknown series $name")
                }
            val variant = if (whole) "whole" else "small"
            try {
                say("${engine.name}: opening")
                say(
                    "${engine.name}: " +
                        engine.open { line -> runOnUiThread { say("${engine.name}: $line") } }
                )
            } catch (failure: Throwable) {
                say("${engine.name}: cannot be used: $failure")
                for ((id, _) in requests) csv.appendText(
                    "${engine.name},$variant,$id,,,,,,engine-unavailable,,${quote(failure.toString())}\n"
                )
                continue
            }
            for ((id, request) in requests) {
                val pruned = prompts.pruned(request)
                val system = EdgePrompts.system(if (whole) prompts.whole() else pruned)
                if (id == requests.first().first)
                    File(out, "prompt-${engine.name}-$variant.txt").writeText(system)
                var row = ""
                // AICore refuses with ErrorCode 9 once an app's short-term quota is spent (about a
                // dozen requests in a row); it comes back within a minute or two.
                for (attempt in 1..QUOTA_ATTEMPTS) {
                    row =
                        measure(
                            engine,
                            system,
                            request,
                            checker = prompts.whole(),
                            pruned = pruned,
                            answerFile = File(out, "answers/${engine.name}-$variant-$id.txt"),
                        )
                    if ("ErrorCode 9" !in row || attempt == QUOTA_ATTEMPTS) break
                    say("${engine.name} $variant $id: out of quota, waiting a minute ($attempt/$QUOTA_ATTEMPTS)")
                    delay(60_000)
                }
                csv.appendText("${engine.name},$variant,$id,${system.length},$row\n")
                say("${engine.name} $variant $id: $row")
            }
            withContext(Dispatchers.IO) { engine.close() }
        }
    }

    /** One attempt, no repair. Returns the CSV cells after `system_chars`. */
    private suspend fun measure(
        engine: EdgeEngine,
        system: String,
        request: String,
        checker: A2uiRequestProcessor,
        pruned: A2uiRequestProcessor,
        answerFile: File,
    ): String {
        val limit = engine.inputLimit
        val counted =
            try {
                engine.countTokens(system, request)
            } catch (failure: Throwable) {
                return ",,,,engine-error,,${quote("countTokens: $failure")}"
            }
        if (limit != null && (counted ?: (system.length + request.length) / 4) >= limit) {
            return "${counted ?: ""},,,,too-long,,${quote("limit $limit")}"
        }
        val output =
            try {
                engine.generate(system, request)
            } catch (failure: Throwable) {
                return "${counted ?: ""},,,,engine-error,,${quote(failure.toString())}"
            }
        answerFile.writeText(output.text)
        val (outcome, error) = Judge.judge(checker, output.text)
        val prunedRefuses = outcome == "valid" && Judge.judge(pruned, output.text).first != "valid"
        return "${output.tokens ?: ""},${output.text.length},${output.firstChunkMs},${output.totalMs},$outcome,$prunedRefuses,${quote(error)}"
    }

    private fun quote(text: String): String =
        "\"" + text.replace("\"", "'").replace("\n", " ").take(300) + "\""
}
