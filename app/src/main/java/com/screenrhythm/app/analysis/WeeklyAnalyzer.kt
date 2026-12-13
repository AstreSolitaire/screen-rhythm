package com.screenrhythm.app.analysis

import com.screenrhythm.app.data.Advice
import com.screenrhythm.app.data.AppCategory
import com.screenrhythm.app.data.AppSettings
import com.screenrhythm.app.data.AppUsage
import com.screenrhythm.app.data.DailyReport
import com.screenrhythm.app.data.DayState
import com.screenrhythm.app.data.SleepInfo
import com.screenrhythm.app.data.Tone
import com.screenrhythm.app.data.WeeklyReport
import com.screenrhythm.app.util.Fmt
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** 把 7 天的日报聚合成周报：趋势、睡眠债、就寝规律性、应用结构。 */
object WeeklyAnalyzer {

    fun build(
        start: LocalDate,
        end: LocalDate,
        days: List<DailyReport>,
        settings: AppSettings,
        previous: List<DailyReport> = emptyList()
    ): WeeklyReport {
        val valid = days.filter { it.stats.hasData }
        if (valid.isEmpty()) {
            return WeeklyReport(
                start = start.toString(),
                end = end.toString(),
                days = days,
                score = 0,
                state = DayState(
                    "本周还没有足够数据",
                    "先保持每天打开一次应用，并确认已授予「使用情况访问」权限。",
                    Tone.STEADY
                ),
                avgScreenMinutes = 0,
                totalScreenMinutes = 0,
                avgSleepMinutes = 0,
                sleepDebtMinutes = 0,
                bedtimeSpreadMinutes = 0,
                avgUnlocks = 0,
                topApps = emptyList(),
                categories = emptyList(),
                bestDay = null,
                worstDay = null,
                insights = listOf("本周还没有可分析的使用数据。"),
                advice = listOf(
                    Advice(
                        "先让数据跑起来",
                        "保持每天至少打开一次「屏幕节律」，后台会在凌晨自动记录前一天的数据。若已经授权，尝试在今日页下拉刷新。",
                        listOf(8),
                        10
                    )
                ),
                summary = "本周还没有足够数据，下周再看趋势。"
            )
        }

        val totalScreen = valid.sumOf { it.stats.totalMinutes }
        val avgScreen = totalScreen / valid.size
        val avgScore = valid.sumOf { it.score } / valid.size
        val avgUnlocks = valid.sumOf { it.stats.unlocks } / valid.size

        val sleepDays = valid.mapNotNull { it.stats.sleep }
        val avgSleep = if (sleepDays.isEmpty()) 0 else sleepDays.sumOf { it.durationMinutes } / sleepDays.size
        val debt = sleepDays.sumOf { (settings.sleepGoalMinutes - it.durationMinutes).coerceAtLeast(0) }
        val spread = bedtimeSpread(sleepDays)

        val topApps = aggregateApps(valid).take(6)
        val categories = aggregateCategories(valid)

        val best = valid.maxByOrNull { it.score }
        val worst = valid.minByOrNull { it.score }

        val weekdayReports = valid.filter { LocalDate.parse(it.stats.date).dayOfWeek.value <= 5 }
        val weekendReports = valid.filter { LocalDate.parse(it.stats.date).dayOfWeek.value >= 6 }
        val weekdayAvg = if (weekdayReports.isEmpty()) 0 else weekdayReports.sumOf { it.stats.totalMinutes } / weekdayReports.size
        val weekendAvg = if (weekendReports.isEmpty()) 0 else weekendReports.sumOf { it.stats.totalMinutes } / weekendReports.size

        val prevValid = previous.filter { it.stats.hasData }
        val prevAvgScreen = if (prevValid.isEmpty()) 0 else prevValid.sumOf { it.stats.totalMinutes } / prevValid.size
        val prevTopMap = aggregateApps(prevValid).associate { it.packageName to it.minutes }

        val state = stateFor(avgScore, avgSleep, settings, debt, spread)
        val insights = insightsFor(
            valid, avgScreen, avgSleep, debt, spread, avgUnlocks, totalScreen,
            topApps, best, worst, prevAvgScreen, weekdayAvg, weekendAvg
        )
        val advice = weeklyAdvice(
            valid, settings, avgScore, debt, spread, topApps, totalScreen,
            weekdayAvg, weekendAvg, prevAvgScreen, prevTopMap
        )

        val summary = "${Fmt.dateShort(start)}–${Fmt.dateShort(end)} 共 ${valid.size} 天有效数据。" +
            "平均屏幕 ${Fmt.hm(avgScreen)}、平均睡眠 ${Fmt.hm(avgSleep)}、睡眠债 ${Fmt.hm(debt)}。" +
            "整体评分 $avgScore，${state.title}。" +
            (advice.firstOrNull()?.let { " 下周最值得先做的一件事：${it.title}。" } ?: "")

        return WeeklyReport(
            start = start.toString(),
            end = end.toString(),
            days = days,
            score = avgScore,
            state = state,
            avgScreenMinutes = avgScreen,
            totalScreenMinutes = totalScreen,
            avgSleepMinutes = avgSleep,
            sleepDebtMinutes = debt,
            bedtimeSpreadMinutes = spread,
            avgUnlocks = avgUnlocks,
            topApps = topApps,
            categories = categories,
            bestDay = best,
            worstDay = if (worst !== best) worst else null,
            insights = insights,
            advice = advice,
            summary = summary
        )
    }

