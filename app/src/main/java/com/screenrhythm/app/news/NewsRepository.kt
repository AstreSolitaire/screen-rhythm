package com.screenrhythm.app.news

import android.content.Context
import android.util.Xml
import com.screenrhythm.app.ai.LlmClient
import com.screenrhythm.app.ai.Topic
import com.screenrhythm.app.data.AppSettings
import com.screenrhythm.app.net.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs

data class NewsItem(
    val id: Int,
    val title: String,
    val link: String,
    val source: String,
    val summary: String,
    val publishedAt: Long,
    val topics: List<String>,
    val reason: String? = null
)

data class NewsDigest(
    val date: String,
    val items: List<NewsItem>,
    val topics: List<String>,
    val aiUsed: Boolean,
    val generatedAt: Long
)

data class NewsCandidate(
    val title: String,
    val link: String,
    val source: String,
    val summary: String,
    val publishedAt: Long,
    val topics: List<String> = emptyList(),
    val score: Double = 0.0
)

/**
 * 从公开 RSS 抓取候选新闻，按兴趣做本地排序；配置大模型后，
 * 由模型只对候选做挑选与写推荐理由（不允许编造新闻）。
 */
class NewsRepository(
    context: Context,
    private val http: HttpClient = HttpClient()
) {
    private val cacheDir = File(context.filesDir, "cache").apply { mkdirs() }

    fun cached(date: String): NewsDigest? {
        val file = File(cacheDir, "news-$date.json")
        if (!file.exists()) return null
        return runCatching { fromJson(JSONObject(file.readText())) }.getOrNull()
    }

    suspend fun load(
        date: String,
        settings: AppSettings,
        topics: List<Topic>,
        force: Boolean
    ): NewsDigest {
        if (!force) cached(date)?.let { return it }

        val feeds = settings.newsFeeds.lines()
            .map { it.trim() }
            .filter { it.startsWith("http") }
        if (feeds.isEmpty()) throw IllegalStateException("没有配置新闻源")

        val candidates = fetchFeeds(feeds, topics)
        if (candidates.isEmpty()) throw IllegalStateException("新闻源暂时没有返回内容，稍后再试")

        val ranked = rank(candidates, topics)
        val fresh = ranked.filter {
            it.publishedAt == 0L || nowMillis() - it.publishedAt < 36 * 3_600_000L
        }
        val pool = if (fresh.size >= 6) fresh else ranked
        val selected = diversify(pool, 6)
        var aiUsed = false
        var items: List<NewsItem> = emptyList()

        if (settings.llmEnabled && settings.llmApiKey.isNotBlank()) {
            val shortlist = pool.take(24)
            val picks = runCatching {
                LlmClient(settings, http).pickNews(
                    topics.map { it.label },
                    shortlist.map { "${it.title}｜${it.source}｜${it.summary.take(70)}" }
                )
            }.getOrDefault(emptyList())

            if (picks.size >= 4) {
                aiUsed = true
                items = picks.take(6).mapNotNull { pick ->
                    shortlist.getOrNull(pick.id - 1)?.toItem(pick.reason)
                }
            }
        }

        if (items.isEmpty()) {
            items = selected.map { it.toItem(null) }
        } else if (items.size < 5) {
            val existing = items.map { it.link }.toSet()
            items = (items + selected.filter { it.link !in existing }.map { it.toItem(null) })
                .take(6)
        }

        val digest = NewsDigest(
            date = date,
            items = items,
            topics = topics.map { it.label },
            aiUsed = aiUsed,
            generatedAt = System.currentTimeMillis()
        )
        save(date, digest)
        return digest
    }

    private suspend fun fetchFeeds(
        feeds: List<String>,
        topics: List<Topic>
    ): List<NewsCandidate> = coroutineScope {
        feeds.take(6).map { feed ->
            async(Dispatchers.IO) {
                runCatching {
                    val response = http.get(feed, timeoutMs = 15_000)
                    if (response.code !in 200..299) emptyList()
                    else parseFeed(response.body, feed, topics)
                }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten()
    }

    private fun parseFeed(xml: String, feedUrl: String, topics: List<Topic>): List<NewsCandidate> {
        if (!xml.contains("<rss", true) && !xml.contains("<feed", true)) return emptyList()

        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        val out = mutableListOf<NewsCandidate>()
        var channelTitle = ""
        var inItem = false
        var title = ""
        var link = ""
        var description = ""
        var published = 0L

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name.lowercase(Locale.ROOT)) {
                    "item", "entry" -> {
                        inItem = true
                        title = ""
                        link = ""
                        description = ""
                        published = 0L
                    }

                    "title" -> {
                        val text = parser.nextText().trim()
                        if (inItem) title = text else channelTitle = text
                    }

                    "link" -> if (inItem) {
                        val href = parser.getAttributeValue(null, "href")
                        link = if (!href.isNullOrBlank()) href.trim() else parser.nextText().trim()
                    }

                    "description", "summary", "encoded" -> if (inItem) {
                        description = clean(parser.nextText())
                    }

                    "pubdate", "published", "updated" -> if (inItem) {
                        published = parseDate(parser.nextText())
                    }
                }
            } else if (event == XmlPullParser.END_TAG) {
                val name = parser.name.lowercase(Locale.ROOT)
                if (inItem && (name == "item" || name == "entry")) {
                    if (title.isNotBlank() && link.isNotBlank()) {
                        val source = clean(channelTitle).ifBlank { hostOf(feedUrl) }
                        val summary = clean(description)
                        out.add(
                            NewsCandidate(
                                title = clean(title).take(160),
                                link = link,
                                source = source,
                                summary = if (summary.length > 260) summary.take(260) + "…" else summary,
                                publishedAt = published,
                                topics = matchTopics(title + " " + summary, topics)
                            )
                        )
                    }
                    inItem = false
                }
            }
            event = parser.next()
        }
        return out
    }

    private fun matchTopics(haystack: String, topics: List<Topic>): List<String> =
        topics.filter { topic ->
            topic.keywords.any { haystack.contains(it, ignoreCase = true) }
        }.map { it.label }

    private fun rank(candidates: List<NewsCandidate>, topics: List<Topic>): List<NewsCandidate> {
        val now = System.currentTimeMillis()
        val seen = mutableSetOf<String>()
        return candidates
            .filter { seen.add(it.title.lowercase(Locale.ROOT).take(70)) }
            .map { candidate ->
                val haystack = candidate.title + " " + candidate.summary
                var score = 0.0
                topics.forEachIndexed { index, topic ->
                    val matches = topic.keywords.count { haystack.contains(it, ignoreCase = true) }
                    score += matches * (6.0 - index)
                }
                val ageHours = if (candidate.publishedAt > 0) {
                    abs(now - candidate.publishedAt) / 3_600_000.0
                } else {
                    48.0
                }
                score += (24.0 - ageHours.coerceIn(0.0, 24.0)) / 12.0
                candidate.copy(
                    topics = matchTopics(haystack, topics),
                    score = score
                )
            }
            .sortedWith(
                compareByDescending<NewsCandidate> { it.score }
                    .thenByDescending { it.publishedAt }
            )
    }

    /** 同一来源最多 2 条，避免整屏都是同一家媒体。 */
    private fun diversify(sorted: List<NewsCandidate>, limit: Int): List<NewsCandidate> {
        val result = mutableListOf<NewsCandidate>()
        val perSource = mutableMapOf<String, Int>()
        for (candidate in sorted) {
            if (result.size >= limit) break
            val count = perSource[candidate.source] ?: 0
            if (count >= 2) continue
            result.add(candidate)
            perSource[candidate.source] = count + 1
        }
        if (result.size < limit) {
            for (candidate in sorted) {
                if (result.size >= limit) break
                if (result.none { it.link == candidate.link }) result.add(candidate)
            }
        }
        return result
    }

    private fun clean(raw: String): String {
        val noTags = raw
            .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<[^>]+>"), " ")
        val named = noTags
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&middot;", "·")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
            .replace("&lsquo;", "‘")
            .replace("&rsquo;", "’")
        val decimal = Regex("&#(\\d+);").replace(named) { match ->
            match.groupValues[1].toIntOrNull()?.let {
                runCatching { String(Character.toChars(it)) }.getOrDefault("")
            } ?: ""
        }
        val hex = Regex("&#x([0-9a-fA-F]+);").replace(decimal) { match ->
            match.groupValues[1].toIntOrNull(16)?.let {
                runCatching { String(Character.toChars(it)) }.getOrDefault("")
            } ?: ""
        }
        return hex.replace(Regex("\\s+"), " ").trim()
    }

    private fun nowMillis(): Long = System.currentTimeMillis()

    private fun parseDate(raw: String): Long {
        val value = raw.trim()
        if (value.isEmpty()) return 0L
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd HH:mm:ss"
        )
        for (pattern in patterns) {
            runCatching {
                SimpleDateFormat(pattern, Locale.ENGLISH).parse(value)?.time
            }.getOrNull()?.let { return it }
        }
        return 0L
    }

    private fun hostOf(url: String): String =
        runCatching { URI(url).host ?: url }.getOrDefault(url)

    private fun save(date: String, digest: NewsDigest) {
        runCatching {
            File(cacheDir, "news-$date.json").writeText(toJson(digest).toString())
        }
    }

    private fun toJson(digest: NewsDigest): JSONObject = JSONObject().apply {
        put("date", digest.date)
        put("topics", JSONArray(digest.topics))
        put("aiUsed", digest.aiUsed)
        put("generatedAt", digest.generatedAt)
        put(
            "items",
            JSONArray().apply {
                digest.items.forEach { item ->
                    put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("title", item.title)
                            put("link", item.link)
                            put("source", item.source)
                            put("summary", item.summary)
                            put("publishedAt", item.publishedAt)
                            put("topics", JSONArray(item.topics))
                            put("reason", item.reason ?: "")
                        }
                    )
                }
            }
        )
    }

    private fun fromJson(obj: JSONObject): NewsDigest {
        val topics = mutableListOf<String>()
        obj.optJSONArray("topics")?.let { arr ->
            for (i in 0 until arr.length()) topics.add(arr.optString(i))
        }
        val items = mutableListOf<NewsItem>()
        obj.optJSONArray("items")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val itemTopics = mutableListOf<String>()
                o.optJSONArray("topics")?.let { t ->
                    for (j in 0 until t.length()) itemTopics.add(t.optString(j))
                }
                items.add(
                    NewsItem(
                        id = o.optInt("id", i + 1),
                        title = o.optString("title"),
                        link = o.optString("link"),
                        source = o.optString("source"),
                        summary = o.optString("summary"),
                        publishedAt = o.optLong("publishedAt"),
                        topics = itemTopics,
                        reason = o.optString("reason").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
        return NewsDigest(
            date = obj.optString("date"),
            items = items,
            topics = topics,
            aiUsed = obj.optBoolean("aiUsed"),
            generatedAt = obj.optLong("generatedAt")
        )
    }

    private fun NewsCandidate.toItem(reason: String?) = NewsItem(
        id = 0,
        title = title,
        link = link,
        source = source,
        summary = summary,
        publishedAt = publishedAt,
        topics = topics,
        reason = reason
    )
}
