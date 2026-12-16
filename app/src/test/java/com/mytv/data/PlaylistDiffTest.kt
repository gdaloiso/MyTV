package com.mytv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistDiffTest {
    private fun ch(name: String, id: String? = null, url: String = "http://x/$name") =
        Channel(name, url, null, "g", tvgId = id)

    @Test
    fun noChangeWhenOnlyUrlsChange() {
        val old = listOf(ch("Rai 1", "Rai1.it", "http://a"), ch("Rai 2", "Rai2.it", "http://b"))
        val new = listOf(ch("Rai 1", "Rai1.it", "http://token2"), ch("Rai 2", "Rai2.it", "http://b2"))
        val diff = PlaylistDiff.compute(old, new)
        assertTrue(diff.isEmpty)
        assertNull(diff.message())
    }

    @Test
    fun detectsAddedAndRemoved() {
        val old = listOf(ch("A"), ch("B"), ch("C"))
        val new = listOf(ch("B"), ch("C"), ch("D"), ch("E"))
        val diff = PlaylistDiff.compute(old, new)
        assertEquals(listOf("D", "E"), diff.added.map { it.name })
        assertEquals(listOf("A"), diff.removed.map { it.name })
        assertEquals("Playlist aggiornata\nNuovi: D, E\nRimossi: A", diff.message())
    }

    @Test
    fun truncatesLongLists() {
        val diff = PlaylistDiff.compute(emptyList(), (1..5).map { ch("C$it") })
        assertEquals("Playlist aggiornata\nNuovi: C1, C2, C3 e altri 2", diff.message())
    }

    @Test
    fun keyPrefersTvgId() {
        assertEquals("Rai1.it", ch("Rai 1", "Rai1.it").key)
        assertEquals("Rai 1", ch("Rai 1").key)
    }
}
