package com.zhousys.mobtimekeeper

import android.app.Application
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.zhousys.mobtimekeeper.data.Store
import com.zhousys.mobtimekeeper.service.KeeperService

class KeeperApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ensure(this)

        if (Store.settings.autostart) {
            try {
                ContextCompat.startForegroundService(this, Intent(this, KeeperService::class.java))
            } catch (e: Exception) {
                Log.w("KeeperApp", "启动服务失败: ${e.message}")
            }
        }
    }

    companion object {
        private var appCtx: Context? = null

        val ctx: Context
            get() = appCtx ?: throw IllegalStateException("KeeperApp 尚未初始化")

        fun ensure(context: Context) {
            if (appCtx == null) {
                appCtx = context.applicationContext
                Store.init(context.applicationContext)
            }
        }

        fun safeCtx(): Context? = appCtx
    }
}
