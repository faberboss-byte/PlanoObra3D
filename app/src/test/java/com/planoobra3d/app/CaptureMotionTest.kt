package com.planoobra3d.app

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class CaptureMotionTest {
    private val identity = floatArrayOf(1f, 0f, 0f, 0f)
    private fun rotation(degrees: Double): FloatArray {
        val half = Math.toRadians(degrees) / 2
        return floatArrayOf(cos(half).toFloat(), sin(half).toFloat(), 0f, 0f)
    }
    @Test fun stationaryAndSmallRotationDoNotTrigger() {
        assertFalse(CaptureMotion.poseChanged(identity, identity))
        assertFalse(CaptureMotion.poseChanged(identity, rotation(10.0)))
    }
    @Test fun largeRotationTriggers() {
        assertTrue(CaptureMotion.poseChanged(identity, rotation(20.0)))
    }
    @Test fun quaternionSignAndScaleDoNotTrigger() {
        assertFalse(CaptureMotion.poseChanged(identity, floatArrayOf(-2f, 0f, 0f, 0f)))
    }
    @Test fun invalidSamplesDoNotTrigger() {
        assertFalse(CaptureMotion.poseChanged(identity, FloatArray(4)))
        assertFalse(CaptureMotion.poseChanged(identity, floatArrayOf(Float.NaN, 0f, 0f, 0f)))
    }
    @Test fun angularSettlingThresholdRejectsSmallJitter() {
        assertFalse(CaptureMotion.poseChanged(identity, rotation(1.0), 0.9998476952))
        assertTrue(CaptureMotion.poseChanged(identity, rotation(3.0), 0.9998476952))
    }
    @Test fun linearMotionRejectsNoiseAndInvalidSamples() {
        assertFalse(CaptureMotion.linearMotion(floatArrayOf(0.1f, 0.2f, 0.1f)))
        assertFalse(CaptureMotion.linearMotion(floatArrayOf(Float.NaN, 0f, 0f)))
        assertFalse(CaptureMotion.linearMotion(floatArrayOf(1f, 0f)))
        assertTrue(CaptureMotion.linearMotion(floatArrayOf(0.6f, 0.6f, 0f)))
    }
}
