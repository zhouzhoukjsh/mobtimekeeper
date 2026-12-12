package com.zhousys.mobtimekeeper.data

import org.json.JSONArray
import org.json.JSONObject

object Keys {
    const val WORK_MIN = "work_min"
    const val REST_MIN = "rest_min"
    const val CYCLES = "cycles"
    const val SKIP_COST = "skip_cost"
    const val IDLE_SEC = "idle_sec"
    const val SOUND = "sound"
    const val STRICT = "strict"
    const val WHITELIST = "whitelist"
    const val SUPERVISE_WHITELIST = "supervise_whitelist"
    const val FLOAT = "float_window"
    const val AUTOSTART = "autostart"
}

data class Settings(
    var workMin: Int = 25,
    var restMin: Int = 5,
    var cycles: Int = 4,
    var skipCost: Int = 10,
    var idleSec: Int = 300,
    var manualTotalMin: Int = 120,
    var fixedPoolMin: Int = 60,
    var motto: String = "你不需要更努力，只需要少刷一会儿。",
    var goal: String = "今天专注 2 小时",
    var sound: Boolean = true,
    var strict: Boolean = false,
    var floatWindow: Boolean = true,
    var autostart: Boolean = false,

    var wallBg: String = "",
    var wallTime: Boolean = true,
    var wallDate: Boolean = true,
    var wallStats: Boolean = true,
    var wallMotto: Boolean = true,
    var wallTask: Boolean = true,
    var whitelist: MutableList<String> = mutableListOf(),
    var superviseWhitelist: MutableList<String> = mutableListOf(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put(Keys.WORK_MIN, workMin)
        put(Keys.REST_MIN, restMin)
        put(Keys.CYCLES, cycles)
        put(Keys.SKIP_COST, skipCost)
        put(Keys.IDLE_SEC, idleSec)
        put("manual_total_min", manualTotalMin)
        put("fixed_pool_min", fixedPoolMin)
        put("motto", motto)
        put("goal", goal)
        put(Keys.SOUND, sound)
        put(Keys.STRICT, strict)
        put(Keys.FLOAT, floatWindow)
        put(Keys.AUTOSTART, autostart)
        put("wall_bg", wallBg)
        put("wall_time", wallTime)
        put("wall_date", wallDate)
        put("wall_stats", wallStats)
        put("wall_motto", wallMotto)
        put("wall_task", wallTask)
        put(Keys.WHITELIST, JSONArray(whitelist))
        put(Keys.SUPERVISE_WHITELIST, JSONArray(superviseWhitelist))
    }

    companion object {
        fun from(o: JSONObject?): Settings {
            val s = Settings()
            if (o == null) return s
            s.workMin = o.optInt(Keys.WORK_MIN, s.workMin)
            s.restMin = o.optInt(Keys.REST_MIN, s.restMin)
            s.cycles = o.optInt(Keys.CYCLES, s.cycles)
            s.skipCost = o.optInt(Keys.SKIP_COST, s.skipCost)
            s.idleSec = o.optInt(Keys.IDLE_SEC, s.idleSec)
            s.manualTotalMin = o.optInt("manual_total_min", s.manualTotalMin)
            s.fixedPoolMin = o.optInt("fixed_pool_min", s.fixedPoolMin)
            s.motto = o.optString("motto", s.motto)
            s.goal = o.optString("goal", s.goal)
            s.sound = o.optBoolean(Keys.SOUND, s.sound)
            s.strict = o.optBoolean(Keys.STRICT, s.strict)
            s.floatWindow = o.optBoolean(Keys.FLOAT, s.floatWindow)
            s.autostart = o.optBoolean(Keys.AUTOSTART, s.autostart)
            s.wallBg = o.optString("wall_bg", s.wallBg)
            s.wallTime = o.optBoolean("wall_time", s.wallTime)
            s.wallDate = o.optBoolean("wall_date", s.wallDate)
            s.wallStats = o.optBoolean("wall_stats", s.wallStats)
            s.wallMotto = o.optBoolean("wall_motto", s.wallMotto)
            s.wallTask = o.optBoolean("wall_task", s.wallTask)
            s.whitelist = o.optJSONArray(Keys.WHITELIST).toStringList()
            s.superviseWhitelist = o.optJSONArray(Keys.SUPERVISE_WHITELIST).toStringList()
            return s
        }
    }
}

data class Profile(
    var points: Int = 120,
    var streak: Int = 0,
    var lastCheckin: String = "",
    var totalPomos: Int = 0,
    var totalFocusMin: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("points", points)
        put("streak", streak)
        put("last_checkin", lastCheckin)
        put("total_pomos", totalPomos)
        put("total_focus_min", totalFocusMin)
    }

    companion object {
        fun from(o: JSONObject?): Profile {
            val p = Profile()
            if (o == null) return p
            p.points = o.optInt("points", p.points)
            p.streak = o.optInt("streak", p.streak)
            p.lastCheckin = o.optString("last_checkin", "")
            p.totalPomos = o.optInt("total_pomos", 0)
            p.totalFocusMin = o.optInt("total_focus_min", 0)
            return p
        }
    }
}

data class Round(var work: Int = 25, var rest: Int = 5) {
    fun toJson(): JSONObject = JSONObject().apply { put("work", work); put("rest", rest) }
    companion object {
        fun from(o: JSONObject?): Round =
            Round(o?.optInt("work", 25) ?: 25, o?.optInt("rest", 5) ?: 5)
    }
}

