package com.autoaccounting.supreme.capture

// 【修复1】使用正确的包名导入
import com.autoaccounting.supreme.db.DatabaseProvider
import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import com.autoaccounting.supreme.extract.ExtractWorkflow
import com.autoaccounting.supreme.notification.UnifiedNotificationManager
import com.autoaccounting.supreme.qrcode.QrCodeDetector
import kotlinx.coroutines.*

class AccessibilityCaptureService : AccessibilityService() {

    private val serviceScope = CoroutineScope(Dispatchers.Default + Job())
    private var lastCaptureTime = 0L
    private val CAPTURE_COOLDOWN = 2000L

    override fun onServiceConnected() {
        super.onServiceConnected()
        // 【修复2】直接调用 init。
        // DatabaseProvider 是单例 object，不能用 isInitialized 检查。
        // 它的 init 方法内部已经有了防重复初始化的检查，所以直接调用是安全的。
        DatabaseProvider.init(applicationContext)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TRIGGER_CAPTURE -> {
                val now = System.currentTimeMillis()
                if (now - lastCaptureTime > CAPTURE_COOLDOWN) {
                    lastCaptureTime = now
                    performCapture()
                }
            }
            ACTION_COLLAPSE_SHADE -> {
                performCollapseShade()
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun performCollapseShade() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }

        try {
            sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS))
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun performCapture() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val notificationManager = UnifiedNotificationManager(this)
            val analyzingId = notificationManager.showAnalyzingNotification()

            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val bitmap = Bitmap.wrapHardwareBuffer(
                            screenshot.hardwareBuffer,
                            screenshot.colorSpace
                        )
                        val copy = bitmap?.copy(Bitmap.Config.ARGB_8888, true)
                        screenshot.hardwareBuffer.close()

                        if (copy != null) {
                            processBitmap(copy, analyzingId)
                        } else {
                            notificationManager.updateToError("截图获取失败 (Empty)", analyzingId)
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        notificationManager.updateToError("截图失败: Code $errorCode", analyzingId)
                    }
                }
            )
        } else {
            val intent = Intent(this, ScreenCaptureService::class.java)
            startForegroundService(intent)
        }
    }

    private fun processBitmap(bitmap: Bitmap, notificationId: Int) {
        serviceScope.launch {
            val notificationManager = UnifiedNotificationManager(this@AccessibilityCaptureService)
            try {
                val sourcePackage = try {
                    var pkg: String? = null
                    if (rootInActiveWindow != null) {
                        pkg = rootInActiveWindow.packageName?.toString()
                    }
                    pkg
                } catch (e: Exception) {
                    null
                }

                val qrDeferred = async { QrCodeDetector.detect(bitmap) }
                val extractDeferred = async { ExtractWorkflow(this@AccessibilityCaptureService).processScreenshot(bitmap, sourcePackage) }

                val qrResult = qrDeferred.await()
                val record = extractDeferred.await()

                val savedId = DatabaseProvider.dao().insertExpense(record)
                val savedRecord = record.copy(id = savedId)

                notificationManager.updateToSuccess(savedRecord, qrResult?.croppedBitmap, notificationId)

            } catch (e: Exception) {
                e.printStackTrace()
                notificationManager.updateToError("分析出错: ${e.message}", notificationId)
            } finally {
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        const val ACTION_TRIGGER_CAPTURE = "com.autoaccounting.supreme.action.TRIGGER_CAPTURE"
        const val ACTION_COLLAPSE_SHADE = "com.autoaccounting.supreme.action.COLLAPSE_SHADE"

        fun isServiceEnabled(context: Context): Boolean {
            val expectedComponentName = "${context.packageName}/${AccessibilityCaptureService::class.java.canonicalName}"
            val enabledServicesSetting = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServicesSetting.contains(expectedComponentName)
        }

        fun openAccessibilitySettings(context: Context) {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        fun triggerCapture(context: Context) {
            val intent = Intent(context, AccessibilityCaptureService::class.java).apply {
                action = ACTION_TRIGGER_CAPTURE
            }
            context.startService(intent)
        }
    }
}