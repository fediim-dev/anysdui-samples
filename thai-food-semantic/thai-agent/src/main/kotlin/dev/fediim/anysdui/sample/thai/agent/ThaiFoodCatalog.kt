package dev.fediim.anysdui.sample.thai.agent

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ThaiRecipe(
    val id: String,
    val name: String,
    val prepTime: String,
    val difficulty: String,
    val summary: String,
    val imageUrl: String,
    val videoUrl: String,
    val videoSearchUrl: String,
    val ingredientsPerServing: List<String>,
    val steps: List<String>,
)

@Serializable
data class LondonRestaurant(
    val id: String,
    val name: String,
    val neighborhood: String,
    val rating: String,
    val waitTime: String,
    val address: String,
    val specialty: String,
    val imageUrl: String,
)

/**
 * Domain data matching the Firebase After Hours #28 demo:
 * - Thai food recipes (Pad Thai, Green Curry, Tom Yum)
 * - London Pad Thai restaurants (Rosa's Thai, Som Saa, Kiln)
 */
object ThaiFoodCatalog {
    const val BASIC_CATALOG_ID = "https://a2ui.org/specification/v1_0/catalogs/basic/catalog.json"
    const val MATERIAL3_CATALOG_ID = "urn:anysdui:compose-material3:1.13.0"
    const val CUSTOM_CATALOG_ID = "urn:anysdui:thai-custom:1.0.0"

    val recipes: List<ThaiRecipe> =
        listOf(
            ThaiRecipe(
                id = "pad-thai",
                name = "Pad Thai",
                prepTime = "25 mins",
                difficulty = "Medium",
                summary =
                    "Classic stir-fried rice noodles with tamarind, palm sugar, crispy tofu, egg, bean sprouts, and crushed roasted peanuts.",
                imageUrl =
                    "https://www.themealdb.com/images/media/meals/rg9ze01763479093.jpg",
                videoUrl = "https://media.w3.org/2010/05/sintel/trailer.mp4",
                videoSearchUrl =
                    "https://www.youtube.com/results?search_query=how+to+cook+pad+thai",
                ingredientsPerServing =
                    listOf(
                        "75g flat rice noodles (soaked 20 mins)",
                        "1 tbsp tamarind paste + 1 tbsp fish sauce + 1 tbsp palm sugar",
                        "100g prawns or firm tofu cubes",
                        "1 egg, 1/2 cup bean sprouts, 2 garlic chives",
                        "1 tbsp crushed roasted peanuts & 1 lime wedge",
                    ),
                steps =
                    listOf(
                        "1. Soak flat rice noodles in warm water for 20 minutes until pliable, then drain.",
                        "2. Whisk tamarind paste, fish sauce, and palm sugar into a glossy sweet-sour sauce.",
                        "3. Sear prawns/tofu and garlic in a hot wok for 90 seconds, push aside, and scramble the egg.",
                        "4. Toss noodles and sauce over high heat for 2 minutes until absorbed; fold in bean sprouts and chives.",
                        "5. Plate hot and top with crushed peanuts and fresh lime.",
                    ),
            ),
            ThaiRecipe(
                id = "green-curry",
                name = "Green Curry",
                prepTime = "30 mins",
                difficulty = "Easy",
                summary =
                    "Fragrant coconut curry simmered with green curry paste, Thai eggplant, bamboo shoots, and sweet Thai basil.",
                imageUrl =
                    "https://www.themealdb.com/images/media/meals/tvttqv1504640475.jpg",
                videoUrl = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4",
                videoSearchUrl =
                    "https://www.youtube.com/results?search_query=how+to+cook+thai+green+curry",
                ingredientsPerServing =
                    listOf(
                        "150ml coconut milk + 1 tbsp green curry paste",
                        "120g sliced chicken or tofu",
                        "1/2 cup bamboo shoots & Thai pea eggplant",
                        "4 Thai sweet basil leaves & 2 kaffir lime leaves",
                    ),
                steps =
                    listOf(
                        "1. Fry green curry paste in thick coconut cream until aromatic and oil separates.",
                        "2. Add protein and sear for 2 minutes, then pour in remaining coconut milk.",
                        "3. Simmer with eggplant and bamboo shoots for 8 minutes; finish with Thai basil and lime leaves.",
                    ),
            ),
            ThaiRecipe(
                id = "tom-yum",
                name = "Tom Yum Goong",
                prepTime = "20 mins",
                difficulty = "Easy",
                summary =
                    "Hot and sour prawn broth infused with lemongrass, galangal, kaffir lime leaves, chili, and fresh lime juice.",
                imageUrl =
                    "https://www.themealdb.com/images/media/meals/ntafxw1763586291.jpg",
                videoUrl = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4",
                videoSearchUrl =
                    "https://www.youtube.com/results?search_query=how+to+cook+tom+yum+soup",
                ingredientsPerServing =
                    listOf(
                        "300ml stock, 1 stalk bruised lemongrass, 3 slices galangal",
                        "120g king prawns & 60g oyster mushrooms",
                        "1 tbsp fish sauce, 1 tbsp lime juice, 1 tsp chili paste",
                    ),
                steps =
                    listOf(
                        "1. Simmer stock with lemongrass, galangal, and torn kaffir lime leaves for 6 minutes.",
                        "2. Add mushrooms and prawns; cook 3 minutes until prawns turn pink.",
                        "3. Remove from heat and stir in fish sauce, chili paste, and fresh lime juice.",
                    ),
            ),
        )

    val londonRestaurants: List<LondonRestaurant> =
        listOf(
            LondonRestaurant(
                id = "rosas-thai",
                name = "Rosa's Thai",
                neighborhood = "Soho",
                rating = "4.6 ★",
                waitTime = "15 min wait",
                address = "48 Dean St, Soho, London W1D 5BF",
                specialty = "Home-style Tamarind Pad Thai & Crispy Duck Salad",
                imageUrl = "https://www.themealdb.com/images/media/meals/rg9ze01763479093.jpg",
            ),
            LondonRestaurant(
                id = "som-saa",
                name = "Som Saa",
                neighborhood = "Spitalfields",
                rating = "4.8 ★",
                waitTime = "25 min wait",
                address = "43A Commercial St, London E1 6BD",
                specialty = "Regional Thai wok dishes, Nam Dok Mai & charcoal grill",
                imageUrl = "https://www.themealdb.com/images/media/meals/2wx8cm1763373419.jpg",
            ),
            LondonRestaurant(
                id = "kiln",
                name = "Kiln",
                neighborhood = "Soho",
                rating = "4.8 ★",
                waitTime = "30 min wait",
                address = "58 Brewer St, Soho, London W1F 9TL",
                specialty = "Wood-fired clay-pot noodles, aged cull yaw & Thai herbs",
                imageUrl = "https://www.themealdb.com/images/media/meals/uuuspp1468263334.jpg",
            ),
        )

    fun findRestaurant(query: String): LondonRestaurant? {
        val q = query.lowercase()
        return londonRestaurants.firstOrNull {
            q.contains(it.id) || q.contains(it.name.lowercase())
        }
    }

    fun recipesJson(): String = Json.encodeToString(recipes)

    fun restaurantsJson(): String = Json.encodeToString(londonRestaurants)
}
