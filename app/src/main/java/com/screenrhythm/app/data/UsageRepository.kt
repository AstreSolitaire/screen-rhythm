package com.screenrhythm.app.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Process
import com.screenrhythm.app.analysis.SleepEstimator
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 从 UsageStatsManager 读取应用前后台事件与亮灭屏事件，
 * 汇总成 [DayStats] 并落盘缓存。所有计算都在本机完成。
 */
class UsageRepository(private val context: Context) {

    private val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val pm = context.packageManager
    private val store = DayStore(context)
    private val overrides = CategoryOverrides(context)

    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun cached(date: LocalDate): DayStats? = store.load(date.toString())

    /**
     * 过去的日子优先用缓存；今天实时计算并保存。
     */
    fun statsFor(date: LocalDate, force: Boolean = false): DayStats? {
        val today = LocalDate.now()
        if (date.isAfter(today)) return null

        if (!force && date != today) {
            store.load(date.toString())?.let { return it }
        }
        if (!hasUsageAccess()) return store.load(date.toString())

        val stats = collect(date)
        if (stats.hasData) store.save(stats)
        return stats
    }

    fun statsBetween(start: LocalDate, endInclusive: LocalDate): List<DayStats> {
        if (endInclusive.isBefore(start)) return emptyList()
        val out = ArrayList<DayStats>()
        var d = start
        while (!d.isAfter(endInclusive)) {
            statsFor(d)?.let { out.add(it) }
            d = d.plusDays(1)
        }
        return out
    }

    fun availableDates(): List<LocalDate> =
        store.dates().mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun recentDays(count: Int): List<DayStats> {
        val today = LocalDate.now()
        return (0 until count).mapNotNull { i -> statsFor(today.minusDays(i.toLong())) }
    }

    fun setCategory(packageName: String, category: AppCategory) =
        overrides.set(packageName, category)

    fun categoryOverrides(): Map<String, AppCategory> = overrides.all()

    fun clearAll() {
        store.clear()
        overrides.clear()
    }

    private fun collect(date: LocalDate): DayStats {
        val zone = ZoneId.systemDefault()
        val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val dataEnd = min(dayEnd, now)
        val queryStart = dayStart - 6 * 3_600_000L
        if (dataEnd <= queryStart) return empty(date)

        val events = ArrayList<Ev>()
        val usageEvents = usm.queryEvents(queryStart, dataEnd)
        val event = UsageEvents.Event()
        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            events.add(Ev(event.timeStamp, event.eventType, event.packageName ?: ""))
        }
        events.sortBy { it.time }

        var screenOn = false
        var onSince = 0L
        val screenIntervals = ArrayList<Pair<Long, Long>>()
        var interactiveCount = 0
        var keyguardCount = 0
        var currentPkg: String? = null
        var currentStart = 0L
        val sessions = ArrayList<Session>()

        fun closeSession(at: Long) {
            val pkg = currentPkg ?: return
            if (at > currentStart) sessions.add(Session(pkg, currentStart, at))
            currentPkg = null
        }

        fun markOn(at: Long) {
            if (!screenOn) {
                screenOn = true
                onSince = at
            }
        }

        fun markOff(at: Long) {
            if (screenOn) {
                screenOn = false
                if (at > onSince) screenIntervals.add(onSince to at)
            }
            closeSession(at)
        }

        for (ev in events) {
            when (ev.type) {
                // 只按"前台应用变化"切分会话。Activity 之间的 RESUMED/PAUSED
                // 也会产生 1/2 事件，若在 BACKGROUND 时关会话会把一次连续使用
                // 切成很多 1 分钟的碎片。
                EVENT_FOREGROUND -> {
                    if (ev.pkg.isNotEmpty() && ev.pkg != currentPkg) {
                        closeSession(ev.time)
                        currentPkg = ev.pkg
                        currentStart = ev.time
                    }
                }

                EVENT_SCREEN_INTERACTIVE -> {
                    if (ev.time >= dayStart && ev.time < dayEnd) interactiveCount++
                    markOn(ev.time)
                }

                EVENT_KEYGUARD_HIDDEN -> {
                    if (ev.time >= dayStart && ev.time < dayEnd) keyguardCount++
                    markOn(ev.time)
                }

                EVENT_SCREEN_NON_INTERACTIVE,
                EVENT_KEYGUARD_SHOWN,
                EVENT_DEVICE_SHUTDOWN -> markOff(ev.time)
            }
        }
        closeSession(dataEnd)
        if (screenOn) screenIntervals.add(onSince to dataEnd)

        val unlocks = if (keyguardCount > 0) keyguardCount else interactiveCount

        val daySessions = sessions.mapNotNull { s ->
            val start = max(s.start, dayStart)
            val end = min(s.end, dayEnd)
            if (end - start < 1000) null else Session(s.pkg, start, end)
        }

