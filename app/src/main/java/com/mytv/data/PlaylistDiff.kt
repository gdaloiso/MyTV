package com.mytv.data

/** Identità stabile di un canale tra due versioni della playlist (gli URL possono cambiare, es. token). */
val Channel.key: String get() = tvgId?.takeIf { it.isNotBlank() } ?: name

/** Differenza tra due versioni della playlist: canali comparsi e canali spariti. */
data class PlaylistDiff(val added: List<Channel>, val removed: List<Channel>) {
    val isEmpty get() = added.isEmpty() && removed.isEmpty()

    /** Testo per l'avviso a schermo, o null se non è cambiato nulla. */
    fun message(): String? {
        if (isEmpty) return null
        return buildList {
            add("Playlist aggiornata")
            if (added.isNotEmpty()) add("Nuovi: " + names(added))
            if (removed.isNotEmpty()) add("Rimossi: " + names(removed))
        }.joinToString("\n")
    }

    private fun names(list: List<Channel>, max: Int = 3): String {
        val shown = list.take(max).joinToString(", ") { it.name }
        return if (list.size > max) "$shown e altri ${list.size - max}" else shown
    }

    companion object {
        fun compute(old: List<Channel>, new: List<Channel>): PlaylistDiff {
            val oldKeys = old.map { it.key }.toSet()
            val newKeys = new.map { it.key }.toSet()
            return PlaylistDiff(
                added = new.filter { it.key !in oldKeys },
                removed = old.filter { it.key !in newKeys },
            )
        }
    }
}
