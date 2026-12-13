package com.screenrhythm.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.screenrhythm.app.data.WeeklyReport
import com.screenrhythm.app.util.Fmt
import java.time.LocalDate

@Composable
fun WeeklyScreen(state: UiState) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val weeks = state.weeklyReports

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(remember { ScrollState(0) })
            .padding(horizontal = 18.dp)
            .padding(bottom = 24.dp)
    ) {
        Column(Modifier.padding(vertical = 6.dp)) {
            Text(
                "周报",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                "周一至周日 · 自动聚合每日报告",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (weeks.isEmpty()) {
            Spacer(Modifier.height(12.dp))
            EmptyState(
                title = "周报还在准备中",
                body = "等本周积累几天数据后，这里会显示睡眠债、就寝规律性与应用结构的变化。"
            )
            return@Column
        }

        val safeIndex = index.coerceIn(0, weeks.lastIndex)
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(remember { ScrollState(0) }),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            weeks.forEachIndexed { i, _ ->
                FilterChip(
                    selected = i == safeIndex,
                    onClick = { index = i },
                    label = {
                        Text(
                            when (i) {
                                0 -> "本周"
                                1 -> "上周"
                                else -> "$i 周前"
                            }
                        )
                    }
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        val week = weeks[safeIndex]

        if (week.validDayCount == 0) {
            EmptyState(
                title = "这一周还没有数据",
                body = "先授予「使用情况访问」权限，并保持每天打开一次应用。"
            )
            return@Column
        }

        WeekHero(week)
        Spacer(Modifier.height(14.dp))
        WeekMetrics(week)
        Spacer(Modifier.height(14.dp))

        SoftCard {
            SectionHeader("每天的节奏", "绿色为屏幕时间，橙色为睡眠")
            Spacer(Modifier.height(10.dp))
            ChartLegend()
            Spacer(Modifier.height(12.dp))
            WeekBars(week.days)
        }

        Spacer(Modifier.height(14.dp))
        SoftCard {
            SectionHeader("应用结构", "按类别汇总本周时长")
            Spacer(Modifier.height(14.dp))
            CategoryDonut(week.categories, week.totalScreenMinutes)
        }

        if (week.topApps.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            SoftCard {
                SectionHeader("本周应用榜", "前 6 名")
                Spacer(Modifier.height(6.dp))
                val max = week.topApps.maxOfOrNull { it.minutes } ?: 1
                week.topApps.forEach { app ->
                    AppRow(app, max)
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        InsightsCard(week.insights, title = "本周观察")

        Spacer(Modifier.height(20.dp))
        SectionHeader("本周建议", "按优先级排序")
        Spacer(Modifier.height(10.dp))
        week.advice.forEachIndexed { i, advice ->
            AdviceCard(i + 1, advice)
            Spacer(Modifier.height(10.dp))
        }

        Text(
            "周报使用与日报相同的推断口径；睡眠为熄屏推算值，仅供参考，不构成医疗建议。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun WeekHero(week: WeeklyReport) {
    val start = runCatching { LocalDate.parse(week.start) }.getOrNull()
    val end = runCatching { LocalDate.parse(week.end) }.getOrNull()
    Surface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                            Color.Transparent
                        )
                    )
                )
                .padding(20.dp)
        ) {
            if (start != null && end != null) {
                Text(
                    "${Fmt.dateCn(start)} – ${Fmt.dateCn(end)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScoreRing(week.score, 88.dp, 9.dp)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    TonePill(week.state.title, week.state.tone)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        week.state.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                week.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 19.sp
            )
        }
    }
}

@Composable
private fun WeekMetrics(week: WeeklyReport) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                label = "日均屏幕",
                value = Fmt.short(week.avgScreenMinutes),
                sub = "共 ${Fmt.short(week.totalScreenMinutes)}",
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "日均睡眠",
                value = if (week.avgSleepMinutes > 0) Fmt.short(week.avgSleepMinutes) else "—",
                sub = "有效 ${week.validDayCount} 天",
                accent = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                label = "睡眠债",
                value = if (week.sleepDebtMinutes > 0) Fmt.short(week.sleepDebtMinutes) else "无",
                sub = "累计缺口",
                accent = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "就寝波动",
                value = "${week.bedtimeSpreadMinutes} 分钟",
                sub = "越小越规律",
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
