package com.jellywall.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import java.util.ArrayDeque
import kotlin.math.abs

class MaskDrawingView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private var photoBitmap: Bitmap? = null
    private var maskBitmap: Bitmap? = null
    private var maskCanvas: Canvas? = null
    private val path = Path()
    private var eraser = false
    private var automatic = false
    private var brushSize = 48f
    private val rect = RectF()
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = brushSize
    }
    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = brushSize
    }
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = PorterDuffColorFilter(Color.argb(145, 236, 72, 153), PorterDuff.Mode.SRC_IN)
    }

    fun setBrushMode(isEraser: Boolean) { eraser = isEraser; automatic = false }
    fun setAutoMode() { automatic = true; eraser = false }
    fun setBrushSize(size: Float) {
        brushSize = size.coerceAtLeast(8f)
        brush.strokeWidth = brushSize
        eraserPaint.strokeWidth = brushSize
    }
    fun getPhotoBitmap(): Bitmap? = photoBitmap
    fun getMaskBitmap(): Bitmap? = maskBitmap

    fun setPhoto(bitmap: Bitmap) {
        photoBitmap = if (width > 0 && height > 0) Bitmap.createScaledBitmap(bitmap, width, height, true) else bitmap
        createMask()
        invalidate()
    }

    private fun createMask() {
        if (width <= 0 || height <= 0) return
        maskBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        maskCanvas = Canvas(maskBitmap!!)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            photoBitmap?.let { photoBitmap = Bitmap.createScaledBitmap(it, w, h, true) }
            createMask()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        photoBitmap?.let { canvas.drawBitmap(it, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), null) }
        maskBitmap?.let { canvas.drawBitmap(it, 0f, 0f, overlayPaint) }
        if (!path.isEmpty) canvas.drawPath(path, if (eraser) eraserPaint else brush)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (maskCanvas == null) return false
        val x = event.x.coerceIn(0f, width.toFloat() - 1)
        val y = event.y.coerceIn(0f, height.toFloat() - 1)
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                if (automatic) {
                    val selected = selectConnectedArea(x.toInt(), y.toInt())
                    if (selected > 0) {
                        automatic = false
                        invalidate()
                    }
                    return true
                }
                path.reset()
                path.moveTo(x, y)
                maskCanvas?.drawCircle(x, y, brushSize / 2f, if (eraser) eraserPaint else brush)
            }
            MotionEvent.ACTION_MOVE -> {
                path.lineTo(x, y)
                maskCanvas?.drawPath(path, if (eraser) eraserPaint else brush)
                path.reset()
                path.moveTo(x, y)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> path.reset()
        }
        invalidate()
        return true
    }

    // Tap-to-select connected pixels with a color-distance threshold.
    private fun selectConnectedArea(startX: Int, startY: Int): Int {
        val photo = photoBitmap ?: return 0
        val mask = maskBitmap ?: return 0
        val w = photo.width
        val h = photo.height
        val seed = photo.getPixel(startX.coerceIn(0, w - 1), startY.coerceIn(0, h - 1))
        val sr = Color.red(seed); val sg = Color.green(seed); val sb = Color.blue(seed)
        val visited = BooleanArray(w * h)
        val queue = ArrayDeque<Int>()
        val start = startY * w + startX
        queue.add(start)
        visited[start] = true
        val threshold = 54
        val maxPixels = (w * h * 0.72f).toInt()
        var count = 0
        while (queue.isNotEmpty() && count < maxPixels) {
            val index = queue.removeFirst()
            val px = index % w
            val py = index / w
            val color = photo.getPixel(px, py)
            val dr = abs(Color.red(color) - sr)
            val dg = abs(Color.green(color) - sg)
            val db = abs(Color.blue(color) - sb)
            if (dr + dg + db <= threshold * 3) {
                mask.setPixel(px, py, Color.WHITE)
                count++
                if (px > 0) enqueue(index - 1, visited, queue)
                if (px < w - 1) enqueue(index + 1, visited, queue)
                if (py > 0) enqueue(index - w, visited, queue)
                if (py < h - 1) enqueue(index + w, visited, queue)
            }
        }
        invalidate()
        return count
    }

    private fun enqueue(index: Int, visited: BooleanArray, queue: ArrayDeque<Int>) {
        if (!visited[index]) { visited[index] = true; queue.add(index) }
    }
}
