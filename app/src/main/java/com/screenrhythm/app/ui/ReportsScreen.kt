package com.screenrhythm.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.screenrhythm.app.data.DailyReport
import com.screenrhythm.app.data.Tone
import com.screenrhythm.app.util.Fmt
import java.time.LocalDate

@Composable
fun ReportsScreen(state: UiState, onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
            Text(
                "日报",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                "每天凌晨自动生成，也可以随时查看当日累计",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (state.dailyReports.isEmpty()) {
            Column(Modifier.padding(18.dp)) {
                EmptyState(
                    title = "还没有日报",
                    body = "保持应用在后台运行，凌晨会自动生成前一天的完整报告。也可以先去看看今日实时数据。"
                )
            }
        } else {
            LazyColumn(
                state = remember { LazyListState() },
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.dailyReports, key = { it.stats.date }) { report ->
                    ReportRow(report, onOpen)
                }
            }
        }
    }
}

@Composable
private fun ReportRow(report: DailyReport, onOpen: (String) -> Unit) {
    val date = LocalDate.parse(report.stats.date)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().clickable { onOpen(report.stats.date) }
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${Fmt.dateCn(date)} ${Fmt.weekday(date)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(6.dp))
                    if (report.isPartial) TonePill("累计中", Tone.STEADY)
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    "屏幕 ${Fmt.short(report.stats.totalMinutes)} · 睡眠 " +
                        (report.stats.sleep?.let { Fmt.short(it.durationMinutes) } ?: "—") +
                        " · 解锁 ${report.stats.unlocks} 次",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    report.state.title,
                    style = MaterialTheme.typography.labelSmall,
                    color = toneColor(report.state.tone)
                )
            }
            Spacer(Modifier.width(12.dp))
            ScoreRing(report.score, 54.dp, 5.dp, compact = true)
        }
    }
}
