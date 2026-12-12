package com.zhousys.mobtimekeeper.ui.stats

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.zhousys.mobtimekeeper.R
import com.zhousys.mobtimekeeper.data.Segment
import com.zhousys.mobtimekeeper.data.Store
import com.zhousys.mobtimekeeper.data.fmtHm
import com.zhousys.mobtimekeeper.data.todayKey
import com.zhousys.mobtimekeeper.databinding.FragmentStatsBinding
import com.zhousys.mobtimekeeper.ui.common.Ui
import com.zhousys.mobtimekeeper.widget.AppBarView
import com.zhousys.mobtimekeeper.widget.StatTileView
import java.util.Calendar
import java.util.Date
import kotlin.math.max

class StatsFragment : Fragment(R.layout.fragment_stats) {

    private var _b: FragmentStatsBinding? = null
    private val b get() = _b!!

    private var tab = 0
    private var dayOffset = 0
    private var appsSig: Any? = null
    private var segSig: Any? = null

    private lateinit var tActive: StatTileView
    private lateinit var tAvg: StatTileView
    private lateinit var tLocks: StatTileView
    private lateinit var tPomos: StatTileView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _b = FragmentStatsBinding.bind(view)
        val ctx = requireContext()

        tActive = StatTileView(ctx, "今日用机", "0 分", ContextCompat.getColor(ctx, R.color.green))
        tAvg = StatTileView(ctx, "近 7 天日均", "0 分", ContextCompat.getColor(ctx, R.color.blue))
        tLocks = StatTileView(ctx, "今日锁机", "0 次", ContextCompat.getColor(ctx, R.color.orange))
        tPomos = StatTileView(ctx, "今日番茄", "0 个", 0xFF8A5CF6.toInt())

        val gap = Ui.dp(ctx, 8)
        b.tilesRow1.addView(tActive)
        b.tilesRow1.addView(View(ctx), LinearLayout.LayoutParams(gap, 1))
        b.tilesRow1.addView(tAvg)
        b.tilesRow2.addView(tLocks)
        b.tilesRow2.addView(View(ctx), LinearLayout.LayoutParams(gap, 1))
        b.tilesRow2.addView(tPomos)

        b.barChart.barColor = ContextCompat.getColor(ctx, R.color.green)

        b.tabOverview.setOnClickListener { switchTab(0) }
        b.tabTimeline.setOnClickListener { switchTab(1) }
        b.dayToday.setOnClickListener { setDay(0) }
        b.dayYesterday.setOnClickListener { setDay(1) }