    private fun stateFor(
        score: Int,
        avgSleep: Int,
        settings: AppSettings,
        debt: Int,
        spread: Int
    ): DayState {
        val flags = mutableListOf<String>()
        if (debt >= 240) flags += "睡眠债 ${Fmt.hm(debt)}"
        if (spread >= 60) flags += "就寝波动 $spread 分钟"
        if (avgSleep > 0 && avgSleep < settings.sleepGoalMinutes - 45) flags += "平均睡眠偏短"

        val base = when {
            score >= 82 -> DayState(
                "本周节律优秀",
                "睡眠与屏幕节奏都稳定，恢复能力在线。",
                Tone.GOOD
            )

            score >= 68 -> DayState(
                "本周整体平稳",
                "没有系统性失控，但仍有 1–2 个可以收窄的缺口。",
                Tone.STEADY
            )

            score >= 52 -> DayState(
                "本周有些失衡",
                "睡眠或深夜用机已经在拖累白天状态，需要主动收尾。",
                Tone.WARN
            )

            else -> DayState(
                "本周需要休整",
                "多项指标同时告急。下周优先恢复睡眠，而不是继续加码效率。",
                Tone.ALERT
            )
        }
        if (flags.isEmpty()) return base
        return base.copy(
            title = base.title + " · " + flags.first(),
            detail = base.detail + " 关键信号：" + flags.joinToString("、") + "。"
        )
    }

    private fun insightsFor(
        valid: List<DailyReport>,
        avgScreen: Int,
        avgSleep: Int,
        debt: Int,
        spread: Int,
        avgUnlocks: Int,
        totalScreen: Int,
        topApps: List<AppUsage>,
        best: DailyReport?,
        worst: DailyReport?,
        prevAvgScreen: Int,
        weekdayAvg: Int,
        weekendAvg: Int
    ): List<String> {
        val out = mutableListOf<String>()

        out += "本周有 ${valid.size} 天数据，平均屏幕 ${Fmt.hm(avgScreen)}，日均解锁 $avgUnlocks 次。"
        if (avgSleep > 0) {
            out += "平均睡眠 ${Fmt.hm(avgSleep)}，累计睡眠债 ${Fmt.hm(debt)}，就寝时间波动 $spread 分钟。"
        }
        if (prevAvgScreen > 0) {
            val diff = avgScreen - prevAvgScreen
            if (abs(diff) >= 10) {
                out += "屏幕时间比上周${if (diff > 0) "多" else "少"} ${Fmt.hm(abs(diff))}。"
            }
        }
        if (weekdayAvg > 0 && weekendAvg > 0) {
            out += "工作日平均 ${Fmt.hm(weekdayAvg)}，周末平均 ${Fmt.hm(weekendAvg)}，相差 ${Fmt.hm(abs(weekendAvg - weekdayAvg))}。"
        }
        topApps.firstOrNull()?.let {
            out += "「${it.label}」本周用了 ${Fmt.hm(it.minutes)}，占全部屏幕时间的 ${Fmt.percent(it.minutes, totalScreen)}%。"
        }
        best?.let {
            val d = runCatching { LocalDate.parse(it.stats.date) }.getOrNull()
            if (d != null) out += "评分最高的是 ${Fmt.dateShort(d)}（${Fmt.weekday(d)}），${it.score} 分。"
        }
        worst?.let {
            val d = runCatching { LocalDate.parse(it.stats.date) }.getOrNull()
            if (d != null && worst !== best) out += "最低的是 ${Fmt.dateShort(d)}（${Fmt.weekday(d)}），${it.score} 分；可以回看那天的报告找原因。"
        }
        return out.take(7)
    }

