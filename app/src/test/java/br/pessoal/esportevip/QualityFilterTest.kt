package br.pessoal.esportevip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityFilterTest {
    @Test
    fun hlsKeepsOnlyHighestBandwidth() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=764000,AVERAGE-BANDWIDTH=9999999,RESOLUTION=640x360
            low.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4127000,RESOLUTION=1920x1080
            high.m3u8
            #EXT-X-I-FRAME-STREAM-INF:BANDWIDTH=1,URI="i.m3u8"
        """.trimIndent()
        val out = QualityFilter.bestHls(master, "https://a.com/live/playlist.m3u8")!!
        assertEquals("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=4127000,RESOLUTION=1920x1080\nhttps://a.com/live/high.m3u8\n", out)
    }

    @Test
    fun hlsMediaPlaylistIsLeftAlone() {
        assertNull(QualityFilter.bestHls("#EXTM3U\n#EXTINF:6,\nseg1.ts\n", "https://a.com/x.m3u8"))
    }

    @Test
    fun dashKeepsBestVideoAndAllAudio() {
        val mpd = """<MPD><AdaptationSet mimeType="video/mp4"><Representation id="a" bandwidth="1"/><Representation id="b" bandwidth="9"/></AdaptationSet>
            <AdaptationSet mimeType="audio/mp4"><Representation id="c" bandwidth="1"/><Representation id="d" bandwidth="2"/></AdaptationSet></MPD>"""
        val out = QualityFilter.bestDash(mpd)!!
        assertFalse(out.contains("id=\"a\""))
        assertTrue(out.contains("id=\"b\"") && out.contains("id=\"c\"") && out.contains("id=\"d\""))
    }
}
