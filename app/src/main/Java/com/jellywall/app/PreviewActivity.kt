package com.jellywall.app

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity

class PreviewActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var accelSensor: Sensor? = null

    private lateinit var imgBase: ImageView
    private lateinit var imgJelly: ImageView

    private var targetX = 0f
    private var targetY = 0f
    private var currentX = 0f
    private var currentY = 0f
    private var velocityX = 0f
    private var velocityY = 0f

    private var stiffness = 0.12f
    private var damping = 0.80f
    private var maxShift = 45f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_preview)

        imgBase = findViewById(R.id.imgPreviewBase)
        imgJelly = findViewById(R.id.imgPreviewJelly)

        val viscosity = JellyStore.getViscosity(this)
        val intensity = JellyStore.getIntensity(this)

        damping = 0.65f + (viscosity / 100f) * 0.25f
        maxShift = 15f + (intensity / 100f) * 65f

        val photo = JellyStore.loadPhoto(this)
        val mask = JellyStore.loadMask(this)

        if (photo != null) {
            imgBase.setImageBitmap(photo)
            if (mask != null) {
                imgJelly.setImageBitmap(extractMaskedObject(photo, mask))
            }
        }

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        findViewById<Button>(R.id.btnApplyWallpaper).setOnClickListener {
            val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                putExtra(
                    WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    ComponentName(this@PreviewActivity, JellyWallpaperService::class.java)
                )
            }
            startActivity(intent)
        }
    }

    private fun extractMaskedObject(photo: Bitmap, mask: Bitmap): Bitmap {
        val scaledMask = Bitmap.createScaledBitmap(mask, photo.width, photo.height, true)
        val result = Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(scaledMask, 0f, 0f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(photo, 0f, 0f, paint)
        paint.xfermode = null
        return result
    }

    override fun onResume() {
        super.onResume()
        accelSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            targetX = (-event.values[0] / 9.8f).coerceIn(-1f, 1f) * maxShift
            targetY = (event.values[1] / 9.8f).coerceIn(-1f, 1f) * maxShift

            velocityX = (velocityX + (targetX - currentX) * stiffness) * damping
            velocityY = (velocityY + (targetY - currentY) * stiffness) * damping
            currentX += velocityX
            currentY += velocityY

            imgJelly.translationX = currentX
            imgJelly.translationY = currentY
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
