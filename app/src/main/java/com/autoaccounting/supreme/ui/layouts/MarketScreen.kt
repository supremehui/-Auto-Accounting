package com.autoaccounting.supreme.ui.layouts

import android.app.DatePickerDialog
import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.autoaccounting.supreme.db.DatabaseProvider
import com.autoaccounting.supreme.db.ExpenseRecord
import com.autoaccounting.supreme.ui.components.FullScreenImageDialog
import com.autoaccounting.supreme.ui.components.ManualAddDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketScreen() {
    val dao = DatabaseProvider.dao()
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val context = LocalContext.current

    var allRecords by remember { mutableStateOf<List<ExpenseRecord>>(emptyList()) }
    var displayedRecords by remember { mutableStateOf<List<ExpenseRecord>>(emptyList()) }
    var categoryStats by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var totalExpense by remember { mutableDoubleStateOf(0.0) }

    // 0=日, 1=周, 2=月, 3=年
    var timeFilterMode by remember { mutableIntStateOf(1) }
    var currentDateAnchor by remember { mutableStateOf(Calendar.getInstance()) }

    // 选中图表中的具体条目
    var selectedChartDate by remember { mutableStateOf<Long?>(null) }

    var sortOrder by remember { mutableIntStateOf(0) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var showEditDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<ExpenseRecord?>(null) }

    // 控制弹窗状态
    var showMonthPicker by remember { mutableStateOf(false) }
    var showYearPicker by remember { mutableStateOf(false) }

    // 【新增】查看大图状态
    var viewingImagePath by remember { mutableStateOf<String?>(null) }

    // 点击日期标题的处理逻辑
    val handleDateClick = {
        when (timeFilterMode) {
            1 -> { // 周视图：使用原生日历定位某一天所在的周
                val c = currentDateAnchor
                DatePickerDialog(context, { _, year, month, day ->
                    val newCal = Calendar.getInstance().apply { set(year, month, day) }
                    currentDateAnchor = newCal
                    selectedChartDate = null
                }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
            }
            2 -> showMonthPicker = true // 月视图
            3 -> showYearPicker = true  // 年视图
        }
    }

    fun loadData() { scope.launch(Dispatchers.IO) { allRecords = dao.getAllExpenses() } }
    LaunchedEffect(Unit) { loadData() }

    // 数据筛选核心逻辑
    LaunchedEffect(allRecords, timeFilterMode, sortOrder, selectedCategory, currentDateAnchor.timeInMillis, selectedChartDate) {
        val anchor = currentDateAnchor.clone() as Calendar
        anchor.set(Calendar.HOUR_OF_DAY, 0); anchor.set(Calendar.MINUTE, 0); anchor.set(Calendar.SECOND, 0); anchor.set(Calendar.MILLISECOND, 0)

        val (startTime, endTime) = when (timeFilterMode) {
            1 -> { // 周
                anchor.firstDayOfWeek = Calendar.MONDAY
                anchor.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                val start = anchor.timeInMillis
                val endCal = anchor.clone() as Calendar; endCal.add(Calendar.WEEK_OF_YEAR, 1)
                start to endCal.timeInMillis
            }
            2 -> { // 月
                anchor.set(Calendar.DAY_OF_MONTH, 1)
                val start = anchor.timeInMillis
                val endCal = anchor.clone() as Calendar; endCal.add(Calendar.MONTH, 1)
                start to endCal.timeInMillis
            }
            else -> { // 年 (Case 3)
                anchor.set(Calendar.DAY_OF_YEAR, 1)
                val start = anchor.timeInMillis
                val endCal = anchor.clone() as Calendar; endCal.add(Calendar.YEAR, 1)
                start to endCal.timeInMillis
            }
        }

        // 1. 筛选时间范围内的记录
        val rangeRecords = allRecords.filter { it.transactionTime in startTime until endTime }
        val expensesOnly = rangeRecords.filter { it.amount < 0 }

        // 2. 计算该范围总支出
        totalExpense = expensesOnly.sumOf { it.amount }

        // 3. 计算分类排行
        categoryStats = expensesOnly.groupBy { it.category }
            .mapValues { entry -> entry.value.sumOf { it.amount } }
            .toList().sortedBy { it.second }.toMap()

        // 4. 准备列表展示数据
        var listData = rangeRecords

        if (selectedChartDate != null) {
            val selStart = Calendar.getInstance()
            selStart.timeInMillis = selectedChartDate!!

            if (timeFilterMode == 3) {
                // 年视图下选某月
                selStart.set(Calendar.DAY_OF_MONTH, 1)
                selStart.set(Calendar.HOUR_OF_DAY, 0); selStart.set(Calendar.MINUTE, 0); selStart.set(Calendar.SECOND, 0); selStart.set(Calendar.MILLISECOND, 0)
                val selEnd = selStart.clone() as Calendar; selEnd.add(Calendar.MONTH, 1)
                listData = listData.filter { it.transactionTime in selStart.timeInMillis until selEnd.timeInMillis }
            } else {
                // 周/月视图下选某天
                selStart.set(Calendar.HOUR_OF_DAY, 0); selStart.set(Calendar.MINUTE, 0); selStart.set(Calendar.SECOND, 0); selStart.set(Calendar.MILLISECOND, 0)
                val selEnd = selStart.clone() as Calendar; selEnd.add(Calendar.DAY_OF_YEAR, 1)
                listData = listData.filter { it.transactionTime in selStart.timeInMillis until selEnd.timeInMillis }
            }
        } else if (selectedCategory != null) {
            listData = listData.filter { it.category == selectedCategory }
        }

        // 列表排序
        displayedRecords = if (sortOrder == 0) listData.sortedByDescending { it.transactionTime } else listData.sortedBy { it.amount }
    }

    // 对筛选后的结果进行按天分组，以便复用首页的卡片样式
    val groupedDisplayedRecords = remember(displayedRecords) {
        displayedRecords.groupBy { record ->
            val cal = Calendar.getInstance()
            cal.timeInMillis = record.transactionTime
            cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }.toSortedMap(compareByDescending { it })
    }

    val cardColor = if (isSystemInDarkTheme()) Color(0xFF1E1E1E) else Color.White

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.statusBars,
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("统计", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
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
            contentPadding = PaddingValues(top = 8.dp, bottom = 80.dp)
        ) {
            // 1. 顶部筛选栏
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(cardColor)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    FilterTab("周", timeFilterMode == 1) { timeFilterMode = 1; selectedCategory = null; selectedChartDate = null }
                    FilterTab("月", timeFilterMode == 2) { timeFilterMode = 2; selectedCategory = null; selectedChartDate = null }
                    FilterTab("年", timeFilterMode == 3) { timeFilterMode = 3; selectedCategory = null; selectedChartDate = null }
                }
            }

            // 2. 时间切换器
            item {
                TimeNavigator(
                    mode = timeFilterMode,
                    currentDate = currentDateAnchor,
                    onPrev = {
                        val newCal = currentDateAnchor.clone() as Calendar
                        when(timeFilterMode) {
                            1 -> newCal.add(Calendar.WEEK_OF_YEAR, -1)
                            2 -> newCal.add(Calendar.MONTH, -1)
                            3 -> newCal.add(Calendar.YEAR, -1)
                        }
                        currentDateAnchor = newCal
                        selectedChartDate = null
                    },
                    onNext = {
                        val newCal = currentDateAnchor.clone() as Calendar
                        when(timeFilterMode) {
                            1 -> newCal.add(Calendar.WEEK_OF_YEAR, 1)
                            2 -> newCal.add(Calendar.MONTH, 1)
                            3 -> newCal.add(Calendar.YEAR, 1)
                        }
                        currentDateAnchor = newCal
                        selectedChartDate = null
                    },
                    onDateClick = { handleDateClick() }
                )
            }

            // 3. 总支出卡片
            item {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = cardColor), elevation = CardDefaults.cardElevation(2.dp)) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            when(timeFilterMode) { 1 -> "周概览"; 2 -> "月账单"; else -> "年账单" },
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("¥ ${String.format("%.2f", totalExpense)}", style = MaterialTheme.typography.displayMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = if (totalExpense < 0) Color(0xFFD32F2F) else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            // 4. 图表区域
            item {
                AnimatedContent(targetState = timeFilterMode, label = "ChartAnim") { filter ->
                    Card(modifier = Modifier.fillMaxWidth().height(260.dp), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = cardColor), elevation = CardDefaults.cardElevation(2.dp)) {
                        Box(modifier = Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                            when (filter) {
                                1 -> WeeklyBarChart(allRecords, currentDateAnchor, selectedChartDate) { selectedChartDate = if (selectedChartDate == it) null else it }
                                2 -> MonthlyCalendarView(allRecords, currentDateAnchor, selectedChartDate) { selectedChartDate = if (selectedChartDate == it) null else it }
                                3 -> YearlyBarChart(allRecords, currentDateAnchor, selectedChartDate) { selectedChartDate = if (selectedChartDate == it) null else it }
                                else -> Box {}
                            }
                        }
                    }
                }
            }

            // 5. 分类排行
            item { Text("分类排行", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }

            if (categoryStats.isEmpty()) { item { Text("该时段暂无数据", color = Color.Gray) } } else {
                items(
                    items = categoryStats.toList(),
                    key = { it.first }
                ) { (category, amount) ->
                    CategoryStatItem(category = category, amount = amount, total = totalExpense, isSelected = category == selectedCategory, cardColor = cardColor, onClick = { selectedCategory = if (selectedCategory == category) null else category; selectedChartDate = null })
                }
            }

            // 6. 列表标题
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    val title = when {
                        selectedChartDate != null -> {
                            if (timeFilterMode == 3) {
                                "${SimpleDateFormat("yyyy年MM月", Locale.getDefault()).format(Date(selectedChartDate!!))} 明细"
                            } else {
                                "${SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(selectedChartDate!!))} 明细"
                            }
                        }
                        selectedCategory != null -> "$selectedCategory 明细"
                        else -> "近期记录"
                    }
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { sortOrder = if (sortOrder == 0) 1 else 0 }) { Icon(Icons.Rounded.Sort, null, modifier = Modifier.size(16.dp)); Spacer(modifier = Modifier.width(4.dp)); Text(if (sortOrder == 0) "按时间" else "按金额") }
                }
            }

            // 7. 账单列表 (使用新的 DailyTransactionCard)
            if (displayedRecords.isEmpty()) {
                item { Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { Text("没有相关记录", color = Color.Gray) } }
            } else {
                items(groupedDisplayedRecords.keys.toList()) { dateMillis ->
                    val dayRecords = groupedDisplayedRecords[dateMillis] ?: emptyList()
                    DailyTransactionCard(
                        dateMillis = dateMillis,
                        records = dayRecords,
                        cardColor = cardColor,
                        onItemClick = { record ->
                            editingRecord = record
                            showEditDialog = true
                        },
                        // 【核心修复】这里传入图片点击回调
                        onImageClick = { path ->
                            viewingImagePath = path
                        }
                    )
                }
            }
        }
    }

    // --- 弹窗挂载 ---

    // 【新增】全屏看图弹窗
    if (viewingImagePath != null) {
        FullScreenImageDialog(
            imagePath = viewingImagePath!!,
            onDismiss = { viewingImagePath = null }
        )
    }

    // 自定义月选择器
    if (showMonthPicker) {
        MonthPickerDialog(
            initialDate = currentDateAnchor,
            onDismiss = { showMonthPicker = false },
            onConfirm = {
                currentDateAnchor = it
                selectedChartDate = null
                showMonthPicker = false
            }
        )
    }

    // 自定义年选择器
    if (showYearPicker) {
        YearPickerDialog(
            initialDate = currentDateAnchor,
            onDismiss = { showYearPicker = false },
            onConfirm = {
                currentDateAnchor = it
                selectedChartDate = null
                showYearPicker = false
            }
        )
    }

    if (showEditDialog && editingRecord != null) {
        ManualAddDialog(initialRecord = editingRecord, onDismiss = { showEditDialog = false }, onConfirm = { updatedRecord -> scope.launch(Dispatchers.IO) { dao.updateExpense(updatedRecord); loadData() }; showEditDialog = false }, onDelete = { scope.launch(Dispatchers.IO) { dao.deleteExpense(editingRecord!!); loadData() }; showEditDialog = false })
    }
}

