package com.jellywall.app

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorManager
import kotlin.math.atan2
import kotlin.math.PI

/**
 * Converts device orientation into a stable, neutral-relative tilt target.
 * Rotation vector is preferred; accelerometer gravity is the compatibility fallback.
 */
class JellyOrientationTracker {
    private val rotationMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private val gravity = FloatArray(3)
    private var gravityInitialized = false
    private var neutralPitch: Float? = null
    private var neutralRoll: Float? = null

    fun reset() {
        gravityInitialized = false
        neutralPitch = null
        neutralRoll = null
        gravity.fill(0f)
    }

    fun readTarget(event: SensorEvent, sensorType: Int): Pair<Float, Float> {
        val pitch: Float
        val roll: Float

        if (sensorType == Sensor.TYPE_ROTATION_VECTOR ||
            sensorType == Sensor.TYPE_GAME_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            SensorManager.getOrientation(rotationMatrix, orientation)
            pitch = orientation[1]
            roll = orientation[2]
        } else {
            // Low-pass gravity to ignore short shakes while retaining slow device tilt.
            val alpha = if (gravityInitialized) 0.88f else 0f
            for (i in 0..2) gravity[i] = alpha * gravity[i] + (1f - alpha) * event.values[i]
            gravityInitialized = true
            pitch = atan2(gravity[2], gravity[1])
            roll = atan2(gravity[0], gravity[1])
        }

        if (neutralPitch == null || neutralRoll == null) {
            neutralPitch = pitch
            neutralRoll = roll
        }

        val deltaPitch = wrapAngle(pitch - (neutralPitch ?: pitch))
        val deltaRoll = wrapAngle(roll - (neutralRoll ?: roll))
        // About 35 degrees of tilt reaches full normalized travel.
        val x = (deltaRoll / (35f * PI.toFloat() / 180f)).coerceIn(-1f, 1f)
        val y = (deltaPitch / (35f * PI.toFloat() / 180f)).coerceIn(-1f, 1f)
        return Pair(x, y)
    }

    private fun wrapAngle(value: Float): Float {
        var result = value
        while (result > PI.toFloat()) result -= (2f * PI.toFloat())
        while (result < -PI.toFloat()) result += (2f * PI.toFloat())
        return result
    }
}
