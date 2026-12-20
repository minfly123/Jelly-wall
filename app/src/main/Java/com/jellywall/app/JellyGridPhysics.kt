package com.jellywall.app

import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Stateful spring grid used by the foreground layer.
 *
 * Each vertex has its own position and velocity. The foreground alpha mask
 * controls which vertices can move; a radial impulse can be added for touch
 * ripples. This is a clean-room implementation inspired by the reference APK's
 * Grid / Ripple / PixelScene architecture.
 */
class JellyGridPhysics(
    val columns: Int = 32,
    val rows: Int = 48
) {
    private data class Ripple(
        val x: Float,
        val y: Float,
        val power: Float,
        var age: Float = 0f
    )

    private val count = (columns + 1) * (rows + 1)
    private val offsetX = FloatArray(count)
    private val offsetY = FloatArray(count)
    private val velocityX = FloatArray(count)
    private val velocityY = FloatArray(count)
    private val ripples = ArrayList<Ripple>()

    fun addRipple(x: Float, y: Float, power: Float = 1f) {
        if (ripples.size >= 5) ripples.removeAt(0)
        ripples.add(Ripple(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), power.coerceIn(0.1f, 1.5f)))
    }

    fun offsetX(index: Int): Float = offsetX[index]
    fun offsetY(index: Int): Float = offsetY[index]

    fun step(
        alpha: FloatArray,
        bitmapWidth: Int,
        bitmapHeight: Int,
        tiltX: Float,
        tiltY: Float,
        deltaSeconds: Float,
        viscosity: Float
    ) {
        val dt = deltaSeconds.coerceIn(0.008f, 0.04f)
        val visc = viscosity.coerceIn(0f, 1f)
        val stiffness = 34f + visc * 42f
        val damping = 5.5f + visc * 8.5f
        val dampingFactor = exp(-damping * dt)
        val tx = tiltX.coerceIn(-1f, 1f)
        val ty = tiltY.coerceIn(-1f, 1f)

        for (ripple in ripples) ripple.age += dt
        ripples.removeAll { it.age > 1.35f }

        for (gy in 0..rows) {
            val ny = gy.toFloat() / rows
            val py = (ny * (bitmapHeight - 1)).toInt().coerceIn(0, bitmapHeight - 1)
            for (gx in 0..columns) {
                val nx = gx.toFloat() / columns
                val px = (nx * (bitmapWidth - 1)).toInt().coerceIn(0, bitmapWidth - 1)
                val index = gy * (columns + 1) + gx
                val movable = alpha[py * bitmapWidth + px].coerceIn(0f, 1f)

                val cx = nx - 0.5f
                val cy = ny - 0.5f
                val depth = (0.58f + (1f - ny) * 0.24f +
                    (1f - sqrt(cx * cx + cy * cy).coerceIn(0f, 0.72f)) * 0.18f)
                val targetX = (tx * 0.038f + tx * cy * 0.018f) * depth * movable
                val targetY = (ty * 0.038f - ty * cx * 0.018f) * depth * movable

                var rippleForceX = 0f
                var rippleForceY = 0f
                for (ripple in ripples) {
                    val dx = nx - ripple.x
                    val dy = ny - ripple.y
                    val distance = sqrt(dx * dx + dy * dy)
                    val front = ripple.age * 0.92f
                    val ringDistance = distance - front
                    val ring = exp(-(ringDistance * ringDistance) / 0.0038f)
                    val fade = (1f - ripple.age / 1.35f).coerceIn(0f, 1f)
                    val force = ring * fade * ripple.power * movable * 0.85f
                    val safeDistance = distance.coerceAtLeast(0.001f)
                    rippleForceX += (dx / safeDistance) * force
                    rippleForceY += (dy / safeDistance) * force
                }

                velocityX[index] += ((targetX - offsetX[index]) * stiffness +
                    rippleForceX) * dt
                velocityY[index] += ((targetY - offsetY[index]) * stiffness +
                    rippleForceY) * dt
                velocityX[index] *= dampingFactor
                velocityY[index] *= dampingFactor
                offsetX[index] = (offsetX[index] + velocityX[index] * dt).coerceIn(-0.075f, 0.075f)
                offsetY[index] = (offsetY[index] + velocityY[index] * dt).coerceIn(-0.075f, 0.075f)
            }
        }
    }

    fun isActive(): Boolean {
        if (ripples.isNotEmpty()) return true
        for (i in 0 until count) {
            if (kotlin.math.abs(offsetX[i]) > 0.00035f ||
                kotlin.math.abs(offsetY[i]) > 0.00035f ||
                kotlin.math.abs(velocityX[i]) > 0.002f ||
                kotlin.math.abs(velocityY[i]) > 0.002f) return true
        }
        return false
    }

    fun reset() {
        offsetX.fill(0f)
        offsetY.fill(0f)
        velocityX.fill(0f)
        velocityY.fill(0f)
        ripples.clear()
    }
}
