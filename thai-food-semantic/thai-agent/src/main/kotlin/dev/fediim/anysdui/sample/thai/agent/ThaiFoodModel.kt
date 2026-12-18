package dev.fediim.anysdui.sample.thai.agent

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line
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

data class ChatTurn(val role: Role, val text: String)

typealias ThaiModel = suspend (systemPrompt: String, turns: List<ChatTurn>) -> String

typealias ThaiStreamingModel =
    suspend (systemPrompt: String, turns: List<ChatTurn>, onChunk: suspend (String) -> Unit) -> String

class ModelCallException(message: String) : RuntimeException(message)

class ModelChoice(
    val description: String,
    val model: ThaiModel,
    val streamingModel: ThaiStreamingModel = chunkedFallbackStreamingModel(model),
)

/** Adapts any batch [ThaiModel] to [ThaiStreamingModel] by slicing its response into chunks. */
fun chunkedFallbackStreamingModel(
    model: ThaiModel,
    chunkSize: Int = 80,
    delayMs: Long = 0L,
): ThaiStreamingModel = { systemPrompt, turns, onChunk ->
    val full = model(systemPrompt, turns)
    var offset = 0
    while (offset < full.length) {
        val end = (offset + chunkSize).coerceAtMost(full.length)
        onChunk(full.substring(offset, end))
        offset = end
        if (delayMs > 0L && offset < full.length) delay(delayMs)
    }
    full
}

internal const val DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite"
internal const val DEFAULT_CLAUDE_MODEL = "claude-haiku-5-5"
private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val ANTHROPIC_URL = "https://api.anthropic.com/v1/messages"
private const val ANTHROPIC_VERSION = "2026-10-21"
private const val ATTEMPTS = 3

/**
 * Calls the Google Gemini GenerateContent REST API (`GEMINI_API_KEY`) with minimal thinking to
 * emit concise Compose-style `<a2ui-call>...</a2ui-call>` Material 3 UIs.
 */
fun geminiCallSyntaxModel(apiKey: String, modelId: String, client: HttpClient): ThaiModel =
    { systemPrompt, turns ->
        callGemini(
            apiKey = apiKey,
            modelId = modelId,
            client = client,
            systemPrompt = systemPrompt,
            turns = turns,
            jsonMode = false,
            maxOutputTokens = 8192,
        )
    }

/** Calls Gemini in JSON mode (used by [ThaiBenchmark] for `SemanticSpec` comparison). */
fun geminiSemanticModel(apiKey: String, modelId: String, client: HttpClient): ThaiModel =
    { systemPrompt, turns ->
        callGemini(
            apiKey = apiKey,
            modelId = modelId,
            client = client,
            systemPrompt = systemPrompt,
            turns = turns,
            jsonMode = true,
            maxOutputTokens = 4096,
        )
    }

/** Calls Gemini for raw A2UI DirectJson (used by [ThaiBenchmark] baseline comparison). */
fun geminiRawA2uiModel(apiKey: String, modelId: String, client: HttpClient): ThaiModel =
    { systemPrompt, turns ->
        callGemini(
            apiKey = apiKey,
            modelId = modelId,
            client = client,
            systemPrompt = systemPrompt,
            turns = turns,
            jsonMode = false,
            maxOutputTokens = 8192,
        )
    }

/**
 * Streams token deltas from Google Gemini's SSE endpoint (`streamGenerateContent?alt=sse`) so
 * AnySDUI's `A2uiResponseStream` can progressively build and emit Material 3 UI components.
 */
