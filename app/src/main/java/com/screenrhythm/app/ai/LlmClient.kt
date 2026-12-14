package com.screenrhythm.app.ai

import com.screenrhythm.app.data.AiUsageStore
import com.screenrhythm.app.data.AppSettings
import com.screenrhythm.app.net.HttpClient
import org.json.JSONArray
import org.json.JSONObject

data class LlmPick(val id: Int, val reason: String)

data class LlmReply(
    val content: String,
    val promptTokens: Int,
    val completionTokens: Int
)

data class TrackPrompt(
    val id: String,
    val title: String,
    val artist: String,
    val genre: String
)

/**
 * OpenAI 兼容的 Chat Completions 客户端。
 * 只负责"排序 + 写理由"，新闻事实始终来自 RSS 候选，避免模型编造新闻。
 */
class LlmClient(
    private val settings: AppSettings,
    private val http: HttpClient = HttpClient()
) {
    private fun endpoint(): String {
        val base = settings.llmBaseUrl.trim().trimEnd('/')
        return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    }

    suspend fun chat(system: String, user: String, maxTokens: Int = 700): LlmReply {
        val body = JSONObject().apply {
            put("model", settings.llmModel.ifBlank { "gpt-4o-mini" })
            put("temperature", 0.4)
            put("max_tokens", maxTokens)
            put(
                "messages",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("role", "system")
                            put("content", system)
                        }
                    )
                    put(
                        JSONObject().apply {
                            put("role", "user")
                            put("content", user)
                        }
                    )
                }
            )
        }

        val headers = mutableMapOf<String, String>()
        if (settings.llmApiKey.isNotBlank()) {
            headers["Authorization"] = "Bearer ${settings.llmApiKey}"
        }

        val response = http.postJson(endpoint(), body.toString(), headers, timeoutMs = 60_000)
        if (response.code !in 200..299) {
            throw IllegalStateException(
                "AI 接口返回 ${response.code}：${response.body.take(180).replace("\n", " ")}"
            )
        }

        val json = runCatching { JSONObject(response.body) }.getOrNull()
            ?: throw IllegalStateException("AI 返回格式不正确，请确认接口兼容 OpenAI Chat Completions")
        val content = json
            .optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")

        if (content.isNullOrBlank()) {
            throw IllegalStateException("AI 返回格式不正确，请确认接口兼容 OpenAI Chat Completions")
        }

        val usage = json.optJSONObject("usage")
        val promptTokens = usage?.optInt("prompt_tokens", 0) ?: 0
        val completionTokens = usage?.optInt("completion_tokens", 0) ?: 0
        AiUsageStore.record(settings.llmModel, promptTokens, completionTokens)

        return LlmReply(content.trim(), promptTokens, completionTokens)
    }

    suspend fun test(): String = chat(
        system = "你是一个连通性测试助手。",
        user = "只回复两个字：正常",
        maxTokens = 20
    ).content

    suspend fun describeTracks(prompts: List<TrackPrompt>): Map<String, String> {
        if (prompts.isEmpty()) return emptyMap()

        val system = "你是音乐编辑。写温暖、克制、有画面感的中文短句，不编造歌词或歌手经历。"
        val user = buildString {
            appendLine("请为下面每首歌写一句 20-40 字的「听歌手记」，体现歌曲气质；不要用「这首歌」开头。")
            appendLine("只输出 JSON 数组，形如 [{\"id\":1,\"note\":\"...\"}]，不要输出其他文字。")
            appendLine("曲目：")
            prompts.take(10).forEachIndexed { index, prompt ->
                appendLine("[${index + 1}] ${prompt.title}｜${prompt.artist}｜${prompt.genre}")
            }
        }

        val raw = chat(system, user, maxTokens = 900).content
        val jsonText = extractJsonArray(raw) ?: return emptyMap()
        val array = runCatching { JSONArray(jsonText) }.getOrNull() ?: return emptyMap()

        val notes = mutableMapOf<String, String>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val index = item.optInt("id", -1)
            val note = item.optString("note", "").trim()
            val prompt = prompts.getOrNull(index - 1) ?: continue
            if (note.isNotEmpty()) {
                val cleaned = note
                    .replace(Regex("^第\\s*\\d+\\s*[首段]?\\s*[：:]\\s*"), "")
                    .replace(Regex("^[*\\-\\s]+"), "")
                    .trim()
                if (cleaned.isNotEmpty()) notes[prompt.id] = cleaned.take(90)
            }
        }
        return notes
    }

    suspend fun pickNews(topics: List<String>, candidates: List<String>): List<LlmPick> {        if (candidates.isEmpty()) return emptyList()

        val system = "你是中文新闻编辑。只能从给定候选里挑选，不得编造候选之外的新闻。"
        val user = buildString {
            appendLine("用户关注领域：${topics.joinToString("、")}")
            appendLine("请从下面候选新闻中挑选 5-6 条最可能让该用户感兴趣的，并为每条写一句不超过 40 字的推荐理由。")
            appendLine("输出严格的 JSON 数组，形如 [{\"id\":1,\"reason\":\"...\"}]，不要输出 JSON 以外的文字。")
            appendLine("候选：")
            candidates.forEachIndexed { index, candidate ->
                appendLine("[${index + 1}] $candidate")
            }
        }

        val raw = chat(system, user, maxTokens = 900).content
        val jsonText = extractJsonArray(raw) ?: return emptyList()
        val array = runCatching { JSONArray(jsonText) }.getOrNull() ?: return emptyList()

        val picks = mutableListOf<LlmPick>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val id = item.optInt("id", -1)
            val reason = item.optString("reason", "").trim()
            if (id in 1..candidates.size && reason.isNotEmpty()) {
                picks.add(LlmPick(id, reason.take(120)))
            }
        }
        return picks.distinctBy { it.id }
    }

    private fun extractJsonArray(text: String): String? {
        val start = text.indexOf('[')
        val end = text.lastIndexOf(']')
        if (start < 0 || end <= start) return null
        return text.substring(start, end + 1)
    }
}
