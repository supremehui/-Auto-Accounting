package com.autoaccounting.supreme.db

import androidx.room.*

@Dao
interface PinMeDao {
    @Insert
    suspend fun insertExpense(expense: ExpenseRecord): Long

    @Update
    suspend fun updateExpense(expense: ExpenseRecord)

    @Delete
    suspend fun deleteExpense(expense: ExpenseRecord)

    // 按时间范围查询
    @Query("SELECT * FROM expenses WHERE transactionTime >= :timestamp ORDER BY transactionTime DESC")
    suspend fun getRecordsSince(timestamp: Long): List<ExpenseRecord>

    // 获取所有记录
    @Query("SELECT * FROM expenses ORDER BY transactionTime DESC")
    suspend fun getAllExpenses(): List<ExpenseRecord>

    // 【修复】新增根据 ID 获取单条记录的方法
    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    suspend fun getExpenseById(id: Long): ExpenseRecord?

    // 偏好设置相关
    @Query("SELECT value FROM app_preferences WHERE `key` = :key LIMIT 1")
    suspend fun getPreference(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setPreference(preference: PreferenceEntity)

    @Query("DELETE FROM app_preferences WHERE `key` = :key")
    suspend fun removePreference(key: String)
}