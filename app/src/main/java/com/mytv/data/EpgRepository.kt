package com.mytv.data

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

class EpgRepository(dir: File) {
    private val file = File(dir, "epg.cache")
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** Guida salvata sulla TV, se presente. */
    suspend fun cached(): Epg? = withContext(Dispatchers.IO) {
        runCatching { Epg.deserialize(file.readText()) }.getOrNull()
    }

    /** True se la guida è recente e riferita agli stessi canali della playlist. */
    fun isFresh(epg: Epg?, channels: List<Channel>): Boolean =
        epg != null && !epg.isEmpty &&
            System.currentTimeMillis() - epg.loadedAt < MAX_AGE_MS &&
            epg.channelsHash == Epg.channelsHash(channels)

    suspend fun refresh(channels: List<Channel>): Epg = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(EPG_URL).header("User-Agent", "MyTV/1.0").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Errore HTTP ${resp.code}")
            val body = BufferedInputStream(resp.body!!.byteStream())
            body.mark(2)
            val b0 = body.read()
            val b1 = body.read()
            body.reset()
            val stream = if (b0 == 0x1f && b1 == 0x8b) GZIPInputStream(body, 32 * 1024) else body
            val epg = XmltvParser.parse(Xml.newPullParser(), stream, channels, System.currentTimeMillis())
            if (!epg.isEmpty) runCatching { file.writeText(epg.serialize()) }
            epg
        }
    }

    companion object {
        const val EPG_URL = "https://iptv-epg.org/files/epg-it.xml.gz"
        private const val MAX_AGE_MS = 12L * 3600_000
    }
}
