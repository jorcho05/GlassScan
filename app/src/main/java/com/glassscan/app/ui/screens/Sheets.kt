package com.glassscan.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.glassscan.app.ui.glass.AccentButton
import com.glassscan.app.ui.glass.GlassPill
import com.glassscan.app.ui.glass.GlassSheet
import com.glassscan.app.ui.theme.LocalGlass
import kotlinx.coroutines.delay

@Composable
fun RenameSheet(initial: String?, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val p = LocalGlass.current
    GlassSheet(visible = initial != null, onDismiss = onDismiss) {
        var value by remember(initial) {
            mutableStateOf(TextFieldValue(initial ?: "", TextRange(0, (initial ?: "").length)))
        }
        val focus = remember { FocusRequester() }
        LaunchedEffect(initial) { if (initial != null) { delay(250); runCatching { focus.requestFocus() } } }
        Text("Renombrar", style = MaterialTheme.typography.headlineSmall, color = p.text)
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth()
                .background(p.text.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
                .border(1.dp, p.text.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.text),
                cursorBrush = SolidColor(p.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm(value.text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassPill("Cancelar", onDismiss, Modifier.weight(1f), height = 50.dp)
            AccentButton("Guardar", { onConfirm(value.text) }, Modifier.weight(1f), icon = Icons.Rounded.Check, height = 50.dp)
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
fun ConfirmDeleteSheet(title: String?, message: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val p = LocalGlass.current
    GlassSheet(visible = title != null, onDismiss = onDismiss) {
        Text(title ?: "", style = MaterialTheme.typography.headlineSmall, color = p.text)
        Spacer(Modifier.height(6.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassPill("Cancelar", onDismiss, Modifier.weight(1f), height = 50.dp)
            Row(
                Modifier.weight(1f).height(50.dp)
                    .background(p.danger, RoundedCornerShape(25.dp))
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                androidx.compose.material3.TextButton(onClick = onConfirm) {
                    androidx.compose.material3.Icon(Icons.Rounded.DeleteOutline, null, tint = androidx.compose.ui.graphics.Color.White)
                    Spacer(Modifier.padding(3.dp))
                    Text("Eliminar", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}
