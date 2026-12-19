package com.jellywall.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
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

class JellyWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = JellyEngine()

    private inner class JellyEngine : Engine(), SensorEventListener {
        private val handler = Handler(Looper.getMainLooper())
        private val drawRunnable = Runnable { drawFrame() }
        private var visible = false
        private lateinit var sensorManager: SensorManager
        private var accelSensor: Sensor? = null
        private var baseBitmap: Bitmap? = null
        private var jellyBitmap: Bitmap? = null
        private val dstRect = RectF()
        private val drawMatrix = Matrix()
        private val jellyPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var phase = 0f
        private var targetX = 0f; private var targetY = 0f
        private var currentX = 0f; private var currentY = 0f
        private var velocityX = 0f; private var velocityY = 0f
        private var stiffness = 0.12f; private var damping = 0.8f; private var maxShift = 45f

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
            accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            loadWallpaperData()
        }
        private fun loadWallpaperData() {
            val id = JellyStore.getActiveProject(applicationContext) ?: return
            val photo = JellyStore.loadPhoto(applicationContext, id) ?: return
            val mask = JellyStore.loadMask(applicationContext, id) ?: return
            baseBitmap = JellyStore.createCleanBackground(photo, mask)
            jellyBitmap = JellyStore.createJellyLayer(photo, mask)
            damping = 0.65f + (JellyStore.getViscosity(applicationContext, id) / 100f) * 0.25f
            maxShift = 15f + (JellyStore.getIntensity(applicationContext, id) / 100f) * 65f
        }
        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (visible) {
                loadWallpaperData()
                accelSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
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
        }
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                targetX = (-event.values[0] / 9.8f).coerceIn(-1f, 1f) * maxShift
                targetY = (event.values[1] / 9.8f).coerceIn(-1f, 1f) * maxShift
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
                    velocityX = (velocityX + (targetX - currentX) * stiffness) * damping
                    velocityY = (velocityY + (targetY - currentY) * stiffness) * damping
                    currentX += velocityX; currentY += velocityY
                    baseBitmap?.let { drawCenterCrop(canvas, it) }
                    jellyBitmap?.let {
                        phase += 0.16f + (kotlin.math.abs(velocityX) + kotlin.math.abs(velocityY)) * 0.25f
                        JellyMeshRenderer.draw(
                            canvas, it,
                            (currentX / maxShift).coerceIn(-1f, 1f),
                            (currentY / maxShift).coerceIn(-1f, 1f),
                            phase,
                            (JellyStore.getIntensity(applicationContext) / 100f).coerceIn(0.15f, 1f),
                            jellyPaint
                        )
                    }
                }
            } finally {
                if (canvas != null) surfaceHolder.unlockCanvasAndPost(canvas)
            }
            handler.removeCallbacks(drawRunnable)
            if (visible) handler.postDelayed(drawRunnable, 16L)
        }
    }
}
