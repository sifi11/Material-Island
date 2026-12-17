package dev.sifi11.materialisland.service

import kotlin.math.roundToInt

/**
 * Protects OLED screens from burn-in while the island stays in one place for hours: its window drifts
 * around its true position, so its edges and symbols don't always sit on the same pixels.
 *
 * Each [step] moves it by one physical pixel in one direction, which is too little to see. The path
 * sweeps row by row over every offset within [RadiusDp], then goes back the way it came, so it never jumps.
 */
internal class PixelShift(density: Float) {
    private val radius = (RadiusDp * density).roundToInt().coerceAtLeast(1)
    private val side = radius * 2 + 1
    private val last = side * side - 1
    private var index = last / 2 // the middle of the path is the middle of the square: no offset
    private var direction = 1

    /** Current offset from the island's true position, in pixels. */
    val x: Int get() = (index % side).let { if (index / side % 2 == 0) it else side - 1 - it } - radius
    val y: Int get() = index / side - radius

    fun step() {
        if (index + direction !in 0..last) direction = -direction
        index += direction
    }

    /** Back to the true position. */
    fun reset() {
        index = last / 2
    }

    companion object {
        /** Well inside the 5dp or so of black around the camera, so the capsule always covers it. */
        private const val RadiusDp = 1.5f
        const val StepMs = 60_000L
    }
}
