package com.mytv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class M3uParserTest {
    @Test
    fun parsesChannelNumbersAndIgnoresInvalidValues() {
        val channels = M3uParser.parse("""
            #EXTM3U
            #EXTINF:-1 tvg-chno="31"group-title="TV",Real Time
            https://example.com/a
            #EXTINF:-1 tvg-chno="34",Cine34
            https://example.com/b
            #EXTINF:-1 tvg-chno="invalid",Altro
            https://example.com/c
        """.trimIndent())
        assertEquals(31, channels[0].number)
        assertEquals(34, channels[1].number)
        assertNull(channels[2].number)
    }

    private val sample = """
        #EXTM3U
        #EXTINF:-1 tvg-id="a" tvg-logo="http://x/a.png" group-title="News",Canale A
        https://example.com/a.m3u8
        #EXTINF:-1,Canale B
        #EXTVLCOPT:http-user-agent=foo
        http://example.com/b.m3u8

        #EXTINF:-1 group-title="Sport",Senza URL
        #EXTINF:-1 group-title="Sport",Canale C, con virgola
        https://example.com/c.m3u8
    """.trimIndent()

    @Test
    fun parsesChannels() {
        val ch = M3uParser.parse(sample)
        assertEquals(3, ch.size)
        assertEquals("Canale A", ch[0].name)
        assertEquals("News", ch[0].group)
        assertEquals("http://x/a.png", ch[0].logo)
        assertEquals("https://example.com/a.m3u8", ch[0].url)
    }

    @Test
    fun usesDefaultsAndSkipsDirectives() {
        val ch = M3uParser.parse(sample)
        assertEquals("Canale B", ch[1].name)
        assertEquals("Altri", ch[1].group)
        assertNull(ch[1].logo)
        assertEquals("http://example.com/b.m3u8", ch[1].url)
    }

    @Test
    fun skipsEntryWithoutUrl() {
        val ch = M3uParser.parse(sample)
        assertEquals("Canale C, con virgola", ch[2].name)
        assertEquals("https://example.com/c.m3u8", ch[2].url)
        assertEquals("Sport", ch[2].group)
    }
}
