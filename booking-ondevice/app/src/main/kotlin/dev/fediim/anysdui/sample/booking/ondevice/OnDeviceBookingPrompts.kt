package dev.fediim.anysdui.sample.booking.ondevice

import dev.fediim.anysdui.agent.format.semantic.SemanticSpecFormatFactory
import dev.fediim.anysdui.agent.format.semantic.SemanticSpecOptions
import dev.fediim.anysdui.agent.processor.A2uiGenerator
import dev.fediim.anysdui.agent.processor.A2uiRendererCapabilities
import dev.fediim.anysdui.agent.processor.A2uiRequestProcessor
import dev.fediim.anysdui.agent.processor.CatalogConfig
import dev.fediim.anysdui.validation.catalog.RcCatalog
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

enum class BookingStage {
    SEARCH_LIST,
    BOOKING_FORM,
    CONFIRMATION,
}

/**
 * Optimized on-device `semantic_c` pipeline for Gemma 4 E2B Tensor G6 NPU and Gemini Nano:
 *
 * 1. **Ultra-compact stage prompts (~150-180 tokens)** — omits unused ontology section types
 *    (`chart`, `tabs`, `overlay`, `model3d`, `mcpApp`, `requirements`, `explanation`) so
 *    `input + output` stays inside the fast Tensor G6 NPU `cache_640` / `cache_1024` bucket
 *    instead of crossing 1,536 tokens into the 4x-slower `decode_cache_4096` bucket.
 * 2. **Stage-tight `ScreenSpec` JSON Schemas** ([responseSchemaFor]) — 100% valid `ScreenSpec`
 *    JSON parsed natively by `SemanticSpecFormatFactory`, bounded with `additionalProperties: false`,
 *    `minItems`/`maxItems`, and `maxLength` so constrained decoding cannot loop.
 */