fun geminiCallSyntaxStreamingModel(
    apiKey: String,
    modelId: String,
    client: HttpClient,
): ThaiStreamingModel = { systemPrompt, turns, onChunk ->
    val body = buildGeminiRequestBody(modelId, systemPrompt, turns, jsonMode = false, maxOutputTokens = 8192)
    val url = "$GEMINI_BASE_URL/$modelId:streamGenerateContent?alt=sse&key=$apiKey"
    val full = StringBuilder()
    client.preparePost(url) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.execute { response ->
        if (!response.status.isSuccess()) {
            throw ModelCallException("Gemini stream answered HTTP ${response.status.value}")
        }
        val channel = response.bodyAsChannel()
        while (!channel.isClosedForRead) {
            val line = channel.readUTF8Line() ?: break
            if (!line.startsWith("data:")) continue
            val payload = line.removePrefix("data:").trim()
            if (payload.isEmpty() || payload == "[DONE]") continue
            val delta =
                runCatching {
                    val candidates = Json.parseToJsonElement(payload).jsonObject["candidates"]?.jsonArray
                    val parts =
                        candidates
                            ?.firstOrNull()
                            ?.jsonObject
                            ?.get("content")
                            ?.jsonObject
                            ?.get("parts")
                            ?.jsonArray
                    parts
                        ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                        ?.joinToString("")
                        .orEmpty()
                }.getOrDefault("")
            if (delta.isNotEmpty()) {
                full.append(delta)
                onChunk(delta)
            }
        }
    }
    full.toString()
}

private fun buildGeminiRequestBody(
    modelId: String,
    systemPrompt: String,
    turns: List<ChatTurn>,
    jsonMode: Boolean,
    maxOutputTokens: Int,
): String =
    buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") { add(buildJsonObject { put("text", systemPrompt) }) }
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
                put("maxOutputTokens", maxOutputTokens)
                if (jsonMode) {
                    put("responseMimeType", "application/json")
                }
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

private suspend fun callGemini(
    apiKey: String,
    modelId: String,
    client: HttpClient,
    systemPrompt: String,
    turns: List<ChatTurn>,
    jsonMode: Boolean,
    maxOutputTokens: Int,
): String {
    val body = buildGeminiRequestBody(modelId, systemPrompt, turns, jsonMode, maxOutputTokens)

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
    return parts
        ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
        ?.joinToString("")
        .orEmpty()
}

