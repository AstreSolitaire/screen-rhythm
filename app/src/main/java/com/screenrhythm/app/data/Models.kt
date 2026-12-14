package com.screenrhythm.app.data

import kotlin.math.roundToInt

/** 应用分类，用于日报/周报的结构化分析。 */
enum class AppCategory(val label: String, val tint: Long) {
    SOCIAL("社交", 0xFF7DD3C0),
    VIDEO("视频", 0xFFF2B880),
    GAME("游戏", 0xFFE57373),
    AUDIO("音频", 0xFFA5B4FC),
    READING("阅读资讯", 0xFF9CCC65),
    PRODUCTIVITY("效率学习", 0xFF64B5F6),
    SHOPPING("购物", 0xFFFFD54F),
    TOOL("工具", 0xFF90A4AE),
    SYSTEM("系统", 0xFF607D8B),
    OTHER("其他", 0xFFB0BEC5);

    val isEntertainment: Boolean
        get() = this == SOCIAL || this == VIDEO || this == GAME || this == AUDIO

    companion object {
        fun fromName(name: String?): AppCategory =
            entries.firstOrNull { it.name == name } ?: OTHER
    }
}

data class AppUsage(
    val packageName: String,
    val label: String,
    val minutes: Int,
    val sessions: Int,
    val category: AppCategory = AppCategory.OTHER,
    val isSystem: Boolean = false
)

data class SleepInfo(
    val startMillis: Long,
    val endMillis: Long,
    val durationMinutes: Int,
    val interruptions: Int,
    val confidence: Float
)

/**
 * 某一天（00:00–24:00）的原始统计。
 * sleep 表示"今天凌晨醒来的那一觉"，nightMinutes 是 00:00–06:00 内除睡眠外的亮屏时长。
 */
data class DayStats(
    val date: String,
    val totalMinutes: Int,
    val apps: List<AppUsage>,
    val unlocks: Int,
    val firstUseMillis: Long?,
    val lastUseMillis: Long?,
    val hourlyMinutes: List<Int>,
    val sessionCount: Int,
    val longestSessionMinutes: Int,
    val nightMinutes: Int,
    val preSleepMinutes: Int,
    val postWakeMinutes: Int,
    val sleep: SleepInfo?,
    val collectedAtMillis: Long
) {
    val avgSessionMinutes: Int
        get() = if (sessionCount <= 0) 0 else (totalMinutes.toFloat() / sessionCount).roundToInt()

    val hasData: Boolean
        get() = totalMinutes > 0 || unlocks > 0 || sleep != null

    val entertainmentMinutes: Int
        get() = apps.filter { it.category.isEntertainment }.sumOf { it.minutes }

    val productiveMinutes: Int
        get() = apps.filter { it.category == AppCategory.PRODUCTIVITY || it.category == AppCategory.READING }
            .sumOf { it.minutes }

    val entertainmentShare: Float
        get() = if (totalMinutes <= 0) 0f else entertainmentMinutes.toFloat() / totalMinutes

    fun app(packageName: String): AppUsage? = apps.firstOrNull { it.packageName == packageName }
}

enum class MobilePolicy(val label: String, val detail: String) {
    ASK_DAILY("每天询问", "使用移动数据前，每天询问一次"),
    WIFI_ONLY("仅 WiFi", "移动数据下不联网"),
    ALWAYS("允许流量", "不询问，直接使用移动数据");

    companion object {
        fun fromName(name: String?): MobilePolicy =
            entries.firstOrNull { it.name == name } ?: ASK_DAILY
    }
}

