package dev.fediim.anysdui.sample.edgeai

import dev.fediim.anysdui.agent.catalog.ComponentPruningTransformer
import dev.fediim.anysdui.agent.catalog.FunctionPruningTransformer
import dev.fediim.anysdui.agent.format.directjson.DirectJsonFormatFactory
import dev.fediim.anysdui.agent.processor.A2uiGenerator
import dev.fediim.anysdui.agent.processor.A2uiRendererCapabilities
import dev.fediim.anysdui.agent.processor.A2uiRequestProcessor
import dev.fediim.anysdui.agent.processor.CatalogConfig
import dev.fediim.anysdui.protocol.A2uiJson
import dev.fediim.anysdui.protocol.A2uiMessage
import dev.fediim.anysdui.protocol.A2uiMessageSerializer
import dev.fediim.anysdui.runtime.search.LexicalComponentSearch
import dev.fediim.anysdui.validation.catalog.RcCatalog
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What is left out of the pruned prompt to make it fit; the defaults are the plan's S3 before any
 * cut.
 */
data class Cuts(
    val secondExample: Boolean = true,
    val functions: Boolean = true,
    val commonTypes: Boolean = true,
    val shortlistLimit: Int = 8,
)

/**
 * Builds the system prompt for one request and the processor that checks the answer. No Android
 * import, so the JVM size test runs the same code as the device.
 */
class EdgePrompts(
    basicCatalog: JsonObject,
    private val commonTypes: JsonObject,
    private val cuts: Cuts = Cuts(),
) {
    private val catalog: RcCatalog = run {
        val declared = (basicCatalog["protocolVersion"] as? JsonPrimitive)?.content
        RcCatalog.fromJson(
            basicCatalog,
            protocolVersion = if (declared.isNullOrEmpty()) "1.0" else null,
        )
    }
    private val search = LexicalComponentSearch(listOf(catalog))
    private val capabilities =
        A2uiRendererCapabilities(supportedCatalogIds = listOf(catalog.catalogId))

    private val signIn =
        example(
            """[{"id":"root","component":"Column","children":["title","email","password","submit"]},""" +
                """{"id":"title","component":"Text","text":"Sign in"},""" +
                """{"id":"email","component":"TextField","label":"Email","value":{"@path":"/form/email"}},""" +
                """{"id":"password","component":"TextField","label":"Password","variant":"obscured","value":{"@path":"/form/password"}},""" +
                """{"id":"submit","component":"Button","child":"submit_label","variant":"primary","action":{"event":{"name":"sign_in"}}},""" +
                """{"id":"submit_label","component":"Text","text":"Sign in"}]"""
        )
    private val cards =
        example(
            """[{"id":"root","component":"List","children":["card_1","card_2"]},""" +
                """{"id":"card_1","component":"Card","child":"row_1"},""" +
                """{"id":"row_1","component":"Row","children":["name_1","price_1"]},""" +
                """{"id":"name_1","component":"Text","text":"Basic"},""" +
                """{"id":"price_1","component":"Text","text":"5 per month"},""" +
                """{"id":"card_2","component":"Card","child":"row_2"},""" +
                """{"id":"row_2","component":"Row","children":["name_2","price_2"]},""" +
                """{"id":"name_2","component":"Text","text":"Pro"},""" +
                """{"id":"price_2","component":"Text","text":"15 per month"}]"""
        )

    private fun example(components: String): List<A2uiMessage> =
        A2uiJson.decodeFromString(
            ListSerializer(A2uiMessageSerializer),
            """[{"version":"1.0","createSurface":{"surfaceId":"main","catalogId":"${catalog.catalogId}","components":$components}}]""",
        )

    /**
     * The components the pruned prompt describes for [request]: the search's hits and what the kept
     * examples use.
     */
    fun shortlist(request: String): Set<String> {
        val kept = SIGN_IN_COMPONENTS + if (cuts.secondExample) CARDS_COMPONENTS else emptySet()
        return search.search(request, catalog.catalogId, cuts.shortlistLimit).toSet() + kept
    }

    /**
     * The processor whose prompt describes only [shortlist] of [request], with the cuts applied.
     */
    fun pruned(request: String): A2uiRequestProcessor {
        val transformers = buildList {
            add(ComponentPruningTransformer(shortlist(request)))
            if (!cuts.functions) add(FunctionPruningTransformer(emptyList()))
        }
        return generator(
            CatalogConfig(catalog, transformers),
            listOfNotNull(signIn, cards.takeIf { cuts.secondExample }),
            cuts.commonTypes,
        )
    }

    /**
     * The processor over the whole basic catalog: the measured "full" prompt, and the check every
     * answer gets.
     */
    fun whole(): A2uiRequestProcessor =
        generator(CatalogConfig(catalog), listOf(signIn, cards), withCommonTypes = true)

    private fun generator(
        config: CatalogConfig,
        examples: List<List<A2uiMessage>>,
        withCommonTypes: Boolean,
    ) =
        A2uiGenerator(
                catalogs = listOf(config),
                examples = examples,
                inferenceFormatFactory =
                    DirectJsonFormatFactory(
                        referencedDocuments =
                            if (withCommonTypes) mapOf("common_types.json" to commonTypes)
                            else emptyMap()
                    ),
            )
            .createProcessor(capabilities)

    companion object {
        const val INSTRUCTION =
            "You design user interfaces. Answer the request with exactly one <a2ui-json> block that creates one surface " +
                "whose top component has the id \"root\". Write no other text."

        /**
         * The first rung of the plan's cut order whose largest prompt is under 3 500 estimated
         * tokens (PromptSizeTest).
         */
        val SMALL =
            Cuts(secondExample = false, functions = false, commonTypes = false, shortlistLimit = 6)

        val SIGN_IN_COMPONENTS = setOf("Column", "Text", "TextField", "Button")
        val CARDS_COMPONENTS = setOf("List", "Card", "Row", "Text")

        fun system(processor: A2uiRequestProcessor): String =
            INSTRUCTION + "\n\n" + processor.promptSnippet
    }
}
