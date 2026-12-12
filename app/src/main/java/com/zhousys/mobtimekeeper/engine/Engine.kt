package com.zhousys.mobtimekeeper.engine

import android.os.Handler
import org.json.JSONObject
import android.os.Looper
import com.zhousys.mobtimekeeper.data.Round
import com.zhousys.mobtimekeeper.data.Store
import com.zhousys.mobtimekeeper.data.Task
import com.zhousys.mobtimekeeper.data.fmtHm
import com.zhousys.mobtimekeeper.data.inWindow
import com.zhousys.mobtimekeeper.data.todayKey
import com.zhousys.mobtimekeeper.data.windowEndTs
import com.zhousys.mobtimekeeper.data.windowStartTs
import com.zhousys.mobtimekeeper.platform.Foreground
import com.zhousys.mobtimekeeper.platform.LOCK_EXEMPT
import com.zhousys.mobtimekeeper.platform.SYSTEM_WHITELIST
import com.zhousys.mobtimekeeper.platform.isHomeApp
import com.zhousys.mobtimekeeper.platform.whitelistMatch
import kotlin.math.max
import kotlin.math.min

object PomoKind {
    const val CUSTOM = "custom"
    const val CYCLE = "cycle"
    const val TOTAL_MANUAL = "total_manual"
    const val TOTAL_FIXED = "total_fixed"
    const val COUNTUP = "countup"

    val labels = linkedMapOf(
        CUSTOM to "自定义轮次",
        CYCLE to "固定循环",
        TOTAL_MANUAL to "累计手动休息",
        TOTAL_FIXED to "累计固定休息",
    )

    fun label(k: String) = labels[k] ?: "番茄"
}

enum class Mode { IDLE, FOCUS, REST }

data class Plan(
    var kind: String = PomoKind.CUSTOM,
    var work: Int = 25,
    var rest: Int = 5,
    var rounds: MutableList<Round> = mutableListOf(),
    var idx: Int = 0,
    var total: Int = 0,
    var done: Int = 0,
    var restPool: Long = 0L,
    var restUsed: Long = 0L,
    var earn: Int = 0,
    var span: Long = 0L,
    var startTs: Long = 0L,
    var deadline: Long = 0L,
    var sourceName: String = "",
    var sourceId: String = "",
    var carryRest: Long = 0L,
    var finishing: Boolean = false,
    var cycles: Int = 1,
) {
    fun toJson(): org.json.JSONObject = org.json.JSONObject().apply {
        put("kind", kind)
        put("work", work)
        put("rest", rest)
        put("idx", idx)
        put("total", total)
        put("done", done)
        put("rest_pool", restPool)
        put("rest_used", restUsed)
        put("earn", earn)
        put("span", span)
        put("start_ts", startTs)
        put("deadline", deadline)
        put("source_name", sourceName)
        put("source_id", sourceId)
        put("carry_rest", carryRest)
        put("cycles", cycles)
        put("rounds", org.json.JSONArray().apply {
            rounds.forEach { put(org.json.JSONObject().put("work", it.work).put("rest", it.rest)) }
        })
    }

    companion object {
        fun fromJson(o: org.json.JSONObject): Plan {
            val rounds = mutableListOf<Round>()
            o.optJSONArray("rounds")?.let { a ->
                for (i in 0 until a.length()) {
                    val r = a.optJSONObject(i) ?: continue
                    rounds.add(Round(r.optInt("work", 25), r.optInt("rest", 5)))
                }
            }
            return Plan(
                kind = o.optString("kind", PomoKind.CUSTOM),
                work = o.optInt("work", 25),
                rest = o.optInt("rest", 5),
                rounds = rounds,
                idx = o.optInt("idx", 0),
                total = o.optInt("total", 0),
                done = o.optInt("done", 0),
                restPool = o.optLong("rest_pool", 0),
                restUsed = o.optLong("rest_used", 0),
                earn = o.optInt("earn", 0),
                span = o.optLong("span", 0),
                startTs = o.optLong("start_ts", 0),
                deadline = o.optLong("deadline", 0),
                sourceName = o.optString("source_name", ""),
                sourceId = o.optString("source_id", ""),
                carryRest = o.optLong("carry_rest", 0),
                cycles = o.optInt("cycles", 1),
            )
        }
    }
}

