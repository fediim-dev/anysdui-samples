package dev.fediim.anysdui.sample.booking.agent

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

enum class Role {
    User,
    Assistant,
}

data class BookingTurn(val role: Role, val text: String)

typealias BookingModel = suspend (systemPrompt: String, turns: List<BookingTurn>) -> String

class ModelCallException(message: String) : RuntimeException(message)

class ModelChoice(val description: String, val model: BookingModel)

internal const val DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite"
internal const val DEFAULT_CLAUDE_MODEL = "claude-haiku-5-5"
private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val ANTHROPIC_URL = "https://api.anthropic.com/v1/messages"
private const val ANTHROPIC_VERSION = "2026-10-21"
private const val ATTEMPTS = 3

/**
 * Calls the Google Gemini GenerateContent REST API (`GEMINI_API_KEY`) in JSON mode with minimal
 * thinking (`thinkingLevel = "minimal"`) to emit compact `ScreenSpec` JSON for `SemanticSpecFormat`.
 */
fun geminiModel(apiKey: String, modelId: String, client: HttpClient): BookingModel =
    { systemPrompt, turns ->
        val body =
            buildJsonObject {
                    putJsonObject("systemInstruction") {
                        putJsonArray("parts") {
                            add(buildJsonObject { put("text", systemPrompt) })
                        }
                    }
                    put(
                        "contents",
                        buildJsonArray {
                            turns.forEach { turn ->
                                add(
                                    buildJsonObject {
                                        put("role", if (turn.role == Role.User) "user" else "model")
                                        putJsonArray("parts") {
                                            add(buildJsonObject { put("text", turn.text) })
                                        }
                                    }
                                )
                            }
                        },
                    )
                    putJsonObject("generationConfig") {
                        put("temperature", 0.2)
                        put("maxOutputTokens", 1024)
                        put("responseMimeType", "application/json")
                        putJsonObject("thinkingConfig") {
                            if (modelId.contains("3.8")) {
                                put("thinkingBudget", 0)
                            } else {
                                put("thinkingLevel", "minimal")
                            }
                        }
                    }
                }
                .toString()

        val url = "$GEMINI_BASE_URL/$modelId:generateContent?key=$apiKey"
        val raw =
            postWithRetry(client, "Gemini") {
                client.post(url) {
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }
            }
        val candidates = Json.parseToJsonElement(raw).jsonObject["candidates"]?.jsonArray
        val parts =
            candidates?.firstOrNull()?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray
        parts
            ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
            ?.joinToString("")
            .orEmpty()
    }

/** Calls Anthropic Messages API (`ANTHROPIC_API_KEY`) as an alternate server model. */
fun claudeModel(apiKey: String, modelId: String, client: HttpClient): BookingModel =
    { systemPrompt, turns ->
        val body =
            buildJsonObject {
                    put("model", modelId)
                    put("max_tokens", 2048)
                    put("system", systemPrompt)
                    put(
                        "messages",
                        buildJsonArray {
                            turns.forEach { turn ->
                                add(
                                    buildJsonObject {
                                        put("role", turn.role.name.lowercase())
                                        put("content", turn.text)
                                    }
                                )
                            }
                        },
                    )
                }
                .toString()
        val raw =
            postWithRetry(client, "Claude") {
                client.post(ANTHROPIC_URL) {
                    header("x-api-key", apiKey)
                    header("anthropic-version", ANTHROPIC_VERSION)
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }
            }
        Json.parseToJsonElement(raw)
            .jsonObject["content"]!!
            .jsonArray
            .map { it.jsonObject }
            .filter { it["type"]?.jsonPrimitive?.content == "text" }
            .joinToString("") { it["text"]!!.jsonPrimitive.content }
    }

private suspend fun postWithRetry(
    client: HttpClient,
    provider: String,
    call: suspend () -> io.ktor.client.statement.HttpResponse,
): String {
    var failure: Exception? = null
    for (attempt in 1..ATTEMPTS) {
        try {
            val response = call()
            if (response.status.isSuccess()) return response.bodyAsText()
            failure = ModelCallException("$provider answered HTTP ${response.status.value}")
            val retryable = response.status.value == 429 || response.status.value >= 500
            if (!retryable) break
        } catch (e: IOException) {
            failure = ModelCallException("$provider could not be reached: ${e::class.simpleName}")
        }
        if (attempt < ATTEMPTS) delay(500L * attempt)
    }
    throw failure!!
}

/**
 * Deterministic offline booking model emitting `ScreenSpec` JSON so offline mode and unit tests
 * exercise the exact same `SemanticSpecFormatFactory` + `SemanticLayoutSynthesizer` pipeline as
 * `gemini-3.5-flash-lite`.
 */
