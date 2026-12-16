package com.mytv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mytv.data.Channel
import com.mytv.data.Epg
import com.mytv.data.EpgRepository
import com.mytv.data.PlaylistDiff
import com.mytv.data.PlaylistRepository
import com.mytv.data.Prefs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val channels: List<Channel> = emptyList(),
    val favorites: Set<String> = emptySet(),
    val loading: Boolean = false,
    val error: String? = null,
    val playlistUrl: String = "",
    val epg: Epg = Epg.EMPTY,
    /** Avviso temporaneo (es. canali nuovi/rimossi dopo un aggiornamento della playlist). */
    val notice: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val repo = PlaylistRepository(prefs)

    private val _state = MutableStateFlow(
        UiState(
            channels = repo.cached(),
            favorites = prefs.favorites,
            playlistUrl = prefs.playlistUrl,
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val epgRepo = EpgRepository(app.filesDir)
    private var epgJob: Job? = null

    init {
        refresh()
        loadEpg(_state.value.channels)
        // Mentre l'app è aperta ricontrolla la playlist ogni 30 minuti, senza interrompere la visione.
        viewModelScope.launch {
            while (true) {
                delay(REFRESH_INTERVAL_MS)
                refresh(silent = true)
            }
        }
    }

    fun dismissNotice() = _state.update { it.copy(notice = null) }

    /** Guida programmi: usa quella salvata e la riscarica (in background) se vecchia o per altri canali. */
    private fun loadEpg(channels: List<Channel>) {
        if (channels.isEmpty()) return
        epgJob?.cancel()
        epgJob = viewModelScope.launch {
            val cached = epgRepo.cached()
            if (cached != null) _state.update { it.copy(epg = cached) }
            if (!epgRepo.isFresh(cached, channels)) {
                runCatching { epgRepo.refresh(channels) }
                    .onSuccess { epg -> _state.update { it.copy(epg = epg) } }
            }
        }
    }

    /** [silent]: aggiornamento in background, un errore di rete non viene segnalato. */
    fun refresh(silent: Boolean = false) {
        if (!silent) _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.refresh() }
                .onSuccess { ch ->
                    val old = _state.value.channels
                    val changed = Epg.channelsHash(ch) != Epg.channelsHash(old)
                    // Avviso solo se c'era già una lista da confrontare.
                    val message = if (old.isEmpty()) null else PlaylistDiff.compute(old, ch).message()
                    _state.update { it.copy(channels = ch, loading = false, notice = message ?: it.notice) }
                    if (changed) loadEpg(ch)
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(loading = false, error = if (silent) it.error else e.message ?: "Errore di rete")
                    }
                }
        }
    }

    fun setPlaylistUrl(url: String) {
        prefs.playlistUrl = url
        _state.update { it.copy(playlistUrl = prefs.playlistUrl) }
        refresh()
    }

    fun toggleFavorite(channel: Channel) {
        _state.update { it.copy(favorites = prefs.toggleFavorite(channel.url)) }
    }

    /** Indice dell'ultimo canale visto nella lista attuale, o -1. */
    fun lastChannelIndex(): Int {
        val url = prefs.lastChannelUrl ?: return -1
        return _state.value.channels.indexOfFirst { it.url == url }
    }

    fun rememberChannel(channel: Channel) {
        prefs.lastChannelUrl = channel.url
    }

    private companion object {
        const val REFRESH_INTERVAL_MS = 30L * 60_000
    }
}
