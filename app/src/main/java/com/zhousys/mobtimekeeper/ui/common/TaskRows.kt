package com.zhousys.mobtimekeeper.ui.common

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.switchmaterial.SwitchMaterial
import com.zhousys.mobtimekeeper.R

object TaskRows {

    val weekNames = listOf("一", "二", "三", "四", "五", "六", "日")

    fun weekText(days: List<Int>): String {
        if (days.isEmpty() || days.size >= 7) return "每天"
        val sorted = days.sorted()
        if (sorted == listOf(0, 1, 2, 3, 4)) return "工作日"
        if (sorted == listOf(5, 6)) return "周末"
        return "周" + sorted.joinToString("、") { weekNames[it] }
    }

    fun timeRange(start: String, end: String, days: List<Int>): String =
        "$start — $end，${weekText(days)}"

    fun build(
        ctx: Context,
        title: String,
        desc: String,
        meta: String,
        enabled: Boolean,
        tagText: String = "",
        tagFg: Int = R.color.green_d,
        tagBg: Int = R.color.green_l,
        onToggle: (Boolean) -> Unit,
        actions: List<Triple<String, Int, () -> Unit>>,
    ): View {
        val d = ctx.resources.displayMetrics.density
        val card = MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * d).toInt() }
            radius = 14 * d
            strokeWidth = (1 * d).toInt()
            strokeColor = ctx.getColor(R.color.line)
            setCardBackgroundColor(ctx.getColor(R.color.card))
            cardElevation = 0f
            preventCornerOverlap = false
        }
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        }

        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val name = TextView(ctx).apply {
            text = title.ifEmpty { "未命名任务" }
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(ctx.getColor(R.color.ink))
            maxLines = 2
        }
        head.addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (tagText.isNotEmpty()) {
            head.addView(Ui.tag(ctx, tagText, tagFg, tagBg), LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (6 * d).toInt() })
        }

        val sw = SwitchMaterial(ctx).apply {
            isChecked = enabled
            setOnCheckedChangeListener { _, checked -> onToggle(checked) }
        }
        head.addView(sw)
        box.addView(head)

        box.addView(TextView(ctx).apply {
            text = desc
            textSize = 12f
            setTextColor(ctx.getColor(R.color.muted))
            setPadding(0, (5 * d).toInt(), 0, 0)
            setLineSpacing((3 * d).toFloat(), 1f)
        })

        box.addView(TextView(ctx).apply {
            text = meta
            textSize = 12f
            setTextColor(ctx.getColor(R.color.muted))
            setPadding(0, (3 * d).toInt(), 0, 0)
        })

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, (2 * d).toInt(), 0, 0)
        }
        actions.forEach { (text, color, action) ->
            row.addView(Ui.linkButton(ctx, text, color, action))
        }
        box.addView(row)
        card.addView(box)
        return card
    }
}
