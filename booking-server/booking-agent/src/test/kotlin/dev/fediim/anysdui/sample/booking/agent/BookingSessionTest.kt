package dev.fediim.anysdui.sample.booking.agent

import dev.fediim.anysdui.agent.parser.A2uiPart
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.protocol.UpdateComponents
import dev.fediim.anysdui.protocol.UpdateDataModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

class BookingSessionTest {
    private val capabilitiesJson =
        """{"1.0":{"supportedCatalogIds":["${BookingExamples.MATERIAL3_CATALOG_ID}","${BookingExamples.BASIC_CATALOG_ID}"]}}"""

    @Test
    fun fullSemanticBookingFlowSearchFormAndConfirmation() = runBlocking {
        val session =
            BookingSession(
                generator = loadBookingGenerator(),
                model = scriptedBookingModel(),
                capabilitiesJson = capabilitiesJson,
            )

        // 1. Search -> SemanticSpec list synthesized with M3ElevatedCard + M3ListItem
        val searchParts = session.onUserText("Top 3 Chinese restaurants in New York")
        val searchA2ui = searchParts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
        val searchSurface = searchA2ui.filterIsInstance<CreateSurface>().single()
        val searchComps = searchA2ui.filterIsInstance<UpdateComponents>().flatMap { it.components }
        assertTrue(searchComps.any { it["component"]?.jsonPrimitive?.contentOrNull == "M3ElevatedCard" })
        assertTrue(searchComps.any { it["component"]?.jsonPrimitive?.contentOrNull == "M3ListItem" })

        // 2. Tap Book Now -> Booking Form
        val bookAction = buildJsonObject {
            put("version", "1.0")
            putJsonObject("action") {
                put("name", "act_0")
                put("surfaceId", searchSurface.surfaceId)
                put("sourceComponentId", "sec_1_item_act")
                put("timestamp", "2026-12-17T12:00:00Z")
                putJsonObject("context") {}
            }
        }
        val formParts = session.onAction(bookAction)
        val formA2ui = formParts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
        val formSurface = formA2ui.filterIsInstance<CreateSurface>().single()
        assertTrue(formA2ui.any { it is UpdateDataModel })

        // 3. Submit Reservation -> Confirmation
        val submitAction = buildJsonObject {
            put("version", "1.0")
            putJsonObject("action") {
                put("name", "submit_act_0")
                put("surfaceId", formSurface.surfaceId)
                put("sourceComponentId", "sec_2_act_0")
                put("timestamp", "2026-12-17T12:01:00Z")
                putJsonObject("context") {
                    put("partySize", "4")
                    put("reservationDate", "2026-12-18")
                    put("reservationTime", "19:30")
                    put("dietary", "Vegetarian")
                }
            }
        }
        val confirmParts = session.onAction(submitAction)
        val confirmA2ui = confirmParts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
        assertEquals(1, confirmA2ui.filterIsInstance<CreateSurface>().size)
    }
}
