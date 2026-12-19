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
        private val physics = JellyMotionPhysics()
        private var phase = 0f
        private var damping = 0.8f
        private var strength = 0.55f
        private var impulseScale = 0.022f
        private var usingLinearAcceleration = false
        private val gravity = FloatArray(3)
        private var lastSensorTimestamp = 0L
        private var lastFrameNanos = 0L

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
                physics.reset()
                lastSensorTimestamp = 0L
            }
        }
        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            visible = false
            sensorManager.unregisterListener(this)
            handler.removeCallbacks(drawRunnable)
            physics.reset()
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
                else ((now - lastSensorTimestamp) / 1_000_000_000f).coerceIn(0.004f, 0.04f)
            lastSensorTimestamp = now
            // The spring receives physical acceleration impulses, not a permanent position offset.
            physics.update(-ax, -ay, dt, strength, invertY = true)
            if (physics.isActive() && !handler.hasCallbacks(drawRunnable)) handler.post(drawRunnable)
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
                    baseBitmap?.let { drawCenterCrop(canvas, it) }
                    jellyBitmap?.let {
                        phase += (kotlin.math.abs(physics.x) + kotlin.math.abs(physics.y)) * 0.35f
                        JellyMeshRenderer.draw(canvas, it, physics.x, physics.y, phase, 1f, jellyPaint)
                    }
                }
            } finally {
                if (canvas != null) surfaceHolder.unlockCanvasAndPost(canvas)
            }
            val active = physics.isActive()
            if (!active) physics.reset()
            handler.removeCallbacks(drawRunnable)
            if (visible && active) handler.postDelayed(drawRunnable, 16L)
        }
    }
}