data class AppSettings(
    val sleepGoalMinutes: Int = 480,
    val screenGoalMinutes: Int = 300,
    val dailyNotification: Boolean = true,
    // 联网
    val networkEnabled: Boolean = true,
    val mobilePolicy: MobilePolicy = MobilePolicy.ASK_DAILY,
    // 大模型（OpenAI 兼容）
    val llmBaseUrl: String = "https://api.deepseek.com/v1",
    val llmModel: String = "deepseek-chat",
    val llmApiKey: String = "",
    val llmEnabled: Boolean = false,
    val aiInputPricePerMillion: Double = 2.0,
    val aiOutputPricePerMillion: Double = 8.0,
    val aiCurrency: String = "CNY",
    // 新闻与兴趣
    val newsFeeds: String = DEFAULT_NEWS_FEEDS,
    val interests: Set<String> = emptySet(),
    // 音乐
    val musicGenres: Set<String> = setOf("ambient", "piano", "acoustic"),
    val jamendoClientId: String = ""
) {
    companion object {
        /** 4 源旧默认值，仅用于把老用户平滑升级到多源列表。 */
        const val LEGACY_NEWS_FEEDS = "https://sspai.com/feed\n" +
            "https://www.ifanr.com/feed\n" +
            "https://www.geekpark.net/rss\n" +
            "https://www.ithome.com/rss/"

        /** 15 个公开 RSS：中文综合/科技 + 英文科技/科学/国际。 */
        const val DEFAULT_NEWS_FEEDS = "https://sspai.com/feed\n" +
            "https://www.ifanr.com/feed\n" +
            "https://www.geekpark.net/rss\n" +
            "https://www.ithome.com/rss/\n" +
            "https://rss.sina.com.cn/tech/rollnews.xml\n" +
            "https://rss.sina.com.cn/news/china/focus15.xml\n" +
            "https://www.chinanews.com.cn/rss/scroll-news.xml\n" +
            "http://www.people.com.cn/rss/politics.xml\n" +
            "https://a.jiemian.com/index.php?m=article&a=rss\n" +
            "https://lobste.rs/rss\n" +
            "https://www.theverge.com/rss/index.xml\n" +
            "https://feeds.arstechnica.com/arstechnica/index\n" +
            "https://www.sciencedaily.com/rss/top/science.xml\n" +
            "https://www.technologyreview.com/feed/\n" +
            "https://news.un.org/feed/subscribe/en/news/all/rss.xml"
    }
}

enum class Tone { GOOD, STEADY, WARN, ALERT }

data class ScorePart(
    val label: String,
    val earned: Int,
    val max: Int,
    val note: String
)

data class DayState(
    val title: String,
    val detail: String,
    val tone: Tone
)

data class Advice(
    val title: String,
    val body: String,
    val refs: List<Int>,
    val priority: Int = 0
)

data class DailyReport(
    val stats: DayStats,
    val score: Int,
    val parts: List<ScorePart>,
    val state: DayState,
    val insights: List<String>,
    val advice: List<Advice>,
    val summary: String,
    val isPartial: Boolean
)

data class WeeklyReport(
    val start: String,
    val end: String,
    val days: List<DailyReport>,
    val score: Int,
    val state: DayState,
    val avgScreenMinutes: Int,
    val totalScreenMinutes: Int,
    val avgSleepMinutes: Int,
    val sleepDebtMinutes: Int,
    val bedtimeSpreadMinutes: Int,
    val avgUnlocks: Int,
    val topApps: List<AppUsage>,
    val categories: List<Pair<AppCategory, Int>>,
    val bestDay: DailyReport?,
    val worstDay: DailyReport?,
    val insights: List<String>,
    val advice: List<Advice>,
    val summary: String
) {
    val validDayCount: Int get() = days.count { it.stats.hasData }
}

data class Reference(
    val authors: String,
    val year: Int,
    val title: String,
    val source: String,
    val doi: String,
    val takeaway: String
)

object References {
    /** 面向普通读者的延伸阅读，来自公共卫生机构与医学媒体。 */
    val READING: List<Pair<String, String>> = listOf(
        "NIH · Good Sleep for Good Health" to
            "https://newsinhealth.nih.gov/2021/04/good-sleep-good-health",
        "Harvard Health · Blue light has a dark side" to
            "https://www.health.harvard.edu/staying-healthy/blue-light-has-a-dark-side",
        "CDC · How Much Sleep Do I Need?" to
            "https://www.cdc.gov/sleep/about_sleep/how_much_sleep.html",
        "Sleep Foundation · Screen Time and Sleep" to
            "https://www.sleepfoundation.org/how-sleep-works/screen-time-and-sleep"
    )

