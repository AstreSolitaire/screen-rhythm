package com.screenrhythm.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.screenrhythm.app.analysis.DailyAnalyzer
import com.screenrhythm.app.analysis.WeeklyAnalyzer
import com.screenrhythm.app.data.AppCategory
import com.screenrhythm.app.data.AppSettings
import com.screenrhythm.app.data.DailyReport
import com.screenrhythm.app.data.DayStats
import com.screenrhythm.app.data.SettingsStore
import com.screenrhythm.app.data.UsageRepository
import com.screenrhythm.app.data.WeeklyReport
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
    val settings: AppSettings = AppSettings()
)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = UsageRepository(app)
    private val settingsStore = SettingsStore(app)

    var state by mutableStateOf(UiState())
        private set

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            if (!state.loading) state = state.copy(loading = true)
            val loaded = withContext(Dispatchers.IO) { loadAll() }
            state = loaded
        }
    }

    fun updateSettings(settings: AppSettings) {
        settingsStore.save(settings)
        state = state.copy(settings = settings)
        refresh()
    }

    fun setCategory(packageName: String, category: AppCategory) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.setCategory(packageName, category) }
            refresh()
        }
    }

    fun clearData() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.clearAll() }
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

    private fun loadAll(): UiState {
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

        return UiState(
            loading = false,
            hasAccess = hasAccess,
            today = reportsByDate[today.toString()],
            dailyReports = daily,
            weeklyReports = weeks,
            settings = settings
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
}
