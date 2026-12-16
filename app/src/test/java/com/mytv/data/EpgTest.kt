package com.mytv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.kxml2.io.KXmlParser

class EpgTest {
    private val xml = """
        <tv>
          <channel id="Rai1.it"><display-name>IT - Rai 1 HD</display-name></channel>
          <channel id="Mediaset20.it"><display-name>IT - 20 Mediaset</display-name></channel>
          <channel id="Altro.it"><display-name>IT - Altro</display-name></channel>
          <programme start="20261215120000 +0000" stop="20261215130000 +0000" channel="Rai1.it">
            <title lang="it">Telegiornale</title><desc lang="it">Notizie</desc>
          </programme>
          <programme start="20261215130000 +0000" stop="20261215140000 +0100" channel="Rai1.it">
            <title>Film</title>
          </programme>
          <programme start="20261215120000 +0000" stop="20261215130000 +0000" channel="Mediaset20.it">
            <title>Serie</title>
          </programme>
          <programme start="20261215120000 +0000" stop="20261215130000 +0000" channel="Altro.it">
            <title>Non richiesto</title>
          </programme>
        </tv>
    """.trimIndent()

    private val channels = listOf(
        Channel("Rai 1", "http://x/1", null, "Rai", tvgId = "Rai1.it"),
        Channel("20 Mediaset", "http://x/2", null, "Mediaset", tvgId = "20Mediaset.it"), // id diverso: va per nome
        Channel("Senza guida", "http://x/3", null, "Altri"),
    )
    private val now = XmltvParser.parseTime("20261215120000 +0000")!!

    private fun parse() = XmltvParser.parse(KXmlParser(), xml.byteInputStream(), channels, now)

    @Test
    fun parsesTime() {
        assertEquals(1797336000000L, XmltvParser.parseTime("20261215120000 +0000"))
        assertEquals(1797336000000L - 3600_000, XmltvParser.parseTime("20261215120000 +0100"))
        assertNull(XmltvParser.parseTime("boh"))
    }

    @Test
    fun matchesByIdThenName() {
        val epg = parse()
        assertEquals("Telegiornale", epg.nowAndNext(channels[0], now + 60_000).first?.title)
        assertEquals("Serie", epg.nowAndNext(channels[1], now + 60_000).first?.title)
        assertNull(epg.idFor(channels[2]))
    }

    @Test
    fun nowAndNextAndFilter() {
        val epg = parse()
        val (cur, next) = epg.nowAndNext(channels[0], now + 60_000)
        assertEquals("Notizie", cur?.desc)
        assertEquals("Film", next?.title)
        assertEquals(2, epg.programmesFor(channels[0]).size)
        // canale non presente nella playlist: scartato
        assertEquals(0, epg.programmesFor(Channel("Altro", "u", null, "x", tvgId = "Altro.it")).size)
    }

    @Test
    fun serializeRoundTrip() {
        val epg = parse()
        val back = Epg.deserialize(epg.serialize())
        assertNotNull(back)
        assertEquals("Telegiornale", back!!.nowAndNext(channels[0], now + 60_000).first?.title)
        assertEquals(Epg.channelsHash(channels), back.channelsHash)
    }
}
