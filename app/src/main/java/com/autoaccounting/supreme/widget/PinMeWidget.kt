package com.autoaccounting.supreme.widget

// 【修复1】修正导入路径
import com.autoaccounting.supreme.db.DatabaseProvider
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.autoaccounting.supreme.MainActivity
import com.autoaccounting.supreme.R
import com.autoaccounting.supreme.capture.CaptureActivity
import com.autoaccounting.supreme.db.ExpenseRecord
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.util.*

class PinMeWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        fun updateWidgetContent(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, PinMeWidget::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)

            // 通知 ListView 数据已变更
            appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.widget_list_view)

            // 更新基础布局（总金额等）
            for (appWidgetId in appWidgetIds) {
                updateAppWidget(context, appWidgetManager, appWidgetId)
            }
        }

        internal fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            // 【修复2】直接调用 init，去掉错误的 ::isInitialized
            DatabaseProvider.init(context)

            val views = RemoteViews(context.packageName, R.layout.widget_layout)

            // 1. 设置点击“记一笔”按钮的 Intent (跳转 CaptureActivity)
            val captureIntent = Intent(context, CaptureActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            val capturePendingIntent = PendingIntent.getActivity(
                context, 0, captureIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_add, capturePendingIntent)

            // 2. 设置点击标题跳转主页
            val mainIntent = Intent(context, MainActivity::class.java)
            val mainPendingIntent = PendingIntent.getActivity(
                context, 1, mainIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_title_bar, mainPendingIntent)

            // 3. 绑定 ListView 服务
            val intent = Intent(context, WidgetRemoteViewsService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.widget_list_view, intent)
            views.setEmptyView(R.id.widget_list_view, R.id.widget_empty_view)

            // 4. 更新本月支出总额 (同步获取)
            runBlocking {
                val dao = DatabaseProvider.dao()
                val now = Calendar.getInstance()
                now.set(Calendar.DAY_OF_MONTH, 1)
                now.set(Calendar.HOUR_OF_DAY, 0)
                now.set(Calendar.MINUTE, 0)
                now.set(Calendar.SECOND, 0)

                val records = dao.getRecordsSince(now.timeInMillis)
                // 只统计支出(负数)
                val total = records.filter { it.amount < 0 }.sumOf { it.amount }
                views.setTextViewText(R.id.widget_total_amount, "¥ ${String.format("%.2f", total)}")
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}

class WidgetRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return WidgetRemoteViewsFactory(this.applicationContext)
    }
}

class WidgetRemoteViewsFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {
    private var records: List<ExpenseRecord> = emptyList()

    override fun onCreate() {
        // 【修复3】同样修正这里的 init
        DatabaseProvider.init(context)
    }

    override fun onDataSetChanged() {
        // 【核心修复】在 Worker Thread 中使用 runBlocking 调用 suspend 方法
        // 这里是安全的，因为 onDataSetChanged 运行在 Binder 线程池中
        runBlocking {
            records = DatabaseProvider.dao().getAllExpenses().take(10) // 只显示最近10条
        }
    }

    override fun onDestroy() {}
    override fun getCount(): Int = records.size

    override fun getViewAt(position: Int): RemoteViews {
        if (position >= records.size) return RemoteViews(context.packageName, R.layout.widget_item)

        val record = records[position]
        val views = RemoteViews(context.packageName, R.layout.widget_item)

        views.setTextViewText(R.id.widget_item_merchant, record.merchant)

        // 日期格式化
        val dateStr = SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(record.transactionTime))
        views.setTextViewText(R.id.widget_item_date, dateStr)

        // 金额显示
        val amountStr = String.format("%.2f", record.amount)
        views.setTextViewText(R.id.widget_item_amount, amountStr)

        // 颜色 (红色收入，黑色支出)
        val color = if (record.amount > 0) Color.RED else Color.BLACK
        views.setTextColor(R.id.widget_item_amount, color)

        return views
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = true
}