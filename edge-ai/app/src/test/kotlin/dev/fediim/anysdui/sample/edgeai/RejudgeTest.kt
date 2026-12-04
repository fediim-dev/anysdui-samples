package dev.fediim.anysdui.sample.edgeai

import java.io.File
import kotlin.test.Test
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/**
 * Re-judges the answers saved from the device run (`edge-ai/benchmark/answers/`) with [Judge] and
 * writes `app/build/rejudged.csv`: the device run's own outcome as `sdk_outcome`, the outcome that
 * also needs children written as ids as `outcome`, and the outcome after [Judge.flatten] as
 * `flattened_outcome`.
 */
class RejudgeTest {
    private val repository =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "contract/catalogs").isDirectory }

    private fun json(path: String) =
        Json.parseToJsonElement(File(repository, path).readText()).jsonObject

    @Test
    fun rejudge() {
        val prompts =
            EdgePrompts(
                json("contract/catalogs/compose-basic-catalog.json"),
                json("contract/a2ui/common_types.json"),
                EdgePrompts.SMALL,
            )
        val lines = File(repository, "edge-ai/benchmark/results.csv").readLines()
        val header = lines.first().split(",")
        val sdkOutcome =
            header.indexOf("sdk_outcome").takeIf { it >= 0 } ?: header.indexOf("outcome")
        val out =
            StringBuilder(
                "engine,variant,request,system_chars,engine_tokens,output_chars,first_chunk_ms,total_ms,sdk_outcome,outcome,flattened_outcome,pruned_refuses,error\n"
            )
        for (line in lines.drop(1)) {
            val cells = line.split(",", limit = header.size)
            val fixed = cells.take(8).joinToString(",")
            val answer =
                File(
                    repository,
                    "edge-ai/benchmark/answers/${cells[0]}-${cells[1]}-${cells[2]}.txt",
                )
            val recorded = cells[sdkOutcome]
            if (!answer.exists()) {
                out.append("$fixed,$recorded,$recorded,$recorded,,${cells.last()}\n")
                continue
            }
            val text = answer.readText()
            val (outcome, error) = Judge.judge(prompts.whole(), text)
            val flattened =
                Judge.flatten(text)?.let { Judge.judge(prompts.whole(), it).first } ?: outcome
            val prunedRefuses =
                outcome == "valid" &&
                    Judge.judge(prompts.pruned(request(cells[2])), text).first != "valid"
            out.append(
                "$fixed,$recorded,$outcome,$flattened,$prunedRefuses,\"${error.replace("\"", "'").replace("\n", " ").take(300)}\"\n"
            )
            println(
                "rejudge | ${cells[0]} ${cells[1]} ${cells[2]} | sdk $recorded | strict $outcome | flattened $flattened"
            )
        }
        File("build").mkdirs()
        File("build/rejudged.csv").writeText(out.toString())
    }

    private val requests =
        Json.parseToJsonElement(
            File(repository, "edge-ai/app/src/main/assets/requests.json").readText()
        )

    private fun request(id: String): String =
        (requests as kotlinx.serialization.json.JsonArray)
            .map { it.jsonObject }
            .first { (it.getValue("id") as kotlinx.serialization.json.JsonPrimitive).content == id }
            .let { (it.getValue("prompt") as kotlinx.serialization.json.JsonPrimitive).content }
}