fun scriptedBookingModel(): BookingModel = { _, turns ->
    val last = turns.last().text
    when {
        last.startsWith("USER_WANTS_TO_BOOK:") -> {
            val payload = parseContextJson(last.substringAfter("USER_WANTS_TO_BOOK:").trim())
            val name =
                payload["restaurantName"]?.jsonPrimitive?.contentOrNull ?: "Xi'an Famous Foods"
            val address =
                payload["address"]?.jsonPrimitive?.contentOrNull
                    ?: RestaurantCatalog.findByName(name)?.address
                    ?: "New York, NY"
            buildJsonObject {
                put("title", "Book a Table at $name")
                put("kind", "form")
                putJsonArray("sections") {
                    add(
                        buildJsonObject {
                            put("type", "header")
                            put("title", "Book a Table at $name")
                            put("subtitle", address)
                            put("badge", "Reservation")
                        }
                    )
                    add(
                        buildJsonObject {
                            put("type", "fields")
                            putJsonArray("fields") {
                                add(
                                    buildJsonObject {
                                        put("id", "partySize")
                                        put("label", "Party Size")
                                        put("kind", "number")
                                        put("placeholder", "2")
                                        put("required", true)
                                    }
                                )
                                add(
                                    buildJsonObject {
                                        put("id", "reservationDate")
                                        put("label", "Date")
                                        put("kind", "date")
                                        put("placeholder", "2026-12-18")
                                        put("required", true)
                                    }
                                )
                                add(
                                    buildJsonObject {
                                        put("id", "reservationTime")
                                        put("label", "Time")
                                        put("kind", "time")
                                        put("placeholder", "19:00")
                                        put("required", true)
                                    }
                                )
                                add(
                                    buildJsonObject {
                                        put("id", "dietary")
                                        put("label", "Dietary Requirements")
                                        put("kind", "text")
                                        put("placeholder", "e.g., vegetarian, nut allergy")
                                        put("required", false)
                                    }
                                )
                            }
                        }
                    )
                    add(
                        buildJsonObject {
                            put("type", "actions")
                            putJsonArray("items") {
                                add(
                                    buildJsonObject {
                                        put("label", "Submit Reservation")
                                        put("emphasis", "primary")
                                        put("submitsForm", true)
                                    }
                                )
                            }
                        }
                    )
                }
            }.toString()
        }
        last.startsWith("USER_SUBMITTED_BOOKING:") -> {
            val payload = parseContextJson(last.substringAfter("USER_SUBMITTED_BOOKING:").trim())
            val name =
                payload["restaurantName"]?.jsonPrimitive?.contentOrNull ?: "Xi'an Famous Foods"
            val address =
                payload["address"]?.jsonPrimitive?.contentOrNull
                    ?: RestaurantCatalog.findByName(name)?.address
                    ?: "New York, NY"
            val partySize = payload["partySize"]?.jsonPrimitive?.contentOrNull ?: "2"
            val date = payload["reservationDate"]?.jsonPrimitive?.contentOrNull ?: "2026-12-18"
            val time = payload["reservationTime"]?.jsonPrimitive?.contentOrNull ?: "19:00"
            val dietary = payload["dietary"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val code = "RES-${1000 + (name.hashCode() and 0x1FFF)}"
            buildJsonObject {
                put("title", "Booking Confirmed at $name")
                put("kind", "detail")
                putJsonArray("sections") {
                    add(
                        buildJsonObject {
                            put("type", "header")
                            put("title", "Booking Confirmed at $name")
                            put("subtitle", address)
                            put("icon", "check")
                            put("badge", code)
                        }
                    )
                    add(
                        buildJsonObject {
                            put("type", "list")
                            put("dataPath", "/summary")
                            put("titlePath", "title")
                            put("subtitlePath", "subtitle")
                            putJsonArray("sampleItems") {
                                add(
                                    buildJsonObject {
                                        put("title", "Party Size")
                                        put("subtitle", "$partySize guests")
                                    }
                                )
                                add(
                                    buildJsonObject {
                                        put("title", "Date & Time")
                                        put("subtitle", "$date $time")
                                    }
                                )
                                add(
                                    buildJsonObject {
                                        put("title", "Dietary Requirements")
                                        put("subtitle", dietary.ifBlank { "None specified" })
                                    }
                                )
                            }
                        }
                    )
                    add(
                        buildJsonObject {
                            put("type", "actions")
                            putJsonArray("items") {
                                add(
                                    buildJsonObject {
                                        put("label", "Find Another Restaurant")
                                        put("emphasis", "secondary")
                                        put("submitsForm", false)
                                    }
                                )
                            }
                        }
                    )
                }
            }.toString()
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
            buildJsonObject {
                put("title", title)
                put("kind", "list")
                putJsonArray("sections") {
                    add(
                        buildJsonObject {
                            put("type", "header")
                            put("title", title)
                            put("subtitle", "Tap Book Now on any restaurant to reserve")
                            put("badge", "${restaurants.size} found")
                        }
                    )
                    add(
                        buildJsonObject {
                            put("type", "list")
                            put("dataPath", "/restaurants")
                            put("titlePath", "title")
                            put("subtitlePath", "subtitle")
                            put("trailingAction", "Book Now")
                            putJsonArray("sampleItems") {
                                restaurants.forEach { r ->
                                    add(
                                        buildJsonObject {
                                            put("title", "${r.name} · ${r.rating}")
                                            put("subtitle", "${r.address} — ${r.detail}")
                                        }
                                    )
                                }
                            }
                        }
                    )
                }
            }.toString()
        }
    }
}

private fun parseContextJson(raw: String): JsonObject =
    runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrDefault(JsonObject(emptyMap()))

fun selectBookingModel(
    env: Map<String, String>,
    newClient: () -> HttpClient = {
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 90_000
                requestTimeoutMillis = 90_000
            }
        }
    },
): ModelChoice {
    val geminiKey = env["GEMINI_API_KEY"]
    if (!geminiKey.isNullOrBlank()) {
        val modelId = env["GEMINI_MODEL"]?.takeIf { it.isNotBlank() } ?: DEFAULT_GEMINI_MODEL
        return ModelChoice("Gemini $modelId (semantic)", geminiModel(geminiKey, modelId, newClient()))
    }
    val anthropicKey = env["ANTHROPIC_API_KEY"]
    if (!anthropicKey.isNullOrBlank()) {
        val modelId = env["AI_CLAUDE_MODEL"]?.takeIf { it.isNotBlank() } ?: DEFAULT_CLAUDE_MODEL
        return ModelChoice("Claude $modelId (semantic)", claudeModel(anthropicKey, modelId, newClient()))
    }
    return ModelChoice("scripted booking model (semantic)", scriptedBookingModel())
}