data class LockState(
    var reason: String,
    var name: String,
    var taskId: String = "",
    var until: Long = 0L,
    var start: Long = System.currentTimeMillis(),
    var appAtStart: String = "",
)

object Engine {
    const val REASON_FOCUS = "focus"
    const val REASON_SLEEP = "sleep"
    const val REASON_SUPERVISE = "supervise"
    const val REASON_APP = "app"

    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableListOf<() -> Unit>()
    private val lockListeners = mutableListOf<() -> Unit>()
    private val noticeListeners = mutableListOf<(String) -> Unit>()

    var mode = Mode.IDLE
        private set
    var plan: Plan? = null
        private set
    var lock: LockState? = null
        private set
    var bypass = false
        private set

    var focusStartTs = 0L
        private set
    var focusEndTs = 0L
        private set
    var segLen = 0L
        private set
    var workedTotal = 0L
        private set
    var restUntil = 0L
        private set
    var restTotal = 0L
        private set
    var restManual = false
        private set

    var currentApp = ""
        private set
    var currentPkg = ""
        private set
    var screenOn = true
    var pendingPrompt: Task? = null
        private set
    private val snooze = mutableMapOf<String, Long>()

    private var lastSample = 0L
    private var pendingSave = 0
    private var lastBypassTs = 0L
    private var bypassHoldUntil = 0L
    private var started = false

    val locked: Boolean get() = lock != null
    val lockCovering: Boolean get() = lock != null && !bypass

    fun addListener(l: () -> Unit) {
        if (!listeners.contains(l)) listeners.add(l)
    }

    fun removeListener(l: () -> Unit) {
        listeners.remove(l)
    }

    fun addLockListener(l: () -> Unit) {
        if (!lockListeners.contains(l)) lockListeners.add(l)
    }

    fun removeLockListener(l: () -> Unit) {
        lockListeners.remove(l)
    }

    fun addNoticeListener(l: (String) -> Unit) {
        if (!noticeListeners.contains(l)) noticeListeners.add(l)
    }

    private fun notifyChanged() {
        main.post { listeners.toList().forEach { it() } }
    }

    private fun notifyLock() {
        main.post { lockListeners.toList().forEach { it() } }
    }

    fun notice(msg: String) {
        main.post { noticeListeners.toList().forEach { it(msg) } }
    }

    fun isActiveUser(): Boolean = !lockCovering && screenOn

    fun lockRemaining(): Int {
        val l = lock ?: return 0
        if (l.until <= 0) return -1
        return max(0, ((l.until - System.currentTimeMillis()) / 1000).toInt())
    }

    fun focusRemaining(): Int {
        if (mode != Mode.FOCUS) return 0
        val p = plan
        if (p != null && p.kind == PomoKind.TOTAL_MANUAL && p.span > 0) {
            val elapsed = (System.currentTimeMillis() - p.startTs) / 1000
            return max(0, (p.span - elapsed).toInt())
        }
        if (focusEndTs == 0L) return ((System.currentTimeMillis() - focusStartTs) / 1000).toInt()
        return max(0, ((focusEndTs - System.currentTimeMillis()) / 1000).toInt())
    }

    fun focusTotalLen(): Int {
        val p = plan ?: return 0
        if (p.kind == PomoKind.TOTAL_MANUAL && p.span > 0) return p.span.toInt()
        return segLen.toInt()
    }

    fun restRemaining(): Int {
        if (mode != Mode.REST) return 0
        if (restManual) return -1
        return max(0, ((restUntil - System.currentTimeMillis()) / 1000).toInt())
    }

    fun planProgress(): Triple<Int, Int, String> {
        val p = plan ?: return Triple(0, 0, "")
        return when (p.kind) {
            PomoKind.TOTAL_MANUAL, PomoKind.TOTAL_FIXED ->
                Triple((workedTotal / 60).toInt(), 0, "分钟")
            PomoKind.CYCLE, PomoKind.CUSTOM ->
                Triple(p.idx, max(1, p.rounds.size), "轮")
            else -> Triple(0, 0, "")
        }
    }

    fun isCountup(): Boolean = plan?.kind == PomoKind.COUNTUP

    private fun matchWhitelist(app: String, pkg: String, pool: List<String>): Boolean {
        if (app.isEmpty() && pkg.isEmpty()) return false
        for (w in pool) {
            if (whitelistMatch(w, pkg, app)) return true
        }
        return false
    }

