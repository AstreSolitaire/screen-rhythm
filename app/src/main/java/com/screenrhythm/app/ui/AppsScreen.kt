package com.screenrhythm.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.screenrhythm.app.data.AppCategory
import com.screenrhythm.app.data.AppUsage
import com.screenrhythm.app.util.Fmt
import java.time.LocalDate

@Composable
fun AppsScreen(
    state: UiState,
    onOpenSettings: () -> Unit,
    onGrantAccess: () -> Unit,
    onSetCategory: (String, AppCategory) -> Unit
) {
    var filter by remember { mutableStateOf<AppCategory?>(null) }
    var selected by remember { mutableStateOf<AppUsage?>(null) }

    val report = state.today
    val allApps = report?.stats?.apps ?: emptyList()
    val visible = if (filter == null) allApps else allApps.filter { it.category == filter }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "应用使用",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    Fmt.dateFull(LocalDate.now()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Settings, contentDescription = "设置")
            }
        }

        Column(Modifier.padding(horizontal = 18.dp)) {
            if (!state.hasAccess) {
                PermissionCard(onGrantAccess)
            } else if (report != null) {
                val stats = report.stats
                SoftCard {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "今天屏幕时间",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                Fmt.hm(stats.totalMinutes),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${stats.apps.size} 个应用",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${stats.unlocks} 次解锁",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (allApps.isEmpty()) {
            Column(Modifier.padding(18.dp)) {
                EmptyState(
                    title = "还没有应用使用记录",
                    body = if (state.hasAccess) {
                        "今天使用手机后，这里会按使用时长列出每个应用。"
                    } else {
                        "授予「使用情况访问」权限后，才能读取应用使用时长。"
                    },
                    actionLabel = if (state.hasAccess) null else "去开启权限",
                    onAction = if (state.hasAccess) null else onGrantAccess
                )
            }
            return@Column
        }

        val categories = allApps.map { it.category }.distinct().sortedBy { it.ordinal }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(remember { ScrollState(0) })
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = filter == null,
                onClick = { filter = null },
                label = { Text("全部") }
            )
            categories.forEach { category ->
                FilterChip(
                    selected = filter == category,
                    onClick = { filter = category },
                    label = { Text(category.label) },
                    leadingIcon = {
                        Box(
                            Modifier.size(8.dp).clip(CircleShape)
                                .background(categoryColor(category))
                        )
                    }
                )
            }
        }

        val max = visible.maxOfOrNull { it.minutes } ?: 1
        LazyColumn(
            state = remember { LazyListState() },
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(visible, key = { it.packageName }) { app ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(Modifier.padding(horizontal = 12.dp, vertical = 3.dp)) {
                        AppRow(
                            app = app,
                            maxMinutes = max,
                            onMore = { selected = app }
                        )
                    }
                }
            }
            item {
                Text(
                    "点击应用右侧的「⋮」可以修改分类，分类只影响报告里的归类与分析。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                    lineHeight = 16.sp
                )
            }
        }
    }

    selected?.let { app ->
        CategoryDialog(
            app = app,
            onDismiss = { selected = null },
            onPick = { category ->
                onSetCategory(app.packageName, category)
                selected = null
            }
        )
    }
}

@Composable
private fun CategoryDialog(
    app: AppUsage,
    onDismiss: () -> Unit,
    onPick: (AppCategory) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("「${app.label}」的类别") },
        text = {
            Column(
                Modifier.verticalScroll(remember { ScrollState(0) }),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                AppCategory.entries.forEach { category ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPick(category) }
                            .padding(horizontal = 10.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(10.dp).clip(CircleShape)
                                .background(categoryColor(category))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            category.label,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        if (app.category == category) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}
