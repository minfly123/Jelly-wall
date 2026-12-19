package com.jellywall.app

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlin.math.atan2
import kotlin.math.sqrt

class PreviewActivity : AppCompatActivity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var motionSensor: Sensor? = null
    private var usingRotationVector = false
    private lateinit var jellyPreview: JellyPreviewView
    private val physics = JellyMotionPhysics()
    private var strength = 0.55f
    private var lastSensorTimestamp = 0L
    private var phase = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_preview)
        jellyPreview = findViewById(R.id.jellyPreview)
        val id = intent.getStringExtra("PROJECT_ID") ?: JellyStore.getActiveProject(this)
        if (id == null) { finish(); return }
        JellyStore.setActiveProject(this, id)
        val photo = JellyStore.loadPhoto(this, id)
        val mask = JellyStore.loadMask(this, id)
        if (photo == null || mask == null) {
            Toast.makeText(this, "Project tidak ditemukan.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        strength = (JellyStore.getIntensity(this, id) / 100f).coerceIn(0f, 1f)
        jellyPreview.setBitmaps(
            JellyStore.createCleanBackground(photo, mask),
            JellyStore.createJellyLayer(photo, mask)
        )
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        usingRotationVector = motionSensor?.type == Sensor.TYPE_ROTATION_VECTOR

        findViewById<Button>(R.id.btnApplyWallpaper).setOnClickListener {
            startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    ComponentName(this@PreviewActivity, JellyWallpaperService::class.java))
            })
        }
    }

    override fun onResume() {
        super.onResume()
        physics.reset()
        lastSensorTimestamp = 0L
        motionSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    override fun onPause() {
        super.onPause()
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(this)
        physics.reset()
        jellyPreview.setMotion(0f, 0f, strength)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (motionSensor == null) return
        val tilt = readTilt(event)
        val dt = if (lastSensorTimestamp == 0L) 0.016f
            else ((event.timestamp - lastSensorTimestamp) / 1_000_000_000f).coerceIn(0.004f, 0.04f)
        lastSensorTimestamp = event.timestamp
        physics.update(tilt.first, tilt.second, dt, strength)
        phase += (kotlin.math.abs(physics.x) + kotlin.math.abs(physics.y)) * 0.42f
        jellyPreview.setMotion(physics.x, physics.y, 1f, phase)
    }

    private fun readTilt(event: SensorEvent): Pair<Float, Float> {
        val pitch: Float
        val roll: Float
        if (usingRotationVector) {
            val rotation = FloatArray(9)
            val orientation = FloatArray(3)
            SensorManager.getRotationMatrixFromVector(rotation, event.values)
            SensorManager.getOrientation(rotation, orientation)
            pitch = orientation[1]
            roll = orientation[2]
        } else {
            val ax = event.values[0]
            val ay = event.values[1]
            val az = event.values[2]
            roll = atan2(-ax, sqrt(ay * ay + az * az))
            pitch = atan2(ay, sqrt(ax * ax + az * az))
        }
        return Pair((roll / 0.62f).coerceIn(-1f, 1f), (pitch / 0.62f).coerceIn(-1f, 1f))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
