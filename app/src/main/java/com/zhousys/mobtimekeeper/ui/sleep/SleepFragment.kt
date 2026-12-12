package com.zhousys.mobtimekeeper.ui.sleep

import android.os.Bundle
import android.view.View
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.zhousys.mobtimekeeper.R
import com.zhousys.mobtimekeeper.data.Store
import com.zhousys.mobtimekeeper.data.inWindow
import com.zhousys.mobtimekeeper.databinding.FragmentSleepBinding
import com.zhousys.mobtimekeeper.ui.common.CommonDialogs
import com.zhousys.mobtimekeeper.ui.common.TaskEditor
import com.zhousys.mobtimekeeper.ui.common.TaskRows
import com.zhousys.mobtimekeeper.ui.common.Ui

class SleepFragment : Fragment(R.layout.fragment_sleep) {

    private var _b: FragmentSleepBinding? = null
    private val b get() = _b!!

    private var sig: Any? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _b = FragmentSleepBinding.bind(view)
        b.btnNew.setOnClickListener {
            TaskEditor.sleep(requireContext(), null) { t ->
                Store.addTask("sleep", t)
                sig = null
                refresh(force = true)
            }
        }
        b.stateInfo.setOnClickListener {
            androidx.appcompat.app.AlertDialog.Builder(requireContext(), R.style.Dialog_Keeper)
                .setMessage(b.stateInfo.tag?.toString() ?: "时段内会全屏锁机，可用积分跳过。")
                .setPositiveButton("知道了", null)
                .show()
        }
        refresh(force = true)
    }

    override fun onResume() {
        super.onResume()
        refresh(force = true)
    }

    private fun refresh(force: Boolean = false) {
        val binding = _b ?: return
        val ctx = requireContext()

        val current = Store.sleep.firstOrNull { it.enabled && inWindow(it.start, it.end, it.weekdays) }
        if (current != null) {
            binding.stateDot.setTextColor(ContextCompat.getColor(ctx, R.color.green))
            binding.stateText.text = "长专注时段中，${current.name}"
            binding.stateInfo.tag = "${current.start} — 次日 ${current.end}，已全屏锁机。"
        } else {
            binding.stateDot.setTextColor(ContextCompat.getColor(ctx, R.color.muted))
            binding.stateText.text = "当前未在长专注时段"
            binding.stateInfo.tag = "时段内会全屏锁机，可用积分跳过。"
        }

        val newSig = Store.sleep.joinToString("|") {
            "${it.id}${it.enabled}${it.name}${it.start}${it.end}${it.weekdays}${inWindow(it.start, it.end, it.weekdays)}"
        }
        if (!force && newSig == sig) return
        sig = newSig

        binding.sleepList.removeAllViews()
        if (Store.sleep.isEmpty()) {
            binding.sleepList.addView(Ui.emptyCard(ctx,
                "还没有长专注计划。\n新建一个「23:00 — 次日 06:00」，到点自动锁机。"))
            return
        }

        Store.sleep.forEach { t ->
            val active = t.enabled && inWindow(t.start, t.end, t.weekdays)
            val tag = when {
                !t.enabled -> "已关闭"
                active -> "生效中"
                else -> ""
            }
            binding.sleepList.addView(
                TaskRows.build(
                    ctx = ctx,
                    title = t.name,
                    desc = "到点后全屏锁机，可用积分跳过",
                    meta = TaskRows.timeRange(t.start, t.end, t.weekdays),
                    enabled = t.enabled,
                    tagText = tag,
                    tagFg = if (tag == "已关闭") R.color.muted else R.color.green_d,
                    tagBg = if (tag == "已关闭") R.color.page else R.color.green_l,
                    onToggle = {
                        Store.toggleTask("sleep", t.id, it)
                        sig = null
                        refresh(force = true)
                    },
                    actions = listOf(
                        Triple("复制", R.color.muted, {
                            TaskEditor.sleep(requireContext(), t.copy(id = "")) { nt ->
                                nt.id = ""
                                Store.addTask("sleep", nt)
                                sig = null
                                refresh(force = true)
                            }
                        }),
                        Triple("编辑", R.color.green_d, {
                            TaskEditor.sleep(requireContext(), t) { nt ->
                                Store.updateTask("sleep", nt)
                                sig = null
                                refresh(force = true)
                            }
                        }),
                        Triple("删除", R.color.red, {
                            CommonDialogs.confirm(requireContext(), "删除计划",
                                "删掉「${t.name}」？", "删除", true) {
                                Store.deleteTask("sleep", t.id)
                                sig = null
                                refresh(force = true)
                            }
                        }),
                    ),
                )
            )
        }
    }
}
