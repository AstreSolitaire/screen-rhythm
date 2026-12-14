package com.screenrhythm.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.app.data.Prefs as FocusPrefs
import com.focuslock.app.logic.LockRuntime
import com.screenrhythm.app.data.AppSettings
import com.screenrhythm.app.data.DailyReport
import com.screenrhythm.app.util.Fmt
import java.time.LocalDate

@Composable
fun TodayScreen(
    state: UiState,
    onOpenSettings: () -> Unit,
    onOpenReport: (String) -> Unit,
    onOpenApps: () -> Unit,
    onGrantAccess: () -> Unit,
    onRefresh: () -> Unit,
    onOpenFocus: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(remember { ScrollState(0) })
            .padding(horizontal = 18.dp)
            .padding(bottom = 24.dp)
    ) {
        Header(state.loading, onRefresh, onOpenSettings)
        if (!state.hasAccess) {
            PermissionCard(onGrantAccess)
            Spacer(Modifier.height(14.dp))
        }

        val report = state.today
        when {
            report == null && state.loading -> LoadingCard()
            report == null || !report.stats.hasData -> EmptyState(
                title = "今天还没有可分析的数据",
                body = if (state.hasAccess) {
                    "数据会随手机使用实时更新。睡一觉、用一会儿手机，再回来看看。"
                } else {
                    "先授予「使用情况访问」权限，之后每天凌晨会自动生成前一日的报告。"
                },
                actionLabel = if (state.hasAccess) "刷新" else "去开启权限",
                onAction = if (state.hasAccess) onRefresh else onGrantAccess
            )

            else -> {
                HeroCard(report, onOpenReport)
                Spacer(Modifier.height(14.dp))
                MetricsGrid(report, state.settings)
                Spacer(Modifier.height(14.dp))
                SleepCard(report, state.settings.sleepGoalMinutes)
                Spacer(Modifier.height(14.dp))
                TopAppsCard(report, onOpenApps)
                Spacer(Modifier.height(14.dp))
                RhythmCard(report)
            }
        }

        Spacer(Modifier.height(14.dp))
        FocusModuleCard(onOpenFocus)
    }
}

@Composable
private fun Header(loading: Boolean, onRefresh: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                Fmt.greeting(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                Fmt.dateFull(LocalDate.now()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (loading) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(6.dp))
        }
        IconButton(onClick = onRefresh) {
            Icon(Icons.Default.Refresh, contentDescription = "刷新")
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Default.Settings, contentDescription = "设置")
        }
    }
}

@Composable
private fun HeroCard(report: DailyReport, onOpenReport: (String) -> Unit) {
    Surface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            Color.Transparent
                        )
                    )
                )
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScoreRing(report.score, 92.dp, 9.dp)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    TonePill(report.state.title, report.state.tone)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        report.state.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (report.isPartial) "今日数据仍在累计" else "全天数据已生成",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onOpenReport(report.stats.date) }) {
                    Text("查看完整日报")
                    Icon(
                        Icons.Default.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricsGrid(report: DailyReport, settings: AppSettings) {
    val stats = report.stats
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                label = "屏幕时间",
                value = Fmt.short(stats.totalMinutes),
                sub = "目标 ${Fmt.short(settings.screenGoalMinutes)}",
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "解锁",
                value = "${stats.unlocks} 次",
                sub = "平均每次 ${stats.avgSessionMinutes} 分钟",
                accent = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                label = "昨夜睡眠",
                value = stats.sleep?.let { Fmt.short(it.durationMinutes) } ?: "—",
                sub = stats.sleep?.let {
                    "${Fmt.clock(it.startMillis)}–${Fmt.clock(it.endMillis)}"
                } ?: "未识别到完整窗口",
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "深夜用机",
                value = "${stats.nightMinutes} 分",
                sub = "00:00–06:00",
                accent = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SleepCard(report: DailyReport, sleepGoal: Int) {
    val sleep = report.stats.sleep
    SoftCard {
        SectionHeader(
            "昨夜睡眠",
            if (sleep == null) "未识别到完整窗口" else "由熄屏与再次亮屏推算"
        )
        Spacer(Modifier.height(10.dp))
        if (sleep == null) {
            Text(
                "没有找到足够长的夜间熄屏片段。可能是整夜充电且屏幕常亮，或昨晚的数据还不完整。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@SoftCard
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                Fmt.hm(sleep.durationMinutes),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "${Fmt.clock(sleep.startMillis)} – ${Fmt.clock(sleep.endMillis)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(12.dp))
        SleepTimeline(sleep)
        Spacer(Modifier.height(12.dp))
        val debt = (sleepGoal - sleep.durationMinutes).coerceAtLeast(0)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MiniStat("夜醒", "${sleep.interruptions} 次")
            MiniStat("睡眠债", if (debt == 0) "无" else Fmt.short(debt))
            MiniStat("可信度", "${(sleep.confidence * 100).toInt()}%")
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "推算方式：夜间连续熄屏 ≥ 2.5 小时、且之后重新亮屏的时段视为睡眠；短于 5 分钟的夜间亮屏记为夜醒。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun TopAppsCard(report: DailyReport, onOpenApps: () -> Unit) {
    SoftCard {
        SectionHeader(
            "今日应用",
            "按使用时长排序",
            trailing = {
                TextButton(onClick = onOpenApps) { Text("全部") }
            }
        )
        Spacer(Modifier.height(6.dp))
        val apps = report.stats.apps.take(5)
        if (apps.isEmpty()) {
            Text(
                "今天还没有应用使用记录。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@SoftCard
        }
        val max = apps.maxOfOrNull { it.minutes } ?: 1
        apps.forEach { app ->
            AppRow(app, max)
        }
    }
}

@Composable
private fun RhythmCard(report: DailyReport) {
    SoftCard {
        SectionHeader("一天中的使用节奏", "每根柱子代表 1 小时")
        Spacer(Modifier.height(14.dp))
        HourlyChart(report.stats.hourlyMinutes)
    }
}

@Composable
private fun LoadingCard() {
    SoftCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                "正在读取本机使用记录…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FocusModuleCard(onOpenFocus: () -> Unit) {
    val lockState by LockRuntime.state.collectAsState()
    val enabled = FocusPrefs.masterEnabled
    val scheduleCount = FocusPrefs.schedules.size

    val status = when {
        lockState.locked -> {
            val minutes = (lockState.remainingMs / 60_000L).toInt().coerceAtLeast(0)
            "锁机中 · 剩余 ${Fmt.hm(minutes)}"
        }

        !enabled -> "总开关已关闭"
        scheduleCount > 0 -> "已启用 · $scheduleCount 条计划"
        else -> "总开关已开 · 暂无计划"
    }

    SoftCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "专注锁机",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (lockState.locked && lockState.scheduleName.isNotBlank()) {
                    Text(
                        lockState.scheduleName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Button(onClick = onOpenFocus) {
                Text(if (lockState.locked) "查看" else "进入")
            }
        }
    }
}
