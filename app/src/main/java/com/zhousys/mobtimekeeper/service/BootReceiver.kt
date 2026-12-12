package com.zhousys.mobtimekeeper.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.zhousys.mobtimekeeper.data.Store

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        com.zhousys.mobtimekeeper.KeeperApp.ensure(context)
        Store.init(context)
        if (!Store.settings.autostart) return
        try {
            ContextCompat.startForegroundService(context, Intent(context, KeeperService::class.java))
        } catch (e: Exception) {
        }
    }
}
