package com.zhousys.mobtimekeeper.widget

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.zhousys.mobtimekeeper.data.fmtClock
import com.zhousys.mobtimekeeper.engine.Engine
import com.zhousys.mobtimekeeper.engine.Mode
import com.zhousys.mobtimekeeper.ui.MainActivity
import com.zhousys.mobtimekeeper.ui.lock.LockActivity
import kotlin.math.abs

class FloatWindow(private val ctx: Context) {

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var root: LinearLayout? = null
    private var large = false

    private val titleLb = TextView(ctx)
    private val line1 = TextView(ctx)
    private val line2 = TextView(ctx)
    private val btnRow = LinearLayout(ctx)
    private val btnResume: TextView
    private val btnNow: TextView
    private val btnBack: TextView

    private val density = ctx.resources.displayMetrics.density
    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START

        x = (ctx.resources.displayMetrics.widthPixels - 190 * density).toInt()
        y = (ctx.resources.displayMetrics.heightPixels - 150 * density).toInt()
    }

    init {
        titleLb.apply {
            textSize = 10f
            setTextColor(Color.parseColor("#8FD3AF"))
        }
        line1.apply {
            textSize = 16f
            setTextColor(Color.parseColor("#E8F1EC"))
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        line2.apply {
            textSize = 11f
            setTextColor(Color.parseColor("#A9C7B7"))
            visibility = View.GONE
        }
        btnRow.apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            setPadding(0, dp(6), 0, 0)
        }
        btnResume = smallButton("继续专注") {
            val (_, msg) = Engine.resumeFromRest()
            android.widget.Toast.makeText(ctx, msg.ifEmpty { "现在不在休息中" }, android.widget.Toast.LENGTH_SHORT).show()
            update()
        }
        btnNow = smallButton("现在执行") {
            if (Engine.runPendingPomodoro()) {
                android.widget.Toast.makeText(ctx, "定时番茄已开始", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                android.widget.Toast.makeText(ctx, "已经开始不了了，先结束手上的任务", android.widget.Toast.LENGTH_SHORT).show()
            }
            update()
        }
        val btnDelay = smallButton("延时 10 分钟") {
            Engine.snoozePendingPomodoro(10)
            android.widget.Toast.makeText(ctx, "10 分钟后我再提醒你", android.widget.Toast.LENGTH_SHORT).show()
            update()
        }

        btnBack = smallButton("回到锁机页") {
            Engine.cancelBypass()
            try {
                ctx.startActivity(
                    Intent(ctx, LockActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                )
            } catch (e: Exception) {
            }
            update()
        }
        btnRow.addView(btnResume)
        btnRow.addView(btnNow)
        btnRow.addView(btnDelay)
        btnRow.addView(btnBack)
    }

    private fun dp(v: Int) = (v * density).toInt()

    private fun smallButton(text: String, onClick: () -> Unit): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 11f
        setTextColor(Color.parseColor("#D5E4DA"))
        background = GradientDrawable().apply {
            cornerRadius = 8 * density
            setColor(Color.parseColor("#1FFFFFFF"))
            setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        }
        setPadding(dp(9), dp(5), dp(9), dp(5))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(6) }
        setOnClickListener { onClick() }
    }

    fun canShow(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(ctx)

    @SuppressLint("ClickableViewAccessibility")
    fun attach() {
        if (root != null || !canShow()) return

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = 14 * density
                setColor(Color.argb(238, 16, 40, 30))
                setStroke(dp(1), Color.parseColor("#1AFFFFFF"))
            }
        }
        box.addView(titleLb)
        box.addView(line1)
        box.addView(line2)
        box.addView(btnRow)

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        box.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY
                    startX = params.x; startY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downX
                    val dy = ev.rawY - downY
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    params.x = (startX + dx).toInt()
                    params.y = (startY + dy).toInt()
                    try {
                        wm.updateViewLayout(box, params)
                    } catch (e: Exception) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) setLarge(!large)
                    true
                }
                else -> false
            }
        }

        try {
            wm.addView(box, params)
            root = box
            update()
        } catch (e: Exception) {
            root = null
        }
    }

    fun detach() {
        root?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
            }
        }
        root = null
    }

    private fun setLarge(v: Boolean) {
        large = v
        titleLb.visibility = if (v) View.VISIBLE else View.VISIBLE
        line2.visibility = if (v) View.VISIBLE else View.GONE
        update()
    }

    fun update() {
        val box = root ?: return
        if (!Settings.canDrawOverlays(ctx)) {
            detach()
            return
        }

        var title = ""
        var l1 = ""
        var l2 = ""
        var showResume = false
        var showNow = false
        var showBack = false
        var hide = false

        when {
            Engine.mode == Mode.REST -> {
                val rem = Engine.restRemaining()
                title = "休息中，不锁屏"
                l1 = "休息 ${fmtClock(rem)}"
                l2 = if (Engine.hasRestPool()) "休息额度还剩 ${Engine.restPoolMinutes()} 分钟"
                else "到点自动进入下一个工作段"
                showResume = !Engine.restManual
            }
            Engine.lock != null -> {
                val l = Engine.lock!!
                if (!Engine.bypass) {
                    hide = true
                } else {
                    title = l.name.take(14)
                    l1 = if (l.reason == Engine.REASON_FOCUS) "专注 ${fmtClock(Engine.focusRemaining())}"
                    else {
                        val rem = Engine.lockRemaining()
                        if (rem > 0) "锁机 ${fmtClock(rem)}" else "锁机中"
                    }
                    l2 = "当前是白名单程序，剩余时间照跑"
                    showBack = true
                }
            }
            Engine.pendingPrompt != null -> {
                val t = Engine.pendingPrompt!!
                title = "定时番茄，${t.name.take(12)}"
                l1 = "现在开始吗？"
                l2 = "超过时段没处理就自动取消"
                showNow = true
            }
            Engine.mode == Mode.FOCUS -> {
                title = "专注中"
                l1 = fmtClock(Engine.focusRemaining())
                l2 = "专注结束才会解锁"
            }
            else -> {
                val soon = Engine.sleepSoon(60)
                val items = Engine.statuses()
                if (soon != null) {
                    title = "即将锁机，${soon.first.take(10)}"
                    l1 = "${fmtClock(soon.second)} 后锁机"
                    l2 = "保存一下手上的东西，到点会全屏锁机"
                } else if (items.isNotEmpty()) {
                    val first = items.first()
                    title = if (items.size == 1) first.kind else "时间控制中，${items.size} 个任务"
                    l1 = "${first.name.take(10)} ${fmtClock(first.left)}"
                    l2 = if (first.paused.isNotEmpty()) "计时已暂停，${first.paused}"
                    else if (items.size == 1) first.desc else "按剩余时间从少到多"
                } else {
                    hide = true
                }
            }
        }

        if (hide) {
            box.visibility = View.GONE
            return
        }
        box.visibility = View.VISIBLE
        titleLb.text = title
        line1.text = l1
        line2.text = l2
        btnResume.visibility = if (showResume && large) View.VISIBLE else View.GONE
        btnNow.visibility = if (showNow && large) View.VISIBLE else View.GONE
        btnBack.visibility = if (showBack && large) View.VISIBLE else View.GONE
        btnRow.visibility = if (large && (showResume || showNow || showBack)) View.VISIBLE else View.GONE

        btnRow.getChildAt(2)?.visibility = if (showNow && large) View.VISIBLE else View.GONE
        line2.visibility = if (large) View.VISIBLE else View.GONE
    }

    fun openMain() {
        try {
            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
        }
    }
}
