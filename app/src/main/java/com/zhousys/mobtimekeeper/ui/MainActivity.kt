package com.zhousys.mobtimekeeper.ui

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import androidx.lifecycle.Lifecycle
import com.zhousys.mobtimekeeper.KeeperApp
import com.zhousys.mobtimekeeper.R
import com.zhousys.mobtimekeeper.databinding.ActivityMainBinding
import com.zhousys.mobtimekeeper.engine.Engine
import com.zhousys.mobtimekeeper.platform.Foreground
import com.zhousys.mobtimekeeper.service.KeeperService
import com.zhousys.mobtimekeeper.ui.me.MeFragment
import com.zhousys.mobtimekeeper.ui.pomodoro.PomodoroFragment
import com.zhousys.mobtimekeeper.ui.sleep.SleepFragment
import com.zhousys.mobtimekeeper.ui.stats.StatsFragment
import com.zhousys.mobtimekeeper.ui.supervise.SuperviseFragment

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var pages: List<Fragment>
    private var index = 0

    private val titles = listOf(
        Triple("番茄", "专注时全屏锁机，休息时放开；白名单程序仍可用", R.drawable.ic_timer),
        Triple("时间控制", "限制玩机时长，或者盯住某个应用", R.drawable.ic_shield),
        Triple("长专注", "设定一段时间，到点就全屏锁机", R.drawable.ic_moon),
        Triple("统计", "看看时间都花在哪儿了", R.drawable.ic_chart),
        Triple("我的", "", R.drawable.ic_user),
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        KeeperApp.ensure(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        pages = listOf(
            PomodoroFragment(),
            SuperviseFragment(),
            SleepFragment(),
            StatsFragment(),
            MeFragment(),
        )

        val saved = savedInstanceState?.getInt("tab") ?: 0
        index = saved
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            pages.forEach { f -> add(R.id.container, f, f.javaClass.simpleName + pages.indexOf(f)) }
        }
        selectTab(saved, force = true)

        navItems().forEachIndexed { i, item ->
            item.setOnClickListener { selectTab(i) }
        }

        binding.pageInfo.setOnClickListener {
            val msg = titles[index].second
            if (msg.isNotEmpty()) {
                AlertDialog.Builder(this, R.style.Dialog_Keeper)
                    .setMessage(msg)
                    .setPositiveButton("知道了", null)
                    .show()
            }
        }

        binding.statusChip.setOnClickListener {
            if (!Foreground.hasPermission(this)) {
                Foreground.openPermissionSettings(this)
            } else {
                selectTab(4)
            }
        }

        startKeeper()
        Engine.addListener { updateStatusChip() }
    }

    private fun navItems(): List<LinearLayout> = listOf(
        binding.navPomodoro, binding.navSupervise, binding.navSleep, binding.navStats, binding.navMe
    )

    private fun navIcons(): List<ImageView> = listOf(
        binding.navPomodoroIcon, binding.navSuperviseIcon, binding.navSleepIcon,
        binding.navStatsIcon, binding.navMeIcon
    )

    private fun navTexts(): List<TextView> = listOf(
        binding.navPomodoroText, binding.navSuperviseText, binding.navSleepText,
        binding.navStatsText, binding.navMeText
    )

    private fun selectTab(i: Int, force: Boolean = false) {
        if (i == index && !force) return
        index = i
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            pages.forEachIndexed { idx, f ->
                if (idx == i) {
                    show(f)
                    setMaxLifecycle(f, Lifecycle.State.RESUMED)
                } else {
                    hide(f)
                    setMaxLifecycle(f, Lifecycle.State.STARTED)
                }
            }
        }
        binding.pageTitle.text = titles[i].first
        binding.pageInfo.visibility = if (titles[i].second.isEmpty()) View.GONE else View.VISIBLE

        val on = ContextCompat.getColor(this, R.color.green)
        val off = ContextCompat.getColor(this, R.color.muted)
        navIcons().forEachIndexed { idx, iv -> iv.setColorFilter(if (idx == i) on else off) }
        navTexts().forEachIndexed { idx, tv ->
            tv.setTextColor(if (idx == i) on else off)
            tv.setTypeface(null, if (idx == i) Typeface.BOLD else Typeface.NORMAL)
        }
        updateStatusChip()
    }

    private fun updateStatusChip() {
        val hasPerm = Foreground.hasPermission(this)
        if (!hasPerm) {
            binding.statusChip.text = "未授予使用情况权限"
            binding.statusChip.setTextColor(ContextCompat.getColor(this, R.color.red))
            return
        }
        val text = Engine.activeTaskText()
        if (binding.statusChip.text.toString() != text) {
            binding.statusChip.text = text
            binding.statusChip.setTextColor(ContextCompat.getColor(this, R.color.green_d))
            binding.statusChip.setBackgroundResource(R.drawable.bg_chip)
        }
    }

    private fun startKeeper() {
        val intent = Intent(this, KeeperService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }

    override fun onResume() {
        super.onResume()
        updateStatusChip()
        startKeeper()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", index)
    }
}
