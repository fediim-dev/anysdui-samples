package dev.fediim.anysdui.sample.thai.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.fediim.anysdui.runtime.CatalogRenderer
import dev.fediim.anysdui.runtime.RenderScope
import dev.fediim.anysdui.validation.ComponentNode
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Custom catalog renderer (`urn:anysdui:thai-custom:1.0.0`) providing:
 * - `StarRating`: interactive 1-to-5 star widget bound to the A2UI data model.
 * - `ScaledIngredients`: live-scaled Pad Thai ingredients bound directly to the servings slider
 *   path (recomputes at 60fps in Compose with zero LLM round-trips).
 * - `VSpace`: Material 3 vertical spacing helper (8/12/16dp rhythm).
 */
object StarRatingRenderer : CatalogRenderer {
    override val catalogId: String = "urn:anysdui:thai-custom:1.0.0"
    override val supportedComponentNames: Set<String> =
        setOf("StarRating", "ScaledIngredients")

    @Composable
    override fun Render(node: ComponentNode, scope: RenderScope) {
        when (node.component) {
            "StarRating" -> RenderStarRating(node, scope)
            "ScaledIngredients" -> RenderScaledIngredients(node, scope)
        }
    }

    @Composable
    private fun RenderStarRating(node: ComponentNode, scope: RenderScope) {
        val props = node.props
        val label = props["label"]?.let { scope.resolveValue(it)?.jsonPrimitive?.contentOrNull }
        val max =
            props["max"]?.let { scope.resolveValue(it)?.jsonPrimitive?.intOrNull }?.coerceIn(1, 10)
                ?: 5
        val valueElement = props["value"]
        val boundPath = (valueElement as? JsonObject)?.get("@path")?.jsonPrimitive?.contentOrNull
        val currentRating =
            valueElement?.let { scope.resolveValue(it)?.jsonPrimitive?.doubleOrNull?.roundToInt() }
                ?: 0

        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!label.isNullOrBlank()) {
                Text(
                    text = "$label ($currentRating/$max)",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                for (star in 1..max) {
                    val filled = star <= currentRating
                    IconButton(
                        onClick = {
                            if (boundPath != null) {
                                scope.writeScoped(boundPath, JsonPrimitive(star))
                            }
                        }
                    ) {
                        Text(
                            text = if (filled) "★" else "☆",
                            fontSize = 28.sp,
                            color =
                                if (filled) Color(0xFFFFB300)
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun RenderScaledIngredients(node: ComponentNode, scope: RenderScope) {
        val props = node.props
        val title =
            props["title"]?.let { scope.resolveValue(it)?.jsonPrimitive?.contentOrNull }
                ?: "Live Ingredients"
        val rawServings =
            props["servings"]?.let { scope.resolveValue(it)?.jsonPrimitive?.doubleOrNull } ?: 2.0
        val servings = rawServings.roundToInt().coerceIn(1, 12)
        val sprouts = if (servings % 2 == 0) "${servings / 2}" else "${servings * 0.5}"

        ElevatedCard(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            colors =
                CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "$title · $servings ${if (servings == 1) "serving" else "servings"}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(2.dp))
                val rows =
                    listOf(
                        "• ${75 * servings}g flat rice noodles (soaked 20 mins)",
                        "• $servings tbsp tamarind paste + $servings tbsp fish sauce + $servings tbsp palm sugar",
                        "• ${100 * servings}g prawns or firm tofu cubes",
                        "• $servings ${if (servings == 1) "egg" else "eggs"}, $sprouts cup bean sprouts, ${2 * servings} garlic chives",
                        "• $servings tbsp crushed roasted peanuts & $servings lime ${if (servings == 1) "wedge" else "wedges"}",
                    )
                rows.forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}
