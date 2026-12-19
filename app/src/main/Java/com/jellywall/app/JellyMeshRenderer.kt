package com.jellywall.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.sin

/** Elastic foreground mesh with an optional full-image fit mode for preview. */
object JellyMeshRenderer {
    private const val COLS = 48
    private const val ROWS = 72
    private val alphaCache = WeakHashMap<Bitmap, FloatArray>()

    @Synchronized
    private fun alphaFor(bitmap: Bitmap): FloatArray =
        alphaCache[bitmap] ?: run {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            FloatArray(pixels.size) { (pixels[it] ushr 24) / 255f }
                .also { alphaCache[bitmap] = it }
        }

    fun draw(
        canvas: Canvas,
        bitmap: Bitmap,
        driveX: Float,
        driveY: Float,
        phase: Float,
        strength: Float,
        paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        fitCenter: Boolean = false
    ) {
        if (canvas.width <= 0 || canvas.height <= 0 || bitmap.isRecycled) return
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val sxScale = w / bitmap.width
        val syScale = h / bitmap.height
        val scale = if (fitCenter) minOf(sxScale, syScale) else maxOf(sxScale, syScale)
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val left = (w - drawW) * 0.5f
        val top = (h - drawH) * 0.5f

        val mx = driveX.coerceIn(-1f, 1f) * strength.coerceIn(0f, 1f)
        val my = driveY.coerceIn(-1f, 1f) * strength.coerceIn(0f, 1f)
        val motion = (abs(mx) + abs(my)).coerceIn(0f, 2f)
        val alpha = alphaFor(bitmap)
        val stride = COLS + 1
        val vertices = FloatArray((COLS + 1) * (ROWS + 1) * 2)

        for (gy in 0..ROWS) {
            val ny = gy.toFloat() / ROWS
            val sourceY = ny * (bitmap.height - 1)
            val iy = sourceY.toInt().coerceIn(0, bitmap.height - 1)
            for (gx in 0..COLS) {
                val nx = gx.toFloat() / COLS
                val sourceX = nx * (bitmap.width - 1)
                val ix = sourceX.toInt().coerceIn(0, bitmap.width - 1)
                val mask = alpha[iy * bitmap.width + ix]
                val cx = nx - 0.5f
                val cy = ny - 0.5f

                // Whole-object parallax plus position-dependent shear/stretch.
                val edgeWeight = (sin(ny * Math.PI).toFloat() * 0.42f + 0.58f)
                val shear = mx * cy - my * cx
                val stretchX = mx * cx
                val stretchY = my * cy
                val wave = sin((nx * 2.25f + ny * 1.75f) * Math.PI.toFloat() + phase)
                val elastic = wave * motion * 0.012f * edgeWeight

                val deformX = (mx * 0.040f + shear * 0.030f +
                    stretchX * 0.020f + elastic * mx) * mask
                val deformY = (my * 0.040f - shear * 0.030f +
                    stretchY * 0.020f + elastic * my) * mask

                val index = (gy * stride + gx) * 2
                vertices[index] = left + sourceX * scale + deformX * drawW
                vertices[index + 1] = top + sourceY * scale + deformY * drawH
            }
        }
        canvas.drawBitmapMesh(bitmap, COLS, ROWS, vertices, 0, null, 0, paint)
    }
}

class JellyPreviewView(
    context: android.content.Context,
    attrs: android.util.AttributeSet? = null
) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var backgroundBitmap: Bitmap? = null
    private var foregroundBitmap: Bitmap? = null
    private var driveX = 0f
    private var driveY = 0f
    private var phase = 0f
    private var strength = 0.55f

    fun setBitmaps(background: Bitmap, foreground: Bitmap) {
        backgroundBitmap = background
        foregroundBitmap = foreground
        invalidate()
    }

    fun setMotion(x: Float, y: Float, amount: Float, phaseValue: Float = 0f) {
        driveX = x
        driveY = y
        strength = amount.coerceIn(0f, 1f)
        phase = phaseValue
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(android.graphics.Color.BLACK)
        backgroundBitmap?.let {
            val scale = minOf(width.toFloat() / it.width, height.toFloat() / it.height)
            val drawW = it.width * scale
            val drawH = it.height * scale
            val rect = RectF(
                (width - drawW) / 2f, (height - drawH) / 2f,
                (width + drawW) / 2f, (height + drawH) / 2f
            )
            canvas.drawBitmap(it, null, rect, paint)
        }
        foregroundBitmap?.let {
            JellyMeshRenderer.draw(
                canvas, it, driveX, driveY, phase, strength, paint, fitCenter = true
            )
        }
    }
}
