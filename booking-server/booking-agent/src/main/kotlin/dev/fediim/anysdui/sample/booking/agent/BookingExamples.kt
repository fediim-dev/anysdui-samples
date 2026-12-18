package dev.fediim.anysdui.sample.booking.agent

import dev.fediim.anysdui.protocol.A2uiJson
import dev.fediim.anysdui.protocol.A2uiMessage
import dev.fediim.anysdui.protocol.A2uiMessageSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * The four canonical A2UI v1.0 UI templates from Google's `restaurant_finder` booking sample,
 * built on the unified Material 3 catalog (`urn:anysdui:compose-material3:1.13.0`) with proper
 * Material 3 card elevation, `M3ListItem` padding, and `Column` containers (never nested `List`
 * inside a scrolling chat feed):
 *
 * 1. [singleColumnListMessages] (<= 5 restaurants)
 * 2. [twoColumnListMessages] (> 5 restaurants)
 * 3. [bookingFormMessages] (party size, date & time, dietary requirements, Submit Reservation)
 * 4. [confirmationMessages] (booking confirmation summary + Find Another Restaurant)
 */
object BookingExamples {
    const val MATERIAL3_CATALOG_ID = "urn:anysdui:compose-material3:1.13.0"
    const val BASIC_CATALOG_ID = "https://a2ui.org/specification/v1_0/catalogs/basic/catalog.json"

