package com.autoaccounting.supreme.vllm

// 【修复1】修正导入路径
import com.autoaccounting.supreme.db.DatabaseProvider
import android.content.Context
import com.autoaccounting.supreme.Constants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LlmConfig(
    val provider: LlmProvider,
    val apiKey: String,
    val model: String,
    val temperature: Double,
    val baseUrl: String
)

object LlmPreferences {
    suspend fun getConfig(context: Context): LlmConfig = withContext(Dispatchers.IO) {
        // 【修复2】直接调用 init，去掉错误的 ::isInitialized 检查
        DatabaseProvider.init(context)

        val dao = DatabaseProvider.dao()

        val providerStr = dao.getPreference(Constants.PREF_LLM_PROVIDER)
        val provider = LlmProvider.fromString(providerStr)

        val apiKey = dao.getPreference(Constants.PREF_LLM_API_KEY) ?: ""
        val model = dao.getPreference(Constants.PREF_LLM_MODEL) ?: "Qwen/Qwen2.5-VL-72B-Instruct"
        val tempStr = dao.getPreference(Constants.PREF_LLM_TEMPERATURE) ?: "0.1"
        val customUrl = dao.getPreference(Constants.PREF_LLM_CUSTOM_BASE_URL) ?: ""

        val baseUrl = if (provider == LlmProvider.CUSTOM) customUrl else provider.defaultBaseUrl

        LlmConfig(
            provider = provider,
            apiKey = apiKey,
            model = model,
            temperature = tempStr.toDoubleOrNull() ?: 0.1,
            baseUrl = baseUrl
        )
    }
}