        val overrideMap = overrides.all()
        val agg = LinkedHashMap<String, Agg>()
        for (s in daySessions) {
            if (s.pkg == context.packageName) continue
            if (AppClassifier.isNoise(s.pkg)) continue
            val a = agg.getOrPut(s.pkg) { Agg() }
            a.ms += s.end - s.start
            a.sessions += 1
            if (a.first == 0L || s.start < a.first) a.first = s.start
            if (s.end > a.last) a.last = s.end
            a.longest = max(a.longest, s.end - s.start)
        }

        val apps = agg.map { (pkg, a) ->
            val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
            val label = info?.let {
                runCatching { pm.getApplicationLabel(it).toString() }.getOrNull()
            } ?: pkg
            AppUsage(
                packageName = pkg,
                label = label,
                minutes = (a.ms / 60_000.0).roundToInt(),
                sessions = a.sessions,
                category = AppClassifier.classify(pkg, info, overrideMap),
                isSystem = info != null && (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            )
        }.filter { it.minutes > 0 }
            .sortedByDescending { it.minutes }

        val hourly = IntArray(24)
        for (s in daySessions) {
            if (s.pkg == context.packageName || AppClassifier.isNoise(s.pkg)) continue
            for (h in 0 until 24) {
                val hs = dayStart + h * 3_600_000L
                val he = hs + 3_600_000L
                val overlap = min(s.end, he) - max(s.start, hs)
                if (overlap > 0) hourly[h] += (overlap / 60_000.0).roundToInt()
            }
        }

        val appIntervals = daySessions
            .filter { it.pkg != context.packageName && !AppClassifier.isNoise(it.pkg) }
            .map { it.start to it.end }

        val sleep = SleepEstimator.estimate(dayStart, now, screenIntervals, appIntervals, zone)
        val sleepRange = sleep?.let { it.startMillis..it.endMillis }

        val nightFrom = dayStart
        val nightTo = min(dayStart + 6 * 3_600_000L, dataEnd)
        val nightMinutes = overlapMinutes(screenIntervals, nightFrom, nightTo, sleepRange)
        val preSleep = sleep?.let {
            overlapMinutes(screenIntervals, it.startMillis - 3_600_000L, it.startMillis, sleepRange)
        } ?: 0
        val postWake = sleep?.let {
            overlapMinutes(screenIntervals, it.endMillis, it.endMillis + 1_800_000L, sleepRange)
        } ?: 0

        val firstUse = agg.values.mapNotNull { a -> a.first.takeIf { it > 0 } }.minOrNull()
        val lastUse = agg.values.map { a -> a.last }.maxOrNull()

        return DayStats(
            date = date.toString(),
            totalMinutes = apps.sumOf { it.minutes },
            apps = apps,
            unlocks = unlocks,
            firstUseMillis = firstUse,
            lastUseMillis = lastUse,
            hourlyMinutes = hourly.toList(),
            sessionCount = apps.sumOf { it.sessions },
            longestSessionMinutes = (agg.values.maxOfOrNull { it.longest } ?: 0L).let {
                (it / 60_000.0).roundToInt()
            },
            nightMinutes = nightMinutes,
            preSleepMinutes = preSleep,
            postWakeMinutes = postWake,
            sleep = sleep,
            collectedAtMillis = System.currentTimeMillis()
        )
    }

    private fun overlapMinutes(
        intervals: List<Pair<Long, Long>>,
        from: Long,
        to: Long,
        exclude: LongRange? = null
    ): Int {
        if (to <= from) return 0
        var total = 0L
        for ((s, e) in intervals) {
            val a = max(s, from)
            val b = min(e, to)
            if (b <= a) continue
            var len = b - a
            if (exclude != null) {
                val x = max(a, exclude.first)
                val y = min(b, exclude.last)
                if (y > x) len -= (y - x)
            }
            total += max(0L, len)
        }
        return (total / 60_000.0).roundToInt()
    }

    private fun empty(date: LocalDate) = DayStats(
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

    private data class Ev(val time: Long, val type: Int, val pkg: String)
    private data class Session(val pkg: String, val start: Long, val end: Long)
    private class Agg {
        var ms: Long = 0
        var sessions: Int = 0
        var first: Long = 0
        var last: Long = 0
        var longest: Long = 0
    }

    companion object {
        private const val EVENT_FOREGROUND = 1
        private const val EVENT_SCREEN_INTERACTIVE = 15
        private const val EVENT_SCREEN_NON_INTERACTIVE = 16
        private const val EVENT_KEYGUARD_SHOWN = 17
        private const val EVENT_KEYGUARD_HIDDEN = 18
        private const val EVENT_DEVICE_SHUTDOWN = 26
    }
}
