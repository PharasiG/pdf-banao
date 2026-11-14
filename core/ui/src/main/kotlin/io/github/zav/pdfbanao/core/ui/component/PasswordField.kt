package io.github.zav.pdfbanao.core.ui.component

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme

/**
 * A box for a password (the viewer's locked PDFs, PRD F10; later Lock and Unlock, PRD F15). The
 * letters are hidden as dots until the user taps "Show": words, not an eye icon, so everyone knows
 * what it does. The password is never kept anywhere by this box.
 *
 * @param error a message under the box, like "That password isn't right", or null.
 * @param onDone called for the keyboard's Done key.
 */
@Composable
fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    onDone: () -> Unit = {},
) {
    var isShown by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = { Text(stringResource(R.string.password)) },
        trailingIcon = {
            TextButton(onClick = { isShown = !isShown }) {
                Text(
                    stringResource(if (isShown) R.string.password_hide else R.string.password_show),
                )
            }
        },
        supportingText = error?.let { { Text(it) } },
        isError = error != null,
        visualTransformation =
            if (isShown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        singleLine = true,
    )
}

@PreviewLightDarkHindiBigFont
@Composable
private fun PasswordFieldPreview() {
    PdfBanaoTheme {
        Surface {
            PasswordField(
                value = "test123",
                onValueChange = {},
                error = stringResource(R.string.error_wrong_password),
            )
        }
    }
}
