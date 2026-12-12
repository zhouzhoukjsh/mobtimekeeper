package com.zhousys.mobtimekeeper.platform

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.zhousys.mobtimekeeper.KeeperApp

val LOCK_EXEMPT: List<String> = listOf(
    "com.android.dialer",
    "com.google.android.dialer",
    "com.android.incallui",
    "com.android.phone",
    "com.android.server.telecom",
    "com.android.systemui",

    "com.android.settings",
    "com.android.permissioncontroller",
    "com.android.inputmethod.latin",
    "com.google.android.inputmethod.latin",
    "com.sohu.inputmethod.sogou",
    "com.iflytek.inputmethod",
    "com.baidu.input",
    "com.tencent.wetype",
)

val SYSTEM_WHITELIST: List<String> = listOf(
    "com.android.systemui",
    "com.android.settings",
    "com.android.permissioncontroller",
    "com.android.dialer",
    "com.google.android.dialer",
    "com.android.phone",
    "com.android.incallui",
    "com.android.inputmethod",
    "com.google.android.inputmethod.latin",
    "com.sohu.inputmethod.sogou",
    "com.iflytek.inputmethod",
    "com.baidu.input",
    "com.tencent.wetype",
    "com.touchtype.swiftkey",
)

fun whitelistMatch(item: String, pkg: String, name: String): Boolean {
    val it = item.trim().lowercase()
    if (it.isEmpty()) return false
    if (pkg.equals(Foreground.SELF_PKG, true)) return false
    val p = pkg.lowercase()
    val n = name.lowercase()
    return if (it.contains(".")) {
        p == it || p.startsWith("$it.")
    } else {
        (n.isNotEmpty() && (n == it || n.contains(it))) || (p.isNotEmpty() && p == it)
    }
}

private var homeCache: List<String> = emptyList()
private var homeCacheTs = 0L

fun homePackages(): List<String> {
    val now = System.currentTimeMillis()
    if (now - homeCacheTs < 10_000 && homeCache.isNotEmpty()) return homeCache
    homeCache = try {
        val pm = KeeperApp.ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        pm.queryIntentActivities(i, 0).map { it.activityInfo.packageName }
    } catch (e: Exception) {
        emptyList()
    }
    homeCacheTs = now
    return homeCache
}

fun isHomeApp(pkg: String): Boolean = pkg.isNotEmpty() && homePackages().contains(pkg)

object Foreground {

    val SELF_PKG: String
        get() = try {
            KeeperApp.ctx.packageName
        } catch (e: Exception) {
            "com.zhousys.mobtimekeeper"
        }

    private val nameCache = HashMap<String, String>()
    private var lastPkg = ""
    private var lastLabel = ""

    fun hasPermission(ctx: Context): Boolean {
        val appOps = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openPermissionSettings(ctx: Context) {
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
        }
    }

    fun current(): Pair<String, String> {
        if (!hasPermission(KeeperApp.ctx)) return "" to ""
        val usm = KeeperApp.ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val begin = end - 60_000L
        val events = try {
            usm.queryEvents(begin, end)
        } catch (e: Exception) {
            null
        } ?: return "" to ""

        var pkg = ""
        val ev = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            @Suppress("DEPRECATION")
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (ev.eventType == fgType) {
                pkg = ev.packageName
            }
        }
        if (pkg.isEmpty()) return lastPkg to lastLabel

        lastPkg = pkg
        lastLabel = labelOf(pkg)
        return pkg to lastLabel
    }

    fun labelOf(pkg: String): String {
        if (pkg == SELF_PKG) return "自律使用手机"
        nameCache[pkg]?.let { return it }
        val label = try {
            val pm = KeeperApp.ctx.packageManager
            val info = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(info).toString()
        } catch (e: Exception) {
            pkg.substringAfterLast('.')
        }
        nameCache[pkg] = label
        return label
    }

    fun installedApps(): List<Pair<String, String>> {
        val ctx = KeeperApp.safeCtx() ?: return emptyList()
        val pm = ctx.packageManager
        val out = mutableListOf<Pair<String, String>>()
        val seen = HashSet<String>()
        try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION")
            val list = pm.queryIntentActivities(intent, 0)
            for (ri in list) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == SELF_PKG) continue
                if (seen.contains(pkg)) continue
                seen.add(pkg)
                val label = try {
                    ri.loadLabel(pm).toString()
                } catch (e: Exception) {
                    pkg.substringAfterLast('.')
                }
                out.add(pkg to label)
            }
        } catch (e: Exception) {
            android.util.Log.e("Keeper", "读取应用列表失败: ${e.message}", e)
        }
        out.sortBy { it.second }
        return out
    }

}

fun resolvePackage(nameOrPkg: String): String {
    val apps = Foreground.installedApps()
    apps.firstOrNull { it.first == nameOrPkg }?.let { return it.first }
    apps.firstOrNull { it.second == nameOrPkg }?.let { return it.first }
    return nameOrPkg
}

fun isSystemApp(pkg: String): Boolean {
    return try {
        val info: ApplicationInfo = KeeperApp.ctx.packageManager.getApplicationInfo(pkg, 0)
        (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }
}
