package com.autoaccounting.supreme.usage

import android.app.Application
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.autoaccounting.supreme.Constants
// 【修复1】修正导入路径
import com.autoaccounting.supreme.db.DatabaseProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SourceAppTracker {

    fun init(application: Application) {
    }

    fun enable(context: Context) {
        if (!hasPermission(context)) {
            val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    // 【修复】改为 suspend 函数，因为内部调用了 Room 的 suspend 方法
    suspend fun isEnabled(context: Context): Boolean {
        return withContext(Dispatchers.IO) {
            // 【修复2】确保数据库已初始化
            DatabaseProvider.init(context)

            // 检查 1: 用户是否在 App 设置里开启了功能
            val pref = DatabaseProvider.dao().getPreference(Constants.PREF_SOURCE_APP_JUMP_ENABLED)?.toBoolean() ?: false
            // 检查 2: 是否授予了系统权限
            pref && hasPermission(context)
        }
    }

    fun resolveForegroundPackage(context: Context): String? {
        if (!hasPermission(context)) return null

        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val endTime = System.currentTimeMillis()
        val startTime = endTime - 1000 * 60

        val events = usageStatsManager.queryEvents(startTime, endTime)
        val usageEvent = UsageEvents.Event()

        var lastAppPackage: String? = null
        var lastAppTime: Long = 0
        val currentPackage = context.packageName

        while (events.hasNextEvent()) {
            events.getNextEvent(usageEvent)
            if (usageEvent.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                if (usageEvent.packageName != currentPackage && !isSystemUI(usageEvent.packageName)) {
                    if (usageEvent.timeStamp > lastAppTime) {
                        lastAppTime = usageEvent.timeStamp
                        lastAppPackage = usageEvent.packageName
                    }
                }
            }
        }
        return lastAppPackage
    }

    private fun hasPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        val mode = appOps.checkOpNoThrow(
            android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(),
            context.packageName
        )
        return mode == android.app.AppOpsManager.MODE_ALLOWED
    }

    private fun isSystemUI(packageName: String): Boolean {
        val lower = packageName.lowercase()
        return lower.contains("launcher") || lower.contains("systemui") || lower.contains("nexuslauncher")
    }
}