package dev.fediim.anysdui.sample.edgeai

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Plan #366 S3a: the size of every request's system prompt, measured on the JVM before any device
 * run.
 */
class PromptSizeTest {
    private val repository =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "contract/catalogs").isDirectory }

    private fun json(path: String): JsonObject =
        Json.parseToJsonElement(File(repository, path).readText()).jsonObject

    private val requests =
        Json.parseToJsonElement(
                File(repository, "edge-ai/app/src/main/assets/requests.json").readText()
            )
            .jsonArray
            .map {
                it.jsonObject.getValue("id").jsonPrimitive.content to
                    it.jsonObject.getValue("prompt").jsonPrimitive.content
            }

    @Test
    fun prunedPromptsFitUnderTheBound() {
        val prompts =
            EdgePrompts(
                json("contract/catalogs/compose-basic-catalog.json"),
                json("contract/a2ui/common_types.json"),
                CUTS,
            )
        val whole = EdgePrompts.system(prompts.whole()).length
        println("size | whole catalog | $whole chars | ~${whole / 4} tokens")
        val sizes = requests.map { (id, request) ->
            val chars = EdgePrompts.system(prompts.pruned(request)).length
            println(
                "size | $id | ${prompts.shortlist(request).size} components | $chars chars | ~${chars / 4} tokens"
            )
            chars
        }
        println(
            "size | pruned | cuts $CUTS | min ~${sizes.min() / 4} | max ~${sizes.max() / 4} tokens"
        )
        assertTrue(
            sizes.max() / 4 <= BOUND_TOKENS,
            "largest pruned prompt is ~${sizes.max() / 4} tokens, bound $BOUND_TOKENS",
        )
    }

    /** The plan's cut order, one rung at a time, so the report can say what each cut buys. */
    @Test
    fun cutLadder() {
        val ladder =
            listOf(
                Cuts(),
                Cuts(secondExample = false),
                Cuts(secondExample = false, functions = false),
                Cuts(secondExample = false, functions = false, commonTypes = false),
                Cuts(
                    secondExample = false,
                    functions = false,
                    commonTypes = false,
                    shortlistLimit = 6,
                ),
                Cuts(
                    secondExample = false,
                    functions = false,
                    commonTypes = false,
                    shortlistLimit = 4,
                ),
            )
        for (cuts in ladder) {
            val prompts =
                EdgePrompts(
                    json("contract/catalogs/compose-basic-catalog.json"),
                    json("contract/a2ui/common_types.json"),
                    cuts,
                )
            val sizes = requests.map { (_, request) ->
                EdgePrompts.system(prompts.pruned(request)).length / 4
            }
            println(
                "ladder | $cuts | min ~${sizes.min()} | median ~${sizes.sorted()[sizes.size / 2]} | max ~${sizes.max()} tokens"
            )
        }
    }

    private companion object {
        /**
         * Gemini Nano takes under 4 000 input tokens; the rest is room for the request and the
         * estimate's error.
         */
        const val BOUND_TOKENS = 3_500
        val CUTS = EdgePrompts.SMALL
    }
}
