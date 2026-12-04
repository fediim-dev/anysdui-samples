package dev.fediim.anysdui.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.fediim.anysdui.annotations.ResType
import dev.fediim.anysdui.annotations.SduiChildren
import dev.fediim.anysdui.annotations.SduiComponent
import dev.fediim.anysdui.annotations.SduiDefault
import dev.fediim.anysdui.annotations.SduiExample
import dev.fediim.anysdui.annotations.SduiIgnore
import dev.fediim.anysdui.annotations.SduiReadyWhenResolved
import dev.fediim.anysdui.annotations.SduiRes
import dev.fediim.anysdui.annotations.SduiSchema
import dev.fediim.anysdui.annotations.SduiUsage
import dev.fediim.anysdui.annotations.SduiUserGesture
import dev.fediim.anysdui.designsystem.DsIcons
import dev.fediim.anysdui.designsystem.DsShapes
import dev.fediim.anysdui.designsystem.DsStrings
import dev.fediim.anysdui.designsystem.DsTheme
import dev.fediim.anysdui.runtime.LocalBoxScope
import dev.fediim.anysdui.runtime.LocalColumnScope
import dev.fediim.anysdui.runtime.LocalRowScope

/**
 * A person's initials in a filled shape.
 *
 * [Invariant] `name` is `@SduiReadyWhenResolved`: while it is bound to a path with no data yet the
 * surface draws its loading slot in the avatar's place, so an avatar never flashes empty initials.
 * The initials are the first letters of the first two words of `name`.
 *
 * @param name The person's display name; the initials come from it.
 * @param size Width and height in dp.
 * @param shape Shape token; `pill` draws a circle.
 * @param containerColor Fill colour token.
 * @param debugOutline Draws a hairline around the avatar while tuning a layout. Marked
 *   `@SduiIgnore` because it is not meant for agents; AnySDUI 1.0.0-alpha04 does not read that
 *   annotation yet, so the property is still listed.
 * @param modifier Layout modifiers applied to the avatar.
 */
@SduiUsage(
    "Use DsAvatar to show a person, usually as the leading child of a DsListItem. Bind name to the " +
        "person's name; it shows a loading state until the name arrives."
)
@SduiComponent
@Composable
fun DsAvatar(
    @SduiReadyWhenResolved name: String,
    @SduiDefault("40") size: Int = 40,
    @SduiRes(ResType.SHAPE) @SduiDefault("DsShapes.pill") shape: Shape = DsShapes.pill,
    @SduiRes(ResType.COLOR)
    @SduiDefault("DsTheme.colors.accent")
    containerColor: Color = DsTheme.colors.accent,
    @SduiIgnore @SduiDefault("false") debugOutline: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val initials =
        name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }
    Box(
        modifier =
            modifier
                .size(size.dp)
                .clip(shape)
                .background(containerColor)
                .then(
                    if (debugOutline) Modifier.border(1.dp, DsTheme.colors.error, shape)
                    else Modifier
                ),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials.uppercase(), style = DsTheme.typography.button, color = DsTheme.colors.onAccent)
    }
}

/**
 * Small count bubble, such as unread messages.
 *
 * [Invariant] A count of 0 or less draws nothing; a count above `max` shows `max+`.
 *
 * @param count The number to show.
 * @param max Largest number shown before it is written as `max+`.
 * @param containerColor Fill colour token.
 * @param modifier Layout modifiers applied to the badge.
 */
@SduiUsage(
    "Use DsBadge for a small count on top of another component, inside a DsBox with contentAlignment " +
        "topEnd."
)
@SduiComponent
@Composable
fun DsBadge(
    count: Int,
    @SduiDefault("99") max: Int = 99,
    @SduiRes(ResType.COLOR)
    @SduiDefault("DsTheme.colors.error")
    containerColor: Color = DsTheme.colors.error,
    modifier: Modifier = Modifier,
) {
    if (count <= 0) return
    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                .clip(DsShapes.pill)
                .background(containerColor)
                .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (count > max) "$max+" else "$count",
            style = DsTheme.typography.caption,
            color = Color.White,
        )
    }
}

