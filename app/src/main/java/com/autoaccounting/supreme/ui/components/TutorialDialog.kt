package com.autoaccounting.supreme.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TutorialDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "使用教程",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                TutorialItem(
                    step = "1",
                    title = "核心配置 (必做)",
                    content = "App 依赖 AI 大模型分析图片。请务必在设置页选择服务商（推荐硅基流动），填入正确的 API Key 并保存。配置错误将导致无法识别。"
                )

                TutorialItem(
                    step = "2",
                    title = "如何记账",
                    content = "• 快捷磁贴：下拉通知栏，点击“记一笔”直接截屏识别 (推荐)。\n" +
                            "• 手动记录：点击首页右下角“+”号。"
                )

                TutorialItem(
                    step = "3",
                    title = "无障碍与自动化",
                    content = "开启无障碍服务后，截图将不再弹窗询问，实现静默记账。识别结果会以通知形式弹出，支持在通知栏直接输入金额修正 (输入正数即可，自动转为支出)。"
                )

                TutorialItem(
                    step = "4",
                    title = "查看与编辑",
                    content = "首页列表已升级为按天聚合的卡片。点击记录左侧的小图标可查看原图。点击单条记录可进入详情页，支持修改分类、补录图片或修改时间。"
                )

                TutorialItem(
                    step = "5",
                    title = "数据安全与迁移",
                    content = "数据完全本地化。我们提供了“导出完整备份包 (.zip)”功能，包含所有账单数据和截图文件。换机时只需导入该 ZIP 包，即可完美恢复。"
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("我学会了")
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp
    )
}

@Composable
private fun TutorialItem(step: String, title: String, content: String) {
    Column(modifier = Modifier.padding(bottom = 16.dp)) {
        Text(
            text = "$step. $title",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = content,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 20.sp
        )
    }
}

// 【修复版】关于页面弹窗
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = null,
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(16.dp))

                // 【核心修复】使用 Icon 替代 Image 加载 mipmap，避免资源崩溃
                Surface(
                    modifier = Modifier.size(80.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = "App Icon",
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 2. 名字与版本
                Text(
                    text = "Auto Accounting",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "v1.0.0",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(24.dp))

                // 3. 致谢 Pinme (可点击跳转)
                Text(
                    text = "本项目核心逻辑与灵感来源于\nhttps://github.com/BryceWG/Pinme",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/BryceWG/Pinme"))
                        try { context.startActivity(intent) } catch (e: Exception) {}
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 4. 初衷与声明
                Text(
                    text = "初衷是为了解决自己的三星手机不能识屏记账（主要是羡慕国产手机,特别是女朋友的VIVO），代码改写全由 Gemini 接手。\n\n本项目不用于盈利和商业用途。",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 20.sp
                )

                Spacer(modifier = Modifier.height(32.dp))

                // 5. 署名
                Text(
                    text = "Designed by Supreme辉",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                    // 移除了 FontFamily.Cursive，防止部分系统缺失导致回退样式不一致
                )

                Spacer(modifier = Modifier.height(8.dp)) // 增加一点间距

                // 6. 本项目地址 (新增部分)
                Text(
                    text = "本项目地址：https://github.com/supremehui/-Auto-Accounting",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.primary, // 保持链接颜色一致
                    modifier = Modifier.clickable {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/supremehui/-Auto-Accounting"))
                        try { context.startActivity(intent) } catch (e: Exception) {}
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp
    )
}