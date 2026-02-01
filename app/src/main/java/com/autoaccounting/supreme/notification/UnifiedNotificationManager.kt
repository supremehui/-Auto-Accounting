package com.autoaccounting.supreme.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput // 注意：使用 AndroidX 的 RemoteInput
import com.autoaccounting.supreme.Constants
import com.autoaccounting.supreme.MainActivity
import com.autoaccounting.supreme.R
import com.autoaccounting.supreme.capture.NotificationActionReceiver
import com.autoaccounting.supreme.capture.NotificationDismissReceiver
// 【修复】修正导入路径
import com.autoaccounting.supreme.db.DatabaseProvider
import com.autoaccounting.supreme.db.ExpenseRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class UnifiedNotificationManager(private val context: Context) {

    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        createNotificationChannel()
    }

    fun buildAnalyzingNotification(): Notification {
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("正在分析截图...")
            .setContentText("AI 正在识别账单信息")
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun showAnalyzingNotification(): Int {
        val notificationId = (System.currentTimeMillis() % 10000).toInt() + 10000
        val notification = buildAnalyzingNotification()
        notificationManager.notify(notificationId, notification)
        return notificationId
    }

    fun updateToSuccess(record: ExpenseRecord, qrBitmap: Bitmap? = null, analyzingNotificationId: Int? = null) {
        if (analyzingNotificationId != null) {
            cancelNotification(analyzingNotificationId)
        }
        showExpenseNotification(record, qrBitmap)
    }

    fun updateToError(errorMessage: String, analyzingNotificationId: Int? = null) {
        val id = analyzingNotificationId ?: ((System.currentTimeMillis() % 10000).toInt())
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("识别失败")
            .setContentText(errorMessage)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
        notificationManager.notify(id, builder.build())
    }

    fun showExpenseNotification(record: ExpenseRecord, qrBitmap: Bitmap? = null) {
        val notificationId = record.id.toInt()

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context, notificationId, contentIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 【优化】添加 RemoteInput 以支持通知栏直接输入
        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("输入新金额 (如 -20)")
            .build()

        val modifyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = "ACTION_MODIFY_AMOUNT"
            putExtra("record_id", record.id)
            // 必须设置 FLAG_RECEIVER_FOREGROUND 保证响应速度
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        }

        // 针对 Android 12+，BroadcastReceiver 的 PendingIntent 需要 Mutable 才能接收 RemoteInput
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val modifyPendingIntent = PendingIntent.getBroadcast(
            context, notificationId * 10 + 1, modifyIntent, flags
        )

        val modifyAction = NotificationCompat.Action.Builder(0, "修改金额", modifyPendingIntent)
            .addRemoteInput(remoteInput)
            .build()

        var jumpAction: NotificationCompat.Action? = null
        if (!record.sourceApp.isNullOrEmpty()) {
            val jumpIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = "ACTION_JUMP_SOURCE"
                putExtra("record_id", record.id)
            }
            val jumpPendingIntent = PendingIntent.getBroadcast(
                context, notificationId * 10 + 2, jumpIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            jumpAction = NotificationCompat.Action.Builder(0, "返回应用", jumpPendingIntent).build()
        }

        val deleteIntent = Intent(context, NotificationDismissReceiver::class.java).apply {
            putExtra("notification_id", notificationId)
        }
        val deletePendingIntent = PendingIntent.getBroadcast(
            context, notificationId, deleteIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("已记账: ${record.merchant}")
            .setContentText("¥ ${String.format("%.2f", record.amount)}  [${record.category}]")
            .setContentIntent(contentPendingIntent)
            .setDeleteIntent(deletePendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(modifyAction) // 使用带输入框的 Action

        if (jumpAction != null) {
            builder.addAction(jumpAction)
        }

        if (qrBitmap != null) {
            builder.setStyle(NotificationCompat.BigPictureStyle().bigPicture(qrBitmap))
        }

        notificationManager.notify(notificationId, builder.build())
        scheduleAutoDismiss(notificationId)
    }

    fun cancelNotification(id: Int) {
        notificationManager.cancel(id)
    }

    fun cancelExpenseNotification(id: Int) {
        cancelNotification(id)
    }

    private fun scheduleAutoDismiss(notificationId: Int) {
        CoroutineScope(Dispatchers.IO).launch {
            // 【修复】确保初始化
            DatabaseProvider.init(context)
            val dao = DatabaseProvider.dao()
            val secondsStr = dao.getPreference(Constants.PREF_AUTO_DISMISS_SECONDS)
            val seconds = secondsStr?.toIntOrNull() ?: Constants.DEFAULT_AUTO_DISMISS_SECONDS

            if (seconds > 0) {
                kotlinx.coroutines.delay(seconds * 1000L)
                notificationManager.cancel(notificationId)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "记账通知"
            val descriptionText = "显示自动记账的结果"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "expense_channel"
        const val ONGOING_NOTIFICATION_ID = 999
        const val KEY_TEXT_REPLY = "key_text_reply"
    }
}