// ---------------- 辅助组件 ----------------

@Composable
fun TimeNavigator(mode: Int, currentDate: Calendar, onPrev: () -> Unit, onNext: () -> Unit, onDateClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrev) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null) }
        val dateText = remember(mode, currentDate.timeInMillis) {
            val sdfMonth = SimpleDateFormat("yyyy年MM月", Locale.getDefault())
            val sdfYear = SimpleDateFormat("yyyy年", Locale.getDefault())
            val sdfShort = SimpleDateFormat("MM.dd", Locale.getDefault())
            when(mode) {
                1 -> { val c = currentDate.clone() as Calendar; c.firstDayOfWeek = Calendar.MONDAY; c.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY); val start = sdfShort.format(c.time); c.add(Calendar.DAY_OF_YEAR, 6); val end = sdfShort.format(c.time); "$start ~ $end" }
                2 -> sdfMonth.format(currentDate.time)
                else -> sdfYear.format(currentDate.time)
            }
        }
        Text(text = dateText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onDateClick).padding(8.dp))
        IconButton(onClick = onNext) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) }
    }
}

@Composable
fun FilterTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(24.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun YearlyBarChart(allRecords: List<ExpenseRecord>, anchorDate: Calendar, selectedDate: Long?, onSelectDate: (Long) -> Unit) {
    val yearData = remember(allRecords, anchorDate.timeInMillis) {
        val list = mutableListOf<Pair<Long, Double>>()
        val cal = anchorDate.clone() as Calendar
        cal.set(Calendar.DAY_OF_YEAR, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        for (i in 0 until 12) {
            val startMonth = cal.timeInMillis
            cal.add(Calendar.MONTH, 1)
            val endMonth = cal.timeInMillis
            val amount = allRecords.filter { it.transactionTime in startMonth until endMonth && it.amount < 0 }.sumOf { it.amount }
            list.add(startMonth to amount)
        }
        list
    }
    val maxAmount = yearData.minOfOrNull { it.second } ?: -1.0
    val barColor = MaterialTheme.colorScheme.primary
    val selectedColor = MaterialTheme.colorScheme.tertiary
    Column(Modifier.fillMaxSize()) {
        Text("年度趋势 (点击查看月明细)", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
        Spacer(modifier = Modifier.weight(1f))
        Row(modifier = Modifier.fillMaxWidth().height(200.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
            yearData.forEachIndexed { index, (timestamp, amount) ->
                val isSelected = selectedDate != null && isSameMonth(selectedDate, timestamp)
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).clickable { onSelectDate(timestamp) }.padding(horizontal = 2.dp)) {
                    if (amount < 0) {
                        if (amount <= maxAmount * 0.1) {
                            Text(text = String.format("%.0f", -amount), style = MaterialTheme.typography.labelSmall, fontSize = 8.sp, color = if(isSelected) selectedColor else Color.Gray, maxLines = 1, overflow = TextOverflow.Visible, modifier = Modifier.padding(bottom = 2.dp))
                        }
                    } else { Spacer(modifier = Modifier.height(14.dp)) }
                    val heightRatio = if (maxAmount != 0.0) (amount / maxAmount).toFloat() else 0f
                    val barHeight = 140.dp * heightRatio
                    Box(modifier = Modifier.width(12.dp).height(if (amount < 0) barHeight else 4.dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(if (amount < 0) { if (isSelected) selectedColor else barColor } else { Color.LightGray.copy(alpha = 0.3f) }))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = "${index + 1}", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, fontWeight = if(isSelected) FontWeight.Bold else FontWeight.Normal, color = if(isSelected) selectedColor else Color.Unspecified)
                }
            }
        }
    }
}

fun isSameMonth(t1: Long, t2: Long): Boolean {
    val c1 = Calendar.getInstance().apply { timeInMillis = t1 }; val c2 = Calendar.getInstance().apply { timeInMillis = t2 }
    return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) && c1.get(Calendar.MONTH) == c2.get(Calendar.MONTH)
}

@Composable
fun getCategoryIcon(category: String): ImageVector { return when { category.contains("餐饮") || category.contains("食") || category.contains("饭") -> Icons.Rounded.Restaurant; category.contains("交通") || category.contains("车") || category.contains("行") -> Icons.Rounded.DirectionsCar; category.contains("购物") || category.contains("买") -> Icons.Rounded.ShoppingBag; category.contains("日用") || category.contains("超市") -> Icons.Rounded.LocalGroceryStore; category.contains("娱乐") || category.contains("玩") || category.contains("游") -> Icons.Rounded.Movie; category.contains("医疗") || category.contains("药") || category.contains("医") -> Icons.Rounded.LocalHospital; category.contains("教育") || category.contains("书") || category.contains("学") -> Icons.Rounded.School; category.contains("居住") || category.contains("房") || category.contains("电") || category.contains("水") -> Icons.Rounded.Home; category.contains("人情") || category.contains("礼") || category.contains("红") -> Icons.Rounded.VolunteerActivism; category.contains("工资") || category.contains("收入") -> Icons.Rounded.AttachMoney; category.contains("理财") -> Icons.Rounded.TrendingUp; else -> Icons.Rounded.Category } }
@Composable
fun CategoryStatItem(category: String, amount: Double, total: Double, isSelected: Boolean, cardColor: Color, onClick: () -> Unit) { val percentage = if (total != 0.0) (amount / total).toFloat() else 0f; val backgroundColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else cardColor; Card(colors = CardDefaults.cardColors(containerColor = backgroundColor), shape = RoundedCornerShape(20.dp), elevation = CardDefaults.cardElevation(if(isSelected) 0.dp else 1.dp), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)) { Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Icon(imageVector = getCategoryIcon(category), contentDescription = null, tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary); Spacer(modifier = Modifier.width(12.dp)); Column(modifier = Modifier.weight(1f)) { Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(category, fontWeight = FontWeight.Medium); Text(String.format("%.2f", amount), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }; LinearProgressIndicator(progress = { percentage }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))) }; if (isSelected) { Spacer(modifier = Modifier.width(8.dp)); Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) } } } }
@Composable
fun ExpenseItem(record: ExpenseRecord, cardColor: Color, onClick: () -> Unit) { Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = cardColor), elevation = CardDefaults.cardElevation(0.5.dp), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)) { Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) { Icon(imageVector = getCategoryIcon(record.category), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp)) }; Spacer(modifier = Modifier.width(12.dp)); Column(modifier = Modifier.weight(1f)) { Text(record.merchant, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold); if (!record.note.isNullOrEmpty()) { Text(text = record.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }; Text(SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(record.transactionTime)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline) }; val color = if (record.amount > 0) Color(0xFFD32F2F) else MaterialTheme.colorScheme.onSurface; Text(text = String.format("%.2f", record.amount), style = MaterialTheme.typography.bodyLarge, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = color) } } }
@Composable
fun WeeklyBarChart(allRecords: List<ExpenseRecord>, anchorDate: Calendar, selectedDate: Long?, onSelectDate: (Long) -> Unit) { val calendar = anchorDate.clone() as Calendar; calendar.firstDayOfWeek = Calendar.MONDAY; calendar.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY); calendar.set(Calendar.HOUR_OF_DAY, 0); calendar.set(Calendar.MINUTE, 0); calendar.set(Calendar.SECOND, 0); calendar.set(Calendar.MILLISECOND, 0); val weekData = mutableListOf<Pair<Long, Double>>(); for (i in 0..6) { val dayStart = calendar.timeInMillis; calendar.add(Calendar.DAY_OF_YEAR, 1); val dayEnd = calendar.timeInMillis; val amount = allRecords.filter { it.transactionTime in dayStart until dayEnd && it.amount < 0 }.sumOf { it.amount }; weekData.add(dayStart to amount) }; val maxAmount = weekData.minOfOrNull { it.second } ?: -1.0; val barColor = MaterialTheme.colorScheme.primary; val selectedColor = MaterialTheme.colorScheme.tertiary; Column(Modifier.fillMaxSize()) { Text("本周趋势 (点击查看详情)", style = MaterialTheme.typography.labelSmall, color = Color.Gray); Spacer(modifier = Modifier.weight(1f)); Row(modifier = Modifier.fillMaxWidth().height(200.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) { val days = listOf("一", "二", "三", "四", "五", "六", "日"); weekData.forEachIndexed { index, (timestamp, amount) -> val isSelected = selectedDate != null && isSameDay(selectedDate, timestamp); Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onSelectDate(timestamp) }.padding(horizontal = 4.dp)) { if (amount < 0) { Text(text = String.format("%.0f", -amount), style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = if(isSelected) selectedColor else Color.Gray, modifier = Modifier.padding(bottom = 2.dp)) } else { Spacer(modifier = Modifier.height(14.dp)) }; val heightRatio = if (maxAmount != 0.0) (amount / maxAmount).toFloat() else 0f; val barHeight = 140.dp * heightRatio; Box(modifier = Modifier.width(16.dp).height(if (amount < 0) barHeight else 4.dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(if (amount < 0) { if (isSelected) selectedColor else barColor } else { Color.LightGray.copy(alpha = 0.3f) })); Spacer(modifier = Modifier.height(4.dp)); Text(text = days[index], style = MaterialTheme.typography.labelSmall, fontWeight = if(isSelected) FontWeight.Bold else FontWeight.Normal, color = if(isSelected) selectedColor else Color.Unspecified) } } } } }
@Composable
fun MonthlyCalendarView(allRecords: List<ExpenseRecord>, anchorDate: Calendar, selectedDate: Long?, onSelectDate: (Long) -> Unit) { val calendar = anchorDate.clone() as Calendar; calendar.set(Calendar.DAY_OF_MONTH, 1); val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH); val monthStartOffset = calendar.get(Calendar.DAY_OF_WEEK) - 2; val finalOffset = if (monthStartOffset < 0) 6 else monthStartOffset; val dailyMap = remember(allRecords, anchorDate.timeInMillis) { val map = mutableMapOf<Int, Double>(); val cal = anchorDate.clone() as Calendar; cal.set(Calendar.DAY_OF_MONTH, 1); cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0); val startOfMonth = cal.timeInMillis; cal.add(Calendar.MONTH, 1); val endOfMonth = cal.timeInMillis; allRecords.filter { it.transactionTime in startOfMonth until endOfMonth && it.amount < 0 }.forEach { val c = Calendar.getInstance(); c.timeInMillis = it.transactionTime; map[c.get(Calendar.DAY_OF_MONTH)] = (map[c.get(Calendar.DAY_OF_MONTH)] ?: 0.0) + it.amount }; map }; val maxDailyExpense = dailyMap.values.minOrNull() ?: -1.0; val primaryColor = MaterialTheme.colorScheme.primary; val trackColor = MaterialTheme.colorScheme.surfaceVariant; val selectedColor = MaterialTheme.colorScheme.tertiary; Column(Modifier.fillMaxSize()) { Text("日历详情", style = MaterialTheme.typography.labelSmall, color = Color.Gray); Spacer(modifier = Modifier.height(8.dp)); val rows = (daysInMonth + finalOffset + 6) / 7; Column(verticalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxSize()) { for (row in 0 until rows) { Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { for (col in 0 until 7) { val index = row * 7 + col; val day = index - finalOffset + 1; if (day in 1..daysInMonth) { val amount = dailyMap[day] ?: 0.0; val thisDayCal = anchorDate.clone() as Calendar; thisDayCal.set(Calendar.DAY_OF_MONTH, day); val thisDayTimestamp = thisDayCal.timeInMillis; val isSelected = selectedDate != null && isSameDay(selectedDate, thisDayTimestamp); Box(modifier = Modifier.size(36.dp).clip(CircleShape).background(if(isSelected) selectedColor.copy(alpha=0.1f) else Color.Transparent).clickable { onSelectDate(thisDayTimestamp) }, contentAlignment = Alignment.Center) { if (amount < 0) { val sweepAngle = if (maxDailyExpense != 0.0) (amount / maxDailyExpense * 360f).toFloat() else 0f; Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) { drawCircle(color = trackColor, style = Stroke(width = 3.dp.toPx())); drawArc(color = if(isSelected) selectedColor else primaryColor, startAngle = -90f, sweepAngle = sweepAngle, useCenter = false, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)) } }; Text(text = day.toString(), style = MaterialTheme.typography.bodySmall, fontWeight = if (amount < 0 || isSelected) FontWeight.Bold else FontWeight.Normal, color = if(isSelected) selectedColor else MaterialTheme.colorScheme.onSurface) } } else { Spacer(modifier = Modifier.size(36.dp)) } } } } } } }
fun isSameDay(t1: Long, t2: Long): Boolean { val c1 = Calendar.getInstance().apply { timeInMillis = t1 }; val c2 = Calendar.getInstance().apply { timeInMillis = t2 }; return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) && c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR) }

