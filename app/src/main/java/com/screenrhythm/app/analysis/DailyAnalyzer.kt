package com.screenrhythm.app.analysis

import com.screenrhythm.app.data.AppSettings
import com.screenrhythm.app.data.DailyReport
import com.screenrhythm.app.data.DayState
import com.screenrhythm.app.data.DayStats
import com.screenrhythm.app.data.ScorePart
import com.screenrhythm.app.data.Tone
import com.screenrhythm.app.util.Fmt
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** 把一天的原始数据翻译成：评分、状态、观察与建议。 */
object DailyAnalyzer {

    fun build(
        stats: DayStats,
        settings: AppSettings,
        history: List<DayStats> = emptyList()
    ): DailyReport {
        if (!stats.hasData) {
            return DailyReport(
                stats = stats,
                score = 0,
                parts = listOf(
                    ScorePart("睡眠", 0, 40, "暂无数据"),
                    ScorePart("节律", 0, 20, "暂无数据"),
                    ScorePart("注意力", 0, 20, "暂无数据"),
                    ScorePart("平衡", 0, 20, "暂无数据")
                ),
                state = DayState(
                    "还没有数据",
                    "授予「使用情况访问」权限，或稍后再来看看。",
                    Tone.STEADY
                ),
                insights = emptyList(),
                advice = emptyList(),
                summary = "今天的数据还在等待采集。",
                isPartial = stats.date == LocalDate.now().toString()
            )
        }

        val parts = listOf(
            scoreSleep(stats, settings),
            scoreRhythm(stats),
            scoreAttention(stats),
            scoreBalance(stats, settings)
        )
        val score = parts.sumOf { it.earned }.coerceIn(0, 100)
        val state = stateFor(stats, settings, score)
        val insights = insightsFor(stats, history)
        val advice = AdviceEngine.daily(stats, settings, score, history)
        return DailyReport(
            stats = stats,
            score = score,
            parts = parts,
            state = state,
            insights = insights,
            advice = advice,
            summary = summaryFor(stats, score, state, advice),
            isPartial = stats.date == LocalDate.now().toString()
        )
    }

    private fun scoreSleep(stats: DayStats, settings: AppSettings): ScorePart {
        val sleep = stats.sleep
            ?: return ScorePart("睡眠", 18, 40, "未识别到完整睡眠窗口")

        val goal = settings.sleepGoalMinutes.coerceAtLeast(420)
        var earned = 40f * ((sleep.durationMinutes - 240f) / (goal - 240f).toFloat())
        earned = earned.coerceIn(0f, 40f)
        earned -= min(12f, sleep.interruptions * 4f)

        val startMin = Fmt.minutesOfDay(sleep.startMillis)
        earned -= when {
            startMin in 0..59 -> 1.5f
            startMin in 60..119 -> 3f
            startMin in 120..179 -> 4f
            startMin in 180..719 -> 7f
            else -> 0f
        }
        earned = earned.coerceIn(0f, 40f)

        val note = "${Fmt.clock(sleep.startMillis)}–${Fmt.clock(sleep.endMillis)}，共 ${Fmt.hm(sleep.durationMinutes)}" +
            if (sleep.interruptions > 0) "，夜醒 ${sleep.interruptions} 次" else ""
        return ScorePart("睡眠", earned.roundToInt(), 40, note)
    }

    private fun scoreRhythm(stats: DayStats): ScorePart {
        var earned = 20f
        earned -= when {
            stats.nightMinutes <= 10 -> 0f
            stats.nightMinutes <= 30 -> 4f
            stats.nightMinutes <= 60 -> 9f
            stats.nightMinutes <= 120 -> 14f
            else -> 17f
        }
        if (stats.preSleepMinutes > 60) earned -= 2f
        earned = earned.coerceIn(0f, 20f)
        return ScorePart(
            "节律",
            earned.roundToInt(),
            20,
            "深夜用机 ${stats.nightMinutes} 分钟 · 睡前 1 小时 ${stats.preSleepMinutes} 分钟"
        )
    }

    private fun scoreAttention(stats: DayStats): ScorePart {
        val unlockFactor = when {
            stats.unlocks <= 40 -> 1f
            stats.unlocks <= 70 -> 0.8f
            stats.unlocks <= 100 -> 0.55f
            stats.unlocks <= 150 -> 0.35f
            else -> 0.2f
        }
        val sessionFactor = when {
            stats.avgSessionMinutes >= 8 -> 1f
            stats.avgSessionMinutes >= 5 -> 0.85f
            stats.avgSessionMinutes >= 3 -> 0.65f
            stats.avgSessionMinutes >= 2 -> 0.45f
            else -> 0.25f
        }
        val earned = (20f * (0.55f * unlockFactor + 0.45f * sessionFactor)).roundToInt()
        return ScorePart(
            "注意力",
            earned.coerceIn(0, 20),
            20,
            "解锁 ${stats.unlocks} 次 · 平均每次 ${stats.avgSessionMinutes} 分钟"
        )
    }

