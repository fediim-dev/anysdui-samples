package dev.fediim.anysdui.designsystem.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.fediim.anysdui.annotations.SduiCheckable
import dev.fediim.anysdui.annotations.SduiComponent
import dev.fediim.anysdui.annotations.SduiDefault
import dev.fediim.anysdui.annotations.SduiExample
import dev.fediim.anysdui.annotations.SduiPreferred
import dev.fediim.anysdui.annotations.SduiUsage
import dev.fediim.anysdui.designsystem.DsTheme

/**
 * Standard text input field for the AnySDUI Design System.
 *
 * Renders a label above the text box, with support for placeholders, enabled state, and
 * state-hoisted value change notification.
 *
 * [Invariant] `value` and `onValueChange` form a two-way pair: when `value` is a `{"@path": ...}`
 * binding the renderer writes every keystroke back to that path; any other `value` is read-only.
 *
 * [Anti-Pattern] Do not validate input in the agent after submit; attach `@checks` (required,
 * email, length, regex) so the renderer reports the problem as the user types. The example below
 * leaves them out only because the 1.0.0-alpha04 example checker does not accept `@checks` yet;
 * `src/jvmTest/resources/checks/sign-in.json` shows them and passes STRICT validation.
 *
 * @param value Current text value of the input field.
 * @param onValueChange Callback invoked when the user types or alters text.
 * @param label Text label displayed above the input field.
 * @param placeholder Hint text displayed when the input field is empty.
 * @param enabled Whether the input field is interactive.
 * @param readOnly Whether the input field is read-only and non-editable.
 * @param modifier Layout and styling modifiers to apply to the container.
 */
@SduiExample(
    name = "ds-sign-in",
    json =
        """[
  {"version": "1.0", "createSurface": {"surfaceId": "sign_in"}},
  {"version": "1.0", "updateComponents": {"surfaceId": "sign_in", "components": [
    {"id": "root", "component": "DsColumn", "spacing": 12, "content": ["email_field", "password_field", "submit_button"]},
    {"id": "email_field", "component": "DsTextField", "label": "Email", "placeholder": "you@example.com", "value": {"@path": "/form/email"}},
    {"id": "password_field", "component": "DsTextField", "label": "Password", "value": {"@path": "/form/password"}},
    {"id": "submit_button", "component": "DsButton", "onClick": {"event": {"name": "sign_in", "context": {"email": {"@path": "/form/email"}}}}, "content": ["submit_label"]},
    {"id": "submit_label", "component": "DsText", "text": "Sign in", "style": {"type": "typography", "value": "button"}}
  ]}},
  {"version": "1.0", "updateDataModel": {"surfaceId": "sign_in", "path": "/form", "value": {"email": "", "password": ""}}}
]""",
)
@SduiUsage(
    "Use DsTextField for one line of free text. Bind value to a path so input is stored, give it a " +
        "label, and attach @checks for required or formatted input."
)
@SduiCheckable
@SduiPreferred
@SduiComponent
@Composable
fun DsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    @SduiPreferred @SduiDefault("\"\"") placeholder: String = "",
    @SduiDefault("true") enabled: Boolean = true,
    @SduiDefault("false") readOnly: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = DsTheme.typography.caption,
            color = DsTheme.colors.onSurface.copy(alpha = 0.6f),
        )
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder =
                if (placeholder.isNotEmpty()) {
                    { Text(text = placeholder) }
                } else null,
            enabled = enabled,
            readOnly = readOnly,
            modifier = Modifier.fillMaxWidth(),
            textStyle = DsTheme.typography.body,
            singleLine = true,
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DsTheme.colors.primary,
                    unfocusedBorderColor = DsTheme.colors.onSurface.copy(alpha = 0.2f),
                    disabledBorderColor = DsTheme.colors.onSurface.copy(alpha = 0.1f),
                ),
        )
    }
}
