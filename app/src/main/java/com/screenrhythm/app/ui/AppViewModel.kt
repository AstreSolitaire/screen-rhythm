package com.screenrhythm.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.screenrhythm.app.ai.InterestProfiler
import com.screenrhythm.app.ai.LlmClient
import com.screenrhythm.app.ai.Topic
import com.screenrhythm.app.analysis.DailyAnalyzer
import com.screenrhythm.app.analysis.WeeklyAnalyzer
import com.screenrhythm.app.data.AiUsageStore
import com.screenrhythm.app.data.AppCategory
import com.screenrhythm.app.data.AppSettings
import com.screenrhythm.app.data.DailyReport
import com.screenrhythm.app.data.DayStats
import com.screenrhythm.app.data.MobilePolicy
import com.screenrhythm.app.data.NetworkConsentStore
import com.screenrhythm.app.data.SettingsStore
import com.screenrhythm.app.data.UsageRepository
import com.screenrhythm.app.data.WeeklyReport
import com.screenrhythm.app.music.MusicPlayer
import com.screenrhythm.app.music.MusicRepository
import com.screenrhythm.app.music.Playlist
import com.screenrhythm.app.music.Track
import com.screenrhythm.app.net.NetKind
import com.screenrhythm.app.net.NetworkDecision
import com.screenrhythm.app.net.NetworkPolicy
import com.screenrhythm.app.net.NetworkSnapshot
import com.screenrhythm.app.news.NewsDigest
import com.screenrhythm.app.news.NewsRepository
import com.screenrhythm.app.work.Notifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