    fun whitelistHit(): String {
        if (isHomeApp(currentPkg)) return "桌面"
        val pool = Store.settings.whitelist + SYSTEM_WHITELIST
        for (w in pool) {
            if (whitelistMatch(w, currentPkg, currentApp)) return w
        }
        return ""
    }

    fun onWhitelistNow(): Boolean {
        if (isHomeApp(currentPkg)) return true
        val pool = Store.settings.superviseWhitelist + SYSTEM_WHITELIST
        for (w in pool) {
            if (whitelistMatch(w, currentPkg, currentApp)) return true
        }
        return false
    }

    fun pauseReason(): String {
        if (lockCovering) return "锁机中"
        if (!screenOn) return "屏幕已关闭"
        val hit = whitelistHit()
        if (hit.isNotEmpty()) return "白名单：$hit"
        return ""
    }

    fun startPomodoro(
        kind: String,
        workMin: Int,
        restMin: Int,
        cycles: Int,
        totalMin: Int,
        rounds: List<Round>? = null,
        sourceName: String = "",
        sourceId: String = "",
    ) {
        if (locked) return
        val k = if (PomoKind.labels.containsKey(kind)) kind else PomoKind.CUSTOM
        val work = max(1, workMin)
        val rest = max(1, restMin)
        val cyc = max(1, cycles)
        var total = max(0, totalMin)
        if (k == PomoKind.TOTAL_FIXED && total <= 0) total = 60

        val seq: MutableList<Round> = when (k) {
            PomoKind.CUSTOM -> (rounds ?: listOf(Round(work, rest)))
                .map { Round(max(1, it.work), max(1, it.rest)) }.toMutableList()
            PomoKind.CYCLE -> MutableList(cyc) { Round(work, rest) }
            else -> mutableListOf()
        }

        val p = Plan(
            kind = k, work = work, rest = rest, rounds = seq, cycles = cyc,
            total = total, sourceName = sourceName, sourceId = sourceId,
        )
        if (k == PomoKind.TOTAL_MANUAL) {
            p.earn = rest
            p.span = (total * 60).toLong()
            p.startTs = System.currentTimeMillis()
        } else if (k == PomoKind.TOTAL_FIXED) {
            p.restPool = total * 60L
        }
        plan = p
        workedTotal = 0
        beginWork()
        Store.save()
        notifyChanged()
    }

    fun startCountup() {
        if (locked) return
        plan = Plan(kind = PomoKind.COUNTUP)
        mode = Mode.FOCUS
        segLen = 0
        focusStartTs = System.currentTimeMillis()
        focusEndTs = 0
        workedTotal = 0
        startLock(REASON_FOCUS, "正计时专注", 0, allowSkip = true)
        notifyChanged()
    }

    private fun beginWork() {
        val p = plan ?: return
        var seg = when (p.kind) {
            PomoKind.TOTAL_MANUAL, PomoKind.TOTAL_FIXED -> max(60L, p.work * 60L)
            else -> {
                val rounds = p.rounds
                val idx = if (rounds.isNotEmpty()) min(p.idx, rounds.size - 1) else 0
                (if (rounds.isNotEmpty()) rounds[idx].work else p.work) * 60L
            }
        }
        if (p.kind == PomoKind.TOTAL_MANUAL && p.span > 0) {
            val left = p.span - (System.currentTimeMillis() - p.startTs) / 1000
            seg = max(60L, min(seg, left))
        }

        if (p.deadline > 0) {
            val left = (p.deadline - System.currentTimeMillis()) / 1000
            if (left > 0) seg = max(60L, min(seg, left))
        }

        mode = Mode.FOCUS
        segLen = seg
        restTotal = 0
        focusStartTs = System.currentTimeMillis()
        focusEndTs = focusStartTs + seg * 1000
        restManual = false
        restUntil = 0

        var lockName = if (p.sourceName.isNotEmpty()) p.sourceName else "番茄专注"
        if (p.rounds.size > 1) {
            lockName = "$lockName，第 ${min(p.idx, p.rounds.size - 1) + 1}/${p.rounds.size} 轮"
        }
        startLock(REASON_FOCUS, lockName, focusEndTs, allowSkip = true)
    }

