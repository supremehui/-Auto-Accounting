package com.autoaccounting.supreme

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Parcelable
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.autoaccounting.supreme.share.ShareProcessorService

class ShareReceiverActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 这是一个透明 Activity，不加载 UI
        handleIntent(intent)
        finish()
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return

        val action = intent.action
        val type = intent.type

        if (Intent.ACTION_SEND == action && type != null) {
            if (type.startsWith("image/")) {
                val uri = intent.getParcelableExtra<Parcelable>(Intent.EXTRA_STREAM) as? Uri
                if (uri != null) {
                    // 【关键调用】现在 ShareProcessorService 已经有了这个方法
                    ShareProcessorService.startWithImage(this, uri)
                } else {
                    Toast.makeText(this, "无法获取图片", Toast.LENGTH_SHORT).show()
                }
            } else if (type.startsWith("text/")) {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (text != null) {
                    ShareProcessorService.startWithText(this, text)
                }
            }
        }
    }
}