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
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var photoBitmap: Bitmap? = null
    private var maskBitmap: Bitmap? = null
    private var maskCanvas: Canvas? = null

    private val drawPath = Path()
    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(135, 236, 72, 153)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 48f
    }

    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 48f
    }

    private val drawRect = RectF()
    private var isEraser = false

    fun setBrushMode(eraser: Boolean) {
        isEraser = eraser
    }

    fun setBrushSize(sizePx: Float) {
        val clamped = sizePx.coerceAtLeast(8f)
        maskPaint.strokeWidth = clamped
        eraserPaint.strokeWidth = clamped
    }

    fun setPhoto(bitmap: Bitmap) {
        photoBitmap = bitmap
        if (width > 0 && height > 0) {
            initMaskBitmap(width, height)
        }
        invalidate()
    }

    fun getPhotoBitmap(): Bitmap? = photoBitmap

    fun getMaskBitmap(): Bitmap? = maskBitmap

    private fun initMaskBitmap(w: Int, h: Int) {
        maskBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        maskCanvas = Canvas(maskBitmap!!)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && maskBitmap == null) {
            initMaskBitmap(w, h)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        photoBitmap?.let { bmp ->
            drawRect.set(0f, 0f, width.toFloat(), height.toFloat())
            canvas.drawBitmap(bmp, null, drawRect, null)
        }
        maskBitmap?.let { mask ->
            canvas.drawBitmap(mask, 0f, 0f, null)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (maskCanvas == null) return false
        val x = event.x
        val y = event.y

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                drawPath.moveTo(x, y)
            }
            MotionEvent.ACTION_MOVE -> {
                drawPath.lineTo(x, y)
                val paint = if (isEraser) eraserPaint else maskPaint
                maskCanvas?.drawPath(drawPath, paint)
                drawPath.reset()
                drawPath.moveTo(x, y)
            }
            MotionEvent.ACTION_UP -> {
                drawPath.reset()
            }
        }
        invalidate()
        return true
    }
}
