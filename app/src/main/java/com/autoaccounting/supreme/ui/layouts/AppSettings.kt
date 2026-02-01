package com.autoaccounting.supreme.ui.layouts

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Help
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.autoaccounting.supreme.Constants
import com.autoaccounting.supreme.db.DatabaseProvider
import com.autoaccounting.supreme.db.ExpenseRecord
import com.autoaccounting.supreme.db.PreferenceEntity
import com.autoaccounting.supreme.ui.components.AboutDialog
import com.autoaccounting.supreme.ui.components.TutorialDialog
import com.autoaccounting.supreme.vllm.LlmProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val dao = DatabaseProvider.dao()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    // 状态定义
    var provider by remember { mutableStateOf(LlmProvider.SILICON_FLOW) }
    var customBaseUrl by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var modelName by remember { mutableStateOf("") }
    var systemPrompt by remember { mutableStateOf("") }
    var temperature by remember { mutableStateOf("0.1") }

    // 功能开关
    var useAccessibility by remember { mutableStateOf(false) }
    var captureToast by remember { mutableStateOf(true) }
    var jumpSource by remember { mutableStateOf(false) }
    var autoSaveImage by remember { mutableStateOf(true) }
    var autoDismiss by remember { mutableStateOf("0") }

    var showProviderMenu by remember { mutableStateOf(false) }
    var showApiKey by remember { mutableStateOf(false) }

    // 【新增】控制教程和关于弹窗
    var showTutorial by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }

    // 初始化加载配置
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            DatabaseProvider.init(context)

            val providerStr = dao.getPreference(Constants.PREF_LLM_PROVIDER)
            provider = LlmProvider.fromString(providerStr)
            customBaseUrl = dao.getPreference(Constants.PREF_LLM_CUSTOM_BASE_URL) ?: ""
            apiKey = dao.getPreference(Constants.PREF_LLM_API_KEY) ?: ""
            modelName = dao.getPreference(Constants.PREF_LLM_MODEL) ?: "Qwen/Qwen2.5-VL-7B-Instruct"
            systemPrompt = dao.getPreference(Constants.PREF_CUSTOM_SYSTEM_INSTRUCTION) ?: Constants.DEFAULT_SYSTEM_INSTRUCTION
            temperature = dao.getPreference(Constants.PREF_LLM_TEMPERATURE) ?: "0.1"

            useAccessibility = dao.getPreference(Constants.PREF_USE_ACCESSIBILITY_CAPTURE)?.toBoolean() ?: false
            captureToast = dao.getPreference(Constants.PREF_CAPTURE_TOAST_ENABLED)?.toBoolean() ?: true
            jumpSource = dao.getPreference(Constants.PREF_SOURCE_APP_JUMP_ENABLED)?.toBoolean() ?: false
            autoSaveImage = dao.getPreference(Constants.PREF_AUTO_SAVE_IMAGE)?.toBoolean() ?: true
            autoDismiss = dao.getPreference(Constants.PREF_AUTO_DISMISS_SECONDS) ?: "0"
        }
    }

    fun savePref(key: String, value: String) {
        scope.launch(Dispatchers.IO) { dao.setPreference(PreferenceEntity(key, value)) }
    }

    // === 导出 ZIP 逻辑 ===
    val exportLauncher = rememberLauncherForActivityResult(contract = ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let {
            scope.launch(Dispatchers.IO) {
                try {
                    val records = dao.getAllExpenses()
                    context.contentResolver.openOutputStream(it)?.use { outputStream ->
                        val zipOut = ZipOutputStream(outputStream)

                        val sb = StringBuilder()
                        sb.append("\uFEFF"); sb.append("时间,分类,商户,金额,备注,图片文件名\n")
                        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

                        records.sortedByDescending { r -> r.transactionTime }.forEach { record ->
                            val time = sdf.format(Date(record.transactionTime))
                            val cleanMerchant = record.merchant.replace(",", "，").replace("\n", " ")
                            val cleanNote = (record.note ?: "").replace(",", "，").replace("\n", " ")
                            val cleanCategory = record.category.replace(",", "，")
                            val imgFileName = record.imagePath?.let { path -> File(path).name } ?: ""

                            sb.append("$time,$cleanCategory,$cleanMerchant,${record.amount},$cleanNote,$imgFileName\n")

                            if (record.imagePath != null) {
                                val imgFile = File(record.imagePath)
                                if (imgFile.exists()) {
                                    val entry = ZipEntry("images/${imgFile.name}")
                                    zipOut.putNextEntry(entry)
                                    imgFile.inputStream().use { input -> input.copyTo(zipOut) }
                                    zipOut.closeEntry()
                                }
                            }
                        }

                        val csvEntry = ZipEntry("backup_data.csv")
                        zipOut.putNextEntry(csvEntry)
                        zipOut.write(sb.toString().toByteArray())
                        zipOut.closeEntry()
                        zipOut.close()
                    }
                    withContext(Dispatchers.Main) { Toast.makeText(context, "备份成功 (含图片)！", Toast.LENGTH_SHORT).show() }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) { Toast.makeText(context, "导出失败: ${e.message}", Toast.LENGTH_LONG).show() }
                }
            }
        }
    }

    // === 导入 ZIP 逻辑 ===
    val importLauncher = rememberLauncherForActivityResult(contract = ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            scope.launch(Dispatchers.IO) {
                try {
                    val imagesDir = File(context.filesDir, "screenshots")
                    if (!imagesDir.exists()) imagesDir.mkdirs()

                    var csvContent: String? = null
                    var successCount = 0

                    context.contentResolver.openInputStream(it)?.use { inputStream ->
                        val zipIn = ZipInputStream(inputStream)
                        var entry = zipIn.nextEntry

                        while (entry != null) {
                            if (entry.name.endsWith(".csv")) {
                                val reader = BufferedReader(InputStreamReader(zipIn))
                                csvContent = reader.readText()
                            } else if (entry.name.startsWith("images/")) {
                                val fileName = File(entry.name).name
                                if (fileName.isNotEmpty()) {
                                    val targetFile = File(imagesDir, fileName)
                                    FileOutputStream(targetFile).use { out -> zipIn.copyTo(out) }
                                }
                            }
                            zipIn.closeEntry()
                            entry = zipIn.nextEntry
                        }
                    }

                    if (csvContent != null) {
                        val lines = csvContent!!.split("\n")
                        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

                        lines.forEach { line ->
                            val currentLine = line.replace("\uFEFF", "")
                            if (currentLine.isBlank() || currentLine.startsWith("时间,分类")) return@forEach

                            val parts = currentLine.split(",")
                            if (parts.size >= 4) {
                                try {
                                    val dateStr = parts[0].trim()
                                    val category = parts[1].trim()
                                    val merchant = parts[2].trim()
                                    val amount = parts[3].trim().toDouble()
                                    val note = if (parts.size > 4) parts[4].trim() else ""
                                    val imgName = if (parts.size > 5) parts[5].trim() else ""

                                    val time = sdf.parse(dateStr)?.time ?: System.currentTimeMillis()

                                    val imagePath = if (imgName.isNotEmpty()) {
                                        File(imagesDir, imgName).absolutePath
                                    } else null

                                    val record = ExpenseRecord(
                                        amount = amount,
                                        merchant = merchant,
                                        category = category,
                                        transactionTime = time,
                                        note = note,
                                        imagePath = imagePath
                                    )
                                    dao.insertExpense(record)
                                    successCount++
                                } catch (e: Exception) { /* ignore error line */ }
                            }
                        }
                    }
                    withContext(Dispatchers.Main) { Toast.makeText(context, "成功导入 $successCount 条记录", Toast.LENGTH_SHORT).show() }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) { Toast.makeText(context, "导入失败: ${e.message}", Toast.LENGTH_LONG).show() }
                }
            }
        }
    }

    // === 清理无用图片逻辑 ===
    fun cleanOrphanedImages() {
        scope.launch(Dispatchers.IO) {
            try {
                val records = dao.getAllExpenses()
                val usedImages = records.mapNotNull { it.imagePath }.map { File(it).name }.toSet()

                val imagesDir = File(context.filesDir, "screenshots")
                var deletedCount = 0

                if (imagesDir.exists()) {
                    imagesDir.listFiles()?.forEach { file ->
                        if (file.name !in usedImages) {
                            file.delete()
                            deletedCount++
                        }
                    }
                }
                withContext(Dispatchers.Main) { Toast.makeText(context, "清理了 $deletedCount 张无用图片", Toast.LENGTH_SHORT).show() }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { Toast.makeText(context, "清理失败: ${e.message}", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    val cardColor = if (isSystemInDarkTheme()) Color(0xFF1E1E1E) else Color.White

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.statusBars,
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("设置", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 30.dp)
        ) {
            // ... (AI 模型部分) ...
            item { Text("AI 模型服务", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
            item {
                ExposedDropdownMenuBox(
                    expanded = showProviderMenu,
                    onExpandedChange = { showProviderMenu = it },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = provider.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("服务提供商") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showProviderMenu) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = cardColor, unfocusedContainerColor = cardColor)
                    )
                    ExposedDropdownMenu(
                        expanded = showProviderMenu,
                        onDismissRequest = { showProviderMenu = false }
                    ) {
                        LlmProvider.values().forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item.displayName) },
                                onClick = { provider = item; savePref(Constants.PREF_LLM_PROVIDER, item.name); showProviderMenu = false; if (item != LlmProvider.CUSTOM) { savePref(Constants.PREF_LLM_CUSTOM_BASE_URL, "") } }
                            )
                        }
                    }
                }
            }
            if (provider == LlmProvider.CUSTOM) {
                item { OutlinedTextField(value = customBaseUrl, onValueChange = { customBaseUrl = it; savePref(Constants.PREF_LLM_CUSTOM_BASE_URL, it) }, label = { Text("Base URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = cardColor, unfocusedContainerColor = cardColor)) }
            }
            item { OutlinedTextField(value = apiKey, onValueChange = { apiKey = it; savePref(Constants.PREF_LLM_API_KEY, it) }, label = { Text("API Key") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(), trailingIcon = { IconButton(onClick = { showApiKey = !showApiKey }) { Icon(if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null) } }, colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = cardColor, unfocusedContainerColor = cardColor)) }
            item { OutlinedTextField(value = modelName, onValueChange = { modelName = it; savePref(Constants.PREF_LLM_MODEL, it) }, label = { Text("模型名称 (Model ID)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = cardColor, unfocusedContainerColor = cardColor)) }

            item { Text("提示词与调优", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
            item { OutlinedTextField(value = systemPrompt, onValueChange = { systemPrompt = it; savePref(Constants.PREF_CUSTOM_SYSTEM_INSTRUCTION, it) }, label = { Text("系统提示词") }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 6, colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = cardColor, unfocusedContainerColor = cardColor)) }

            // ... (功能与交互部分) ...
            item { Text("功能与交互", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }

            item { SwitchSettingItem("自动保存识别截图", "识别成功后将原图保存到本地 (占用空间)", autoSaveImage, cardColor) { autoSaveImage = it; savePref(Constants.PREF_AUTO_SAVE_IMAGE, it.toString()) } }

            item { SwitchSettingItem("无障碍自动截图", "无需 Root，支持自动收起通知栏", useAccessibility, cardColor) { useAccessibility = it; savePref(Constants.PREF_USE_ACCESSIBILITY_CAPTURE, it.toString()) } }
            item { SwitchSettingItem("记账成功提示 (Toast)", "在屏幕底部显示简短提示", captureToast, cardColor) { captureToast = it; savePref(Constants.PREF_CAPTURE_TOAST_ENABLED, it.toString()) } }
            item { SwitchSettingItem("跳转回来源应用", "点击通知后返回刚才截图的 App", jumpSource, cardColor) { jumpSource = it; savePref(Constants.PREF_SOURCE_APP_JUMP_ENABLED, it.toString()) } }
            item { OutlinedTextField(value = autoDismiss, onValueChange = { if (it.all { char -> char.isDigit() }) { autoDismiss = it; savePref(Constants.PREF_AUTO_DISMISS_SECONDS, it) } }, label = { Text("通知自动消失 (0为不消失)") }, suffix = { Text("秒") }, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = cardColor, unfocusedContainerColor = cardColor)) }

            item { Text("数据管理", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }

            item { Card(onClick = { val fileName = "AutoAccounting_Backup_${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}.zip"; exportLauncher.launch(fileName) }, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = cardColor), shape = RoundedCornerShape(24.dp)) { Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.FolderZip, null, tint = MaterialTheme.colorScheme.primary); Spacer(modifier = Modifier.width(16.dp)); Column(modifier = Modifier.weight(1f)) { Text("导出完整备份包 (.zip)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold); Text("包含 Excel 数据和所有截图", style = MaterialTheme.typography.bodySmall) } } } }

            item { Card(onClick = { importLauncher.launch("application/zip") }, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = cardColor), shape = RoundedCornerShape(24.dp)) { Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Restore, null, tint = MaterialTheme.colorScheme.primary); Spacer(modifier = Modifier.width(16.dp)); Column(modifier = Modifier.weight(1f)) { Text("恢复数据 (.zip)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold); Text("从备份包恢复记录和图片", style = MaterialTheme.typography.bodySmall) } } } }

            item { Card(onClick = { cleanOrphanedImages() }, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = cardColor), shape = RoundedCornerShape(24.dp)) { Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.CleaningServices, null, tint = MaterialTheme.colorScheme.error); Spacer(modifier = Modifier.width(16.dp)); Column(modifier = Modifier.weight(1f)) { Text("清理无用图片", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold); Text("删除已删除账单对应的残留图片", style = MaterialTheme.typography.bodySmall) } } } }

            // 【修改】关于部分拆分为两个卡片
            item { Text("关于", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }

            // 1. 使用教程
            item {
                Card(
                    onClick = { showTutorial = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = cardColor),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.Help, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("使用教程", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("查看配置指南与功能说明", style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // 2. 关于
            item {
                Card(
                    onClick = { showAbout = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = cardColor),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("关于 Auto Accounting", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("版本、致谢与声明", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    // 挂载弹窗
    if (showTutorial) {
        TutorialDialog(onDismiss = { showTutorial = false })
    }

    if (showAbout) {
        AboutDialog(onDismiss = { showAbout = false })
    }
}

@Composable
fun SwitchSettingItem(title: String, subtitle: String, checked: Boolean, cardColor: Color, onCheckedChange: (Boolean) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = cardColor), shape = RoundedCornerShape(24.dp), onClick = { onCheckedChange(!checked) }) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}