class OnDeviceBookingPrompts(
    basicCatalog: JsonObject,
    @Suppress("UNUSED_PARAMETER") commonTypes: JsonObject = JsonObject(emptyMap()),
    @Suppress("UNUSED_PARAMETER") material3Catalog: JsonObject? = null,
) {
    private fun parseCatalog(json: JsonObject): RcCatalog {
        val declared = (json["protocolVersion"] as? JsonPrimitive)?.content
        return RcCatalog.fromJson(
            json,
            protocolVersion = if (declared.isNullOrEmpty()) "1.0" else null,
        )
    }

    private val basicRc: RcCatalog = parseCatalog(basicCatalog)
    private val capabilities =
        A2uiRendererCapabilities(supportedCatalogIds = listOf(basicRc.catalogId))

    /** Kept for compatibility with tests checking the default schema. */
    val responseSchemaJson: String by lazy { responseSchemaFor(BookingStage.SEARCH_LIST) }

    fun processor(surfaceId: String = "booking_surface"): A2uiRequestProcessor =
        A2uiGenerator(
                catalogs = listOf(CatalogConfig(basicRc)),
                inferenceFormatFactory =
                    SemanticSpecFormatFactory(
                        options =
                            SemanticSpecOptions(
                                surfaceId = surfaceId,
                                catalogId = basicRc.catalogId,
                            ),
                    ),
            )
            .createProcessor(capabilities)

    fun systemPrompt(stage: BookingStage): String =
        when (stage) {
            BookingStage.SEARCH_LIST ->
                """Emit compact single-line ScreenSpec JSON matching the schema.
Rules: kind="list". sections=[header(title,subtitle), list(dataPath="/restaurants",titlePath="title",subtitlePath="subtitle",trailingAction="Book Now",sampleItems=[{title,subtitle}])].
Put each restaurant's name in title, and rating+address in subtitle. Keep text short."""
            BookingStage.BOOKING_FORM ->
                """Emit compact single-line ScreenSpec JSON matching the schema.
Rules: kind="form". sections=[header(title,subtitle), fields([partySize(number),reservationDate(date),reservationTime(time),dietary(text)]), actions([Submit Reservation, submitsForm=true])].
Include the restaurant name and address in header."""
            BookingStage.CONFIRMATION ->
                """Emit compact single-line ScreenSpec JSON matching the schema.
Rules: kind="detail". sections=[header(title="Booking Confirmed",subtitle=restaurant+address,badge="RES-4821"), list(dataPath="/summary",titlePath="title",subtitlePath="subtitle",sampleItems=[Party Size,Date & Time,Dietary]), actions([Find Another Restaurant, submitsForm=false])]."""
        }

    fun responseSchemaFor(stage: BookingStage): String =
        when (stage) {
            BookingStage.SEARCH_LIST -> searchListSchema()
            BookingStage.BOOKING_FORM -> bookingFormSchema()
            BookingStage.CONFIRMATION -> confirmationSchema()
        }.toString()

    private fun headerSchema(withBadge: Boolean = false): JsonObject = buildJsonObject {
        put("type", "object")
        put("additionalProperties", false)
        putJsonArray("required") {
            add(JsonPrimitive("type"))
            add(JsonPrimitive("title"))
            add(JsonPrimitive("subtitle"))
            if (withBadge) add(JsonPrimitive("badge"))
        }
        putJsonObject("properties") {
            putJsonObject("type") { put("const", "header") }
            putJsonObject("title") {
                put("type", "string")
                put("maxLength", 48)
            }
            putJsonObject("subtitle") {
                put("type", "string")
                put("maxLength", 72)
            }
            if (withBadge) {
                putJsonObject("badge") {
                    put("type", "string")
                    put("maxLength", 16)
                }
            }
        }
    }

    private fun searchListSchema(): JsonObject = buildJsonObject {
        put("type", "object")
        put("additionalProperties", false)
        putJsonArray("required") {
            add(JsonPrimitive("title"))
            add(JsonPrimitive("kind"))
            add(JsonPrimitive("sections"))
        }
        putJsonObject("properties") {
            putJsonObject("title") {
                put("type", "string")
                put("maxLength", 40)
            }
            putJsonObject("kind") { put("const", "list") }
            putJsonObject("sections") {
                put("type", "array")
                put("minItems", 2)
                put("maxItems", 2)
                putJsonObject("items") {
                    put(
                        "anyOf",
                        buildJsonArray {
                            add(headerSchema())
                            add(
                                buildJsonObject {
                                    put("type", "object")
                                    put("additionalProperties", false)
                                    putJsonArray("required") {
                                        add(JsonPrimitive("type"))
                                        add(JsonPrimitive("dataPath"))
                                        add(JsonPrimitive("titlePath"))
                                        add(JsonPrimitive("subtitlePath"))
                                        add(JsonPrimitive("trailingAction"))
                                        add(JsonPrimitive("sampleItems"))
                                    }
                                    putJsonObject("properties") {
                                        putJsonObject("type") { put("const", "list") }
                                        putJsonObject("dataPath") { put("const", "/restaurants") }
                                        putJsonObject("titlePath") { put("const", "title") }
                                        putJsonObject("subtitlePath") { put("const", "subtitle") }
                                        putJsonObject("trailingAction") { put("const", "Book Now") }
                                        putJsonObject("sampleItems") {
                                            put("type", "array")
                                            put("minItems", 1)
                                            put("maxItems", 5)
                                            putJsonObject("items") {
                                                put("type", "object")
                                                put("additionalProperties", false)
                                                putJsonArray("required") {
                                                    add(JsonPrimitive("title"))
                                                    add(JsonPrimitive("subtitle"))
                                                }
                                                putJsonObject("properties") {
                                                    putJsonObject("title") {
                                                        put("type", "string")
                                                        put("maxLength", 40)
                                                    }
                                                    putJsonObject("subtitle") {
                                                        put("type", "string")
                                                        put("maxLength", 72)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            )
                        },
                    )
                }
            }
        }
    }

    private fun bookingFormSchema(): JsonObject = buildJsonObject {
        put("type", "object")
        put("additionalProperties", false)
        putJsonArray("required") {
            add(JsonPrimitive("title"))
            add(JsonPrimitive("kind"))
            add(JsonPrimitive("sections"))
        }
        putJsonObject("properties") {
            putJsonObject("title") {
                put("type", "string")
                put("maxLength", 48)
            }
            putJsonObject("kind") { put("const", "form") }
            putJsonObject("sections") {
                put("type", "array")
                put("minItems", 3)
                put("maxItems", 3)
                putJsonObject("items") {
                    put(
                        "anyOf",
                        buildJsonArray {
                            add(headerSchema())
                            add(
                                buildJsonObject {
                                    put("type", "object")
                                    put("additionalProperties", false)
                                    putJsonArray("required") {
                                        add(JsonPrimitive("type"))
                                        add(JsonPrimitive("fields"))
                                    }
                                    putJsonObject("properties") {
                                        putJsonObject("type") { put("const", "fields") }
                                        putJsonObject("fields") {
                                            put("type", "array")
                                            put("minItems", 3)
                                            put("maxItems", 4)
                                            putJsonObject("items") {
                                                put("type", "object")
                                                put("additionalProperties", false)
                                                putJsonArray("required") {
                                                    add(JsonPrimitive("id"))
                                                    add(JsonPrimitive("label"))
                                                    add(JsonPrimitive("kind"))
                                                    add(JsonPrimitive("placeholder"))
                                                    add(JsonPrimitive("required"))
                                                }
                                                putJsonObject("properties") {
                                                    putJsonObject("id") {
                                                        put("type", "string")
                                                        put("maxLength", 24)
                                                    }
                                                    putJsonObject("label") {
                                                        put("type", "string")
                                                        put("maxLength", 28)
                                                    }
                                                    putJsonObject("kind") {
                                                        put("type", "string")
                                                        putJsonArray("enum") {
                                                            add(JsonPrimitive("number"))
                                                            add(JsonPrimitive("date"))
                                                            add(JsonPrimitive("time"))
                                                            add(JsonPrimitive("text"))
                                                        }
                                                    }
                                                    putJsonObject("placeholder") {
                                                        put("type", "string")
                                                        put("maxLength", 32)
                                                    }
                                                    putJsonObject("required") {
                                                        put("type", "boolean")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            )
                            add(actionsSchema(submitsForm = true, defaultLabel = "Submit Reservation"))
                        },
                    )
                }
            }
        }
    }

    private fun confirmationSchema(): JsonObject = buildJsonObject {
        put("type", "object")
        put("additionalProperties", false)
        putJsonArray("required") {
            add(JsonPrimitive("title"))
            add(JsonPrimitive("kind"))
            add(JsonPrimitive("sections"))
        }
        putJsonObject("properties") {
            putJsonObject("title") {
                put("type", "string")
                put("maxLength", 48)
            }
            putJsonObject("kind") { put("const", "detail") }
            putJsonObject("sections") {
                put("type", "array")
                put("minItems", 3)
                put("maxItems", 3)
                putJsonObject("items") {
                    put(
                        "anyOf",
                        buildJsonArray {
                            add(headerSchema(withBadge = true))
                            add(
                                buildJsonObject {
                                    put("type", "object")
                                    put("additionalProperties", false)
                                    putJsonArray("required") {
                                        add(JsonPrimitive("type"))
                                        add(JsonPrimitive("dataPath"))
                                        add(JsonPrimitive("titlePath"))
                                        add(JsonPrimitive("subtitlePath"))
                                        add(JsonPrimitive("sampleItems"))
                                    }
                                    putJsonObject("properties") {
                                        putJsonObject("type") { put("const", "list") }
                                        putJsonObject("dataPath") { put("const", "/summary") }
                                        putJsonObject("titlePath") { put("const", "title") }
                                        putJsonObject("subtitlePath") { put("const", "subtitle") }
                                        putJsonObject("sampleItems") {
                                            put("type", "array")
                                            put("minItems", 2)
                                            put("maxItems", 4)
                                            putJsonObject("items") {
                                                put("type", "object")
                                                put("additionalProperties", false)
                                                putJsonArray("required") {
                                                    add(JsonPrimitive("title"))
                                                    add(JsonPrimitive("subtitle"))
                                                }
                                                putJsonObject("properties") {
                                                    putJsonObject("title") {
                                                        put("type", "string")
                                                        put("maxLength", 28)
                                                    }
                                                    putJsonObject("subtitle") {
                                                        put("type", "string")
                                                        put("maxLength", 56)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            )
                            add(
                                actionsSchema(
                                    submitsForm = false,
                                    defaultLabel = "Find Another Restaurant",
                                )
                            )
                        },
                    )
                }
            }
        }
    }

    private fun actionsSchema(submitsForm: Boolean, defaultLabel: String): JsonObject =
        buildJsonObject {
            put("type", "object")
            put("additionalProperties", false)
            putJsonArray("required") {
                add(JsonPrimitive("type"))
                add(JsonPrimitive("items"))
            }
            putJsonObject("properties") {
                putJsonObject("type") { put("const", "actions") }
                putJsonObject("items") {
                    put("type", "array")
                    put("minItems", 1)
                    put("maxItems", 1)
                    putJsonObject("items") {
                        put("type", "object")
                        put("additionalProperties", false)
                        putJsonArray("required") {
                            add(JsonPrimitive("label"))
                            add(JsonPrimitive("emphasis"))
                            add(JsonPrimitive("submitsForm"))
                        }
                        putJsonObject("properties") {
                            putJsonObject("label") { put("const", defaultLabel) }
                            putJsonObject("emphasis") {
                                put("const", if (submitsForm) "primary" else "secondary")
                            }
                            putJsonObject("submitsForm") { put("const", submitsForm) }
                        }
                    }
                }
            }
        }
}
