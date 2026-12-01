package com.wanderwildwood.jimeikin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The login's worked-out parts, against the Subsonic API's own example and by hand. */
class SubsonicTokenTest {

    @Test
    fun `token matches the example in the Subsonic API docs`() {
        // subsonic.org/pages/api.jsp: password "sesame", salt "c19b2d".
        assertEquals("26719a1196d2a940705a59634eb18eab", SubsonicToken.token("sesame", "c19b2d"))
    }

    @Test
    fun `hex is two lowercase digits a byte, high bytes included`() {
        assertEquals("", SubsonicToken.hex(ByteArray(0)))
        assertEquals("00017f80ff", SubsonicToken.hex(byteArrayOf(0, 1, 127, -128, -1)))
        // The same as the String.format it replaced, for every byte there is.
        val every = ByteArray(256) { it.toByte() }
        assertEquals(every.joinToString("") { "%02x".format(it) }, SubsonicToken.hex(every))
    }

    @Test
    fun `password form is the password in hex`() {
        assertEquals("enc:736573616d65", SubsonicToken.encodedPassword("sesame"))
    }

    @Test
    fun `password with letters outside ASCII is hashed as UTF-8`() {
        assertEquals("00b6610d26c1c6f0515185fa97be7f0c", SubsonicToken.token("pässwörd", "1a2b"))
    }

    @Test
    fun `salts are sixteen hex digits and differ`() {
        val salts = List(50) { SubsonicToken.newSalt() }
        salts.forEach { assertTrue(it, it.matches(Regex("[0-9a-f]{16}"))) }
        assertEquals(salts.size, salts.toSet().size)
    }
}
