package dev.fediim.anysdui.sample.booking.ondevice

import dev.fediim.anysdui.protocol.Action
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class OnDeviceStepResult(
    val stage: BookingStage,
    val prepared: PreparedBookingScreen,
    val output: OnDeviceOutput,
)

/**
 * Coordinates the 3-step Google A2UI restaurant booking flow completely on-device using the
 * `semantic_c` eval pipeline (`SemanticSpecFormatFactory` + `SemanticSpecSchema` constrained
 * decoding).
 */
class OnDeviceBookingController(
    private val prompts: OnDeviceBookingPrompts,
) {
    private val surfaceCounter = AtomicInteger(1)
    private var currentStage: BookingStage = BookingStage.SEARCH_LIST
    private var lastRestaurants: List<Restaurant> = emptyList()
    private var selectedRestaurant: Restaurant? = null

    suspend fun search(
        engine: BookingEngine,
        query: String,
        onProgress: (String) -> Unit = {},
    ): OnDeviceStepResult {
        val restaurants = OnDeviceRestaurantCatalog.getRestaurants(query)
        lastRestaurants = restaurants
        onProgress("Local tool get_restaurants -> ${restaurants.size} matches")
        val userPrompt =
            "$query\n\nRestaurants (${restaurants.size}):\n" +
                OnDeviceRestaurantCatalog.summaryForPrompt(restaurants)
        return runStage(engine, BookingStage.SEARCH_LIST, userPrompt, onProgress)
    }

    suspend fun handleAction(
        engine: BookingEngine,
        action: Action,
        onProgress: (String) -> Unit = {},
    ): OnDeviceStepResult {
        val targetStage =
            when {
                action.name == "book_restaurant" -> BookingStage.BOOKING_FORM
                action.name == "submit_booking" || action.name.startsWith("submit_") ->
                    BookingStage.CONFIRMATION
                action.name == "new_search" -> BookingStage.SEARCH_LIST
                currentStage == BookingStage.SEARCH_LIST -> BookingStage.BOOKING_FORM
                currentStage == BookingStage.BOOKING_FORM -> BookingStage.CONFIRMATION
                else -> BookingStage.SEARCH_LIST
            }

        onProgress("Action '${action.name}' -> stage $targetStage")
        return when (targetStage) {
            BookingStage.BOOKING_FORM -> {
                val chosen = resolveChosenRestaurant(action)
                selectedRestaurant = chosen
                val ctx = buildJsonObject {
                    put("restaurantName", chosen.name)
                    put("address", chosen.address)
                }
                runStage(engine, BookingStage.BOOKING_FORM, "USER_WANTS_TO_BOOK: $ctx", onProgress)
            }
            BookingStage.CONFIRMATION -> {
                val chosen = selectedRestaurant ?: lastRestaurants.firstOrNull() ?: OnDeviceRestaurantCatalog.all.first()
                val merged = buildJsonObject {
                    put("restaurantName", chosen.name)
                    put("address", chosen.address)
                    action.context.forEach { (k, v) -> put(k, v) }
                }
                runStage(engine, BookingStage.CONFIRMATION, "USER_SUBMITTED_BOOKING: $merged", onProgress)
            }
            BookingStage.SEARCH_LIST -> search(engine, "Top 3 restaurants in New York", onProgress)
        }
    }

    private fun resolveChosenRestaurant(action: Action): Restaurant {
        val explicitName = action.context["restaurantName"]?.jsonPrimitive?.contentOrNull
        if (!explicitName.isNullOrBlank()) {
            OnDeviceRestaurantCatalog.findByName(explicitName)?.let { return it }
        }
        // SemanticSpec synthesizes action button ids like `s2_act_0`, `s2_act_1`, ...
        val idx = Regex("""_act_(\d+)""").find(action.sourceComponentId)?.groupValues?.get(1)?.toIntOrNull()
        if (idx != null && idx in lastRestaurants.indices) {
            return lastRestaurants[idx]
        }
        return lastRestaurants.firstOrNull() ?: OnDeviceRestaurantCatalog.all.first()
    }

    private suspend fun runStage(
        engine: BookingEngine,
        stage: BookingStage,
        userPrompt: String,
        onProgress: (String) -> Unit,
    ): OnDeviceStepResult {
        currentStage = stage
        val system = prompts.systemPrompt(stage)
        val schema = prompts.responseSchemaFor(stage)
        val surfaceId = "booking_${stage.name.lowercase()}_${surfaceCounter.getAndIncrement()}"
        onProgress("Running $stage on ${engine.name} (~${(system.length + userPrompt.length) / 4} in-tok)...")
        val output = engine.generate(system, userPrompt, schema, onProgress)
        onProgress("Parsing & synthesizing ScreenSpec into STRICT A2UI...")
        val prepared = OnDeviceBookingJudge.prepare({ prompts.processor(surfaceId) }, output.text)
        return OnDeviceStepResult(stage, prepared, output)
    }
}
