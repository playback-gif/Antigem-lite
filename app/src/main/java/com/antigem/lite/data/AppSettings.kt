package com.antigem.lite.data

import android.content.Context

enum class ProviderMode(val id: String, val label: String) {
    GEMINI("gemini", "Gemini Native API"),
    OPENAI_COMPAT("openai", "OpenAI Compatible")
}

data class AgentSettings(
    val providerMode: ProviderMode = ProviderMode.GEMINI,
    val apiKey: String = "",
    val baseUrl: String = "https://generativelanguage.googleapis.com",
    val modelName: String = "gemini-2.5-flash",
    val approvalGuard: Boolean = true,
    val maxSteps: Int = 10,
    val useTermuxBridge: Boolean = false,
    val desktopUserAgent: Boolean = false,
    val githubRepo: String = ""
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("antigem_lite_settings", Context.MODE_PRIVATE)

    fun load(): AgentSettings {
        val modeId = prefs.getString("provider_mode", ProviderMode.GEMINI.id) ?: ProviderMode.GEMINI.id
        val mode = ProviderMode.entries.firstOrNull { it.id == modeId } ?: ProviderMode.GEMINI
        return AgentSettings(
            providerMode = mode,
            apiKey = prefs.getString("api_key", "") ?: "",
            baseUrl = prefs.getString("base_url", "https://generativelanguage.googleapis.com")
                ?: "https://generativelanguage.googleapis.com",
            modelName = prefs.getString("model_name", "gemini-2.5-flash") ?: "gemini-2.5-flash",
            approvalGuard = prefs.getBoolean("approval_guard", true),
            maxSteps = prefs.getInt("max_steps", 10).coerceIn(3, 25),
            useTermuxBridge = prefs.getBoolean("use_termux_bridge", false),
            desktopUserAgent = prefs.getBoolean("desktop_ua", false),
            githubRepo = prefs.getString("github_repo", "") ?: ""
        )
    }

    fun save(settings: AgentSettings) {
        prefs.edit()
            .putString("provider_mode", settings.providerMode.id)
            .putString("api_key", settings.apiKey.trim())
            .putString("base_url", settings.baseUrl.trim())
            .putString("model_name", settings.modelName.trim())
            .putBoolean("approval_guard", settings.approvalGuard)
            .putInt("max_steps", settings.maxSteps.coerceIn(3, 25))
            .putBoolean("use_termux_bridge", settings.useTermuxBridge)
            .putBoolean("desktop_ua", settings.desktopUserAgent)
            .putString("github_repo", settings.githubRepo.trim())
            .apply()
    }
}
