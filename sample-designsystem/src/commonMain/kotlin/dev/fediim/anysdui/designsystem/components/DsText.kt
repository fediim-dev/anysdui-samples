package dev.fediim.anysdui.designsystem.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import dev.fediim.anysdui.annotations.ResType
import dev.fediim.anysdui.annotations.SduiComponent
import dev.fediim.anysdui.annotations.SduiDefault
import dev.fediim.anysdui.annotations.SduiExample
import dev.fediim.anysdui.annotations.SduiPreferred
import dev.fediim.anysdui.annotations.SduiRes
import dev.fediim.anysdui.annotations.SduiTextAlign
import dev.fediim.anysdui.annotations.SduiTextOverflow
import dev.fediim.anysdui.annotations.SduiUsage
import dev.fediim.anysdui.designsystem.DsTheme

/**
 * Standard text component for the AnySDUI Design System.
 *
 * Renders read-only text styled using the system's typography and color tokens.
 *
 * [Invariant] With no `color` the text takes the enclosing DsButton's or DsCard's content colour,
 * so a label is readable on any filled surface.
 *
 * [Anti-Pattern] Do not write a hex colour into `color`; use a token such as `onSurface` so the
 * text follows the light and dark palettes.
 *
 * @param text The text content to display.
 * @param style Typography style token to apply.
 * @param color Color token to render the text with.
 * @param textAlign Horizontal alignment of the text within its bounds.
 * @param maxLines Most lines to show before the text is cut; unlimited by default.
 * @param overflow How text past `maxLines` is cut.
 * @param modifier Layout and styling modifiers to apply to the text.
 */
@SduiExample(
    name = "ds-text-styles",
    json =
        """[
  {"version": "1.0", "createSurface": {"surfaceId": "text_styles"}},
  {"version": "1.0", "updateComponents": {"surfaceId": "text_styles", "components": [
    {"id": "root", "component": "DsColumn", "spacing": 4, "content": ["headline", "summary"]},
    {"id": "headline", "component": "DsText", "text": "Release notes", "style": {"type": "typography", "value": "title"}},
    {"id": "summary", "component": "DsText", "text": "This release adds shapes, strings and eleven new components to the sample design system.", "maxLines": 2, "overflow": "ellipsis", "textAlign": "start", "color": {"type": "color", "value": "onSurface"}}
  ]}}
]""",
)
@SduiUsage(
    "Use DsText for every piece of text, including button labels. Pick the role with the style " +
        "token (title, body, caption, button), never by setting a size."
)
@SduiPreferred
@SduiComponent
@Composable
fun DsText(
    text: String,
    @SduiRes(ResType.TYPOGRAPHY)
    @SduiDefault("DsTheme.typography.body")
    style: TextStyle = DsTheme.typography.body,
    @SduiRes(ResType.COLOR)
    @SduiDefault("DsTheme.contentColor")
    color: Color = DsTheme.contentColor,
    @SduiDefault("SduiTextAlign.Start") textAlign: SduiTextAlign = SduiTextAlign.Start,
    @SduiDefault("Int.MAX_VALUE") maxLines: Int = Int.MAX_VALUE,
    @SduiDefault("SduiTextOverflow.Clip") overflow: SduiTextOverflow = SduiTextOverflow.Clip,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = style,
        color = color,
        textAlign = textAlign.toTextAlign(),
        maxLines = maxLines.coerceAtLeast(1),
        overflow = overflow.toTextOverflow(),
        modifier = modifier,
    )
}

internal fun SduiTextAlign.toTextAlign(): TextAlign =
    when (this) {
        SduiTextAlign.Left -> TextAlign.Left
        SduiTextAlign.Right -> TextAlign.Right
        SduiTextAlign.Center -> TextAlign.Center
        SduiTextAlign.Justify -> TextAlign.Justify
        SduiTextAlign.Start -> TextAlign.Start
        SduiTextAlign.End -> TextAlign.End
    }

internal fun SduiTextOverflow.toTextOverflow(): TextOverflow =
    when (this) {
        SduiTextOverflow.Clip -> TextOverflow.Clip
        SduiTextOverflow.Ellipsis -> TextOverflow.Ellipsis
        SduiTextOverflow.Visible -> TextOverflow.Visible
    }
