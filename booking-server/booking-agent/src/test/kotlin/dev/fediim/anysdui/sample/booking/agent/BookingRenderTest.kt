package dev.fediim.anysdui.sample.booking.agent

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import dev.fediim.anysdui.agent.parser.A2uiPart
import dev.fediim.anysdui.compose.foundation.anysdui.generated.ComposeFoundationRenderer
import dev.fediim.anysdui.compose.material3.anysdui.generated.ComposeMaterial3Renderer
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.runtime.CatalogRenderer
import dev.fediim.anysdui.runtime.SduiSurface
import dev.fediim.anysdui.runtime.SurfaceHost
import dev.fediim.anysdui.validation.CatalogRegistration
import dev.fediim.anysdui.validation.CatalogValidator
import dev.fediim.anysdui.validation.ValidationMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

class BookingRenderTest {
    private val material3CatalogJson =
        requireNotNull(javaClass.getResourceAsStream("/catalog-material3.json"))
            .bufferedReader()
            .use { it.readText() }
    private val basicCatalogJson =
        requireNotNull(javaClass.getResourceAsStream("/compose-basic-catalog.json"))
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
                ),
            validationMode = ValidationMode.STRICT,
        )

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun allBookingSurfacesRenderInStrictModeWithZeroErrors() = runComposeUiTest {
        val capabilitiesJson =
            """{"1.0":{"supportedCatalogIds":["${BookingExamples.MATERIAL3_CATALOG_ID}","${BookingExamples.BASIC_CATALOG_ID}"]}}"""
        val session =
            BookingSession(
                generator = loadBookingGenerator(),
                model = scriptedBookingModel(),
                capabilitiesJson = capabilitiesJson,
            )

        val host = newStrictHost()

        val searchMsgs =
            runBlocking { session.onUserText("Top 3 Italian restaurants in New York") }
                .filterIsInstance<A2uiPart>()
                .flatMap { it.a2ui }
        searchMsgs.forEach(host::apply)
        assertEquals(emptyList(), host.emittedErrors.toList())
        val searchId = searchMsgs.filterIsInstance<CreateSurface>().single().surfaceId

        val bookAction = buildJsonObject {
            put("version", "1.0")
            putJsonObject("action") {
                put("name", "book_restaurant")
                put("surfaceId", searchId)
                put("sourceComponentId", "book_btn_0")
                put("timestamp", "2026-12-17T12:00:00Z")
                putJsonObject("context") {
                    put("restaurantName", "Carbone")
                    put("address", "181 Thompson St, New York, NY 10012")
                    put("imageUrl", "")
                }
            }
        }
        val formMsgs =
            runBlocking { session.onAction(bookAction) }
                .filterIsInstance<A2uiPart>()
                .flatMap { it.a2ui }
        formMsgs.forEach(host::apply)
        assertEquals(emptyList(), host.emittedErrors.toList())
        val formId = formMsgs.filterIsInstance<CreateSurface>().single().surfaceId

        val submitAction = buildJsonObject {
            put("version", "1.0")
            putJsonObject("action") {
                put("name", "submit_booking")
                put("surfaceId", formId)
                put("sourceComponentId", "submit_btn")
                put("timestamp", "2026-12-17T12:01:00Z")
                putJsonObject("context") {
                    put("restaurantName", "Carbone")
                    put("address", "181 Thompson St, New York, NY 10012")
                    put("partySize", "4")
                    put("reservationTime", "2026-12-18T20:00:00")
                    put("dietary", "Gluten free")
                }
            }
        }
        val confirmMsgs =
            runBlocking { session.onAction(submitAction) }
                .filterIsInstance<A2uiPart>()
                .flatMap { it.a2ui }
        confirmMsgs.forEach(host::apply)
        assertEquals(emptyList(), host.emittedErrors.toList())
        val confirmId = confirmMsgs.filterIsInstance<CreateSurface>().single().surfaceId

        setContent { SduiSurface(host = host, surfaceId = confirmId) }
        waitForIdle()
        onNodeWithText("Booking Confirmed at Carbone").assertIsDisplayed()
        onNodeWithText("4 guests").assertIsDisplayed()
        onNodeWithText("Find Another Restaurant").assertIsDisplayed()
    }
}
