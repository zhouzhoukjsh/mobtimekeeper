package com.zhousys.mobtimekeeper.ui.pomodoro

import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.switchmaterial.SwitchMaterial
import com.zhousys.mobtimekeeper.R
import com.zhousys.mobtimekeeper.data.Round
import com.zhousys.mobtimekeeper.data.Store
import com.zhousys.mobtimekeeper.data.Task
import com.zhousys.mobtimekeeper.data.fmtClock
import com.zhousys.mobtimekeeper.data.fmtHm
import com.zhousys.mobtimekeeper.data.inWindow
import com.zhousys.mobtimekeeper.data.todayKey
import com.zhousys.mobtimekeeper.databinding.FragmentPomodoroBinding
import com.zhousys.mobtimekeeper.engine.Engine
import com.zhousys.mobtimekeeper.engine.Mode
import com.zhousys.mobtimekeeper.engine.PomoKind
import com.zhousys.mobtimekeeper.ui.common.CommonDialogs
import com.zhousys.mobtimekeeper.ui.common.TaskEditor
import com.zhousys.mobtimekeeper.ui.common.TaskRows
import com.zhousys.mobtimekeeper.ui.common.Ui
import com.zhousys.mobtimekeeper.widget.StatTileView
import java.util.Date
import kotlin.math.max
import kotlin.math.min

class PomodoroFragment : Fragment(R.layout.fragment_pomodoro) {

    private var _b: FragmentPomodoroBinding? = null
    private val b get() = _b!!

