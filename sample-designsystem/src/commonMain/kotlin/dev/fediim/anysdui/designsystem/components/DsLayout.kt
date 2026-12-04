package dev.fediim.anysdui.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.fediim.anysdui.annotations.SduiAlignment
import dev.fediim.anysdui.annotations.SduiChild
import dev.fediim.anysdui.annotations.SduiChildren
import dev.fediim.anysdui.annotations.SduiComponent
import dev.fediim.anysdui.annotations.SduiDefault
import dev.fediim.anysdui.annotations.SduiExample
import dev.fediim.anysdui.annotations.SduiUsage
import dev.fediim.anysdui.annotations.SduiUserGesture
import dev.fediim.anysdui.designsystem.DsTheme
import dev.fediim.anysdui.runtime.LocalBoxScope
import dev.fediim.anysdui.runtime.LocalColumnScope
import dev.fediim.anysdui.runtime.LocalRowScope

/**
 * Stacks its children on top of each other, all at one alignment.
 *
 * [Invariant] Children are drawn in list order, so the last one is on top. The box provides its
 * own `BoxScope` to them and no column or row scope, so a child's `weight` modifier does nothing.
 *
 * @param contentAlignment Where every child is placed inside the box.
 * @param modifier Layout modifiers applied to the box.
 * @param content Children drawn on top of each other.
 */
@SduiExample(
    name = "ds-avatar-badge",
    json =
        """[
  {"version": "1.0", "createSurface": {"surfaceId": "avatar_badge"}},
  {"version": "1.0", "updateComponents": {"surfaceId": "avatar_badge", "components": [
    {"id": "root", "component": "DsBox", "contentAlignment": "topEnd", "content": ["avatar", "unread_badge"]},
    {"id": "avatar", "component": "DsAvatar", "name": {"@path": "/user/name"}, "size": 48},
    {"id": "unread_badge", "component": "DsBadge", "count": {"@path": "/user/unread"}}
  ]}},
  {"version": "1.0", "updateDataModel": {"surfaceId": "avatar_badge", "path": "/user", "value": {"name": "Grace Hopper", "unread": 3}}}
]""",
)
@SduiUsage(
    "Use DsBox only to overlay components, such as a DsBadge on a DsAvatar. Use DsColumn or DsRow " +
        "for ordinary layout."
)
@SduiComponent
@Composable
fun DsBox(
    @SduiDefault("SduiAlignment.TopStart") contentAlignment: SduiAlignment = SduiAlignment.TopStart,
    modifier: Modifier = Modifier,
    @SduiChildren content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier, contentAlignment = contentAlignment.toAlignment()) {
        CompositionLocalProvider(
            LocalBoxScope provides this,
            LocalColumnScope provides null,
            LocalRowScope provides null,
        ) {
            content()
        }
    }
}

/**
 * One tappable row of a list: a leading child, a headline and an optional supporting line.
 *
 * [Invariant] `leading` holds exactly one component id (`@SduiChild`), usually a DsAvatar or a
 * DsIcon; it is not a list.
 *
 * [Anti-Pattern] Do not put buttons inside a list item; the whole row is the tap target.
 *
 * @param headline Main line of the row.
 * @param supporting Secondary line under the headline; hidden when empty.
 * @param onClick Action run when the user taps the row.
 * @param showDivider Whether a divider is drawn under the row.
 * @param modifier Layout modifiers applied to the row.
 * @param leading The one component drawn before the text.
 */
@SduiExample(
    name = "ds-inbox",
    json =
        """[
  {"version": "1.0", "createSurface": {"surfaceId": "inbox"}},
  {"version": "1.0", "updateComponents": {"surfaceId": "inbox", "components": [
    {"id": "root", "component": "DsListItem", "headline": "Ada Lovelace", "supporting": "Notes on the engine", "leading": "ada_avatar", "onClick": {"event": {"name": "open_thread", "context": {"thread": "ada"}}}},
    {"id": "ada_avatar", "component": "DsAvatar", "name": "Ada Lovelace"}
  ]}}
]""",
)
@SduiUsage(
    "Use DsListItem for each row of a list of people, messages or settings. Put the avatar or icon " +
        "in leading and handle the tap in onClick."
)
@SduiComponent
@Composable
fun DsListItem(
    headline: String,
    @SduiUserGesture onClick: () -> Unit,
    @SduiDefault("\"\"") supporting: String = "",
    @SduiDefault("true") showDivider: Boolean = true,
    modifier: Modifier = Modifier,
    @SduiChild leading: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading()
            Spacer(Modifier.width(12.dp))
            Column {
                Text(headline, style = DsTheme.typography.body, color = DsTheme.contentColor)
                if (supporting.isNotEmpty()) {
                    Text(
                        supporting,
                        style = DsTheme.typography.caption,
                        color = DsTheme.contentColor.copy(alpha = 0.7f),
                    )
                }
            }
        }
        if (showDivider) HorizontalDivider(color = DsTheme.colors.onSurface.copy(alpha = 0.12f))
    }
}

internal fun SduiAlignment.toAlignment(): Alignment =
    when (this) {
        SduiAlignment.TopStart -> Alignment.TopStart
        SduiAlignment.TopCenter -> Alignment.TopCenter
        SduiAlignment.TopEnd -> Alignment.TopEnd
        SduiAlignment.CenterStart -> Alignment.CenterStart
        SduiAlignment.Center -> Alignment.Center
        SduiAlignment.CenterEnd -> Alignment.CenterEnd
        SduiAlignment.BottomStart -> Alignment.BottomStart
        SduiAlignment.BottomCenter -> Alignment.BottomCenter
        SduiAlignment.BottomEnd -> Alignment.BottomEnd
    }
