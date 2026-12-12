package com.zhousys.mobtimekeeper.ui.lock

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.zhousys.mobtimekeeper.KeeperApp
import com.zhousys.mobtimekeeper.R
import com.zhousys.mobtimekeeper.data.Store
import com.zhousys.mobtimekeeper.data.fmtClock
import com.zhousys.mobtimekeeper.databinding.ActivityLockBinding
import com.zhousys.mobtimekeeper.engine.Engine
import com.zhousys.mobtimekeeper.engine.Mode
import com.zhousys.mobtimekeeper.engine.PomoKind
import com.zhousys.mobtimekeeper.platform.Foreground
import com.zhousys.mobtimekeeper.platform.resolvePackage
import com.zhousys.mobtimekeeper.ui.common.CommonDialogs
import kotlin.math.max
import kotlin.math.min

object LockGate {
    var alive = false

    var lastCreateTs = 0L
}

class LockActivity : AppCompatActivity() {

    private lateinit var b: ActivityLockBinding
    private val handler = Handler(Looper.getMainLooper())
    private var totalLen = 0L

    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 400)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val now = System.currentTimeMillis()
        if (LockGate.alive || now - LockGate.lastCreateTs < 1500) {
            finish()
            return
        }
        LockGate.lastCreateTs = now
        KeeperApp.ensure(this)
        b = ActivityLockBinding.inflate(layoutInflater)
        setContentView(b.root)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {

            }
        })

        val density = resources.displayMetrics.density
        val ringSize = minOf(
            (resources.displayMetrics.widthPixels * 0.58f).toInt(),
            (280 * density).toInt()
        )
        b.lockRing.layoutParams = b.lockRing.layoutParams.apply {
            width = ringSize
            height = ringSize
        }

        b.lockRing.setColors(
            Color.parseColor("#1AFFFFFF"),
            Color.parseColor("#EAF7F0"),
            Color.parseColor("#7FA893"),
            Color.parseColor("#7FA893"),
        )

        val lock = Engine.lock
        if (lock == null) {
            finish()
            return
        }
        totalLen = if (lock.until > 0) (lock.until - lock.start) / 1000 else 0

        b.lockMotto.text = if (Store.settings.motto.isNotEmpty()) "“${Store.settings.motto}”" else ""

        val hasOverlay = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M ||
                android.provider.Settings.canDrawOverlays(this)
        if (!hasOverlay) {
            b.lockFooter.visibility = View.VISIBLE
            b.lockFooter.text = "没开「显示在其他应用上层」权限：按 Home 键后锁屏就盖不回来了"
            b.lockFooter.setOnClickListener {
                try {
                    startActivity(
                        Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:$packageName"))
                    )
                } catch (e: Exception) {
                }
            }
        }

        b.btnSkip.setOnClickListener { askSkip() }
        b.btnWhitelist.setOnClickListener { askWhitelist() }
        b.btnPanic.setOnClickListener { askPanic() }
        b.btnRest.setOnClickListener { askRest() }
        b.btnEndCountup.setOnClickListener {
            val minutes = Engine.stopFocus(true)
            Toast.makeText(this, "正计时结束，记录 $minutes 分钟", Toast.LENGTH_SHORT).show()
            finish()
        }

        refresh()
        handler.post(ticker)
    }

    private fun isCountup(): Boolean =
        Engine.mode == Mode.FOCUS && Engine.plan?.kind == PomoKind.COUNTUP

    private fun refresh() {
        val lock = Engine.lock
        if (lock == null) {
            finish()
            return
        }
        if (!Engine.lockCovering) {
            finish()
            return
        }

        b.lockName.text = lock.name
        b.lockReason.text = when (lock.reason) {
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
            b.lockRing.setState(
                if (countup) 0f else max(0f, min(1f, 1f - rem.toFloat() / total)),
                fmtClock(rem), label, Color.parseColor("#16A05A")
            )
        } else {
            val rem = Engine.lockRemaining()
            if (lock.until <= 0) {
                b.lockRing.setState(0f, if (rem > 0) fmtClock(rem) else "进行中",
                    "按应急键可退出", Color.parseColor("#16A05A"))
            } else {
                val total = max(1L, (lock.until - lock.start) / 1000)
                b.lockRing.setState(
                    (rem.toFloat() / total).coerceIn(0f, 1f),
                    if (rem > 0) fmtClock(rem) else "已结束",
                    "剩余锁机时间", Color.parseColor("#16A05A")
                )
            }
        }

        val countup = isCountup()
        val allowSkip = !Store.settings.strict
        b.btnSkip.visibility = if (allowSkip && !countup) View.VISIBLE else View.GONE
        b.btnSkip.text = "使用 ${Store.settings.skipCost} 积分跳过"
        b.btnEndCountup.visibility = if (countup) View.VISIBLE else View.GONE

        val hasPool = Engine.hasRestPool() && Engine.mode == Mode.FOCUS
        if (hasPool) {
            val left = Engine.restPoolMinutes()
            b.btnRest.visibility = View.VISIBLE
            b.btnRest.text = if (left > 0) "休息 $left 分钟" else "休息，额度不足"
            b.btnRest.alpha = if (left > 0) 1f else 0.4f
            b.btnRest.isEnabled = left > 0
        } else {
            b.btnRest.visibility = View.GONE
        }
    }

    private fun askSkip() {
        val cost = Store.settings.skipCost
        if (Store.profile.points < cost) {
            Toast.makeText(this, "积分不足，结束这一轮才能退出", Toast.LENGTH_SHORT).show()
            return
        }
        CommonDialogs.confirm(
            this, "跳过这次锁机",
            "要消耗 $cost 积分才能跳过「${Engine.lock?.name}」。番茄被跳过之后可以在番茄页恢复，恢复会退回 ${max(0, cost - 1)} 分。",
            okText = "花 $cost 积分跳过", danger = true
        ) {
            val (ok, msg) = Engine.trySkipLock()
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            if (ok) finish()
        }
    }

    private fun askRest() {
        val pool = Engine.restPoolMinutes()
        if (pool <= 0) {
            Toast.makeText(this, "休息额度还不够，再专注一会儿就能攒到", Toast.LENGTH_SHORT).show()
            return
        }
        CommonDialogs.pickNumber(this, "休息几分钟（现在可以休息 $pool 分钟）", 1, pool, min(5, pool), "分钟") {
            val (_, msg) = Engine.takeRest(it)
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun askWhitelist() {
        val entries = whitelistEntries()
        if (entries.isEmpty()) {
            Toast.makeText(this, "白名单还是空的，先到「我的 → 锁机白名单」里添加要放行的应用",
                Toast.LENGTH_LONG).show()
            return
        }
        val items = mutableListOf("回到桌面")
        items.addAll(entries.map { it.second })

        CommonDialogs.pickOne(this, "切换到白名单程序", items) { idx ->

            Engine.holdBypass(10)
            if (idx == 0) {

                try {
                    startActivity(
                        Intent(Intent.ACTION_MAIN)
                            .addCategory(Intent.CATEGORY_HOME)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (e: Exception) {
                }
                finish()
                return@pickOne
            }
            val (pkg, label) = entries[idx - 1]
            val launch = packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    startActivity(launch)
                } catch (e: Exception) {
                    Toast.makeText(this, "打不开「$label」", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "打不开「$label」", Toast.LENGTH_SHORT).show()
            }
            finish()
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

    private fun askPanic() {
        CommonDialogs.confirm(
            this, "应急退出",
            "应急退出会直接解除锁机，并记一次违约（-5 积分）。真的要用吗？",
            okText = "确认退出", danger = true
        ) {
            val name = Engine.forceUnlock(5)
            Toast.makeText(this, "已应急退出「$name」，记一次违约（-5 积分）", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        LockGate.alive = true
        if (Engine.lock == null) finish()
    }

    override fun onPause() {
        LockGate.alive = false
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        LockGate.alive = false
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            WindowInsetsControllerCompat(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}
