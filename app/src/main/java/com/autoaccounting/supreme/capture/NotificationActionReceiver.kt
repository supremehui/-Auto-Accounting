package com.autoaccounting.supreme.capture

import com.autoaccounting.supreme.db.DatabaseProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.app.RemoteInput
import com.autoaccounting.supreme.notification.UnifiedNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.abs

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val recordId = intent.getLongExtra("record_id", -1)
        if (recordId == -1L) return

        // 确保数据库已初始化
        DatabaseProvider.init(context)

        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.Main).launch {
            try {
                // 优先检查是否有 RemoteInput (通知栏输入)
                val remoteInput = RemoteInput.getResultsFromIntent(intent)
                if (remoteInput != null) {
                    val inputText = remoteInput.getCharSequence(UnifiedNotificationManager.KEY_TEXT_REPLY)?.toString()
                    if (!inputText.isNullOrEmpty()) {
                        handleInlineEdit(context, recordId, inputText)
                    }
                } else {
                    handleAction(context, action, recordId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    // 处理通知栏直接输入金额
    private suspend fun handleInlineEdit(context: Context, recordId: Long, inputText: String) {
        val dao = DatabaseProvider.dao()
        val record = dao.getExpenseById(recordId) ?: return

        try {
            // 【优化逻辑】：默认为填入正值为消费（支出）。
            // 解析用户输入的数值
            val rawValue = inputText.toDouble()

            // 如果输入的是正数（如 20），强制转为负数（-20），代表支出。
            // 如果用户硬是输入了负数（如 -20），则保持为负数。
            // 这样符合直觉：通知栏主要用于修正刚才那一笔消费的金额。
            val newAmount = if (rawValue > 0) -rawValue else rawValue

            val updatedRecord = record.copy(amount = newAmount)
            dao.updateExpense(updatedRecord)

            // 更新通知显示新金额
            UnifiedNotificationManager(context).showExpenseNotification(updatedRecord, null)
            Toast.makeText(context, "金额已修正为: $newAmount", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "无效的金额格式", Toast.LENGTH_SHORT).show()
        }
    }

    private suspend fun handleAction(context: Context, action: String, recordId: Long) {
        val dao = DatabaseProvider.dao()
        val record = dao.getExpenseById(recordId) ?: return

        when (action) {
            "ACTION_MODIFY_AMOUNT" -> {
                // 如果没有 RemoteInput (旧版本或点击了按钮本身而非输入框)，则跳转 App
                val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                context.startActivity(launchIntent)
            }
            "ACTION_JUMP_SOURCE" -> {
                val sourcePkg = record.sourceApp
                if (sourcePkg != null) {
                    try {
                        val launchIntent = context.packageManager.getLaunchIntentForPackage(sourcePkg)
                        if (launchIntent != null) {
                            context.startActivity(launchIntent)
                        } else {
                            Toast.makeText(context, "无法打开应用", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                UnifiedNotificationManager(context).cancelNotification(recordId.toInt())
            }
        }
    }
}