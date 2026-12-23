package com.mytv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class PlaylistRepository(private val prefs: Prefs) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** Canali dalla cache locale (vuota se non ancora scaricata). */
    fun cached(): List<Channel> =
        prefs.cachedPlaylist?.let { tvOnly(M3uParser.parse(it)) } ?: emptyList()

    /** Solo canali TV: scarta il gruppo "Radio". */
    private fun tvOnly(list: List<Channel>) = list
        .filterNot { it.group.equals("Radio", ignoreCase = true) }
        .sortedBy { it.number ?: Int.MAX_VALUE }

    /** Scarica e interpreta la playlist; salva in cache solo se contiene canali. */
    suspend fun refresh(): List<Channel> = withContext(Dispatchers.IO) {
        val url = prefs.playlistUrl
        require(url.startsWith("http://") || url.startsWith("https://")) { "URL non valido" }
        val req = Request.Builder().url(url).header("User-Agent", "MyTV/1.0").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Errore HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            val channels = tvOnly(M3uParser.parse(body))
            if (channels.isEmpty()) error("Nessun canale trovato nella playlist")
            prefs.cachedPlaylist = body
            channels
        }
    }
}
