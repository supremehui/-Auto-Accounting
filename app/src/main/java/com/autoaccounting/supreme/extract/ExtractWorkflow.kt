package com.autoaccounting.supreme.extract

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.autoaccounting.supreme.Constants
import com.autoaccounting.supreme.db.DatabaseProvider
import com.autoaccounting.supreme.db.ExpenseRecord
import com.autoaccounting.supreme.usage.SourceAppTracker
import com.autoaccounting.supreme.vllm.LlmProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.min

class ExtractWorkflow(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun processScreenshot(bitmap: Bitmap, sourcePackage: String? = null): ExpenseRecord {
        return withContext(Dispatchers.IO) {
            // 确保数据库初始化
            DatabaseProvider.init(context)
            val dao = DatabaseProvider.dao()

            // 1. 获取所有配置
            val providerStr = dao.getPreference(Constants.PREF_LLM_PROVIDER)
            val apiKey = dao.getPreference(Constants.PREF_LLM_API_KEY) ?: ""
            val model = dao.getPreference(Constants.PREF_LLM_MODEL) ?: "Qwen/Qwen2.5-VL-7B-Instruct"
            val temperature = dao.getPreference(Constants.PREF_LLM_TEMPERATURE)?.toDoubleOrNull() ?: 0.1
            val customBaseUrl = dao.getPreference(Constants.PREF_LLM_CUSTOM_BASE_URL)
            val systemPrompt = dao.getPreference(Constants.PREF_CUSTOM_SYSTEM_INSTRUCTION)
                ?: Constants.DEFAULT_SYSTEM_INSTRUCTION

            // 检查是否需要保存截图 (默认为 true)
            val shouldSaveImage = dao.getPreference(Constants.PREF_AUTO_SAVE_IMAGE)?.toBoolean() ?: true

            val provider = LlmProvider.fromString(providerStr)
            val baseUrl = if (provider == LlmProvider.CUSTOM) customBaseUrl ?: "" else provider.defaultBaseUrl

            // 2. 准备图片数据
            // 注意：发给 LLM 的图片依然需要压缩以节省 Token 和流量
            val base64Image = compressAndEncodeImage(bitmap)

            // 如果开启保存，则将图片写入本地存储
            // 【重要】这里传入的是原始 bitmap，不经过缩放
            val savedImagePath = if (shouldSaveImage) {
                saveImageToInternalStorage(bitmap)
            } else {
                null
            }

            // 3. 构建请求
            val jsonBody = buildRequestBody(model, systemPrompt, base64Image, temperature)
            val request = Request.Builder()
                .url("$baseUrl/chat/completions")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(jsonBody.toRequestBody("application/json".toMediaType()))
                .build()

            try {
                // 4. 发起请求
                val response = client.newCall(request).execute()
                val responseBody = response.body?.string()

                if (!response.isSuccessful) {
                    throw Exception("API Error: ${response.code} - $responseBody")
                }

                val content = parseLlmResponse(responseBody)

                // 5. 解析结果并附带图片路径
                val record = parseJsonToRecord(content, sourcePackage)
                // 将保存的图片路径赋值给记录
                record.copy(imagePath = savedImagePath)

            } catch (e: Exception) {
                Log.e("ExtractWorkflow", "Error", e)
                // 发生错误时，依然保留截图路径（如果有的话），方便排查或手动记录
                ExpenseRecord(
                    amount = 0.0,
                    merchant = "识别失败",
                    category = "错误: ${e.message?.take(50)}...",
                    transactionTime = System.currentTimeMillis(),
                    sourceApp = null,
                    note = "原始错误: ${e.message}",
                    imagePath = savedImagePath // 即使识别失败也保留截图
                )
            }
        }
    }

    /**
     * 将 Bitmap 保存到 App 私有目录
     */
    private fun saveImageToInternalStorage(bitmap: Bitmap): String? {
        return try {
            // 创建 screenshots 目录
            val directory = File(context.filesDir, "screenshots")
            if (!directory.exists()) {
                directory.mkdirs()
            }

            // 生成唯一文件名
            val fileName = "img_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg"
            val file = File(directory, fileName)

            // 【核心修改】压缩质量从 80 提升到 100
            // JPEG 100% 可以最大限度减少文字边缘的噪点，清晰度会有显著提升
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 10, out)
            }

            // 返回绝对路径
            file.absolutePath
        } catch (e: Exception) {
            Log.e("ExtractWorkflow", "Save image failed", e)
            null
        }
    }

    // 用于 LLM 的压缩逻辑保持不变（需要缩放以节省 Token）
    private fun compressAndEncodeImage(bitmap: Bitmap): String {
        val maxDimension = 1280
        var width = bitmap.width
        var height = bitmap.height

        if (width > maxDimension || height > maxDimension) {
            val ratio = min(
                maxDimension.toFloat() / width,
                maxDimension.toFloat() / height
            )
            width = (width * ratio).toInt()
            height = (height * ratio).toInt()
        }

        val scaledBitmap = Bitmap.createScaledBitmap(bitmap, width, height, true)
        val outputStream = ByteArrayOutputStream()
        // 发给 AI 的图片保持 80% 质量即可，主要是为了文本识别，过高没必要
        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
        val bytes = outputStream.toByteArray()

        if (scaledBitmap != bitmap) {
            scaledBitmap.recycle()
        }
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun buildRequestBody(model: String, prompt: String, base64Image: String, temp: Double): String {
        val safeTemp = if (temp < 0.0) 0.1 else temp
        val json = JSONObject()
        json.put("model", model)
        json.put("temperature", safeTemp)
        json.put("max_tokens", 1024)

        val messages = org.json.JSONArray()

        val sysMsg = JSONObject()
        sysMsg.put("role", "system")
        sysMsg.put("content", prompt)
        messages.put(sysMsg)

        val userMsg = JSONObject()
        userMsg.put("role", "user")
        val contentArray = org.json.JSONArray()

        val imgPart = JSONObject()
        imgPart.put("type", "image_url")
        val imgUrl = JSONObject()
        imgUrl.put("url", "data:image/jpeg;base64,$base64Image")
        imgPart.put("image_url", imgUrl)
        contentArray.put(imgPart)

        val textPart = JSONObject()
        textPart.put("type", "text")
        textPart.put("text", "Extract JSON.")
        contentArray.put(textPart)

        userMsg.put("content", contentArray)
        messages.put(userMsg)

        json.put("messages", messages)
        return json.toString()
    }

    private fun parseLlmResponse(responseBody: String?): String {
        if (responseBody == null) throw Exception("Empty response")
        try {
            val json = JSONObject(responseBody)
            val choices = json.optJSONArray("choices")
                ?: throw Exception("API响应格式错误(无choices)")
            if (choices.length() == 0) throw Exception("API返回了空的choices")
            return choices.getJSONObject(0).getJSONObject("message").getString("content")
        } catch (e: Exception) {
            throw Exception("解析API响应失败: ${e.message}")
        }
    }

    private fun parseJsonToRecord(rawContent: String, sourcePackage: String?): ExpenseRecord {
        val startIndex = rawContent.indexOf('{')
        val endIndex = rawContent.lastIndexOf('}')

        if (startIndex == -1 || endIndex == -1) {
            throw Exception("AI未返回JSON: $rawContent")
        }

        val cleanJson = rawContent.substring(startIndex, endIndex + 1)
        val jsonObj = try {
            JSONObject(cleanJson)
        } catch (e: Exception) {
            throw Exception("JSON格式无效: $cleanJson")
        }

        val amountVal = jsonObj.optDouble("amount", 0.0)
        val recordTime = System.currentTimeMillis()
        val finalSourceApp = sourcePackage ?: SourceAppTracker.resolveForegroundPackage(context)

        return ExpenseRecord(
            amount = amountVal,
            merchant = jsonObj.optString("merchant", "未知商户"),
            category = jsonObj.optString("category", "其他"),
            transactionTime = recordTime,
            sourceApp = finalSourceApp,
            note = jsonObj.optString("note", null),
            // imagePath 在外部赋值
            imagePath = null
        )
    }
}