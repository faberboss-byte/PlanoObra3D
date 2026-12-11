package com.planoobra3d.app

internal object CaptureMotion {
    // Motion cue only: acceleration is not a reliable distance estimate.
    fun linearMotion(values: FloatArray): Boolean = values.size >= 3 &&
        (0..2).all { values[it].isFinite() } &&
        (0..2).sumOf { values[it].toDouble() * values[it] } >= 0.64

    fun poseChanged(a: FloatArray, b: FloatArray, threshold: Double = 0.9914448614): Boolean {
        if (a.size != 4 || b.size != 4 || a.any { !it.isFinite() } || b.any { !it.isFinite() }) return false
        val aa = a.sumOf { it.toDouble() * it }
        val bb = b.sumOf { it.toDouble() * it }
        if (aa < 1e-12 || bb < 1e-12) return false
        val dot = kotlin.math.abs(a.indices.sumOf { a[it].toDouble() * b[it] }) / kotlin.math.sqrt(aa * bb)
        return dot < threshold
    }
}