/** Calls Anthropic Messages API (`ANTHROPIC_API_KEY`) as an alternate server model. */
fun claudeModel(apiKey: String, modelId: String, client: HttpClient): ThaiModel =
    { systemPrompt, turns ->
        val body =
            buildJsonObject {
                    put("model", modelId)
                    put("max_tokens", 4096)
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
 * Deterministic offline model emitting idiomatic `<a2ui-call>...</a2ui-call>` Material 3 layouts
 * so offline mode and unit tests exercise the exact same `CallSyntaxFormatFactory` +
 * `CallSyntaxToIrCompiler` + `ValidationMode.STRICT` pipeline as live Gemini.
 */
fun scriptedThaiFoodModel(): ThaiModel = { _, turns ->
    val last = turns.last().text
    val lower = last.lowercase()
    val activeSurfaceId =
        Regex("""Active surfaceId if editing in-place: "([^"]+)"""")
            .find(last)
            ?.groupValues
            ?.get(1)
            ?: Regex("""on surface "([^"]+)"""")
                .find(last)
                ?.groupValues
                ?.get(1)

    when {
        lower.contains("filter_neighborhood") || lower.contains("filter_area") -> {
            val area =
                Regex(""""area"\s*:\s*"([^"]+)"""")
                    .find(last)
                    ?.groupValues
                    ?.get(1)
                    ?: "All"
            renderLondonRestaurantsCallSyntax(
                selectedArea = area,
                surfaceId = activeSurfaceId ?: "london_restaurants",
            )
        }

        lower.contains("book_restaurant") -> {
            val chosenName =
                Regex(""""restaurantName"\s*:\s*"([^"]+)"""")
                    .find(last)
                    ?.groupValues
                    ?.get(1)
                    ?: "Som Saa"
            val restaurant =
                ThaiFoodCatalog.findRestaurant(chosenName) ?: ThaiFoodCatalog.londonRestaurants[1]
            """
            <a2ui-call>
            Surface(
              surfaceId = "booking_${restaurant.id.replace('-', '_')}",
              catalogId = "${ThaiFoodCatalog.MATERIAL3_CATALOG_ID}",
              dataModel = {
                partySize = "2",
                reservationDate = "2026-12-19",
                reservationTime = "20:00",
                seating = ["Counter"]
              }
            ) {
              Column {
                M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 8)) {
                  Column {
                    Image(url = "${restaurant.imageUrl}", description = "${restaurant.name}", fit = "cover", variant = "largeFeature")
                    M3ListItem(
                      headlineContent = { Text("## Book Table at ${restaurant.name}") },
                      supportingContent = { Text("${restaurant.address} · ${restaurant.waitTime}") }
                    )
                  }
                }
                TextField(label = "Party Size", value = bind("/partySize"))
                DateTimeInput(label = "Date", value = bind("/reservationDate"), enableDate = true, enableTime = false)
                TextField(label = "Time", value = bind("/reservationTime"))
                ChoicePicker(
                  label = "Seating Preference",
                  value = bind("/seating"),
                  options = [
                    { label = "Counter", value = "Counter" },
                    { label = "Window", value = "Window" },
                    { label = "Patio", value = "Patio" }
                  ]
                )
                M3FilledTonalButton(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 12),
                  onClick = event("submit_booking", {
                    restaurantName = "${restaurant.name}",
                    partySize = bind("/partySize"),
                    reservationDate = bind("/reservationDate"),
                    reservationTime = bind("/reservationTime")
                  })
                ) {
                  Text("Submit Reservation")
                }
              }
            }
            </a2ui-call>
            """.trimIndent()
        }

        lower.contains("submit_booking") -> {
            val venue =
                Regex(""""restaurantName"\s*:\s*"([^"]+)"""")
                    .find(last)
                    ?.groupValues
                    ?.get(1)
                    ?: "Som Saa"
            val party =
                Regex(""""partySize"\s*:\s*"([^"]+)"""")
                    .find(last)
                    ?.groupValues
                    ?.get(1)
                    ?: "2"
            val date =
                Regex(""""reservationDate"\s*:\s*"([^"]+)"""")
                    .find(last)
                    ?.groupValues
                    ?.get(1)
                    ?: "2026-12-19"
            val time =
                Regex(""""reservationTime"\s*:\s*"([^"]+)"""")
                    .find(last)
                    ?.groupValues
                    ?.get(1)
                    ?: "20:00"
            """
            <a2ui-call>
            Surface(surfaceId = "booking_confirmed", catalogId = "${ThaiFoodCatalog.MATERIAL3_CATALOG_ID}") {
              M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 8)) {
                Column {
                  M3ListItem(
                    headlineContent = { Text("## Reservation Confirmed at $venue") },
                    supportingContent = { Text("Confirmation #LDN-4821 · $party guests on $date at $time") }
                  )
                  M3FilledTonalButton(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16, vertical = 8),
                    onClick = event("add_to_calendar", { restaurantName = "$venue" })
                  ) {
                    Text("Add to Calendar")
                  }
                  M3OutlinedButton(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16, vertical = 8),
                    onClick = event("show_recipes", {})
                  ) {
                    Text("Back to Recipes")
                  }
                }
              }
            }
            </a2ui-call>
            """.trimIndent()
        }

        lower.contains("submit_rating") -> {
            val rating =
                Regex(""""rating"\s*:\s*"?(\d+)"?""")
                    .find(last)
                    ?.groupValues
                    ?.get(1)
                    ?: "5"
            val notes =
                Regex(""""notes"\s*:\s*"([^"]*)"""")
                    .find(last)
                    ?.groupValues
                    ?.get(1)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Balanced tamarind & crispy peanuts!"
            """
            <a2ui-call>
            Surface(surfaceId = "rating_saved", catalogId = "${ThaiFoodCatalog.MATERIAL3_CATALOG_ID}") {
              M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 8)) {
                Column {
                  M3ListItem(
                    headlineContent = { Text("## Thanks for rating Pad Thai!") },
                    supportingContent = { Text("You rated this recipe $rating / 5 stars — $notes") }
                  )
                  M3FilledTonalButton(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16, vertical = 12),
                    onClick = event("find_restaurants", {})
                  ) {
                    Text("Find Pad Thai in London")
                  }
                }
              }
            }
            </a2ui-call>
            """.trimIndent()
        }

        lower.contains("restaurant") || lower.contains("london") || lower.contains("find_restaurants") -> {
            renderLondonRestaurantsCallSyntax(selectedArea = "All", surfaceId = "london_restaurants")
        }

        lower.contains("rate") || lower.contains("star") -> {
            val padThai = ThaiFoodCatalog.recipes.first()
            """
            <a2ui-call>
            Surface(
              surfaceId = "rateable_pad_thai",
              catalogId = "${ThaiFoodCatalog.MATERIAL3_CATALOG_ID}",
              dataModel = { rating = 4, notes = "" }
            ) {
              Column {
                M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 8)) {
                  Column {
                    Image(url = "${padThai.imageUrl}", description = "Traditional Pad Thai", fit = "cover", variant = "largeFeature")
                    M3ListItem(
                      headlineContent = { Text("## Traditional Pad Thai Recipe") },
                      supportingContent = { Text("${padThai.prepTime} · ${padThai.difficulty} — ${padThai.summary}") }
                    )
                  }
                }
                StarRating(label = "Rate this Recipe", value = bind("/rating"), max = 5)
                TextField(label = "Tasting Notes", value = bind("/notes"))
                M3FilledTonalButton(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 8),
                  onClick = event("submit_rating", { rating = bind("/rating"), notes = bind("/notes") })
                ) {
                  Text("Submit Rating")
                }
                M3OutlinedButton(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 6),
                  onClick = event("open_video", { url = "${padThai.videoSearchUrl}" })
                ) {
                  Text("Watch Video Tutorial")
                }
              }
            }
            </a2ui-call>
            """.trimIndent()
        }

        lower.contains("video") -> {
            val padThai = ThaiFoodCatalog.recipes.first()
            """
            <a2ui-call>
            Surface(surfaceId = "pad_thai_video", catalogId = "${ThaiFoodCatalog.MATERIAL3_CATALOG_ID}") {
              M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 8)) {
                Column {
                  M3ListItem(
                    headlineContent = { Text("## Pad Thai Cooking Video") },
                    supportingContent = { Text("Native Media3 ExoPlayer playback via anysdui-compose-media") }
                  )
                  Video(url = "${padThai.videoUrl}")
                  M3FilledTonalButton(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16, vertical = 12),
                    onClick = event("open_video", { url = "${padThai.videoSearchUrl}" })
                  ) {
                    Text("Watch More on YouTube")
                  }
                }
              }
            }
            </a2ui-call>
            """.trimIndent()
        }

        lower.contains("step") ||
            lower.contains("serving") ||
            lower.contains("portion") ||
            lower.contains("four") ||
            lower.contains("4") -> {
            val padThai = ThaiFoodCatalog.recipes.first()
            val maxServings = if (lower.contains("four") || lower.contains("4")) 4 else 8
            val defaultServings = if (lower.contains("portion") || lower.contains("4")) 4 else 2
            val isEdit =
                activeSurfaceId != null &&
                    (lower.contains("four") ||
                        lower.contains("4") ||
                        lower.contains("serving") ||
                        lower.contains("portion"))
            val sid = if (isEdit) activeSurfaceId!! else "pad_thai_recipe"
            val stepsText = padThai.steps.joinToString("\\n")
            """
            <a2ui-call>
            Surface(
              surfaceId = "$sid",
              catalogId = "${ThaiFoodCatalog.MATERIAL3_CATALOG_ID}",
              dataModel = { servings = $defaultServings }
            ) {
              Column {
                M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 8)) {
                  Column {
                    Image(url = "${padThai.imageUrl}", description = "Step-by-Step Pad Thai", fit = "cover", variant = "largeFeature")
                    M3ListItem(
                      headlineContent = { Text("## Step-by-Step Pad Thai") },
                      supportingContent = { Text("${padThai.prepTime} · 1–$maxServings servings") }
                    )
                  }
                }
                Slider(label = "Servings (1–$maxServings)", value = bind("/servings"), min = 1, max = $maxServings)
                ScaledIngredients(title = "Ingredients", servings = bind("/servings"))
                M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 8)) {
                  M3ListItem(
                    headlineContent = { Text("### Instructions") },
                    supportingContent = { Text("$stepsText") }
                  )
                }
                M3FilledTonalButton(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 6),
                  onClick = event("open_video", { url = "${padThai.videoSearchUrl}" })
                ) {
                  Text("Watch Video Tutorial")
                }
                M3OutlinedButton(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 6),
                  onClick = event("rate_recipe", {})
                ) {
                  Text("Rate this Recipe")
                }
              }
            }
            </a2ui-call>
            """.trimIndent()
        }

        else -> {
            val padThai = ThaiFoodCatalog.recipes[0]
            val greenCurry = ThaiFoodCatalog.recipes[1]
            val tomYum = ThaiFoodCatalog.recipes[2]
            """
            <a2ui-call>
            Surface(surfaceId = "thai_recipes", catalogId = "${ThaiFoodCatalog.MATERIAL3_CATALOG_ID}") {
              Column {
                Text("## Popular Thai Recipes")
                Tabs(
                  tabs = [
                    {
                      title = "${padThai.name}",
                      child = M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 12)) {
                        Column {
                          Image(url = "${padThai.imageUrl}", description = "${padThai.name}", fit = "cover", variant = "largeFeature")
                          M3ListItem(
                            headlineContent = { Text("### ${padThai.name} · ${padThai.prepTime}") },
                            supportingContent = { Text("${padThai.summary}") }
                          )
                          M3FilledTonalButton(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16, vertical = 12),
                            onClick = event("step_by_step", { recipe = "${padThai.name}" })
                          ) {
                            Text("View Step-by-Step Pad Thai")
                          }
                        }
                      }
                    },
                    {
                      title = "${greenCurry.name}",
                      child = M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 12)) {
                        Column {
                          Image(url = "${greenCurry.imageUrl}", description = "${greenCurry.name}", fit = "cover", variant = "largeFeature")
                          M3ListItem(
                            headlineContent = { Text("### ${greenCurry.name} · ${greenCurry.prepTime}") },
                            supportingContent = { Text("${greenCurry.summary}") }
                          )
                        }
                      }
                    },
                    {
                      title = "${tomYum.name}",
                      child = M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 12)) {
                        Column {
                          Image(url = "${tomYum.imageUrl}", description = "${tomYum.name}", fit = "cover", variant = "largeFeature")
                          M3ListItem(
                            headlineContent = { Text("### ${tomYum.name} · ${tomYum.prepTime}") },
                            supportingContent = { Text("${tomYum.summary}") }
                          )
                        }
                      }
                    }
                  ]
                )
              }
            }
            </a2ui-call>
            """.trimIndent()
        }
    }
}

private fun renderLondonRestaurantsCallSyntax(
    selectedArea: String,
    surfaceId: String,
): String {
    val filtered =
        if (selectedArea.equals("All", ignoreCase = true) ||
            selectedArea.equals("All Areas", ignoreCase = true)
        ) {
            ThaiFoodCatalog.londonRestaurants
        } else {
            ThaiFoodCatalog.londonRestaurants.filter {
                it.neighborhood.contains(selectedArea, ignoreCase = true)
            }.ifEmpty { ThaiFoodCatalog.londonRestaurants }
        }
    val allSelected = selectedArea.equals("All", ignoreCase = true) || selectedArea.equals("All Areas", ignoreCase = true)
    val sohoSelected = selectedArea.contains("Soho", ignoreCase = true)
    val spitalSelected = selectedArea.contains("Spitalfields", ignoreCase = true)

    val cards =
        filtered.joinToString("\n") { r ->
            """
                M3OutlinedCard(modifier = Modifier.fillMaxWidth().padding(vertical = 8)) {
                  Column {
                    Image(url = "${r.imageUrl}", description = "${r.name}", fit = "cover", variant = "largeFeature")
                    M3ListItem(
                      headlineContent = { Text("### ${r.name} · ${r.rating}") },
                      supportingContent = { Text("${r.neighborhood} (${r.waitTime}) — ${r.specialty}") }
                    )
                    M3FilledTonalButton(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 16, vertical = 12),
                      onClick = event("book_restaurant", { restaurantName = "${r.name}" })
                    ) {
                      Text("Reserve at ${r.name}")
                    }
                  }
                }
            """.trimIndent()
        }

    return """
        <a2ui-call>
        Surface(surfaceId = "$surfaceId", catalogId = "${ThaiFoodCatalog.MATERIAL3_CATALOG_ID}") {
          Column {
            Image(url = "${ThaiFoodCatalog.londonRestaurants.first().imageUrl}", description = "London's Best Pad Thai Restaurants", fit = "cover", variant = "header")
            M3ListItem(
              headlineContent = { Text("## London's Best Pad Thai Restaurants") },
              supportingContent = { Text("Neighborhood Filter") }
            )
            Row {
              M3FilterChip(
                value = $allSelected,
                label = { Text("All Areas") },
                onClick = event("filter_neighborhood", { area = "All" }),
                modifier = Modifier.padding(end = 8)
              )
              M3FilterChip(
                value = $sohoSelected,
                label = { Text("Soho") },
                onClick = event("filter_neighborhood", { area = "Soho" }),
                modifier = Modifier.padding(end = 8)
              )
              M3FilterChip(
                value = $spitalSelected,
                label = { Text("Spitalfields") },
                onClick = event("filter_neighborhood", { area = "Spitalfields" })
              )
            }
            $cards
          }
        }
        </a2ui-call>
    """.trimIndent()
}

fun selectThaiModel(env: Map<String, String>): ModelChoice {
    val client =
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                requestTimeoutMillis = 60_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 60_000
            }
        }
    val geminiKey = env["GEMINI_API_KEY"]?.takeIf { it.isNotBlank() }
    if (geminiKey != null) {
        val modelId = env["GEMINI_MODEL"]?.takeIf { it.isNotBlank() } ?: DEFAULT_GEMINI_MODEL
        return ModelChoice(
            description = "Gemini ($modelId · CallSyntax)",
            model = geminiCallSyntaxModel(geminiKey, modelId, client),
            streamingModel = geminiCallSyntaxStreamingModel(geminiKey, modelId, client),
        )
    }
    val claudeKey = env["ANTHROPIC_API_KEY"]?.takeIf { it.isNotBlank() }
    if (claudeKey != null) {
        val modelId = env["AI_CLAUDE_MODEL"]?.takeIf { it.isNotBlank() } ?: DEFAULT_CLAUDE_MODEL
        return ModelChoice("Claude ($modelId · CallSyntax)", claudeModel(claudeKey, modelId, client))
    }
    val offline = scriptedThaiFoodModel()
    return ModelChoice(
        description = "Scripted Offline (CallSyntax)",
        model = offline,
        streamingModel = chunkedFallbackStreamingModel(offline, chunkSize = 70, delayMs = 20L),
    )
}
