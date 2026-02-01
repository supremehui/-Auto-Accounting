package com.autoaccounting.supreme.ui.layouts

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
// 【新增】引入我们在 ManualAddDialog 中定义的图片查看器
import com.autoaccounting.supreme.ui.components.FullScreenImageDialog
import com.autoaccounting.supreme.ui.components.ManualAddDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtractHome() {
    val dao = DatabaseProvider.dao()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    var monthlyTotal by remember { mutableDoubleStateOf(0.0) }
    var todayTotal by remember { mutableDoubleStateOf(0.0) }
    var todayCount by remember { mutableIntStateOf(0) }

    var recentRecords by remember { mutableStateOf<List<ExpenseRecord>>(emptyList()) }
    var showEditDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<ExpenseRecord?>(null) }

    // 【新增】控制全屏查看图片的状态
    var viewingImagePath by remember { mutableStateOf<String?>(null) }

    fun loadData() {
        scope.launch(Dispatchers.IO) {
            val now = Calendar.getInstance()

            val startOfMonth = now.clone() as Calendar
            startOfMonth.set(Calendar.DAY_OF_MONTH, 1)
            startOfMonth.set(Calendar.HOUR_OF_DAY, 0); startOfMonth.set(Calendar.MINUTE, 0); startOfMonth.set(Calendar.SECOND, 0); startOfMonth.set(Calendar.MILLISECOND, 0)
            val monthRecords = dao.getRecordsSince(startOfMonth.timeInMillis)
            monthlyTotal = monthRecords.filter { it.amount < 0 }.sumOf { it.amount }

            val startOfDay = now.clone() as Calendar
            startOfDay.set(Calendar.HOUR_OF_DAY, 0); startOfDay.set(Calendar.MINUTE, 0); startOfDay.set(Calendar.SECOND, 0); startOfDay.set(Calendar.MILLISECOND, 0)
            val todayRecords = dao.getRecordsSince(startOfDay.timeInMillis)
            todayTotal = todayRecords.filter { it.amount < 0 }.sumOf { it.amount }
            todayCount = todayRecords.size

            recentRecords = dao.getAllExpenses().take(100)
        }
    }
    LaunchedEffect(Unit) { loadData() }

    val groupedRecords = remember(recentRecords) {
        recentRecords.groupBy { record ->
            val cal = Calendar.getInstance()
            cal.timeInMillis = record.transactionTime
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }.toSortedMap(compareByDescending { it })
    }

    val animatedTotal by animateFloatAsState(
        targetValue = monthlyTotal.toFloat(),
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "AmountAnimation"
    )

    val cardColor = if (isSystemInDarkTheme()) Color(0xFF1E1E1E) else Color.White

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.statusBars,
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Auto Accounting", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingRecord = null
                    showEditDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(20.dp),
                elevation = FloatingActionButtonDefaults.elevation(4.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "记一笔")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = cardColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(24.dp)) {
                        Text("本月支出", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "¥ ${String.format("%.2f", animatedTotal)}",
                            style = MaterialTheme.typography.displayMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (todayCount > 0) {
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Today, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "今日已记 $todayCount 笔，支出 ¥${String.format("%.2f", abs(todayTotal))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "近期明细",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)
                )
            }

            items(groupedRecords.keys.toList()) { dateMillis ->
                val dayRecords = groupedRecords[dateMillis] ?: emptyList()
                DailyTransactionCard(
                    dateMillis = dateMillis,
                    records = dayRecords,
                    cardColor = cardColor,
                    onItemClick = { record ->
                        editingRecord = record
                        showEditDialog = true
                    },
                    // 【新增】处理图片点击事件
                    onImageClick = { path ->
                        viewingImagePath = path
                    }
                )
            }
        }
    }

    // 【新增】全屏看图弹窗
    if (viewingImagePath != null) {
        FullScreenImageDialog(
            imagePath = viewingImagePath!!,
            onDismiss = { viewingImagePath = null }
        )
    }

    if (showEditDialog) {
        ManualAddDialog(
            initialRecord = editingRecord,
            onDismiss = { showEditDialog = false },
            onConfirm = { record ->
                scope.launch(Dispatchers.IO) {
                    if (record.id == 0L) dao.insertExpense(record) else dao.updateExpense(record)
                    loadData()
                }
                showEditDialog = false
            },
            onDelete = {
                if (editingRecord != null) {
                    scope.launch(Dispatchers.IO) { dao.deleteExpense(editingRecord!!); loadData() }
                }
                showEditDialog = false
            }
        )
    }
}

