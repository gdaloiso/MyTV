package com.mytv.data

import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.util.Calendar
import java.util.TimeZone

data class Programme(
    val start: Long,
    val stop: Long,
    val title: String,
    val desc: String? = null,
)

/** Chiave di confronto tra id/nomi della playlist e della guida: "IT - Rai 1 HD" e "Rai1.it" -> "rai1". */
fun normKey(s: String): String {
    var t = s.lowercase()
    t = Regex("""\.(it|sd|hd)$""").replace(t, "")
    t = Regex("""\b(hd|sd|tv|it)\b""").replace(t, "")
    return t.filter { it in 'a'..'z' || it in '0'..'9' }
}

/**
 * Guida programmi già filtrata sui canali della playlist.
 * [programmes] è per id della guida, ordinati per inizio; [keyToId] collega la chiave normalizzata
 * di id/nome canale all'id della guida.
 */
class Epg(
    private val programmes: Map<String, List<Programme>>,
    private val keyToId: Map<String, String>,
    val loadedAt: Long = 0L,
    val channelsHash: Int = 0,
) {
    val isEmpty get() = programmes.isEmpty()

    fun idFor(ch: Channel): String? = resolveId(keyToId, ch)

    fun programmesFor(ch: Channel): List<Programme> = idFor(ch)?.let { programmes[it] } ?: emptyList()

    /** Programma in onda e successivo (se noti) per il canale all'istante [now]. */
    fun nowAndNext(ch: Channel, now: Long): Pair<Programme?, Programme?> {
        val list = programmesFor(ch)
        val current = list.firstOrNull { it.start <= now && now < it.stop }
        val next = if (current != null) list.firstOrNull { it.start >= current.stop }
        else list.firstOrNull { it.start > now }
        return current to next
    }

    fun serialize(): String = buildString {
        append("E\t").append(loadedAt).append('\t').append(channelsHash).append('\n')
        for ((k, id) in keyToId) append("K\t").append(k).append('\t').append(id).append('\n')
        for ((id, list) in programmes) for (p in list) {
            append("P\t").append(id).append('\t').append(p.start).append('\t').append(p.stop)
                .append('\t').append(clean(p.title)).append('\t').append(clean(p.desc.orEmpty())).append('\n')
        }
    }

    companion object {
        val EMPTY = Epg(emptyMap(), emptyMap())

        private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

        fun resolveId(keyToId: Map<String, String>, ch: Channel): String? =
            ch.tvgId?.takeIf { it.isNotBlank() }?.let { keyToId[normKey(it)] } ?: keyToId[normKey(ch.name)]

        fun channelsHash(channels: List<Channel>): Int =
            channels.map { "${it.tvgId}|${it.name}" }.hashCode()

        fun deserialize(text: String): Epg? {
            var loadedAt = 0L
            var hash = 0
            val keys = HashMap<String, String>()
            val progs = HashMap<String, MutableList<Programme>>()
            var header = false
            for (line in text.lineSequence()) {
                val f = line.split('\t')
                when (f[0]) {
                    "E" -> { loadedAt = f[1].toLong(); hash = f[2].toInt(); header = true }
                    "K" -> if (f.size >= 3) keys[f[1]] = f[2]
                    "P" -> if (f.size >= 5) progs.getOrPut(f[1]) { mutableListOf() }.add(
                        Programme(f[2].toLong(), f[3].toLong(), f[4], f.getOrNull(5)?.takeIf { it.isNotBlank() })
                    )
                }
            }
            if (!header) return null
            progs.values.forEach { l -> l.sortBy { it.start } }
            return Epg(progs, keys, loadedAt, hash)
        }
    }
}

object XmltvParser {
    /**
     * Legge un XMLTV in streaming tenendo solo i programmi dei canali presenti in [channels]
     * che finiscono dopo [now] e iniziano entro [horizonMs].
     */
    fun parse(
        p: XmlPullParser,
        input: InputStream,
        channels: List<Channel>,
        now: Long,
        horizonMs: Long = 36L * 3600_000,
    ): Epg {
        p.setInput(input, null)
        val idKeys = HashMap<String, String>()
        val nameKeys = HashMap<String, String>()
        var merged: Map<String, String>? = null
        var wanted = emptySet<String>()
        val progs = HashMap<String, MutableList<Programme>>()
        var curChan: String? = null

        var event = p.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (p.name) {
                    "channel" -> {
                        curChan = p.getAttributeValue(null, "id")
                        curChan?.let { idKeys[normKey(it)] = it }
                    }
                    "display-name" -> {
                        val id = curChan
                        val name = p.nextText()
                        if (id != null) nameKeys.putIfAbsent(normKey(name), id)
                    }
                    "programme" -> {
                        if (merged == null) {
                            merged = HashMap(nameKeys).also { it.putAll(idKeys) }
                            wanted = channels.mapNotNull { Epg.resolveId(merged!!, it) }.toSet()
                        }
                        val id = p.getAttributeValue(null, "channel")
                        val start = parseTime(p.getAttributeValue(null, "start"))
                        val stop = parseTime(p.getAttributeValue(null, "stop"))
                        var title: String? = null
                        var desc: String? = null
                        while (true) {
                            val e = p.next()
                            if (e == XmlPullParser.END_DOCUMENT) break
                            if (e == XmlPullParser.END_TAG && p.name == "programme") break
                            if (e == XmlPullParser.START_TAG) when (p.name) {
                                "title" -> if (title == null) title = p.nextText().trim()
                                "desc" -> if (desc == null) desc = p.nextText().trim()
                            }
                        }
                        if (id != null && id in wanted && start != null && stop != null && !title.isNullOrBlank() &&
                            stop > now && start < now + horizonMs
                        ) {
                            progs.getOrPut(id) { mutableListOf() }
                                .add(Programme(start, stop, title, desc?.take(240)?.takeIf { it.isNotBlank() }))
                        }
                    }
                }
            } else if (event == XmlPullParser.END_TAG && p.name == "channel") {
                curChan = null
            }
            event = p.next()
        }
        progs.values.forEach { l -> l.sortBy { it.start } }
        val keys = (merged ?: emptyMap()).filterValues { it in wanted }
        return Epg(progs, keys, now, Epg.channelsHash(channels))
    }

    /** "20261215001600 +0000" -> millisecondi UTC. */
    fun parseTime(s: String?): Long? {
        if (s == null || s.length < 14 || !s.substring(0, 14).all { it.isDigit() }) return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(
            s.substring(0, 4).toInt(), s.substring(4, 6).toInt() - 1, s.substring(6, 8).toInt(),
            s.substring(8, 10).toInt(), s.substring(10, 12).toInt(), s.substring(12, 14).toInt(),
        )
        var t = cal.timeInMillis
        val off = s.substring(14).trim()
        if (off.length >= 5 && (off[0] == '+' || off[0] == '-')) {
            val minutes = off.substring(1, 3).toInt() * 60 + off.substring(3, 5).toInt()
            t -= (if (off[0] == '-') -1 else 1) * minutes * 60_000L
        }
        return t
    }
}
