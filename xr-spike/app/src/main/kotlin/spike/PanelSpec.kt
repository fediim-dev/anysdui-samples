package spike

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/** The `createSurface.metadata.extensions` key that carries the panel settings (spike only). */
const val ANYSDUI_XR_PANEL = "anysdui_xr_panel"

/**
 * Panel size and offset in dp, as the spike reads them from [ANYSDUI_XR_PANEL].
 *
 * A null [widthDp] or [heightDp] means the spec left it out and the panel default applies.
 */
data class PanelSpec(
    val widthDp: Float?,
    val heightDp: Float?,
    val offsetXDp: Float = 0f,
    val offsetYDp: Float = 0f,
    val offsetZDp: Float = 0f,
)

/**
 * Reads the panel spec from [extensions].
 *
 * Returns null when [ANYSDUI_XR_PANEL] is absent or not an object. A field that is not a finite
 * number is ignored, and so is a width or height that is not positive.
 */
fun panelSpecOf(extensions: JsonObject?): PanelSpec? {
    val panel = extensions?.get(ANYSDUI_XR_PANEL) as? JsonObject ?: return null
    val offset = panel["offsetDp"] as? JsonObject
    return PanelSpec(
        widthDp = panel["widthDp"].finiteNumber()?.takeIf { it > 0f },
        heightDp = panel["heightDp"].finiteNumber()?.takeIf { it > 0f },
        offsetXDp = offset?.get("x").finiteNumber() ?: 0f,
        offsetYDp = offset?.get("y").finiteNumber() ?: 0f,
        offsetZDp = offset?.get("z").finiteNumber() ?: 0f,
    )
}

private fun JsonElement?.finiteNumber(): Float? {
    if (this !is JsonPrimitive || this is JsonNull || isString) return null
    val value = doubleOrNull?.toFloat() ?: return null
    return value.takeIf { it.isFinite() }
}