    private fun scoreBalance(stats: DayStats, settings: AppSettings): ScorePart {
        val goal = settings.screenGoalMinutes.coerceAtLeast(60)
        var earned = 20f
        if (stats.totalMinutes > goal) {
            val over = (stats.totalMinutes - goal).toFloat() / goal
            earned -= (over * 15f).coerceAtMost(14f)
        }
        val share = stats.entertainmentShare
        if (share >= 0.6f) earned -= 4f
        if (share >= 0.8f) earned -= 3f
        earned = earned.coerceIn(0f, 20f)
        return ScorePart(
            "平衡",
            earned.roundToInt(),
            20,
            "屏幕 ${Fmt.hm(stats.totalMinutes)} · 娱乐占 ${(share * 100).roundToInt()}%"
        )
    }

    private fun stateFor(stats: DayStats, settings: AppSettings, score: Int): DayState {
        val flags = mutableListOf<String>()
        val sleep = stats.sleep
        if (sleep != null && sleep.durationMinutes < settings.sleepGoalMinutes - 30) flags += "睡眠不足"
        if (stats.nightMinutes >= 45) flags += "深夜用机"
        if (stats.unlocks >= 90 && stats.avgSessionMinutes <= 3) flags += "注意力碎片化"
        if (stats.entertainmentShare >= 0.65f && stats.totalMinutes >= 120) flags += "娱乐占主导"

        val base = when {
            score >= 82 -> DayState(
                "节律在线",
                "睡眠与屏幕节奏都落在健康区间，恢复能力不错。把今天的安排继续复制下去即可。",
                Tone.GOOD
            )

            score >= 68 -> DayState(
                "整体平稳",
                "没有明显红灯，但仍有可优化的空间。优先守住睡眠与深夜用机两条线。",
                Tone.STEADY
            )

            score >= 50 -> DayState(
                "轻度失衡",
                "屏幕节奏已经开始挤压恢复时间。今晚提前收尾，比明天多喝一杯咖啡更有效。",
                Tone.WARN
            )

            else -> DayState(
                "需要主动恢复",
                "多项指标同时告急。今晚的重点不是效率，而是把睡眠补回来。",
                Tone.ALERT
            )
        }

        if (flags.isEmpty()) return base
        return base.copy(
            title = base.title + " · " + flags.take(2).joinToString("、"),
            detail = base.detail + " 今天的关键信号：" + flags.joinToString("、") + "。"
        )
    }

    private fun insightsFor(stats: DayStats, history: List<DayStats>): List<String> {
        val out = mutableListOf<String>()

        stats.apps.firstOrNull()?.let { top ->
            out += "使用最多的是「${top.label}」，${Fmt.hm(top.minutes)}，占屏幕时间 ${Fmt.percent(top.minutes, stats.totalMinutes)}%。"
        }
        if (stats.unlocks > 0) {
            val every = (16 * 60) / stats.unlocks
            out += "今天共解锁 ${stats.unlocks} 次，醒着时平均每 $every 分钟拿起一次手机。"
        }
        if (stats.sessionCount > 0) {
            out += "单次使用平均 ${stats.avgSessionMinutes} 分钟，最长连续 ${stats.longestSessionMinutes} 分钟。"
        }
        stats.sleep?.let {
            out += "昨夜 ${Fmt.clock(it.startMillis)} 入睡、${Fmt.clock(it.endMillis)} 醒来，共 ${Fmt.hm(it.durationMinutes)}" +
                if (it.interruptions > 0) "，夜醒 ${it.interruptions} 次。" else "。"
        } ?: run {
            out += "没有识别到完整睡眠窗口：可能手机整夜亮屏，或今天的数据还不够完整。"
        }
        if (stats.nightMinutes > 0) {
            out += "00:00–06:00 之间仍亮屏 ${Fmt.hm(stats.nightMinutes)}。"
        }
        if (stats.firstUseMillis != null && stats.lastUseMillis != null) {
            out += "第一次拿起手机 ${Fmt.clock(stats.firstUseMillis!!)}，最后一次放下 ${Fmt.clock(stats.lastUseMillis!!)}。"
        }
        val historyWithData = history.filter { it.hasData }
        if (historyWithData.isNotEmpty()) {
            val avg = historyWithData.map { it.totalMinutes }.average()
            val diff = stats.totalMinutes - avg
            if (abs(diff) >= 15) {
                out += "屏幕时间比最近 ${historyWithData.size} 天的平均${if (diff > 0) "多" else "少"} ${Fmt.hm(abs(diff).roundToInt())}。"
            }
        }
        return out.take(6)
    }

    private fun summaryFor(
        stats: DayStats,
        score: Int,
        state: DayState,
        advice: List<com.screenrhythm.app.data.Advice>
    ): String {
        val pieces = mutableListOf<String>()
        pieces += "屏幕时间 ${Fmt.hm(stats.totalMinutes)}、解锁 ${stats.unlocks} 次"
        stats.sleep?.let {
            pieces += "昨夜睡了 ${Fmt.hm(it.durationMinutes)}（${Fmt.clock(it.startMillis)}–${Fmt.clock(it.endMillis)}）"
        } ?: run {
            pieces += "昨夜睡眠未识别"
        }
        stats.apps.firstOrNull()?.let { pieces += "最常用的是「${it.label}」" }
        val tail = advice.firstOrNull()?.let { " 优先做一件事：${it.title}。" } ?: ""
        return "今天评分 $score/100，${state.title}。" + pieces.joinToString("；") + "。" + tail
    }
}
