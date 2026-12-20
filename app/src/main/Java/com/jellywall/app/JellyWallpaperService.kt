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
import android.view.MotionEvent
import android.view.SurfaceHolder
import kotlin.math.max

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
        private val orientationTracker = JellyOrientationTracker()
        private val grid = JellyGridPhysics()
        private var phase = 0f
        private var strength = 0.55f
        private var viscosity = 0.6f
        private var lastSensorTimestamp = 0L
        private var lastFrameNs = 0L
        private var alphaMask: FloatArray? = null

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
            motionSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            loadWallpaperData()
        }

        private fun loadWallpaperData() {
            val id = JellyStore.getActiveProject(applicationContext) ?: return
            val photo = JellyStore.loadPhoto(applicationContext, id) ?: return
            val mask = JellyStore.loadMask(applicationContext, id) ?: return
            baseBitmap = JellyStore.createCleanBackground(photo, mask)
            jellyBitmap = JellyStore.createJellyLayer(photo, mask)
            alphaMask = null
            strength = (JellyStore.getIntensity(applicationContext, id) / 100f)
                .coerceIn(0.15f, 1f)
            viscosity = (JellyStore.getViscosity(applicationContext, id) / 100f)
                .coerceIn(0f, 1f)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (visible) {
                loadWallpaperData()
                orientationTracker.reset()
                physics.reset()
                grid.reset()
                lastSensorTimestamp = 0L
                lastFrameNs = 0L
                motionSensor?.let {
                    sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
                }
                drawFrame()
            } else {
                sensorManager.unregisterListener(this)
                handler.removeCallbacks(drawRunnable)
                physics.reset()
                grid.reset()
                orientationTracker.reset()
                lastSensorTimestamp = 0L
                lastFrameNs = 0L
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            visible = false
            sensorManager.unregisterListener(this)
            handler.removeCallbacks(drawRunnable)
            physics.reset()
            grid.reset()
            orientationTracker.reset()
            lastSensorTimestamp = 0L
            lastFrameNs = 0L
        }

        override fun onTouchEvent(event: MotionEvent) {
            if (!visible || event.actionMasked != MotionEvent.ACTION_DOWN) return
            val frame = surfaceHolder.surfaceFrame
            grid.addRipple(
                event.x / max(1f, frame.width().toFloat()),
                event.y / max(1f, frame.height().toFloat()),
                1f
            )
            if (!handler.hasCallbacks(drawRunnable)) handler.post(drawRunnable)
        }

        override fun onSensorChanged(event: SensorEvent) {
            if (!visible || motionSensor == null) return
            val (targetX, targetY) = orientationTracker.readTarget(event, event.sensor.type)
            val now = event.timestamp
            val dt = if (lastSensorTimestamp == 0L) 0.016f
                else ((now - lastSensorTimestamp) / 1_000_000_000f).coerceIn(0.008f, 0.05f)
            lastSensorTimestamp = now
            physics.updateTarget(targetX, targetY, dt, strength)
            if ((physics.isActive() || grid.isActive()) && !handler.hasCallbacks(drawRunnable)) {
                handler.post(drawRunnable)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

        private fun drawCenterCrop(canvas: Canvas, bitmap: Bitmap) {
            val scale = max(
                canvas.width.toFloat() / bitmap.width,
                canvas.height.toFloat() / bitmap.height
            )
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
                    jellyBitmap?.let { foreground ->
                        val now = System.nanoTime()
                        val dt = if (lastFrameNs == 0L) 0.016f
                            else ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.008f, 0.04f)
                        lastFrameNs = now
                        val alpha = alphaMask ?: JellyMeshRenderer.alphaForForGrid(foreground)
                            .also { alphaMask = it }
                        grid.step(alpha, foreground.width, foreground.height,
                            physics.x, physics.y, dt, viscosity)
                        phase += (kotlin.math.abs(physics.x) + kotlin.math.abs(physics.y)) * 0.025f
                        JellyMeshRenderer.draw(
                            canvas, foreground, physics.x, physics.y, phase, 1f,
                            jellyPaint, grid = grid
                        )
                    }
                }
            } finally {
                if (canvas != null) surfaceHolder.unlockCanvasAndPost(canvas)
            }

            handler.removeCallbacks(drawRunnable)
            if (visible && (physics.isActive() || grid.isActive())) {
                handler.postDelayed(drawRunnable, 16L)
            }
        }
    }
}
