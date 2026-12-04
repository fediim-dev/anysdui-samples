package dev.fediim.anysdui.designsystem

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.fediim.anysdui.annotations.ResType
import dev.fediim.anysdui.annotations.SduiTheme

/**
 * Design system shape tokens mapping onto A2UI ShapeRef tokens.
 *
 * Every property becomes a token named after it (`small`, `medium`, `large`, `pill`), so an agent
 * writes `{"type": "shape", "value": "pill"}`. The generated renderer resolves them in
 * `resolveShape`, and also understands `circle` and the Material size aliases.
 */
@SduiTheme(ResType.SHAPE)
object DsShapes {
    /** 4 dp corners: chips, badges and text fields. */
    val small: Shape = RoundedCornerShape(4.dp)

    /** 12 dp corners: cards and the default surface shape. */
    val medium: Shape = RoundedCornerShape(12.dp)

    /** 24 dp corners: hero cards and sheets. */
    val large: Shape = RoundedCornerShape(24.dp)

    /** Fully rounded ends: avatars and pill buttons. */
    val pill: Shape = CircleShape
}

/**
 * Design system copy tokens: localisable strings an agent names by key instead of writing text.
 *
 * [Invariant] AnySDUI 1.0.0-alpha04 declares `ResType.STRING` but emits no `StringRef` for it yet: a
 * `@SduiRes(ResType.STRING)` parameter is a plain `DynamicString` on the wire. Components that take
 * one resolve it themselves through [resolve], which falls back to the text it was given, so a
 * literal sentence still renders.
 */
@SduiTheme(ResType.STRING)
object DsStrings {
    /** Shown when a list has no items. */
    const val emptyInbox: String = "You're all caught up."

    /** Shown when the device has no connection. */
    const val offline: String = "You're offline. We'll retry when you're back."

    /** Shown when a search finds nothing. */
    const val noResults: String = "No results. Try another search."

    private val byKey =
        mapOf("emptyInbox" to emptyInbox, "offline" to offline, "noResults" to noResults)

    /** The copy for [keyOrText], or [keyOrText] itself when it names no token. */
    fun resolve(keyOrText: String): String = byKey[keyOrText] ?: keyOrText
}
