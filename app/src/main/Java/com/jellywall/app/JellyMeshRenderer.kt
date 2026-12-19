package com.jellywall.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import kotlin.math.sin

/** Motion-driven soft-body mesh. At rest every vertex returns to its original position. */
object JellyMeshRenderer {
    private const val COLS = 24
    private const val ROWS = 36

    fun draw(canvas: Canvas, bitmap: Bitmap, driveX: Float, driveY: Float,
             phase: Float, strength: Float, paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)) {
        val cw = canvas.width.toFloat()
        val ch = canvas.height.toFloat()
        if (cw <= 0f || ch <= 0f || bitmap.isRecycled) return
        val scale = maxOf(cw / bitmap.width, ch / bitmap.height)
        val offsetX = (cw - bitmap.width * scale) / 2f
        val offsetY = (ch - bitmap.height * scale) / 2f
        val meshW = COLS + 1
        val verts = FloatArray(meshW * (ROWS + 1) * 2)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val motion = (kotlin.math.abs(driveX) + kotlin.math.abs(driveY)).coerceIn(0f, 1f)
        for (gy in 0..ROWS) {
            for (gx in 0..COLS) {
                val sx = gx.toFloat() / COLS * (bitmap.width - 1)
                val sy = gy.toFloat() / ROWS * (bitmap.height - 1)
                val ix = sx.toInt().coerceIn(0, bitmap.width - 1)
                val iy = sy.toInt().coerceIn(0, bitmap.height - 1)
                val mask = (pixels[iy * bitmap.width + ix] ushr 24) / 255f
                val nx = gx.toFloat() / COLS
                val ny = gy.toFloat() / ROWS
                val edge = sin(ny * Math.PI).toFloat() * 0.35f + 0.65f
                val wave = sin(ny * Math.PI * 2.0 + phase).toFloat()
                val ripple = sin((nx * 2.2f + ny * 1.7f) * Math.PI + phase).toFloat()
                val bendX = (driveX * (0.18f + 0.08f * wave) + ripple * motion * 0.018f) * mask * edge * strength
                val bendY = (driveY * (0.16f + 0.07f * ripple) + wave * motion * 0.022f) * mask * edge * strength
                val i = (gy * meshW + gx) * 2
                verts[i] = offsetX + sx * scale + bendX * cw
                verts[i + 1] = offsetY + sy * scale + bendY * ch
            }
        }
        canvas.drawBitmapMesh(bitmap, COLS, ROWS, verts, 0, null, 0, paint)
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
    fun setMotion(x: Float, y: Float, amount: Float) {
        driveX = x.coerceIn(-1f, 1f)
        driveY = y.coerceIn(-1f, 1f)
        strength = amount.coerceIn(0f, 1f)
        phase = kotlin.math.atan2(driveY, driveX)
        invalidate()
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(android.graphics.Color.BLACK)
        backgroundBitmap?.let {
            val scale = maxOf(width.toFloat() / it.width, height.toFloat() / it.height)
            val w = it.width * scale
            val h = it.height * scale
            val dst = android.graphics.RectF((width-w)/2f, (height-h)/2f, (width+w)/2f, (height+h)/2f)
            canvas.drawBitmap(it, null, dst, paint)
        }
        foregroundBitmap?.let { JellyMeshRenderer.draw(canvas, it, driveX, driveY, phase, strength, paint) }
    }
}