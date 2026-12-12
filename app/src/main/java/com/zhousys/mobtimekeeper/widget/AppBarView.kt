package com.zhousys.mobtimekeeper.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

class AppBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var appName = ""
        private set
    var seconds = 0
        private set
    var ratio = 0.02f
        private set
    var color = Color.parseColor("#16A05A")
        private set

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 12 * density
        color = Color.parseColor("#14213D")
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 12 * density
        color = Color.parseColor("#687184")
        textAlign = Paint.Align.RIGHT
    }
    private val rect = RectF()

    fun setData(name: String, sec: Int, r: Float, c: Int) {
        appName = name
        seconds = sec
        ratio = r.coerceIn(0.02f, 1f)
        color = c
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (38 * density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val barH = 22 * density
        val top = (height - barH) / 2

        paint.color = Color.parseColor("#F2F5F9")
        rect.set(0f, top, w, top + barH)
        canvas.drawRoundRect(rect, 6 * density, 6 * density, paint)

        paint.color = Color.argb(52, Color.red(color), Color.green(color), Color.blue(color))
        rect.set(0f, top, maxOf(4 * density, w * ratio), top + barH)
        canvas.drawRoundRect(rect, 6 * density, 6 * density, paint)

        val cy = height / 2f
        canvas.drawText(appName, 12 * density, cy - (textPaint.descent() + textPaint.ascent()) / 2, textPaint)

        val mins = seconds / 60
        val txt = if (mins > 0) "$mins 分钟" else "$seconds 秒"
        canvas.drawText(txt, w - 12 * density, cy - (valuePaint.descent() + valuePaint.ascent()) / 2, valuePaint)
    }
}
