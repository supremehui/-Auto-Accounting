package com.autoaccounting.supreme.capture

import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.os.IBinder
import android.widget.Toast
// 【修复】修正导入路径
import com.autoaccounting.supreme.db.DatabaseProvider
import com.autoaccounting.supreme.db.ExpenseRecord
import com.autoaccounting.supreme.notification.NotificationHelper
import kotlinx.coroutines.*

class ScreenCaptureService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())

    override fun onBind(intent: Intent?): IBinder? = null

    // ... (保留你原有的 onCreate, onDestroy, onStartCommand 等生命周期代码) ...
    // 注意：如果是完整的 Service，这里应该有 onStartCommand 来接收 Intent 并调用 processScreenshot
    // 由于你提供的代码主要是处理逻辑部分，请确保保留原有的 MediaProjection 逻辑

    /**
     * 【回退版本】处理截屏图片：直接请求 AI 分析
     */
    private fun processScreenshot(bitmap: Bitmap) {
        serviceScope.launch(Dispatchers.IO) {
            try {
                // 确保数据库初始化
                DatabaseProvider.init(applicationContext)

                // 1. 提示开始分析
                withContext(Dispatchers.Main) {
                    Toast.makeText(applicationContext, "正在请求 AI 分析...", Toast.LENGTH_SHORT).show()
                }

                // 2. 直接调用 LLM (网络请求)
                val llmRecord = callLlmApi(bitmap)

                if (llmRecord != null) {
                    // 3. 保存账单
                    DatabaseProvider.dao().insertExpense(llmRecord)

                    // 4. 发送通知
                    withContext(Dispatchers.Main) {
                        NotificationHelper.showResultNotification(this@ScreenCaptureService, llmRecord, bitmap)
                    }
                } else {
                    // 5. 识别失败
                    withContext(Dispatchers.Main) {
                        Toast.makeText(applicationContext, "AI 无法识别，请手动记账", Toast.LENGTH_SHORT).show()
                    }
                }

            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(applicationContext, "识别出错: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    /**
     * 封装 LLM 调用逻辑
     */
    private suspend fun callLlmApi(bitmap: Bitmap): ExpenseRecord? {
        // TODO: 请将你原有的 LLM 请求代码粘贴到这里 !!!
        // 如果你之前有完整的 LLMClient 代码，请恢复它
        return null // 占位符
    }
}