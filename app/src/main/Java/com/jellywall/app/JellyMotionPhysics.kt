package com.jellywall.app

import kotlin.math.abs
import kotlin.math.exp

/**
 * Orientation-driven damped spring.
 *
 * The sensor supplies a normalized device tilt (-1..1), not raw linear
 * acceleration. This makes the wallpaper respond while the phone is held
 * at an angle, then elastically catch up instead of only reacting to shakes.
 */
class JellyMotionPhysics {
    var x = 0f
        private set
    var y = 0f
        private set
    private var vx = 0f
    private var vy = 0f
    private var targetX = 0f
    private var targetY = 0f

    fun reset() {
        x = 0f
        y = 0f
        vx = 0f
        vy = 0f
        targetX = 0f
        targetY = 0f
    }

    fun update(
        tiltX: Float,
        tiltY: Float,
        dtSeconds: Float,
        intensity: Float,
        invertY: Boolean = false
    ) {
        val dt = dtSeconds.coerceIn(0.004f, 0.04f)
        val power = intensity.coerceIn(0f, 1f)
        val inputX = if (abs(tiltX) < 0.025f) 0f else tiltX.coerceIn(-1f, 1f)
        val inputY = if (abs(tiltY) < 0.025f) 0f else tiltY.coerceIn(-1f, 1f)
        val targetX = inputX * 0.34f * power
        val rawY = if (invertY) -inputY else inputY
        targetY = rawY * 0.34f * power
        this.targetX = targetX

        // A slightly underdamped spring gives the foreground its soft,
        // delayed follow-through without producing continuous idle wobble.
        val stiffness = 68f
        val damping = 10.5f
        vx += (targetX - x) * stiffness * dt
        vy += (targetY - y) * stiffness * dt
        val decay = exp(-damping * dt)
        vx *= decay
        vy *= decay

        x = (x + vx * dt).coerceIn(-0.42f, 0.42f)
        y = (y + vy * dt).coerceIn(-0.42f, 0.42f)

        if (abs(x - targetX) < 0.0008f && abs(y - targetY) < 0.0008f &&
            abs(vx) < 0.006f && abs(vy) < 0.006f) {
            x = targetX
            y = targetY
            vx = 0f
            vy = 0f
        }
    }

    fun isActive(): Boolean =
        abs(vx) > 0.006f || abs(vy) > 0.006f ||
            abs(x - targetX) > 0.0008f || abs(y - targetY) > 0.0008f
}