    fun singleColumnListMessages(
        surfaceId: String,
        title: String,
        restaurants: List<Restaurant>,
    ): JsonArray {
        val components = mutableListOf<JsonObject>()
        val cardIds = mutableListOf<String>()

        restaurants.forEachIndexed { index, r ->
            cardIds += "card_$index"
            addRestaurantCard(components, index, r)
        }

        val allComponents =
            buildList {
                add(
                    buildJsonObject {
                        put("id", "root")
                        put("component", "Column")
                        putJsonArray("children") {
                            add(JsonPrimitive("header"))
                            add(JsonPrimitive("restaurant_list"))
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
                add(
                    buildJsonObject {
                        put("id", "restaurant_list")
                        put("component", "Column")
                        putJsonArray("children") { cardIds.forEach { add(JsonPrimitive(it)) } }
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
                        put("catalogId", MATERIAL3_CATALOG_ID)
                        put("components", JsonArray(allComponents))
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
            val pairCardIds = mutableListOf<String>()
            pair.forEachIndexed { colIdx, r ->
                val idx = rowIdx * 2 + colIdx
                pairCardIds += "card_$idx"
                addRestaurantCard(components, idx, r, weighted = true)
            }
            components += buildJsonObject {
                put("id", rowId)
                put("component", "Row")
                putJsonArray("children") { pairCardIds.forEach { add(JsonPrimitive(it)) } }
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
                        put("catalogId", MATERIAL3_CATALOG_ID)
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
                    put("component", "M3ElevatedCard")
                    putJsonArray("content") { add(JsonPrimitive("form_col")) }
                    putJsonArray("modifier") {
                        add(buildJsonObject { put("type", "fillMaxWidth") })
                        add(
                            buildJsonObject {
                                put("type", "padding")
                                put("vertical", 4)
                            }
                        )
                    }
                }
            )
            add(
                buildJsonObject {
                    put("id", "form_col")
                    put("component", "Column")
                    putJsonArray("children") {
                        add(JsonPrimitive("form_header"))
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
                    put("id", "form_header")
                    put("component", "M3ListItem")
                    put("headlineContent", "form_title")
                    put("supportingContent", "form_address")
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
                        put("catalogId", MATERIAL3_CATALOG_ID)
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
                    put("component", "M3ElevatedCard")
                    putJsonArray("content") { add(JsonPrimitive("confirm_col")) }
                    putJsonArray("modifier") {
                        add(buildJsonObject { put("type", "fillMaxWidth") })
                        add(
                            buildJsonObject {
                                put("type", "padding")
                                put("vertical", 4)
                            }
                        )
                    }
                }
            )
            add(
                buildJsonObject {
                    put("id", "confirm_col")
                    put("component", "Column")
                    putJsonArray("children") {
                        add(JsonPrimitive("confirm_header"))
                        add(JsonPrimitive("confirm_divider"))
                        add(JsonPrimitive("confirm_party_item"))
                        add(JsonPrimitive("confirm_time_item"))
                        add(JsonPrimitive("confirm_dietary_item"))
                        add(JsonPrimitive("new_search_btn"))
                    }
                }
            )
            add(
                buildJsonObject {
                    put("id", "confirm_header")
                    put("component", "M3ListItem")
                    put("leadingContent", "confirm_icon")
                    put("headlineContent", "confirm_title")
                    put("supportingContent", "confirm_address")
                    put("trailingContent", "confirm_code")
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
                    put("id", "confirm_address")
                    put("component", "Text")
                    put("text", address)
                    put("variant", "caption")
                }
            )
            add(
                buildJsonObject {
                    put("id", "confirm_code")
                    put("component", "Text")
                    put("text", confirmationCode)
                    put("variant", "caption")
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
                    put("id", "confirm_party_item")
                    put("component", "M3ListItem")
                    put("headlineContent", "confirm_party")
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
                    put("id", "confirm_time_item")
                    put("component", "M3ListItem")
                    put("headlineContent", "confirm_time")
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
                    put("id", "confirm_dietary_item")
                    put("component", "M3ListItem")
                    put("headlineContent", "confirm_dietary")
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
                        put("catalogId", MATERIAL3_CATALOG_ID)
                        put("components", components)
                    }
                }
            )
        }
    }

    /** Few-shot examples passed to [dev.fediim.anysdui.agent.processor.A2uiGenerator]. */
    fun fewShotExamples(): List<List<A2uiMessage>> {
        val sampleRestaurants = RestaurantCatalog.all.take(2)
        val first = sampleRestaurants.first()
        return listOf(
            decodeMessages(
                singleColumnListMessages("example_list", "Top Chinese Restaurants", sampleRestaurants)
            ),
            decodeMessages(
                bookingFormMessages(
                    surfaceId = "example_booking",
                    restaurantName = first.name,
                    address = first.address,
                    imageUrl = first.imageUrl,
                )
            ),
            decodeMessages(
                confirmationMessages(
                    surfaceId = "example_confirmation",
                    restaurantName = first.name,
                    address = first.address,
                    partySize = "2",
                    reservationTime = "2026-12-18T19:00:00",
                    dietary = "Vegetarian",
                    confirmationCode = "RES-4821",
                )
            ),
        )
    }

    private fun decodeMessages(array: JsonArray): List<A2uiMessage> =
        A2uiJson.decodeFromString(ListSerializer(A2uiMessageSerializer), array.toString())

    private fun addRestaurantCard(
        components: MutableList<JsonObject>,
        index: Int,
        r: Restaurant,
        weighted: Boolean = false,
    ) {
        val cardId = "card_$index"
        val itemId = "item_$index"
        val nameId = "name_$index"
        val metaId = "meta_$index"
        val btnId = "book_btn_$index"
        val btnLabelId = "book_label_$index"

        components += buildJsonObject {
            put("id", cardId)
            put("component", "M3ElevatedCard")
            putJsonArray("content") { add(JsonPrimitive(itemId)) }
            putJsonArray("modifier") {
                add(
                    buildJsonObject {
                        put("type", "padding")
                        put("vertical", 6)
                        if (weighted) put("horizontal", 4)
                    }
                )
                if (weighted) {
                    add(
                        buildJsonObject {
                            put("type", "weight")
                            put("weight", 1)
                        }
                    )
                } else {
                    add(buildJsonObject { put("type", "fillMaxWidth") })
                }
            }
        }
        components += buildJsonObject {
            put("id", itemId)
            put("component", "M3ListItem")
            put("headlineContent", nameId)
            put("supportingContent", metaId)
            put("trailingContent", btnId)
        }
        components += buildJsonObject {
            put("id", nameId)
            put("component", "Text")
            put("text", "${r.name} · ${r.rating}")
            put("variant", "body")
        }
        components += buildJsonObject {
            put("id", metaId)
            put("component", "Text")
            put("text", "${r.address}\n${r.detail}")
            put("variant", "caption")
        }
        components += buildJsonObject {
            put("id", btnId)
            put("component", "Button")
            put("child", btnLabelId)
            put("variant", "primary")
            putJsonObject("action") {
                putJsonObject("event") {
                    put("name", "book_restaurant")
                    putJsonObject("context") {
                        put("restaurantName", r.name)
                        put("address", r.address)
                        put("imageUrl", r.imageUrl)
                    }
                }
            }
        }
        components += buildJsonObject {
            put("id", btnLabelId)
            put("component", "Text")
            put("text", "Book Now")
        }
    }
}