    fun stopFocus(record: Boolean = true): Int {
        if (mode == Mode.IDLE) return 0
        val started = focusStartTs
        var elapsed = if (mode == Mode.FOCUS) {
            ((System.currentTimeMillis() - focusStartTs) / 60000).toInt()
        } else {
            (workedTotal / 60).toInt()
        }
        if (record && mode == Mode.REST) {
            val cost = Store.settings.skipCost
            val paid = min(cost, Store.profile.points)
            if (paid > 0) Store.addPoints(-paid)
            notice("休息中结束了番茄，记一次违约（-$paid 积分）")
        }
        mode = Mode.IDLE
        plan = null
        focusEndTs = 0
        restUntil = 0
        restTotal = 0
        restManual = false
        if (record && elapsed >= 1) Store.addFocus(elapsed, started)
        if (lock?.reason == REASON_FOCUS) endLock(silent = true)
        notifyChanged()
        return elapsed
    }

    fun hasRestPool(): Boolean {
        val k = plan?.kind ?: return false
        return k == PomoKind.TOTAL_MANUAL || k == PomoKind.TOTAL_FIXED
    }

    fun restPoolMinutes(): Int {
        if (!hasRestPool()) return 0
        return max(0, ((plan?.restPool ?: 0L) / 60).toInt())
    }

    fun takeRest(minutes: Int): Pair<Boolean, String> {
        val p = plan
        if (!hasRestPool() || p == null) return false to "这个番茄没有休息额度"
        if (mode != Mode.FOCUS) return false to "现在不在专注中"
        val pool = restPoolMinutes()
        if (pool <= 0) return false to "休息额度还没攒够，先工作一会儿"
        val m = max(1, min(minutes, pool))

        val workedSec = max(0L, (System.currentTimeMillis() - focusStartTs) / 1000)
        if (workedSec >= 60) {
            Store.addFocus((workedSec / 60).toInt(), focusStartTs)
            workedTotal += workedSec
        }
        p.restPool = max(0L, p.restPool - m * 60L)
        p.restUsed += m * 60L

        mode = Mode.REST
        restManual = false
        restTotal = m * 60L
        restUntil = System.currentTimeMillis() + m * 60_000L
        endLock()
        Store.save()
        notice("休息 $m 分钟，额度还剩 ${restPoolMinutes()} 分钟")
        notifyChanged()
        return true to "休息 $m 分钟"
    }

    fun resumeFromRest(): Pair<Boolean, String> {
        if (mode != Mode.REST) return false to "现在不在休息中"
        if (restManual) return false to "手动休息直接点「继续专注」就行"
        val left = max(0L, (restUntil - System.currentTimeMillis()) / 1000)
        val p = plan
        if (p == null) {
            mode = Mode.IDLE
            notifyChanged()
            return true to "继续专注"
        }
        val where = if (hasRestPool()) {
            p.restPool += left
            "休息额度"
        } else {
            p.carryRest += left
            "下一次休息"
        }
        restTotal = 0
        restUntil = 0
        beginWork()
        val msg = when {
            left >= 60 -> "继续专注，剩下 ${left / 60} 分 ${left % 60} 秒已加到$where"
            left > 0 -> "继续专注，剩下 $left 秒已加到$where"
            else -> "继续专注"
        }
        notice(msg)
        notifyChanged()
        Store.save()
        return true to msg
    }

    fun resumeWork() {
        if (mode != Mode.REST) return
        beginWork()
        notice("继续工作")
        notifyChanged()
    }

    private fun startLock(reason: String, name: String, until: Long, taskId: String = "", allowSkip: Boolean = true) {
        val cur = lock
        if (cur != null && cur.reason == reason && cur.taskId == taskId) {
            cur.until = until
            return
        }
        lock = LockState(
            reason = reason, name = name, taskId = taskId, until = until,
            appAtStart = currentApp.ifEmpty { "桌面" },
        )
        bypass = false
        bypassHoldUntil = 0
        Store.addLockCount(1)
        Store.save()
        notifyLock()
        notifyChanged()
    }

    private fun endLock(silent: Boolean = false) {
        lock = null
        bypass = false
        bypassHoldUntil = 0
        notifyLock()
        if (!silent) notifyChanged()
    }

