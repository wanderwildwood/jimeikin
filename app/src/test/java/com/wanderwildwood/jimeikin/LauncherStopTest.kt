package com.wanderwildwood.jimeikin

import com.wanderwildwood.jimeikin.playback.LauncherStop
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherStopTest {

    private val kalm = "com.mudita.launcher2"

    @Test
    fun `a Stop from the launcher while playing is refused`() {
        assertTrue(LauncherStop.refuse(isStop = true, controllerPackage = kalm, playWhenReady = true))
    }

    @Test
    fun `a Stop from the launcher while paused goes through`() {
        assertFalse(LauncherStop.refuse(isStop = true, controllerPackage = kalm, playWhenReady = false))
    }

    @Test
    fun `other commands from the launcher go through`() {
        assertFalse(LauncherStop.refuse(isStop = false, controllerPackage = kalm, playWhenReady = true))
    }

    @Test
    fun `a Stop from any other app goes through`() {
        for (pkg in listOf(
            "com.android.systemui",
            "com.wanderwildwood.jimeikin",
            "com.google.android.projection.gearhead",
            "android.media.session.MediaController",
            "org.example.watch",
            null,
        )) {
            assertFalse(pkg.toString(), LauncherStop.refuse(isStop = true, controllerPackage = pkg, playWhenReady = true))
        }
    }

    @Test
    fun `a Stop key just pressed still stops, even through the launcher`() {
        assertFalse(
            LauncherStop.refuse(
                isStop = true, controllerPackage = kalm, playWhenReady = true,
                nowMs = 50_400L, lastStopKeyMs = 50_000L,
            ),
        )
    }

    @Test
    fun `a Stop key long past does not open the door`() {
        assertTrue(
            LauncherStop.refuse(
                isStop = true, controllerPackage = kalm, playWhenReady = true,
                nowMs = 50_000L + LauncherStop.KEY_WINDOW_MS + 1, lastStopKeyMs = 50_000L,
            ),
        )
    }
}
