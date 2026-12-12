package com.zhousys.mobtimekeeper.ui.me

import android.Manifest
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import com.google.android.material.switchmaterial.SwitchMaterial
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.zhousys.mobtimekeeper.R
import com.zhousys.mobtimekeeper.data.Store
import com.zhousys.mobtimekeeper.data.Task
import com.zhousys.mobtimekeeper.data.todayKey
import com.zhousys.mobtimekeeper.databinding.FragmentMeBinding
import com.zhousys.mobtimekeeper.platform.Foreground
import com.zhousys.mobtimekeeper.ui.common.CommonDialogs
import com.zhousys.mobtimekeeper.ui.common.Ui
import com.zhousys.mobtimekeeper.wall.KeeperWallpaperService

class MeFragment : Fragment(R.layout.fragment_me) {

    private var _b: FragmentMeBinding? = null
    private val b get() = _b!!

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _b = FragmentMeBinding.bind(view)
        build()
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    private val ctx get() = requireContext()
    private fun dp(v: Number) = Ui.dp(ctx, v)

    private fun build() {
        b.content.removeAllViews()
        buildProfile()
        buildLockWhitelist()
        buildSettings()
        buildSuperviseWhitelist()
        buildPermissions()
        buildAbout()
    }

    private fun card(padding: Int = 18): LinearLayout {
        val (c, box) = Ui.card(ctx, padding)
        b.content.addView(c)
        return box
    }

