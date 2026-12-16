package com.mytv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Accent = Color(0xFFFF8A3D)
val Bg = Color(0xFF0B0B0F)
val Surface1 = Color(0xFF1A1A22)

@Composable
fun MyTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(primary = Accent, background = Bg, surface = Surface1),
        content = content,
    )
}

/** Bordo evidenziato quando l'elemento ha il focus del telecomando. */
@Composable
fun Modifier.focusBorder(shape: RoundedCornerShape = RoundedCornerShape(12.dp)): Modifier {
    var focused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { focused = it.isFocused }
        .border(if (focused) 3.dp else 0.dp, if (focused) Accent else Color.Transparent, shape)
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TvButton(label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    androidx.compose.material3.Text(
        label, color = Color.White,
        modifier = Modifier
            .padding(start = 12.dp)
            .focusBorder(shape)
            .clip(shape)
            .background(Surface1)
            .combinedClickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}
