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
import kotlin.math.atan2
import kotlin.math.sqrt

class JellyWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = JellyEngine()

    private inner class JellyEngine : Engine(), SensorEventListener {
        private val handler = Handler(Looper.getMainLooper())
        private val drawRunnable = Runnable { drawFrame() }
        private var visible = false
        private lateinit var sensorManager: SensorManager
        private var motionSensor: Sensor? = null
        private var usingRotationVector = false
        private var baseBitmap: Bitmap? = null
        private var jellyBitmap: Bitmap? = null
        private val drawMatrix = Matrix()
        private val jellyPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val physics = JellyMotionPhysics()
        private var phase = 0f
        private var strength = 0.55f
        private var lastSensorTimestamp = 0L
        private var lastFrameNanos = 0L

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
            motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            usingRotationVector = motionSensor?.type == Sensor.TYPE_ROTATION_VECTOR
            loadWallpaperData()
        }

        private fun loadWallpaperData() {
            val id = JellyStore.getActiveProject(applicationContext) ?: return
            val photo = JellyStore.loadPhoto(applicationContext, id) ?: return
            val mask = JellyStore.loadMask(applicationContext, id) ?: return
            baseBitmap = JellyStore.createCleanBackground(photo, mask)
            jellyBitmap = JellyStore.createJellyLayer(photo, mask)
            strength = (JellyStore.getIntensity(applicationContext, id) / 100f).coerceIn(0.15f, 1f)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (visible) {
                loadWallpaperData()
                motionSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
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
            val tilt = readTilt(event)
            val now = event.timestamp
            val dt = if (lastSensorTimestamp == 0L) 0.016f
                else ((now - lastSensorTimestamp) / 1_000_000_000f).coerceIn(0.004f, 0.04f)
            lastSensorTimestamp = now
            physics.update(tilt.first, tilt.second, dt, strength)
            if (physics.isActive() && !handler.hasCallbacks(drawRunnable)) {
                handler.post(drawRunnable)
            }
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

        private fun drawCenterCrop(canvas: Canvas, bitmap: Bitmap, offsetX: Float = 0f, offsetY: Float = 0f) {
            val scale = maxOf(canvas.width.toFloat() / bitmap.width, canvas.height.toFloat() / bitmap.height) * 1.045f
            val dx = (canvas.width - bitmap.width * scale) / 2f - physics.x * canvas.width * offsetX
            val dy = (canvas.height - bitmap.height * scale) / 2f - physics.y * canvas.height * offsetY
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
                    // Background has a small opposite parallax shift; foreground
                    // has a stronger follow plus local elastic mesh deformation.
                    baseBitmap?.let { drawCenterCrop(canvas, it, 0.018f, 0.018f) }
                    jellyBitmap?.let {
                        phase += (kotlin.math.abs(physics.x) + kotlin.math.abs(physics.y)) * 0.42f
                        JellyMeshRenderer.draw(canvas, it, physics.x, physics.y, phase, 1f, jellyPaint)
                    }
                }
            } finally {
                if (canvas != null) surfaceHolder.unlockCanvasAndPost(canvas)
            }
            val active = physics.isActive()
            handler.removeCallbacks(drawRunnable)
            if (visible && active) handler.postDelayed(drawRunnable, 16L)
        }
    }
}
