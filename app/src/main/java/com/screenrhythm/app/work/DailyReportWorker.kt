package com.screenrhythm.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.screenrhythm.app.analysis.DailyAnalyzer
import com.screenrhythm.app.data.SettingsStore
import com.screenrhythm.app.data.UsageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * 每天凌晨把"昨天"的统计固化到本地，并补算最近 8 天，
 * 防止 UsageStats 的原始事件过期。
 */
class DailyReportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        runCatching {
            val repo = UsageRepository(applicationContext)
            if (!repo.hasUsageAccess()) return@runCatching

            val settings = SettingsStore(applicationContext).load()
            val today = LocalDate.now()

            val report = repo.statsFor(today.minusDays(1), force = true)
                ?.let { DailyAnalyzer.build(it, settings) }

            repo.statsFor(today, force = true)
            for (i in 2..8) {
                repo.statsFor(today.minusDays(i.toLong()))
            }

            if (report != null && report.stats.hasData && settings.dailyNotification) {
                Notifier.showDailyReport(applicationContext, report)
            }
        }
        Result.success()
    }
}
