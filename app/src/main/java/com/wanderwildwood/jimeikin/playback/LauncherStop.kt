package com.wanderwildwood.jimeikin.playback

/**
 * Whether a Stop sent to the player by another app is let through.
 *
 * Mudita's Kalm launcher, when it holds notification access, sends Stop to whatever is
 * playing as Home is pressed right after playback was started or toggled inside an app
 * (issue #12): the music ended as the user left it. While the player means to play, a Stop
 * from that launcher is refused. Everything else is let through as before: pause and play
 * from it, any command from every other app (the system's own controls, Bluetooth, a car, a
 * watch, this app's screen and notification), and a Stop key, which arrives as a media button.
 *
 * Android 9 and later name the app behind each command, so the launcher is known by its
 * package; nothing here guesses by timing.
 */
object LauncherStop {
    /**
     * Mudita's Kalm launcher. Its other launcher, the standard one, did not stop playback in
     * the report and is not listed.
     */
    val launcherPackages: Set<String> = setOf("com.mudita.launcher2")

    /** How long after a Stop key is seen a Stop from anyone still counts as that key. */
    const val KEY_WINDOW_MS = 1_000L

    /**
     * True when the command is to be refused: a Stop, from the launcher, while playing, and
     * not the result of a Stop key pressed a moment ago.
     */
    fun refuse(
        isStop: Boolean,
        controllerPackage: String?,
        playWhenReady: Boolean,
        nowMs: Long = 0L,
        lastStopKeyMs: Long = Long.MIN_VALUE,
    ): Boolean {
        if (!isStop || !playWhenReady) return false
        if (controllerPackage !in launcherPackages) return false
        val fromKey = lastStopKeyMs != Long.MIN_VALUE && nowMs - lastStopKeyMs in 0..KEY_WINDOW_MS
        return !fromKey
    }
}
