package com.autoaccounting.supreme.share

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.IBinder
import android.util.Log
import android.widget.Toast
// 【修复】修正导入路径
import com.autoaccounting.supreme.db.DatabaseProvider
import com.autoaccounting.supreme.extract.ExtractWorkflow
import com.autoaccounting.supreme.notification.UnifiedNotificationManager
import com.autoaccounting.supreme.qrcode.QrCodeDetector
import com.autoaccounting.supreme.widget.PinMeWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ShareProcessorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var notificationManager: UnifiedNotificationManager

    companion object {
        private const val ACTION_PROCESS_IMAGE = "action_process_image"
        private const val ACTION_PROCESS_TEXT = "action_process_text"
        private const val EXTRA_URI = "extra_uri"
        private const val EXTRA_TEXT = "extra_text"

        // 提供静态启动方法
        fun startWithImage(context: Context, uri: Uri) {
            val intent = Intent(context, ShareProcessorService::class.java).apply {
                action = ACTION_PROCESS_IMAGE
                putExtra(EXTRA_URI, uri)
            }
            context.startService(intent)
        }

        fun startWithText(context: Context, text: String) {
            val intent = Intent(context, ShareProcessorService::class.java).apply {
                action = ACTION_PROCESS_TEXT
                putExtra(EXTRA_TEXT, text)
            }
            context.startService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        // 确保数据库初始化
        DatabaseProvider.init(this)
        notificationManager = UnifiedNotificationManager(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PROCESS_IMAGE -> {
                val uri = intent.getParcelableExtra<Uri>(EXTRA_URI)
                if (uri != null) processImage(uri)
            }
            ACTION_PROCESS_TEXT -> {
                val text = intent.getStringExtra(EXTRA_TEXT)
                if (text != null) processText(text)
            }
        }
        return START_NOT_STICKY
    }

    private fun processImage(uri: Uri) {
        notificationManager.showAnalyzingNotification()
        Toast.makeText(this, "PinMe: 正在后台分析...", Toast.LENGTH_SHORT).show()

        serviceScope.launch {
            try {
                // 1. 读取图片
                val bitmap = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it)
                    } ?: throw IllegalStateException("无法读取分享的图片")
                }

                // 2. 并行分析
                val (qrResult, record) = coroutineScope {
                    val qrDeferred = async(Dispatchers.IO) { QrCodeDetector.detect(bitmap) }
                    val extractDeferred = async(Dispatchers.IO) {
                        ExtractWorkflow(this@ShareProcessorService).processScreenshot(bitmap, "外部分享")
                    }
                    qrDeferred.await() to extractDeferred.await()
                }

                // 3. 存入数据库
                val savedId = withContext(Dispatchers.IO) {
                    DatabaseProvider.dao().insertExpense(record)
                }
                val savedRecord = record.copy(id = savedId)

                // 4. 发送成功通知 & 更新 Widget
                notificationManager.updateToSuccess(savedRecord, qrResult?.croppedBitmap)
                withContext(Dispatchers.IO) {
                    PinMeWidget.updateWidgetContent(applicationContext)
                }

                // 5. 回收资源
                bitmap.recycle()

            } catch (e: Exception) {
                Log.e("ShareProcessor", "Error", e)
                notificationManager.updateToError("分析失败: ${e.message}")
            }
            // 处理完自动停止服务
            stopSelf()
        }
    }

    private fun processText(text: String) {
        // 暂时预留文本处理接口
        Toast.makeText(this, "暂不支持纯文本记账", Toast.LENGTH_SHORT).show()
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}