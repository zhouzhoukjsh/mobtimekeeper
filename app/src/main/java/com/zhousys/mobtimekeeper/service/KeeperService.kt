package com.zhousys.mobtimekeeper.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.zhousys.mobtimekeeper.KeeperApp
import com.zhousys.mobtimekeeper.R
import com.zhousys.mobtimekeeper.data.Store
import com.zhousys.mobtimekeeper.data.fmtClock
import com.zhousys.mobtimekeeper.engine.Engine
import com.zhousys.mobtimekeeper.engine.Mode
import com.zhousys.mobtimekeeper.platform.Foreground
import com.zhousys.mobtimekeeper.ui.MainActivity
import com.zhousys.mobtimekeeper.ui.lock.LockActivity
import com.zhousys.mobtimekeeper.ui.lock.LockGate
import com.zhousys.mobtimekeeper.widget.FloatWindow
import com.zhousys.mobtimekeeper.widget.LockOverlay

class KeeperService : Service() {

    companion object {
        const val CHANNEL_ID = "keeper"
        const val NOTIFY_ID = 1001
        var running = false
            private set
    }

    private val handler = Handler(Looper.getMainLooper())
    private var float: FloatWindow? = null
    private var screenOn = true
    private var lastNotifyText = ""
    private var lastNotifyTs = 0L
    private var warnedOverlay = false

    private var lockOverlay: LockOverlay? = null
    private var lastActivityTry = 0L
    private var lastOverlayTry = 0L

    private var wake: PowerManager.WakeLock? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> screenOn = true
                Intent.ACTION_SCREEN_OFF -> screenOn = false
                Intent.ACTION_USER_PRESENT -> screenOn = true
            }
        }
    }

    private val ticker = object : Runnable {
        override fun run() {

            step("tick") { Engine.tick(isScreenOn()) }
            step("wake") { syncWakeLock() }
            step("lock") { checkLock() }
            step("float") { syncFloat() }
            step("notify") { updateNotification() }
            step("widget") { syncWidget() }
            handler.postDelayed(this, 1000)
        }
    }

    private inline fun step(name: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Log.e("Keeper", "$name 出错: ${e.message}", e)
        }
    }

    override fun onCreate() {
        super.onCreate()
        KeeperApp.ensure(this)
        running = true
        createChannel()
        startAsForeground(buildNotification("正在守护"))
        ContextCompat.registerReceiver(
            this, screenReceiver, IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            }, ContextCompat.RECEIVER_NOT_EXPORTED
        )
        screenOn = isScreenOn()

        KeepAliveReceiver.schedule(this)
        handler.post(ticker)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") {

            KeepAliveReceiver.cancel(this)
            stopSelf()
            return START_NOT_STICKY
        }
        KeepAliveReceiver.schedule(this)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (Store.settings.autostart) KeepAliveReceiver.schedule(this, 2000)
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        try {
            unregisterReceiver(screenReceiver)
        } catch (e: Exception) {
        }
        hideLockOverlay()
        float?.detach()
        float = null
        try {
            if (wake?.isHeld == true) wake?.release()
        } catch (e: Exception) {
        }
        wake = null
        super.onDestroy()
    }

    private fun syncWakeLock() {
        val need = Engine.lock != null ||
                Engine.mode != Mode.IDLE ||
                Engine.pendingPrompt != null ||
                Engine.statuses().isNotEmpty()
        val w = wake
        if (need) {
            if (w == null) {
                try {
                    val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                    wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Keeper:task").apply {
                        setReferenceCounted(false)
                        acquire(2 * 60 * 60 * 1000L)
                    }
                } catch (e: Exception) {
                    Log.w("Keeper", "唤醒锁申请失败: ${e.message}")
                }
            } else if (!w.isHeld) {

                try {
                    w.acquire(2 * 60 * 60 * 1000L)
                } catch (e: Exception) {
                }
            }
        } else if (w != null) {
            try {
                if (w.isHeld) w.release()
            } catch (e: Exception) {
            }
            wake = null
        }
    }

    private fun isScreenOn(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH) {
            pm.isInteractive
        } else {
            @Suppress("DEPRECATION")
            pm.isScreenOn
        }
    }

    private fun checkLock() {
        val lock = Engine.lock
        val need = lock != null &&
                !Engine.bypass &&
                !LockGate.alive &&
                Engine.shouldGrabFocus()

        if (!need) {
            hideLockOverlay()
            return
        }

        if (canOverlay()) {

            val cur = lockOverlay
            if (cur == null || !cur.isShowing()) {
                cur?.hide()
                lockOverlay = null
                val now = System.currentTimeMillis()
                if (now - lastOverlayTry > 4000) {
                    lastOverlayTry = now
                    lockOverlay = LockOverlay(this).also { it.show() }
                } else if (now - lastOverlayTry > 2500 && now - lastActivityTry > 6000) {

                    lastActivityTry = now
                    showLock()
                }
            }
        } else {

            val now = System.currentTimeMillis()
            if (now - lastActivityTry > 3000) {
                lastActivityTry = now
                showLock()
            }
        }
    }

    private fun hideLockOverlay() {
        lockOverlay?.hide()
        lockOverlay = null
    }

    private fun showLock() {
        if (!canOverlay()) {
            if (!warnedOverlay) {
                warnedOverlay = true
                toastNotify()
            }

        }
        try {
            val i = Intent(this, LockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            startActivity(i)
        } catch (e: Exception) {
        }
    }

    private fun canOverlay(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)

    private fun toastNotify() {
        try {
            val open = PendingIntent.getActivity(
                this, 1, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle("锁机被系统拦住了")
                .setContentText("缺少「显示在其他应用上层」权限，点这里去开启")
                .setOngoing(false)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(open)
                .build()
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(2001, n)
        } catch (e: Exception) {
        }
    }

    private var lastWidgetTs = 0L

    private fun syncWidget() {
        val now = System.currentTimeMillis()
        if (now - lastWidgetTs < 15_000) return
        lastWidgetTs = now
        com.zhousys.mobtimekeeper.widget.StatsWidgetBase.refreshAll(this)
    }

    private fun syncFloat() {
        val want = Store.settings.floatWindow
        if (want && float == null) {
            float = FloatWindow(this).also { it.attach() }
        } else if (!want && float != null) {
            float?.detach()
            float = null
        }
        float?.update()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID, "守时状态", NotificationManager.IMPORTANCE_MIN
                )
                ch.setShowBadge(false)
                ch.enableLights(false)
                ch.enableVibration(false)
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun startAsForeground(n: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFY_ID, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFY_ID, n)
        }
    }

    private fun statusText(): String {
        Engine.lock?.let { l ->
            if (!canOverlay()) return "锁机中（缺悬浮窗权限，切出去就盖不回来了）"
            val left = Engine.lockRemaining()
            return if (left > 0) "${l.name} · 还剩 ${fmtClock(left)}" else l.name
        }
        if (Engine.mode == Mode.FOCUS) return "专注中 · 还剩 ${fmtClock(Engine.focusRemaining())}"
        if (Engine.mode == Mode.REST) {
            val left = Engine.restRemaining()
            return if (left > 0) "休息中 · 还剩 ${fmtClock(left)}" else "休息中"
        }
        return Engine.activeTaskText()
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("自律使用手机")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(open)
            .build()
    }

    private fun updateNotification() {
        val text = statusText()
        val now = System.currentTimeMillis()
        if (text == lastNotifyText && now - lastNotifyTs < 5000) return
        lastNotifyText = text
        lastNotifyTs = now
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIFY_ID, buildNotification(text))
        } catch (e: Exception) {
        }
    }
}
