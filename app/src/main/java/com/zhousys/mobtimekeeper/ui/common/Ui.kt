package com.zhousys.mobtimekeeper.ui.common

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import com.zhousys.mobtimekeeper.R

object Ui {

    fun dp(ctx: Context, v: Number): Int = (v.toFloat() * ctx.resources.displayMetrics.density).toInt()

    fun card(ctx: Context, padding: Int = 18, spacing: Int = 12): Pair<MaterialCardView, LinearLayout> {
        val c = MaterialCardView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 12) }
            radius = dp(ctx, 14).toFloat()
            strokeWidth = dp(ctx, 1)
            strokeColor = ctx.getColor(R.color.line)
            setCardBackgroundColor(ctx.getColor(R.color.card))
            cardElevation = 0f
            preventCornerOverlap = false
        }
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, padding), dp(ctx, padding), dp(ctx, padding), dp(ctx, padding))
        }
        c.addView(box, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        return c to box
    }

    fun label(
        ctx: Context, text: String, size: Float = 13f, bold: Boolean = false, color: Int = R.color.ink,
    ): TextView = TextView(ctx).apply {
        this.text = text
        textSize = size
        setTextColor(ctx.getColor(color))
        if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setLineSpacing(dp(ctx, 3).toFloat(), 1f)
    }

    fun hline(ctx: Context): View = View(ctx).apply {
        setBackgroundColor(ctx.getColor(R.color.line))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1)
        ).apply { topMargin = dp(ctx, 8); bottomMargin = dp(ctx, 8) }
    }

    fun vspace(ctx: Context, h: Int): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(ctx, h))
    }

    fun row(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun tag(ctx: Context, text: String, fg: Int = R.color.green_d, bg: Int = R.color.green_l): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(ctx.getColor(fg))
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 9).toFloat()
                setColor(ctx.getColor(bg))
            }
            setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3))
        }

    fun infoDot(ctx: Context, text: String): TextView = TextView(ctx).apply {
        this.text = "ⓘ"
        textSize = 13f
        setTextColor(ctx.getColor(R.color.muted))
        setPadding(dp(ctx, 6), dp(ctx, 2), dp(ctx, 6), dp(ctx, 2))
        setOnClickListener {
            androidx.appcompat.app.AlertDialog.Builder(ctx, R.style.Dialog_Keeper)
                .setMessage(text)
                .setPositiveButton("知道了", null)
                .show()
        }
    }

    fun primaryButton(ctx: Context, text: String, onClick: () -> Unit): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 13.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            cornerRadius = dp(ctx, 10).toFloat()
            setColor(ctx.getColor(R.color.green))
        }
        gravity = Gravity.CENTER
        setPadding(dp(ctx, 14), dp(ctx, 9), dp(ctx, 14), dp(ctx, 9))
        setOnClickListener { onClick() }
    }

    fun ghostButton(ctx: Context, text: String, onClick: () -> Unit): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 13f
        setTextColor(ctx.getColor(R.color.ink))
        background = GradientDrawable().apply {
            cornerRadius = dp(ctx, 10).toFloat()
            setColor(ctx.getColor(R.color.card))
            setStroke(dp(ctx, 1), ctx.getColor(R.color.line))
        }
        gravity = Gravity.CENTER
        setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
        setOnClickListener { onClick() }
    }

    fun linkButton(ctx: Context, text: String, color: Int = R.color.green_d, onClick: () -> Unit): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = 12.5f
            setTextColor(ctx.getColor(color))
            setPadding(dp(ctx, 7), dp(ctx, 5), dp(ctx, 7), dp(ctx, 5))
            setOnClickListener { onClick() }
        }

    fun chip(ctx: Context, text: String): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 12.5f
        setTextColor(ctx.getColor(R.color.muted))
        background = GradientDrawable().apply {
            cornerRadius = dp(ctx, 15).toFloat()
            setColor(ctx.getColor(R.color.page))
            setStroke(dp(ctx, 1), ctx.getColor(R.color.line))
        }
        setPadding(dp(ctx, 13), dp(ctx, 7), dp(ctx, 13), dp(ctx, 7))
    }

    fun paintChip(tv: TextView, on: Boolean) {
        val ctx = tv.context
        tv.setTextColor(ctx.getColor(if (on) R.color.green_d else R.color.muted))
        tv.background = GradientDrawable().apply {
            cornerRadius = dp(ctx, 15).toFloat()
            setColor(ctx.getColor(if (on) R.color.green_l else R.color.page))
            setStroke(dp(ctx, 1), ctx.getColor(if (on) R.color.green else R.color.line))
        }
        tv.setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
    }

    fun emptyCard(ctx: Context, text: String): MaterialCardView {
        val (c, box) = card(ctx, 30)
        box.addView(label(ctx, text, 12.5f, false, R.color.muted).apply {
            gravity = Gravity.CENTER
            setLineSpacing(dp(ctx, 4).toFloat(), 1f)
        })
        return c
    }
}
