package com.screenrhythm.app.music

import android.content.Context
import com.screenrhythm.app.ai.LlmClient
import com.screenrhythm.app.ai.TrackPrompt
import com.screenrhythm.app.data.AppSettings
import com.screenrhythm.app.net.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import kotlin.math.abs

data class MusicGenre(
    val id: String,
    val label: String,
    val query: String,
    val mood: String
)

object MusicGenres {
    val ALL: List<MusicGenre> = listOf(
        MusicGenre("ambient", "环境", "ambient instrumental", "misty-forest"),
        MusicGenre("piano", "钢琴", "piano instrumental", "quiet-lake"),
        MusicGenre("acoustic", "原声", "acoustic guitar instrumental", "country-road"),
        MusicGenre("jazz", "爵士", "jazz", "night-city"),
        MusicGenre("classical", "古典", "classical", "alpine-sunrise"),
        MusicGenre("electronic", "电子", "electronic", "neon-skyline"),
        MusicGenre("folk", "民谣", "folk acoustic", "countryside"),
        MusicGenre("pop", "流行", "pop hits", "sunset-beach"),
        MusicGenre("rock", "摇滚", "rock", "desert-highway"),
        MusicGenre("lofi", "Lo-fi", "lofi chill", "rainy-window")
    )

    fun byId(id: String): MusicGenre? = ALL.firstOrNull { it.id == id }
}

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val audioUrl: String,
    val artworkUrl: String?,
    val genreId: String,
    val genreLabel: String,
    val mood: String,
    val note: String = "",
    val isFull: Boolean = false,
    val durationSec: Int = 0,
    val sourceLabel: String = "iTunes 试听",
    val licenseUrl: String? = null,
    val sourceUrl: String? = null
) {
    val sceneryUrl: String
        get() = "https://picsum.photos/seed/$mood/1080/1920"
}

data class Playlist(
    val date: String,
    val tracks: List<Track>,
    val genres: List<String>,
    val generatedAt: Long
) {
    val fullSongs: Boolean get() = tracks.isNotEmpty() && tracks.all { it.isFull }
}

/**
 * 歌单来源：
 * 1. 配置了 Jamendo Client ID → Jamendo CC 授权完整歌曲（可完整播放，需署名）；
 * 2. 否则 → iTunes Search 的 30 秒公开试听。
 * 每首歌会附带一句"听歌手记"：优先大模型生成，失败则用本地文艺模板兜底。
 */