    private val modes = listOf(
        PomoKind.CUSTOM, PomoKind.CYCLE, PomoKind.TOTAL_MANUAL, PomoKind.TOTAL_FIXED
    )
    private var modeIndex = 0
    private val rounds = mutableListOf(Round(25, 5), Round(25, 5))
    private var planSig: Any? = null
    private var warnedOverlay = false
    private var recordSig: Any? = null

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 500)
        }
    }

    private lateinit var tilePomo: StatTileView
    private lateinit var tileFocus: StatTileView
    private lateinit var tileActive: StatTileView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _b = FragmentPomodoroBinding.bind(view)
        val ctx = requireContext()

        tilePomo = StatTileView(ctx, "今日番茄", "0", ContextCompat.getColor(ctx, R.color.green))
        tileFocus = StatTileView(ctx, "今日专注", "0 分", ContextCompat.getColor(ctx, R.color.blue))
        tileActive = StatTileView(ctx, "今日用机", "0 分", ContextCompat.getColor(ctx, R.color.orange))
        b.tilesBox.addView(tilePomo)
        b.tilesBox.addView(View(ctx), LinearLayout.LayoutParams(Ui.dp(ctx, 12), 1))
        b.tilesBox.addView(tileFocus)
        b.tilesBox.addView(View(ctx), LinearLayout.LayoutParams(Ui.dp(ctx, 12), 1))
        b.tilesBox.addView(tileActive)

        b.ring.setColors(
            ContextCompat.getColor(ctx, R.color.line),
            ContextCompat.getColor(ctx, R.color.ink),
            ContextCompat.getColor(ctx, R.color.muted),
            ContextCompat.getColor(ctx, R.color.green_d),
        )

        b.chipCustom.setOnClickListener { setMode(0) }
        b.chipCycle.setOnClickListener { setMode(1) }
        b.chipManual.setOnClickListener { setMode(2) }
        b.chipFixed.setOnClickListener { setMode(3) }
        b.addRound.setOnClickListener { addRound(); refresh() }
        b.skipBtn.setOnClickListener {
            val (_, msg) = Engine.restoreSkipped()
            toast(msg)
            refresh(force = true)
        }

        b.cycleWork.setOnClickListener {
            pickNum("每轮工作", 1, 300, Store.settings.workMin, "分钟") {
                Store.settings.workMin = it; Store.save(); refresh(force = true)
            }
        }
        b.cycleRest.setOnClickListener {
            pickNum("每轮休息", 1, 120, Store.settings.restMin, "分钟") {
                Store.settings.restMin = it; Store.save(); refresh(force = true)
            }
        }
        b.cycleCount.setOnClickListener {
            pickNum("共几轮", 1, 24, Store.settings.cycles, "轮") {
                Store.settings.cycles = it; Store.save(); refresh(force = true)
            }
        }
        b.manWork.setOnClickListener {
            pickNum("每工作", 1, 300, Store.settings.workMin, "分钟") {
                Store.settings.workMin = it; Store.save(); refresh(force = true)
            }
        }
        b.manEarn.setOnClickListener {
            pickNum("每次攒", 1, 60, Store.settings.restMin, "分钟") {
                Store.settings.restMin = it; Store.save(); refresh(force = true)
            }
        }
        b.manTotal.setOnClickListener {
            pickNum("总共", 10, 600, Store.settings.manualTotalMin, "分钟") {
                Store.settings.manualTotalMin = it; Store.save(); refresh(force = true)
            }
        }
        b.fixPool.setOnClickListener {
            pickNum("整场共", 1, 720, Store.settings.fixedPoolMin, "分钟") {
                Store.settings.fixedPoolMin = it; Store.save(); refresh(force = true)
            }
        }
        b.manInfo.setOnClickListener {
            showInfo("额度一点点攒：每工作满设定分钟就往休息池里加。想休息点锁屏上的「休息」，自己挑分钟数。到「总共」时间后这盘自动结束。")
        }
        b.fixInfo.setOnClickListener {
            showInfo("额度开局就有，用一点少一点，用完就不能再休。同样点锁屏上的「休息」自己挑分钟数。")
        }

        b.btnStart.setOnClickListener { startPomodoro() }
        b.btnCountup.setOnClickListener { onCountup() }
        b.btnStop.setOnClickListener {
            val minutes = Engine.stopFocus(true)
            toast("记录 $minutes 分钟")
            refresh(force = true)
        }
        b.btnResume.setOnClickListener {
            if (Engine.restManual) {
                Engine.resumeWork()
            } else {
                val (_, msg) = Engine.resumeFromRest()
                if (msg.isNotEmpty()) toast(msg)
            }
            refresh(force = true)
        }

        b.pendingNow.setOnClickListener {
            if (!Engine.runPendingPomodoro()) toast("现在有番茄或锁机在进行中")
            refresh(force = true)
        }
        b.pendingLater.setOnClickListener {
            val p = Engine.pendingPrompt
            if (p != null) {
                CommonDialogs.pickFromList(requireContext(), "延后多久再提醒", listOf(5, 10, 15, 30), "分钟") {
                    Engine.snoozePendingPomodoro(it)
                    toast("$it 分钟后我再提醒你")
                    refresh(force = true)
                }
            }
        }

        b.addPlan.setOnClickListener {
            TaskEditor.pomoPlan(requireContext(), null) { t ->
                Store.addTask("pomo_plans", t)
                planSig = null
                refresh(force = true)
            }
        }

        setMode(0)
        renderRounds()
        refresh(force = true)
    }

    private fun pickNum(title: String, lo: Int, hi: Int, value: Int, unit: String, onPick: (Int) -> Unit) {
        CommonDialogs.pickNumber(requireContext(), title, lo, hi, value, unit, onPick)
    }

    private fun showInfo(text: String) {
        androidx.appcompat.app.AlertDialog.Builder(requireContext(), R.style.Dialog_Keeper)
            .setMessage(text)
            .setPositiveButton("知道了", null)
            .show()
    }

    private fun setMode(idx: Int) {
        if (Engine.mode != Mode.IDLE) return
        modeIndex = idx
        val ctx = requireContext()
        listOf(b.chipCustom, b.chipCycle, b.chipManual, b.chipFixed).forEachIndexed { i, tv ->
            Ui.paintChip(tv, i == idx)
        }
        b.panelCustom.visibility = if (idx == 0) View.VISIBLE else View.GONE
        b.panelCycle.visibility = if (idx == 1) View.VISIBLE else View.GONE
        b.panelManual.visibility = if (idx == 2) View.VISIBLE else View.GONE
        b.panelFixed.visibility = if (idx == 3) View.VISIBLE else View.GONE
        refresh()
    }

    private fun setPanelsEnabled(ok: Boolean) {
        val alpha = if (ok) 1f else 0.45f
        b.panelCustom.alpha = alpha
        b.panelCycle.alpha = alpha
        b.panelManual.alpha = alpha
        b.panelFixed.alpha = alpha
        listOf(b.chipCustom, b.chipCycle, b.chipManual, b.chipFixed).forEach { it.isEnabled = ok }
        b.addRound.isEnabled = ok
    }

    private fun currentKind() = modes[modeIndex]

    private fun previewMinutes(): Int = when (currentKind()) {
        PomoKind.CYCLE -> Store.settings.workMin
        PomoKind.TOTAL_MANUAL -> Store.settings.manualTotalMin
        else -> rounds.firstOrNull()?.work ?: 25
    }

    private fun addRound(work: Int = Store.settings.workMin, rest: Int = Store.settings.restMin) {
        rounds.add(Round(work, rest))
        renderRounds()
    }

    private fun renderRounds() {
        val ctx = requireContext()
        val d = resources.displayMetrics.density
        b.roundsBox.removeAllViews()
        rounds.forEachIndexed { i, r ->
            val item = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, (4 * d).toInt(), 0, (4 * d).toInt())
            }
            val head = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            head.addView(Ui.label(ctx, "第 ${i + 1} 轮", 12f, false, R.color.muted),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (rounds.size > 1) {
                val rm = Ui.label(ctx, "✕", 13f, false, R.color.red).apply {
                    setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 2), Ui.dp(ctx, 4), Ui.dp(ctx, 2))
                    setOnClickListener {
                        rounds.removeAt(i)
                        renderRounds()
                        refresh()
                    }
                }
                head.addView(rm)
            }
            item.addView(head)

            val line = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (4 * d).toInt(), 0, 0)
            }
            val workPill = Ui.label(ctx, "${r.work} 分钟", 12.5f).apply {
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_input)
                setPadding(Ui.dp(ctx, 9), Ui.dp(ctx, 5), Ui.dp(ctx, 9), Ui.dp(ctx, 5))
                setOnClickListener {
                    CommonDialogs.pickNumber(ctx, "第 ${i + 1} 轮工作", 1, 300, r.work, "分钟") {
                        r.work = it
                        renderRounds()
                        refresh()
                    }
                }
            }
            val restPill = Ui.label(ctx, "${r.rest} 分钟", 12.5f).apply {
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_input)
                setPadding(Ui.dp(ctx, 9), Ui.dp(ctx, 5), Ui.dp(ctx, 9), Ui.dp(ctx, 5))
                setOnClickListener {
                    CommonDialogs.pickNumber(ctx, "第 ${i + 1} 轮休息", 1, 120, r.rest, "分钟") {
                        r.rest = it
                        renderRounds()
                        refresh()
                    }
                }
            }
            line.addView(Ui.label(ctx, "工作 ", 12f, false, R.color.muted))
            line.addView(workPill)
            line.addView(Ui.label(ctx, "  休息 ", 12f, false, R.color.muted))
            line.addView(restPill)
            item.addView(line)
            b.roundsBox.addView(item)
        }
    }

    private fun warnOverlayOnce() {
        if (warnedOverlay) return
        warnedOverlay = true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        if (Settings.canDrawOverlays(requireContext())) return
        CommonDialogs.confirm(
            requireContext(), "锁机还差一个权限",
            "安卓不允许应用在后台自己弹窗口。没开「显示在其他应用上层」，锁屏只能在 App 里弹出来，一按 Home 就被系统放行了。",
            okText = "去开启"
        ) {
            try {
                startActivity(
                    android.content.Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:${requireContext().packageName}")
                    )
                )
            } catch (e: Exception) {
            }
        }
    }

    private fun startPomodoro() {
        if (Engine.locked) return
        warnOverlayOnce()
        val kind = currentKind()
        when (kind) {
            PomoKind.CUSTOM -> Engine.startPomodoro(
                kind, rounds.first().work, rounds.first().rest, rounds.size, 0,
                rounds = rounds.toList()
            )
            PomoKind.CYCLE -> Engine.startPomodoro(
                kind, Store.settings.workMin, Store.settings.restMin, Store.settings.cycles, 0
            )
            PomoKind.TOTAL_MANUAL -> Engine.startPomodoro(
                kind, Store.settings.workMin, Store.settings.restMin, 1, Store.settings.manualTotalMin
            )
            else -> Engine.startPomodoro(
                PomoKind.TOTAL_FIXED, 25, 0, 1, Store.settings.fixedPoolMin
            )
        }
        if (kind == PomoKind.CUSTOM && rounds.isNotEmpty()) {
            Store.settings.workMin = rounds[0].work
            Store.settings.restMin = rounds[0].rest
            Store.save()
        }
        refresh(force = true)
    }

    private fun onCountup() {
        if (Engine.locked) return
        warnOverlayOnce()
        Engine.startCountup()
        refresh(force = true)
    }

    override fun onResume() {
        super.onResume()
        handler.post(ticker)
        refresh(force = true)
    }

    override fun onPause() {
        handler.removeCallbacksAndMessages(null)
        super.onPause()
    }

    override fun onDestroyView() {
        handler.removeCallbacksAndMessages(null)
        _b = null
        super.onDestroyView()
    }

    private fun refresh(force: Boolean = false) {
        val binding = _b ?: return
        val ctx = requireContext()
        val e = Engine
        val plan = e.plan
        val kind = plan?.kind ?: ""

        if (e.mode == Mode.FOCUS) {
            val rem = e.focusRemaining()
            if (kind == PomoKind.COUNTUP) {
                binding.ring.setState(0f, fmtClock(rem), "正计时中",
                    ContextCompat.getColor(ctx, R.color.blue), "")
                binding.stateText.text = "正计时进行中，结束按实际时长记录"
            } else {
                val total = max(1, e.focusTotalLen())
                val progress = 1f - rem.toFloat() / total
                val cap = caption(kind, plan)
                binding.ring.setState(progress, fmtClock(rem), "工作中",
                    ContextCompat.getColor(ctx, R.color.green), cap)
                binding.stateText.text = "工作阶段，已锁屏，休息时自动放开"
            }
            binding.stateText.visibility = View.VISIBLE
            binding.btnStart.visibility = View.GONE
            binding.btnResume.visibility = View.GONE
            binding.btnStop.visibility = View.VISIBLE
            binding.btnCountup.alpha = 0.4f
            binding.btnCountup.isEnabled = false
            setPanelsEnabled(false)
        } else if (e.mode == Mode.REST) {
            if (e.restManual) {
                binding.ring.setState(1f, "休息", "休息到你自己点继续",
                    ContextCompat.getColor(ctx, R.color.blue), "不锁屏")
            } else {
                val rem = e.restRemaining()
                val total = max(1, e.restTotal.toInt())
                binding.ring.setState(1f - rem.toFloat() / total, fmtClock(rem), "休息中，不锁屏",
                    ContextCompat.getColor(ctx, R.color.blue), "")
            }
            binding.stateText.visibility = View.VISIBLE
            binding.stateText.text = if (!e.restManual) "休息阶段不锁屏，到点自动进入下一轮"
            else "休息好了点「继续工作」"
            binding.btnStart.visibility = View.GONE
            binding.btnStop.visibility = View.VISIBLE
            binding.btnResume.visibility = View.VISIBLE
            binding.btnResume.text = if (!e.restManual) "继续专注" else "继续工作"
            binding.btnCountup.alpha = 0.4f
            binding.btnCountup.isEnabled = false
            setPanelsEnabled(false)
        } else {
            val minutes = previewMinutes()
            binding.ring.setState(0f, String.format("%02d:00", minutes), "准备好了就开始",
                ContextCompat.getColor(ctx, R.color.green), "")
            binding.stateText.visibility = View.GONE
            binding.btnStart.visibility = View.VISIBLE
            binding.btnStart.alpha = if (e.locked) 0.5f else 1f
            binding.btnStart.isEnabled = !e.locked
            binding.btnResume.visibility = View.GONE
            binding.btnStop.visibility = View.GONE
            binding.btnCountup.alpha = if (e.locked) 0.5f else 1f
            binding.btnCountup.isEnabled = !e.locked
            setPanelsEnabled(!e.locked)
        }

        val day = Store.day()
        tilePomo.setValue("${day.pomos}")
        tileFocus.setValue("${day.focusMin} 分")
        tileActive.setValue("${day.active / 60} 分")

        refreshPending()
        refreshSkip()
        refreshPlans(force)
        refreshRecords(force)
    }

    private fun caption(kind: String, plan: com.zhousys.mobtimekeeper.engine.Plan?): String {
        if (plan == null) return ""
        return when (kind) {
            PomoKind.CUSTOM, PomoKind.CYCLE -> {
                val total = plan.rounds.size.takeIf { it > 0 } ?: plan.cycles
                if (total <= 1) "" else "第 ${min(plan.idx + 1, total)} / $total 轮"
            }
            PomoKind.TOTAL_MANUAL, PomoKind.TOTAL_FIXED ->
                "已工作 ${Engine.workedTotal / 60} 分钟，可休息 ${Engine.restPoolMinutes()} 分钟"
            else -> ""
        }
    }

    private fun refreshPending() {
        val p = Engine.pendingPrompt
        if (p == null) {
            b.pendingBar.visibility = View.GONE
            return
        }
        b.pendingText.text = "定时番茄「${p.name}」到点了，现在开始还是延后？"
        b.pendingBar.visibility = View.VISIBLE
    }

    private fun refreshSkip() {
        val info = Engine.skippedInfo()
        if (info == null) {
            b.skipBar.visibility = View.GONE
            return
        }
        val refund = info.optInt("refund", 0)
        val cost = info.optInt("cost", 0)
        b.skipText.text =
            "「${info.optString("name")}」被跳过了，可以接着做完 —— 恢复会退回 $refund 积分，本次实际只扣 ${max(0, cost - refund)} 分"
        b.skipBtn.isEnabled = Engine.mode == Mode.IDLE && !Engine.locked
        b.skipBtn.alpha = if (b.skipBtn.isEnabled) 1f else 0.5f
        b.skipBar.visibility = View.VISIBLE
    }

    private fun refreshPlans(force: Boolean) {
        val plans = Store.pomoPlans
        val sig = plans.joinToString("|") {
            "${it.id}${it.name}${it.start}${it.end}${it.kind}${it.workMin}${it.restMin}${it.cycles}${it.totalMin}${it.rounds}${it.enabled}${it.trigger}${inWindow(it.start, it.end, it.weekdays)}"
        }
        if (!force && sig == planSig) return
        planSig = sig

        val ctx = requireContext()
        val d = resources.displayMetrics.density
        b.plansBox.removeAllViews()

        if (plans.isEmpty()) {
            b.plansHint.text = ""
            b.plansBox.addView(Ui.label(ctx,
                "还没有定时番茄。新建一个「工作日 09:00—11:00，专注 25 分钟 ×4 轮」，到点自动开始并锁屏。",
                12f, false, R.color.muted).apply {
                setPadding(0, Ui.dp(ctx, 10), 0, Ui.dp(ctx, 6))
                setLineSpacing(Ui.dp(ctx, 3).toFloat(), 1f)
            })
            return
        }
        b.plansHint.text = "共 ${plans.size} 个"

        plans.forEach { p ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, Ui.dp(ctx, 8), 0, Ui.dp(ctx, 6))
            }
            val head = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            head.addView(Ui.label(ctx, p.name.ifEmpty { "定时番茄" }, 13f, true),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val sw = SwitchMaterial(ctx).apply {
                isChecked = p.enabled
                setOnCheckedChangeListener { _, checked ->
                    Store.toggleTask("pomo_plans", p.id, checked)
                    planSig = null
                    refresh(force = true)
                }
            }
            head.addView(sw)
            row.addView(head)

            var whenText = "${p.start} — ${p.end}，${TaskRows.weekText(p.weekdays)}"
            if (p.trigger == "ask") whenText += "，到点提醒我"
            row.addView(Ui.label(ctx, whenText, 11f, false, R.color.muted))
            row.addView(Ui.label(ctx, planDetail(p), 11f, false, R.color.muted))

            val actions = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }
            if (p.enabled && inWindow(p.start, p.end, p.weekdays)) {
                actions.addView(Ui.linkButton(ctx, "立即执行") {
                    if (!Engine.runPlanNow(p)) toast("现在有番茄或锁机在进行中")
                    refresh(force = true)
                })
            }
            actions.addView(Ui.linkButton(ctx, "复制", R.color.muted) {
                TaskEditor.pomoPlan(requireContext(), p.copy(id = "", name = p.name)) { nt ->
                    nt.id = ""
                    Store.addTask("pomo_plans", nt)
                    planSig = null
                    refresh(force = true)
                }
            })
            actions.addView(Ui.linkButton(ctx, "编辑") {
                TaskEditor.pomoPlan(requireContext(), p) { nt ->
                    Store.updateTask("pomo_plans", nt)
                    planSig = null
                    refresh(force = true)
                }
            })
            actions.addView(Ui.linkButton(ctx, "删除", R.color.red) {
                CommonDialogs.confirm(requireContext(), "删除定时番茄", "删掉「${p.name}」？", "删除", true) {
                    Store.deleteTask("pomo_plans", p.id)
                    planSig = null
                    refresh(force = true)
                }
            })
            row.addView(actions)
            b.plansBox.addView(row)
            b.plansBox.addView(Ui.hline(ctx))
        }
    }

    private fun planDetail(p: Task): String {
        return when (p.kind) {
            PomoKind.CUSTOM -> {
                val r = p.rounds
                if (r.isNotEmpty()) {
                    val seq = r.take(4).joinToString(" → ") { "${it.work}/${it.rest}" }
                    val more = if (r.size > 4) "…" else ""
                    "自定义轮次 ${r.size} 轮，$seq$more（工作/休息，分钟）"
                } else {
                    "自定义轮次，工作 ${p.workMin} / 休息 ${p.restMin} 分"
                }
            }
            PomoKind.CYCLE -> "固定循环 ${p.cycles} 轮，工作 ${p.workMin} 分 / 休息 ${p.restMin} 分"
            PomoKind.TOTAL_MANUAL -> {
                val total = p.totalMin
                val tail = if (total > 0) "，总共 $total 分" else ""
                "累计手动休息，每工作 ${p.workMin} 分，攒 ${p.restMin} 分休息额度$tail"
            }
            PomoKind.TOTAL_FIXED -> "累计固定休息，整场共 ${p.totalMin} 分休息额度"
            else -> p.kind
        }
    }

    private fun refreshRecords(force: Boolean) {
        val today = Store.records.filter { todayKey(Date(it.ts)) == todayKey() }
        val sig = today.take(8).joinToString("|") { "${it.ts}${it.minutes}" }
        if (!force && sig == recordSig) return
        recordSig = sig

        val ctx = requireContext()
        val d = resources.displayMetrics.density
        b.recBox.removeAllViews()
        b.recEmpty.visibility = if (today.isEmpty()) View.VISIBLE else View.GONE
        b.recHint.text = if (today.isEmpty()) "" else
            "共 ${today.size} 个，${today.sumOf { it.minutes }} 分钟"

        today.take(8).forEach { r ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(Ui.dp(ctx, 2), Ui.dp(ctx, 9), Ui.dp(ctx, 2), Ui.dp(ctx, 9))
            }
            row.addView(Ui.label(ctx, "●", 9f, false, R.color.green).apply { setPadding(0, 0, Ui.dp(ctx, 8), 0) })
            row.addView(Ui.label(ctx, fmtHm(r.ts), 13f).apply { setPadding(0, 0, Ui.dp(ctx, 12), 0) })
            row.addView(Ui.label(ctx, "专注 ${r.minutes} 分钟", 13f, false, R.color.muted),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Ui.label(ctx, "已完成", 12f, true, R.color.green_d))
            b.recBox.addView(row)
        }
    }

    private fun toast(s: String) {
        if (isAdded && s.isNotEmpty()) {
            Toast.makeText(requireContext(), s, Toast.LENGTH_SHORT).show()
        }
    }
}
