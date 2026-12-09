package com.planoobra3d.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Source-contract checks only; these do not exercise CameraX or a physical device.
 */
class CaptureRegressionTest {
    private val source by lazy {
        val relative = "src/main/java/com/planoobra3d/app/CaptureActivity.kt"
        val file = listOf(File(relative), File("app", relative)).first { it.isFile }
        file.readText()
    }

    @Test fun pauseStopsAutomaticCapture() {
        val pause = source.substringAfter("override fun onPause()").substringBefore("override fun onDestroy()")
        assertTrue(pause.contains("foreground = false"))
        assertTrue(pause.contains("stopAutomatic()"))
    }

    @Test fun automaticStopCancelsPendingCallback() {
        val stop = source.substringAfter("private fun stopAutomatic()").substringBefore("private fun updateButtons()")
        assertTrue(stop.contains("automatic = false"))
        assertTrue(stop.contains("handler.removeCallbacks(nextCapture)"))
    }

    @Test fun unavailableCameraDoesNotLeaveAutomaticModeRunning() {
        val guard = source.substringAfter("private fun takePhoto()").substringBefore("val pending =")
        assertTrue(guard.contains("if (automatic) stopAutomatic()"))
    }

    @Test fun jpegIsFinalizedBeforeCounting() {
        val callback = source.substringAfter("override fun onImageSaved").substringBefore("override fun onError")
        assertTrue(callback.contains("pending.renameTo(destination)"))
        assertTrue(callback.indexOf("pending.renameTo(destination)") < callback.indexOf("savedCount++"))
    }
}
