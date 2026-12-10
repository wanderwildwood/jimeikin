package com.wanderwildwood.jimeikin

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.URLDecoder

/** #18: a playlist read from an .m3u in a subfolder crashed the app when opened. */
class PlaylistRouteTest {

    private val prefix = Screen.PlaylistDetails.route + "/"

    @Test
    fun anM3uInASubfolderStaysOneRouteSegment() {
        val id = "M3U:Christmas Music/Christmas Music.m3u8"
        val route = playlistDetailsRoute(id)
        // "playlistDetails/{playlistId}" matches exactly one segment after the prefix
        assertEquals(1, route.count { it == '/' })
        assertEquals(id, URLDecoder.decode(route.removePrefix(prefix), "UTF-8"))
    }

    @Test
    fun namesWithSpacesAmpersandsAndBracketsComeBackWhole() {
        for (id in listOf("M3U:The Holly & the Ivy (Arr.).m3u", "M3U:a+b #1?.m3u8", "local-42", "M3U:Ünïcode/ノエル.m3u8")) {
            val route = playlistDetailsRoute(id)
            assertEquals(1, route.count { it == '/' })
            assertEquals(id, URLDecoder.decode(route.removePrefix(prefix), "UTF-8"))
        }
    }

    @Test
    fun spacesAreEncodedAsPercent20NotPlus() {
        assertEquals(prefix + "a%20b", playlistDetailsRoute("a b"))
    }
}
