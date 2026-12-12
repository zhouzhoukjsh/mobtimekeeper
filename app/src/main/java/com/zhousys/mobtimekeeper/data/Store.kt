package com.zhousys.mobtimekeeper.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.max

data class FocusRecord(var ts: Long, var minutes: Int, var kind: String) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("ts", ts); put("minutes", minutes); put("kind", kind)
    }

    companion object {
        fun from(o: JSONObject) = FocusRecord(
            o.optLong("ts"), o.optInt("minutes"), o.optString("kind", "focus")
        )
    }
}

object Store {
    private const val PREFS = "phonekeeper"
    private const val KEY = "data"
    private const val VERSION = 2

    private lateinit var sp: SharedPreferences
    private var loaded = false

    var settings = Settings()
        private set
    var profile = Profile()
        private set

    val supervise = mutableListOf<Task>()
    val appSupervise = mutableListOf<Task>()
    val sleep = mutableListOf<Task>()
    val pomoPlans = mutableListOf<Task>()
    val records = mutableListOf<FocusRecord>()
    val usage = linkedMapOf<String, DayUsage>()
    val quiet = mutableMapOf<String, Long>()
    val planFired = mutableMapOf<String, String>()
    var skipped: JSONObject? = null

    fun init(ctx: Context) {
        if (loaded) return
        sp = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        load()
        loaded = true
    }

    fun load() {
        val raw = sp.getString(KEY, null)
        if (raw.isNullOrEmpty()) {
            save()
            return
        }
        try {
            val root = JSONObject(raw)
            settings = Settings.from(root.optJSONObject("settings"))
            profile = Profile.from(root.optJSONObject("profile"))

            supervise.clear(); root.optJSONArray("supervise")?.forEachTask(supervise)
            appSupervise.clear(); root.optJSONArray("app_supervise")?.forEachTask(appSupervise)
            sleep.clear(); root.optJSONArray("sleep")?.forEachTask(sleep)
            pomoPlans.clear(); root.optJSONArray("pomo_plans")?.forEachTask(pomoPlans)

            records.clear()
            root.optJSONArray("pomodoro_records")?.let { a ->
                for (i in 0 until a.length()) a.optJSONObject(i)?.let { records.add(FocusRecord.from(it)) }
            }

            usage.clear()
            root.optJSONObject("usage")?.let { u ->
                u.keys().forEach { k -> usage[k] = DayUsage.from(u.optJSONObject(k)) }
            }

            quiet.clear()
            root.optJSONObject("quiet")?.let { q ->
                q.keys().forEach { k -> quiet[k] = q.optLong(k, 0L) }
            }

            planFired.clear()
            root.optJSONObject("pomo_plan_fired")?.let { q ->
                q.keys().forEach { k -> planFired[k] = q.optString(k, "") }
            }

            skipped = root.optJSONObject("skipped")
        } catch (e: Exception) {
            settings = Settings()
            profile = Profile()
        }
    }

    fun save() {
        if (!loaded) return
        val root = JSONObject().apply {
            put("version", VERSION)
            put("settings", settings.toJson())
            put("profile", profile.toJson())
            put("supervise", JSONArray().apply { supervise.forEach { put(it.toJson()) } })
            put("app_supervise", JSONArray().apply { appSupervise.forEach { put(it.toJson()) } })
            put("sleep", JSONArray().apply { sleep.forEach { put(it.toJson()) } })
            put("pomo_plans", JSONArray().apply { pomoPlans.forEach { put(it.toJson()) } })
            put("pomodoro_records", JSONArray().apply { records.take(200).forEach { put(it.toJson()) } })
            put("usage", JSONObject().apply { usage.forEach { (k, v) -> put(k, v.toJson()) } })
            put("quiet", JSONObject().apply { quiet.forEach { (k, v) -> put(k, v) } })
            put("pomo_plan_fired", JSONObject().apply { planFired.forEach { (k, v) -> put(k, v) } })
            if (skipped != null) put("skipped", skipped)
        }

        if (usage.size > 40) {
            usage.keys.sorted().drop(usage.size - 30).forEach { usage.remove(it) }
        }
        sp.edit().putString(KEY, root.toString()).apply()
    }

