package com.infinity.daymark.data

import android.content.Context

/** AI 摘要的两种用法：手动复制提示词，或直接调 API。 */
enum class AiMode {
    Manual,
    Api
}

/** 主题：跟随系统 / 亮色 / 暗色。 */
enum class ThemeMode {
    System,
    Light,
    Dark
}

enum class AiProtocol {
    OpenAi,
    Anthropic
}

enum class AiProvider(
    val label: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val protocol: AiProtocol
) {
    DeepSeek("DeepSeek", "https://api.deepseek.com", "deepseek-chat", AiProtocol.OpenAi),
    OpenAI("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini", AiProtocol.OpenAi),
    Claude("Claude", "https://api.anthropic.com", "claude-3-5-sonnet-20241022", AiProtocol.Anthropic),
    Custom("自定义（OpenAI 兼容）", "", "", AiProtocol.OpenAi);

    companion object {
        fun fromName(name: String?): AiProvider =
            entries.firstOrNull { it.name == name } ?: DeepSeek
    }
}

data class AiSettings(
    val mode: AiMode = AiMode.Manual,
    val provider: AiProvider = AiProvider.DeepSeek,
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
    val promptTemplate: String = "",
    val markdownTemplate: String = ""
) {
    val effectiveBaseUrl: String
        get() = baseUrl.ifBlank { provider.defaultBaseUrl }.trimEnd('/')

    val effectiveModel: String
        get() = model.ifBlank { provider.defaultModel }
}

class SettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("daymark.settings", Context.MODE_PRIVATE)

    fun load(): AiSettings = AiSettings(
        mode = runCatching {
            AiMode.valueOf(prefs.getString("mode", AiMode.Manual.name)!!)
        }.getOrDefault(AiMode.Manual),
        provider = AiProvider.fromName(prefs.getString("provider", null)),
        baseUrl = prefs.getString("baseUrl", "").orEmpty(),
        apiKey = prefs.getString("apiKey", "").orEmpty(),
        model = prefs.getString("model", "").orEmpty(),
        promptTemplate = prefs.getString("promptTemplate", "").orEmpty(),
        markdownTemplate = prefs.getString("markdownTemplate", "").orEmpty()
    )

    fun loadTheme(): ThemeMode = runCatching {
        ThemeMode.valueOf(prefs.getString("theme", ThemeMode.System.name)!!)
    }.getOrDefault(ThemeMode.System)

    fun saveTheme(mode: ThemeMode) {
        prefs.edit().putString("theme", mode.name).apply()
    }

    /** 监听设置变化（包括主题），返回取消函数。 */
    fun observe(onChange: () -> Unit): () -> Unit {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            onChange()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun save(settings: AiSettings) {
        prefs.edit()
            .putString("mode", settings.mode.name)
            .putString("provider", settings.provider.name)
            .putString("baseUrl", settings.baseUrl)
            .putString("apiKey", settings.apiKey)
            .putString("model", settings.model)
            .putString("promptTemplate", settings.promptTemplate)
            .putString("markdownTemplate", settings.markdownTemplate)
            .apply()
    }
}