        buildLegend()
        switchTab(0)
    }

    private fun buildLegend() {
        val ctx = requireContext()
        b.legend.removeAllViews()
        listOf(
            ContextCompat.getColor(ctx, R.color.green) to "使用中",
            0xFFC0392B.toInt() to "锁机",
            0xFF8496AB.toInt() to "离开",
        ).forEach { (color, text) ->
            val item = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, Ui.dp(ctx, 14), 0)
            }
            item.addView(View(ctx).apply {
                setBackgroundColor(color)
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 8), Ui.dp(ctx, 8))
            })
            item.addView(TextView(ctx).apply {
                this.text = "  $text"
                textSize = 11f
                setTextColor(ctx.getColor(R.color.muted))
            })
            b.legend.addView(item)
        }
    }

    private fun switchTab(i: Int) {
        tab = i
        Ui.paintChip(b.tabOverview, i == 0)
        Ui.paintChip(b.tabTimeline, i == 1)
        b.overviewBox.visibility = if (i == 0) View.VISIBLE else View.GONE
        b.timelineBox.visibility = if (i == 1) View.VISIBLE else View.GONE
        refresh()
    }

    private fun setDay(offset: Int) {
        dayOffset = offset
        Ui.paintChip(b.dayToday, offset == 0)
        Ui.paintChip(b.dayYesterday, offset == 1)
        segSig = null
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val binding = _b ?: return
        refreshOverview()
        if (tab == 1) refreshTimeline()
    }

    private fun dayKeyOf(offset: Int): String =
        todayKey(Date(System.currentTimeMillis() - offset * 86400_000L))

    private fun refreshOverview() {
        val ctx = requireContext()
        val d = Store.day()
        val days = Store.recentDays(7)
        val avg = if (days.isEmpty()) 0 else days.sumOf { it.second } / 7

        tActive.setValue("${d.active / 60} 分")
        tAvg.setValue("${avg / 60} 分")
        tLocks.setValue("${d.locks}")
        tPomos.setValue("${d.pomos}")

        val names = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
        b.barChart.data = days.map { (key, active, _) ->
            val cal = Calendar.getInstance()
            try {
                val p = key.split("-")
                cal.set(p[0].toInt(), p[1].toInt() - 1, p[2].toInt())
            } catch (e: Exception) {
            }
            val idx = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
            names[idx] to active
        }
        val total = days.sumOf { it.second }
        b.weekHint.text = "近 7 天累计 ${total / 3600} 小时 ${total % 3600 / 60} 分"

        val top = Store.topApps(8)
        val sig = top.joinToString("|") { "${it.first}${it.second}" }
        if (sig == appsSig) return
        appsSig = sig

        b.appsBox.removeAllViews()
        b.appsEmpty.visibility = if (top.isEmpty()) View.VISIBLE else View.GONE
        b.appsHint.text = if (top.isEmpty()) "" else "共 ${top.size} 个应用"
        if (top.isEmpty()) return

        val peak = max(1, top.first().second)
        top.forEach { (name, sec) ->
            val bar = AppBarView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, (38 * resources.displayMetrics.density).toInt()
                )
                setData(name, sec, sec.toFloat() / peak, ContextCompat.getColor(ctx, R.color.green))
            }
            b.appsBox.addView(bar)
        }
    }

    private fun merged(day: String): List<Segment> {
        val src = Store.usage[day]?.segments ?: return emptyList()
        val dayStart = dayStart(day)
        val dayEnd = dayStart + 86_400_000L
        val out = mutableListOf<Segment>()
        src.forEach { raw ->

            val s = Segment(
                maxOf(raw.start, dayStart), minOf(raw.end, dayEnd),
                raw.kind, raw.label, raw.app
            )
            if (s.end - s.start < 20_000) return@forEach
            val last = out.lastOrNull()
            if (last != null && last.kind == s.kind && last.label == s.label &&
                last.app == s.app && s.start - last.end < 120_000
            ) {
                last.end = s.end
            } else {
                out.add(Segment(s.start, s.end, s.kind, s.label, s.app))
            }
        }
        return out
    }

    private fun refreshTimeline() {
        val ctx = requireContext()
        val day = dayKeyOf(dayOffset)
        Ui.paintChip(b.dayToday, dayOffset == 0)
        Ui.paintChip(b.dayYesterday, dayOffset == 1)

        val segs = merged(day)
        val sig = "$day|${segs.size}|${segs.lastOrNull()?.end ?: 0}"
        if (sig == segSig) return
        segSig = sig

        b.timeline.segments = segs
        b.timeline.dayKey = day

        val appSec = segs.filter { it.kind == "app" }.sumOf { it.end - it.start } / 1000
        val lockSec = segs.filter { it.kind == "lock" }.sumOf { it.end - it.start } / 1000
        b.timelineHint.text =
            "使用 ${appSec / 3600} 时 ${appSec % 3600 / 60} 分，锁机 ${lockSec / 60} 分"

        b.segBox.removeAllViews()
        b.segEmpty.visibility = if (segs.isEmpty()) View.VISIBLE else View.GONE
        b.segHint.text = if (segs.isEmpty()) "" else "共 ${segs.size} 段，只显示 20 秒以上的记录"

        segs.forEach { s ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, Ui.dp(ctx, 10), 0, Ui.dp(ctx, 10))
            }
            val color = when (s.kind) {
                "lock" -> 0xFFC0392B.toInt()
                "idle" -> 0xFF8496AB.toInt()
                else -> ContextCompat.getColor(ctx, R.color.green)
            }
            row.addView(View(ctx).apply {
                setBackgroundColor(color)
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 4), Ui.dp(ctx, 10))
            })
            row.addView(TextView(ctx).apply {
                text = "${fmtHm(s.start)} - ${fmtHm(s.end)}"
                textSize = 12f
                setTextColor(ctx.getColor(R.color.muted))
                setPadding(Ui.dp(ctx, 10), 0, Ui.dp(ctx, 8), 0)
                width = Ui.dp(ctx, 96)
            })
            val title = when (s.kind) {
                "lock" -> if (s.label.isNotEmpty()) "锁机，${s.label}" else "锁机中"
                "idle" -> "离开"
                else -> s.label
            }
            row.addView(TextView(ctx).apply {
                text = title
                textSize = 12.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(if (s.kind == "lock") 0xFFC0392B.toInt() else ctx.getColor(R.color.ink))
                maxLines = 1
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(TextView(ctx).apply {
                text = durationText((s.end - s.start) / 1000)
                textSize = 12f
                setTextColor(ctx.getColor(R.color.muted))
            })
            b.segBox.addView(row)
        }
    }

    private fun dayStart(day: String): Long {
        val cal = Calendar.getInstance()
        try {
            val p = day.split("-")
            cal.set(p[0].toInt(), p[1].toInt() - 1, p[2].toInt())
        } catch (e: Exception) {
        }
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun durationText(sec: Long): String {
        return when {
            sec >= 3600 -> "${sec / 3600} 小时 ${sec % 3600 / 60} 分"
            sec >= 60 -> if (sec % 60 == 0L) "${sec / 60} 分" else "${sec / 60} 分 ${sec % 60} 秒"
            else -> "$sec 秒"
        }
    }
}