    fun addPoints(n: Int) {
        profile.points = max(0, profile.points + n)
        save()
    }

    fun spendPoints(n: Int): Boolean {
        if (profile.points < n) return false
        profile.points -= n
        save()
        return true
    }

    fun checkin(): Pair<Boolean, Int> {
        val t = todayKey()
        if (profile.lastCheckin == t) return false to 0
        val y = todayKey(Date(System.currentTimeMillis() - 86400_000L))
        profile.streak = if (profile.lastCheckin == y) profile.streak + 1 else 1
        profile.lastCheckin = t
        val gain = 5 + minOf(20, profile.streak * 2)
        profile.points += gain
        day().checkin = true
        save()
        return true to gain
    }

    private var cachedKey = ""

    fun day(key: String? = null): DayUsage {
        val k = key ?: todayKey()
        if (key == null && k != cachedKey) {
            cachedKey = k
        }
        return usage.getOrPut(k) { DayUsage() }
    }

    fun segments(key: String? = null): List<Segment> = usage[key ?: todayKey()]?.segments ?: emptyList()

    fun addSegment(kind: String, label: String, ts: Long = System.currentTimeMillis(), app: String = "") {
        val segs = day().segments
        if (segs.isNotEmpty()) {
            val last = segs.last()
            if (last.kind == kind && last.label == label && last.app == app && ts - last.end <= 4000) {
                last.end = ts
                return
            }
            if (ts < last.end) return
        }
        segs.add(Segment(ts, ts, kind, label, app))
        if (segs.size > 3000) {
            while (segs.size > 3000) segs.removeAt(0)
        }
    }

    fun addActive(seconds: Int, app: String? = null) {
        val d = day()
        d.active += max(0, seconds)
        if (!app.isNullOrEmpty()) d.apps[app] = (d.apps[app] ?: 0) + seconds
    }

    fun addLockCount(n: Int = 1) {
        day().locks += n
    }

    fun addFocus(minutes: Int, startTs: Long = System.currentTimeMillis()) {
        val d = day()
        d.pomos += 1
        d.focusMin += minutes
        profile.totalPomos += 1
        profile.totalFocusMin += minutes
        records.add(0, FocusRecord(startTs, minutes, "focus"))
        if (records.size > 200) {
            while (records.size > 200) records.removeAt(records.size - 1)
        }
        save()
    }

    fun recentDays(n: Int = 7): List<Triple<String, Int, Int>> {
        val out = mutableListOf<Triple<String, Int, Int>>()
        for (i in n - 1 downTo 0) {
            val k = todayKey(Date(System.currentTimeMillis() - i * 86400_000L))
            val u = usage[k]
            out.add(Triple(k, u?.active ?: 0, u?.locks ?: 0))
        }
        return out
    }

    fun topApps(limit: Int = 8): List<Pair<String, Int>> =
        day().apps.entries.sortedByDescending { it.value }.take(limit).map { it.key to it.value }

    fun listOf(kind: String): MutableList<Task> = when (kind) {
        "supervise" -> supervise
        "app_supervise" -> appSupervise
        "sleep" -> sleep
        "pomo_plans" -> pomoPlans
        else -> supervise
    }

    fun addTask(kind: String, task: Task): Task {
        if (task.id.isEmpty()) task.id = UUID.randomUUID().toString().take(8)
        listOf(kind).add(0, task)
        save()
        return task
    }

    fun updateTask(kind: String, task: Task) {
        val list = listOf(kind)
        val i = list.indexOfFirst { it.id == task.id }
        if (i >= 0) list[i] = task else list.add(0, task)
        save()
    }

    fun deleteTask(kind: String, id: String) {
        listOf(kind).removeAll { it.id == id }
        save()
    }

    fun toggleTask(kind: String, id: String, enabled: Boolean) {
        listOf(kind).firstOrNull { it.id == id }?.enabled = enabled
        save()
    }

