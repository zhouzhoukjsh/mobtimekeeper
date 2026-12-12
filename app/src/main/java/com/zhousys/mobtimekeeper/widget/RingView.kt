package com.zhousys.mobtimekeeper.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

class RingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var progress = 0f
        private set
    var mainText = "25:00"
        private set
    var subText = "点击开始"
        private set
    var caption = ""
        private set
    var modeColor = Color.parseColor("#16A05A")
        private set
    var trackColor = Color.parseColor("#EDF1F6")

    private val density = resources.displayMetrics.density
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = Color.parseColor("#14213D")
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.parseColor("#687184")
    }
    private val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = Color.parseColor("#0C7F43")
    }
    private val rect = RectF()

    fun setState(progress: Float, main: String, sub: String, color: Int? = null, caption: String = "") {
        this.progress = progress.coerceIn(0f, 1f)
        this.mainText = main
        this.subText = sub
        this.caption = caption
        if (color != null) modeColor = color
        invalidate()
    }

    fun setColors(track: Int, text: Int, sub: Int, captionColor: Int) {
        trackColor = track
        textPaint.color = text
        subPaint.color = sub
        captionPaint.color = captionColor
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = minOf(width, height).toFloat()
        val pad = 12 * density
        rect.set(pad, pad, width - pad, height - pad)

        ringPaint.strokeWidth = 13 * density
        ringPaint.strokeCap = Paint.Cap.ROUND
        ringPaint.color = trackColor
        canvas.drawArc(rect, 0f, 360f, false, ringPaint)

        if (progress > 0f) {
            ringPaint.color = modeColor
            canvas.drawArc(rect, -90f, 360f * progress, false, ringPaint)
        }

        textPaint.textSize = d * 0.19f
        canvas.drawText(mainText, width / 2f, height * 0.44f, textPaint)

        subPaint.textSize = 13 * density
        canvas.drawText(subText, width / 2f, height * 0.58f, subPaint)

        if (caption.isNotEmpty()) {
            captionPaint.textSize = 12 * density
            canvas.drawText(caption, width / 2f, height * 0.69f, captionPaint)
        }
    }
}