    private fun titleRow(text: String, info: String? = null, right: String = ""): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(Ui.label(ctx, text, 15f, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (!info.isNullOrEmpty()) {
            row.addView(Ui.infoDot(ctx, info))
        }
        if (right.isNotEmpty()) {
            row.addView(Ui.label(ctx, right, 12f, false, R.color.muted))
        }
        return row
    }

    private fun buildProfile() {
        val box = card(20)
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val avatar = TextView(ctx).apply {
            text = "自"
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(ctx.getColor(R.color.green_d))
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ctx.getColor(R.color.green_l))
                setStroke(dp(1), 0xFFCDEBDA.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(dp(58), dp(58))
        }
        row.addView(avatar)

        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(Ui.label(ctx, "自律的我", 17f, true))
        col.addView(Ui.label(ctx, "连续打卡 ${Store.profile.streak} 天", 12f, false, R.color.muted))
        row.addView(col)

        val pointsCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        pointsCol.addView(TextView(ctx).apply {
            text = "${Store.profile.points}"
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(ctx.getColor(R.color.orange))
            gravity = Gravity.END
        })
        val pRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        pRow.addView(Ui.label(ctx, "积分", 12f, false, R.color.muted))
        pRow.addView(Ui.infoDot(ctx,
            "积分可以用于跳过锁机，跳过一次消耗 ${Store.settings.skipCost} 积分。完成番茄和每日打卡会加分。"))
        pointsCol.addView(pRow)
        row.addView(pointsCol)
        box.addView(row)

        val checked = Store.profile.lastCheckin == todayKey()
        val btn = TextView(ctx).apply {
            text = if (checked) "今天已打卡" else "今日打卡"
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(ctx.getColor(if (checked) R.color.muted else R.color.white))
            setBackgroundResource(if (checked) R.drawable.bg_btn_ghost else R.drawable.bg_btn_primary)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42)
            ).apply { topMargin = dp(16) }
        }
        btn.setOnClickListener {
            if (checked) return@setOnClickListener
            val (ok, gain) = Store.checkin()
            Toast.makeText(ctx, if (ok) "打卡成功，+$gain 积分" else "今天已经打过卡了", Toast.LENGTH_SHORT).show()
            build()
        }
        box.addView(btn)
    }

    private fun buildLockWhitelist() {
        val list = Store.settings.whitelist
        val box = card()
        box.addView(titleRow("锁机白名单",
            "锁机期间这些应用仍然能正常使用，切到其他应用会被立刻盖住。系统核心程序（桌面、输入法、来电等）已自动放行。",
            if (list.isEmpty()) "" else "已放行 ${displayNames(list).size} 个应用"))

        val addRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        val input = EditText(ctx).apply {
            hint = "输入应用名，比如 微信、B站"
            textSize = 13f
            setSingleLine()
            setTextColor(ctx.getColor(R.color.ink))
            setHintTextColor(ctx.getColor(R.color.muted))
            setBackgroundResource(R.drawable.bg_input)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        addRow.addView(input)
        addRow.addView(Ui.ghostButton(ctx, "添加", {
            val name = input.text.toString().trim()
            if (name.isNotEmpty() && !list.contains(name)) {
                list.add(name)
                Store.save()
                build()
            } else {
                input.setText("")
            }
        }), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { marginStart = dp(8) })
        addRow.addView(Ui.ghostButton(ctx, "选取", {
            CommonDialogs.pickApps(ctx, displayNames(list)) { picked ->
                picked.forEach { (name, pkg) ->
                    if (name.isNotEmpty() && !list.contains(name)) list.add(name)
                    if (pkg.isNotEmpty() && !list.contains(pkg)) list.add(pkg)
                }
                Store.save()
                build()
            }
        }), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { marginStart = dp(8) })
        box.addView(addRow)

        if (list.isEmpty()) {
            box.addView(Ui.label(ctx, "白名单为空，锁机时所有应用都会被挡住", 12f, false, R.color.muted)
                .apply { setPadding(0, dp(10), 0, dp(4)) })
        } else {
            displayNames(list).forEach { name ->
                box.addView(kvRow(name, R.color.green) {
                    removeByName(list, name)
                    Store.save()
                    build()
                })
            }
        }
    }

    private fun buildSuperviseWhitelist() {
        val list = Store.settings.superviseWhitelist
        val box = card()
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(Ui.label(ctx, "时间控制白名单", 15f, true))
        head.addView(Ui.infoDot(ctx,
            "用这些应用的时间不算进任何时间控制。和上面的锁机白名单互相独立：那边管「锁机时放不放行」，这边只管「时间控制计不计时」。"))
        head.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        head.addView(Ui.ghostButton(ctx, "同步锁机白名单", {
            var added = 0
            Store.settings.whitelist.forEach { w ->
                if (!list.contains(w)) {
                    list.add(w); added++
                }
            }
            Store.save()
            Toast.makeText(ctx,
                if (added > 0) "已同步 $added 项" else "锁机白名单里没有新的项可同步",
                Toast.LENGTH_SHORT).show()
            build()
        }))
        box.addView(head)

        val addRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        val input = EditText(ctx).apply {
            hint = "输入应用名，比如 微信"
            textSize = 13f
            setSingleLine()
            setTextColor(ctx.getColor(R.color.ink))
            setHintTextColor(ctx.getColor(R.color.muted))
            setBackgroundResource(R.drawable.bg_input)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        addRow.addView(input)
        addRow.addView(Ui.ghostButton(ctx, "添加", {
            val name = input.text.toString().trim()
            if (name.isNotEmpty() && !list.contains(name)) {
                list.add(name)
                Store.save()
                build()
            }
        }), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { marginStart = dp(8) })
        addRow.addView(Ui.ghostButton(ctx, "选取", {
            CommonDialogs.pickApps(ctx, displayNames(list)) { picked ->
                picked.forEach { (name, pkg) ->
                    if (name.isNotEmpty() && !list.contains(name)) list.add(name)
                    if (pkg.isNotEmpty() && !list.contains(pkg)) list.add(pkg)
                }
                Store.save()
                build()
            }
        }), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { marginStart = dp(8) })
        box.addView(addRow)

        if (list.isEmpty()) {
            box.addView(Ui.label(ctx, "名单为空，所有应用的用时都计入时间控制", 12f, false, R.color.muted)
                .apply { setPadding(0, dp(10), 0, dp(4)) })
        } else {
            displayNames(list).forEach { name ->
                box.addView(kvRow(name, R.color.blue) {
                    removeByName(list, name)
                    Store.save()
                    build()
                })
            }
        }
    }

    private fun buildSettings() {
        val box = card()
        box.addView(titleRow("专注与锁机"))

        box.addView(valueRow("默认专注时长", "${Store.settings.workMin} 分钟") {
            CommonDialogs.pickNumber(ctx, "默认专注时长", 1, 300, Store.settings.workMin, "分钟") {
                Store.settings.workMin = it; Store.save(); build()
            }
        })
        box.addView(valueRow("番茄休息时长", "${Store.settings.restMin} 分钟") {
            CommonDialogs.pickNumber(ctx, "番茄休息时长", 1, 60, Store.settings.restMin, "分钟") {
                Store.settings.restMin = it; Store.save(); build()
            }
        })
        box.addView(valueRow("跳过锁机消耗", "${Store.settings.skipCost} 积分") {
            CommonDialogs.pickNumber(ctx, "跳过锁机消耗", 0, 200, Store.settings.skipCost, "积分") {
                Store.settings.skipCost = it; Store.save(); build()
            }
        })
        box.addView(textRow("锁机页格言", Store.settings.motto, "显示在全屏锁机页上") { v ->
            Store.settings.motto = v.take(40)
            Store.save()
        })
        box.addView(textRow("今日目标", Store.settings.goal, "") { v ->
            Store.settings.goal = v.take(30)
            Store.save()
        })
        box.addView(switchRow("开机自启", "重启手机后自动开始守护（需要系统允许后台自启）",
            Store.settings.autostart) {
            Store.settings.autostart = it
            Store.save()
        })
        box.addView(switchRow("悬浮窗", "常驻小窗显示剩余时间", Store.settings.floatWindow) {
            Store.settings.floatWindow = it
            Store.save()
            if (it && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(ctx)) {
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${ctx.packageName}")))
                } catch (e: Exception) {
                }
            }
        })
    }

    private fun buildPermissions() {
        val box = card()
        box.addView(titleRow("权限与运行",
            "这几项不开，锁机和时间控制都不工作。国产系统建议同时允许「自启动」和「后台运行」。"))

        val usageOk = Foreground.hasPermission(ctx)
        box.addView(permRow("使用情况访问权限", "判断你正在用什么应用，统计各应用时长",
            usageOk, if (usageOk) null else ({ Foreground.openPermissionSettings(ctx) })))

        val overlayOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(ctx)
        box.addView(permRow("悬浮窗权限", "锁机就靠它盖住屏幕。不开的话，打开抖音、游戏时拦不住",
            overlayOk, if (overlayOk) null else ({
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${ctx.packageName}")))
                } catch (e: Exception) {
                }
            })))

        val notifyOk = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        box.addView(permRow("通知权限", "常驻通知要被允许显示，不然服务容易被系统清掉",
            notifyOk, if (notifyOk) null else ({
                if (Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 9)
                }
            })))

        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        val ignoreOk = pm.isIgnoringBatteryOptimizations(ctx.packageName)
        box.addView(permRow("电池优化白名单", "不加白名单，后台计时可能被系统休眠打断",
            ignoreOk, if (ignoreOk) null else ({
                try {
                    startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${ctx.packageName}")))
                } catch (e: Exception) {
                }
            })))

        box.addView(valueRow("后台运行设置", "华为 / 小米 / OPPO 必看") { showRomGuide() })

        val wallOk = isOurWallpaper()
        box.addView(permRow("动态壁纸（后台加固）",
            "把桌面壁纸换成这个，进程优先级更高、不容易被系统清掉，桌面上还能看剩余时间",
            wallOk, if (wallOk) null else ({ openWallpaperPicker() })))

        box.addView(valueRow("壁纸显示内容", wallSummary()) { openWallpaperSettings() })
    }

    private fun wallSummary(): String {
        val st = Store.settings
        val on = mutableListOf<String>()
        if (st.wallBg.isNotEmpty()) on.add("自定义背景")
        if (st.wallTime) on.add("时间")
        if (st.wallDate) on.add("日期")
        if (st.wallTask) on.add("专注倒计时")
        if (st.wallStats) on.add("今日统计")
        if (st.wallMotto) on.add("格言")
        return if (on.isEmpty()) "什么都没有（只剩背景）" else on.joinToString(" · ")
    }

    private val pickBg = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            requireContext().contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (e: Exception) {
        }
        Store.settings.wallBg = uri.toString()
        Store.save()
        build()
    }

    private fun openWallpaperSettings() {
        if (!isAdded) return
        val st = Store.settings
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(6), dp(18), dp(2))
        }

        val bgState = TextView(ctx).apply {
            text = if (st.wallBg.isEmpty()) "当前：默认墨绿渐变" else "当前：你选的图片"
            textSize = 12f
            setTextColor(ContextCompat.getColor(ctx, R.color.muted))
            setPadding(0, 0, 0, dp(6))
        }
        box.addView(bgState)

        box.addView(TextView(ctx).apply {
            text = "显示内容"
            textSize = 12f
            setTextColor(ContextCompat.getColor(ctx, R.color.muted))
            setPadding(0, dp(10), 0, 0)
        })

        fun addSwitch(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
            box.addView(SwitchMaterial(ctx).apply {
                text = label
                textSize = 13.5f
                isChecked = value
                setPadding(0, dp(6), 0, dp(6))
                setOnCheckedChangeListener { _, checked ->
                    onChange(checked)
                    Store.save()
                    bgState.text = if (Store.settings.wallBg.isEmpty()) "当前：默认墨绿渐变" else "当前：你选的图片"
                }
            })
        }

        addSwitch("时间", st.wallTime) { Store.settings.wallTime = it }
        addSwitch("日期", st.wallDate) { Store.settings.wallDate = it }
        addSwitch("专注倒计时 / 锁机剩余", st.wallTask) { Store.settings.wallTask = it }
        addSwitch("今日用机、番茄、锁机次数", st.wallStats) { Store.settings.wallStats = it }
        addSwitch("格言", st.wallMotto) { Store.settings.wallMotto = it }

        AlertDialog.Builder(ctx, R.style.Dialog_Keeper)
            .setTitle("壁纸设置")
            .setView(ScrollView(ctx).apply { addView(box) })
            .setPositiveButton("选择背景图") { _, _ -> pickBg.launch(arrayOf("image/*")) }
            .setNeutralButton("恢复默认") { _, _ ->
                Store.settings.wallBg = ""
                Store.save()
                build()
            }
            .setNegativeButton("完成") { _, _ -> build() }
            .show()
    }

    private fun showRomGuide() {
        val body = """
锁机在后台盖不住屏幕，绝大多数情况是这里没开。

【华为 / 荣耀】
设置 → 应用和服务 → 应用启动管理 → 找到「自律使用手机」
→ 关闭「自动管理」，打开「允许自启动」「允许关联启动」「允许后台活动」
→ 再到 设置 → 应用 → 自律使用手机 → 权限 → 打开「悬浮窗」「后台弹出界面」

【小米 / Redmi】
设置 → 应用设置 → 应用管理 → 自律使用手机
→ 自启动 打开；省电策略 设为「无限制」
→ 权限管理 → 后台弹出界面 打开

【OPPO / 一加 / vivo】
设置 → 电池 → 后台耗电管理 → 允许「后台高耗电」与「允许后台活动」

【通用】
设置 → 应用 → 自律使用手机 → 电池 → 选「不限制」

说明：悬浮窗权限给了之后，锁机走的是悬浮窗遮罩，对「后台弹出界面」的依赖会小很多；
但「后台活动」不放开，服务仍可能被系统冻结。
        """.trimIndent()

        AlertDialog.Builder(ctx, R.style.Dialog_Keeper)
            .setTitle("后台运行设置")
            .setMessage(body)
            .setPositiveButton("打开应用详情页") { _, _ ->
                try {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${ctx.packageName}"))
                    )
                } catch (e: Exception) {
                }
            }
            .setNegativeButton("知道了", null)
            .show()
    }

    private fun isOurWallpaper(): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val info = WallpaperManager.getInstance(ctx).wallpaperInfo
            info?.serviceName == KeeperWallpaperService::class.java.name
        } else {
            false
        }
    } catch (e: Exception) {
        false
    }

    private fun openWallpaperPicker() {
        val comp = ComponentName(ctx.packageName, KeeperWallpaperService::class.java.name)
        try {
            startActivity(
                Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                    .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, comp)
            )
        } catch (e: Exception) {
            try {
                startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
            } catch (e2: Exception) {
                Toast.makeText(ctx, "这台手机没提供动态壁纸选择器", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun permRow(text: String, hint: String, ok: Boolean, action: (() -> Unit)?): View {
        val d = resources.displayMetrics.density
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (9 * d).toInt(), 0, (9 * d).toInt())
        }
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(Ui.label(ctx, text, 13.5f))
        col.addView(Ui.label(ctx, hint, 11f, false, R.color.muted))
        row.addView(col)
        row.addView(TextView(ctx).apply {
            this.text = if (action == null) "已开启" else "去开启"
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(ctx.getColor(if (ok) R.color.green_d else R.color.red))
            setPadding((10 * d).toInt(), (6 * d).toInt(), (4 * d).toInt(), (6 * d).toInt())
            if (action != null) setOnClickListener { action() }
        })
        return row
    }

    private fun buildAbout() {
        val box = card()
        box.addView(titleRow("数据与程序",
            "所有数据都留在本机，不上传、不联网。卸载应用会一并清除。"))
        box.addView(Ui.label(ctx, "数据保存在应用私有目录，不上传云端", 12f, false, R.color.muted)
            .apply { setPadding(0, dp(6), 0, dp(10)) })

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(Ui.ghostButton(ctx, "关于", { showAbout() }))
        row.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        row.addView(Ui.label(ctx, "v1.0.0", 11f, false, R.color.muted))
        box.addView(row)
    }

    private fun showAbout() {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(10), dp(24), dp(6))
        }
        val d = resources.displayMetrics.density
        box.addView(TextView(ctx).apply {
            text = "自律使用手机"
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(ctx.getColor(R.color.green))
            gravity = Gravity.CENTER
        })
        box.addView(Ui.label(ctx, "软件由 AI 生成", 12f, false, R.color.muted).apply {
            gravity = Gravity.CENTER
            setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
        })
        box.addView(Ui.label(ctx, "ZhouSys", 13f, true, R.color.ink).apply {
            gravity = Gravity.CENTER
        })
        AlertDialog.Builder(ctx, R.style.Dialog_Keeper)
            .setView(box)
            .setPositiveButton("知道了", null)
            .show()
    }

    private fun valueRow(label: String, value: String, onClick: () -> Unit): View {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(9), 0, dp(9))
        }
        row.addView(Ui.label(ctx, label, 13.5f),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(TextView(ctx).apply {
            text = value
            textSize = 13f
            setTextColor(ctx.getColor(R.color.muted))
            setBackgroundResource(R.drawable.bg_input)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener { onClick() }
        })
        return row
    }

    private fun textRow(label: String, value: String, hint: String, onChange: (String) -> Unit): View {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(4))
        }
        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(Ui.label(ctx, label, 13.5f),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (hint.isNotEmpty()) head.addView(Ui.infoDot(ctx, hint))
        col.addView(head)
        val edit = EditText(ctx).apply {
            setText(value)
            textSize = 13.5f
            setSingleLine()
            setTextColor(ctx.getColor(R.color.ink))
            setBackgroundResource(R.drawable.bg_input)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnFocusChangeListener { _, has ->
                if (!has) onChange(text.toString().trim())
            }
        }
        col.addView(edit)
        return col
    }

    private fun switchRow(label: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, dp(7))
        }
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(Ui.label(ctx, label, 13.5f))
        col.addView(Ui.label(ctx, hint, 11f, false, R.color.muted))
        row.addView(col)
        row.addView(SwitchMaterial(ctx).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, v -> onChange(v) }
        })
        return row
    }

    private fun kvRow(name: String, dotColor: Int, onRemove: () -> Unit): View {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(0))
        }
        row.addView(TextView(ctx).apply {
            text = "●"
            textSize = 9f
            setTextColor(ContextCompat.getColor(ctx, dotColor))
            setPadding(0, 0, dp(8), 0)
        })
        row.addView(Ui.label(ctx, name, 13f),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Ui.linkButton(ctx, "移出", R.color.red) { onRemove() })
        return row
    }

    private fun displayNames(list: List<String>): List<String> {
        val out = mutableListOf<String>()
        list.forEach { item ->
            val label = if (item.contains(".")) Foreground.labelOf(item) else item
            if (label.isNotEmpty() && !out.contains(label)) out.add(label)
        }
        return out
    }

    private fun removeByName(list: MutableList<String>, shown: String) {
        list.removeAll { item ->
            (if (item.contains(".")) Foreground.labelOf(item) else item) == shown
        }
    }
}
