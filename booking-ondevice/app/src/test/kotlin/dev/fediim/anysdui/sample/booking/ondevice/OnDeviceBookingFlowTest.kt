package dev.fediim.anysdui.sample.booking.ondevice

import dev.fediim.anysdui.compose.foundation.anysdui.generated.ComposeFoundationRenderer
import dev.fediim.anysdui.compose.material3.anysdui.generated.ComposeMaterial3Renderer
import dev.fediim.anysdui.protocol.Action
import dev.fediim.anysdui.protocol.A2uiMessage
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.protocol.UpdateComponents
import dev.fediim.anysdui.runtime.CatalogRenderer
import dev.fediim.anysdui.runtime.SurfaceHost
import dev.fediim.anysdui.validation.CatalogRegistration
import dev.fediim.anysdui.validation.CatalogValidator
import dev.fediim.anysdui.validation.ValidationMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class OnDeviceBookingFlowTest {
    private val supportedComponents =
        ComposeMaterial3Renderer.supportedComponentNames +
            ComposeFoundationRenderer.supportedComponentNames

    private fun assertAllComponentsSupported(messages: List<A2uiMessage>) {
        val comps =
            messages.flatMap { msg ->
                when (msg) {
                    is CreateSurface -> msg.components.orEmpty()
                    is UpdateComponents -> msg.components
                    else -> emptyList()
                }
            }
        assertTrue(comps.isNotEmpty(), "Expected synthesized components")
        comps.forEach { comp ->
            val name = comp["component"]?.jsonPrimitive?.contentOrNull
            assertTrue(
                name in supportedComponents,
                "Component '$name' is not supported by ComposeMaterial3Renderer/ComposeFoundationRenderer!",
            )
        }
    }
    private fun contractFile(relative: String): File =
        File(System.getProperty("user.dir")).parentFile.parentFile.resolve("contract/$relative")

    private val material3CatalogText by lazy {
        File(System.getProperty("user.dir"))
            .parentFile
            .parentFile
            .resolve("compose-quickstart/src/commonMain/composeResources/files/catalog-material3.json")
            .readText()
    }
    private val basicCatalogText by lazy {
        contractFile("catalogs/compose-basic-catalog.json").readText()
    }
    private val prompts by lazy {
        OnDeviceBookingPrompts(
            basicCatalog = Json.parseToJsonElement(basicCatalogText).jsonObject,
            commonTypes =
                Json.parseToJsonElement(contractFile("a2ui/common_types.json").readText())
                    .jsonObject,
            material3Catalog = Json.parseToJsonElement(material3CatalogText).jsonObject,
        )
    }

    private fun newStrictHost() =
        SurfaceHost(
            registrations =
                listOf<CatalogRegistration<CatalogRenderer>>(
                    CatalogRegistration(
                        ComposeMaterial3Renderer,
                        CatalogValidator.fromJsonString(material3CatalogText),
                    ),
                    CatalogRegistration(
                        ComposeFoundationRenderer,
                        CatalogValidator.fromJsonString(basicCatalogText),
                    ),
                ),
            validationMode = ValidationMode.STRICT,
        )

    @Test
    fun responseSchemaIsValidJsonObject() {
        val schema = Json.parseToJsonElement(prompts.responseSchemaJson).jsonObject
        assertTrue("properties" in schema)
    }

    @Test
    fun fullSemanticSpecBookingFlowPassesStrictValidation() = runBlocking {
        val controller = OnDeviceBookingController(prompts)
        val engine = ScriptedOnDeviceEngine()
        val host = newStrictHost()

        // 1. Search -> SemanticSpec list synthesized into STRICT A2UI v1.0
        val searchStep = controller.search(engine, "Top 3 Chinese restaurants in New York")
        assertEquals(BookingStage.SEARCH_LIST, searchStep.stage)
        val searchScreen = assertIs<PreparedBookingScreen.Screen>(searchStep.prepared)
        searchScreen.messages.forEach(host::apply)
        assertEquals(emptyList(), host.emittedErrors.toList())
        assertAllComponentsSupported(searchScreen.messages)
        val searchSurface = searchScreen.messages.filterIsInstance<CreateSurface>().single()
        assertTrue(searchScreen.messages.isNotEmpty())

        // 2. Tap synthesized action button -> Booking Form
        val bookStep =
            controller.handleAction(
                engine,
                Action(
                    name = "act_1",
                    surfaceId = searchSurface.surfaceId,
                    sourceComponentId = "s2_act_0",
                    timestamp = "2026-12-17T12:00:00Z",
                    context = buildJsonObject {},
                ),
            )
        assertEquals(BookingStage.BOOKING_FORM, bookStep.stage)
        val formScreen = assertIs<PreparedBookingScreen.Screen>(bookStep.prepared)
        formScreen.messages.forEach(host::apply)
        assertEquals(emptyList(), host.emittedErrors.toList())
        assertAllComponentsSupported(formScreen.messages)
        val formSurface = formScreen.messages.filterIsInstance<CreateSurface>().single()
        assertTrue(formScreen.messages.isNotEmpty())

        // 3. Tap synthesized submit action -> Confirmation
        val confirmStep =
            controller.handleAction(
                engine,
                Action(
                    name = "submit_act_1",
                    surfaceId = formSurface.surfaceId,
                    sourceComponentId = "s2_act_0",
                    timestamp = "2026-12-17T12:01:00Z",
                    context =
                        buildJsonObject {
                            put("partySize", "4")
                            put("reservationDate", "2026-12-18")
                            put("reservationTime", "19:30")
                            put("dietary", "Nut allergy")
                        },
                ),
            )
        assertEquals(BookingStage.CONFIRMATION, confirmStep.stage)
        val confirmScreen = assertIs<PreparedBookingScreen.Screen>(confirmStep.prepared)
        confirmScreen.messages.forEach(host::apply)
        assertEquals(emptyList(), host.emittedErrors.toList())
        assertAllComponentsSupported(confirmScreen.messages)
        assertTrue(confirmScreen.messages.filterIsInstance<CreateSurface>().size == 1)
    }

    @Test
    fun fencedSemanticJsonIsUnwrappedAndAccepted() {
        val fenced =
            """```json
            {"title":"Booking Confirmed","kind":"detail","sections":[{"type":"header","title":"Booking Confirmed at Carbone","subtitle":"181 Thompson St","icon":"check","avatarUrl":"","badge":"RES-4821"}]}
            ```"""
        val prepared = OnDeviceBookingJudge.prepare({ prompts.processor("confirm_1") }, fenced)
        val screen = assertIs<PreparedBookingScreen.Screen>(prepared)
        assertEquals(listOf("unfenced"), screen.repairs)

        val host = newStrictHost()
        screen.messages.forEach(host::apply)
        assertEquals(emptyList(), host.emittedErrors.toList())
    }
}
