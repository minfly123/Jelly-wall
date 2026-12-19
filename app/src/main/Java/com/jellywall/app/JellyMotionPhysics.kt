package com.jellywall.app

import kotlin.math.abs
import kotlin.math.exp

/**
 * Spring-following orientation model.
 * Unlike an acceleration impulse, a steady device tilt remains a stable target,
 * so slow tilting is visible and the foreground settles naturally.
 */
class JellyMotionPhysics {
    var x = 0f
        private set
    var y = 0f
        private set

    private var velocityX = 0f
    private var velocityY = 0f
    private var targetX = 0f
    private var targetY = 0f

    fun reset() {
        x = 0f
        y = 0f
        velocityX = 0f
        velocityY = 0f
        targetX = 0f
        targetY = 0f
    }

    fun updateTarget(inputX: Float, inputY: Float, dtSeconds: Float, intensity: Float) {
        val power = intensity.coerceIn(0f, 1f)
        // The tracker normalizes tilt to [-1, 1]. Keep a generous travel range
        // while leaving enough margin for the elastic mesh near the image edge.
        targetX = inputX.coerceIn(-1f, 1f) * power * 0.78f
        targetY = inputY.coerceIn(-1f, 1f) * power * 0.78f

        val dt = dtSeconds.coerceIn(0.008f, 0.05f)
        val stiffness = 38f
        val damping = 10.5f
        velocityX += (targetX - x) * stiffness * dt
        velocityY += (targetY - y) * stiffness * dt
        val decay = exp(-damping * dt)
        velocityX *= decay
        velocityY *= decay
        x = (x + velocityX * dt).coerceIn(-1f, 1f)
        y = (y + velocityY * dt).coerceIn(-1f, 1f)

        settleIfQuiet()
    }

    private fun settleIfQuiet() {
        if (abs(targetX - x) < 0.0015f && abs(targetY - y) < 0.0015f &&
            abs(velocityX) < 0.008f && abs(velocityY) < 0.008f) {
            x = targetX
            y = targetY
            velocityX = 0f
            velocityY = 0f
        }
    }

    fun isActive(): Boolean =
        abs(targetX - x) > 0.0015f || abs(targetY - y) > 0.0015f ||
            abs(velocityX) > 0.008f || abs(velocityY) > 0.008f
}
