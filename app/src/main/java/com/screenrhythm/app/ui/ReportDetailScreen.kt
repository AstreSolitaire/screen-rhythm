package com.screenrhythm.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.screenrhythm.app.data.AppSettings
import com.screenrhythm.app.data.DailyReport
import com.screenrhythm.app.util.Fmt
import java.time.LocalDate

@Composable
fun ReportDetailScreen(
    report: DailyReport,
    settings: AppSettings,
    onBack: () -> Unit,
    onShare: () -> Unit
) {
    val date = runCatching { LocalDate.parse(report.stats.date) }.getOrNull()
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "返回")
            }
            Column(Modifier.weight(1f)) {
                Text(
                    date?.let { "${Fmt.dateCn(it)} ${Fmt.weekday(it)}" } ?: report.stats.date,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    if (report.isPartial) "今日 · 数据仍在累计" else "全天报告",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Default.Share, contentDescription = "分享")
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(remember { ScrollState(0) })
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp)
                .navigationBarsPadding()
        ) {
            DetailHero(report)
            Spacer(Modifier.height(14.dp))
            DetailMetrics(report, settings)
            Spacer(Modifier.height(14.dp))

            SoftCard {
                SectionHeader("评分构成", "满分 100")
                Spacer(Modifier.height(14.dp))
                ScoreBreakdown(report.parts)
            }

            Spacer(Modifier.height(14.dp))
            DetailSleep(report, settings.sleepGoalMinutes)

            Spacer(Modifier.height(14.dp))
            SoftCard {
                SectionHeader("使用节奏", "每根柱子代表 1 小时")
                Spacer(Modifier.height(14.dp))
                HourlyChart(report.stats.hourlyMinutes)
            }

            Spacer(Modifier.height(14.dp))
            SoftCard {
                SectionHeader("应用排行", "按使用时长排序")
                Spacer(Modifier.height(6.dp))
                val apps = report.stats.apps
                if (apps.isEmpty()) {
                    Text(
                        "这一天没有应用使用记录。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val max = apps.maxOfOrNull { it.minutes } ?: 1
                    apps.forEach { AppRow(it, max) }
                }
            }

            Spacer(Modifier.height(14.dp))
            InsightsCard(report.insights)

            Spacer(Modifier.height(20.dp))
            SectionHeader("科学建议", "按优先级排序，结合当日数据")
            Spacer(Modifier.height(10.dp))
            report.advice.forEachIndexed { index, advice ->
                AdviceCard(index + 1, advice)
                Spacer(Modifier.height(10.dp))
            }

            Text(
                "建议依据 11 项睡眠、注意力与社交媒体研究，编号对应「设置 → 参考研究」。睡眠为熄屏推算值，仅供参考，不构成医疗建议。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 15.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun DetailHero(report: DailyReport) {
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
                ScoreRing(report.score, 88.dp, 9.dp)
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
            Spacer(Modifier.height(12.dp))
            Text(
                report.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 19.sp
            )
        }
    }
}

@Composable
private fun DetailMetrics(report: DailyReport, settings: AppSettings) {
    val stats = report.stats
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                "屏幕时间",
                Fmt.short(stats.totalMinutes),
                "目标 ${Fmt.short(settings.screenGoalMinutes)}",
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                "解锁",
                "${stats.unlocks} 次",
                "平均每次 ${stats.avgSessionMinutes} 分钟",
                accent = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                "昨夜睡眠",
                stats.sleep?.let { Fmt.short(it.durationMinutes) } ?: "—",
                stats.sleep?.let { "${Fmt.clock(it.startMillis)}–${Fmt.clock(it.endMillis)}" } ?: "未识别",
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                "最长连续",
                "${stats.longestSessionMinutes} 分",
                "深夜 ${stats.nightMinutes} 分钟",
                accent = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DetailSleep(report: DailyReport, sleepGoal: Int) {
    val sleep = report.stats.sleep
    SoftCard {
        SectionHeader("睡眠推断", if (sleep == null) "未识别到完整窗口" else "熄屏时段推算")
        Spacer(Modifier.height(10.dp))
        if (sleep == null) {
            Text(
                "没有找到足够长的夜间熄屏片段。可能是整夜充电且屏幕常亮，或这一天的数据不完整。",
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
            DetailStat("夜醒", "${sleep.interruptions} 次")
            DetailStat("睡眠债", if (debt == 0) "无" else Fmt.hm(debt))
            DetailStat("睡前 1 小时", "${report.stats.preSleepMinutes} 分")
            DetailStat("醒后 30 分", "${report.stats.postWakeMinutes} 分")
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "可信度 ${(sleep.confidence * 100).toInt()}% · 连续熄屏 ≥ 2.5 小时且之后重新亮屏才计为睡眠；短于 5 分钟的夜间亮屏记为夜醒。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun DetailStat(label: String, value: String) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}
