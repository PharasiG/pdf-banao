package io.github.zav.pdfbanao.core.ui.component

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme

/**
 * A box for a password (the viewer's locked PDFs, PRD F10; Lock and Unlock, PRD F15). The
 * letters are hidden as dots until the user taps "Show": words, not an eye icon, so everyone knows
 * what it does. The password is never kept anywhere by this box.
 *
 * @param label the box's name, "Password" unless given.
 * @param error a message under the box, like "That password isn't right", or null.
 * @param imeAction the keyboard's action key: Done, or Next to go on to the next box.
 * @param textStyle how big the typed letters (or dots) are: bigger on a tool's own screen.
 * @param onDone called for the keyboard's Done key.
 * @param onNext called for the keyboard's Next key, to go on to the next box. Without it, Next
 *   goes to whatever comes next, which on a hardware keyboard is this box's own Show button.
 */
@Composable
fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.password),
    error: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    textStyle: TextStyle = LocalTextStyle.current,
    onDone: () -> Unit = {},
    onNext: (() -> Unit)? = null,
) {
    var isShown by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        textStyle = textStyle,
        label = { Text(label) },
        trailingIcon = {
            val action =
                stringResource(if (isShown) R.string.password_hide else R.string.password_show)
            TextButton(
                onClick = { isShown = !isShown },
                // TalkBack: "New password, Show": two boxes on one screen each have a Show button
                // (task 5.2).
                modifier = Modifier.semantics { contentDescription = "$label, $action" },
            ) {
                Text(action)
            }
        },
        supportingText = error?.let { { Text(it) } },
        isError = error != null,
        visualTransformation =
            if (isShown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = imeAction,
        ),
        keyboardActions = KeyboardActions(
            onDone = { onDone() },
            onNext = onNext?.let { next -> { next() } },
        ),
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
