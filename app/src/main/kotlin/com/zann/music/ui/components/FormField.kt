package com.zann.music.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraDestructive
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextFaint
import com.zann.music.ui.theme.VyoraTextMuted

/** The app's text field: one line, iOS-ish rounded outline, optional password masking and error line. */
@Composable
fun VyoraTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    error: String? = null,
    singleLine: Boolean = true,
) {
    // Tombol mata: tampilkan/sembunyikan password (hanya untuk kolom password).
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = VyoraTextMuted) },
        placeholder = placeholder?.let { { Text(it, color = VyoraTextFaint) } },
        singleLine = singleLine,
        visualTransformation = if (password && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (password) {
            {
                IconButton(onClick = { visible = !visible }) {
                    Icon(
                        imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (visible) "Sembunyikan password" else "Tampilkan password",
                        tint = VyoraTextMuted,
                    )
                }
            }
        } else null,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (password) KeyboardType.Password else keyboardType,
            autoCorrectEnabled = false,
        ),
        isError = error != null,
        supportingText = error?.let { { Text(it, color = VyoraDestructive) } },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = VyoraText, unfocusedTextColor = VyoraText,
            cursorColor = VyoraAccent, focusedBorderColor = VyoraAccent, unfocusedBorderColor = VyoraTextFaint,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}
