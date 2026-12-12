package com.zhousys.mobtimekeeper.widget

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import com.zhousys.mobtimekeeper.R

class StatTileView(context: Context, title: String, value: String = "0", accent: Int) :
    MaterialCardView(context) {

    private val density = resources.displayMetrics.density
    private val valueLb = TextView(context).apply {
        text = value
        textSize = 22f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(accent)
    }
    private val titleLb = TextView(context).apply {
        text = title
        textSize = 12f
        setTextColor(context.getColor(R.color.muted))
    }

    init {
        radius = 14 * density
        strokeWidth = (1 * density).toInt()
        strokeColor = context.getColor(R.color.line)
        setCardBackgroundColor(context.getColor(R.color.card))
        cardElevation = 0f
        preventCornerOverlap = false
        layoutParams = LinearLayout.LayoutParams(0, (84 * density).toInt(), 1f)

        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((16 * density).toInt(), (12 * density).toInt(),
                (16 * density).toInt(), (12 * density).toInt())
        }
        box.addView(valueLb)
        box.addView(titleLb)
        addView(box)
    }

    fun setValue(v: String) {
        valueLb.text = v
    }
}
