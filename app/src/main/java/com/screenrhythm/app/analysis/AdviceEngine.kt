package com.screenrhythm.app.analysis

import com.screenrhythm.app.data.Advice
import com.screenrhythm.app.data.AppSettings
import com.screenrhythm.app.data.DayStats
import com.screenrhythm.app.util.Fmt

/**
 * 规则化的建议生成器。每条建议都对应具体数字，并标注证据编号，
 * 证据列表见 data/Models.kt 中的 References。
 */
object AdviceEngine {

    fun daily(
        stats: DayStats,
        settings: AppSettings,
        score: Int,
        history: List<DayStats>
    ): List<Advice> {
        val list = mutableListOf<Advice>()
        val sleep = stats.sleep
        val goal = settings.sleepGoalMinutes

        if (sleep == null) {
            if (stats.totalMinutes > 0 || stats.unlocks > 0) {
                list += Advice(
                    "今晚给睡眠推算一个清晰的起点",
                    "今天没有识别到完整的睡眠窗口，通常意味着手机整夜亮屏，或夜间缺少「熄屏—再次亮屏」的完整片段。今晚试着在固定时间把手机放到床头以外的地方并锁屏；明早的报告就能给出更准确的入睡与醒来时间。睡眠时长与规律性是后续所有分析的基础。",
                    listOf(2, 3),
                    92
                )
            }
        } else {
            val shortfall = goal - sleep.durationMinutes
            if (shortfall >= 30) {
                val advance = (5 * ((shortfall / 5).coerceIn(6, 9))).coerceAtMost(45)
                list += Advice(
                    "今晚把入睡时间提前 $advance 分钟",
                    "昨夜只睡了 ${Fmt.hm(sleep.durationMinutes)}，距离 ${Fmt.hm(goal)} 的目标差 ${Fmt.hm(shortfall)}。不要指望一次补回来：今晚提前 $advance 分钟上床，明早仍在同一时间起床。固定起床时间比强迫自己早睡更能稳定生物钟，而睡眠规律性对长期健康的预测力甚至强于单晚时长。",
                    listOf(1, 5),
                    100
                )
            }

            val startMin = Fmt.minutesOfDay(sleep.startMillis)
            if (startMin in 31..419) {
                list += Advice(
                    "给睡前 60 分钟设一个「降速区」",
                    "昨夜 ${Fmt.clock(sleep.startMillis)} 才入睡，属于节律后移。21:00 后把屏幕调暖、亮度调低；睡前 1 小时改做纸质阅读、拉伸或洗澡。实验研究显示，睡前使用发光屏幕会让褪黑素分泌推迟约 1.5 小时、REM 睡眠减少，并降低次日晨间警觉度。",
                    listOf(3, 4, 11),
                    95
                )
            }
        }

        if (stats.nightMinutes >= 30) {
            list += Advice(
                "夜间解锁正在偷走明天的精力",
                "今天 00:00–06:00 之间亮屏 ${Fmt.hm(stats.nightMinutes)}。把充电器移出卧室，开启睡眠模式并只保留电话白名单；夜里醒来时，除了看时间不要打开任何内容。夜间屏幕暴露与睡眠不足、睡眠质量下降呈稳定相关。",
                listOf(2, 4),
                90
            )
        }

        if (stats.unlocks >= 80 && stats.avgSessionMinutes <= 3) {
            list += Advice(
                "把「随手看一眼」改成「有目的地打开」",
                "今天解锁 ${stats.unlocks} 次，平均每次只有 ${stats.avgSessionMinutes} 分钟。先关掉非必要通知（保留消息类），再把最容易手滑打开的 2 个应用移到第二屏。研究发现，被打断后人们会靠加快节奏来补偿，但压力、挫败感与时间紧迫感都会上升；持续通知还会加重注意力不集中。",
                listOf(6, 7),
                85
            )
        }

        val topEnt = stats.apps.firstOrNull { it.category.isEntertainment }
        val entPct = (stats.entertainmentShare * 100).toInt()
        if (topEnt != null && entPct >= 60 && stats.totalMinutes >= 120) {
            list += Advice(
                "给「${topEnt.label}」一个看得见的上限",
                "社交、视频、游戏与音频合计占今天屏幕时间的 $entPct%，其中「${topEnt.label}」用了 ${Fmt.hm(topEnt.minutes)}。给它设 30–45 分钟/天的限额，并关闭自动播放。把社媒限制在每天 30 分钟、持续三周的实验中，参与者的孤独感与抑郁症状显著下降。",
                listOf(9, 10),
                80
            )
        }

        if (stats.totalMinutes > goal + 60) {
            list += Advice(
                "把屏幕总量拉回 ${Fmt.hm(goal)} 附近",
                "今天比目标多用了 ${Fmt.hm(stats.totalMinutes - goal)}。不必全面戒断，先设两个「无屏锚点」：起床后 30 分钟、睡前 60 分钟。屏幕时间与幸福感的关联其实很小，真正的问题是它挤掉了睡眠、运动和面对面相处——优先守住这三件事。",
                listOf(8, 5),
                70
            )
        }

        if (sleep != null && stats.preSleepMinutes >= 30) {
            list += Advice(
                "睡前最后一小时换一种低刺激收尾",
                "入睡前 1 小时仍有 ${Fmt.hm(stats.preSleepMinutes)} 亮屏。把这段时间换成洗澡、拉伸、纸质书或听播客（不看屏幕）；如果必须用手机，开启夜间模式并把亮度降到最低。睡前的光照与内容刺激都会延迟入睡。",
                listOf(3, 11),
                75
            )
        }

        if (score >= 82 && list.size < 3) {
            val sleepText = sleep?.let { Fmt.hm(it.durationMinutes) } ?: "较充足"
            list += Advice(
                "把今天的节奏复制到明天",
                "睡眠 $sleepText、夜间用机 ${stats.nightMinutes} 分钟、解锁 ${stats.unlocks} 次——这是一份值得复用的模板。保持相同的起床时间，即使周末也尽量不超过 1 小时的偏差；规律性本身就是长期健康资产。",
                listOf(1, 5),
                50
            )
        }

        if (list.size < 3) {
            list += Advice(
                "明天只改一个变量",
                "别同时改睡眠、屏幕和运动。从今天的数据里挑一个最容易动的指标（通常是睡前 1 小时，或早晨第一次解锁），连续做 7 天，再看周报里的变化。小而持续的改变，比一次用力过猛的「数字排毒」更容易留下。",
                listOf(8),
                30
            )
        }

        return list.sortedByDescending { it.priority }.take(5)
    }
}
