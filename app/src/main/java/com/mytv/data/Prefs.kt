package com.mytv.data

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("mytv", Context.MODE_PRIVATE)

    var playlistUrl: String
        get() = sp.getString("playlist_url", DEFAULT_URL) ?: DEFAULT_URL
        set(v) = sp.edit().putString("playlist_url", v.trim()).apply()

    var lastChannelUrl: String?
        get() = sp.getString("last_channel", null)
        set(v) = sp.edit().putString("last_channel", v).apply()

    var favorites: Set<String>
        get() = sp.getStringSet("favorites", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("favorites", v).apply()

    fun toggleFavorite(url: String): Set<String> {
        val cur = favorites
        val next = if (url in cur) cur - url else cur + url
        favorites = next
        return next
    }

    /** Cache locale dell'ultima playlist scaricata (per avvio rapido/offline). */
    var cachedPlaylist: String?
        get() = sp.getString("cache", null)
        set(v) = sp.edit().putString("cache", v).apply()

    companion object {
        const val DEFAULT_URL = "https://raw.githubusercontent.com/maginetweb-arch/TVITALIA/refs/heads/main/iptvit.m3u"
    }
}