    val ALL: List<Reference> = listOf(
        Reference(
            "Hirshkowitz M, et al.", 2015,
            "National Sleep Foundation's sleep time duration recommendations: methodology and results summary",
            "Sleep Health, 1(1):40–43",
            "10.1016/j.sleh.2014.12.010",
            "成年人每晚 7–9 小时睡眠与最佳健康结局相关；长期少于 6 小时与代谢、免疫和情绪风险升高相关。"
        ),
        Reference(
            "Ohayon M, et al.", 2017,
            "National Sleep Foundation's sleep quality recommendations: first report",
            "Sleep Health, 3(1):6–19",
            "10.1016/j.sleh.2016.11.006",
            "睡眠质量不只取决于时长：入睡潜伏期、夜间觉醒次数与醒后清醒感同样关键。"
        ),
        Reference(
            "Chang AM, et al.", 2015,
            "Evening use of light-emitting eReaders negatively affects sleep, circadian timing, and next-morning alertness",
            "PNAS, 112(4):1232–1237",
            "10.1073/pnas.1418490112",
            "睡前使用发光屏幕会推迟褪黑素分泌、延后生物钟、减少 REM 睡眠，并降低次日晨间警觉度。"
        ),
        Reference(
            "Carter B, et al.", 2016,
            "Association Between Portable Screen-Based Media Device Access or Use and Sleep Outcomes: A Systematic Review and Meta-analysis",
            "JAMA Pediatrics, 170(12):1202–1208",
            "10.1001/jamapediatrics.2016.2341",
            "睡前接触便携屏幕与睡眠不足、睡眠质量差显著相关（合并 OR 约 2.17）。"
        ),
        Reference(
            "Windred DP, et al.", 2024,
            "Sleep regularity is a stronger predictor of mortality risk than sleep duration: A prospective cohort study",
            "Sleep, 47(1):zsad253",
            "10.1093/sleep/zsad253",
            "每天入睡与起床时间的规律性，比单纯睡够时长更能预测长期健康与死亡风险。"
        ),
        Reference(
            "Mark G, Gudith D, Klocke U.", 2008,
            "The cost of interrupted work: more speed and stress",
            "Proceedings of CHI 2008",
            "10.1145/1357054.1357072",
            "工作时被打断后，人们会加快节奏来补偿，任务似乎仍能按时完成，但压力、挫败感与时间紧迫感显著上升。"
        ),
        Reference(
            "Kushlev K, Proulx J, Dunn EW.", 2016,
            "\"Silence Your Phones\": Smartphone Notifications Increase Inattention and Hyperactivity Symptoms",
            "Proceedings of CHI 2016",
            "10.1145/2858036.2858356",
            "持续接收通知会提高注意力不集中与多动症状评分；关闭通知可改善专注与情绪。"
        ),
        Reference(
            "Orben A, Przybylski AK.", 2019,
            "The association between adolescent well-being and digital technology use",
            "Nature Human Behaviour, 3:173–182",
            "10.1038/s41562-018-0506-1",
            "屏幕时间与幸福感的关联整体很小且呈非线性；真正的影响更多来自它挤占了睡眠、运动与面对面社交。"
        ),
        Reference(
            "Hunt MG, et al.", 2018,
            "No More FOMO: Limiting Social Media Decreases Loneliness and Depression",
            "Journal of Social and Clinical Psychology, 37(10):751–768",
            "10.1521/jscp.2018.37.10.751",
            "把社交媒体限制在每天 30 分钟、持续三周，可显著降低孤独感与抑郁症状。"
        ),
        Reference(
            "Allcott H, et al.", 2020,
            "The Welfare Effects of Social Media",
            "American Economic Review, 110(3):629–676",
            "10.1257/aer.20190658",
            "停用社交媒体四周可提升主观幸福感、减少政治极化，并增加与家人相处的时间。"
        ),
        Reference(
            "LeBourgeois MK, et al.", 2017,
            "Digital Media and Sleep in Childhood and Adolescence",
            "Pediatrics, 140(Suppl 2):S92–S96",
            "10.1542/peds.2016-1758J",
            "屏幕媒介通过延迟就寝、提升生理唤醒与光照抑制褪黑素三条路径损害睡眠。"
        )
    )
}
