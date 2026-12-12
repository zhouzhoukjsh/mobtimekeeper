package com.zhousys.mobtimekeeper.widget

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.zhousys.mobtimekeeper.R
import com.zhousys.mobtimekeeper.data.Store
import com.zhousys.mobtimekeeper.data.fmtClock
import com.zhousys.mobtimekeeper.databinding.ActivityLockBinding
import com.zhousys.mobtimekeeper.engine.Engine
import com.zhousys.mobtimekeeper.engine.Mode
import com.zhousys.mobtimekeeper.engine.PomoKind
import com.zhousys.mobtimekeeper.platform.Foreground
import com.zhousys.mobtimekeeper.platform.resolvePackage
import kotlin.math.max
import kotlin.math.min

class LockOverlay(private val ctx: Context) {

    private val themed = ContextThemeWrapper(ctx, R.style.Theme_Keeper_Lock)
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val density = ctx.resources.displayMetrics.density

    private var root: View? = null
    private var sheet: View? = null
    private var b: ActivityLockBinding? = null

    private val ticker = object : Runnable {
        override fun run() {
            update()
            handler.postDelayed(this, 500)
        }
    }

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        overlayType(),
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

    private fun dp(v: Number) = (v.toFloat() * density).toInt()

    fun isShowing(): Boolean = root != null

