package com.screenrhythm.app.data

import android.content.Context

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

    fun load(): AppSettings = AppSettings(
        sleepGoalMinutes = prefs.getInt("sleepGoal", 480),
        screenGoalMinutes = prefs.getInt("screenGoal", 300),
        dailyNotification = prefs.getBoolean("dailyNotification", true)
    )

    fun save(settings: AppSettings) {
        prefs.edit()
            .putInt("sleepGoal", settings.sleepGoalMinutes)
            .putInt("screenGoal", settings.screenGoalMinutes)
            .putBoolean("dailyNotification", settings.dailyNotification)
            .apply()
    }
}