    fun isQuiet(key: String): Boolean {
        val until = quiet[key] ?: return false
        if (System.currentTimeMillis() < until) return true
        quiet.remove(key)
        return false
    }

    fun silence(key: String, untilTs: Long) {
        quiet[key] = untilTs
        save()
    }
}

private fun JSONArray?.forEachTask(into: MutableList<Task>) {
    if (this == null) return
    for (i in 0 until length()) {
        val o = optJSONObject(i) ?: continue
        into.add(Task.from(o))
    }
}

private val hmFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)

fun todayKey(d: Date = Date()): String = dateFmt.format(d)

fun parseHm(s: String): Pair<Int, Int> {
    return try {
        val p = s.split(":")
        p[0].toInt() to p[1].toInt()
    } catch (e: Exception) {
        0 to 0
    }
}

fun hmMinutes(s: String): Int {
    val (h, m) = parseHm(s)
    return h * 60 + m
}

fun inWindow(start: String, end: String, weekdays: List<Int>, now: Calendar = Calendar.getInstance()): Boolean {
    val s = hmMinutes(start)
    val e = hmMinutes(end)
    val cur = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

    val today0 = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7
    var inside: Boolean
    var refDay = today0
    if (s == e) {
        inside = true
    } else if (s < e) {
        inside = cur in s until e
    } else {
        if (cur < e) {
            inside = true
            refDay = (today0 + 6) % 7
        } else if (cur >= s) {
            inside = true
        } else {
            inside = false
        }
    }
    if (!inside) return false
    if (weekdays.isNotEmpty() && refDay !in weekdays) return false
    return true
}

fun windowEndTs(start: String, end: String, now: Calendar = Calendar.getInstance()): Long {
    val (eh, em) = parseHm(end)
    val c = now.clone() as Calendar
    c.set(Calendar.HOUR_OF_DAY, eh)
    c.set(Calendar.MINUTE, em)
    c.set(Calendar.SECOND, 0)
    c.set(Calendar.MILLISECOND, 0)
    if (c.timeInMillis <= now.timeInMillis) c.add(Calendar.DAY_OF_MONTH, 1)
    return c.timeInMillis
}

fun windowStartTs(start: String, weekdays: List<Int>, now: Calendar = Calendar.getInstance()): Long {
    val (sh, sm) = parseHm(start)
    for (delta in 0..7) {
        val c = now.clone() as Calendar
        c.add(Calendar.DAY_OF_MONTH, delta)
        c.set(Calendar.HOUR_OF_DAY, sh)
        c.set(Calendar.MINUTE, sm)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        if (c.timeInMillis <= now.timeInMillis) continue
        val wd = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
        if (weekdays.isNotEmpty() && wd !in weekdays) continue
        return c.timeInMillis
    }
    return 0L
}

fun fmtDuration(seconds: Int): String {
    var s = max(0, seconds)
    val h = s / 3600
    s %= 3600
    val m = s / 60
    val sec = s % 60
    return when {
        h > 0 -> "${h}小时${String.format(Locale.CHINA, "%02d", m)}分"
        m > 0 -> "${m}分${String.format(Locale.CHINA, "%02d", sec)}秒"
        else -> "${sec}秒"
    }
}

fun fmtClock(seconds: Int): String {
    var s = max(0, seconds)
    val h = s / 3600
    s %= 3600
    val m = s / 60
    val sec = s % 60
    return if (h > 0) String.format(Locale.CHINA, "%02d:%02d:%02d", h, m, sec)
    else String.format(Locale.CHINA, "%02d:%02d", m, sec)
}

fun fmtHm(ts: Long): String = hmFmt.format(Date(ts))

fun fmtMinutes(min: Int): String {
    if (min <= 0) return "0 分钟"
    val h = min / 60
    val m = min % 60
    return when {
        h > 0 && m > 0 -> "${h} 小时 ${m} 分"
        h > 0 -> "${h} 小时"
        else -> "${m} 分钟"
    }
}
