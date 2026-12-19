package com.jellywall.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.sin

/** Depth-aware elastic mesh for the separated foreground layer. */
object JellyMeshRenderer {
    private const val COLS = 48
    private const val ROWS = 72
    private val alphaCache = WeakHashMap<Bitmap, FloatArray>()

    @Synchronized private fun alphaFor(bitmap: Bitmap): FloatArray =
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
        paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    ) {
        if (canvas.width <= 0 || canvas.height <= 0 || bitmap.isRecycled) return
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val scale = maxOf(w / bitmap.width, h / bitmap.height)
        val left = (w - bitmap.width * scale) * 0.5f
        val top = (h - bitmap.height * scale) * 0.5f
        val px = driveX.coerceIn(-0.42f, 0.42f) * strength.coerceIn(0f, 1f)
        val py = driveY.coerceIn(-0.42f, 0.42f) * strength.coerceIn(0f, 1f)
        val movement = (abs(px) + abs(py)).coerceIn(0f, 0.84f)
        val alpha = alphaFor(bitmap)
        val stride = COLS + 1
        val vertices = FloatArray((COLS + 1) * (ROWS + 1) * 2)

        for (gy in 0..ROWS) {
            val ny = gy.toFloat() / ROWS
            val sy = ny * (bitmap.height - 1)
            val iy = sy.toInt().coerceIn(0, bitmap.height - 1)
            for (gx in 0..COLS) {
                val nx = gx.toFloat() / COLS
                val sx = nx * (bitmap.width - 1)
                val ix = sx.toInt().coerceIn(0, bitmap.width - 1)
                val mask = alpha[iy * bitmap.width + ix]
                val cx = nx - 0.5f
                val cy = ny - 0.5f

                // The middle of the cutout follows the phone; its edges lag
                // and stretch more, creating a soft-body rather than a rigid
                // sticker translation.
                val centerFollow = 0.075f
                val shear = px * cy - py * cx
                val stretch = px * cx + py * cy
                val edgeFalloff = (sin(ny * Math.PI).toFloat() * 0.28f + 0.72f)
                val wave = sin((nx * 2.35f + ny * 1.85f) * Math.PI.toFloat() + phase)
                val wavePower = movement * 0.20f
                val deformX = (
                    px * centerFollow +
                    shear * 0.72f +
                    stretch * px * 0.34f +
                    wave * wavePower * px * 0.42f
                ) * mask * edgeFalloff
                val deformY = (
                    py * centerFollow -
                    shear * 0.72f +
                    stretch * py * 0.34f +
                    wave * wavePower * py * 0.42f
                ) * mask * edgeFalloff

                val i = (gy * stride + gx) * 2
                vertices[i] = left + sx * scale + px * w * 0.075f + deformX * w
                vertices[i + 1] = top + sy * scale + py * h * 0.075f + deformY * h
            }
        }
        canvas.drawBitmapMesh(bitmap, COLS, ROWS, vertices, 0, null, 0, paint)
    }
}

class JellyPreviewView(context: android.content.Context, attrs: android.util.AttributeSet? = null) : View(context, attrs) {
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
            val scale = maxOf(width.toFloat() / it.width, height.toFloat() / it.height) * 1.045f
            val dw = it.width * scale
            val dh = it.height * scale
            val offsetX = -driveX * width * 0.018f
            val offsetY = -driveY * height * 0.018f
            canvas.drawBitmap(it, null, RectF(
                (width - dw) / 2f + offsetX,
                (height - dh) / 2f + offsetY,
                (width + dw) / 2f + offsetX,
                (height + dh) / 2f + offsetY
            ), paint)
        }
        foregroundBitmap?.let {
            JellyMeshRenderer.draw(canvas, it, driveX, driveY, phase, strength, paint)
        }
    }
}
