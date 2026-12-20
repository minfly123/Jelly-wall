package com.jellywall.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.sin

/** Draws the foreground through a stateful spring grid. */
object JellyMeshRenderer {
    private const val COLS = 32
    private const val ROWS = 48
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
        fitCenter: Boolean = false,
        grid: JellyGridPhysics? = null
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
        val alpha = alphaFor(bitmap)
        val stride = COLS + 1
        val vertices = FloatArray((COLS + 1) * (ROWS + 1) * 2)
        val shimmer = sin(phase) * 0.0008f

        for (gy in 0..ROWS) {
            val ny = gy.toFloat() / ROWS
            val sourceY = ny * (bitmap.height - 1)
            for (gx in 0..COLS) {
                val nx = gx.toFloat() / COLS
                val sourceX = nx * (bitmap.width - 1)
                val ix = sourceX.toInt().coerceIn(0, bitmap.width - 1)
                val iy = sourceY.toInt().coerceIn(0, bitmap.height - 1)
                val mask = alpha[iy * bitmap.width + ix]
                val cx = nx - 0.5f
                val cy = ny - 0.5f
                val vertex = gy * stride + gx

                // Whole-layer parallax is deliberately subtle; the grid supplies
                // the local, inertial deformation of every movable foreground point.
                val baseX = mx * 0.026f + mx * cy * 0.009f
                val baseY = my * 0.026f - my * cx * 0.009f
                val localX = grid?.offsetX(vertex) ?: 0f
                val localY = grid?.offsetY(vertex) ?: 0f
                val edge = (abs(cx) + abs(cy)).coerceIn(0f, 1f)
                val wave = shimmer * edge * mask

                val index = vertex * 2
                vertices[index] = left + sourceX * scale +
                    (baseX * mask + localX + wave) * drawW
                vertices[index + 1] = top + sourceY * scale +
                    (baseY * mask + localY + wave) * drawH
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
    private var grid: JellyGridPhysics? = null
    private var viscosity = 0.6f
    private var lastFrameNs = 0L

    fun setBitmaps(background: Bitmap, foreground: Bitmap) {
        backgroundBitmap = background
        foregroundBitmap = foreground
        grid = JellyGridPhysics()
        invalidate()
    }

    fun setMotion(x: Float, y: Float, amount: Float, phaseValue: Float = 0f) {
        driveX = x
        driveY = y
        strength = amount.coerceIn(0f, 1f)
        phase = phaseValue
        invalidate()
    }

    fun setViscosity(value: Float) {
        viscosity = value.coerceIn(0f, 1f)
    }

    fun addRipple(x: Float, y: Float) {
        grid?.addRipple(x, y)
        lastFrameNs = 0L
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
        val foreground = foregroundBitmap
        if (foreground != null) {
            val state = grid
            if (state != null) {
                val now = System.nanoTime()
                val dt = if (lastFrameNs == 0L) 0.016f
                    else ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.008f, 0.04f)
                lastFrameNs = now
                state.step(
                    JellyMeshRenderer.alphaForForGrid(foreground),
                    foreground.width, foreground.height,
                    driveX, driveY, dt, viscosity
                )
                JellyMeshRenderer.draw(
                    canvas, foreground, driveX, driveY, phase, strength,
                    paint, fitCenter = true, grid = state
                )
                if (state.isActive()) postInvalidateOnAnimation()
            }
        }
    }
}

/** Shared alpha-mask access for the preview's grid integration. */
internal fun JellyMeshRenderer.alphaForForGrid(bitmap: Bitmap): FloatArray {
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    return FloatArray(pixels.size) { (pixels[it] ushr 24) / 255f }
}
