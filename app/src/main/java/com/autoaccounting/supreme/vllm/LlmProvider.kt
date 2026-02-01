package com.autoaccounting.supreme.vllm

enum class LlmProvider(val displayName: String, val defaultBaseUrl: String) {
    SILICON_FLOW("硅基流动 (SiliconFlow)", "https://api.siliconflow.cn/v1"),
    OPENAI("OpenAI", "https://api.openai.com/v1"),
    CUSTOM("自定义 (Custom)", "");

    // 【核心修复】添加 label 属性作为 displayName 的别名，兼容旧代码
    val label: String get() = displayName

    companion object {
        fun fromString(name: String?): LlmProvider {
            return try {
                if (name.isNullOrEmpty()) SILICON_FLOW else valueOf(name)
            } catch (e: IllegalArgumentException) {
                SILICON_FLOW
            }
        }
    }
}