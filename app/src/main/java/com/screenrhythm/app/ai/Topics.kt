package com.screenrhythm.app.ai

import com.screenrhythm.app.data.AppCategory
import com.screenrhythm.app.data.AppSettings
import com.screenrhythm.app.data.DayStats

data class Topic(
    val id: String,
    val label: String,
    val keywords: List<String>,
    val query: String
)

object Topics {
    val ALL: List<Topic> = listOf(
        Topic(
            "tech", "科技数码",
            listOf("手机", "芯片", "苹果", "华为", "小米", "电脑", "数码", "软件", "硬件", "系统", "相机"),
            "科技 数码"
        ),
        Topic(
            "ai", "人工智能",
            listOf("AI", "大模型", "人工智能", "算法", "机器人", "OpenAI", "DeepSeek", "智能体", "算力"),
            "人工智能 大模型"
        ),
        Topic(
            "game", "游戏",
            listOf("游戏", "主机", "Steam", "手游", "电竞", "原神", "王者荣耀", "任天堂", "PlayStation"),
            "游戏 电竞"
        ),
        Topic(
            "video", "影视娱乐",
            listOf("电影", "剧集", "综艺", "动漫", "B站", "视频", "票房", "导演", "演员"),
            "影视 娱乐"
        ),
        Topic(
            "society", "社会热点",
            listOf("社会", "政策", "教育", "城市", "公共", "就业", "人口", "法治"),
            "社会 热点"
        ),
        Topic(
            "business", "商业消费",
            listOf("消费", "电商", "品牌", "价格", "购物", "商业", "融资", "零售"),
            "商业 消费"
        ),
        Topic(
            "health", "健康睡眠",
            listOf("睡眠", "健康", "运动", "心理", "冥想", "作息", "焦虑", "压力"),
            "健康 睡眠"
        ),
        Topic(
            "music", "音乐",
            listOf("音乐", "歌单", "现场", "专辑", "乐队", "演唱会", "新歌"),
            "音乐"
        ),
        Topic(
            "reading", "阅读文化",
            listOf("阅读", "书", "文化", "历史", "写作", "文学", "书店"),
            "读书 文化"
        ),
        Topic(
            "sports", "体育",
            listOf("体育", "比赛", "足球", "篮球", "奥运", "网球", "联赛"),
            "体育"
        )
    )

    fun byId(id: String): Topic? = ALL.firstOrNull { it.id == id }
}

/** 用最近的应用使用结构推断兴趣；不读取任何应用内的具体内容。 */
object InterestProfiler {

    fun build(settings: AppSettings, recent: List<DayStats>): List<Topic> {
        val selected = settings.interests.mapNotNull { Topics.byId(it) }
        val scores = mutableMapOf<String, Double>()

        fun add(id: String, value: Double) {
            scores[id] = (scores[id] ?: 0.0) + value
        }

        val apps = recent.flatMap { it.apps }
            .groupBy { it.packageName }
            .map { (pkg, list) ->
                val minutes = list.sumOf { it.minutes }
                val label = list.firstOrNull()?.label ?: pkg
                val category = list.firstOrNull()?.category ?: AppCategory.OTHER
                Triple(label, category, minutes)
            }

        for ((label, category, minutes) in apps.sortedByDescending { it.third }.take(12)) {
            val weight = minutes / 60.0
            when (category) {
                AppCategory.SOCIAL -> {
                    add("society", weight * 1.2)
                    add("tech", weight * 0.4)
                }

                AppCategory.VIDEO -> {
                    add("video", weight)
                    add("tech", weight * 0.3)
                }

                AppCategory.GAME -> add("game", weight * 1.4)
                AppCategory.AUDIO -> add("music", weight * 1.2)
                AppCategory.READING -> {
                    add("reading", weight)
                    add("society", weight * 0.4)
                }

                AppCategory.PRODUCTIVITY -> {
                    add("ai", weight)
                    add("tech", weight * 0.6)
                }

                AppCategory.SHOPPING -> add("business", weight * 0.9)
                AppCategory.TOOL -> add("tech", weight * 0.3)
                else -> Unit
            }

            val lower = label.lowercase()
            when {
                lower.contains("bilibili") || lower.contains("哔哩") || lower.contains("youku") ||
                    lower.contains("腾讯视频") || lower.contains("netflix") -> add("video", weight * 1.5)

                lower.contains("知乎") -> add("reading", weight)
                lower.contains("读书") || lower.contains("kindle") -> add("reading", weight * 1.4)
                lower.contains("王者") || lower.contains("原神") || lower.contains("steam") ->
                    add("game", weight * 1.5)

                lower.contains("淘宝") || lower.contains("京东") || lower.contains("拼多多") ->
                    add("business", weight * 1.2)

                lower.contains("网易云") || lower.contains("qq音乐") || lower.contains("spotify") ||
                    lower.contains("酷狗") -> add("music", weight * 1.5)

                lower.contains("chatgpt") || lower.contains("claude") || lower.contains("deepseek") ||
                    lower.contains("copilot") -> add("ai", weight * 1.5)

                lower.contains("微信") || lower.contains("telegram") || lower.contains("qq") ->
                    add("society", weight * 0.5)
            }
        }

        val sleeps = recent.mapNotNull { it.sleep }
        if (sleeps.isNotEmpty()) {
            val shortNights = sleeps.count { it.durationMinutes < settings.sleepGoalMinutes - 45 }
            if (shortNights >= 2 || sleeps.any { it.durationMinutes < 360 }) {
                add("health", 40.0)
            }
        }

        val inferred = scores.entries
            .sortedByDescending { it.value }
            .mapNotNull { Topics.byId(it.key) }

        val merged = (selected + inferred).distinctBy { it.id }
        return if (merged.isEmpty()) {
            listOfNotNull(Topics.byId("tech"), Topics.byId("ai"), Topics.byId("health"))
        } else {
            merged.take(4)
        }
    }
}
