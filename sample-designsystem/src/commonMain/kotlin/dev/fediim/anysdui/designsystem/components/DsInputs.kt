package dev.fediim.anysdui.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.fediim.anysdui.annotations.SduiCheckable
import dev.fediim.anysdui.annotations.SduiComponent
import dev.fediim.anysdui.annotations.SduiDefault
import dev.fediim.anysdui.annotations.SduiExample
import dev.fediim.anysdui.annotations.SduiSchema
import dev.fediim.anysdui.annotations.SduiUsage
import dev.fediim.anysdui.designsystem.DsTheme
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/**
 * On/off switch with a label, for a setting that applies at once.
 *
 * [Invariant] `value` and `onValueChange` are a two-way `Boolean` pair: bound to a path, each flip
 * stores a JSON boolean there. A literal `value` draws the switch disabled.
 *
 * [Anti-Pattern] Do not use a switch for a choice that only applies after a submit button; use
 * DsCheckbox there.
 *
 * @param value Whether the switch is on.
 * @param onValueChange Called with the new state when the user flips the switch.
 * @param label Text shown before the switch, describing the setting.
 * @param enabled Whether the switch takes input.
 * @param modifier Layout modifiers applied to the row holding label and switch.
 */
@SduiExample(
    name = "ds-settings",
    json =
        """[
  {"version": "1.0", "createSurface": {"surfaceId": "settings"}},
  {"version": "1.0", "updateComponents": {"surfaceId": "settings", "components": [
    {"id": "root", "component": "DsColumn", "spacing": 8, "content": ["wifi_switch", "volume_slider"]},
    {"id": "wifi_switch", "component": "DsSwitch", "label": "Wi-Fi", "value": {"@path": "/settings/wifi"}},
    {"id": "volume_slider", "component": "DsSlider", "label": "Volume", "value": {"@path": "/settings/volume"}, "min": 0, "max": 10, "steps": 9}
  ]}},
  {"version": "1.0", "updateDataModel": {"surfaceId": "settings", "path": "/settings", "value": {"wifi": true, "volume": 4}}}
]""",
)
@SduiUsage(
    "Use DsSwitch for a single setting that takes effect immediately. Bind value to a boolean path."
)
@SduiComponent
@Composable
fun DsSwitch(
    value: Boolean,
    onValueChange: (Boolean) -> Unit,
    label: String,
    @SduiDefault("true") enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = DsTheme.typography.body, color = DsTheme.contentColor)
        Switch(
            checked = value,
            onCheckedChange = onValueChange,
            enabled = enabled,
            colors =
                SwitchDefaults.colors(
                    checkedTrackColor = DsTheme.colors.accent,
                    checkedThumbColor = DsTheme.colors.onAccent,
                ),
        )
    }
}

/**
 * Checkbox with a label, for an option the user confirms before submitting a form.
 *
 * [Invariant] A two-way `Boolean` pair like DsSwitch. Being `@SduiCheckable`, it takes `@checks`,
 * so a form can require it: `{"condition": {"@path": "/form/terms"}, "message": "..."}`.
 *
 * @param value Whether the box is checked.
 * @param onValueChange Called with the new state when the user taps the box or its label.
 * @param label Text shown after the box.
 * @param enabled Whether the box takes input.
 * @param modifier Layout modifiers applied to the row holding box and label.
 */
@SduiExample(
    name = "ds-terms",
    json =
        """[
  {"version": "1.0", "createSurface": {"surfaceId": "terms"}},
  {"version": "1.0", "updateComponents": {"surfaceId": "terms", "components": [
    {"id": "root", "component": "DsCheckbox", "label": "I accept the terms", "value": {"@path": "/form/terms"}}
  ]}},
  {"version": "1.0", "updateDataModel": {"surfaceId": "terms", "path": "/form", "value": {"terms": false}}}
]""",
)
@SduiUsage(
    "Use DsCheckbox for an option confirmed with a form, such as accepting terms. Attach @checks " +
        "to make it required."
)
@SduiCheckable
@SduiComponent
@Composable
fun DsCheckbox(
    value: Boolean,
    onValueChange: (Boolean) -> Unit,
    label: String,
    @SduiDefault("true") enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = value,
            onCheckedChange = onValueChange,
            enabled = enabled,
            colors = CheckboxDefaults.colors(checkedColor = DsTheme.colors.accent),
        )
        Text(label, style = DsTheme.typography.body, color = DsTheme.contentColor)
    }
}

