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
    private val orientationTracker = JellyOrientationTracker()
    private var strength = 0.55f
    private var lastSensorTimestamp = 0L
    private var previousX = 0f
    private var previousY = 0f
    private var phase = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_preview)
        jellyPreview = findViewById(R.id.jellyPreview)
        val id = intent.getStringExtra("PROJECT_ID") ?: JellyStore.getActiveProject(this)
        if (id == null) {
            finish()
            return
        }
        JellyStore.setActiveProject(this, id)
        val photo = JellyStore.loadPhoto(this, id)
        val mask = JellyStore.loadMask(this, id)
        if (photo == null || mask == null) {
            Toast.makeText(this, "Project tidak ditemukan.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        strength = (JellyStore.getIntensity(this, id) / 100f).coerceIn(0f, 1f)
        jellyPreview.setViscosity(JellyStore.getViscosity(this, id) / 100f)
        jellyPreview.setBitmaps(
            JellyStore.createCleanBackground(photo, mask),
            JellyStore.createJellyLayer(photo, mask)
        )

        jellyPreview.setOnTouchListener { _, event ->
            if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                jellyPreview.addRipple(event.x / jellyPreview.width.coerceAtLeast(1),
                    event.y / jellyPreview.height.coerceAtLeast(1))
            }
            true
        }

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        findViewById<Button>(R.id.btnApplyWallpaper).setOnClickListener {
            startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                putExtra(
                    WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    ComponentName(this@PreviewActivity, JellyWallpaperService::class.java)
                )
            })
        }
    }

    override fun onResume() {
        super.onResume()
        physics.reset()
        orientationTracker.reset()
        lastSensorTimestamp = 0L
        previousX = 0f
        previousY = 0f
        phase = 0f
        motionSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        super.onPause()
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(this)
        physics.reset()
        orientationTracker.reset()
        jellyPreview.setMotion(0f, 0f, strength)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (motionSensor == null) return
        val (targetX, targetY) = orientationTracker.readTarget(event, event.sensor.type)
        val dt = if (lastSensorTimestamp == 0L) 0.016f
            else ((event.timestamp - lastSensorTimestamp) / 1_000_000_000f)
                .coerceIn(0.008f, 0.05f)
        lastSensorTimestamp = event.timestamp

        physics.updateTarget(targetX, targetY, dt, strength)
        val changed = kotlin.math.abs(physics.x - previousX) + kotlin.math.abs(physics.y - previousY)
        if (changed > 0.0001f || physics.isActive()) {
            phase += changed * 2.0f
            jellyPreview.setMotion(physics.x, physics.y, 1f, phase)
        }
        previousX = physics.x
        previousY = physics.y
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