@Composable
fun DailyTransactionCard(
    dateMillis: Long,
    records: List<ExpenseRecord>,
    cardColor: Color,
    onItemClick: (ExpenseRecord) -> Unit,
    // 【新增】参数
    onImageClick: (String) -> Unit
) {
    val dailyExpense = records.filter { it.amount < 0 }.sumOf { it.amount }
    val dailyIncome = records.filter { it.amount > 0 }.sumOf { it.amount }

    val dateStr = remember(dateMillis) {
        val sdf = SimpleDateFormat("MM月dd日 · EEE", Locale.getDefault())
        sdf.format(Date(dateMillis))
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )

                if (dailyExpense != 0.0) {
                    Text(
                        text = "支出 ¥${String.format("%.2f", abs(dailyExpense))}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (dailyIncome > 0) {
                    Text(
                        text = "收入 ¥${String.format("%.2f", dailyIncome)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f), thickness = 0.5.dp)

            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                records.forEachIndexed { index, record ->
                    CompactTransactionItem(
                        record = record,
                        onClick = { onItemClick(record) },
                        // 【新增】传递图片点击
                        onImageClick = {
                            if (record.imagePath != null) onImageClick(record.imagePath)
                        }
                    )

                    if (index < records.size - 1) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 56.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                            thickness = 0.5.dp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CompactTransactionItem(
    record: ExpenseRecord,
    onClick: () -> Unit,
    // 【新增】参数
    onImageClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = getHomeCategoryIcon(record.category),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = record.merchant,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // 【核心修改】小图标现在可以点击查看大图
                if (!record.imagePath.isNullOrEmpty()) {
                    Spacer(modifier = Modifier.width(4.dp))
                    // 包裹在一个 Icon Button 或者直接 Box clickable 中
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onImageClick) // 点击图标看图
                            .padding(2.dp) // 增加一点点击热区反馈
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = "查看截图",
                            modifier = Modifier.size(14.dp), // 稍微调大一点点
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            if (!record.note.isNullOrEmpty()) {
                Text(
                    text = record.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val amountColor = if (record.amount > 0) Color(0xFFD32F2F) else MaterialTheme.colorScheme.onSurface
        val displayStr = if (record.amount > 0) "+${String.format("%.2f", record.amount)}" else String.format("%.2f", record.amount)

        Text(
            text = displayStr,
            style = MaterialTheme.typography.bodyLarge,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = amountColor
        )
    }
}

@Composable
fun getHomeCategoryIcon(category: String): ImageVector {
    return when {
        category.contains("餐饮") || category.contains("食") || category.contains("饭") -> Icons.Rounded.Restaurant
        category.contains("交通") || category.contains("车") || category.contains("行") -> Icons.Rounded.DirectionsCar
        category.contains("购物") || category.contains("买") -> Icons.Rounded.ShoppingBag
        category.contains("日用") || category.contains("超市") -> Icons.Rounded.LocalGroceryStore
        category.contains("娱乐") || category.contains("玩") || category.contains("游") -> Icons.Rounded.Movie
        category.contains("医疗") || category.contains("药") || category.contains("医") -> Icons.Rounded.LocalHospital
        category.contains("教育") || category.contains("书") || category.contains("学") -> Icons.Rounded.School
        category.contains("居住") || category.contains("房") || category.contains("电") || category.contains("水") -> Icons.Rounded.Home
        category.contains("人情") || category.contains("礼") || category.contains("红") -> Icons.Rounded.VolunteerActivism
        category.contains("工资") || category.contains("收入") -> Icons.Rounded.AttachMoney
        category.contains("理财") -> Icons.Rounded.TrendingUp
        else -> Icons.Rounded.Category
    }
}