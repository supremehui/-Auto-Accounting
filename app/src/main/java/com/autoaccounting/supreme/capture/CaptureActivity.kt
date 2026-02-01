package com.autoaccounting.supreme.capture

// 【修复1】修正导入路径
import com.autoaccounting.supreme.db.DatabaseProvider
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Toast

/**
 * 一个透明的 Activity，用于请求录屏权限 (MediaProjection)
 * 或者作为无障碍截图的触发入口
 */
class CaptureActivity : Activity() {

    private lateinit var mediaProjectionManager: MediaProjectionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 【修复2】直接调用 init，不需要也不支持 ::isInitialized
        // DatabaseProvider.init() 内部有判断，重复调用是安全的
        DatabaseProvider.init(applicationContext)

        // 1. 优先尝试使用无障碍服务截图 (静默，无弹窗)
        if (AccessibilityCaptureService.isServiceEnabled(this)) {
            AccessibilityCaptureService.triggerCapture(this)
            finish()
            return
        }

        // 2. 如果无障碍未开启，回退到 Android 原生录屏 (会有系统弹窗)
        mediaProjectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val intent = mediaProjectionManager.createScreenCaptureIntent()
        startActivityForResult(intent, REQUEST_CODE_CAPTURE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE_CAPTURE) {
            if (resultCode == RESULT_OK && data != null) {
                // 用户允许录屏，启动前台服务进行截图
                val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
                    // 这里使用硬编码的字符串 key，以匹配 ScreenCaptureService 中的定义
                    putExtra("resultCode", resultCode)
                    putExtra("data", data)
                }

                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }
            } else {
                Toast.makeText(this, "取消截图", Toast.LENGTH_SHORT).show()
            }
        }
        finish()
    }

    companion object {
        private const val REQUEST_CODE_CAPTURE = 1001

        /**
         * 外部调用此方法开始截图流程
         * (例如：从磁贴、桌面快捷方式调用)
         */
        fun requestCapture(context: Context) {
            val intent = Intent(context, CaptureActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}