/**
 * Horizontal bar showing how far a task has got.
 *
 * [Invariant] `progress` is a literal number from 0 to 1. Its schema is hand-written with
 * `@SduiSchema`, which is how a catalog states a range or a literal-only number that a Kotlin type
 * cannot express: STRICT validation refuses a `{"@path": ...}` binding or a string. 1.0.0-alpha04
 * does not check `minimum`/`maximum` at runtime, so the range guides the agent and the bar clamps
 * anything outside it.
 *
 * [Anti-Pattern] Do not resend the whole surface to move the bar; send `updateComponents` for this
 * node only.
 *
 * @param progress Completed share of the task, from 0 to 1.
 * @param label Text shown above the bar; hidden when empty.
 * @param modifier Layout modifiers applied to the column holding label and bar.
 */
@SduiExample(
    name = "ds-upload",
    json =
        """[
  {"version": "1.0", "createSurface": {"surfaceId": "upload"}},
  {"version": "1.0", "updateComponents": {"surfaceId": "upload", "components": [
    {"id": "root", "component": "DsProgressBar", "label": "Uploading photos", "progress": 0.4}
  ]}}
]""",
)
@SduiUsage("Use DsProgressBar for a task with a known share done, such as an upload.")
@SduiComponent
@Composable
fun DsProgressBar(
    @SduiSchema(
        """{"type": "number", "minimum": 0, "maximum": 1, "description": "Completed share of the task, from 0 to 1."}"""
    )
    progress: Double,
    @SduiDefault("\"\"") label: String = "",
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label.isNotEmpty()) {
            Text(label, style = DsTheme.typography.caption, color = DsTheme.contentColor)
        }
        LinearProgressIndicator(
            progress = { progress.toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = DsTheme.colors.accent,
            trackColor = DsTheme.colors.onSurface.copy(alpha = 0.12f),
        )
    }
}

/**
 * Centered icon, message and optional actions for a screen with nothing to show.
 *
 * [Invariant] `message` is `@SduiRes(ResType.STRING)`: a key from DsStrings (`emptyInbox`,
 * `offline`, `noResults`) shows that copy, and any other text is shown as written.
 *
 * @param message A DsStrings key, or the text itself.
 * @param icon Icon token drawn above the message.
 * @param modifier Layout modifiers applied to the column.
 * @param actions Buttons shown under the message, such as Retry.
 */
@SduiExample(
    name = "ds-empty-inbox",
    json =
        """[
  {"version": "1.0", "createSurface": {"surfaceId": "empty_inbox"}},
  {"version": "1.0", "updateComponents": {"surfaceId": "empty_inbox", "components": [
    {"id": "root", "component": "DsEmptyState", "message": "emptyInbox", "icon": {"type": "icon", "value": "check"}, "actions": ["refresh_button"]},
    {"id": "refresh_button", "component": "DsButton", "variant": "ghost", "onClick": {"event": {"name": "refresh"}}, "content": ["refresh_label"]},
    {"id": "refresh_label", "component": "DsText", "text": "Refresh", "style": {"type": "typography", "value": "button"}}
  ]}}
]""",
)
@SduiUsage(
    "Use DsEmptyState as the whole content of a list or screen that has no items, with a DsStrings " +
        "key as message and at most two DsButton actions."
)
@SduiComponent
@Composable
fun DsEmptyState(
    @SduiRes(ResType.STRING) message: String,
    @SduiRes(ResType.ICON) @SduiDefault("DsIcons.Info") icon: ImageVector = DsIcons.Info,
    modifier: Modifier = Modifier,
    @SduiChildren actions: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = DsTheme.colors.accent, modifier = Modifier.size(48.dp))
        Text(
            DsStrings.resolve(message),
            style = DsTheme.typography.body,
            color = DsTheme.contentColor,
            textAlign = TextAlign.Center,
        )
        CompositionLocalProvider(
            LocalColumnScope provides this,
            LocalRowScope provides null,
            LocalBoxScope provides null,
        ) {
            actions()
        }
    }
}

/**
 * Text-only link button.
 *
 * @param text The link text.
 * @param onClick Action run when the user taps the link.
 * @param modifier Layout modifiers applied to the button.
 */
@Deprecated("Use DsButton with variant ghost and a child DsText.")
@SduiComponent
@Composable
fun DsLinkButton(
    text: String,
    @SduiUserGesture onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(onClick = onClick, modifier = modifier) {
        Text(text, style = DsTheme.typography.button, color = DsTheme.colors.accent)
    }
}