/**
 * Slider choosing a number in a range, with a label above it.
 *
 * [Invariant] A two-way `Double` pair: bound to a path, the renderer stores a JSON number. A value
 * outside `min`..`max` is drawn clamped and stored unchanged until the user moves the thumb.
 *
 * [Anti-Pattern] Do not use a slider for an exact number such as a quantity; use a DsTextField.
 *
 * @param value Current number.
 * @param onValueChange Called with the new number as the user drags.
 * @param label Text shown above the slider.
 * @param min Smallest value.
 * @param max Largest value.
 * @param steps Number of discrete stops between `min` and `max`; 0 is continuous.
 * @param modifier Layout modifiers applied to the column holding label and slider.
 */
@SduiUsage(
    "Use DsSlider to pick an approximate value in a range, such as volume or a rating. Bind value " +
        "to a number path."
)
@SduiComponent
@Composable
fun DsSlider(
    value: Double,
    onValueChange: (Double) -> Unit,
    label: String,
    @SduiDefault("0.0") min: Double = 0.0,
    @SduiDefault("1.0") max: Double = 1.0,
    @SduiDefault("0") steps: Int = 0,
    modifier: Modifier = Modifier,
) {
    val low = min.toFloat()
    val high = max.toFloat().coerceAtLeast(low)
    Column(modifier = modifier.fillMaxWidth()) {
        Text(label, style = DsTheme.typography.caption, color = DsTheme.contentColor)
        Slider(
            value = value.toFloat().coerceIn(low, high),
            onValueChange = { onValueChange(it.toDouble()) },
            valueRange = low..high,
            steps = steps.coerceAtLeast(0),
            colors =
                SliderDefaults.colors(
                    thumbColor = DsTheme.colors.accent,
                    activeTrackColor = DsTheme.colors.accent,
                ),
        )
    }
}

/**
 * Wrapping group of filter chips; the user selects any number of options.
 *
 * [Invariant] `value` is a two-way `List<String>`: the selected options, stored as a JSON array of
 * strings. `options` is a literal array whose schema comes from `@SduiSchema`, because AnySDUI has
 * no generated schema for a plain `List<String>` property.
 *
 * [Anti-Pattern] Do not list more than about a dozen options; use a DsTextField search instead.
 *
 * @param value The selected options.
 * @param onValueChange Called with the new selection when a chip is toggled.
 * @param options The options to show, in order.
 * @param singleSelect When true, selecting a chip clears the others.
 * @param modifier Layout modifiers applied to the group.
 */
@SduiExample(
    name = "ds-topics",
    json =
        """[
  {"version": "1.0", "createSurface": {"surfaceId": "topics"}},
  {"version": "1.0", "updateComponents": {"surfaceId": "topics", "components": [
    {"id": "root", "component": "DsChipGroup", "options": ["Kotlin", "Compose", "A2UI", "Design"], "value": {"@path": "/interests"}}
  ]}},
  {"version": "1.0", "updateDataModel": {"surfaceId": "topics", "path": "/interests", "value": ["Kotlin"]}}
]""",
)
@SduiUsage(
    "Use DsChipGroup to let the user pick tags or filters from a short fixed list. Bind value to a " +
        "string-array path."
)
@OptIn(ExperimentalLayoutApi::class)
@SduiComponent
@Composable
fun DsChipGroup(
    value: List<String>,
    onValueChange: (List<String>) -> Unit,
    @SduiSchema(
        """{"type": "array", "items": {"type": "string", "minLength": 1}, "minItems": 1, "uniqueItems": true, "description": "The options to show, in order."}"""
    )
    options: JsonArray,
    @SduiDefault("false") singleSelect: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val labels = options.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEach { option ->
            val selected = option in value
            FilterChip(
                selected = selected,
                onClick = {
                    onValueChange(
                        when {
                            selected -> value - option
                            singleSelect -> listOf(option)
                            else -> value + option
                        }
                    )
                },
                label = { Text(option, style = DsTheme.typography.button) },
                colors =
                    FilterChipDefaults.filterChipColors(
                        selectedContainerColor = DsTheme.colors.accent,
                        selectedLabelColor = DsTheme.colors.onAccent,
                    ),
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
    }
}
