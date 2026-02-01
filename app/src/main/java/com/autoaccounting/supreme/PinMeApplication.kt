package com.autoaccounting.supreme

import android.app.Application
import android.util.Log
// 【修复】修正导入路径
import com.autoaccounting.supreme.db.DatabaseProvider
import com.autoaccounting.supreme.usage.SourceAppTracker

class supremeApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this

        // 1. 全局初始化数据库
        DatabaseProvider.init(this)

        // 2. 初始化来源应用追踪
        try {
            SourceAppTracker.init(this)
        } catch (e: Exception) {
            Log.e("PinMeApp", "SourceAppTracker init failed", e)
        }
    }

    companion object {
        lateinit var instance: PinMeApplication
            private set
    }
}