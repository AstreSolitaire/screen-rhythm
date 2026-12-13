package com.screenrhythm.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.screenrhythm.app.data.AppSettings
import com.screenrhythm.app.data.Reference
import com.screenrhythm.app.data.References
import com.screenrhythm.app.data.Tone

@Composable
fun SettingsScreen(
    state: UiState,
    onBack: () -> Unit,
    onUpdate: (AppSettings) -> Unit,
    onGrantAccess: () -> Unit,
    onClearData: () -> Unit,
    onGenerateNow: () -> Unit
) {
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var showRefs by rememberSaveable { mutableStateOf(false) }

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
                    "设置",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "目标、权限与参考研究",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { AccessCard(state.hasAccess, onGrantAccess) }
            item { GoalsCard(state.settings, onUpdate) }
            item { NotificationCard(state.settings, onUpdate) }
            item { GenerateCard(onGenerateNow) }
            item { DataCard(state.dailyReports.size, onClearClick = { showClearDialog = true }) }
            item { MethodCard() }
            item {
                ReferencesCard(expanded = showRefs, onToggle = { showRefs = !showRefs })
            }
            item {
                Text(
                    "屏幕节律 v1.0 · 不联网、不上传数据\n数据源：Android UsageStatsManager（应用前后台、亮灭屏事件）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("清除本地数据？") },
            text = { Text("会删除已缓存的历史日报与分类修改。删除后无法恢复，但系统使用记录仍可重新读取最近几天。") },
            confirmButton = {
                TextButton(onClick = {
                    showClearDialog = false
                    onClearData()
                }) { Text("清除") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun AccessCard(hasAccess: Boolean, onGrantAccess: () -> Unit) {
    SoftCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (hasAccess) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (hasAccess) toneColor(Tone.GOOD) else toneColor(Tone.WARN)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "使用情况访问",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    if (hasAccess) "已授权，报告数据可用" else "未授权，无法读取应用使用时长",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!hasAccess) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = onGrantAccess, modifier = Modifier.fillMaxWidth()) {
                Text("去系统设置开启")
            }
        }
    }
}

@Composable
private fun GoalsCard(settings: AppSettings, onUpdate: (AppSettings) -> Unit) {
    SoftCard {
        SectionHeader("目标", "用于计算睡眠债与屏幕总量")
        Spacer(Modifier.height(12.dp))
        Text(
            "睡眠目标（小时）",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(remember { ScrollState(0) }),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(420 to "7h", 450 to "7.5h", 480 to "8h", 540 to "9h")
                .forEach { (minutes, label) ->
                    FilterChip(
                        selected = settings.sleepGoalMinutes == minutes,
                        onClick = { onUpdate(settings.copy(sleepGoalMinutes = minutes)) },
                        label = { Text(label) }
                    )
                }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "屏幕时间目标（小时）",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(remember { ScrollState(0) }),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(180 to "3h", 240 to "4h", 300 to "5h", 360 to "6h")
                .forEach { (minutes, label) ->
                    FilterChip(
                        selected = settings.screenGoalMinutes == minutes,
                        onClick = { onUpdate(settings.copy(screenGoalMinutes = minutes)) },
                        label = { Text(label) }
                    )
                }
        }
    }
}

@Composable
private fun NotificationCard(settings: AppSettings, onUpdate: (AppSettings) -> Unit) {
    SoftCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "每日报告通知",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "凌晨生成前一天报告后提醒一次",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.dailyNotification,
                onCheckedChange = { onUpdate(settings.copy(dailyNotification = it)) }
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "报告由系统后台任务在每天 00:30 左右生成；如果手机当时关机，会在下次打开应用时补算。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun GenerateCard(onGenerateNow: () -> Unit) {
    SoftCard {
        SectionHeader("手动生成", "后台任务没跑时可用")
        Spacer(Modifier.height(8.dp))
        Text(
            "如果凌晨手机在关机，或想立刻补一份昨天的报告，可以手动生成。生成后会发一条通知，并刷新近几天的数据。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 19.sp
        )
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onGenerateNow) {
            Text("立即生成昨日报告")
        }
    }
}

@Composable
private fun DataCard(cachedDays: Int, onClearClick: () -> Unit) {    SoftCard {
        SectionHeader("本地数据", "保存在应用私有目录")
        Spacer(Modifier.height(8.dp))
        Text(
            "当前缓存 $cachedDays 天日报。应用不申请网络权限，所有统计与建议都在本机生成。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onClearClick) {
            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("清除本地数据")
        }
    }
}

@Composable
private fun MethodCard() {
    SoftCard {
        SectionHeader("睡眠是怎么推算的", "方法说明与局限")
        Spacer(Modifier.height(8.dp))
        Text(
            "把夜间连续熄屏 ≥ 2.5 小时、并且之后重新亮屏的时段识别为睡眠；短于 5 分钟的夜间亮屏记为夜醒。\n\n局限：如果手机整夜亮屏、夜里长时间充电使用，或白天补觉，推算会偏差。它不是医疗设备，不能用于诊断失眠或睡眠呼吸暂停。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 19.sp
        )
    }
}

@Composable
private fun ReferencesCard(expanded: Boolean, onToggle: () -> Unit) {
    SoftCard {
        Row(
            Modifier.fillMaxWidth().clickable { onToggle() },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "参考研究",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "${References.ALL.size} 篇论文与综述，建议中的 [编号] 对应这里",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                if (expanded) "收起" else "展开",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (expanded) {
            Spacer(Modifier.height(8.dp))
            References.ALL.forEachIndexed { index, reference ->
                HorizontalDivider(
                    Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                ReferenceItem(index + 1, reference)
            }
        }
    }
}

@Composable
private fun ReferenceItem(index: Int, reference: Reference) {
    Row {
        Text(
            "[$index]",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(30.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(
                "${reference.authors} (${reference.year})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                reference.title,
                style = MaterialTheme.typography.bodySmall,
                lineHeight = 17.sp
            )
            Text(
                reference.source,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                reference.takeaway,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 17.sp
            )
            Spacer(Modifier.height(3.dp))
            Text(
                "doi:${reference.doi}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