data class UiState(
    val loading: Boolean = true,
    val hasAccess: Boolean = false,
    val today: DailyReport? = null,
    val dailyReports: List<DailyReport> = emptyList(),
    val weeklyReports: List<WeeklyReport> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val network: NetworkSnapshot = NetworkSnapshot(
        NetKind.NONE, false, NetworkDecision.BLOCKED, true, MobilePolicy.ASK_DAILY
    ),
    val consentFeature: String? = null,
    val profileTopics: List<Topic> = emptyList(),
    val news: NewsDigest? = null,
    val newsLoading: Boolean = false,
    val newsError: String? = null,
    val playlist: Playlist? = null,
    val playlistLoading: Boolean = false,
    val playlistError: String? = null,
    val llmTest: String? = null,
    val llmTestRunning: Boolean = false
)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = UsageRepository(app)
    private val settingsStore = SettingsStore(app)
    private val consentStore = NetworkConsentStore(app)
    private val networkPolicy = NetworkPolicy(app, settingsStore, consentStore)
    private val newsRepo = NewsRepository(app)
    private val musicRepo = MusicRepository(app)

    val musicPlayer = MusicPlayer(app)

    var playingTrack by mutableStateOf<Track?>(null)
        private set

    var state by mutableStateOf(UiState())
        private set

    private var recentStats: List<DayStats> = emptyList()

    init {
        loadCachedDiscovery()
        refresh()
    }

    fun refresh() {
        val previous = state
        viewModelScope.launch {
            if (!previous.loading) state = state.copy(loading = true)
            val loaded = withContext(Dispatchers.IO) { loadAll(previous) }
            state = loaded.copy(network = networkPolicy.snapshot(loaded.settings))
        }
    }

    fun updateSettings(settings: AppSettings) {
        settingsStore.save(settings)
        state = state.copy(settings = settings, network = networkPolicy.snapshot(settings))
        refresh()
    }

    /** 文本输入等高频修改：只保存，不重算 35 天统计。 */
    fun updateSettingsQuiet(settings: AppSettings) {
        settingsStore.save(settings)
        state = state.copy(settings = settings, network = networkPolicy.snapshot(settings))
    }

    fun setCategory(packageName: String, category: AppCategory) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.setCategory(packageName, category) }
            refresh()
        }
    }

    fun clearData() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repo.clearAll()
                AiUsageStore.clear()
            }
            refresh()
        }
    }

    /** 手动补生成昨天的报告，并走一次通知。 */
    fun generateYesterdayNow() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val settings = settingsStore.load()
                val yesterday = LocalDate.now().minusDays(1)
                val report = repo.statsFor(yesterday, force = true)
                    ?.let { DailyAnalyzer.build(it, settings) }
                if (report != null && report.stats.hasData) {
                    Notifier.showDailyReport(getApplication(), report)
                }
            }
            refresh()
        }
    }

    fun reportFor(date: String): DailyReport? =
        state.dailyReports.firstOrNull { it.stats.date == date }

    // ---------------- 发现：新闻与歌单 ----------------

    fun ensureDiscovery() {
        val settings = settingsStore.load()
        val topics = InterestProfiler.build(settings, recentStats)
        val date = LocalDate.now().toString()
        val snapshot = networkPolicy.snapshot(settings)

        state = state.copy(
            profileTopics = topics,
            network = snapshot,
            news = state.news ?: newsRepo.cached(date),
            playlist = state.playlist ?: musicRepo.cached(date)
        )

        if (state.news == null && !state.newsLoading) {
            loadNews(force = false, userInitiated = false)
        }
        if (state.playlist == null && !state.playlistLoading) {
            loadPlaylist(force = false, userInitiated = false)
        }
    }

    fun loadNews(force: Boolean = false, userInitiated: Boolean = false) {
        if (state.newsLoading) return
        val settings = settingsStore.load()
        if (!gate(FEATURE_NEWS, userInitiated, settings)) return

        val topics = state.profileTopics.ifEmpty {
            InterestProfiler.build(settings, recentStats)
        }
        val date = LocalDate.now().toString()
        state = state.copy(newsLoading = true, newsError = null, profileTopics = topics)

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { newsRepo.load(date, settings, topics, force) }
            }
            result.onSuccess { digest ->
                state = state.copy(
                    news = digest,
                    newsLoading = false,
                    newsError = null,
                    network = networkPolicy.snapshot()
                )
            }.onFailure { error ->
                state = state.copy(
                    newsLoading = false,
                    newsError = error.message ?: "新闻加载失败",
                    network = networkPolicy.snapshot()
                )
            }
            networkPolicy.consumeOnce()
        }
    }

    fun loadPlaylist(force: Boolean = false, userInitiated: Boolean = false) {
        if (state.playlistLoading) return
        val settings = settingsStore.load()
        if (!gate(FEATURE_MUSIC, userInitiated, settings)) return

        val date = LocalDate.now().toString()
        state = state.copy(playlistLoading = true, playlistError = null)

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { musicRepo.load(date, settings, force) }
            }
            result.onSuccess { playlist ->
                state = state.copy(
                    playlist = playlist,
                    playlistLoading = false,
                    playlistError = null,
                    network = networkPolicy.snapshot()
                )
            }.onFailure { error ->
                state = state.copy(
                    playlistLoading = false,
                    playlistError = error.message ?: "歌单加载失败",
                    network = networkPolicy.snapshot()
                )
            }
            networkPolicy.consumeOnce()
        }
    }

    fun allowMobileForToday() {
        val feature = state.consentFeature
        networkPolicy.allowToday()
        state = state.copy(consentFeature = null, network = networkPolicy.snapshot())
        retryFeature(feature)
    }

    fun allowMobileOnce() {
        val feature = state.consentFeature
        networkPolicy.allowOnce()
        state = state.copy(consentFeature = null, network = networkPolicy.snapshot())
        retryFeature(feature)
    }

    fun denyMobileToday() {
        val feature = state.consentFeature
        networkPolicy.denyToday()
        state = state.copy(consentFeature = null, network = networkPolicy.snapshot())
        if (feature != null) {
            setFeatureError(feature, "今天已拒绝移动数据联网，明天会再询问；可在设置中重置。")
        }
    }

    fun cancelConsent() {
        state = state.copy(consentFeature = null)
    }

    fun resetNetworkConsent() {
        networkPolicy.resetToday()
        state = state.copy(network = networkPolicy.snapshot())
    }

    fun testLlm() {
        val settings = settingsStore.load()
        if (!settings.llmEnabled) {
            state = state.copy(llmTest = "请先打开「启用 AI 增强」")
            return
        }
        if (settings.llmApiKey.isBlank()) {
            state = state.copy(llmTest = "请先填写 API Key")
            return
        }
        if (!gate(FEATURE_LLM, true, settings)) return

        state = state.copy(llmTestRunning = true, llmTest = "正在连接模型…")
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { LlmClient(settings).test() }
            }
            val message = result.fold(
                onSuccess = { "连接成功：${it.take(40)}" },
                onFailure = { "连接失败：${it.message ?: "未知错误"}" }
            )
            state = state.copy(
                llmTestRunning = false,
                llmTest = message,
                network = networkPolicy.snapshot()
            )
            networkPolicy.consumeOnce()
        }
    }

    // ---------------- 播放器 ----------------

    fun playTrack(track: Track) {
        playingTrack = track
        musicPlayer.play(track.audioUrl)
    }

    fun togglePlay() {
        musicPlayer.toggle()
    }

    fun seekPlayer(ms: Int) {
        musicPlayer.seekTo(ms)
    }

    fun playNext() {
        val tracks = state.playlist?.tracks ?: return
        val current = playingTrack ?: return
        val index = tracks.indexOfFirst { it.id == current.id }
        if (index >= 0) playTrack(tracks[(index + 1) % tracks.size])
    }

    fun playPrevious() {
        val tracks = state.playlist?.tracks ?: return
        val current = playingTrack ?: return
        val index = tracks.indexOfFirst { it.id == current.id }
        if (index >= 0) playTrack(tracks[(index - 1 + tracks.size) % tracks.size])
    }

    fun closePlayer() {
        musicPlayer.release()
        playingTrack = null
    }

    override fun onCleared() {
        musicPlayer.release()
        super.onCleared()
    }

    // ---------------- 内部 ----------------

    private fun loadCachedDiscovery() {
        val date = LocalDate.now().toString()
        state = state.copy(
            news = newsRepo.cached(date),
            playlist = musicRepo.cached(date)
        )
    }

    private fun gate(feature: String, userInitiated: Boolean, settings: AppSettings): Boolean {
        val snapshot = networkPolicy.snapshot(settings)
        state = state.copy(network = snapshot)
        return when (snapshot.decision) {
            NetworkDecision.ALLOWED -> true
            NetworkDecision.BLOCKED -> {
                setFeatureError(feature, networkPolicy.blockedReason(snapshot))
                false
            }

            NetworkDecision.NEEDS_CONSENT -> {
                if (userInitiated) {
                    state = state.copy(consentFeature = feature)
                } else {
                    setFeatureError(
                        feature,
                        "当前使用移动数据。点击「联网加载」后可选择是否允许今天联网。"
                    )
                }
                false
            }
        }
    }

    private fun retryFeature(feature: String?) {
        when (feature) {
            FEATURE_NEWS -> loadNews(force = true, userInitiated = false)
            FEATURE_MUSIC -> loadPlaylist(force = true, userInitiated = false)
            FEATURE_LLM -> testLlm()
        }
    }

    private fun setFeatureError(feature: String, message: String) {
        when (feature) {
            FEATURE_NEWS -> state = state.copy(newsError = message, newsLoading = false)
            FEATURE_MUSIC -> state = state.copy(playlistError = message, playlistLoading = false)
            FEATURE_LLM -> state = state.copy(llmTest = message, llmTestRunning = false)
        }
    }

    private fun loadAll(previous: UiState): UiState {
        val hasAccess = repo.hasUsageAccess()
        val settings = settingsStore.load()
        val today = LocalDate.now()

        val reportsByDate = LinkedHashMap<String, DailyReport>()
        val todayStats = repo.statsFor(today, force = true)
        if (todayStats != null) {
            val history = (1..7).mapNotNull { i -> repo.statsFor(today.minusDays(i.toLong())) }
            reportsByDate[today.toString()] = DailyAnalyzer.build(todayStats, settings, history)
        }
        for (i in 1 until 35) {
            val date = today.minusDays(i.toLong())
            val stats = repo.statsFor(date) ?: continue
            if (!stats.hasData) continue
            reportsByDate[date.toString()] = DailyAnalyzer.build(stats, settings)
        }

        recentStats = (0 until 8).mapNotNull { i ->
            reportsByDate[today.minusDays(i.toLong()).toString()]?.stats
        }

        val daily = (0 until 14).mapNotNull { i ->
            reportsByDate[today.minusDays(i.toLong()).toString()]
        }

        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weeks = ArrayList<WeeklyReport>()
        for (w in 0 until 4) {
            val start = monday.minusWeeks(w.toLong())
            val end = start.plusDays(6)
            val days = (0..6).map { offset ->
                val date = start.plusDays(offset.toLong())
                reportsByDate[date.toString()] ?: DailyAnalyzer.build(emptyStats(date), settings)
            }
            val prevStart = start.minusWeeks(1)
            val prevDays = (0..6).map { offset ->
                val date = prevStart.plusDays(offset.toLong())
                reportsByDate[date.toString()] ?: DailyAnalyzer.build(emptyStats(date), settings)
            }
            weeks.add(WeeklyAnalyzer.build(start, end, days, settings, prevDays))
        }

        return previous.copy(
            loading = false,
            hasAccess = hasAccess,
            today = reportsByDate[today.toString()],
            dailyReports = daily,
            weeklyReports = weeks,
            settings = settings,
            network = networkPolicy.snapshot(settings),
            profileTopics = InterestProfiler.build(settings, recentStats)
        )
    }

    private fun emptyStats(date: LocalDate) = DayStats(
        date = date.toString(),
        totalMinutes = 0,
        apps = emptyList(),
        unlocks = 0,
        firstUseMillis = null,
        lastUseMillis = null,
        hourlyMinutes = List(24) { 0 },
        sessionCount = 0,
        longestSessionMinutes = 0,
        nightMinutes = 0,
        preSleepMinutes = 0,
        postWakeMinutes = 0,
        sleep = null,
        collectedAtMillis = System.currentTimeMillis()
    )

    companion object {
        const val FEATURE_NEWS = "news"
        const val FEATURE_MUSIC = "music"
        const val FEATURE_LLM = "llm"
    }
}
