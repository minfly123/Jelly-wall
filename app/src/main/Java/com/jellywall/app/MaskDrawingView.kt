package com.jellywall.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

class MaskDrawingView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {
    private var photoBitmap: Bitmap? = null
    private var maskBitmap: Bitmap? = null
    private var maskCanvas: Canvas? = null
    private val displayRect = RectF()
    private val path = Path()
    private var eraser = false
    private var brushSize = 48f

    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(150, 236, 72, 153)
    }

    fun setBrushMode(isEraser: Boolean) { eraser = isEraser }
    fun setBrushSize(size: Float) { brushSize = size.coerceIn(8f, 160f); invalidate() }
    fun getPhotoBitmap(): Bitmap? = photoBitmap
    fun getMaskBitmap(): Bitmap? = maskBitmap

    fun setPhoto(bitmap: Bitmap) {
        photoBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        createMask()
        invalidate()
    }

    fun setMaskBitmap(bitmap: Bitmap) {
        val photo = photoBitmap ?: return
        val scaled = if (bitmap.width == photo.width && bitmap.height == photo.height) bitmap
            else Bitmap.createScaledBitmap(bitmap, photo.width, photo.height, true)
        maskBitmap = scaled.copy(Bitmap.Config.ARGB_8888, true)
        maskCanvas = Canvas(maskBitmap!!)
        invalidate()
    }

    private fun createMask() {
        val photo = photoBitmap ?: return
        maskBitmap = Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888)
        maskCanvas = Canvas(maskBitmap!!)
    }

    private fun updateDisplayRect() {
        val photo = photoBitmap ?: return
        if (width <= 0 || height <= 0) return
        val scale = minOf(width.toFloat() / photo.width, height.toFloat() / photo.height)
        val dw = photo.width * scale
        val dh = photo.height * scale
        val left = (width - dw) / 2f
        val top = (height - dh) / 2f
        displayRect.set(left, top, left + dw, top + dh)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        updateDisplayRect()
        val photo = photoBitmap ?: return
        canvas.drawColor(Color.rgb(15, 23, 42))
        canvas.drawBitmap(photo, null, displayRect, null)
        maskBitmap?.let { canvas.drawBitmap(it, null, displayRect, overlayPaint) }
        if (!path.isEmpty) canvas.drawPath(path, brush)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val photo = photoBitmap ?: return false
        val targetCanvas = maskCanvas ?: return false
        updateDisplayRect()
        if (displayRect.width() <= 0f || displayRect.height() <= 0f) return false
        val scaleX = photo.width / displayRect.width()
        val scaleY = photo.height / displayRect.height()
        val x = ((event.x - displayRect.left) * scaleX).coerceIn(0f, photo.width - 1f)
        val y = ((event.y - displayRect.top) * scaleY).coerceIn(0f, photo.height - 1f)
        val scale = (scaleX + scaleY) / 2f
        brush.strokeWidth = brushSize * scale
        eraserPaint.strokeWidth = brushSize * scale
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                if (!displayRect.contains(event.x, event.y)) return false
                path.reset()
                path.moveTo(x, y)
                targetCanvas.drawCircle(x, y, brush.strokeWidth / 2f,
                    if (eraser) eraserPaint else brush)
            }
            MotionEvent.ACTION_MOVE -> {
                path.lineTo(x, y)
                targetCanvas.drawPath(path, if (eraser) eraserPaint else brush)
                path.reset()
                path.moveTo(x, y)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> path.reset()
        }
        invalidate()
        return true
    }
}