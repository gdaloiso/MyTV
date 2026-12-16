package com.mytv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.mytv.data.key
import com.mytv.ui.MainViewModel
import com.mytv.ui.MyTvTheme
import com.mytv.ui.PlayerScreen
import com.mytv.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MyTvTheme { App(vm) } }
    }
}

@Composable
private fun App(vm: MainViewModel) {
    val state by vm.state.collectAsState()
    var inSettings by rememberSaveable { mutableStateOf(false) }
    // Canale in onda identificato dall'URL, così resta corretto anche se la playlist si aggiorna.
    var playingUrl by rememberSaveable { mutableStateOf<String?>(null) }
    // Identità stabile del canale (tvg-id o nome): se un aggiornamento cambia l'URL, il canale in onda si ritrova da qui.
    var playingKey by rememberSaveable { mutableStateOf<String?>(null) }

    val index = state.channels.indexOfFirst { it.url == playingUrl }

    // Come una TV: appena i canali sono disponibili parte l'ultimo visto, altrimenti il canale 1.
    LaunchedEffect(state.channels) {
        if (state.channels.isNotEmpty() && index < 0) {
            val moved = playingKey?.let { k -> state.channels.firstOrNull { it.key == k } }
            val last = vm.lastChannelIndex()
            val ch = moved ?: state.channels[if (last >= 0) last else 0]
            playingUrl = ch.url
            playingKey = ch.key
            vm.rememberChannel(ch)
        }
    }

    if (inSettings || state.channels.isEmpty()) {
        if (inSettings) BackHandler { inSettings = false }
        SettingsScreen(
            url = state.playlistUrl,
            error = state.error,
            loading = state.loading,
            onSave = { vm.setPlaylistUrl(it); inSettings = false },
            onBack = { inSettings = false },
        )
    } else if (index >= 0) {
        PlayerScreen(
            channels = state.channels,
            epg = state.epg,
            notice = state.notice,
            onNoticeShown = vm::dismissNotice,
            index = index,
            onIndexChange = {
                val ch = state.channels[it]
                playingUrl = ch.url
                playingKey = ch.key
                vm.rememberChannel(ch)
            },
            onSettings = { inSettings = true },
        )
    }
}