    fun trySkipLock(): Pair<Boolean, String> {
        val l = lock ?: return false to "当前没有锁机"
        val cost = Store.settings.skipCost
        if (!Store.spendPoints(cost)) return false to "积分不足，跳过锁机需要 $cost 积分"
        val until = if (l.until > 0) l.until else System.currentTimeMillis() + 30 * 60_000
        val key = l.taskId.ifEmpty { l.reason }
        Store.silence(key, max(until, System.currentTimeMillis() + 60_000))

        var snapshot: JSONObject? = null
        val p = plan
        if (l.reason == REASON_FOCUS && p != null) {
            snapshot = JSONObject().apply {
                put("name", l.name)
                put("ts", System.currentTimeMillis())
                put("cost", cost)
                put("refund", max(0, cost - 1))
                put("quiet_key", key)
                put("plan", p.toJson())
                put("worked_total", workedTotal)
            }
        }
        if (snapshot != null) {
            Store.skipped = snapshot
            Store.save()
        }

        endLock()
        if (l.reason == REASON_FOCUS) {
            mode = Mode.IDLE
            plan = null
        }
        val msg = if (snapshot != null)
            "已消耗 $cost 积分，跳过「${l.name}」；想接着做可以去番茄页恢复（退回 ${max(0, cost - 1)} 分）"
        else
            "已消耗 $cost 积分，跳过「${l.name}」"
        notice(msg)
        return true to "已跳过「${l.name}」"
    }

    fun skippedInfo(): JSONObject? {
        val info = Store.skipped ?: return null
        if (info.optJSONObject("plan") == null) return null
        if (System.currentTimeMillis() - info.optLong("ts", 0) > 2 * 3600_000L) return null
        return info
    }

    fun restoreSkipped(): Pair<Boolean, String> {
        val info = skippedInfo() ?: return false to "没有可恢复的番茄"
        if (locked) return false to "正在锁机，先结束当前这一轮"
        if (mode != Mode.IDLE) return false to "已有番茄在进行中，先结束它再恢复"

        val refund = info.optInt("refund", 0)
        if (refund > 0) Store.addPoints(refund)

        val key = info.optString("quiet_key", "")
        if (key.isNotEmpty()) {
            Store.quiet.remove(key)
        }
        Store.skipped = null
        Store.save()

        val p = info.optJSONObject("plan")?.let { Plan.fromJson(it) } ?: return false to "快照坏了"
        plan = p
        workedTotal = info.optLong("worked_total", 0L)
        if (p.startTs == 0L) p.startTs = System.currentTimeMillis()
        beginWork()
        Store.save()
        notifyChanged()
        return true to "已恢复，退回 $refund 积分"
    }

    fun forceUnlock(penalty: Int = 5): String {
        val l = lock ?: return ""
        val until = if (l.until > 0) l.until else System.currentTimeMillis() + 30 * 60_000
        val key = l.taskId.ifEmpty { l.reason }
        Store.silence(key, max(until, System.currentTimeMillis() + 60_000))
        Store.addPoints(-penalty)
        Store.save()
        endLock()
        if (mode == Mode.FOCUS || mode == Mode.REST) {
            mode = Mode.IDLE
            plan = null
        }
        return l.name
    }

    fun cancelBypass() {
        bypass = false
        bypassHoldUntil = 0
    }

    fun holdBypass(seconds: Int = 5) {
        bypass = true
        lastBypassTs = System.currentTimeMillis()
        bypassHoldUntil = lastBypassTs + seconds * 1000L
    }

    private fun refreshBypass() {
        if (lock == null) {
            bypass = false
            return
        }
        if (System.currentTimeMillis() < bypassHoldUntil) {
            bypass = true
            return
        }

        if (isHomeApp(currentPkg)) {
            bypass = true
            lastBypassTs = System.currentTimeMillis()
            return
        }
        bypass = matchWhitelist(currentApp, currentPkg, Store.settings.whitelist + LOCK_EXEMPT)
        if (bypass) lastBypassTs = System.currentTimeMillis()
    }

    fun shouldGrabFocus(): Boolean {
        if (lock == null || bypass) return false
        return System.currentTimeMillis() - lastBypassTs > 1500
    }

