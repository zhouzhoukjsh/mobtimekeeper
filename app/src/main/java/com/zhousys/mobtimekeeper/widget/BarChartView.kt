package com.zhousys.mobtimekeeper.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

class BarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var data: List<Pair<String, Int>> = emptyList()
        set(v) {
            field = v
            invalidate()
        }
    var barColor = Color.parseColor("#16A05A")

    private val density = resources.displayMetrics.density
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 10 * density
        color = Color.parseColor("#687184")
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 11 * density
        color = Color.parseColor("#687184")
    }
    private val rect = RectF()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (160 * density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (data.isEmpty()) return
        val w = width.toFloat()
        val h = height.toFloat()
        val n = data.size
        val gap = 18 * density
        val slot = (w - 20 * density) / n
        val barW = maxOf(12 * density, minOf(46 * density, slot - gap))
        val totalW = n * barW + (n - 1) * gap
        val startX = (w - totalW) / 2
        val maxV = maxOf(1, data.maxOf { it.second })
        val topPad = 26 * density
        val bottom = 24 * density
        val plotH = h - topPad - bottom

        data.forEachIndexed { i, (name, value) ->
            val x = startX + i * (barW + gap)
            val bh = maxOf(3 * density, plotH * value / maxV)
            val y = topPad + plotH - bh
            val r = minOf(6 * density, barW / 2)
            barPaint.color = if (value == 0) Color.parseColor("#E9EEF5") else barColor
            rect.set(x, y, x + barW, y + bh)
            canvas.drawRoundRect(rect, r, r, barPaint)

            if (value > 0) {
                val txt = if (value >= 60) "${value / 60}m" else "<1m"
                canvas.drawText(txt, x + barW / 2, y - 6 * density, valuePaint)
            }
            canvas.drawText(name, x + barW / 2, h - bottom + 18 * density, labelPaint)
        }
    }
}
