package dev.fediim.anysdui.sample.thai.agent

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.fediim.anysdui.agent.format.callsyntax.CallSyntaxFormatFactory
import dev.fediim.anysdui.agent.format.callsyntax.CallSyntaxOptions
import dev.fediim.anysdui.agent.parser.A2uiPart
import dev.fediim.anysdui.agent.processor.A2uiRendererCapabilities
import dev.fediim.anysdui.compose.foundation.anysdui.generated.ComposeFoundationRenderer
import dev.fediim.anysdui.compose.material3.anysdui.generated.ComposeMaterial3Renderer
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.runtime.CatalogRenderer
import dev.fediim.anysdui.runtime.RenderScope
import dev.fediim.anysdui.runtime.SduiSurface
import dev.fediim.anysdui.runtime.SurfaceHost
import dev.fediim.anysdui.validation.CatalogRegistration
import dev.fediim.anysdui.validation.CatalogValidator
import dev.fediim.anysdui.validation.ComponentNode
import dev.fediim.anysdui.validation.ValidationMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

private object TestCustomRenderer : CatalogRenderer {
    override val catalogId: String = ThaiFoodCatalog.CUSTOM_CATALOG_ID
    override val supportedComponentNames: Set<String> =
        setOf("StarRating", "ScaledIngredients")

    @Composable
    override fun Render(node: ComponentNode, scope: RenderScope) {
        when (node.component) {
            "StarRating" -> {
                val label =
                    node.props["label"]?.let { scope.resolveValue(it)?.jsonPrimitive?.contentOrNull }
                        ?: "Rating"
                val value =
                    node.props["value"]?.let { scope.resolveValue(it)?.jsonPrimitive?.intOrNull }
                        ?: 0
                BasicText("$label: $value/5")
            }
            "ScaledIngredients" -> {
                val servings =
                    node.props["servings"]?.let { scope.resolveValue(it)?.jsonPrimitive?.intOrNull }
                        ?: 2
                BasicText("Ingredients ($servings servings)")
            }
        }
    }
}

class ThaiFoodRenderTest {
    private val material3CatalogJson =
        requireNotNull(javaClass.getResourceAsStream("/catalog-material3.json"))
            .bufferedReader()
            .use { it.readText() }
    private val basicCatalogJson =
        requireNotNull(javaClass.getResourceAsStream("/compose-basic-catalog.json"))
            .bufferedReader()
            .use { it.readText() }
    private val customCatalogJson =
        requireNotNull(javaClass.getResourceAsStream("/thai-custom-catalog.json"))
            .bufferedReader()
            .use { it.readText() }

    private fun newStrictHost() =
        SurfaceHost(
            registrations =
                listOf<CatalogRegistration<CatalogRenderer>>(
                    CatalogRegistration(
                        ComposeMaterial3Renderer,
                        CatalogValidator.fromJsonString(material3CatalogJson),
                    ),
                    CatalogRegistration(
                        ComposeFoundationRenderer,
                        CatalogValidator.fromJsonString(basicCatalogJson),
                    ),
                    CatalogRegistration(
                        TestCustomRenderer,
                        CatalogValidator.fromJsonString(customCatalogJson),
                    ),
                ),
            validationMode = ValidationMode.STRICT,
        )

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun allCallSyntaxSurfacesRenderInStrictModeWithZeroErrors() = runComposeUiTest {
        val capabilitiesJson =
            """{"1.0":{"supportedCatalogIds":["${ThaiFoodCatalog.MATERIAL3_CATALOG_ID}","${ThaiFoodCatalog.BASIC_CATALOG_ID}","${ThaiFoodCatalog.CUSTOM_CATALOG_ID}"]}}"""
        val generator = loadThaiGenerator()
        val session =
            ThaiFoodSession(
                generator = generator,
                model = scriptedThaiFoodModel(),
                capabilitiesJson = capabilitiesJson,
            )
        val host = newStrictHost()

        val prompts =
            listOf(
                "Show me some recipes for Thai food",
                "Show me a step-by-step recipe for pad Thai",
                "Make a maximum of four servings",
                "Show me a video of how to cook pad Thai",
                "Show me a rateable recipe of pad Thai",
                "Show me restaurants in London where I can eat pad Thai",
            )
        val surfaceIds =
            prompts.mapNotNull { p ->
                val msgs =
                    runBlocking { session.onUserText(p) }.parts
                        .filterIsInstance<A2uiPart>()
                        .flatMap { it.a2ui }
                msgs.forEach(host::apply)
                assertEquals(emptyList(), host.emittedErrors.toList(), "Errors for prompt: $p")
                msgs.filterIsInstance<CreateSurface>().firstOrNull()?.surfaceId
            }

        // Also verify Benchmark CallSyntax surface renders in STRICT mode
        val benchRows = runBlocking {
            ThaiBenchmark.run(
                material3Catalog = loadCatalog("/catalog-material3.json"),
                customCatalog = loadCatalog("/thai-custom-catalog.json"),
                capabilitiesJson = capabilitiesJson,
                env = emptyMap(),
            )
        }
        val benchCall = ThaiBenchmark.toCallSyntax(benchRows, isLive = false, surfaceId = "bench_ui")
        val benchProc =
            generator.createProcessor(
                A2uiRendererCapabilities.fromJson(capabilitiesJson),
                CallSyntaxFormatFactory(
                    referencedDocuments = material3ReferencedDocuments(),
                    options =
                        CallSyntaxOptions(
                            surfaceId = "bench_ui",
                            catalogId = ThaiFoodCatalog.MATERIAL3_CATALOG_ID,
                        )
                ),
            )
        val benchMsgs =
            benchProc
                .parseResponse(benchCall)
                .filterIsInstance<A2uiPart>()
                .flatMap { it.a2ui }
        benchMsgs.forEach(host::apply)
        assertEquals(emptyList(), host.emittedErrors.toList())

        // Render London restaurants surface (M3OutlinedCard + M3FilterChip + M3FilledTonalButton)
        val restaurantsSurfaceId = surfaceIds.last()
        setContent { SduiSurface(host = host, surfaceId = restaurantsSurfaceId) }
        waitForIdle()
        onAllNodesWithText("London's Best Pad Thai Restaurants")[0].assertIsDisplayed()
        onNodeWithText("All Areas").assertIsDisplayed()
        onNodeWithText("Soho").assertIsDisplayed()
    }
}
