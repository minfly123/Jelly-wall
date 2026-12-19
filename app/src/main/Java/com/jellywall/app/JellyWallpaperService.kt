package com.jellywall.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import kotlin.math.abs

class JellyWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = JellyEngine()

    private inner class JellyEngine : Engine(), SensorEventListener {
        private val handler = Handler(Looper.getMainLooper())
        private val drawRunnable = Runnable { drawFrame() }
        private var visible = false
        private lateinit var sensorManager: SensorManager
        private var motionSensor: Sensor? = null
        private var baseBitmap: Bitmap? = null
        private var jellyBitmap: Bitmap? = null
        private val drawMatrix = Matrix()
        private val jellyPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var targetX = 0f
        private var targetY = 0f
        private var currentX = 0f
        private var currentY = 0f
        private var velocityX = 0f
        private var velocityY = 0f
        private var phase = 0f
        private var damping = 0.8f
        private var strength = 0.55f
        private var impulseScale = 0.012f
        private var usingLinearAcceleration = false
        private val gravity = FloatArray(3)
        private var lastSensorTimestamp = 0L

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
            motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
                ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            usingLinearAcceleration = motionSensor?.type == Sensor.TYPE_LINEAR_ACCELERATION
            loadWallpaperData()
        }
        private fun loadWallpaperData() {
            val id = JellyStore.getActiveProject(applicationContext) ?: return
            val photo = JellyStore.loadPhoto(applicationContext, id) ?: return
            val mask = JellyStore.loadMask(applicationContext, id) ?: return
            baseBitmap = JellyStore.createCleanBackground(photo, mask)
            jellyBitmap = JellyStore.createJellyLayer(photo, mask)
            damping = 0.72f + (JellyStore.getViscosity(applicationContext, id) / 100f) * 0.23f
            strength = (JellyStore.getIntensity(applicationContext, id) / 100f).coerceIn(0.15f, 1f)
        }
        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (visible) {
                loadWallpaperData()
                motionSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
                // Draw the current wallpaper immediately when Android makes it visible again.
                drawFrame()
            } else {
                sensorManager.unregisterListener(this)
                handler.removeCallbacks(drawRunnable)
            }
        }
        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            visible = false
            sensorManager.unregisterListener(this)
            handler.removeCallbacks(drawRunnable)
            lastSensorTimestamp = 0L
        }
        override fun onSensorChanged(event: SensorEvent) {
            if (!visible) return
            val ax: Float
            val ay: Float
            if (usingLinearAcceleration) {
                ax = event.values[0]
                ay = event.values[1]
            } else {
                // Fallback for devices without a linear-acceleration sensor:
                // remove gravity with a low-pass filter to prevent idle drift.
                val alpha = 0.86f
                for (i in 0..2) gravity[i] = alpha * gravity[i] + (1f - alpha) * event.values[i]
                ax = event.values[0] - gravity[0]
                ay = event.values[1] - gravity[1]
            }
            val now = event.timestamp
            val dt = if (lastSensorTimestamp == 0L) 0.016f
                else ((now - lastSensorTimestamp) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
            lastSensorTimestamp = now
            val gain = impulseScale * (dt / 0.016f)
            val inputX = (-ax).coerceIn(-18f, 18f)
            val inputY = ay.coerceIn(-18f, 18f)
            // Dead-zone sensor noise so a stationary phone stays perfectly still.
            val cleanX = if (kotlin.math.abs(inputX) < 0.16f) 0f else inputX
            val cleanY = if (kotlin.math.abs(inputY) < 0.16f) 0f else inputY
            velocityX = (velocityX + cleanX * gain) * damping
            velocityY = (velocityY + cleanY * gain) * damping
            if (kotlin.math.abs(velocityX) > 0.0008f || kotlin.math.abs(velocityY) > 0.0008f) {
                if (!handler.hasCallbacks(drawRunnable)) handler.post(drawRunnable)
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

        private fun drawCenterCrop(canvas: Canvas, bitmap: Bitmap) {
            val scale = maxOf(canvas.width.toFloat() / bitmap.width, canvas.height.toFloat() / bitmap.height)
            val dx = (canvas.width - bitmap.width * scale) / 2f
            val dy = (canvas.height - bitmap.height * scale) / 2f
            drawMatrix.reset()
            drawMatrix.setScale(scale, scale)
            drawMatrix.postTranslate(dx, dy)
            canvas.drawBitmap(bitmap, drawMatrix, null)
        }
        private fun drawFrame() {
            var canvas: Canvas? = null
            try {
                canvas = surfaceHolder.lockCanvas()
                if (canvas != null) {
                    currentX = (currentX + velocityX).coerceIn(-1f, 1f)
                    currentY = (currentY + velocityY).coerceIn(-1f, 1f)
                    velocityX *= damping
                    velocityY *= damping
                    baseBitmap?.let { drawCenterCrop(canvas, it) }
                    jellyBitmap?.let {
                        phase = kotlin.math.atan2(currentY, currentX)
                        JellyMeshRenderer.draw(canvas, it, currentX, currentY, phase, strength, jellyPaint)
                    }
                }
            } finally {
                if (canvas != null) surfaceHolder.unlockCanvasAndPost(canvas)
            }
            val active = abs(velocityX) > 0.0008f || abs(velocityY) > 0.0008f ||
                abs(currentX) > 0.0015f || abs(currentY) > 0.0015f
            if (!active) {
                velocityX = 0f; velocityY = 0f; currentX = 0f; currentY = 0f
            }
            handler.removeCallbacks(drawRunnable)
            if (visible && active) handler.postDelayed(drawRunnable, 16L)
        }
    }
}