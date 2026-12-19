package com.jellywall.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.sin

/** Motion-driven soft-body deformation. No autonomous wave at rest. */
object JellyMeshRenderer {
    private const val COLS = 32
    private const val ROWS = 48
    private val alphaCache = WeakHashMap<Bitmap, FloatArray>()

    @Synchronized
    private fun alphaFor(bitmap: Bitmap): FloatArray {
        return alphaCache[bitmap] ?: run {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            FloatArray(pixels.size) { (pixels[it] ushr 24) / 255f }.also { alphaCache[bitmap] = it }
        }
    }

    fun draw(canvas: Canvas, bitmap: Bitmap, driveX: Float, driveY: Float,
             phase: Float, strength: Float, paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)) {
        val cw = canvas.width.toFloat()
        val ch = canvas.height.toFloat()
        if (cw <= 0f || ch <= 0f || bitmap.isRecycled) return
        val power = strength.coerceIn(0f, 1f)
        val dxMotion = driveX.coerceIn(-1f, 1f)
        val dyMotion = driveY.coerceIn(-1f, 1f)
        val motion = (abs(dxMotion) + abs(dyMotion)).coerceIn(0f, 1f)
        val scale = maxOf(cw / bitmap.width, ch / bitmap.height)
        val offsetX = (cw - bitmap.width * scale) / 2f
        val offsetY = (ch - bitmap.height * scale) / 2f
        val meshW = COLS + 1
        val verts = FloatArray(meshW * (ROWS + 1) * 2)
        val alpha = alphaFor(bitmap)
        val px = dxMotion * power
        val py = dyMotion * power
        // Motion direction bends the body; the opposite edge lags behind,
        // creating a soft volume impression while its silhouette remains attached.
        for (gy in 0..ROWS) {
            for (gx in 0..COLS) {
                val sx = gx.toFloat() / COLS * (bitmap.width - 1)
                val sy = gy.toFloat() / ROWS * (bitmap.height - 1)
                val ix = sx.toInt().coerceIn(0, bitmap.width - 1)
                val iy = sy.toInt().coerceIn(0, bitmap.height - 1)
                val mask = alpha[iy * bitmap.width + ix]
                val nx = gx.toFloat() / COLS
                val ny = gy.toFloat() / ROWS
                val cx = nx - 0.5f
                val cy = ny - 0.5f
                val directional = (cx * px + cy * py)
                val shear = (px * cy - py * cx)
                val edge = sin(ny * Math.PI).toFloat() * 0.45f + 0.55f
                val bendX = (px * 0.075f + shear * 0.055f + directional * px * 0.025f) * mask * edge
                val bendY = (py * 0.075f - shear * 0.055f + directional * py * 0.025f) * mask * edge
                // Small inertia ripple only while moving; it vanishes exactly at rest.
                val ripple = sin((nx * 2.0f + ny * 1.6f) * Math.PI.toFloat() + phase).toFloat()
                val rippleAmount = motion * power * 0.012f
                val i = (gy * meshW + gx) * 2
                verts[i] = offsetX + sx * scale + (bendX + ripple * rippleAmount * px) * cw
                verts[i + 1] = offsetY + sy * scale + (bendY + ripple * rippleAmount * py) * ch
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