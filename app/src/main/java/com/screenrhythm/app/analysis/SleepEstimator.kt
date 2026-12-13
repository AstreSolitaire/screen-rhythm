package com.screenrhythm.app.analysis

import com.screenrhythm.app.data.SleepInfo
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * 用"屏幕长时间熄灭"推断睡眠。
 *
 * 做法：把前一天 18:00 到当天 12:00 之间的亮屏区间合并，短于 5 分钟的亮屏
 * 视为夜间短暂查看（记为睡眠中断），取相邻亮屏之间最长的、符合生理时间
 * 特征的间隔作为主睡眠。只有存在"醒来后的亮屏"时才算完整睡眠，避免把
 * "手机一直没被使用"误判成睡觉。
 */
object SleepEstimator {

    private const val MINUTE = 60_000L
    private const val HOUR = 3_600_000L
    private const val MIN_SLEEP = 150L * MINUTE
    private const val MAX_SLEEP = 14L * HOUR
    private const val MICRO_USE = 5L * MINUTE

    fun estimate(
        dayStart: Long,
        now: Long,
        screenOn: List<Pair<Long, Long>>,
        appActive: List<Pair<Long, Long>>,
        zone: ZoneId = ZoneId.systemDefault()
    ): SleepInfo? {
        val nightStart = dayStart - 6 * HOUR
        val nightEnd = dayStart + 12 * HOUR
        val end = minOf(now, nightEnd)
        if (end <= nightStart + MIN_SLEEP) return null

        val source = if (screenOn.isNotEmpty()) screenOn else appActive
        val clipped = source.mapNotNull { (s, e) ->
            val a = maxOf(s, nightStart)
            val b = minOf(e, end)
            if (b > a) a to b else null
        }.sortedBy { it.first }

        val merged = mutableListOf<LongRange>()
        for ((s, e) in clipped) {
            if (merged.isEmpty() || s > merged.last().last + MINUTE) {
                merged.add(s..e)
            } else {
                val last = merged.removeAt(merged.size - 1)
                merged.add(last.first..maxOf(last.last, e))
            }
        }

        val significant = merged.filter { it.last - it.first >= MICRO_USE }
        if (significant.size < 2) return null

        var bestStart = 0L
        var bestEnd = 0L
        var bestScore = Double.NEGATIVE_INFINITY

        for (i in 0 until significant.size - 1) {
            val start = significant[i].last
            val wake = significant[i + 1].first
            val duration = wake - start
            if (duration < MIN_SLEEP || duration > MAX_SLEEP) continue

            val startHour = hourOf(start, zone)
            val wakeHour = hourOf(wake, zone)
            val plausibleStart = startHour in 19..23 || startHour in 0..9
            if (!plausibleStart || wakeHour !in 4..13) continue

            var score = duration.toDouble() / HOUR
            if (wakeHour in 5..11) score += 4.0
            if (startHour in 22..23 || startHour in 0..2) score += 2.0

            if (score > bestScore) {
                bestScore = score
                bestStart = start
                bestEnd = wake
            }
        }

        if (bestScore == Double.NEGATIVE_INFINITY) return null

        val duration = ((bestEnd - bestStart) / MINUTE.toDouble()).roundToInt()
        val interruptions = merged.count {
            it.last - it.first < MICRO_USE &&
                it.first > bestStart + 5 * MINUTE &&
                it.last < bestEnd - 15 * MINUTE
        }
        val wakeHour = hourOf(bestEnd, zone)
        val confidence = when {
            duration >= 300 && wakeHour in 5..11 -> 0.9f
            duration >= 240 -> 0.7f
            else -> 0.5f
        }

        return SleepInfo(
            startMillis = bestStart,
            endMillis = bestEnd,
            durationMinutes = duration,
            interruptions = interruptions,
            confidence = confidence
        )
    }

    private fun hourOf(millis: Long, zone: ZoneId): Int =
        Instant.ofEpochMilli(millis).atZone(zone).hour
}