    private fun weeklyAdvice(
        valid: List<DailyReport>,
        settings: AppSettings,
        avgScore: Int,
        debt: Int,
        spread: Int,
        topApps: List<AppUsage>,
        totalScreen: Int,
        weekdayAvg: Int,
        weekendAvg: Int,
        prevAvgScreen: Int,
        prevTopMap: Map<String, Int>
    ): List<Advice> {
        val list = mutableListOf<Advice>()

        if (debt >= 180) {
            list += Advice(
                "把睡眠债拆成 3 个晚上还",
                "本周累计睡眠债 ${Fmt.hm(debt)}。不要周五一次睡到中午：接下来 3 个晚上各提前 20–30 分钟入睡，早晨仍在固定时间起床。睡眠规律性比一次长时间补觉更能恢复生物钟。",
                listOf(1, 5),
                100
            )
        }
        if (spread >= 45) {
            list += Advice(
                "用固定起床时间给一周定锚",
                "本周就寝时间波动 $spread 分钟。先只固定起床时间（工作日与周末相差不超过 1 小时），入睡时间会自然被拉回；就寝波动大的人，长期健康风险更高。",
                listOf(5, 1),
                95
            )
        }
        val top = topApps.firstOrNull()
        if (top != null && totalScreen > 0) {
            val share = top.minutes * 100 / totalScreen
            if (share >= 30) {
                list += Advice(
                    "给「${top.label}」设一个每周上限",
                    "「${top.label}」本周用了 ${Fmt.hm(top.minutes)}，占全部屏幕时间的 $share%。把限额设在略低于当前用量的位置（例如减 20%），并关闭自动播放与红点提醒。单应用限额比笼统的「少玩手机」更容易执行。",
                    listOf(9, 10),
                    85
                )
            }
        }
        if (weekendAvg > 0 && weekdayAvg > 0 && weekendAvg > weekdayAvg * 1.25 && weekendAvg - weekdayAvg > 60) {
            list += Advice(
                "给周末一个轻结构",
                "周末日均屏幕 ${Fmt.hm(weekendAvg)}，比工作日多 ${Fmt.hm(weekendAvg - weekdayAvg)}。提前安排一件需要出门或动手的事（运动、做饭、见朋友），让屏幕成为空档时的默认选项，而不是全天的主线。",
                listOf(8, 10),
                80
            )
        }
        val grown = topApps.mapNotNull { app ->
            val prev = prevTopMap[app.packageName] ?: 0
            val delta = app.minutes - prev
            if (delta > 20) Triple(app, prev, delta) else null
        }.maxByOrNull { it.third }
        if (grown != null && prevAvgScreen > 0) {
            list += Advice(
                "找出屏幕时间增长的那一个应用",
                "本周「${grown.first.label}」比上周多用了 ${Fmt.hm(grown.third)}。增长通常来自习惯回路（无聊、排队、睡前），而不是真正的需要。先观察它最常出现的时段，再在那个时段安排一个替代动作。",
                listOf(6, 8),
                75
            )
        }
        if (avgScore >= 82) {
            list += Advice(
                "保留本周的三个好习惯",
                "本周评分 $avgScore，属于优秀区间。写下最有效的三个做法（例如固定起床、睡前把手机移出卧室、上午不开通知），下周只守住它们，不要额外加码。",
                listOf(1, 5),
                50
            )
        }
        if (list.size < 2) {
            list += Advice(
                "下周只改一个变量",
                "从周报里挑一个最容易动的指标，连续做 7 天，再看变化。小而持续的改变，比一次用力过猛的「数字排毒」更容易留下。",
                listOf(8),
                40
            )
        }
        return list.sortedByDescending { it.priority }.take(5)
    }

    private fun aggregateApps(days: List<DailyReport>): List<AppUsage> {
        val map = LinkedHashMap<String, AppUsage>()
        for (report in days) {
            for (app in report.stats.apps) {
                val current = map[app.packageName]
                map[app.packageName] = if (current == null) {
                    app
                } else {
                    current.copy(
                        minutes = current.minutes + app.minutes,
                        sessions = current.sessions + app.sessions
                    )
                }
            }
        }
        return map.values.sortedByDescending { it.minutes }
    }

    private fun aggregateCategories(days: List<DailyReport>): List<Pair<AppCategory, Int>> {
        val map = mutableMapOf<AppCategory, Int>()
        for (report in days) {
            for (app in report.stats.apps) {
                map[app.category] = (map[app.category] ?: 0) + app.minutes
            }
        }
        return map.entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }
    }

    /** 就寝时间的标准差（分钟）；以中午 12:00 为原点，避免跨午夜。 */
    private fun bedtimeSpread(sleeps: List<SleepInfo>): Int {
        if (sleeps.size < 2) return 0
        val shifted = sleeps.map {
            val minutes = Fmt.minutesOfDay(it.startMillis)
            ((minutes + 12 * 60) % (24 * 60)).toDouble()
        }
        val mean = shifted.average()
        val variance = shifted.sumOf { (it - mean) * (it - mean) } / shifted.size
        return sqrt(variance).roundToInt()
    }
}
