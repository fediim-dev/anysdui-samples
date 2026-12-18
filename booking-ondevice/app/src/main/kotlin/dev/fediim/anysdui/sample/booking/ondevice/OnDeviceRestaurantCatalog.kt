package dev.fediim.anysdui.sample.booking.ondevice

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Local restaurant directory matching Google's A2UI `restaurant_finder` sample (`restaurant_data.json`).
 * Everything stays on the device; no network call is made to search or book.
 */
data class Restaurant(
    val id: String,
    val name: String,
    val cuisine: String,
    val location: String,
    val rating: String,
    val detail: String,
    val address: String,
    val imageUrl: String,
)

object OnDeviceRestaurantCatalog {
    const val BASIC_CATALOG_ID = "https://a2ui.org/specification/v1_0/catalogs/basic/catalog.json"

    val all: List<Restaurant> =
        listOf(
            Restaurant(
                id = "xian_famous_foods",
                name = "Xi'an Famous Foods",
                cuisine = "Chinese",
                location = "New York",
                rating = "4.6 ★ (3,200)",
                detail = "Hand-ripped spicy cumin lamb noodles and savory Shaanxi burgers.",
                address = "45 Bayard St, New York, NY 10013",
                imageUrl = "https://images.unsplash.com/photo-1569718212165-3a8278d5f624?w=600",
            ),
            Restaurant(
                id = "han_dynasty",
                name = "Han Dynasty",
                cuisine = "Chinese",
                location = "New York",
                rating = "4.5 ★ (2,450)",
                detail = "Fiery Sichuan classics including dan dan noodles and dry pepper chicken.",
                address = "90 3rd Ave, New York, NY 10003",
                imageUrl = "https://images.unsplash.com/photo-1585032226651-759b368d7246?w=600",
            ),
            Restaurant(
                id = "red_farm",
                name = "RedFarm",
                cuisine = "Chinese",
                location = "New York",
                rating = "4.5 ★ (2,100)",
                detail = "Inventive dim sum, Pac-Man shrimp dumplings, and pastrami egg rolls.",
                address = "529 Hudson St, New York, NY 10014",
                imageUrl = "https://images.unsplash.com/photo-1496116218417-1a781b1c416c?w=600",
            ),
            Restaurant(
                id = "joes_shanghai",
                name = "Joe's Shanghai",
                cuisine = "Chinese",
                location = "New York",
                rating = "4.4 ★ (4,800)",
                detail = "Chinatown institution famous for rich crab and pork soup dumplings.",
                address = "46 Bowery, New York, NY 10013",
                imageUrl = "https://images.unsplash.com/photo-1563245372-f21724e3856d?w=600",
            ),
            Restaurant(
                id = "cafe_china",
                name = "Cafe China",
                cuisine = "Chinese",
                location = "New York",
                rating = "4.5 ★ (1,890)",
                detail = "1930s Shanghai-style dining room serving refined Sichuan specialties.",
                address = "59 W 37th St, New York, NY 10018",
                imageUrl = "https://images.unsplash.com/photo-1525755662778-989d0524087e?w=600",
            ),
            Restaurant(
                id = "carbone",
                name = "Carbone",
                cuisine = "Italian",
                location = "New York",
                rating = "4.7 ★ (3,150)",
                detail = "Mid-century Italian-American glamour with iconic spicy rigatoni vodka.",
                address = "181 Thompson St, New York, NY 10012",
                imageUrl = "https://images.unsplash.com/photo-1551183053-bf91a1d81141?w=600",
            ),
            Restaurant(
                id = "via_carota",
                name = "Via Carota",
                cuisine = "Italian",
                location = "New York",
                rating = "4.6 ★ (2,700)",
                detail = "Rustic West Village trattoria celebrated for cacio e pepe and insalata verde.",
                address = "51 Grove St, New York, NY 10014",
                imageUrl = "https://images.unsplash.com/photo-1473093295043-cdd812d0e601?w=600",
            ),
            Restaurant(
                id = "l_artusi",
                name = "L'Artusi",
                cuisine = "Italian",
                location = "New York",
                rating = "4.6 ★ (2,980)",
                detail = "Modern Italian small plates, handmade pastas, and olive oil cake.",
                address = "228 W 10th St, New York, NY 10014",
                imageUrl = "https://images.unsplash.com/photo-1546549032-9571cd6b27df?w=600",
            ),
            Restaurant(
                id = "sushi_nakazawa",
                name = "Sushi Nakazawa",
                cuisine = "Japanese",
                location = "New York",
                rating = "4.7 ★ (1,620)",
                detail = "20-course Edomae omakase experience crafted at the hinoki counter.",
                address = "23 Commerce St, New York, NY 10014",
                imageUrl = "https://images.unsplash.com/photo-1579871494447-9811cf80d66c?w=600",
            ),
            Restaurant(
                id = "cosme",
                name = "Cosme",
                cuisine = "Mexican",
                location = "New York",
                rating = "4.6 ★ (2,340)",
                detail = "Contemporary Mexican cuisine featuring duck carnitas and husk meringue.",
                address = "35 E 21st St, New York, NY 10010",
                imageUrl = "https://images.unsplash.com/photo-1565299585323-38d6b0865b47?w=600",
            ),
        )