    fun canShow(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(ctx)

    fun show() {
        if (root != null || !canShow()) return
        if (Engine.lock == null) return

        try {
            val binding = ActivityLockBinding.inflate(LayoutInflater.from(themed))

            val wPx = ctx.resources.displayMetrics.widthPixels
            val ringSize = minOf((wPx * 0.58f).toInt(), dp(280))
            binding.lockRing.layoutParams = binding.lockRing.layoutParams.apply {
                width = ringSize
                height = ringSize
            }
            binding.lockRing.setColors(
                Color.parseColor("#1AFFFFFF"),
                Color.parseColor("#EAF7F0"),
                Color.parseColor("#7FA893"),
                Color.parseColor("#7FA893"),
            )

            binding.lockMotto.text =
                if (Store.settings.motto.isNotEmpty()) "“${Store.settings.motto}”" else ""

            binding.btnSkip.setOnClickListener { askSkip() }
            binding.btnWhitelist.setOnClickListener { askWhitelist() }
            binding.btnPanic.setOnClickListener { askPanic() }
            binding.btnRest.setOnClickListener { askRest() }
            binding.btnEndCountup.setOnClickListener {
                val minutes = Engine.stopFocus(true)
                toast("正计时结束，记录 $minutes 分钟")
                hide()
            }

            wm.addView(binding.root, params)
            b = binding
            root = binding.root
            update()
            handler.removeCallbacks(ticker)
            handler.post(ticker)
        } catch (e: Exception) {
            root = null
            b = null
        }
    }

    fun hide() {
        handler.removeCallbacks(ticker)
        closeSheet()
        root?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
            }
        }
        root = null
        b = null
    }

    fun update() {
        val binding = b ?: return
        val lock = Engine.lock
        if (lock == null || !Engine.lockCovering) {
            hide()
            return
        }

        binding.lockName.text = lock.name
        binding.lockReason.text = when (lock.reason) {
            Engine.REASON_FOCUS -> "专注中，把注意力收回来"
            Engine.REASON_SLEEP -> "长专注，到点该休息了"
            Engine.REASON_SUPERVISE -> "玩机时间控制，休息一下"
            Engine.REASON_APP -> "应用时间控制，这个应用用得够久了"
            else -> "锁机中"
        }

        if (lock.reason == Engine.REASON_FOCUS) {
            val rem = Engine.focusRemaining()
            val total = max(1, Engine.focusTotalLen())
            val countup = isCountup()
            val label = when {
                countup -> "已经专注"
                Engine.plan?.kind == PomoKind.TOTAL_MANUAL && (Engine.plan?.span ?: 0) > 0 -> "整场剩余"
                else -> "专注剩余"
            }
            binding.lockRing.setState(
                if (countup) 0f else max(0f, min(1f, 1f - rem.toFloat() / total)),
                fmtClock(rem), label, Color.parseColor("#16A05A")
            )
        } else {
            val rem = Engine.lockRemaining()
            if (lock.until <= 0) {
                binding.lockRing.setState(
                    0f, if (rem > 0) fmtClock(rem) else "进行中",
                    "按应急键可退出", Color.parseColor("#16A05A")
                )
            } else {
                val total = max(1L, (lock.until - lock.start) / 1000)
                binding.lockRing.setState(
                    (rem.toFloat() / total).coerceIn(0f, 1f),
                    if (rem > 0) fmtClock(rem) else "已结束",
                    "剩余锁机时间", Color.parseColor("#16A05A")
                )
            }
        }

        val countup = isCountup()
        val allowSkip = !Store.settings.strict
        binding.btnSkip.visibility = if (allowSkip && !countup) View.VISIBLE else View.GONE
        binding.btnSkip.text = "使用 ${Store.settings.skipCost} 积分跳过"
        binding.btnEndCountup.visibility = if (countup) View.VISIBLE else View.GONE

        val hasPool = Engine.hasRestPool() && Engine.mode == Mode.FOCUS
        if (hasPool) {
            val left = Engine.restPoolMinutes()
            binding.btnRest.visibility = View.VISIBLE
            binding.btnRest.text = if (left > 0) "休息 $left 分钟" else "休息，额度不足"
            binding.btnRest.alpha = if (left > 0) 1f else 0.4f
            binding.btnRest.isEnabled = left > 0
        } else {
            binding.btnRest.visibility = View.GONE
        }
    }

    private fun isCountup(): Boolean =
        Engine.mode == Mode.FOCUS && Engine.plan?.kind == PomoKind.COUNTUP

    private fun askSkip() {
        val cost = Store.settings.skipCost
        if (Store.profile.points < cost) {
            toast("积分不足，结束这一轮才能退出")
            return
        }
        confirm(
            "跳过这次锁机",
            "要消耗 $cost 积分才能跳过「${Engine.lock?.name}」。番茄被跳过之后可以在番茄页恢复，恢复会退回 ${max(0, cost - 1)} 分。",
            "花 $cost 积分跳过"
        ) {
            val (ok, msg) = Engine.trySkipLock()
            toast(msg)
            if (ok) hide()
        }
    }

    private fun askRest() {
        val pool = Engine.restPoolMinutes()
        if (pool <= 0) {
            toast("休息额度还不够，再专注一会儿就能攒到")
            return
        }
        val values = (1..min(30, pool)).toList()
        pick("休息几分钟（现在可以休息 $pool 分钟）", values.map { "$it 分钟" }) { idx ->
            val (_, msg) = Engine.takeRest(values[idx])
            toast(msg)
        }
    }

    private fun askWhitelist() {
        val entries = whitelistEntries()
        if (entries.isEmpty()) {
            toast("白名单还是空的，先到「我的 → 锁机白名单」里添加要放行的应用")
            return
        }
        val items = mutableListOf("回到桌面")
        items.addAll(entries.map { it.second })

        pick("切换到白名单程序", items) { idx ->
            Engine.holdBypass(10)
            if (idx == 0) {

                try {
                    ctx.startActivity(
                        Intent(Intent.ACTION_MAIN)
                            .addCategory(Intent.CATEGORY_HOME)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (e: Exception) {
                }
                hide()
                return@pick
            }
            val (pkg, label) = entries[idx - 1]
            val launch = ctx.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    ctx.startActivity(launch)
                } catch (e: Exception) {
                    toast("打不开「$label」")
                }
            } else {
                toast("打不开「$label」")
            }
            hide()
        }
    }

    private fun askPanic() {
        confirm(
            "应急退出",
            "应急退出会直接解除锁机，并记一次违约（-5 积分）。真的要用吗？",
            "确认退出"
        ) {
            val name = Engine.forceUnlock(5)
            toast("已应急退出「$name」，记一次违约（-5 积分）")
            hide()
        }
    }

    private fun whitelistEntries(): List<Pair<String, String>> {
        val out = LinkedHashMap<String, String>()
        Store.settings.whitelist.forEach { item ->
            if (item.contains(".")) {
                out[item] = Foreground.labelOf(item)
            } else {
                val pkg = resolvePackage(item)
                if (pkg != item && pkg.contains(".")) out[pkg] = item
            }
        }
        return out.map { it.key to it.value }
    }

    private fun confirm(title: String, body: String, okText: String, onOk: () -> Unit) {
        val card = card(title)
        card.addView(bodyText(body))
        card.addView(buttonRow("取消", okText) { ok ->
            closeSheet()
            if (ok) onOk()
        })
        addSheet(card)
    }

    private fun pick(title: String, items: List<String>, onPick: (Int) -> Unit) {
        val card = card(title)
        val list = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL }
        items.forEachIndexed { i, s ->
            list.addView(TextView(themed).apply {
                text = s
                textSize = 14f
                setTextColor(Color.parseColor("#14213D"))
                setPadding(0, dp(12), 0, dp(12))
                setOnClickListener {
                    closeSheet()
                    onPick(i)
                }
            })
        }
        card.addView(ScrollView(themed).apply {
            addView(list)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(300)
            )
        })
        card.addView(buttonRow("取消", null) { closeSheet() })
        addSheet(card)
    }

    private fun card(title: String): LinearLayout = LinearLayout(themed).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(16), dp(18), dp(12))
        background = GradientDrawable().apply {
            cornerRadius = 18 * density
            setColor(Color.WHITE)
        }
        addView(TextView(themed).apply {
            text = title
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.parseColor("#14213D"))
            setPadding(0, 0, 0, dp(8))
        })
    }

    private fun bodyText(body: String): TextView = TextView(themed).apply {
        text = body
        textSize = 13f
        setTextColor(Color.parseColor("#687184"))
        setLineSpacing(dp(3).toFloat(), 1f)
        setPadding(0, 0, 0, dp(12))
    }

    private fun buttonRow(cancel: String, ok: String?, onResult: (Boolean) -> Unit): LinearLayout =
        LinearLayout(themed).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(4), 0, 0)
            addView(TextView(themed).apply {
                text = cancel
                textSize = 14f
                setTextColor(Color.parseColor("#687184"))
                setPadding(dp(12), dp(10), dp(12), dp(10))
                setOnClickListener { onResult(false) }
            })
            if (ok != null) {
                addView(TextView(themed).apply {
                    text = ok
                    textSize = 14f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    setTextColor(Color.parseColor("#C0392B"))
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    setOnClickListener { onResult(true) }
                })
            }
        }

    private fun addSheet(card: View) {
        closeSheet()
        val wrap = FrameLayout(themed).apply {
            setBackgroundColor(Color.parseColor("#99000000"))

            setOnClickListener { closeSheet() }
            card.setOnClickListener { }
            addView(card, FrameLayout.LayoutParams(
                min(dp(320), (ctx.resources.displayMetrics.widthPixels * 0.86f).toInt()),
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ))
        }
        try {
            wm.addView(wrap, WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ))
            sheet = wrap
        } catch (e: Exception) {
        }
    }

    private fun closeSheet() {
        sheet?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
            }
        }
        sheet = null
    }

    private fun toast(msg: String) {
        try {
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
        }
    }
}
