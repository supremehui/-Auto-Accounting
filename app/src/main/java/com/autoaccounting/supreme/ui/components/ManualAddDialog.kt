package com.autoaccounting.supreme.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.autoaccounting.supreme.db.ExpenseRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualAddDialog(
    initialRecord: ExpenseRecord? = null,
    onDismiss: () -> Unit,
    onConfirm: (ExpenseRecord) -> Unit,
    onDelete: () -> Unit
) {
    // 表单状态
    var amount by remember { mutableStateOf(if (initialRecord != null) String.format("%.2f", -initialRecord.amount) else "") }
    var merchant by remember { mutableStateOf(initialRecord?.merchant ?: "") }
    var category by remember { mutableStateOf(initialRecord?.category ?: "餐饮") }
    var note by remember { mutableStateOf(initialRecord?.note ?: "") }

    // 【时间状态】初始化为记录时间或当前时间
    var transactionTime by remember { mutableLongStateOf(initialRecord?.transactionTime ?: System.currentTimeMillis()) }

    // 图片路径状态
    val imagePath = initialRecord?.imagePath
    var showFullImage by remember { mutableStateOf(false) }

    // 滚动状态
    val scrollState = rememberScrollState()

    // 分类下拉菜单状态
    var expanded by remember { mutableStateOf(false) }
    val categories = listOf("餐饮", "交通", "购物", "日用", "娱乐", "医疗", "教育", "居住", "人情", "工资", "理财", "其他")

    // 【新增】控制日期和时间选择器的显示
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    // === 1. 日期选择器逻辑 (Compose Native) ===
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = transactionTime
        )

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { selectedDateMillis ->
                        // 逻辑：保留原来的时分秒，只更新年月日
                        val calendar = Calendar.getInstance()
                        calendar.timeInMillis = selectedDateMillis
                        // DatePicker 返回的是 UTC 0点，需要转换
                        // 这里简化处理：获取选中的年月日
                        val year = calendar.get(Calendar.YEAR)
                        val month = calendar.get(Calendar.MONTH)
                        val day = calendar.get(Calendar.DAY_OF_MONTH)

                        val currentCal = Calendar.getInstance()
                        currentCal.timeInMillis = transactionTime
                        currentCal.set(Calendar.YEAR, year)
                        currentCal.set(Calendar.MONTH, month)
                        currentCal.set(Calendar.DAY_OF_MONTH, day)

                        transactionTime = currentCal.timeInMillis
                    }
                    showDatePicker = false
                    showTimePicker = true // 选完日期，自动跳出时间选择
                }) { Text("下一步") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // === 2. 时间选择器逻辑 (Compose Native) ===
    if (showTimePicker) {
        val cal = Calendar.getInstance().apply { timeInMillis = transactionTime }
        val timePickerState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = true
        )

        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val newCal = Calendar.getInstance().apply { timeInMillis = transactionTime }
                    newCal.set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                    newCal.set(Calendar.MINUTE, timePickerState.minute)
                    transactionTime = newCal.timeInMillis
                    showTimePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("取消") }
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text("选择时间", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 16.dp))
                    TimePicker(state = timePickerState)
                }
            }
        )
    }

    // === 主弹窗 ===
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .imePadding(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (initialRecord == null) "记一笔" else "编辑账单",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Start)
                )

                Spacer(modifier = Modifier.height(24.dp))

                // 1. 金额
                OutlinedTextField(
                    value = amount,
                    onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) amount = it },
                    label = { Text("金额") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 2. 商户
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("商家/用途") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 3. 分类
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("分类") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        categories.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item) },
                                onClick = { category = item; expanded = false }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 4. 时间 (修改点：使用 InteractionSource 响应点击)
                val timeStr = remember(transactionTime) {
                    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(transactionTime))
                }
                OutlinedTextField(
                    value = timeStr,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("时间") },
                    // 使用 Schedule 图标表示可以选时间
                    trailingIcon = { Icon(Icons.Rounded.Schedule, "选择时间") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    // 使用 InteractionSource 处理点击，保证用户体验
                    interactionSource = remember { MutableInteractionSource() }.also { interactionSource ->
                        LaunchedEffect(interactionSource) {
                            interactionSource.interactions.collect {
                                if (it is PressInteraction.Release) {
                                    showDatePicker = true
                                }
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 5. 备注
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注 (可选)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                // 图片预览区域
                if (!imagePath.isNullOrEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    val bitmap = rememberBitmapFromPath(imagePath)

                    if (bitmap != null) {
                        Card(
                            onClick = { showFullImage = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(150.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "账单截图",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Image, null, tint = Color.White)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("点击查看原图", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // 底部按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (initialRecord != null) {
                        TextButton(
                            onClick = onDelete,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("删除")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    TextButton(onClick = onDismiss) {
                        Text("取消")
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = {
                            val amountVal = amount.toDoubleOrNull() ?: 0.0
                            if (amountVal > 0 && merchant.isNotBlank()) {
                                val finalRecord = ExpenseRecord(
                                    id = initialRecord?.id ?: 0,
                                    amount = -amountVal,
                                    merchant = merchant,
                                    category = category,
                                    transactionTime = transactionTime,
                                    note = note,
                                    imagePath = imagePath
                                )
                                onConfirm(finalRecord)
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("完成")
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // 全屏查看大图弹窗
    if (showFullImage && !imagePath.isNullOrEmpty()) {
        FullScreenImageDialog(imagePath = imagePath, onDismiss = { showFullImage = false })
    }
}

// 全屏图片查看器组件
@Composable
fun FullScreenImageDialog(imagePath: String, onDismiss: () -> Unit) {
    val bitmap = rememberBitmapFromPath(imagePath)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Full Image",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text("无法加载图片", color = Color.White)
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .statusBarsPadding()
            ) {
                Icon(Icons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }
    }
}

// 异步加载 Bitmap 的辅助函数
@Composable
fun rememberBitmapFromPath(path: String): Bitmap? {
    return produceState<Bitmap?>(initialValue = null, key1 = path) {
        value = withContext(Dispatchers.IO) {
            try {
                val file = File(path)
                if (file.exists()) {
                    BitmapFactory.decodeFile(file.absolutePath)
                } else {
                    null
                }
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }.value
}