package com.zhousys.mobtimekeeper.ui.common

import android.app.TimePickerDialog
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.android.material.switchmaterial.SwitchMaterial
import com.zhousys.mobtimekeeper.R
import com.zhousys.mobtimekeeper.data.Round
import com.zhousys.mobtimekeeper.data.Store
import com.zhousys.mobtimekeeper.data.Task
import com.zhousys.mobtimekeeper.engine.PomoKind
import java.util.Locale

object TaskEditor {

    private val WEEK = listOf("一", "二", "三", "四", "五", "六", "日")
    private val d = { ctx: Context -> ctx.resources.displayMetrics.density }

    private fun dp(ctx: Context, v: Number): Int = (v.toFloat() * d(ctx)).toInt()

    private fun shell(
        ctx: Context,
        title: String,
        hint: String?,
        build: (LinearLayout) -> Unit,
        onOk: () -> Unit,
    ) {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 18), dp(ctx, 6), dp(ctx, 18), dp(ctx, 2))
        }
        build(box)

        val titleRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(ctx, 20), dp(ctx, 16), dp(ctx, 10), dp(ctx, 2))
        }
        titleRow.addView(TextView(ctx).apply {
            text = title
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(ctx.getColor(R.color.ink))
        })
        if (!hint.isNullOrEmpty()) {
            titleRow.addView(Ui.infoDot(ctx, hint))
        }

        val scroll = ScrollView(ctx).apply { addView(box) }
        val dialog = AlertDialog.Builder(ctx, R.style.Dialog_Keeper)
            .setCustomTitle(titleRow)
            .setView(scroll)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存") { _, _ -> onOk() }
            .create()
        dialog.show()
        dialog.window?.setLayout(
            (ctx.resources.displayMetrics.widthPixels * 0.94).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    private fun field(ctx: Context, label: String, view: View, info: String? = null): View {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(ctx, 10), 0, 0)
        }
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(ctx, 5))
        }
        head.addView(TextView(ctx).apply {
            text = label
            textSize = 12f
            setTextColor(ctx.getColor(R.color.muted))
        })
        if (!info.isNullOrEmpty()) head.addView(Ui.infoDot(ctx, info))
        col.addView(head)
        col.addView(view)
        return col
    }

    private fun edit(ctx: Context, value: String, hintText: String): EditText =
        EditText(ctx).apply {
            setText(value)
            hint = hintText
            textSize = 14f
            setTextColor(ctx.getColor(R.color.ink))
            setHintTextColor(ctx.getColor(R.color.muted))
            setBackgroundResource(R.drawable.bg_input)
            maxLines = 1
            setSingleLine()
            setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
        }

    private fun pill(ctx: Context, text: String, onClick: () -> Unit = {}): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = 13.5f
            setTextColor(ctx.getColor(R.color.ink))
            setBackgroundResource(R.drawable.bg_input)
            setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
            setOnClickListener { onClick() }
        }

    private fun label(ctx: Context, s: String, size: Float = 13f, color: Int = R.color.muted) =
        TextView(ctx).apply {
            text = s
            textSize = size
            setTextColor(ctx.getColor(color))
        }

    private fun line(ctx: Context, vararg views: View): LinearLayout {
        val r = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        views.forEach { r.addView(it) }
        return r
    }

    private fun gapView(ctx: Context, w: Int = 8): View =
        View(ctx).apply { layoutParams = LinearLayout.LayoutParams(dp(ctx, w), 1) }

    private fun pickTime(ctx: Context, cur: String, apply: (String) -> Unit) {
        val p = cur.split(":")
        val h = p.getOrNull(0)?.toIntOrNull() ?: 0
        val m = p.getOrNull(1)?.toIntOrNull() ?: 0
        TimePickerDialog(ctx, { _, hh, mm ->
            apply(String.format(Locale.CHINA, "%02d:%02d", hh, mm))
        }, h, m, true).show()
    }

    private fun weekPicker(ctx: Context, init: List<Int>): Pair<View, () -> MutableList<Int>> {
        val chosen = init.toMutableList()
        if (chosen.isEmpty()) chosen.addAll(0..6)
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val chips = mutableListOf<TextView>()
        WEEK.forEachIndexed { i, name ->
            val tv = TextView(ctx).apply {
                text = name
                textSize = 12f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { if (i > 0) marginStart = dp(ctx, 5) }
                setPadding(0, dp(ctx, 8), 0, dp(ctx, 8))
                setOnClickListener {
                    if (chosen.contains(i)) chosen.remove(i) else chosen.add(i)
                    paintWeek(ctx, chips, chosen)
                }
            }
            chips.add(tv)
            row.addView(tv)
        }
        paintWeek(ctx, chips, chosen)
        return row to {
            if (chosen.size >= 7) mutableListOf() else chosen.sorted().toMutableList()
        }
    }

    private fun paintWeek(ctx: Context, chips: List<TextView>, chosen: List<Int>) {
        chips.forEachIndexed { i, tv ->
            val on = chosen.contains(i)
            tv.setTextColor(ctx.getColor(if (on) R.color.green_d else R.color.muted))
            tv.background = chipBg(ctx, on)
            tv.setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun switchRow(ctx: Context, label2: String, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(ctx, 12), 0, 0)
        }
        row.addView(label(ctx, label2, 13f, R.color.ink),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(SwitchMaterial(ctx).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, v -> onChange(v) }
        })
        return row
    }

    private fun chipBg(ctx: Context, on: Boolean): GradientDrawable = GradientDrawable().apply {
        cornerRadius = 15 * d(ctx)
        setColor(ctx.getColor(if (on) R.color.green_l else R.color.page))
        setStroke(dp(ctx, 1), ctx.getColor(if (on) R.color.green else R.color.line))
    }

    private fun num(ctx: Context, title: String, lo: Int, hi: Int, value: Int, unit: String,
                    onPick: (Int) -> Unit) {
        CommonDialogs.pickNumber(ctx, title, lo, hi, value, unit, onPick)
    }

    fun supervise(ctx: Context, src: Task?, onSave: (Task) -> Unit) {
        val t = src?.copy(weekdays = src.weekdays.toMutableList(), apps = src.apps.toMutableList())
            ?: Task(start = "08:00", end = "22:00", playMin = 45, restMin = 5, totalMin = 60)

        var nameEdit: EditText? = null
        var weekGet: (() -> MutableList<Int>)? = null

        shell(ctx, if (src != null) "编辑时间控制任务" else "新建时间控制任务",
            "连续：玩一会儿强制休息；累计：时段内用够总量就锁到时段结束。",
            build = { box ->
                nameEdit = edit(ctx, t.name, "例如：上午学习时间控制")
                box.addView(field(ctx, "任务名称", nameEdit!!))

                lateinit var typeInterval: TextView
                typeInterval = pill(ctx, "限制连续玩机")
                lateinit var typeTotal: TextView
                typeTotal = pill(ctx, "限制累计玩机")
                box.addView(field(ctx, "时间控制类型", line(ctx, typeInterval, gapView(ctx), typeTotal)))

                lateinit var startPill: TextView
                startPill = pill(ctx, t.start) {
                    pickTime(ctx, t.start) { t.start = it; startPill.text = it }
                }
                lateinit var endPill: TextView
                endPill = pill(ctx, t.end) {
                    pickTime(ctx, t.end) { t.end = it; endPill.text = it }
                }
                box.addView(field(ctx, "生效时段",
                    line(ctx, startPill, label(ctx, "  至  "), endPill), info = "可跨零点"))

                val wp = weekPicker(ctx, t.weekdays)
                weekGet = wp.second
                box.addView(field(ctx, "重复", wp.first))

                lateinit var playPill: TextView
                playPill = pill(ctx, "${t.playMin} 分钟") {
                    num(ctx, "玩机多久", 1, 600, t.playMin, "分钟") { t.playMin = it; playPill.text = "$it 分钟" }
                }
                lateinit var restPill: TextView
                restPill = pill(ctx, "${t.restMin} 分钟") {
                    num(ctx, "锁机多久", 1, 240, t.restMin, "分钟") { t.restMin = it; restPill.text = "$it 分钟" }
                }
                val intervalField = field(ctx, "连续限制",
                    line(ctx, label(ctx, "玩机 "), playPill, label(ctx, " 后强制锁机 "), restPill))

                lateinit var totalPill: TextView
                totalPill = pill(ctx, "${t.totalMin} 分钟") {
                    num(ctx, "时段内累计最多玩机", 0, 1440, t.totalMin, "分钟") {
                        t.totalMin = it; totalPill.text = "$it 分钟"
                    }
                }
                val totalField = field(ctx, "累计限制",
                    line(ctx, label(ctx, "时段内累计最多玩机 "), totalPill))
                box.addView(intervalField)
                box.addView(totalField)

                fun paintType() {
                    val iv = t.type == "interval"
                    typeInterval.setTextColor(ctx.getColor(if (iv) R.color.green_d else R.color.muted))
                    typeInterval.background = chipBg(ctx, iv)
                    typeTotal.setTextColor(ctx.getColor(if (!iv) R.color.green_d else R.color.muted))
                    typeTotal.background = chipBg(ctx, !iv)
                    intervalField.visibility = if (iv) View.VISIBLE else View.GONE
                    totalField.visibility = if (iv) View.GONE else View.VISIBLE
                }
                typeInterval.setOnClickListener { t.type = "interval"; paintType() }
                typeTotal.setOnClickListener { t.type = "total"; paintType() }
                paintType()

                box.addView(switchRow(ctx, "启用任务", t.enabled) { t.enabled = it })
            },
            onOk = {
                t.name = nameEdit?.text?.toString()?.trim().orEmpty().ifEmpty { "时间控制任务" }
                t.weekdays = weekGet?.invoke() ?: mutableListOf()
                onSave(t)
            })
    }

    fun appSupervise(ctx: Context, src: Task?, onSave: (Task) -> Unit) {
        val t = src?.copy(weekdays = src.weekdays.toMutableList(), apps = src.apps.toMutableList())
            ?: Task(start = "00:00", end = "23:59", playMin = 20, restMin = 5, totalMin = 30)

        var nameEdit: EditText? = null
        var weekGet: (() -> MutableList<Int>)? = null

        shell(ctx, if (src != null) "编辑应用时间控制" else "新建应用时间控制",
            "点一下可以多选，一条任务能同时盯好几个应用。",
            build = { box ->
                nameEdit = edit(ctx, t.name, "例如：别刷短视频")
                box.addView(field(ctx, "任务名称", nameEdit!!))

                val appsTv = TextView(ctx).apply {
                    textSize = 13f
                    setTextColor(ctx.getColor(R.color.ink))
                    setBackgroundResource(R.drawable.bg_input)
                    setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9))
                    setLineSpacing(dp(ctx, 3).toFloat(), 1f)
                    fun refreshText() {
                        text = if (t.apps.isEmpty()) "点一下选应用"
                        else t.apps.map {
                            com.zhousys.mobtimekeeper.platform.Foreground.labelOf(it)
                        }.distinct().joinToString("、")
                    }
                    refreshText()
                    setOnClickListener {

                        CommonDialogs.pickApps(ctx, t.apps) { picked ->
                            t.apps.clear()
                            picked.forEach { (name, pkg) ->
                                if (!t.apps.contains(pkg)) t.apps.add(pkg)
                                if (!t.apps.contains(name)) t.apps.add(name)
                            }
                            refreshText()
                        }
                    }
                }
                box.addView(field(ctx, "时间控制应用", appsTv))

                lateinit var typeInterval: TextView
                typeInterval = pill(ctx, "限制连续使用")
                lateinit var typeTotal: TextView
                typeTotal = pill(ctx, "限制累计使用")
                box.addView(field(ctx, "时间控制类型", line(ctx, typeInterval, gapView(ctx), typeTotal)))

                lateinit var startPill: TextView
                startPill = pill(ctx, t.start) {
                    pickTime(ctx, t.start) { t.start = it; startPill.text = it }
                }
                lateinit var endPill: TextView
                endPill = pill(ctx, t.end) {
                    pickTime(ctx, t.end) { t.end = it; endPill.text = it }
                }
                box.addView(field(ctx, "生效时段",
                    line(ctx, startPill, label(ctx, "  至  "), endPill), info = "可跨零点"))

                val wp = weekPicker(ctx, t.weekdays)
                weekGet = wp.second
                box.addView(field(ctx, "重复", wp.first))

                lateinit var playPill: TextView
                playPill = pill(ctx, "${t.playMin} 分钟") {
                    num(ctx, "连续用多久", 1, 600, t.playMin, "分钟") { t.playMin = it; playPill.text = "$it 分钟" }
                }
                lateinit var restPill: TextView
                restPill = pill(ctx, "${t.restMin} 分钟") {
                    num(ctx, "锁机多久", 1, 240, t.restMin, "分钟") { t.restMin = it; restPill.text = "$it 分钟" }
                }
                val intervalField = field(ctx, "连续限制",
                    line(ctx, label(ctx, "连续用 "), playPill, label(ctx, " 后锁机 "), restPill))

                lateinit var totalPill: TextView
                totalPill = pill(ctx, "${t.totalMin} 分钟") {
                    num(ctx, "时段内累计最多用", 0, 1440, t.totalMin, "分钟") {
                        t.totalMin = it; totalPill.text = "$it 分钟"
                    }
                }
                val totalField = field(ctx, "累计限制",
                    line(ctx, label(ctx, "时段内累计最多用 "), totalPill))
                box.addView(intervalField)
                box.addView(totalField)

                fun paintType() {
                    val iv = t.type == "interval"
                    typeInterval.setTextColor(ctx.getColor(if (iv) R.color.green_d else R.color.muted))
                    typeInterval.background = chipBg(ctx, iv)
                    typeTotal.setTextColor(ctx.getColor(if (!iv) R.color.green_d else R.color.muted))
                    typeTotal.background = chipBg(ctx, !iv)
                    intervalField.visibility = if (iv) View.VISIBLE else View.GONE
                    totalField.visibility = if (iv) View.GONE else View.VISIBLE
                }
                typeInterval.setOnClickListener { t.type = "interval"; paintType() }
                typeTotal.setOnClickListener { t.type = "total"; paintType() }
                paintType()

                box.addView(switchRow(ctx, "启用任务", t.enabled) { t.enabled = it })
            },
            onOk = {
                t.name = nameEdit?.text?.toString()?.trim().orEmpty().ifEmpty { "应用时间控制" }
                t.weekdays = weekGet?.invoke() ?: mutableListOf()
                onSave(t)
            })
    }

    fun sleep(ctx: Context, src: Task?, onSave: (Task) -> Unit) {
        val t = src?.copy(weekdays = src.weekdays.toMutableList())
            ?: Task(start = "23:00", end = "06:00")
        var nameEdit: EditText? = null
        var weekGet: (() -> MutableList<Int>)? = null

        shell(ctx, if (src != null) "编辑长专注计划" else "新建长专注计划",
            "时段内会全屏锁机，可以用积分跳过。长专注没有闹钟功能，结束时间建议设得比起床时间早。",
            build = { box ->
                nameEdit = edit(ctx, t.name, "例如：早睡计划")
                box.addView(field(ctx, "计划名称", nameEdit!!))

                lateinit var startPill: TextView
                startPill = pill(ctx, t.start) {
                    pickTime(ctx, t.start) { t.start = it; startPill.text = it }
                }
                lateinit var endPill: TextView
                endPill = pill(ctx, t.end) {
                    pickTime(ctx, t.end) { t.end = it; endPill.text = it }
                }
                box.addView(field(ctx, "长专注时段",
                    line(ctx, startPill, label(ctx, "  至次日  "), endPill)))

                val wp = weekPicker(ctx, t.weekdays)
                weekGet = wp.second
                box.addView(field(ctx, "重复", wp.first))

                box.addView(switchRow(ctx, "启用任务", t.enabled) { t.enabled = it })
            },
            onOk = {
                t.name = nameEdit?.text?.toString()?.trim().orEmpty().ifEmpty { "长专注计划" }
                t.weekdays = weekGet?.invoke() ?: mutableListOf()
                onSave(t)
            })
    }

    fun pomoPlan(ctx: Context, src: Task?, onSave: (Task) -> Unit) {
        val t = src?.copy(
            weekdays = src.weekdays.toMutableList(),
            rounds = src.rounds.toMutableList()
        ) ?: Task(start = "09:00", end = "11:00", workMin = 25, restMin = 5, cycles = 4, totalMin = 60)
        if (t.kind.isEmpty()) t.kind = PomoKind.CUSTOM
        if (t.rounds.isEmpty()) {
            t.rounds.add(Round(t.workMin, t.restMin))
            t.rounds.add(Round(t.workMin, t.restMin))
        }

        var nameEdit: EditText? = null
        var weekGet: (() -> MutableList<Int>)? = null

        shell(ctx, if (src != null) "编辑定时番茄" else "新建定时番茄",
            "到点可以自动开始，也可以先提醒你。时段内只触发一次。",
            build = { box ->
                nameEdit = edit(ctx, t.name, "例如：上午刷题")
                box.addView(field(ctx, "任务名称", nameEdit!!))

                lateinit var startPill: TextView
                startPill = pill(ctx, t.start) {
                    pickTime(ctx, t.start) { t.start = it; startPill.text = it }
                }
                lateinit var endPill: TextView
                endPill = pill(ctx, t.end) {
                    pickTime(ctx, t.end) { t.end = it; endPill.text = it }
                }
                box.addView(field(ctx, "触发时段",
                    line(ctx, startPill, label(ctx, "  至  "), endPill), info = "时段内只触发一次"))

                val wp = weekPicker(ctx, t.weekdays)
                weekGet = wp.second
                box.addView(field(ctx, "重复", wp.first))

                lateinit var autoPill: TextView
                autoPill = pill(ctx, "自动执行")
                lateinit var askPill: TextView
                askPill = pill(ctx, "提醒我")
                box.addView(field(ctx, "到点怎么办", line(ctx, autoPill, gapView(ctx), askPill),
                    info = "自动开始并锁屏；或先提醒你，由你决定现在执行还是延后"))

                val row1 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                val row2 = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(ctx, 6), 0, 0)
                }
                val chips = LinkedHashMap<String, TextView>()
                PomoKind.labels.entries.forEachIndexed { i, e ->
                    lateinit var c: TextView
                    c = pill(ctx, e.value).apply { textSize = 12f }
                    val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    if (i != 0 && i != 2) lp.marginStart = dp(ctx, 6)
                    if (i < 2) row1.addView(c, lp) else row2.addView(c, lp)
                    chips[e.key] = c
                }
                box.addView(field(ctx, "计时策略", LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(row1)
                    addView(row2)
                }))

                val roundsBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                fun renderRounds() {
                    roundsBox.removeAllViews()
                    t.rounds.forEachIndexed { i, r ->
                        val row = line(ctx,
                            TextView(ctx).apply {
                                text = "第 ${i + 1} 轮"
                                textSize = 12f
                                setTextColor(ctx.getColor(R.color.muted))
                                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                            },
                            pill(ctx, "${r.work} 分") {
                                num(ctx, "第 ${i + 1} 轮工作", 1, 300, r.work, "分钟") {
                                    r.work = it; renderRounds()
                                }
                            },
                            label(ctx, " / "),
                            pill(ctx, "${r.rest} 分") {
                                num(ctx, "第 ${i + 1} 轮休息", 1, 120, r.rest, "分钟") {
                                    r.rest = it; renderRounds()
                                }
                            }
                        )
                        row.setPadding(0, dp(ctx, 3), 0, dp(ctx, 3))
                        if (t.rounds.size > 1) {
                            row.addView(Ui.linkButton(ctx, "✕", R.color.red) {
                                t.rounds.removeAt(i)
                                renderRounds()
                            })
                        }
                        roundsBox.addView(row)
                    }
                    roundsBox.addView(Ui.linkButton(ctx, "＋ 添加一轮") {
                        t.rounds.add(Round(Store.settings.workMin, Store.settings.restMin))
                        renderRounds()
                    })
                }
                renderRounds()

                lateinit var cycleWork: TextView
                cycleWork = pill(ctx, "${t.workMin} 分钟") {
                    num(ctx, "工作", 1, 300, t.workMin, "分钟") { t.workMin = it; cycleWork.text = "$it 分钟" }
                }
                lateinit var cycleRest: TextView
                cycleRest = pill(ctx, "${t.restMin} 分钟") {
                    num(ctx, "休息", 1, 120, t.restMin, "分钟") { t.restMin = it; cycleRest.text = "$it 分钟" }
                }
                lateinit var cycleCount: TextView
                cycleCount = pill(ctx, "${t.cycles} 轮") {
                    num(ctx, "循环几轮", 1, 24, t.cycles, "轮") { t.cycles = it; cycleCount.text = "$it 轮" }
                }
                val cycleBox = line(ctx, cycleWork, label(ctx, " 工作 / "),
                    cycleRest, label(ctx, " 休息 / "), cycleCount)

                lateinit var manWork: TextView
                manWork = pill(ctx, "${t.workMin} 分钟") {
                    num(ctx, "每工作", 1, 300, t.workMin, "分钟") { t.workMin = it; manWork.text = "$it 分钟" }
                }
                lateinit var manEarn: TextView
                manEarn = pill(ctx, "${t.restMin} 分钟") {
                    num(ctx, "每次攒", 1, 60, t.restMin, "分钟") { t.restMin = it; manEarn.text = "$it 分钟" }
                }
                val manualBox = line(ctx, label(ctx, "每工作 "), manWork,
                    label(ctx, " 攒 "), manEarn, label(ctx, " 休息"))

                lateinit var fixPool: TextView
                fixPool = pill(ctx, "${t.totalMin} 分钟") {
                    num(ctx, "整场休息额度", 1, 720, t.totalMin, "分钟") {
                        t.totalMin = it; fixPool.text = "$it 分钟"
                    }
                }
                val fixedBox = line(ctx, label(ctx, "整场共 "), fixPool, label(ctx, " 休息"))

                val params = FrameLayout(ctx).apply { setPadding(0, dp(ctx, 6), 0, 0) }
                params.addView(roundsBox)
                params.addView(cycleBox)
                params.addView(manualBox)
                params.addView(fixedBox)
                box.addView(params)

                fun paintKind() {
                    chips.forEach { (k, tv) ->
                        val on = k == t.kind
                        tv.setTextColor(ctx.getColor(if (on) R.color.green_d else R.color.muted))
                        tv.background = chipBg(ctx, on)
                    }
                    roundsBox.visibility = if (t.kind == PomoKind.CUSTOM) View.VISIBLE else View.GONE
                    cycleBox.visibility = if (t.kind == PomoKind.CYCLE) View.VISIBLE else View.GONE
                    manualBox.visibility = if (t.kind == PomoKind.TOTAL_MANUAL) View.VISIBLE else View.GONE
                    fixedBox.visibility = if (t.kind == PomoKind.TOTAL_FIXED) View.VISIBLE else View.GONE
                }
                chips.forEach { (k, tv) -> tv.setOnClickListener { t.kind = k; paintKind() } }
                paintKind()

                fun paintTrigger() {
                    val auto = t.trigger != "ask"
                    autoPill.setTextColor(ctx.getColor(if (auto) R.color.green_d else R.color.muted))
                    autoPill.background = chipBg(ctx, auto)
                    askPill.setTextColor(ctx.getColor(if (!auto) R.color.green_d else R.color.muted))
                    askPill.background = chipBg(ctx, !auto)
                }
                autoPill.setOnClickListener { t.trigger = "auto"; paintTrigger() }
                askPill.setOnClickListener { t.trigger = "ask"; paintTrigger() }
                paintTrigger()

                box.addView(switchRow(ctx, "启用任务", t.enabled) { t.enabled = it })
            },
            onOk = {
                t.name = nameEdit?.text?.toString()?.trim().orEmpty().ifEmpty { "定时番茄" }
                t.weekdays = weekGet?.invoke() ?: mutableListOf()
                when (t.kind) {
                    PomoKind.CUSTOM -> {
                        t.workMin = t.rounds.firstOrNull()?.work ?: 25
                        t.restMin = t.rounds.firstOrNull()?.rest ?: 5
                        t.cycles = t.rounds.size
                        t.totalMin = 0
                    }
                    PomoKind.TOTAL_MANUAL -> {
                        t.rounds.clear()
                        t.cycles = 1
                        t.totalMin = 0
                    }
                    else -> t.rounds.clear()
                }
                onSave(t)
            })
    }
}
