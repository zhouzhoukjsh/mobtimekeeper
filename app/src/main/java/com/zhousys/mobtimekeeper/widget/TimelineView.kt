package com.zhousys.mobtimekeeper.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.zhousys.mobtimekeeper.data.Segment
import java.util.Calendar

class TimelineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var segments: List<Segment> = emptyList()
        set(v) {
            field = v
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 9.5f * density
        color = Color.parseColor("#9AA4B5")
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()

    private val colors = mapOf(
        "app" to Color.parseColor("#16A05A"),
        "lock" to Color.parseColor("#EF4B43"),
        "idle" to Color.parseColor("#CBD3E0"),
    )

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (44 * density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val h = 18 * density
        val top = 0f

        paint.color = Color.parseColor("#EDF1F7")
        rect.set(0f, top, width.toFloat(), top + h)
        canvas.drawRoundRect(rect, 4 * density, 4 * density, paint)

        val dayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val dayLen = 24 * 3600 * 1000f

        segments.forEach { s ->
            val x1 = ((s.start - dayStart) / dayLen * width).coerceIn(0f, width.toFloat())
            val x2 = ((s.end - dayStart) / dayLen * width).coerceIn(0f, width.toFloat())
            if (x2 - x1 < 1f) return@forEach
            paint.color = colors[s.kind] ?: colors["app"]!!
            rect.set(x1, top, x2, top + h)
            canvas.drawRect(rect, paint)
        }

        for (h2 in listOf(6, 12, 18)) {
            val x = width * (h2 / 24f)
            canvas.drawText(String.format("%02d:00", h2), x, top + h + 14 * density, tickPaint)
        }
    }
}
