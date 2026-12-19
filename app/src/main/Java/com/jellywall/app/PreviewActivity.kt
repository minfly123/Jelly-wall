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
    private var accelSensor: Sensor? = null
    private lateinit var jellyPreview: JellyPreviewView
    private var driveX = 0f
    private var driveY = 0f
    private var velocityX = 0f
    private var velocityY = 0f
    private var positionX = 0f
    private var positionY = 0f
    private var phase = 0f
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
        accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        findViewById<Button>(R.id.btnApplyWallpaper).setOnClickListener {
            startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    ComponentName(this@PreviewActivity, JellyWallpaperService::class.java))
            })
        }
    }

    override fun onResume() {
        super.onResume()
        accelSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }
    override fun onPause() {
        super.onPause()
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(this)
    }
    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val targetX = (-event.values[0] / 9.8f).coerceIn(-1f, 1f)
        val targetY = (event.values[1] / 9.8f).coerceIn(-1f, 1f)
        velocityX = (velocityX + (targetX - positionX) * 0.16f) * damping
        velocityY = (velocityY + (targetY - positionY) * 0.16f) * damping
        positionX += velocityX
        positionY += velocityY
        driveX = (positionX * 0.75f + velocityX * 1.8f).coerceIn(-1f, 1f)
        driveY = (positionY * 0.75f + velocityY * 1.8f).coerceIn(-1f, 1f)
        phase += 0.18f + (kotlin.math.abs(velocityX) + kotlin.math.abs(velocityY)) * 0.35f
        jellyPreview.setMotion(driveX, driveY, strength)
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
