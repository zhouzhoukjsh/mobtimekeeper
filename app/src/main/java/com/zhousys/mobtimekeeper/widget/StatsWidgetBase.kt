package com.zhousys.mobtimekeeper.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.zhousys.mobtimekeeper.R
import com.zhousys.mobtimekeeper.data.Store
import com.zhousys.mobtimekeeper.data.fmtClock
import com.zhousys.mobtimekeeper.engine.Engine
import com.zhousys.mobtimekeeper.engine.Mode
import com.zhousys.mobtimekeeper.ui.MainActivity

enum class WidgetKind { OVERVIEW, FOCUS, USAGE }

abstract class StatsWidgetBase : AppWidgetProvider() {

    abstract val kind: WidgetKind

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, mgr, it, kind) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, mgr: AppWidgetManager, id: Int, newOptions: android.os.Bundle
    ) {
        render(context, mgr, id, kind)
    }

    companion object {

        private val lastSig = HashMap<Int, String>()

        private val PROVIDERS = listOf(
            WidgetKind.OVERVIEW to OverviewWidget::class.java,
            WidgetKind.FOCUS to FocusWidget::class.java,
            WidgetKind.USAGE to UsageWidget::class.java,
        )

        fun refreshAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx) ?: return
            PROVIDERS.forEach { (kind, cls) ->
                val ids = try {
                    mgr.getAppWidgetIds(ComponentName(ctx, cls))
                } catch (e: Exception) {
                    null
                } ?: return@forEach
                ids.forEach { render(ctx, mgr, it, kind) }
            }
        }

        fun render(ctx: Context, mgr: AppWidgetManager, id: Int, kind: WidgetKind) {
            try {
                val rv = RemoteViews(ctx.packageName, R.layout.widget_card)

                val opts = mgr.getAppWidgetOptions(id)
                val wide = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).let { if (it <= 0) 250 else it }
                val tall = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT).let { if (it <= 0) 110 else it }

                val level = when {
                    wide < 170 || tall < 80 -> 0
                    wide < 250 -> 1
                    else -> 2
                }

                val (title, value, sub, foot) = content(ctx, kind)

                val sig = "$kind|$level|$title|$value|$sub|$foot"
                if (lastSig[id] == sig) return
                lastSig[id] = sig

                rv.setTextViewText(R.id.widgetTitle, title)
                rv.setTextViewText(R.id.widgetValue, value)
                rv.setTextViewText(R.id.widgetSub, sub)
                rv.setTextViewText(R.id.widgetFoot, foot)

                val valueSp = when (level) {
                    0 -> 20f
                    1 -> 24f
                    else -> 28f
                }
                rv.setTextViewTextSize(R.id.widgetValue, TypedValue.COMPLEX_UNIT_SP, valueSp)

                rv.setViewVisibility(R.id.widgetSub, if (level >= 1 && sub.isNotEmpty()) View.VISIBLE else View.GONE)
                rv.setViewVisibility(R.id.widgetFoot, if (level >= 2 && foot.isNotEmpty()) View.VISIBLE else View.GONE)
                rv.setViewVisibility(R.id.widgetTitle, if (level >= 1) View.VISIBLE else View.GONE)

                val open = PendingIntent.getActivity(
                    ctx, 9000 + id,
                    Intent(ctx, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                rv.setOnClickPendingIntent(R.id.widgetRoot, open)

                mgr.updateAppWidget(id, rv)
            } catch (e: Exception) {

            }
        }

        private fun content(ctx: Context, kind: WidgetKind): Quad {
            val d = Store.day()
            return when (kind) {
                WidgetKind.OVERVIEW -> {
                    val avg = Store.recentDays(7).let { days ->
                        if (days.isEmpty()) 0 else days.sumOf { it.second } / 7
                    }
                    Quad(
                        "今日概览",
                        "${d.active / 60} 分钟",
                        "番茄 ${d.pomos} 个 · 锁机 ${d.locks} 次",
                        "近 7 天日均 ${avg / 60} 分"
                    )
                }

                WidgetKind.FOCUS -> {
                    val lock = Engine.lock
                    when {
                        lock != null && lock.reason == Engine.REASON_FOCUS -> {
                            val left = Engine.focusRemaining()
                            Quad(lock.name.take(12), "还剩 ${clockText(left)}", "专注中", "完成前切出去会被拉回来")
                        }
                        lock != null -> {
                            val left = Engine.lockRemaining()
                            Quad(lock.name.take(12), if (left > 0) "还剩 ${clockText(left)}" else "锁机中", "长专注", "")
                        }
                        Engine.mode == Mode.FOCUS -> {
                            val left = Engine.focusRemaining()
                            Quad("专注中", "还剩 ${clockText(left)}", "专注结束才会解锁", "")
                        }
                        Engine.mode == Mode.REST -> {
                            val left = Engine.restRemaining()
                            Quad("休息中", if (left > 0) "还剩 ${clockText(left)}" else "休息", "到点自动进入下一段", "")
                        }
                        else -> Quad(
                            "现在", "没在专注", "去番茄页开一个", ""
                        )
                    }
                }

                WidgetKind.USAGE -> {
                    val top = Store.topApps(1).firstOrNull()
                    Quad(
                        "今日用机",
                        "${d.active / 60} 分钟",
                        if (top != null) "最常用：${top.first} ${top.second / 60} 分" else "还没记录",
                        "番茄 ${d.pomos} 个 · 锁机 ${d.locks} 次"
                    )
                }
            }
        }

        private fun clockText(sec: Int): String =
            if (sec >= 3600) "${sec / 3600} 小时 ${sec % 3600 / 60} 分"
            else if (sec >= 60) "${sec / 60} 分"
            else fmtClock(sec)
    }
}

private data class Quad(
    val title: String,
    val value: String,
    val sub: String,
    val foot: String,
)
