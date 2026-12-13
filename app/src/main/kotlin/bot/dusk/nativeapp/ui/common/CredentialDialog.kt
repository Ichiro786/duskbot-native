package bot.dusk.nativeapp.ui.common

import kotlinx.serialization.json.JsonObject
import bot.dusk.nativeapp.protocol.str
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import bot.dusk.nativeapp.protocol.HttpError
import bot.dusk.nativeapp.protocol.SealTrustError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun SecretField(
    value: String, change: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    enabled: Boolean = true, password: Boolean = false, next: Boolean = false, multiline: Boolean = false,
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value, change, modifier.fillMaxWidth().semantics { if (password) contentType = ContentType.Password },
        enabled = enabled, singleLine = !multiline, maxLines = if (multiline) 4 else 1, label = { Text(label) }, shape = RoundedCornerShape(18.dp),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false,
            imeAction = if (multiline) ImeAction.Default else if (next) ImeAction.Next else ImeAction.Done),
        trailingIcon = { TextButton(onClick = { visible = !visible }, enabled = enabled) { Text(if (visible) "Hide" else "Show") } },
    )
}

internal class CredentialProblem(val description: String) : Exception()

@Composable
internal fun CredentialDialog(
    title: String, label: String, tag: String, onDismiss: () -> Unit,
    action: String = "Save", password: Boolean = false,
    validate: (String) -> String? = { if (it.isBlank()) "Enter a value." else null },
    before: @Composable (Boolean) -> Unit = {},
    submit: suspend (String) -> Unit,
) {
    var value by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val close = { value = ""; onDismiss() }
    GlassDialog(title, close, tag = tag, dismissible = !busy, scrollBody = true,
        dismiss = DialogAction("Cancel", enabled = !busy, onClick = close),
        confirm = DialogAction(if (busy) "Working…" else action, "$tag.confirm", enabled = !busy) {
            problem = validate(value)
            if (problem == null) {
                busy = true
                scope.launch {
                    try {
                        submit(value)
                        close()
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) {
                        problem = when (e) {
                            is CredentialProblem -> e.description
                            is SealTrustError -> "Could not verify the workspace identity. Check with its owner before pairing again."
                            is HttpError -> when {
                                (e.answer as? JsonObject)?.str("check") == "wrong_key" -> "The provider rejected this key. Check it and try again."
                                e.status == 403 -> "Your account lacks permission to do this."
                                e.status == 404 -> "This action is unavailable on this workspace."
                                else -> "Request failed (${e.status}). Check your input and try again."
                            }
                            else -> "Could not save. Check the value and your connection, then try again."
                        }
                    } finally { busy = false }
                }
            }
        },
    ) {
        before(!busy)
        SecretField(value, { value = it; problem = null }, label, Modifier.testTag("$tag.input"), !busy, password)
        problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
