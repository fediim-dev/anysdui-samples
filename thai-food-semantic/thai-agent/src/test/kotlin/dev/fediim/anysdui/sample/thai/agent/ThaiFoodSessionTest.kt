package dev.fediim.anysdui.sample.thai.agent

import dev.fediim.anysdui.agent.parser.A2uiPart
import dev.fediim.anysdui.protocol.CreateSurface
import dev.fediim.anysdui.protocol.UpdateComponents
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

class ThaiFoodSessionTest {
    private val capabilitiesJson =
        """{"1.0":{"supportedCatalogIds":["${ThaiFoodCatalog.MATERIAL3_CATALOG_ID}","${ThaiFoodCatalog.BASIC_CATALOG_ID}","${ThaiFoodCatalog.CUSTOM_CATALOG_ID}"]}}"""

    @Test
    fun fullVideoWorkflowCompilesCleanlyViaCallSyntaxAndAgenticActions() = runBlocking {
        val session =
            ThaiFoodSession(
                generator = loadThaiGenerator(),
                model = scriptedThaiFoodModel(),
                capabilitiesJson = capabilitiesJson,
            )
        assertTrue(
            session.systemPrompt.contains("Design guides:"),
            "Expected built-in AnySDUI DesignGuides in CallSyntax system prompt",
        )

        // 1. Thai recipes (Tabs + M3OutlinedCard + Dish Images)
        val recipesRes = session.onUserText("Show me some recipes for Thai food")
        val recipesMsgs = recipesRes.parts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
        assertTrue(recipesMsgs.filterIsInstance<CreateSurface>().isNotEmpty())
        assertTrue(recipesMsgs.toString().contains("\"Tabs\""), "Expected Tabs component")
        assertTrue(recipesMsgs.toString().contains("\"M3OutlinedCard\""), "Expected M3OutlinedCard")
        assertTrue(recipesMsgs.toString().contains("\"Image\""), "Expected dish Image in tabs")

        // 2. Step-by-step Pad Thai + Image + Slider + live ScaledIngredients
        val stepRes = session.onUserText("Show me a step-by-step recipe for pad Thai")
        val stepMsgs = stepRes.parts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
        assertTrue(stepMsgs.toString().contains("Servings"))
        assertTrue(stepMsgs.toString().contains("\"Image\""), "Expected Image component")
        assertTrue(stepMsgs.toString().contains("\"ScaledIngredients\""), "Expected ScaledIngredients")
        val stepSurfaceId = stepMsgs.filterIsInstance<CreateSurface>().single().surfaceId

        // 3. In-place edit: Max 4 servings reuses stepSurfaceId (no duplicate CreateSurface)
        val fourRes = session.onUserText("Make a maximum of four servings")
        val fourMsgs = fourRes.parts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
        assertTrue(fourMsgs.filterIsInstance<CreateSurface>().isEmpty(), "Expected in-place update without CreateSurface")
        assertTrue(fourMsgs.filterIsInstance<UpdateComponents>().isNotEmpty(), "Expected UpdateComponents")
        assertTrue(fourMsgs.toString().contains(stepSurfaceId))

        // 4. Pad Thai video (inline Video component via anysdui-compose-media)
        val videoRes = session.onUserText("Show me a video of how to cook pad Thai")
        val videoMsgs = videoRes.parts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
        assertTrue(videoMsgs.toString().contains("\"Video\""), "Expected inline Video component")

        // 5. Rateable Pad Thai (Image + custom StarRating) + open_video action + submit_rating
        val rateRes = session.onUserText("Show me a rateable recipe of pad Thai")
        val rateMsgs = rateRes.parts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
        assertTrue(rateMsgs.toString().contains("\"Image\""))
        assertTrue(rateMsgs.toString().contains("StarRating"))
        val rateId = rateMsgs.filterIsInstance<CreateSurface>().single().surfaceId

        val openVideoAction = buildJsonObject {
            put("version", "1.0")
            putJsonObject("action") {
                put("name", "open_video")
                put("surfaceId", rateId)
                put("sourceComponentId", "watch_btn")
                put("timestamp", "2026-12-18T00:00:00Z")
                putJsonObject("context") {
                    put("url", ThaiFoodCatalog.recipes.first().videoSearchUrl)
                }
            }
        }
        val watchRes = session.onAction(openVideoAction)
        assertTrue(watchRes.parts.toString().contains("Opening video tutorial"))

        val submitRatingAction = buildJsonObject {
            put("version", "1.0")
            putJsonObject("action") {
                put("name", "submit_rating")
                put("surfaceId", rateId)
                put("sourceComponentId", "rate_submit_btn")
                put("timestamp", "2026-12-18T00:00:30Z")
                putJsonObject("context") {
                    put("rating", "5")
                    put("notes", "Crispy peanuts and great tamarind balance")
                }
            }
        }
        val ratingSavedRes = session.onAction(submitRatingAction)
        val ratingSavedMsgs = ratingSavedRes.parts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
        assertTrue(ratingSavedMsgs.toString().contains("5 / 5 stars"))

        // 6. London restaurants (Editorial vertical M3OutlinedCard + M3FilterChip + 3 distinct photos)
        val restRes = session.onUserText("Show me restaurants in London where I can eat pad Thai")
        val restMsgs = restRes.parts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
        assertTrue(restMsgs.toString().contains("M3OutlinedCard"))
        assertTrue(restMsgs.toString().contains("M3FilterChip"))
        assertTrue(restMsgs.toString().contains("M3FilledTonalButton"))
        assertTrue(restMsgs.toString().contains("rg9ze01763479093.jpg"), "Expected Rosa's Thai photo")
        assertTrue(restMsgs.toString().contains("2wx8cm1763373419.jpg"), "Expected Som Saa photo")
        assertTrue(restMsgs.toString().contains("uuuspp1468263334.jpg"), "Expected Kiln photo")
        val restId = restMsgs.filterIsInstance<CreateSurface>().single().surfaceId

        // 6b. Clicking M3FilterChip("Spitalfields") filters in-place instead of opening booking!
        val filterAction = buildJsonObject {
            put("version", "1.0")
            putJsonObject("action") {
                put("name", "filter_neighborhood")
                put("surfaceId", restId)
                put("sourceComponentId", "chip_spitalfields")
                put("timestamp", "2026-12-18T00:00:45Z")
                putJsonObject("context") { put("area", "Spitalfields") }
            }
        }
        val filteredRes = session.onAction(filterAction)
        val filteredMsgs = filteredRes.parts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
        assertTrue(filteredMsgs.filterIsInstance<CreateSurface>().isEmpty(), "Expected in-place filter update")
        assertTrue(filteredMsgs.toString().contains("Som Saa"))
        assertTrue(!filteredMsgs.toString().contains("Book Table"), "Filter chip must NOT open booking form")

        // 6c. Clicking "Reserve at Som Saa" opens booking form for Som Saa with NO recipe ingredients
        val bookAction = buildJsonObject {
            put("version", "1.0")
            putJsonObject("action") {
                put("name", "book_restaurant")
                put("surfaceId", restId)
                put("sourceComponentId", "reserve_som_saa")
                put("timestamp", "2026-12-18T00:01:00Z")
                putJsonObject("context") { put("restaurantName", "Som Saa") }
            }
        }
        val formRes = session.onAction(bookAction)
        val formMsgs = formRes.parts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
        assertTrue(formMsgs.toString().contains("Book Table at Som Saa"))
        assertTrue(!formMsgs.toString().contains("ScaledIngredients"))
        val formId = formMsgs.filterIsInstance<CreateSurface>().single().surfaceId

        val submitBooking = buildJsonObject {
            put("version", "1.0")
            putJsonObject("action") {
                put("name", "submit_booking")
                put("surfaceId", formId)
                put("sourceComponentId", "submit_btn")
                put("timestamp", "2026-12-18T00:02:00Z")
                putJsonObject("context") {
                    put("restaurantName", "Som Saa")
                    put("partySize", "4")
                    put("reservationDate", "2026-12-19")
                    put("reservationTime", "20:00")
                }
            }
        }
        val confirmRes = session.onAction(submitBooking)
        val confirmMsgs = confirmRes.parts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
        assertTrue(confirmMsgs.toString().contains("Reservation Confirmed at Som Saa"))
    }