    fun tick(screen: Boolean) {
        screenOn = screen
        val now = System.currentTimeMillis()
        updatePresence(now)

        val p = plan
        if (mode == Mode.FOCUS && p != null && p.deadline > 0 && now >= p.deadline) {
            finishPlan("到触发时段结束时间了，收工")
            return
        }

        if (mode == Mode.FOCUS && focusEndTs > 0 && now >= focusEndTs) afterWork()

        if (mode == Mode.REST && !restManual && restUntil > 0 && now >= restUntil) afterRest()

        lock?.let { l ->
            if (l.reason != REASON_FOCUS && l.until > 0 && now >= l.until) {
                val name = l.name
                endLock()
                notice("「$name」已结束，可以继续使用了")
            }
        }

        checkPomoPlans(now)

        if (locked) {
            notifyChanged()
            return
        }

        for (t in Store.sleep) {
            if (!t.enabled || Store.isQuiet(t.id)) continue
            if (inWindow(t.start, t.end, t.weekdays)) {
                startLock(REASON_SLEEP, t.name.ifEmpty { "长专注计划" },
                    windowEndTs(t.start, t.end), t.id)
                return
            }
        }

        if (!isActiveUser() || onWhitelistNow()) {
            notifyChanged()
            return
        }

        val day = Store.day()

        for (t in Store.supervise) {
            if (!t.enabled || Store.isQuiet(t.id)) continue
            if (!inWindow(t.start, t.end, t.weekdays)) continue
            val used = (day.taskUse[t.id] ?: 0) + 1
            day.taskUse[t.id] = used
            if (t.type == "total") {
                val limit = t.totalMin * 60
                if (used >= limit) {
                    startLock(REASON_SUPERVISE, t.name.ifEmpty { "累计玩机限制" },
                        windowEndTs(t.start, t.end), t.id)
                    return
                }
            } else {
                val play = t.playMin * 60
                if (used >= play) {
                    day.taskUse[t.id] = 0
                    startLock(REASON_SUPERVISE, t.name.ifEmpty { "连续玩机限制" },
                        now + t.restMin * 60_000L, t.id)
                    return
                }
            }
        }

        for (t in Store.appSupervise) {
            if (!t.enabled || Store.isQuiet(t.id)) continue
            if (!inWindow(t.start, t.end, t.weekdays)) continue
            if (!matchApp(t.apps, currentPkg, currentApp)) continue
            val used = (day.appUse[t.id] ?: 0) + 1
            day.appUse[t.id] = used
            if (t.type == "total") {
                val limit = t.totalMin * 60
                if (used >= limit) {
                    startLock(REASON_APP, t.name.ifEmpty { "${currentApp} 用量限制" },
                        windowEndTs(t.start, t.end), t.id)
                    return
                }
            } else {
                val play = t.playMin * 60
                if (used >= play) {
                    day.appUse[t.id] = 0
                    startLock(REASON_APP, t.name.ifEmpty { "${currentApp} 连续使用限制" },
                        now + t.restMin * 60_000L, t.id)
                    return
                }
            }
        }
        notifyChanged()
    }

    private fun matchApp(apps: List<String>, pkg: String, name: String): Boolean {
        if (apps.isEmpty()) return true

        if (pkg.isEmpty() && name.isEmpty()) return false
        for (a in apps) {
            if (whitelistMatch(a, pkg, name)) return true
        }
        return false
    }

    private fun finishPlan(msg: String) {
        endLock(silent = true)
        mode = Mode.IDLE
        plan = null
        restTotal = 0
        notice(msg)
        notifyChanged()
    }

    private fun afterWork() {
        val p = plan
        if (p == null) {
            mode = Mode.IDLE
            notifyChanged()
            return
        }
        val worked = max(1, ((System.currentTimeMillis() - focusStartTs) / 60000).toInt())
        val started = focusStartTs
        Store.addFocus(worked, started)
        workedTotal += if (segLen > 0) segLen else worked * 60L

        if (p.kind == PomoKind.TOTAL_MANUAL || p.kind == PomoKind.TOTAL_FIXED) {
            p.done += 1
            if (p.earn > 0) p.restPool += p.earn * 60L
            if (p.kind == PomoKind.TOTAL_MANUAL && p.span > 0) {
                val elapsed = (System.currentTimeMillis() - p.startTs) / 1000
                if (elapsed >= p.span - 1) {
                    finishPlan("到设定总时长了，收工")
                    return
                }
            }
            beginWork()
            if (p.earn > 0) {
                notice("攒下 ${p.earn} 分钟休息，现在可休息 ${(p.restPool / 60)} 分钟")
            }
            notifyChanged()
            return
        }

        endLock(silent = true)
        if (p.kind == PomoKind.CUSTOM || p.kind == PomoKind.CYCLE) {
            val rounds = p.rounds
            val cur = if (p.idx < rounds.size) rounds[p.idx] else Round(p.work, p.rest)
            val carry = p.carryRest
            p.carryRest = 0
            p.idx += 1
            p.done = p.idx
            p.finishing = p.idx >= rounds.size
            mode = Mode.REST
            restManual = false
            restTotal = cur.rest * 60L + carry
            restUntil = System.currentTimeMillis() + restTotal * 1000
            val extra = if (carry > 0) "（含上次提前结束攒下的 ${carry / 60} 分 ${carry % 60} 秒）" else ""
            notice("休息 ${cur.rest} 分钟$extra，休息期间不锁屏")
            notifyChanged()
            return
        }
        notifyChanged()
    }

