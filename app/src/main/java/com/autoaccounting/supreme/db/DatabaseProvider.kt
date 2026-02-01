package com.autoaccounting.supreme.db

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// ======================= 1. 实体定义 =======================

@Entity(tableName = "expense_records")
data class ExpenseRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val amount: Double,
    val merchant: String,
    val category: String,
    val transactionTime: Long,
    val note: String? = null,
    val sourceApp: String? = null,
    // 【新增】截图本地路径 (例如: /data/user/0/.../files/screenshots/img_123.jpg)
    val imagePath: String? = null
)

@Entity(tableName = "app_preferences")
data class PreferenceEntity(
    @PrimaryKey val key: String,
    val value: String
)

// ======================= 2. 超级 DAO 定义 =======================

@Dao
interface ExpenseDao {
    // --- 记账相关方法 ---
    @Insert
    suspend fun insertExpense(expense: ExpenseRecord): Long

    @Update
    suspend fun updateExpense(expense: ExpenseRecord)

    @Delete
    suspend fun deleteExpense(expense: ExpenseRecord)

    @Query("SELECT * FROM expense_records ORDER BY transactionTime DESC")
    suspend fun getAllExpenses(): List<ExpenseRecord>

    @Query("SELECT * FROM expense_records WHERE id = :id")
    suspend fun getExpenseById(id: Long): ExpenseRecord?

    @Query("SELECT * FROM expense_records WHERE transactionTime >= :timestamp ORDER BY transactionTime DESC")
    suspend fun getRecordsSince(timestamp: Long): List<ExpenseRecord>

    @Query("SELECT * FROM expense_records WHERE transactionTime BETWEEN :startTime AND :endTime")
    suspend fun getExpensesInTimeRange(startTime: Long, endTime: Long): List<ExpenseRecord>

    // --- 配置相关方法 ---
    @Query("SELECT value FROM app_preferences WHERE `key` = :key")
    suspend fun getPreference(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setPreference(preference: PreferenceEntity)
}

// ======================= 3. 数据库核心 =======================

@Database(
    entities = [ExpenseRecord::class, PreferenceEntity::class],
    version = 3, // 【修改】版本号升级 (从 2 升到 3)
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun expenseDao(): ExpenseDao
}

object DatabaseProvider {
    @Volatile
    private var INSTANCE: AppDatabase? = null

    fun init(context: Context) {
        if (INSTANCE == null) {
            synchronized(this) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                        context.applicationContext,
                        AppDatabase::class.java,
                        com.autoaccounting.supreme.Constants.DATABASE_NAME
                    )
                        .allowMainThreadQueries()
                        .fallbackToDestructiveMigration() // 允许破坏性升级 (清空数据重建)
                        .build()
                }
            }
        }
    }

    fun getDatabase(): AppDatabase {
        return INSTANCE ?: throw IllegalStateException("Database not initialized.")
    }

    fun dao(): ExpenseDao = getDatabase().expenseDao()

    // 兼容旧代码
    fun prefDao(): ExpenseDao = getDatabase().expenseDao()
}