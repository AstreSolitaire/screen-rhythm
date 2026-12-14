package com.screenrhythm.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class AiUsageEntry(
    val at: Long,
    val model: String,
    val promptTokens: Int,
    val completionTokens: Int
) {
    val totalTokens: Int get() = promptTokens + completionTokens
}

data class AiUsageLine(
    val at: Long,
    val model: String,
    val promptTokens: Int,
    val completionTokens: Int,
    val cost: Double
)

data class AiUsageSnapshot(
    val todayRequests: Int = 0,
    val todayTokens: Int = 0,
    val todayCost: Double = 0.0,
    val weekRequests: Int = 0,
    val weekTokens: Int = 0,
    val weekCost: Double = 0.0,
    val totalRequests: Int = 0,
    val totalTokens: Int = 0,
    val totalCost: Double = 0.0,
    val recent: List<AiUsageLine> = emptyList(),
    val currency: String = "CNY",
    val inputPrice: Double = 0.0,
    val outputPrice: Double = 0.0
)

/**
 * 本地 AI 调用账本：只记录 token 用量与时间，价格在展示时按当前设置换算。
 * 不含提示词/回复正文，因此不会额外保存对话内容。
 */
object AiUsageStore {

    private val lock = Any()
    private var file: File? = null
    private val entries = mutableListOf<AiUsageEntry>()
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

    fun init(context: Context) {
        synchronized(lock) {
            if (file != null) return
            file = File(context.filesDir, "usage/ai_usage.json").apply {
                parentFile?.mkdirs()
            }
            load()
        }
    }

    fun record(model: String, promptTokens: Int, completionTokens: Int) {
        synchronized(lock) {
            if (file == null) return
            entries.add(
                AiUsageEntry(
                    at = System.currentTimeMillis(),
                    model = model.ifBlank { "unknown" },
                    promptTokens = promptTokens.coerceAtLeast(0),
                    completionTokens = completionTokens.coerceAtLeast(0)
                )
            )
            while (entries.size > 800) entries.removeAt(0)
            save()
        }
    }

    fun snapshot(settings: AppSettings): AiUsageSnapshot {
        synchronized(lock) {
            if (entries.isEmpty()) {
                return AiUsageSnapshot(
                    currency = settings.aiCurrency,
                    inputPrice = settings.aiInputPricePerMillion,
                    outputPrice = settings.aiOutputPricePerMillion
                )
            }

            val now = System.currentTimeMillis()
            val zone = ZoneId.systemDefault()
            val todayStart = LocalDate.now().atStartOfDay(zone).toInstant().toEpochMilli()
            val weekStart = now - 7L * 24 * 3_600_000

            var todayReq = 0
            var todayTokens = 0
            var todayCost = 0.0
            var weekReq = 0
            var weekTokens = 0
            var weekCost = 0.0
            var totalTokens = 0
            var totalCost = 0.0

            for (entry in entries) {
                val cost = cost(entry, settings)
                totalTokens += entry.totalTokens
                totalCost += cost
                if (entry.at >= weekStart) {
                    weekReq++
                    weekTokens += entry.totalTokens
                    weekCost += cost
                }
                if (entry.at >= todayStart) {
                    todayReq++
                    todayTokens += entry.totalTokens
                    todayCost += cost
                }
            }

            val recent = entries.asReversed().take(5).map { entry ->
                AiUsageLine(
                    at = entry.at,
                    model = entry.model,
                    promptTokens = entry.promptTokens,
                    completionTokens = entry.completionTokens,
                    cost = cost(entry, settings)
                )
            }

            return AiUsageSnapshot(
                todayRequests = todayReq,
                todayTokens = todayTokens,
                todayCost = todayCost,
                weekRequests = weekReq,
                weekTokens = weekTokens,
                weekCost = weekCost,
                totalRequests = entries.size,
                totalTokens = totalTokens,
                totalCost = totalCost,
                recent = recent,
                currency = settings.aiCurrency,
                inputPrice = settings.aiInputPricePerMillion,
                outputPrice = settings.aiOutputPricePerMillion
            )
        }
    }

    fun clear() {
        synchronized(lock) {
            entries.clear()
            save()
        }
    }

    fun formatTime(at: Long): String =
        java.time.Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(timeFormat)

    private fun cost(entry: AiUsageEntry, settings: AppSettings): Double {
        val input = settings.aiInputPricePerMillion.coerceAtLeast(0.0)
        val output = settings.aiOutputPricePerMillion.coerceAtLeast(0.0)
        return entry.promptTokens / 1_000_000.0 * input +
            entry.completionTokens / 1_000_000.0 * output
    }

    private fun load() {
        val f = file ?: return
        if (!f.exists()) return
        runCatching {
            val root = JSONObject(f.readText())
            val arr = root.optJSONArray("entries") ?: return
            entries.clear()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                entries.add(
                    AiUsageEntry(
                        at = o.optLong("at"),
                        model = o.optString("model").ifBlank { "unknown" },
                        promptTokens = o.optInt("prompt"),
                        completionTokens = o.optInt("completion")
                    )
                )
            }
        }
    }

    private fun save() {
        val f = file ?: return
        runCatching {
            val arr = JSONArray()
            entries.forEach { entry ->
                arr.put(
                    JSONObject().apply {
                        put("at", entry.at)
                        put("model", entry.model)
                        put("prompt", entry.promptTokens)
                        put("completion", entry.completionTokens)
                    }
                )
            }
            f.writeText(JSONObject().put("entries", arr).toString())
        }
    }
}
