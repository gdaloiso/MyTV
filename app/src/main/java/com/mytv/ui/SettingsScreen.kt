package com.mytv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(
    url: String,
    error: String?,
    loading: Boolean,
    onSave: (String) -> Unit,
    onBack: () -> Unit,
) {
    var text by remember { mutableStateOf(url) }
    Column(Modifier.fillMaxSize().background(Bg).imePadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text("Impostazioni", color = Accent, fontSize = 32.sp)
        Text("URL playlist M3U", color = Color.White, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSave(text) }),
        )
        Text(
            "Esempio: https://raw.githubusercontent.com/hellomoto8999/TVITALIA/main/iptvit.m3u",
            color = Color.Gray, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp),
        )
        if (loading) Text("Caricamento...", color = Color.White, modifier = Modifier.padding(top = 12.dp))
        error?.let { Text(it, color = Color(0xFFFF6B6B), modifier = Modifier.padding(top = 12.dp)) }
        Row(Modifier.padding(top = 24.dp)) {
            TvButton("Salva e aggiorna") { onSave(text) }
            TvButton("Indietro", onBack)
        }
    }
}
