package dev.fediim.anysdui.sample.booking.agent

/**
 * Deterministic offline booking model emitting typed `ScreenSpec` JSON so offline mode and unit
 * tests exercise the exact same `SemanticSpecFormatFactory` + `SemanticLayoutSynthesizer` pipeline
 * as live Gemini.
 */
fun scriptedBookingModel(): BookingModel = { _, turns ->
    val last = turns.last().text
    val spec =
        when {
            last.startsWith("USER_WANTS_TO_BOOK:") -> {
                val payload = parseContextPayload(last.substringAfter("USER_WANTS_TO_BOOK:").trim())
                val name = payload.restaurantName ?: "Xi'an Famous Foods"
                val address =
                    payload.address ?: RestaurantCatalog.findByName(name)?.address ?: "New York, NY"
                ScreenSpecDto(
                    title = "Book a Table at $name",
                    kind = "form",
                    sections =
                        listOf(
                            ScreenSectionDto.Header(
                                title = "Book a Table at $name",
                                subtitle = address,
                                badge = "Reservation",
                            ),
                            ScreenSectionDto.Fields(
                                fields =
                                    listOf(
                                        FormFieldDto("partySize", "Party Size", "number", "2", true),
                                        FormFieldDto("reservationDate", "Date", "date", "2026-12-18", true),
                                        FormFieldDto("reservationTime", "Time", "time", "19:00", true),
                                        FormFieldDto(
                                            "dietary",
                                            "Dietary Requirements",
                                            "text",
                                            "e.g., vegetarian, nut allergy",
                                            false,
                                        ),
                                    )
                            ),
                            ScreenSectionDto.Actions(
                                items =
                                    listOf(
                                        ActionItemDto(
                                            label = "Submit Reservation",
                                            emphasis = "primary",
                                            submitsForm = true,
                                        )
                                    )
                            ),
                        ),
                )
            }
            last.startsWith("USER_SUBMITTED_BOOKING:") -> {
                val payload =
                    parseContextPayload(last.substringAfter("USER_SUBMITTED_BOOKING:").trim())
                val name = payload.restaurantName ?: "Xi'an Famous Foods"
                val address =
                    payload.address ?: RestaurantCatalog.findByName(name)?.address ?: "New York, NY"
                val partySize = payload.partySize ?: "2"
                val date = payload.reservationDate ?: "2026-12-18"
                val time = payload.reservationTime ?: "19:00"
                val dietary = payload.dietary.orEmpty().ifBlank { "None specified" }
                val code = "RES-${1000 + (name.hashCode() and 0x1FFF)}"
                ScreenSpecDto(
                    title = "Booking Confirmed at $name",
                    kind = "detail",
                    sections =
                        listOf(
                            ScreenSectionDto.Header(
                                title = "Booking Confirmed at $name",
                                subtitle = address,
                                icon = "check",
                                badge = code,
                            ),
                            ScreenSectionDto.ItemList(
                                dataPath = "/summary",
                                titlePath = "title",
                                subtitlePath = "subtitle",
                                sampleItems =
                                    listOf(
                                        ListItemDto("Party Size", "$partySize guests"),
                                        ListItemDto("Date & Time", "$date $time"),
                                        ListItemDto("Dietary Requirements", dietary),
                                    ),
                            ),
                            ScreenSectionDto.Actions(
                                items =
                                    listOf(
                                        ActionItemDto(
                                            label = "Find Another Restaurant",
                                            emphasis = "secondary",
                                            submitsForm = false,
                                        )
                                    )
                            ),
                        ),
                )
            }
            else -> {
                val userQuery = last.substringBefore("\n\n[TOOL get_restaurants").trim()
                val restaurants = RestaurantCatalog.getRestaurants(userQuery)
                val title =
                    if (restaurants.map { it.cuisine }.distinct().size == 1) {
                        "Top ${restaurants.size} ${restaurants.first().cuisine} Restaurants"
                    } else {
                        "Top ${restaurants.size} Restaurants in New York"
                    }
                ScreenSpecDto(
                    title = title,
                    kind = "list",
                    sections =
                        listOf(
                            ScreenSectionDto.Header(
                                title = title,
                                subtitle = "Tap Book Now on any restaurant to reserve",
                                badge = "${restaurants.size} found",
                            ),
                            ScreenSectionDto.ItemList(
                                dataPath = "/restaurants",
                                titlePath = "title",
                                subtitlePath = "subtitle",
                                trailingAction = "Book Now",
                                sampleItems =
                                    restaurants.map { r ->
                                        ListItemDto(
                                            title = "${r.name} · ${r.rating}",
                                            subtitle = "${r.address} — ${r.detail}",
                                        )
                                    },
                            ),
                        ),
                )
            }
        }
    BookingLlmJson.encodeToString(ScreenSpecDto.serializer(), spec)
}

private fun parseContextPayload(raw: String): BookingContextPayload =
    runCatching { BookingLlmJson.decodeFromString<BookingContextPayload>(raw) }
        .getOrDefault(BookingContextPayload())
