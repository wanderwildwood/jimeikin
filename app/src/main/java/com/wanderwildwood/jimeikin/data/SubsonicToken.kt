package com.wanderwildwood.jimeikin.data

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * The worked-out parts of a Subsonic login: the salt, the token made from it, and the
 * password in the hex form a server that refuses tokens asks for.
 *
 * Kept cheap on purpose. These used to make a new SecureRandom for every salt and run every
 * byte through String.format, once per song when the library was read; over a library of a
 * thousand albums that held the screen still for half a minute.
 */
internal object SubsonicToken {

    // One for the whole app: SecureRandom is safe to share between threads, and making one
    // is the slow part.
    private val random = SecureRandom()

    private val DIGITS = "0123456789abcdef".toCharArray()

    /** [bytes] as lowercase hex, two digits each. */
    fun hex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xff
            out[i * 2] = DIGITS[v ushr 4]
            out[i * 2 + 1] = DIGITS[v and 0x0f]
        }
        return String(out)
    }

    /** A fresh salt: eight random bytes as sixteen hex digits. */
    fun newSalt(): String {
        val bytes = ByteArray(8)
        random.nextBytes(bytes)
        return hex(bytes)
    }

    /** Subsonic's token: `md5(password + salt)` as hex. */
    fun token(password: String, salt: String): String =
        hex(MessageDigest.getInstance("MD5").digest((password + salt).toByteArray(Charsets.UTF_8)))

    /** The password itself, for a server that will not take tokens. */
    fun encodedPassword(password: String): String = "enc:" + hex(password.toByteArray(Charsets.UTF_8))
}