    @Test
    fun benchmarkShowsCallSyntaxReducesPromptAndOutputTokensVsRawA2ui() = runBlocking {
        val m3Catalog = loadCatalog("/catalog-material3.json")
        val customCatalog = loadCatalog("/thai-custom-catalog.json")
        val rows =
            ThaiBenchmark.run(
                material3Catalog = m3Catalog,
                customCatalog = customCatalog,
                capabilitiesJson = capabilitiesJson,
                env = emptyMap(),
            )
        assertTrue(rows.size == 4)
        println("=== AnySDUI CallSyntax (Pruned M3 + DesignGuides) vs Raw A2UI DirectJson (Full M3) ===")
        rows.forEach { r ->
            println(
                "${r.scenario}: prompt ${r.callSyntaxPromptTokens} vs ${r.rawPromptTokens} tok | " +
                    "output ${r.callSyntaxOutputTokens} vs ${r.rawOutputTokens} tok (${String.format("%.1fx", r.tokenReductionFactor)} smaller) | " +
                    "compile ${r.callSyntaxLatencyMs} ms"
            )
        }
        rows.forEach { row ->
            assertTrue(
                row.callSyntaxPromptTokens < row.rawPromptTokens,
                "Expected CallSyntax prompt (${row.callSyntaxPromptTokens}) < raw (${row.rawPromptTokens})",
            )
            assertTrue(
                row.callSyntaxOutputTokens < row.rawOutputTokens,
                "Expected CallSyntax output (${row.callSyntaxOutputTokens}) < raw (${row.rawOutputTokens})",
            )
        }
    }

    @Test
    fun streamingModeEmitsProgressiveValidSnapshotsAndDeduplicatesCreateSurface() = runBlocking {
        val session =
            ThaiFoodSession(
                generator = loadThaiGenerator(),
                model = scriptedThaiFoodModel(),
                capabilitiesJson = capabilitiesJson,
                streamingModel = chunkedFallbackStreamingModel(scriptedThaiFoodModel(), chunkSize = 80, delayMs = 0L),
            )
        val emitted = mutableListOf<List<dev.fediim.anysdui.protocol.A2uiMessage>>()
        val res =
            session.onUserTextStreaming("Show me restaurants in London where I can eat pad Thai") { parts, _ ->
                val msgs = parts.filterIsInstance<A2uiPart>().flatMap { it.a2ui }
                if (msgs.isNotEmpty()) emitted += msgs
            }
        assertTrue(emitted.size >= 2, "Expected multiple progressive A2UI chunks, got ${emitted.size}")
        val createCount = emitted.flatten().filterIsInstance<CreateSurface>().size
        assertTrue(createCount == 1, "Expected exactly 1 CreateSurface across stream chunks, got $createCount")
        assertTrue(res.metrics.format == "CallSyntax Stream")
        assertTrue(emitted.flatten().toString().contains("Som Saa"))
        assertTrue(emitted.flatten().toString().contains("Kiln"))
    }
}
