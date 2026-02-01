package com.autoaccounting.supreme.capture

// 【修复1】修正导入路径
import com.autoaccounting.supreme.db.DatabaseProvider
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.TileService

class QuickCaptureTileService : TileService() {

    override fun onClick() {
        super.onClick()

        // 【修复2】直接调用 init，去掉错误的 ::isInitialized 检查
        DatabaseProvider.init(applicationContext)

        // 尝试收起状态栏
        try {
            val closeIntent = Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
            sendBroadcast(closeIntent)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 如果开启了无障碍，利用无障碍服务来“物理”收起通知栏 (针对 Android 12+)
        if (AccessibilityCaptureService.isServiceEnabled(this)) {
            // 让 AccessibilityService 执行收起动作
            val collapseIntent = Intent(this, AccessibilityCaptureService::class.java).apply {
                action = AccessibilityCaptureService.ACTION_COLLAPSE_SHADE
            }
            startService(collapseIntent)

            // 稍微延迟后截图，给动画一点时间
            Handler(Looper.getMainLooper()).postDelayed({
                AccessibilityCaptureService.triggerCapture(this)
            }, 550)
        } else {
            // 如果没开无障碍，只能通过启动 Activity 来间接收起 (startActivityAndCollapse)
            // 这种方式会有一个弹窗 Activity，但能保证收起
            startActivityAndCollapse(
                Intent(this, CaptureActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}