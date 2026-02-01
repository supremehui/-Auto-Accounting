package com.autoaccounting.supreme.capture

// 【修复】修正导入路径
import com.autoaccounting.supreme.db.DatabaseProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.autoaccounting.supreme.notification.UnifiedNotificationManager

class NotificationDismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // 当用户手动滑动关闭通知时触发，这里可以做一些清理工作，目前留空即可
        // 主要是为了 setDeleteIntent 不报错
    }
}