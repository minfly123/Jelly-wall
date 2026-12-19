package com.jellywall.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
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

        private var targetX = 0f
        private var targetY = 0f
        private var currentX = 0f
        private var currentY = 0f
        private var velocityX = 0f
        private var velocityY = 0f

        private var stiffness = 0.12f
        private var damping = 0.80f
        private var maxShift = 45f

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
            accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            loadWallpaperData()
        }

        private fun loadWallpaperData() {
            val ctx = applicationContext
            val viscosity = JellyStore.getViscosity(ctx)
            val intensity = JellyStore.getIntensity(ctx)
            damping = 0.65f + (viscosity / 100f) * 0.25f
            maxShift = 15f + (intensity / 100f) * 65f

            val photo = JellyStore.loadPhoto(ctx)
            val mask = JellyStore.loadMask(ctx)
            baseBitmap = photo
            if (photo != null && mask != null) {
                jellyBitmap = extractMaskedObject(photo, mask)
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

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (visible) {
                loadWallpaperData()
                accelSensor?.let {
                    sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
                }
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

        private fun drawFrame() {
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) {
                    velocityX = (velocityX + (targetX - currentX) * stiffness) * damping
                    velocityY = (velocityY + (targetY - currentY) * stiffness) * damping
                    currentX += velocityX
                    currentY += velocityY

                    dstRect.set(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat())
                    baseBitmap?.let { canvas.drawBitmap(it, null, dstRect, null) }

                    jellyBitmap?.let {
                        canvas.save()
                        canvas.translate(currentX, currentY)
                        canvas.drawBitmap(it, null, dstRect, null)
                        canvas.restore()
                    }
                }
            } finally {
                if (canvas != null) {
                    holder.unlockCanvasAndPost(canvas)
                }
            }

            handler.removeCallbacks(drawRunnable)
            if (visible) {
                handler.postDelayed(drawRunnable, 16L)
            }
        }
    }
}
