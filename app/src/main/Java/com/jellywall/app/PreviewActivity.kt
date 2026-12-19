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
import kotlin.math.abs

class PreviewActivity : AppCompatActivity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var motionSensor: Sensor? = null
    private lateinit var jellyPreview: JellyPreviewView
    private var velocityX = 0f
    private var velocityY = 0f
    private var positionX = 0f
    private var positionY = 0f
    private var damping = 0.82f
    private var strength = 0.55f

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
        damping = 0.76f + (JellyStore.getViscosity(this, id) / 100f) * 0.20f
        strength = (JellyStore.getIntensity(this, id) / 100f).coerceIn(0.15f, 1f)
        jellyPreview.setBitmaps(JellyStore.createCleanBackground(photo, mask), JellyStore.createJellyLayer(photo, mask))
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        findViewById<Button>(R.id.btnApplyWallpaper).setOnClickListener {
            startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    ComponentName(this@PreviewActivity, JellyWallpaperService::class.java))
            })
        }
    }
    override fun onResume() {
        super.onResume()
        motionSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }
    override fun onPause() {
        super.onPause()
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(this)
    }
    override fun onSensorChanged(event: SensorEvent) {
        val ax = event.values[0].coerceIn(-18f, 18f)
        val ay = event.values[1].coerceIn(-18f, 18f)
        velocityX = (velocityX + (-ax * 0.012f)) * damping
        velocityY = (velocityY + (ay * 0.012f)) * damping
        positionX = (positionX + velocityX).coerceIn(-1f, 1f)
        positionY = (positionY + velocityY).coerceIn(-1f, 1f)
        if (abs(velocityX) < 0.0008f && abs(velocityY) < 0.0008f &&
            abs(positionX) < 0.0015f && abs(positionY) < 0.0015f) {
            velocityX = 0f; velocityY = 0f; positionX = 0f; positionY = 0f
        }
        jellyPreview.setMotion(positionX, positionY, strength)
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}