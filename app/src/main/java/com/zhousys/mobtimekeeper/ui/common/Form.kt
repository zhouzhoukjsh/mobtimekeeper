package com.zhousys.mobtimekeeper.ui.common

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.zhousys.mobtimekeeper.R

object Form {

    private fun dp(ctx: Context, v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    fun column(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    fun row(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = android.view.Gravity.CENTER_VERTICAL
    }

    fun text(ctx: Context, s: String, size: Float = 13f, color: Int = R.color.ink): TextView =
        TextView(ctx).apply {
            text = s
            textSize = size
            setTextColor(ctx.getColor(color))
        }

    fun hint(ctx: Context, s: String): TextView = TextView(ctx).apply {
        text = s
        textSize = 11f
        setTextColor(ctx.getColor(R.color.muted))
        setPadding(0, dp(ctx, 4), 0, 0)
    }

    fun sectionTitle(ctx: Context, s: String): TextView = TextView(ctx).apply {
        text = s
        textSize = 13f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(ctx.getColor(R.color.ink))
        setPadding(0, dp(ctx, 14), 0, dp(ctx, 6))
    }

    fun pill(ctx: Context, s: String): TextView = TextView(ctx).apply {
        text = s
        textSize = 13f
        setTextColor(ctx.getColor(R.color.ink))
        setBackgroundResource(R.drawable.bg_input)
        setPadding(dp(ctx, 10), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6))
        isClickable = true
        isFocusable = true
    }

    fun edit(ctx: Context, value: String, hintText: String = ""): EditText = EditText(ctx).apply {
        setText(value)
        hint = hintText
        textSize = 14f
        setTextColor(ctx.getColor(R.color.ink))
        setHintTextColor(ctx.getColor(R.color.muted))
        setBackgroundResource(R.drawable.bg_input)
        inputType = InputType.TYPE_CLASS_TEXT
        setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
        maxLines = 1
        setSingleLine()
    }

    fun space(ctx: Context, h: Int = 8): View = View(ctx).apply {
        layoutParams = ViewGroup.LayoutParams(dp(ctx, h), 1)
    }

    fun gap(ctx: Context, h: Int = 10): View = View(ctx).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, h)
        )
    }

    fun add(parent: LinearLayout, child: View) {
        parent.addView(child)
    }

    fun addRow(parent: LinearLayout, vararg children: View) {
        val r = row(parent.context)
        children.forEach { r.addView(it) }
        parent.addView(r)
    }

    fun flex(v: View) {
        v.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    }

    fun marginStart(ctx: Context, v: View, dp: Int) {
        (v.layoutParams as? LinearLayout.LayoutParams)?.let {
            it.marginStart = dp(ctx, dp)
            v.layoutParams = it
        } ?: run {
            v.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(ctx, dp) }
        }
    }
}
