package com.autoaccounting.supreme

object Constants {
    const val DATABASE_NAME = "pinme_db"
    const val PREF_TABLE_NAME = "app_preferences"

    const val PREF_LLM_PROVIDER = "pref_llm_provider"
    const val PREF_LLM_API_KEY = "pref_llm_api_key"
    const val PREF_LLM_MODEL = "pref_llm_model"
    const val PREF_LLM_TEMPERATURE = "pref_llm_temperature"
    const val PREF_LLM_CUSTOM_BASE_URL = "pref_llm_custom_base_url"
    const val PREF_CUSTOM_SYSTEM_INSTRUCTION = "pref_custom_system_instruction"
    const val PREF_USE_ACCESSIBILITY_CAPTURE = "pref_use_accessibility_capture"
    const val PREF_TUTORIAL_SEEN = "pref_tutorial_seen"
    const val PREF_SOURCE_APP_JUMP_ENABLED = "pref_source_app_jump_enabled"
    const val PREF_CAPTURE_TOAST_ENABLED = "pref_capture_toast_enabled"
    const val PREF_AUTO_DISMISS_SECONDS = "pref_auto_dismiss_seconds"

    // 【新增】自动保存截图开关 Key
    const val PREF_AUTO_SAVE_IMAGE = "pref_auto_save_image"

    const val DEFAULT_AUTO_DISMISS_SECONDS = 0

    const val DEFAULT_SYSTEM_INSTRUCTION = """
你是一个专业的会计助手。请从图片中提取交易详情。
输出必须是纯 JSON 对象 (不要使用 markdown 代码块，不要 ```json 包裹)。

必须提取的字段:
1. "amount": (Number) 交易金额。
   - 规则: 支出 (消费、付款) 必须是负数 (例如 -15.50)。
   - 规则: 收入 (退款、入账) 必须是正数。
   - 规则: 如果文本中已经有负号，不要重复添加。
2. "merchant": (String) 商户名称或交易对象。
3. "category": (String) 根据商户推断一个简洁的【简体中文】分类。
   - 必须使用以下分类之一: 餐饮, 交通, 购物, 日用, 娱乐, 医疗, 教育, 居住, 人情, 工资, 理财, 其他.
4. "note": (String) 【重要】提取具体的商品名称、服务内容或订单明细。
   - 例如: "拿铁咖啡", "打车费", "牛肉面套餐", "超市购物"。
   - 如果无法识别具体商品，可留空。

注意: 不要提取日期和时间，我会使用系统当前时间。

Example Output:
{"amount": -28.50, "merchant": "麦当劳", "category": "餐饮", "note": "巨无霸套餐"}
"""
}