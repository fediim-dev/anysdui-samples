package dev.fediim.anysdui.sample.thai.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val QUICK_DEMO_PROMPTS =
    listOf(
        "London restaurants" to "Show me restaurants in London where I can eat pad Thai",
        "Thai recipes" to "Show me some recipes for Thai food",
        "Step-by-step Pad Thai" to "Show me a step-by-step recipe for pad Thai",
        "Pad Thai video" to "Show me a video of how to cook pad Thai",
        "Max 4 servings" to "Make a maximum of four servings",
        "Scale ingredients (4p)" to "Change ingredients for 4 portions",
        "Rateable Pad Thai" to "Show me a rateable recipe of pad Thai",
        "Benchmark" to "Benchmark CallSyntax vs Raw A2UI",
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BoxScope.PromptOverlay(
    visible: Boolean,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onSelectPrompt: (String) -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.matchParentSize(),
    ) {
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
    ) {
        OutlinedCard(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            colors =
                CardDefaults.outlinedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Quick Demo Prompts",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    QUICK_DEMO_PROMPTS.forEach { (chipLabel, prompt) ->
                        AssistChip(
                            onClick = { onSelectPrompt(prompt) },
                            enabled = enabled,
                            label = { Text(chipLabel) },
                        )
                    }
                }
            }
        }
    }
}
