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

class PreviewActivity : AppCompatActivity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var motionSensor: Sensor? = null
    private lateinit var jellyPreview: JellyPreviewView
    private val physics = JellyMotionPhysics()
    private var strength = 0.55f
    private var lastSensorTimestamp = 0L
    private var usingLinearAcceleration = false
    private val gravity = FloatArray(3)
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
        // Same saved project intensity as the live wallpaper renderer.
        strength = (JellyStore.getIntensity(this, id) / 100f).coerceIn(0f, 1f)
        jellyPreview.setBitmaps(JellyStore.createCleanBackground(photo, mask), JellyStore.createJellyLayer(photo, mask))
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        usingLinearAcceleration = motionSensor?.type == Sensor.TYPE_LINEAR_ACCELERATION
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
        val ax: Float
        val ay: Float
        if (usingLinearAcceleration) {
            ax = event.values[0]
            ay = event.values[1]
        } else {
            val alpha = 0.86f
            for (i in 0..2) gravity[i] = alpha * gravity[i] + (1f - alpha) * event.values[i]
            ax = event.values[0] - gravity[0]
            ay = event.values[1] - gravity[1]
        }
        val dt = if (lastSensorTimestamp == 0L) 0.016f
            else ((event.timestamp - lastSensorTimestamp) / 1_000_000_000f).coerceIn(0.004f, 0.04f)
        lastSensorTimestamp = event.timestamp
        // Keep the same physical impulse and screen-axis mapping as the wallpaper service.
        physics.update(-ax, ay, dt, strength, invertY = true)
        phase += (kotlin.math.abs(physics.x) + kotlin.math.abs(physics.y)) * 0.35f
        jellyPreview.setMotion(physics.x, physics.y, 1f, phase)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}