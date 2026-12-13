package com.screenrhythm.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 每天一个 JSON 文件，全部保存在应用私有目录，不上传。 */
class DayStore(context: Context) {

    private val dir: File = File(context.filesDir, "days").apply { mkdirs() }

    fun save(stats: DayStats) {
        val target = File(dir, "${stats.date}.json")
        val temp = File(dir, "${stats.date}.json.tmp")
        runCatching {
            temp.writeText(stats.toJson().toString())
            if (target.exists()) target.delete()
            temp.renameTo(target)
        }
    }

    fun load(date: String): DayStats? {
        val file = File(dir, "$date.json")
        if (!file.exists()) return null
        return runCatching { JSONObject(file.readText()).toStats() }.getOrNull()
    }

    fun dates(): List<String> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.map { it.nameWithoutExtension }
            ?.sortedDescending()
            ?: emptyList()

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }
}

private fun DayStats.toJson(): JSONObject = JSONObject().apply {
    put("date", date)
    put("totalMinutes", totalMinutes)
    put("unlocks", unlocks)
    put("firstUse", firstUseMillis ?: -1L)
    put("lastUse", lastUseMillis ?: -1L)
    put("sessionCount", sessionCount)
    put("longestSession", longestSessionMinutes)
    put("nightMinutes", nightMinutes)
    put("preSleep", preSleepMinutes)
    put("postWake", postWakeMinutes)
    put("collectedAt", collectedAtMillis)
    put(
        "hourly",
        JSONArray().apply { hourlyMinutes.forEach { put(it) } }
    )
    put(
        "apps",
        JSONArray().apply {
            apps.forEach { app ->
                put(
                    JSONObject().apply {
                        put("pkg", app.packageName)
                        put("label", app.label)
                        put("minutes", app.minutes)
                        put("sessions", app.sessions)
                        put("category", app.category.name)
                        put("system", app.isSystem)
                    }
                )
            }
        }
    )
    sleep?.let { s ->
        put(
            "sleep",
            JSONObject().apply {
                put("start", s.startMillis)
                put("end", s.endMillis)
                put("duration", s.durationMinutes)
                put("interruptions", s.interruptions)
                put("confidence", s.confidence.toDouble())
            }
        )
    }
}

private fun JSONObject.toStats(): DayStats {
    val hourly = mutableListOf<Int>()
    optJSONArray("hourly")?.let { arr -> for (i in 0 until arr.length()) hourly.add(arr.optInt(i)) }
    while (hourly.size < 24) hourly.add(0)

    val apps = mutableListOf<AppUsage>()
    optJSONArray("apps")?.let { arr ->
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            apps.add(
                AppUsage(
                    packageName = o.optString("pkg"),
                    label = o.optString("label"),
                    minutes = o.optInt("minutes"),
                    sessions = o.optInt("sessions"),
                    category = AppCategory.fromName(o.optString("category")),
                    isSystem = o.optBoolean("system")
                )
            )
        }
    }

    val sleep = optJSONObject("sleep")?.let {
        SleepInfo(
            startMillis = it.optLong("start"),
            endMillis = it.optLong("end"),
            durationMinutes = it.optInt("duration"),
            interruptions = it.optInt("interruptions"),
            confidence = it.optDouble("confidence", 0.6).toFloat()
        )
    }

    val first = optLong("firstUse", -1L)
    val last = optLong("lastUse", -1L)

    return DayStats(
        date = optString("date"),
        totalMinutes = optInt("totalMinutes"),
        apps = apps.sortedByDescending { a -> a.minutes },
        unlocks = optInt("unlocks"),
        firstUseMillis = first.takeIf { it > 0 },
        lastUseMillis = last.takeIf { it > 0 },
        hourlyMinutes = hourly.take(24),
        sessionCount = optInt("sessionCount"),
        longestSessionMinutes = optInt("longestSession"),
        nightMinutes = optInt("nightMinutes"),
        preSleepMinutes = optInt("preSleep"),
        postWakeMinutes = optInt("postWake"),
        sleep = sleep,
        collectedAtMillis = optLong("collectedAt")
    )
}
