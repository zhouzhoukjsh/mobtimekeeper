package com.zhousys.mobtimekeeper.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.zhousys.mobtimekeeper.KeeperApp
import com.zhousys.mobtimekeeper.data.Store

class KeepAliveReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TICK = "com.zhousys.mobtimekeeper.KEEP_ALIVE"
        private const val REQ = 1120
        private const val INTERVAL_MS = 15 * 60 * 1000L

        fun schedule(ctx: Context, delayMs: Long = INTERVAL_MS) {
            try {
                val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val at = System.currentTimeMillis() + delayMs
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {

                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx))
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, at, pending(ctx))
                }
            } catch (e: Exception) {
                Log.w("Keeper", "安排自检失败: ${e.message}")
            }
        }

        fun cancel(ctx: Context) {
            try {
                val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.cancel(pending(ctx))
            } catch (e: Exception) {
            }
        }

        private fun pending(ctx: Context): PendingIntent =
            PendingIntent.getBroadcast(
                ctx, REQ,
                Intent(ctx, KeepAliveReceiver::class.java).setAction(ACTION_TICK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context ?: return
        KeeperApp.ensure(ctx)

        if (!Store.settings.autostart) return
        if (!KeeperService.running) {
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, KeeperService::class.java))
            } catch (e: Exception) {
                Log.w("Keeper", "自检拉起服务失败: ${e.message}")
            }
        }
        schedule(ctx)
    }
}
