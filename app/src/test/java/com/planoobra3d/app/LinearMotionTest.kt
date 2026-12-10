package com.planoobra3d.app

import org.junit.Assert.*
import org.junit.Test

class LinearMotionTest {
    @Test fun stationaryAndNoiseIgnored() {
        assertFalse(CaptureMotion.linearMotion(floatArrayOf(0f, 0f, 0f)))
        assertFalse(CaptureMotion.linearMotion(floatArrayOf(.2f, .2f, .2f)))
    }
    @Test fun motionAcrossAxesDetected() {
        assertTrue(CaptureMotion.linearMotion(floatArrayOf(0f, -1f, 0f)))
        assertTrue(CaptureMotion.linearMotion(floatArrayOf(.6f, .6f, 0f)))
    }
    @Test fun invalidSamplesIgnored() {
        assertFalse(CaptureMotion.linearMotion(floatArrayOf(1f)))
        assertFalse(CaptureMotion.linearMotion(floatArrayOf(Float.NaN, 1f, 0f)))
    }
}
