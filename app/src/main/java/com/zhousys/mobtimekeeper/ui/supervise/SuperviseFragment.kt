package com.zhousys.mobtimekeeper.ui.supervise

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.zhousys.mobtimekeeper.R
import com.zhousys.mobtimekeeper.data.Store
import com.zhousys.mobtimekeeper.data.Task
import com.zhousys.mobtimekeeper.data.fmtDuration
import com.zhousys.mobtimekeeper.data.inWindow
import com.zhousys.mobtimekeeper.databinding.FragmentSuperviseBinding
import com.zhousys.mobtimekeeper.engine.Engine
import com.zhousys.mobtimekeeper.platform.Foreground
import com.zhousys.mobtimekeeper.ui.common.CommonDialogs
import com.zhousys.mobtimekeeper.ui.common.TaskEditor
import com.zhousys.mobtimekeeper.ui.common.TaskRows
import com.zhousys.mobtimekeeper.ui.common.Ui
import kotlin.math.max

class SuperviseFragment : Fragment(R.layout.fragment_supervise) {

    private var _b: FragmentSuperviseBinding? = null
    private val b get() = _b!!

    private var tab = 0
    private var listSig: Any? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _b = FragmentSuperviseBinding.bind(view)
        b.tabPlay.setOnClickListener { switchTab(0) }
        b.tabApp.setOnClickListener { switchTab(1) }
        b.btnNew.setOnClickListener { newTask() }
        switchTab(0)
    }

    private fun key() = if (tab == 0) "supervise" else "app_supervise"

    private fun tasks(): MutableList<Task> = Store.listOf(key())

    private fun switchTab(i: Int) {
        tab = i
        Ui.paintChip(b.tabPlay, i == 0)
        Ui.paintChip(b.tabApp, i == 1)
        b.btnNew.text = if (i == 0) "＋ 新建" else "＋ 新建"
        listSig = null
        refresh(force = true)
    }

    private fun newTask() {
        if (tab == 0) {
            TaskEditor.supervise(requireContext(), null) { t ->
                Store.addTask("supervise", t)
                listSig = null
                refresh(force = true)
            }
        } else {
            TaskEditor.appSupervise(requireContext(), null) { t ->
                if (t.apps.isEmpty()) {
                    Toast.makeText(requireContext(), "先选一个要盯的应用", Toast.LENGTH_SHORT).show()
                    return@appSupervise
                }
                Store.addTask("app_supervise", t)
                listSig = null
                refresh(force = true)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh(force = true)
    }

    private fun refresh(force: Boolean = false) {
        val binding = _b ?: return
        updateBanner()
        val sig = key() + tasks().joinToString("|") {
            "${it.id}${it.enabled}${it.name}${it.type}${it.start}${it.end}${it.playMin}${it.restMin}${it.totalMin}${it.apps}${inWindow(it.start, it.end, it.weekdays)}"
        }
        if (!force && sig == listSig) return
        listSig = sig
        renderList()
    }

    private fun updateBanner() {
        val ctx = requireContext()
        val isPlay = tab == 0
        val active = tasks().firstOrNull { it.enabled && inWindow(it.start, it.end, it.weekdays) }

        if (active == null) {
            b.bannerTitle.text = if (isPlay) "当前没有生效的玩机时间控制" else "当前没有生效的应用时间控制"
            b.bannerValue.text = if (isPlay) "自由使用" else Engine.currentApp.ifEmpty { "自由使用" }
            b.bannerHint.text = ""
            b.bannerBar.visibility = View.GONE
            return
        }

        b.bannerBar.visibility = View.VISIBLE
        val day = Store.day()
        val used = if (isPlay) day.taskUse[active.id] ?: 0 else day.appUse[active.id] ?: 0
        val paused = Engine.pauseReason()

        if (isPlay) {
            b.bannerTitle.text = "时间控制中，${active.name}"
            if (active.type == "total") {
                val limit = active.totalMin * 60
                b.bannerValue.text = "${used / 60} / ${limit / 60} 分钟"
                b.bannerBar.value = if (limit > 0) used.toFloat() / limit else 1f
                b.bannerHint.text = if (limit <= 0)
                    "累计上限设为 0：时段内完全不许用，进入时段立即锁机"
                else {
                    val left = max(0, limit - used)
                    "时段内还能玩机约 ${left / 60} 分 ${left % 60} 秒"
                }
            } else {
                val limit = active.playMin * 60
                b.bannerValue.text = "已连续 ${fmtDuration(used)}"
                b.bannerBar.value = if (limit > 0) used.toFloat() / limit else 0f
                val left = max(0, limit - used)
                b.bannerHint.text = "再玩 ${left / 60} 分 ${left % 60} 秒后强制锁机 ${active.restMin} 分钟"
            }
        } else {
            val who = active.apps.map { Foreground.labelOf(it) }.distinct()
            b.bannerTitle.text = "应用时间控制中，${who.take(2).joinToString(" / ")}"
            if (active.type == "total") {
                val limit = active.totalMin * 60
                b.bannerValue.text = "${used / 60} / ${limit / 60} 分钟"
                b.bannerBar.value = if (limit > 0) used.toFloat() / limit else 1f
                b.bannerHint.text = if (limit <= 0) "累计上限设为 0：这个应用一打开就锁机"
                else "今天在这个应用上还剩 ${max(0, limit - used) / 60} 分钟"
            } else {
                val limit = active.playMin * 60
                b.bannerValue.text = "已连续 ${fmtDuration(used)}"
                b.bannerBar.value = if (limit > 0) used.toFloat() / limit else 0f
                b.bannerHint.text =
                    "再连续用 ${max(0, limit - used) / 60} 分钟就锁机 ${active.restMin} 分钟"
            }
        }

        if (paused.isNotEmpty() && paused != "锁机中") {
            b.bannerHint.text = "${b.bannerHint.text}（计时暂停：$paused）"
        }
    }

    private fun renderList() {
        val ctx = requireContext()
        b.taskList.removeAllViews()
        val list = tasks()
        if (list.isEmpty()) {
            b.taskList.addView(Ui.emptyCard(ctx, if (tab == 0)
                "还没有玩机时间控制任务。\n新建一个，比如「连续玩机 45 分钟，强制休息 5 分钟」。"
            else
                "还没有应用时间控制任务。\n比如「某短视频连续使用 20 分钟，锁机 10 分钟」。"))
            return
        }

        list.forEach { t ->
            val active = t.enabled && inWindow(t.start, t.end, t.weekdays)
            val isPlay = tab == 0
            val apps = t.apps.map { Foreground.labelOf(it) }.distinct()

            var desc: String
            var tag = ""
            var tagFg = R.color.green_d
            var tagBg = R.color.green_l

            if (isPlay) {
                desc = if (t.type == "total") {
                    if (t.totalMin <= 0) "时段内完全禁止玩机，进入时段立即锁机"
                    else "时段内累计玩机上限 ${t.totalMin} 分钟，超出后锁机到时段结束"
                } else {
                    "连续玩机 ${t.playMin} 分钟后，强制锁机 ${t.restMin} 分钟"
                }
            } else {
                tag = if (apps.size > 1) "${apps[0]} +${apps.size - 1} 个"
                else (apps.firstOrNull() ?: "未指定应用")
                tagFg = R.color.blue
                tagBg = R.color.blue_l
                val who = if (apps.size > 1) "这些应用" else "这个应用"
                desc = if (t.type == "total") {
                    if (t.totalMin <= 0) "$who 一打开就锁机"
                    else "时段内累计使用上限 ${t.totalMin} 分钟，超出后锁机到时段结束"
                } else {
                    "连续使用 ${t.playMin} 分钟后，强制锁机 ${t.restMin} 分钟"
                }
            }

            if (!t.enabled) {
                tag = "已关闭"
                tagFg = R.color.muted
                tagBg = R.color.page
            } else if (active) {
                tag = "生效中"
                tagFg = R.color.green_d
                tagBg = R.color.green_l
            }

            b.taskList.addView(
                TaskRows.build(
                    ctx = ctx,
                    title = t.name,
                    desc = desc,
                    meta = TaskRows.timeRange(t.start, t.end, t.weekdays),
                    enabled = t.enabled,
                    tagText = tag,
                    tagFg = tagFg,
                    tagBg = tagBg,
                    onToggle = {
                        Store.toggleTask(key(), t.id, it)
                        listSig = null
                        refresh(force = true)
                    },
                    actions = listOf(
                        Triple("复制", R.color.muted, {
                            if (tab == 0) {
                                TaskEditor.supervise(requireContext(), t.copy(id = "")) { nt ->
                                    nt.id = ""
                                    Store.addTask("supervise", nt)
                                    listSig = null
                                    refresh(force = true)
                                }
                            } else {
                                TaskEditor.appSupervise(requireContext(), t.copy(id = "")) { nt ->
                                    nt.id = ""
                                    Store.addTask("app_supervise", nt)
                                    listSig = null
                                    refresh(force = true)
                                }
                            }
                        }),
                        Triple("编辑", R.color.green_d, {
                            if (tab == 0) {
                                TaskEditor.supervise(requireContext(), t) { nt ->
                                    Store.updateTask("supervise", nt)
                                    listSig = null
                                    refresh(force = true)
                                }
                            } else {
                                TaskEditor.appSupervise(requireContext(), t) { nt ->
                                    Store.updateTask("app_supervise", nt)
                                    listSig = null
                                    refresh(force = true)
                                }
                            }
                        }),
                        Triple("删除", R.color.red, {
                            CommonDialogs.confirm(requireContext(), "删除任务",
                                "删掉「${t.name}」？", "删除", true) {
                                Store.deleteTask(key(), t.id)
                                listSig = null
                                refresh(force = true)
                            }
                        }),
                    ),
                )
            )
        }
    }
}
