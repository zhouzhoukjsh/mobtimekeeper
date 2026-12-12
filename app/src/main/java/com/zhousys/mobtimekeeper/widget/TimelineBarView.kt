package com.zhousys.mobtimekeeper.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

class TimelineBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var segments: List<com.zhousys.mobtimekeeper.data.Segment> = emptyList()
        set(v) {
            field = v
            invalidate()
        }
    var dayKey: String = ""
        set(v) {
            field = v
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 10 * density
        color = Color.parseColor("#687184")
    }
    private val trackTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 11 * density
    }
    private val rect = RectF()

    private val palette = listOf(
        "#16A05A", "#3EAE7A", "#5BC08E", "#79CEA1", "#96DBB5",
        "#2468E8", "#5B8DEF", "#8A5CF6", "#F59A18"
    )
    private val lockColor = Color.parseColor("#C0392B")
    private val idleColor = Color.parseColor("#8496AB")

    private fun colorFor(name: String): Int {
        if (name.isEmpty()) return Color.parseColor("#D8DFE8")
        var h = 0
        for (ch in name) h = (h * 131 + ch.code) % 9973
        return Color.parseColor(palette[h % palette.size])
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (108 * density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val baseW = maxOf(10f, w - 2)
        val barY = 30 * density
        val barH = 26 * density

        val startOfDay = dayStartMillis()
        val endOfDay = startOfDay + 86400_000L

        fun spanX(s: Long, e: Long): Pair<Float, Float>? {
            val ss = maxOf(s, startOfDay)
            val ee = minOf(e, endOfDay)
            if (ee <= ss) return null

            val dayMs = 86_400_000f
            return Pair(
                ((ss - startOfDay) / dayMs * baseW + 1),
                ((ee - startOfDay) / dayMs * baseW + 1)
            )
        }

        val idleSpans = mutableListOf<Pair<Float, Float>>()
        val lockSpans = mutableListOf<Pair<Float, Float>>()
        segments.forEach { seg ->
            val xs = spanX(seg.start, seg.end) ?: return@forEach
            when (seg.kind) {
                "idle" -> idleSpans.add(xs)
                "lock" -> lockSpans.add(xs)
            }
        }

        drawTrack(canvas, idleSpans, 22 * density, idleColor, baseW, "离开", true)
        drawTrack(canvas, lockSpans, 64 * density, lockColor, baseW, "锁机", false)

        paint.color = Color.parseColor("#F1F4F9")
        rect.set(1f, barY, 1 + baseW, barY + barH)
        canvas.drawRoundRect(rect, 7 * density, 7 * density, paint)

        canvas.save()
        canvas.clipRect(1f, barY, 1 + baseW, barY + barH)
        segments.forEach { seg ->
            val xs = spanX(seg.start, seg.end) ?: return@forEach
            val who = if (seg.app.isNotEmpty()) seg.app else if (seg.kind == "app") seg.label else ""
            paint.color = colorFor(who)
            canvas.drawRect(xs.first, barY, maxOf(xs.first + 1.2f, xs.second), barY + barH, paint)
        }
        canvas.restore()

        if (dayKey == com.zhousys.mobtimekeeper.data.todayKey()) {
            val cal = java.util.Calendar.getInstance()
            val elapsed = (cal.get(java.util.Calendar.HOUR_OF_DAY) * 3600 +
                    cal.get(java.util.Calendar.MINUTE) * 60 +
                    cal.get(java.util.Calendar.SECOND)) * 1000L
            val nx = elapsed / 86_400_000f * baseW + 1
            paint.color = Color.parseColor("#14213D")
            paint.strokeWidth = 1.5f * density
            canvas.drawLine(nx, barY - 4 * density, nx, barY + barH, paint)
        }

        val scaleY = 88 * density
        for (h in intArrayOf(0, 6, 12, 18, 24)) {
            val x = h / 24f * baseW + 1
            canvas.drawLine(x, scaleY, x, scaleY + 4 * density, textPaint)
        }
        for (h in intArrayOf(0, 6, 12, 18, 24)) {
            val x = h / 24f * baseW + 1
            val label = String.format("%02d:00", h)
            textPaint.textAlign = when (h) {
                0 -> Paint.Align.LEFT
                24 -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
            canvas.drawText(label, x, scaleY + 18 * density, textPaint)
        }
    }

    private fun drawTrack(
        canvas: Canvas, spans: List<Pair<Float, Float>>, y: Float, color: Int,
        baseW: Float, text: String, textAbove: Boolean,
    ) {
        val list = spans.filter { it.second - it.first >= 1f }
        if (list.isEmpty()) return
        val widest = list.indices.maxByOrNull { list[it].second - list[it].first } ?: 0

        paint.color = color
        paint.strokeWidth = 3 * density
        paint.strokeCap = Paint.Cap.BUTT
        var lastRight = -1e9f

        list.forEachIndexed { i, (x1, x2) ->
            canvas.drawLine(x1, y, maxOf(x1 + 1, x2), y, paint)
            paint.strokeWidth = 1.4f * density
            val tip = if (textAbove) y + 6 * density else y - 6 * density
            canvas.drawLine(x1, y, x1, tip, paint)
            canvas.drawLine(x2, y, x2, tip, paint)

            if (i != widest && x2 - x1 < 34) return@forEachIndexed
            val cx = (x1 + x2) / 2
            val textW = 52 * density
            var left = cx - textW / 2
            if (left < 2) left = 2f
            if (left + textW > baseW) left = baseW - textW
            if (left < lastRight + 4) return@forEachIndexed
            lastRight = left + textW

            trackTextPaint.color = color
            val ty = if (textAbove) y - 5 * density else y + 13 * density
            canvas.drawText(text, left + textW / 2, ty, trackTextPaint)
        }
        paint.strokeCap = Paint.Cap.ROUND
    }

    private fun dayStartMillis(): Long {
        val cal = java.util.Calendar.getInstance()
        if (dayKey.length == 10) {
            try {
                val parts = dayKey.split("-")
                cal.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
            } catch (e: Exception) {
            }
        }
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
