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
}