class MusicRepository(
    context: Context,
    private val http: HttpClient = HttpClient()
) {
    private val cacheDir = File(context.filesDir, "cache").apply { mkdirs() }

    fun cached(date: String): Playlist? {
        val file = File(cacheDir, "playlist-v3-$date.json")
        if (!file.exists()) return null
        val playlist = runCatching { fromJson(JSONObject(file.readText())) }.getOrNull() ?: return null
        return playlist.takeIf { it.tracks.isNotEmpty() }
    }

    suspend fun load(date: String, settings: AppSettings, force: Boolean): Playlist {
        if (!force) cached(date)?.let { return it }

        val genres = settings.musicGenres.mapNotNull { MusicGenres.byId(it) }
            .ifEmpty { MusicGenres.ALL.take(2) }
            .take(3)
        val perGenre = if (genres.size == 1) 10 else 4

        val fullTracks = coroutineScope {
            val audius = async(Dispatchers.IO) {
                runCatching { fetchAudius(genres, perGenre) }.getOrDefault(emptyList())
            }
            val jamendo = async(Dispatchers.IO) {
                if (settings.jamendoClientId.isBlank()) {
                    emptyList()
                } else {
                    runCatching {
                        fetchJamendo(settings.jamendoClientId, genres, perGenre)
                    }.getOrDefault(emptyList())
                }
            }
            interleave(listOf(audius.await(), jamendo.await()), 10)
        }

        var tracks = fullTracks
        if (tracks.size < 6) {
            val previews = runCatching { fetchItunes(genres, perGenre) }.getOrDefault(emptyList())
            val existing = tracks.map { it.title.lowercase() + "|" + it.artist.lowercase() }.toSet()
            val extra = previews.filter {
                (it.title.lowercase() + "|" + it.artist.lowercase()) !in existing
            }
            tracks = (tracks + extra).take(10)
        }
        if (tracks.isEmpty()) {
            throw IllegalStateException("暂时没有取到曲目，请检查网络或稍后重试")
        }

        val notes = if (settings.llmEnabled && settings.llmApiKey.isNotBlank()) {
            val prompts = tracks.take(10).map {
                TrackPrompt(it.id, it.title, it.artist, it.genreLabel)
            }
            runCatching { LlmClient(settings, http).describeTracks(prompts) }
                .getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        val withNotes = tracks.take(10).map { track ->
            track.copy(note = notes[track.id] ?: fallbackNote(track))
        }

        val playlist = Playlist(
            date = date,
            tracks = withNotes,
            genres = genres.map { it.id },
            generatedAt = System.currentTimeMillis()
        )
        save(date, playlist)
        return playlist
    }

    /** 多源结果按来源轮流取，避免整屏都是同一家。 */
    private fun interleave(groups: List<List<Track>>, limit: Int): List<Track> {
        val out = mutableListOf<Track>()
        val seen = mutableSetOf<String>()
        var index = 0
        while (out.size < limit && groups.any { index < it.size }) {
            for (group in groups) {
                if (out.size >= limit) break
                val track = group.getOrNull(index) ?: continue
                val key = track.title.lowercase() + "|" + track.artist.lowercase()
                if (!seen.add(key)) continue
                out.add(track)
            }
            index++
        }
        return out
    }

    /** Audius 公开 API：免 Key、完整曲目，覆盖大量独立音乐人。 */
    private fun fetchAudius(genres: List<MusicGenre>, perGenre: Int): List<Track> {
        val out = mutableListOf<Track>()
        val seen = mutableSetOf<String>()
        for (genre in genres) {
            val query = URLEncoder.encode(genre.id, "UTF-8")
            val url = "https://api.audius.co/v1/tracks/search?query=$query" +
                "&limit=${perGenre + 6}&app_name=ScreenRhythm"
            val response = runCatching { http.get(url, timeoutMs = 18_000) }.getOrNull() ?: continue
            if (response.code !in 200..299) continue
            val data = runCatching {
                JSONObject(response.body).optJSONArray("data") ?: JSONArray()
            }.getOrNull() ?: continue

            var added = 0
            for (i in 0 until data.length()) {
                if (added >= perGenre) break
                val item = data.optJSONObject(i) ?: continue
                if (!item.optBoolean("is_streamable")) continue
                if (item.optBoolean("is_stream_gated")) continue
                if (!item.optBoolean("is_available", true)) continue
                val duration = item.optInt("duration", 0)
                if (duration < 60 || duration > 1200) continue
                val id = item.optString("id")
                if (id.isBlank() || !seen.add("aud-$id")) continue

                val artworkObject = item.optJSONObject("artwork")
                val artwork = artworkObject?.optString("1000x1000")
                    ?.takeIf { it.isNotBlank() }
                    ?: artworkObject?.optString("480x480")?.takeIf { it.isNotBlank() }
                val artist = item.optJSONObject("user")?.optString("name")
                    ?.takeIf { it.isNotBlank() } ?: "Audius 艺术家"
                val permalink = item.optString("permalink").takeIf { it.isNotBlank() }

                out.add(
                    Track(
                        id = "aud-$id",
                        title = item.optString("title", "未知曲目"),
                        artist = artist,
                        audioUrl = "https://api.audius.co/v1/tracks/" +
                            URLEncoder.encode(id, "UTF-8") +
                            "/stream?app_name=ScreenRhythm",
                        artworkUrl = artwork,
                        genreId = genre.id,
                        genreLabel = genre.label,
                        mood = genre.mood,
                        isFull = true,
                        durationSec = duration,
                        sourceLabel = "Audius",
                        sourceUrl = permalink?.let { "https://audius.co$it" }
                    )
                )
                added++
            }
        }
        return out
    }

    private fun fetchJamendo(
        clientId: String,
        genres: List<MusicGenre>,
        perGenre: Int
    ): List<Track> {
        val out = mutableListOf<Track>()
        val seen = mutableSetOf<String>()
        for (genre in genres) {
            val url = "https://api.jamendo.com/v3.0/tracks/?client_id=" +
                URLEncoder.encode(clientId, "UTF-8") +
                "&format=json&limit=${perGenre + 6}&tags=${URLEncoder.encode(genre.id, "UTF-8")}" +
                "&audioformat=mp32&include=musicinfo"
            val response = runCatching { http.get(url, timeoutMs = 20_000) }.getOrNull() ?: continue
            if (response.code !in 200..299) continue
            val results = runCatching {
                JSONObject(response.body).optJSONArray("results") ?: JSONArray()
            }.getOrNull() ?: continue

            for (i in 0 until results.length()) {
                if (out.count { it.genreId == genre.id } >= perGenre) break
                val item = results.optJSONObject(i) ?: continue
                val audio = item.optString("audio")
                if (audio.isBlank()) continue
                val duration = item.optInt("duration", 0)
                if (duration < 45) continue
                val id = "jam-" + item.optString("id")
                if (id == "jam-" || !seen.add(id)) continue
                val image = item.optString("image").takeIf { it.isNotBlank() }
                out.add(
                    Track(
                        id = id,
                        title = item.optString("name", "未知曲目"),
                        artist = item.optString("artist_name", "未知艺术家"),
                        audioUrl = audio,
                        artworkUrl = image,
                        genreId = genre.id,
                        genreLabel = genre.label,
                        mood = genre.mood,
                        isFull = true,
                        durationSec = duration,
                        sourceLabel = "Jamendo · CC",
                        licenseUrl = item.optString("license_ccurl").takeIf { it.isNotBlank() },
                        sourceUrl = item.optString("shareurl").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
        return out
    }

    private fun fetchItunes(genres: List<MusicGenre>, perGenre: Int): List<Track> {
        val out = mutableListOf<Track>()
        val seen = mutableSetOf<String>()
        for (genre in genres) {
            val query = URLEncoder.encode(genre.query, "UTF-8")
            val url = "https://itunes.apple.com/search?term=$query&media=music&entity=song" +
                "&limit=${perGenre + 4}&country=us"
            val response = runCatching { http.get(url, timeoutMs = 20_000) }.getOrNull() ?: continue
            if (response.code !in 200..299) continue
            val results = runCatching {
                JSONObject(response.body).optJSONArray("results") ?: JSONArray()
            }.getOrNull() ?: continue

            for (i in 0 until results.length()) {
                if (out.count { it.genreId == genre.id } >= perGenre) break
                val item = results.optJSONObject(i) ?: continue
                if (item.optString("kind") != "song") continue
                val preview = item.optString("previewUrl")
                if (preview.isBlank()) continue
                val id = item.optString("trackId")
                if (id.isBlank() || !seen.add(id)) continue
                val artwork = item.optString("artworkUrl100")
                    .takeIf { it.isNotBlank() }
                    ?.replace("100x100", "600x600")
                out.add(
                    Track(
                        id = id,
                        title = item.optString("trackName", "未知曲目"),
                        artist = item.optString("artistName", "未知艺术家"),
                        audioUrl = preview,
                        artworkUrl = artwork,
                        genreId = genre.id,
                        genreLabel = genre.label,
                        mood = genre.mood,
                        isFull = false,
                        durationSec = 30,
                        sourceLabel = "iTunes 试听",
                        sourceUrl = item.optString("trackViewUrl").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
        return out
    }

    private fun fallbackNote(track: Track): String {
        val lines = when (track.genreId) {
            "ambient" -> listOf(
                "像清晨的雾从湖面慢慢退去，世界只剩下呼吸和很远的水声。",
                "把灯关小一点，让声音像月光一样铺在地板上。"
            )

            "piano" -> listOf(
                "琴键落下像雨点在窗台，轻轻把一天的棱角磨圆。",
                "适合在回家的末班车上听，车窗外的灯一盏一盏往后退。"
            )

            "acoustic" -> listOf(
                "木吉他的纤维里藏着午后阳光，脚步会不自觉地慢下来。",
                "像旧木桌上的一杯温水，不惊艳，却刚好接住疲惫。"
            )

            "jazz" -> listOf(
                "夜色被萨克斯吹得很软，街灯在杯沿上晃了一下。",
                "像一间开到很晚的小酒馆，陌生人也可以交换一个点头。"
            )

            "classical" -> listOf(
                "弦乐像山脊上的风，辽阔，却不急着抵达。",
                "把心放回胸腔最安静的位置，听一段旧时光慢慢展开。"
            )

            "electronic" -> listOf(
                "霓虹在雨里化成一条河，鼓点是城市不肯睡的心跳。",
                "像凌晨的高架桥，风很大，前方还有很多灯。"
            )

            "folk" -> listOf(
                "像老路上的尘土和炊烟，唱着唱着就想起了很远的人。",
                "一把琴、一段路，把说不出口的话都交给风。"
            )

            "pop" -> listOf(
                "副歌升起时，晚霞正好落在回家的路上。",
                "像夏天便利店的冷气，短暂，却让人愿意多站一会儿。"
            )

            "rock" -> listOf(
                "电吉他推开一扇门，风从旷野里直直灌进来。",
                "把音量再开大一点，让心里的灰尘被震落。"
            )

            "lofi" -> listOf(
                "雨声、旧唱片和一杯温掉的茶，时间在这里打了个盹。",
                "像深夜书桌前的台灯，不催你，只安静地陪着。"
            )

            else -> listOf("像一条没有目的地的路，走着走着，心就安静了。")
        }
        return lines[abs(track.id.hashCode()) % lines.size]
    }

    private fun save(date: String, playlist: Playlist) {
        runCatching {
            File(cacheDir, "playlist-v3-$date.json").writeText(toJson(playlist).toString())
        }
    }

    private fun toJson(playlist: Playlist): JSONObject = JSONObject().apply {
        put("date", playlist.date)
        put("genres", JSONArray(playlist.genres))
        put("generatedAt", playlist.generatedAt)
        put(
            "tracks",
            JSONArray().apply {
                playlist.tracks.forEach { track ->
                    put(
                        JSONObject().apply {
                            put("id", track.id)
                            put("title", track.title)
                            put("artist", track.artist)
                            put("audioUrl", track.audioUrl)
                            put("artworkUrl", track.artworkUrl ?: "")
                            put("genreId", track.genreId)
                            put("genreLabel", track.genreLabel)
                            put("mood", track.mood)
                            put("note", track.note)
                            put("isFull", track.isFull)
                            put("durationSec", track.durationSec)
                            put("sourceLabel", track.sourceLabel)
                            put("licenseUrl", track.licenseUrl ?: "")
                            put("sourceUrl", track.sourceUrl ?: "")
                        }
                    )
                }
            }
        )
    }

    private fun fromJson(obj: JSONObject): Playlist {
        val genres = mutableListOf<String>()
        obj.optJSONArray("genres")?.let { arr ->
            for (i in 0 until arr.length()) genres.add(arr.optString(i))
        }
        val tracks = mutableListOf<Track>()
        obj.optJSONArray("tracks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val audio = o.optString("audioUrl")
                if (audio.isBlank()) continue
                tracks.add(
                    Track(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        artist = o.optString("artist"),
                        audioUrl = audio,
                        artworkUrl = o.optString("artworkUrl").takeIf { it.isNotBlank() },
                        genreId = o.optString("genreId"),
                        genreLabel = o.optString("genreLabel"),
                        mood = o.optString("mood"),
                        note = o.optString("note"),
                        isFull = o.optBoolean("isFull"),
                        durationSec = o.optInt("durationSec"),
                        sourceLabel = o.optString("sourceLabel").ifBlank { "iTunes 试听" },
                        licenseUrl = o.optString("licenseUrl").takeIf { it.isNotBlank() },
                        sourceUrl = o.optString("sourceUrl").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
        return Playlist(
            date = obj.optString("date"),
            tracks = tracks,
            genres = genres,
            generatedAt = obj.optLong("generatedAt")
        )
    }
}
