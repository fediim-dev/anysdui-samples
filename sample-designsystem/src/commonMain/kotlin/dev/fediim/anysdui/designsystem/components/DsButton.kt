package dev.fediim.anysdui.designsystem.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.fediim.anysdui.annotations.SduiAction
import dev.fediim.anysdui.annotations.SduiChildren
import dev.fediim.anysdui.annotations.SduiComponent
import dev.fediim.anysdui.annotations.SduiDefault
import dev.fediim.anysdui.annotations.SduiExample
import dev.fediim.anysdui.annotations.SduiPreferred
import dev.fediim.anysdui.annotations.SduiUsage
import dev.fediim.anysdui.annotations.SduiUserGesture
import dev.fediim.anysdui.designsystem.DsTheme
import dev.fediim.anysdui.designsystem.LocalDsContentColor

/** Button variants supported by the AnySDUI Design System. */
enum class DsButtonVariant {
    /** Filled button using the primary theme color. */
    Primary,

    /** Filled button using the accent theme color. */
    Secondary,

    /** Transparent button showing text and/or icon in primary color. */
    Ghost,
}

/**
 * Standard button component for the AnySDUI Design System.
 *
 * Exposes options for variants, enabled state, custom click actions, and content slot.
 *
 * [Invariant] While `loading` is true the button ignores taps, whatever `enabled` says.
 *
 * [Anti-Pattern] Do not put more than one primary DsButton on a screen; make the others secondary
 * or ghost.
 *
 * @param onClick Action callback triggered when the button is clicked.
 * @param variant Visual style variant determining background and content colors.
 * @param enabled Whether the button responds to user interaction.
 * @param loading Whether the button is in a loading state, suppressing click interactions.
 * @param modifier Layout modifiers applied to the button container.
 * @param content Composable content rendered inside the button row.
 */
@SduiExample(
    name = "ds-button-pair",
    json =
        """[
  {"version": "1.0", "createSurface": {"surfaceId": "confirm"}},
  {"version": "1.0", "updateComponents": {"surfaceId": "confirm", "components": [
    {"id": "root", "component": "DsRow", "spacing": 8, "content": ["cancel_button", "confirm_button"]},
    {"id": "cancel_button", "component": "DsButton", "variant": "ghost", "onClick": {"event": {"name": "cancel"}}, "content": ["cancel_label"]},
    {"id": "cancel_label", "component": "DsText", "text": "Cancel", "style": {"type": "typography", "value": "button"}},
    {"id": "confirm_button", "component": "DsButton", "variant": "primary", "loading": {"@path": "/request/pending"}, "onClick": {"event": {"name": "confirm"}}, "content": ["confirm_label"]},
    {"id": "confirm_label", "component": "DsText", "text": "Confirm", "style": {"type": "typography", "value": "button"}}
  ]}},
  {"version": "1.0", "updateDataModel": {"surfaceId": "confirm", "path": "/request", "value": {"pending": false}}}
]""",
)
@SduiUsage(
    "Use DsButton for an action the user takes. Put its label in a child DsText and its handler " +
        "in onClick; use variant ghost for a secondary or dismissive action."
)
@SduiPreferred
@SduiComponent
@Composable
fun DsButton(
    // @SduiAction names the wire action. 1.0.0-alpha04 does not read it yet and always uses the
    // parameter name, so keep the two equal.
    @SduiAction(name = "onClick") @SduiUserGesture onClick: () -> Unit,
    @SduiPreferred
    @SduiDefault("DsButtonVariant.Primary")
    variant: DsButtonVariant = DsButtonVariant.Primary,
    @SduiDefault("true") enabled: Boolean = true,
    @SduiDefault("false") loading: Boolean = false,
    modifier: Modifier = Modifier,
    @SduiChildren content: @Composable RowScope.() -> Unit,
) {
    val colors = DsTheme.colors
    val (containerColor, contentColor) = dsButtonColors(variant, colors)

    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = contentColor,
                disabledContainerColor =
                    if (variant == DsButtonVariant.Ghost) Color.Transparent else Color.LightGray,
                disabledContentColor = colors.onSurface.copy(alpha = 0.38f),
            ),
    ) {
        // DsText and DsIcon default to this, so a label shows on the filled button.
        val shown = if (enabled && !loading) contentColor else colors.onSurface.copy(alpha = 0.38f)
        CompositionLocalProvider(LocalDsContentColor provides shown) { content() }
    }
}

/**
 * Resolves the container and content color pair for a [DsButtonVariant] given [colors].
 *
 * [Invariant] Returns container color as first, content color as second.
 */
internal fun dsButtonColors(
    variant: DsButtonVariant,
    colors: dev.fediim.anysdui.designsystem.DsColors,
): Pair<Color, Color> {
    val container =
        when (variant) {
            DsButtonVariant.Primary -> colors.primary
            DsButtonVariant.Secondary -> colors.accent
            DsButtonVariant.Ghost -> Color.Transparent
        }
    val content =
        when (variant) {
            DsButtonVariant.Primary -> colors.onPrimary
            DsButtonVariant.Secondary -> colors.onAccent
            DsButtonVariant.Ghost -> colors.primary
        }
    return container to content
}