    private val cuisines = listOf("chinese", "italian", "japanese", "mexican")
    private val countRegex = Regex("""\b(\d{1,2})\b""")

    fun getRestaurants(query: String, defaultCount: Int = 5): List<Restaurant> {
        val lower = query.lowercase()
        val matchedCuisine = cuisines.firstOrNull { it in lower }
        val requestedCount =
            countRegex.find(lower)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, all.size)
                ?: defaultCount
        val filtered =
            if (matchedCuisine != null) {
                all.filter { it.cuisine.equals(matchedCuisine, ignoreCase = true) }
            } else {
                all
            }
        return (if (filtered.isEmpty()) all else filtered).take(requestedCount)
    }

    fun findByName(name: String): Restaurant? =
        all.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: all.firstOrNull { name.lowercase() in it.name.lowercase() }

    fun summaryForPrompt(restaurants: List<Restaurant>): String =
        restaurants.joinToString("\n") { r ->
            "- ${r.name} (${r.rating}) | ${r.address}"
        }

    fun singleColumnListMessages(
        surfaceId: String,
        title: String,
        restaurants: List<Restaurant>,
    ): JsonArray {
        val components = mutableListOf<JsonObject>()
        val cardIds = mutableListOf<String>()

        components += buildJsonObject {
            put("id", "root")
            put("component", "Column")
            putJsonArray("children") {
                add(JsonPrimitive("header"))
                add(JsonPrimitive("restaurant_list"))
            }
        }
        components += buildJsonObject {
            put("id", "header")
            put("component", "Text")
            put("text", title)
            put("variant", "body")
        }
        restaurants.forEachIndexed { idx, r ->
            cardIds += "card_$idx"
            addCard(components, idx, r)
        }
        components += buildJsonObject {
            put("id", "restaurant_list")
            put("component", "List")
            put("direction", "vertical")
            putJsonArray("children") { cardIds.forEach { add(JsonPrimitive(it)) } }
        }
        return buildJsonArray {
            add(
                buildJsonObject {
                    put("version", "1.0")
                    putJsonObject("createSurface") {
                        put("surfaceId", surfaceId)
                        put("catalogId", BASIC_CATALOG_ID)
                        put("components", JsonArray(components))
                    }
                }
            )
        }
    }

    fun twoColumnListMessages(
        surfaceId: String,
        title: String,
        restaurants: List<Restaurant>,
    ): JsonArray {
        val components = mutableListOf<JsonObject>()
        val rowIds = mutableListOf<String>()
        restaurants.chunked(2).forEachIndexed { rowIdx, pair ->
            val rowId = "row_$rowIdx"
            rowIds += rowId
            val pairIds = mutableListOf<String>()
            pair.forEachIndexed { colIdx, r ->
                val idx = rowIdx * 2 + colIdx
                pairIds += "card_$idx"
                addCard(components, idx, r, weight = 1.0)
            }
            components += buildJsonObject {
                put("id", rowId)
                put("component", "Row")
                putJsonArray("children") { pairIds.forEach { add(JsonPrimitive(it)) } }
            }
        }
        val allComponents =
            buildList {
                add(
                    buildJsonObject {
                        put("id", "root")
                        put("component", "Column")
                        putJsonArray("children") {
                            add(JsonPrimitive("header"))
                            rowIds.forEach { add(JsonPrimitive(it)) }
                        }
                    }
                )
                add(
                    buildJsonObject {
                        put("id", "header")
                        put("component", "Text")
                        put("text", title)
                        put("variant", "body")
                    }
                )
                addAll(components)
            }
        return buildJsonArray {
            add(
                buildJsonObject {
                    put("version", "1.0")
                    putJsonObject("createSurface") {
                        put("surfaceId", surfaceId)
                        put("catalogId", BASIC_CATALOG_ID)
                        put("components", JsonArray(allComponents))
                    }
                }
            )
        }
    }

    fun bookingFormMessages(
        surfaceId: String,
        restaurantName: String,
        address: String,
        imageUrl: String,
        defaultPartySize: String = "2",
        defaultTime: String = "2026-12-18T19:00:00",
    ): JsonArray {
        val components = buildJsonArray {
            add(
                buildJsonObject {
                    put("id", "root")
                    put("component", "Card")
                    put("child", "form_col")
                }
            )
            add(
                buildJsonObject {
                    put("id", "form_col")
                    put("component", "Column")
                    putJsonArray("children") {
                        add(JsonPrimitive("form_title"))
                        add(JsonPrimitive("form_address"))
                        add(JsonPrimitive("form_divider"))
                        add(JsonPrimitive("party_size"))
                        add(JsonPrimitive("reservation_time"))
                        add(JsonPrimitive("dietary"))
                        add(JsonPrimitive("submit_btn"))
                    }
                }
            )
            add(
                buildJsonObject {
                    put("id", "form_title")
                    put("component", "Text")
                    put("text", "Book a Table at $restaurantName")
                    put("variant", "body")
                }
            )
            add(
                buildJsonObject {
                    put("id", "form_address")
                    put("component", "Text")
                    put("text", address)
                    put("variant", "caption")
                }
            )
            add(
                buildJsonObject {
                    put("id", "form_divider")
                    put("component", "Divider")
                }
            )
            add(
                buildJsonObject {
                    put("id", "party_size")
                    put("component", "TextField")
                    put("label", "Party Size")
                    put("variant", "number")
                    putJsonObject("value") { put("@path", "/booking/partySize") }
                }
            )
            add(
                buildJsonObject {
                    put("id", "reservation_time")
                    put("component", "DateTimeInput")
                    put("label", "Date & Time")
                    put("enableDate", true)
                    put("enableTime", true)
                    putJsonObject("value") { put("@path", "/booking/reservationTime") }
                }
            )
            add(
                buildJsonObject {
                    put("id", "dietary")
                    put("component", "TextField")
                    put("label", "Dietary Requirements")
                    put("placeholder", "e.g., vegetarian, nut allergy")
                    putJsonObject("value") { put("@path", "/booking/dietary") }
                }
            )
            add(
                buildJsonObject {
                    put("id", "submit_btn")
                    put("component", "Button")
                    put("child", "submit_label")
                    put("variant", "primary")
                    putJsonObject("action") {
                        putJsonObject("event") {
                            put("name", "submit_booking")
                            putJsonObject("context") {
                                putJsonObject("restaurantName") {
                                    put("@path", "/booking/restaurantName")
                                }
                                putJsonObject("partySize") { put("@path", "/booking/partySize") }
                                putJsonObject("reservationTime") {
                                    put("@path", "/booking/reservationTime")
                                }
                                putJsonObject("dietary") { put("@path", "/booking/dietary") }
                                putJsonObject("address") { put("@path", "/booking/address") }
                                putJsonObject("imageUrl") { put("@path", "/booking/imageUrl") }
                            }
                        }
                    }
                }
            )
            add(
                buildJsonObject {
                    put("id", "submit_label")
                    put("component", "Text")
                    put("text", "Submit Reservation")
                }
            )
        }
        return buildJsonArray {
            add(
                buildJsonObject {
                    put("version", "1.0")
                    putJsonObject("createSurface") {
                        put("surfaceId", surfaceId)
                        put("catalogId", BASIC_CATALOG_ID)
                        put("components", components)
                    }
                }
            )
            add(
                buildJsonObject {
                    put("version", "1.0")
                    putJsonObject("updateDataModel") {
                        put("surfaceId", surfaceId)
                        put("path", "/booking")
                        putJsonObject("value") {
                            put("restaurantName", restaurantName)
                            put("address", address)
                            put("imageUrl", imageUrl)
                            put("partySize", defaultPartySize)
                            put("reservationTime", defaultTime)
                            put("dietary", "")
                        }
                    }
                }
            )
        }
    }

    fun confirmationMessages(
        surfaceId: String,
        restaurantName: String,
        address: String,
        partySize: String,
        reservationTime: String,
        dietary: String,
        confirmationCode: String,
    ): JsonArray {
        val dietaryDisplay = dietary.ifBlank { "None specified" }
        val components = buildJsonArray {
            add(
                buildJsonObject {
                    put("id", "root")
                    put("component", "Card")
                    put("child", "confirm_col")
                }
            )
            add(
                buildJsonObject {
                    put("id", "confirm_col")
                    put("component", "Column")
                    putJsonArray("children") {
                        add(JsonPrimitive("confirm_header"))
                        add(JsonPrimitive("confirm_divider"))
                        add(JsonPrimitive("confirm_address"))
                        add(JsonPrimitive("confirm_party"))
                        add(JsonPrimitive("confirm_time"))
                        add(JsonPrimitive("confirm_dietary"))
                        add(JsonPrimitive("confirm_code"))
                        add(JsonPrimitive("new_search_btn"))
                    }
                }
            )
            add(
                buildJsonObject {
                    put("id", "confirm_header")
                    put("component", "Row")
                    putJsonArray("children") {
                        add(JsonPrimitive("confirm_icon"))
                        add(JsonPrimitive("confirm_title"))
                    }
                }
            )
            add(
                buildJsonObject {
                    put("id", "confirm_icon")
                    put("component", "Icon")
                    put("name", "check")
                }
            )
            add(
                buildJsonObject {
                    put("id", "confirm_title")
                    put("component", "Text")
                    put("text", "Booking Confirmed at $restaurantName")
                    put("variant", "body")
                }
            )
            add(
                buildJsonObject {
                    put("id", "confirm_divider")
                    put("component", "Divider")
                }
            )
            add(
                buildJsonObject {
                    put("id", "confirm_address")
                    put("component", "Text")
                    put("text", "Address: $address")
                    put("variant", "caption")
                }
            )
            add(
                buildJsonObject {
                    put("id", "confirm_party")
                    put("component", "Text")
                    put("text", "Party Size: $partySize guests")
                    put("variant", "body")
                }
            )
            add(
                buildJsonObject {
                    put("id", "confirm_time")
                    put("component", "Text")
                    put("text", "Date & Time: $reservationTime")
                    put("variant", "body")
                }
            )
            add(
                buildJsonObject {
                    put("id", "confirm_dietary")
                    put("component", "Text")
                    put("text", "Dietary Requirements: $dietaryDisplay")
                    put("variant", "caption")
                }
            )
            add(
                buildJsonObject {
                    put("id", "confirm_code")
                    put("component", "Text")
                    put("text", "Confirmation Code: $confirmationCode")
                    put("variant", "caption")
                }
            )
            add(
                buildJsonObject {
                    put("id", "new_search_btn")
                    put("component", "Button")
                    put("child", "new_search_label")
                    put("variant", "default")
                    putJsonObject("action") {
                        putJsonObject("event") { put("name", "new_search") }
                    }
                }
            )
            add(
                buildJsonObject {
                    put("id", "new_search_label")
                    put("component", "Text")
                    put("text", "Find Another Restaurant")
                }
            )
        }
        return buildJsonArray {
            add(
                buildJsonObject {
                    put("version", "1.0")
                    putJsonObject("createSurface") {
                        put("surfaceId", surfaceId)
                        put("catalogId", BASIC_CATALOG_ID)
                        put("components", components)
                    }
                }
            )
        }
    }

    private fun addCard(
        components: MutableList<JsonObject>,
        idx: Int,
        r: Restaurant,
        weight: Double? = null,
    ) {
        components += buildJsonObject {
            put("id", "card_$idx")
            put("component", "Card")
            put("child", "col_$idx")
            if (weight != null) put("weight", weight)
        }
        components += buildJsonObject {
            put("id", "col_$idx")
            put("component", "Column")
            putJsonArray("children") {
                add(JsonPrimitive("name_$idx"))
                add(JsonPrimitive("addr_$idx"))
                add(JsonPrimitive("book_btn_$idx"))
            }
        }
        components += buildJsonObject {
            put("id", "name_$idx")
            put("component", "Text")
            put("text", "${r.name} · ${r.rating}")
            put("variant", "body")
        }
        components += buildJsonObject {
            put("id", "addr_$idx")
            put("component", "Text")
            put("text", "${r.address} — ${r.detail}")
            put("variant", "caption")
        }
        components += buildJsonObject {
            put("id", "book_btn_$idx")
            put("component", "Button")
            put("child", "book_label_$idx")
            put("variant", "primary")
            putJsonObject("action") {
                putJsonObject("event") {
                    put("name", "book_restaurant")
                    putJsonObject("context") {
                        put("restaurantName", r.name)
                        put("address", r.address)
                    }
                }
            }
        }
        components += buildJsonObject {
            put("id", "book_label_$idx")
            put("component", "Text")
            put("text", "Book Now")
        }
    }
}
