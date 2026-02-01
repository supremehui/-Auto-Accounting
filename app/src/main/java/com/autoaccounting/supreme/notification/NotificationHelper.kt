package com.autoaccounting.supreme.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import com.autoaccounting.supreme.db.ExpenseRecord

/**
 * 简单的通知辅助工具类
 * 用于在记账成功后发送状态栏通知
 */
object NotificationHelper {
    private const val CHANNEL_ID = "expense_result_channel"
    private const val CHANNEL_NAME = "记账结果"

    fun showResultNotification(context: Context, record: ExpenseRecord, bitmap: Bitmap?) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // 1. 创建通知渠道 (Android 8.0+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
                description = "显示自动记账的结果"
                enableLights(true)
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }

        // 2. 构建通知内容
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            // 如果你有自己的图标，请替换 R.drawable.ic_launcher_foreground
            // 这里暂时用系统自带的图标以防报错
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle("记账成功: ¥${String.format("%.2f", -record.amount)}") // 显示正数金额
            .setContentText("${record.merchant} - ${record.category}")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)

        // 3. 如果有截图，显示大图样式
        if (bitmap != null) {
            builder.setLargeIcon(bitmap)
            builder.setStyle(NotificationCompat.BigPictureStyle()
                .bigPicture(bitmap)
                .bigLargeIcon(null as Bitmap?))
        }

        // 4. 发送通知 (使用记录ID作为通知ID，避免覆盖)
        manager.notify(record.id.toInt(), builder.build())
    }
}