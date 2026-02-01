package com.autoaccounting.supreme.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.autoaccounting.supreme.db.ExpenseRecord
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 添加记录的操作回调
 */
data class AddRecordActions(
    val onManualAdd: (record: ExpenseRecord) -> Unit,
    val onPickImage: () -> Unit,
    val onTakePhoto: () -> Unit
)

val LocalAddRecordActions = staticCompositionLocalOf<AddRecordActions?> { null }

@Composable
fun ExpandableFAB(
    expanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    onManualClick: () -> Unit,
    onImageClick: () -> Unit,
    onCameraClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 135f else 0f,
        label = "fab_rotation"
    )

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
    ) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut()
        ) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FABMenuItem(Icons.Rounded.Image, "图库", onImageClick)
                FABMenuItem(Icons.Rounded.Edit, "记一笔", onManualClick)
            }
        }

        FloatingActionButton(
            onClick = { onExpandChange(!expanded) },
            containerColor = MaterialTheme.colorScheme.primary
        ) {
            Icon(Icons.Rounded.Add, if (expanded) "关闭" else "添加", Modifier.rotate(rotation))
        }
    }
}

@Composable
private fun FABMenuItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp)).padding(8.dp))
        Spacer(Modifier.width(12.dp))
        SmallFloatingActionButton(onClick = onClick) {
            Icon(icon, label, Modifier.size(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualAddDialog(
    initialRecord: ExpenseRecord? = null,
    onDismiss: () -> Unit,
    onConfirm: (record: ExpenseRecord) -> Unit
) {
    var amount by remember { mutableStateOf(initialRecord?.amount?.toString() ?: "") }
    var merchant by remember { mutableStateOf(initialRecord?.merchant ?: "") }
    var category by remember { mutableStateOf(initialRecord?.category ?: "餐饮") }
    var note by remember { mutableStateOf(initialRecord?.note ?: "") }

    // 【时间状态】默认为当前时间，如果是编辑模式则回显记录时间
    var selectedTimestamp by remember {
        mutableLongStateOf(initialRecord?.transactionTime ?: System.currentTimeMillis())
    }

    // 控制选择器的显示
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val categories = listOf("餐饮", "交通", "购物", "娱乐", "居住", "医疗", "教育", "工作", "其他")
    var categoryExpanded by remember { mutableStateOf(false) }

    // === 1. 日期选择器 ===
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedTimestamp
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { dateMillis ->
                        // 更新年月日，保留原来的时分秒
                        val oldCal = Calendar.getInstance().apply { timeInMillis = selectedTimestamp }
                        val newCal = Calendar.getInstance().apply { timeInMillis = dateMillis }

                        // 将原来选中的时分秒设置回去
                        newCal.set(Calendar.HOUR_OF_DAY, oldCal.get(Calendar.HOUR_OF_DAY))
                        newCal.set(Calendar.MINUTE, oldCal.get(Calendar.MINUTE))

                        selectedTimestamp = newCal.timeInMillis
                    }
                    showDatePicker = false
                    showTimePicker = true // 日期选完后，自动弹出时间选择器
                }) { Text("下一步") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("取消") } }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // === 2. 时间选择器 (精确到分) ===
    if (showTimePicker) {
        val cal = Calendar.getInstance().apply { timeInMillis = selectedTimestamp }
        val timePickerState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = true
        )

        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val newCal = Calendar.getInstance().apply { timeInMillis = selectedTimestamp }
                    newCal.set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                    newCal.set(Calendar.MINUTE, timePickerState.minute)
                    selectedTimestamp = newCal.timeInMillis
                    showTimePicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("取消") } },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text("选择时间", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 16.dp))
                    TimePicker(state = timePickerState)
                }
            }
        )
    }

    // === 主编辑弹窗 ===
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialRecord == null) "记一笔" else "编辑记录") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 金额输入
                OutlinedTextField(
                    value = amount,
                    onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d*$"))) amount = it },
                    label = { Text("金额") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                // 商家输入
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("商家/用途") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                // 分类选择
                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = it }
                ) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("分类") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false }
                    ) {
                        categories.forEach { item ->
                            DropdownMenuItem(text = { Text(item) }, onClick = { category = item; categoryExpanded = false })
                        }
                    }
                }

                // 【关键修改】时间选择输入框 (只读，点击触发选择流程)
                val timeStr = remember(selectedTimestamp) {
                    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(selectedTimestamp))
                }
                OutlinedTextField(
                    value = timeStr,
                    onValueChange = {},
                    readOnly = true, // 禁止键盘输入
                    label = { Text("时间") },
                    trailingIcon = { Icon(Icons.Rounded.Event, "选择时间") },
                    modifier = Modifier.fillMaxWidth(),
                    // 处理点击事件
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

                // 备注输入
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注 (可选)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amountVal = amount.toDoubleOrNull() ?: 0.0
                    if (amountVal > 0 && merchant.isNotBlank()) {
                        // 构建记录对象，使用选中的 selectedTimestamp
                        val newRecord = initialRecord?.copy(
                            amount = amountVal,
                            merchant = merchant,
                            category = category,
                            note = note,
                            transactionTime = selectedTimestamp
                        ) ?: ExpenseRecord(
                            amount = amountVal,
                            merchant = merchant,
                            category = category,
                            note = note,
                            transactionTime = selectedTimestamp
                        )
                        onConfirm(newRecord)
                    }
                },
                enabled = amount.isNotBlank() && merchant.isNotBlank()
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}