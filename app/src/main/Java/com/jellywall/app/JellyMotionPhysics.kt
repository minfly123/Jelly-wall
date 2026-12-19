package com.jellywall.app

import kotlin.math.exp

/**
 * Impulse-driven damped spring. Sensor acceleration creates an impulse;
 * spring force returns the deformation to zero when the device is still.
 */
class JellyMotionPhysics {
    var x = 0f
        private set
    var y = 0f
        private set
    private var vx = 0f
    private var vy = 0f

    fun reset() {
        x = 0f; y = 0f; vx = 0f; vy = 0f
    }

    fun update(ax: Float, ay: Float, dtSeconds: Float, intensity: Float, invertY: Boolean = true) {
        val dt = dtSeconds.coerceIn(0.004f, 0.04f)
        val power = intensity.coerceIn(0f, 1f)
        // Android reports acceleration in device axes. Canvas Y grows downward.
        val targetY = if (invertY) -ay else ay
        val deadX = if (kotlin.math.abs(ax) < 0.22f) 0f else ax
        val deadY = if (kotlin.math.abs(targetY) < 0.22f) 0f else targetY

        // A short acceleration impulse drives the body. It is not accumulated
        // as a permanent position offset.
        val drive = 7.0f * power
        vx += deadX * drive * dt
        vy += deadY * drive * dt

        // Damped spring: stronger intensity increases travel, not idle motion.
        val stiffness = 48f
        val damping = 9.5f
        vx += -x * stiffness * dt
        vy += -y * stiffness * dt
        val decay = exp(-damping * dt)
        vx *= decay
        vy *= decay
        x = (x + vx * dt).coerceIn(-0.42f, 0.42f)
        y = (y + vy * dt).coerceIn(-0.42f, 0.42f)

        if (kotlin.math.abs(x) < 0.0007f && kotlin.math.abs(y) < 0.0007f &&
            kotlin.math.abs(vx) < 0.008f && kotlin.math.abs(vy) < 0.008f) reset()
    }

    fun isActive(): Boolean =
        kotlin.math.abs(x) > 0.0007f || kotlin.math.abs(y) > 0.0007f ||
        kotlin.math.abs(vx) > 0.008f || kotlin.math.abs(vy) > 0.008f
}