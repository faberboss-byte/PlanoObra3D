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

    @Test fun unavailableCameraPausesWithoutCancellingScan() {
        val guard = source.substringAfter("private fun takePhoto()").substringBefore("val pending =")
        assertTrue(guard.contains("(!streaming && !automatic) || cameraError || saving"))
        assertTrue(guard.contains("return"))
        assertTrue(!guard.contains("stopAutomatic()"))
    }

    @Test fun fallbackKeepsPollingDuringPreviewInterruption() {
        val arm = source.substringAfter("private fun armFallback()").substringBefore("private val cameraCallbackExecutor")
        assertTrue(arm.contains("automatic && foreground && !saving"))
        // Repeated camera state notifications must not postpone an already armed tick.
        assertTrue(arm.contains("!fallbackArmed && automatic && foreground && !saving"))
        assertTrue(!arm.contains("handler.removeCallbacks(nextCapture)"))
        assertTrue(arm.indexOf("fallbackArmed = true") in 0 until arm.indexOf("handler.postDelayed(nextCapture, FALLBACK_INTERVAL_MS)"))
        val preview = source.substringAfter("previewView.previewStreamState.observe(this)").substringBefore("if (checkSelfPermission")
        assertTrue(preview.contains("armFallback()"))
        assertTrue(!preview.contains("handler.removeCallbacks(nextCapture)"))
        val tick = source.substringAfter("private val nextCapture = Runnable").substringBefore("private fun armFallback()")
        assertTrue(tick.contains("if (!cameraError && imageCapture != null)"))
        assertTrue(tick.contains("fallbackArmed = false"))
        assertTrue(tick.contains("takePhoto()"))
        assertTrue(tick.contains("else if (++consecutiveCaptureErrors % 3 == 0)"))
        assertTrue(!tick.contains("stopAutomatic()"))
        assertTrue(tick.contains("recoverCamera()"))
        val timeout = source.substringAfter("val timeout = Runnable").substringBefore("captureTimeout = timeout")
        assertTrue(timeout.indexOf("openCamera()") >= 0)
        assertTrue(timeout.indexOf("armFallback()") > timeout.indexOf("openCamera()"))
        assertTrue(tick.contains("if (!saving) armFallback()"))
        val camera = source.substringAfter("camera.cameraInfo.cameraState.observe(this)").substringBefore("private fun takePhoto()")
        assertTrue(camera.contains("armFallback()"))
        assertTrue(camera.contains("if (imageCapture !== capture) return@observe"))
        assertTrue(!camera.contains("handler.removeCallbacks(nextCapture)"))
    }

    @Test fun transientCameraErrorsRecoverPeriodicallyButFileErrorsStop() {
        val callback = source.substringAfter("override fun onError").substringBefore("private fun showCount()")
        assertTrue(callback.contains("automatic && foreground && !isFinishing && !isDestroyed"))
        assertTrue(callback.contains("exception.imageCaptureError != ImageCapture.ERROR_FILE_IO"))
        assertTrue(callback.contains("++consecutiveCaptureErrors % 3 == 0"))
        assertTrue(source.substringAfter("override fun onImageSaved").substringBefore("override fun onError").contains("consecutiveCaptureErrors = 0"))
        assertTrue(callback.contains("saving = false"))
        assertTrue(callback.contains("recoverCamera()"))
        assertTrue(callback.contains("armFallback()"))
        assertTrue(callback.contains("reportSaveFailure(exception)"))
        val failure = source.substringAfter("private fun reportSaveFailure").substringBefore("private fun stopAutomatic()")
        assertTrue(failure.contains("stopAutomatic()"))
    }

    @Test fun jpegIsFinalizedBeforeCounting() {
        val callback = source.substringAfter("override fun onImageSaved").substringBefore("override fun onError")
        assertTrue(callback.contains("pending.renameTo(destination)"))
        assertTrue(callback.indexOf("pending.renameTo(destination)") < callback.indexOf("savedCount++"))
    }
}
