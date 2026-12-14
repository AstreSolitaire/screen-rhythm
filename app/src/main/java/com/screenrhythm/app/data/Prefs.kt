package com.screenrhythm.app.data

import android.content.Context
import java.time.LocalDate

class CategoryOverrides(context: Context) {
    private val prefs = context.getSharedPreferences("category_overrides", Context.MODE_PRIVATE)

    fun all(): Map<String, AppCategory> =
        prefs.all.entries.mapNotNull { (key, value) ->
            if (value is String) key to AppCategory.fromName(value) else null
        }.toMap()

    fun set(packageName: String, category: AppCategory) {
        prefs.edit().putString(packageName, category.name).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val defaultGenres = setOf("ambient", "piano", "acoustic")
        return AppSettings(
            sleepGoalMinutes = prefs.getInt("sleepGoal", 480),
            screenGoalMinutes = prefs.getInt("screenGoal", 300),
            dailyNotification = prefs.getBoolean("dailyNotification", true),
            networkEnabled = prefs.getBoolean("networkEnabled", true),
            mobilePolicy = MobilePolicy.fromName(prefs.getString("mobilePolicy", null)),
            llmBaseUrl = prefs.getString("llmBaseUrl", "https://api.deepseek.com/v1")
                ?: "https://api.deepseek.com/v1",
            llmModel = prefs.getString("llmModel", "deepseek-chat") ?: "deepseek-chat",
            llmApiKey = prefs.getString("llmApiKey", "") ?: "",
            llmEnabled = prefs.getBoolean("llmEnabled", false),
            aiInputPricePerMillion = prefs.getString("aiInputPrice", "2.0")
                ?.toDoubleOrNull() ?: 2.0,
            aiOutputPricePerMillion = prefs.getString("aiOutputPrice", "8.0")
                ?.toDoubleOrNull() ?: 8.0,
            aiCurrency = prefs.getString("aiCurrency", "CNY") ?: "CNY",
            newsFeeds = run {
                val stored = prefs.getString("newsFeeds", null)
                if (stored.isNullOrBlank() || stored.trim() == AppSettings.LEGACY_NEWS_FEEDS.trim()) {
                    AppSettings.DEFAULT_NEWS_FEEDS
                } else {
                    stored
                }
            },
            interests = prefs.getStringSet("interests", emptySet())?.toSet() ?: emptySet(),
            musicGenres = prefs.getStringSet("musicGenres", defaultGenres)?.toSet()
                ?: defaultGenres,
            jamendoClientId = prefs.getString("jamendoClientId", "") ?: ""
        )
    }

    fun save(settings: AppSettings) {
        prefs.edit()
            .putInt("sleepGoal", settings.sleepGoalMinutes)
            .putInt("screenGoal", settings.screenGoalMinutes)
            .putBoolean("dailyNotification", settings.dailyNotification)
            .putBoolean("networkEnabled", settings.networkEnabled)
            .putString("mobilePolicy", settings.mobilePolicy.name)
            .putString("llmBaseUrl", settings.llmBaseUrl)
            .putString("llmModel", settings.llmModel)
            .putString("llmApiKey", settings.llmApiKey)
            .putBoolean("llmEnabled", settings.llmEnabled)
            .putString("aiInputPrice", settings.aiInputPricePerMillion.toString())
            .putString("aiOutputPrice", settings.aiOutputPricePerMillion.toString())
            .putString("aiCurrency", settings.aiCurrency)
            .putString("newsFeeds", settings.newsFeeds)
            .putStringSet("interests", settings.interests)
            .putStringSet("musicGenres", settings.musicGenres)
            .putString("jamendoClientId", settings.jamendoClientId)
            .apply()
    }
}

/** 记录"今天是否允许使用移动数据联网"，每天只会询问一次。 */
class NetworkConsentStore(context: Context) {
    private val prefs = context.getSharedPreferences("network_consent", Context.MODE_PRIVATE)

    fun isAllowedToday(): Boolean = prefs.getString("allowedDate", null) == today()
    fun isDeniedToday(): Boolean = prefs.getString("deniedDate", null) == today()

    fun allowToday() {
        prefs.edit()
            .putString("allowedDate", today())
            .remove("deniedDate")
            .apply()
    }

    fun denyToday() {
        prefs.edit()
            .putString("deniedDate", today())
            .remove("allowedDate")
            .apply()
    }

    fun reset() {
        prefs.edit().clear().apply()
    }

    fun allowedOn(): String? = prefs.getString("allowedDate", null)
    fun deniedOn(): String? = prefs.getString("deniedDate", null)

    private fun today(): String = LocalDate.now().toString()
}
