package dev.fediim.anysdui.sample.thai.agent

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
            renderBookingFormCallSyntax(restaurant)
        }

        lower.contains("submit_booking") -> {
            val venue = Regex(""""restaurantName"\s*:\s*"([^"]+)"""").find(last)?.groupValues?.get(1) ?: "Som Saa"
            val party = Regex(""""partySize"\s*:\s*"([^"]+)"""").find(last)?.groupValues?.get(1) ?: "2"
            val date = Regex(""""reservationDate"\s*:\s*"([^"]+)"""").find(last)?.groupValues?.get(1) ?: "2026-12-19"
            val time = Regex(""""reservationTime"\s*:\s*"([^"]+)"""").find(last)?.groupValues?.get(1) ?: "20:00"
            renderBookingConfirmedCallSyntax(venue, party, date, time)
        }

        lower.contains("submit_rating") -> {
            val rating = Regex(""""rating"\s*:\s*"?(\d+)"?""").find(last)?.groupValues?.get(1) ?: "5"
            val notes =
                Regex(""""notes"\s*:\s*"([^"]*)"""")
                    .find(last)
                    ?.groupValues
                    ?.get(1)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Balanced tamarind & crispy peanuts!"
            renderRatingSavedCallSyntax(rating, notes)
        }

        lower.contains("restaurant") || lower.contains("london") || lower.contains("find_restaurants") -> {
            renderLondonRestaurantsCallSyntax(selectedArea = "All", surfaceId = "london_restaurants")
        }

        lower.contains("rate") || lower.contains("star") -> renderRateablePadThaiCallSyntax()

        lower.contains("video") -> renderPadThaiVideoCallSyntax()

        lower.contains("step") ||
            lower.contains("serving") ||
            lower.contains("portion") ||
            lower.contains("four") ||
            lower.contains("4") -> {
            val maxServings = if (lower.contains("four") || lower.contains("4")) 4 else 8
            val defaultServings = if (lower.contains("portion") || lower.contains("4")) 4 else 2
            val isEdit =
                activeSurfaceId != null &&
                    (lower.contains("four") ||
                        lower.contains("4") ||
                        lower.contains("serving") ||
                        lower.contains("portion"))
            val sid = if (isEdit) activeSurfaceId else "pad_thai_recipe"
            renderStepByStepPadThaiCallSyntax(sid, maxServings, defaultServings)
        }

        else -> renderThaiRecipesTabsCallSyntax()
    }
}

private fun renderBookingFormCallSyntax(restaurant: LondonRestaurant): String =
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

private fun renderBookingConfirmedCallSyntax(
    venue: String,
    party: String,
    date: String,
    time: String,
): String =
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

private fun renderRatingSavedCallSyntax(rating: String, notes: String): String =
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

private fun renderRateablePadThaiCallSyntax(): String {
    val padThai = ThaiFoodCatalog.recipes.first()
    return """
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

private fun renderPadThaiVideoCallSyntax(): String {
    val padThai = ThaiFoodCatalog.recipes.first()
    return """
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

private fun renderStepByStepPadThaiCallSyntax(
    surfaceId: String,
    maxServings: Int,
    defaultServings: Int,
): String {
    val padThai = ThaiFoodCatalog.recipes.first()
    val stepsText = padThai.steps.joinToString("\\n")
    return """
    <a2ui-call>
    Surface(
      surfaceId = "$surfaceId",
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

private fun renderThaiRecipesTabsCallSyntax(): String {
    val padThai = ThaiFoodCatalog.recipes[0]
    val greenCurry = ThaiFoodCatalog.recipes[1]
    val tomYum = ThaiFoodCatalog.recipes[2]
    return """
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
    val allSelected =
        selectedArea.equals("All", ignoreCase = true) ||
            selectedArea.equals("All Areas", ignoreCase = true)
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