    private fun afterRest() {
        val p = plan
        if (p == null || p.finishing) {
            mode = Mode.IDLE
            plan = null
            restTotal = 0
            notice("番茄完成，辛苦了")
            notifyChanged()
            return
        }
        beginWork()
        notice("继续工作")
        notifyChanged()
    }

    private fun checkPomoPlans(now: Long) {
        pendingPrompt?.let { t ->
            if (mode != Mode.IDLE || locked || !inWindow(t.start, t.end, t.weekdays)) {
                pendingPrompt = null
                notifyChanged()
            }
        }
        if (mode != Mode.IDLE || locked) return

        val today = todayKey()
        for (t in Store.pomoPlans) {
            if (!t.enabled) continue
            if (!inWindow(t.start, t.end, t.weekdays)) continue
            if (Store.planFired[t.id] == today) continue
            if (pendingPrompt?.id == t.id) continue
            if (t.trigger == "ask") {
                if (pendingPrompt != null) continue
                if (now < (snooze[t.id] ?: 0L)) continue
                pendingPrompt = t
                notice("定时番茄「${t.name}」到点了，要现在开始吗")
                notifyChanged()
                return
            }
            Store.planFired[t.id] = today
            notice("定时番茄「${t.name}」开始")
            startPlan(t)
            Store.save()
            return
        }
    }

    fun startPlan(t: Task) {
        val kind = if (t.kind.isNotEmpty()) t.kind
        else if (t.cycles > 1) PomoKind.CYCLE else PomoKind.CUSTOM
        startPomodoro(
            kind, t.workMin, t.restMin, t.cycles, t.totalMin,
            rounds = t.rounds, sourceName = t.name.ifEmpty { "定时番茄" }, sourceId = t.id,
        )
        val endTs = if (t.end.isNotEmpty()) windowEndTs(t.start, t.end) else 0L
        plan?.let { p ->
            if (endTs > 0) {
                p.deadline = endTs
                if (kind == PomoKind.TOTAL_MANUAL) {
                    p.span = max(60L, (endTs - p.startTs) / 1000)
                }
            }
        }
    }

    fun runPendingPomodoro(): Boolean {
        val t = pendingPrompt ?: return false
        if (mode != Mode.IDLE || locked) {
            notice("现在有番茄或锁机在进行中，先结束它")
            return false
        }
        Store.planFired[t.id] = todayKey()
        pendingPrompt = null
        snooze.remove(t.id)
        notice("定时番茄「${t.name}」开始")
        startPlan(t)
        Store.save()
        return true
    }

    fun snoozePendingPomodoro(minutes: Int) {
        val t = pendingPrompt ?: return
        snooze[t.id] = System.currentTimeMillis() + max(1, minutes) * 60_000L
        pendingPrompt = null
        notice("「${t.name}」延后 $minutes 分钟提醒")
        notifyChanged()
    }

    fun runPlanNow(t: Task): Boolean {
        if (mode != Mode.IDLE || locked) {
            notice("现在有番茄或锁机在进行中，先结束它")
            return false
        }
        Store.planFired[t.id] = todayKey()
        snooze.remove(t.id)
        Store.quiet.remove(t.id)
        notice("定时番茄「${t.name}」开始")
        startPlan(t)
        Store.save()
        return true
    }