data class Task(
    var id: String = "",
    var name: String = "",
    var enabled: Boolean = true,

    var type: String = "interval",
    var start: String = "08:00",
    var end: String = "22:00",

    var weekdays: MutableList<Int> = mutableListOf(),
    var playMin: Int = 45,
    var restMin: Int = 5,
    var totalMin: Int = 120,

    var apps: MutableList<String> = mutableListOf(),

    var kind: String = "",
    var trigger: String = "auto",
    var workMin: Int = 25,
    var cycles: Int = 1,
    var rounds: MutableList<Round> = mutableListOf(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("enabled", enabled)
        put("type", type)
        put("start", start)
        put("end", end)
        put("weekdays", JSONArray(weekdays))
        put("play_min", playMin)
        put("rest_min", restMin)
        put("total_min", totalMin)
        put("apps", JSONArray(apps))
        if (apps.isNotEmpty()) put("app", apps[0])
        if (kind.isNotEmpty()) {
            put("kind", kind)
            put("trigger", trigger)
            put("work_min", workMin)
            put("cycles", cycles)
            put("rounds", JSONArray().apply { rounds.forEach { put(it.toJson()) } })
        }
    }

    companion object {
        fun from(o: JSONObject): Task = Task(
            id = o.optString("id", ""),
            name = o.optString("name", ""),
            enabled = o.optBoolean("enabled", true),
            type = o.optString("type", "interval"),
            start = o.optString("start", "08:00"),
            end = o.optString("end", "22:00"),
            weekdays = o.optJSONArray("weekdays").toIntList(),
            playMin = o.optInt("play_min", 45),
            restMin = o.optInt("rest_min", 5),
            totalMin = o.optInt("total_min", 120),
            apps = o.optJSONArray("apps").toStringList().ifEmpty {
                val single = o.optString("app", "")
                if (single.isNotEmpty()) mutableListOf(single) else mutableListOf()
            },
            kind = o.optString("kind", ""),
            trigger = o.optString("trigger", "auto"),
            workMin = o.optInt("work_min", 25),
            cycles = o.optInt("cycles", 1),
            rounds = o.optJSONArray("rounds").toRounds(),
        )
    }
}

data class Segment(
    var start: Long,
    var end: Long,

    var kind: String,
    var label: String,
    var app: String = "",
) {
    fun toJson(): JSONArray = JSONArray().apply {
        put(start); put(end); put(kind); put(label); put(app)
    }

    companion object {
        fun from(a: JSONArray): Segment = Segment(
            start = a.optLong(0),
            end = a.optLong(1),
            kind = a.optString(2),
            label = a.optString(3),
            app = if (a.length() > 4) a.optString(4) else "",
        )
    }
}

data class DayUsage(
    var active: Int = 0,
    var locks: Int = 0,
    var pomos: Int = 0,
    var focusMin: Int = 0,
    var checkin: Boolean = false,
    val apps: MutableMap<String, Int> = linkedMapOf(),
    val taskUse: MutableMap<String, Int> = linkedMapOf(),
    val appUse: MutableMap<String, Int> = linkedMapOf(),
    val segments: MutableList<Segment> = mutableListOf(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("active", active)
        put("locks", locks)
        put("pomos", pomos)
        put("focus_min", focusMin)
        put("checkin", checkin)
        put("apps", JSONObject().apply { apps.forEach { (k, v) -> put(k, v) } })
        put("task_use", JSONObject().apply { taskUse.forEach { (k, v) -> put(k, v) } })
        put("app_use", JSONObject().apply { appUse.forEach { (k, v) -> put(k, v) } })
        put("segments", JSONArray().apply { segments.forEach { put(it.toJson()) } })
    }

    companion object {
        fun from(o: JSONObject?): DayUsage {
            val d = DayUsage()
            if (o == null) return d
            d.active = o.optInt("active", 0)
            d.locks = o.optInt("locks", 0)
            d.pomos = o.optInt("pomos", 0)
            d.focusMin = o.optInt("focus_min", 0)
            d.checkin = o.optBoolean("checkin", false)
            o.optJSONObject("apps")?.let { j ->
                j.keys().forEach { k -> d.apps[k] = j.optInt(k, 0) }
            }
            o.optJSONObject("task_use")?.let { j ->
                j.keys().forEach { k -> d.taskUse[k] = j.optInt(k, 0) }
            }
            o.optJSONObject("app_use")?.let { j ->
                j.keys().forEach { k -> d.appUse[k] = j.optInt(k, 0) }
            }
            val segs = o.optJSONArray("segments")
            if (segs != null) for (i in 0 until segs.length()) {
                segs.optJSONArray(i)?.let { d.segments.add(Segment.from(it)) }
            }
            return d
        }
    }
}

fun JSONArray?.toStringList(): MutableList<String> {
    val out = mutableListOf<String>()
    if (this != null) for (i in 0 until length()) {
        val s = optString(i, "")
        if (s.isNotEmpty()) out.add(s)
    }
    return out
}

fun JSONArray?.toIntList(): MutableList<Int> {
    val out = mutableListOf<Int>()
    if (this != null) for (i in 0 until length()) out.add(optInt(i))
    return out
}

fun JSONArray?.toRounds(): MutableList<Round> {
    val out = mutableListOf<Round>()
    if (this != null) for (i in 0 until length()) out.add(Round.from(optJSONObject(i)))
    return out
}
