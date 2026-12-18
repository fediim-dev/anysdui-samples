package dev.fediim.anysdui.sample.booking.agent

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Curated restaurant directory matching Google's A2UI `restaurant_finder` sample (`restaurant_data.json`).
 *
 * The agent calls [getRestaurants] before asking the LLM to render either a single-column list
 * (<= 5 results) or a two-column list (> 5 results).
 */
@Serializable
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

object RestaurantCatalog {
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

    /**
     * Tool equivalent of `get_restaurants(cuisine, location, count)` in Google's ADK sample.
     * Extracts optional cuisine and requested count from a natural language query.
     */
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

    fun toJson(restaurants: List<Restaurant>): String = Json.encodeToString(restaurants)
}