// --- 自定义选择器组件：放置在文件末尾 ---

@Composable
fun MonthPickerDialog(
    initialDate: Calendar,
    onConfirm: (Calendar) -> Unit,
    onDismiss: () -> Unit
) {
    var displayYear by remember { mutableIntStateOf(initialDate.get(Calendar.YEAR)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { displayYear-- }) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null)
                }
                Text("$displayYear 年", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                IconButton(onClick = { displayYear++ }) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                }
            }
        },
        text = {
            Column {
                val months = (0..11).toList().chunked(3)
                months.forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { monthIndex ->
                            val isSelected = (displayYear == initialDate.get(Calendar.YEAR) && monthIndex == initialDate.get(Calendar.MONTH))
                            TextButton(
                                onClick = {
                                    val newCal = Calendar.getInstance().apply {
                                        set(Calendar.YEAR, displayYear)
                                        set(Calendar.MONTH, monthIndex)
                                        set(Calendar.DAY_OF_MONTH, 1)
                                    }
                                    onConfirm(newCal)
                                }
                            ) {
                                Text("${monthIndex + 1}月",
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
fun YearPickerDialog(
    initialDate: Calendar,
    onConfirm: (Calendar) -> Unit,
    onDismiss: () -> Unit
) {
    val currentYear = initialDate.get(Calendar.YEAR)
    val years = remember { ((currentYear - 5)..(currentYear + 5)).toList() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择年份") },
        text = {
            LazyColumn(modifier = Modifier.height(250.dp).fillMaxWidth()) {
                items(years) { year ->
                    val isSelected = year == currentYear
                    Box(
                        modifier = Modifier.fillMaxWidth().clickable {
                            val newCal = Calendar.getInstance().apply {
                                set(Calendar.YEAR, year)
                                set(Calendar.DAY_OF_YEAR, 1)
                            }
                            onConfirm(newCal)
                        }.padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$year 年",
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}