    private fun updatePresence(now: Long) {
        val fg = Foreground.current()
        currentPkg = fg.first
        currentApp = fg.second

        if (lock == null) {
            bypass = false
            bypassHoldUntil = 0
        } else if (currentPkg == Foreground.SELF_PKG || currentPkg.isEmpty()) {

            if (System.currentTimeMillis() >= bypassHoldUntil) {
                bypass = false
            }
        } else {
            refreshBypass()
        }

        when {
            lockCovering -> Store.addSegment("lock", lock?.name ?: "锁机", now,
                app = lock?.appAtStart ?: currentApp)
            !screenOn -> Store.addSegment("idle", "离开", now, app = currentApp.ifEmpty { "桌面" })
            else -> Store.addSegment("app", currentApp.ifEmpty { "桌面" }, now)
        }

        if (lockCovering || !screenOn) return
        if (now - lastSample < 1000) return
        lastSample = now
        Store.addActive(1, currentApp.ifEmpty { "桌面" })
        pendingSave++
        if (pendingSave >= 20) {
            pendingSave = 0
            Store.save()
        }
    }

    fun flush() = Store.save()

    fun summary(): Map<String, Int> = mapOf(
        "active" to Store.day().active,
        "locks" to Store.day().locks,
        "pomos" to Store.day().pomos,
        "focus_min" to Store.day().focusMin,
        "points" to Store.profile.points,
        "streak" to Store.profile.streak,
    )

    fun activeTaskText(): String {
        if (mode == Mode.FOCUS) return "专注中，锁屏"
        if (mode == Mode.REST) return "休息中"
        lock?.let {
            return if (bypass) "锁机中，白名单放行" else "锁机中，${it.name}"
        }
        Store.supervise.firstOrNull { it.enabled && inWindow(it.start, it.end, it.weekdays) }
            ?.let { return "时间控制中，${it.name}" }
        Store.appSupervise.firstOrNull { it.enabled && inWindow(it.start, it.end, it.weekdays) }
            ?.let { return "应用时间控制，" + it.apps.joinToString(" / ") }
        return "自由使用"
    }

    fun sleepSoon(within: Int = 60): Pair<String, Int>? {
        if (locked || mode != Mode.IDLE) return null
        val now = System.currentTimeMillis()
        var best: Pair<String, Int>? = null
        for (t in Store.sleep) {
            if (!t.enabled || Store.isQuiet(t.id)) continue
            if (inWindow(t.start, t.end, t.weekdays)) continue
            val startTs = windowStartTs(t.start, t.weekdays)
            if (startTs <= 0) continue
            val left = ((startTs - now) / 1000).toInt()
            if (left <= 0 || left > within) continue
            if (best == null || left < best.second) best = t.name to left
        }
        return best
    }

    fun fmtLockUntil(): String = if (lock?.until ?: 0 > 0) fmtHm(lock!!.until) else ""

    fun statuses(): List<StatusItem> {
        val day = Store.day()
        val out = mutableListOf<StatusItem>()
        val paused = pauseReason()

        for (t in Store.supervise) {
            if (!t.enabled || Store.isQuiet(t.id)) continue
            if (!inWindow(t.start, t.end, t.weekdays)) continue
            val used = day.taskUse[t.id] ?: 0
            val left: Int
            val desc: String
            if (t.type == "total") {
                left = t.totalMin * 60 - used
                desc = "时段内累计可用"
            } else {
                left = t.playMin * 60 - used
                desc = "距离锁机还有"
            }
            out.add(StatusItem("玩机时间控制", t.name, max(0, left), desc, t.id, paused, t))
        }

        if (currentPkg.isEmpty() && currentApp.isEmpty()) return out
        for (t in Store.appSupervise) {
            if (!t.enabled || Store.isQuiet(t.id)) continue
            if (!inWindow(t.start, t.end, t.weekdays)) continue
            if (!matchApp(t.apps, currentPkg, currentApp)) continue
            val used = day.appUse[t.id] ?: 0
            val left = if (t.type == "total") t.totalMin * 60 - used else t.playMin * 60 - used
            out.add(StatusItem(
                "应用时间控制", t.name, max(0, left),
                if (t.type == "total") "这个应用今天还能用" else "这个应用距离锁机还有", t.id, paused, t
            ))
        }

        out.sortWith(compareBy({ it.left }, { it.name }))
        return out
    }
}

data class StatusItem(
    val kind: String,
    val name: String,
    val left: Int,
    val desc: String,
    val id: String,
    val paused: String,
    val task: Task,
)
