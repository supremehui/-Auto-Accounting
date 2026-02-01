package com.autoaccounting.supreme.extract

import org.json.JSONObject

data class ExpenseParsed(
    val amount: Double,
    val merchant: String,
    val category: String,
    val year: Int?,
    val month: Int?,
    val day: Int?,
    val timeStr: String?, // HH:mm
    val note: String
)

object ExtractParsing {

    fun parseModelOutput(jsonString: String): ExpenseParsed {
        try {
            // 尝试提取 JSON 部分 (防止模型输出多余的 Markdown 标记)
            val cleanJson = extractJsonBlock(jsonString) ?: jsonString
            val json = JSONObject(cleanJson)

            return ExpenseParsed(
                amount = json.optDouble("amount", 0.0),
                merchant = json.optString("merchant", "未知商家"),
                category = json.optString("category", "其他"),
                year = json.optInt("year").takeIf { it > 0 },
                month = json.optInt("month").takeIf { it > 0 },
                day = json.optInt("day").takeIf { it > 0 },
                timeStr = json.optString("time", ""),
                note = json.optString("note", "")
            )
        } catch (e: Exception) {
            e.printStackTrace()
            // 解析失败时的降级处理
            return ExpenseParsed(0.0, "解析失败", "未分类", null, null, null, null, jsonString.take(50))
        }
    }

    private fun extractJsonBlock(text: String): String? {
        val start = text.indexOf("{")
        val end = text.lastIndexOf("}")
        if (start != -1 && end != -1 && end > start) {
            return text.substring(start, end + 1)
        }
        return null
    }
}