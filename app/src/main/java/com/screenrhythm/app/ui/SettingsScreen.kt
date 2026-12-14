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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.screenrhythm.app.ai.Topics
import com.screenrhythm.app.data.AiUsageStore
import com.screenrhythm.app.data.AppSettings
import com.screenrhythm.app.data.MobilePolicy
import com.screenrhythm.app.data.Reference
import com.screenrhythm.app.data.References
import com.screenrhythm.app.data.Tone
import com.screenrhythm.app.music.MusicGenres
import java.util.Locale

@Composable
fun SettingsScreen(
    state: UiState,
    onBack: () -> Unit,
    onUpdate: (AppSettings) -> Unit,
    onUpdateQuiet: (AppSettings) -> Unit,
    onGrantAccess: () -> Unit,
    onClearData: () -> Unit,
    onGenerateNow: () -> Unit,
    onTestLlm: () -> Unit,
    onResetConsent: () -> Unit,
    onRefreshNews: () -> Unit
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
                    "联网、AI、内容源与参考研究",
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
            item { NetworkCard(state, onUpdateQuiet, onResetConsent) }
            item { AiCard(state, onUpdateQuiet, onTestLlm) }
            item { AiUsageCard(state, onUpdateQuiet) }
            item { InterestsCard(state.settings, onUpdateQuiet) }
            item { NewsSourceCard(state.settings, onUpdateQuiet, onRefreshNews) }
            item { MusicTasteCard(state.settings, onUpdateQuiet) }
            item { GoalsCard(state.settings, onUpdate) }
            item { NotificationCard(state.settings, onUpdateQuiet) }
            item { GenerateCard(onGenerateNow) }
            item { DataCard(state.dailyReports.size, onClearClick = { showClearDialog = true }) }
            item { MethodCard() }
            item { FurtherReadingCard() }
            item { ReferencesCard(expanded = showRefs, onToggle = { showRefs = !showRefs }) }
            item {
                Text(
                    "屏幕节律 v1.4 · 数据默认留在本机\n联网是可选项，关闭后不会发起任何网络请求",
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
private fun NetworkCard(
    state: UiState,
    onUpdate: (AppSettings) -> Unit,
    onResetConsent: () -> Unit
) {
    val settings = state.settings
    SoftCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "联网与流量",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "WiFi 自动联网；移动数据每天询问一次",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.networkEnabled,
                onCheckedChange = { onUpdate(settings.copy(networkEnabled = it)) }
            )
        }

        Spacer(Modifier.height(10.dp))
        Text(
            "当前状态：${state.network.label}",
            style = MaterialTheme.typography.labelMedium,
            color = if (settings.networkEnabled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.error
        )

        Spacer(Modifier.height(12.dp))
        Text(
            "移动数据策略",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MobilePolicy.entries.forEach { policy ->
                FilterChip(
                    selected = settings.mobilePolicy == policy,
                    onClick = { onUpdate(settings.copy(mobilePolicy = policy)) },
                    label = { Text(policy.label) }
                )
            }
        }
        Text(
            settings.mobilePolicy.detail,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(5.dp))
        TextButton(onClick = onResetConsent) {
            Text("重置今天的流量询问")
        }

        Text(
            "关闭总开关后，新闻、歌单和大模型都不会发起请求；已缓存内容仍可离线查看。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun AiCard(
    state: UiState,
    onUpdate: (AppSettings) -> Unit,
    onTestLlm: () -> Unit
) {
    val settings = state.settings
    var baseUrl by remember(settings.llmBaseUrl) { mutableStateOf(settings.llmBaseUrl) }
    var model by remember(settings.llmModel) { mutableStateOf(settings.llmModel) }
    var apiKey by remember(settings.llmApiKey) { mutableStateOf(settings.llmApiKey) }

    fun save() {
        onUpdate(
            settings.copy(
                llmBaseUrl = baseUrl.trim(),
                llmModel = model.trim(),
                llmApiKey = apiKey.trim()
            )
        )
    }

    SoftCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "AI 增强",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "OpenAI 兼容接口，用于新闻排序与推荐理由",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.llmEnabled,
                onCheckedChange = { onUpdate(settings.copy(llmEnabled = it)) }
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = {
                baseUrl = "https://api.deepseek.com/v1"
                model = "deepseek-chat"
            }) { Text("DeepSeek") }
            TextButton(onClick = {
                baseUrl = "https://api.openai.com/v1"
                model = "gpt-4o-mini"
            }) { Text("OpenAI") }
            TextButton(onClick = {
                baseUrl = "http://127.0.0.1:11434/v1"
                model = "qwen2.5:7b"
            }) { Text("本地 Ollama") }
        }

        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            label = { Text("Base URL") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = model,
            onValueChange = { model = it },
            label = { Text("模型名称") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text("API Key（本地保存）") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                save()
                onTestLlm()
            }) { Text("保存并测试") }
            Spacer(Modifier.width(8.dp))
            if (state.llmTestRunning) {
                Text(
                    "连接中…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!state.llmTest.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                state.llmTest,
                style = MaterialTheme.typography.labelSmall,
                color = if (state.llmTest.startsWith("连接成功")) {
                    toneColor(Tone.GOOD)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                lineHeight = 15.sp
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "调用时只发送兴趣标签、候选新闻标题与摘要，不发送应用使用明细；Key 只保存在本机私有配置里。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun AiUsageCard(state: UiState, onUpdate: (AppSettings) -> Unit) {
    val settings = state.settings
    var usageTick by remember { mutableIntStateOf(0) }
    var inputPrice by remember(settings.aiInputPricePerMillion) {
        mutableStateOf(settings.aiInputPricePerMillion.toString())
    }
    var outputPrice by remember(settings.aiOutputPricePerMillion) {
        mutableStateOf(settings.aiOutputPricePerMillion.toString())
    }
    var currency by remember(settings.aiCurrency) { mutableStateOf(settings.aiCurrency) }

    val snapshot = remember(
        usageTick,
        settings.aiInputPricePerMillion,
        settings.aiOutputPricePerMillion,
        settings.aiCurrency,
        state.llmTest
    ) {
        AiUsageStore.snapshot(settings)
    }

    SoftCard {
        SectionHeader("AI 用量与费用", "按 token 与当前单价估算")
        Spacer(Modifier.height(10.dp))
        UsageSummaryRow(
            "今日", snapshot.todayRequests, snapshot.todayTokens,
            snapshot.todayCost, snapshot.currency
        )
        UsageSummaryRow(
            "近 7 天", snapshot.weekRequests, snapshot.weekTokens,
            snapshot.weekCost, snapshot.currency
        )
        UsageSummaryRow(
            "累计", snapshot.totalRequests, snapshot.totalTokens,
            snapshot.totalCost, snapshot.currency
        )

        Spacer(Modifier.height(12.dp))
        Text(
            "单价（每百万 tokens）",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = inputPrice,
                onValueChange = { inputPrice = it },
                label = { Text("输入") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(
                value = outputPrice,
                onValueChange = { outputPrice = it },
                label = { Text("输出") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = currency == "CNY",
                onClick = { currency = "CNY" },
                label = { Text("人民币 ¥") }
            )
            Spacer(Modifier.width(6.dp))
            FilterChip(
                selected = currency == "USD",
                onClick = { currency = "USD" },
                label = { Text("美元 $") }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TextButton(onClick = {
                inputPrice = "2"
                outputPrice = "8"
                currency = "CNY"
                onUpdate(
                    settings.copy(
                        aiInputPricePerMillion = 2.0,
                        aiOutputPricePerMillion = 8.0,
                        aiCurrency = "CNY"
                    )
                )
            }) { Text("DeepSeek 参考价") }
            TextButton(onClick = {
                inputPrice = "0.15"
                outputPrice = "0.60"
                currency = "USD"
                onUpdate(
                    settings.copy(
                        aiInputPricePerMillion = 0.15,
                        aiOutputPricePerMillion = 0.60,
                        aiCurrency = "USD"
                    )
                )
            }) { Text("OpenAI mini") }
            TextButton(onClick = {
                inputPrice = "0"
                outputPrice = "0"
                currency = "CNY"
                onUpdate(
                    settings.copy(
                        aiInputPricePerMillion = 0.0,
                        aiOutputPricePerMillion = 0.0,
                        aiCurrency = "CNY"
                    )
                )
            }) { Text("本地免费") }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                onUpdate(
                    settings.copy(
                        aiInputPricePerMillion = inputPrice.toDoubleOrNull() ?: 0.0,
                        aiOutputPricePerMillion = outputPrice.toDoubleOrNull() ?: 0.0,
                        aiCurrency = currency
                    )
                )
            }) { Text("保存单价") }
            TextButton(onClick = {
                AiUsageStore.clear()
                usageTick++
            }) { Text("清空统计") }
        }
        Text(
            "参考：DeepSeek 输入 ¥2 / 输出 ¥8；OpenAI gpt-4o-mini 约 $0.15 / $0.60；本地 Ollama 为 0。实际以服务商账单为准。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp
        )
        Text(
            "只统计大模型调用；新闻 RSS 与音乐接口本身不产生费用。记录只含 token 数与模型名，不保存对话内容。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp
        )

        if (snapshot.recent.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(6.dp))
            Text(
                "最近调用",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            snapshot.recent.forEach { line ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        AiUsageStore.formatTime(line.at),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        line.model,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f),
                        maxLines = 1
                    )
                    Text(
                        "${formatTokens(line.promptTokens + line.completionTokens)} tokens",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        formatMoney(line.cost, snapshot.currency),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun UsageSummaryRow(
    label: String,
    requests: Int,
    tokens: Int,
    cost: Double,
    currency: String
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(58.dp)
        )
        Text(
            "$requests 次 · ${formatTokens(tokens)} tokens",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            formatMoney(cost, currency),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

private fun formatTokens(tokens: Int): String = when {
    tokens >= 1_000_000 -> String.format(Locale.US, "%.2fM", tokens / 1_000_000.0)
    tokens >= 1_000 -> String.format(Locale.US, "%.1fk", tokens / 1_000.0)
    else -> tokens.toString()
}

private fun formatMoney(amount: Double, currency: String): String {
    val symbol = if (currency == "USD") "$" else "¥"
    return symbol + String.format(Locale.US, "%.4f", amount)
}

@Composable
private fun InterestsCard(settings: AppSettings, onUpdate: (AppSettings) -> Unit) {
    SoftCard {
        SectionHeader("兴趣标签", "用于筛选每日新闻；不选则根据应用使用推断")
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Topics.ALL.forEach { topic ->
                FilterChip(
                    selected = settings.interests.contains(topic.id),
                    onClick = {
                        val next = if (settings.interests.contains(topic.id)) {
                            settings.interests - topic.id
                        } else {
                            settings.interests + topic.id
                        }
                        onUpdate(settings.copy(interests = next))
                    },
                    label = { Text(topic.label) }
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (settings.interests.isEmpty()) "当前：自动推断" else
                "已选 ${settings.interests.size} 个领域",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Android 不允许读取其他应用内的具体观看内容；这里用应用类别、使用时长与自选兴趣推断关注领域。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun NewsSourceCard(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    onRefreshNews: () -> Unit
) {
    var feeds by remember(settings.newsFeeds) { mutableStateOf(settings.newsFeeds) }

    SoftCard {
        SectionHeader("新闻源", "公开 RSS，每行一个地址")
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = feeds,
            onValueChange = { feeds = it },
            label = { Text("RSS 地址") },
            minLines = 4,
            maxLines = 8,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                onUpdate(settings.copy(newsFeeds = feeds.trim()))
            }) { Text("保存") }
            Spacer(Modifier.width(6.dp))
            TextButton(onClick = {
                feeds = AppSettings.DEFAULT_NEWS_FEEDS
                onUpdate(settings.copy(newsFeeds = AppSettings.DEFAULT_NEWS_FEEDS))
            }) { Text("恢复默认") }
        }
        TextButton(onClick = onRefreshNews) {
            Text("立即刷新今日新闻")
        }
        Text(
            "默认聚合 15 个中英文 RSS（少数派、IT之家、新浪、中新网、界面、Lobsters、The Verge、Ars Technica、ScienceDaily、MIT Tech Review、UN News 等），并自动合并 Hacker News 与 GDELT 全球新闻索引。GDELT 有频率限制，失败时自动跳过。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun MusicTasteCard(settings: AppSettings, onUpdate: (AppSettings) -> Unit) {
    val uriHandler = LocalUriHandler.current
    var clientId by remember(settings.jamendoClientId) {
        mutableStateOf(settings.jamendoClientId)
    }

    SoftCard {
        SectionHeader("音乐口味", "决定每日歌单的类型")
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MusicGenres.ALL.forEach { genre ->
                FilterChip(
                    selected = settings.musicGenres.contains(genre.id),
                    onClick = {
                        val next = if (settings.musicGenres.contains(genre.id)) {
                            settings.musicGenres - genre.id
                        } else {
                            settings.musicGenres + genre.id
                        }
                        onUpdate(settings.copy(musicGenres = next))
                    },
                    label = { Text(genre.label) }
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Android 不允许读取其他音乐 App 的播放记录，所以这里用「常用音乐类应用 + 自选类型」来组合，而不是声称读取了你的听歌历史。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp
        )

        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = clientId,
            onValueChange = { clientId = it },
            label = { Text("Jamendo Client ID（完整歌曲）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                onUpdate(settings.copy(jamendoClientId = clientId.trim()))
            }) { Text("保存") }
            Spacer(Modifier.width(6.dp))
            TextButton(onClick = {
                runCatching { uriHandler.openUri("https://developer.jamendo.com/v3.0") }
            }) { Text("申请 Client ID") }
        }
        Text(
            "多源聚合：Audius（免 Key 完整曲库）+ Jamendo（填 Client ID 后加入）+ iTunes（试听兜底）。只聚合公开、可授权的音乐接口，不抓取未授权版权站点。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp
        )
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
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
private fun DataCard(cachedDays: Int, onClearClick: () -> Unit) {
    SoftCard {
        SectionHeader("本地数据", "保存在应用私有目录")
        Spacer(Modifier.height(8.dp))
        Text(
            "当前缓存 $cachedDays 天日报。联网是可选的：关闭后不会发起任何网络请求，已缓存的新闻与歌单仍可离线查看。",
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
private fun FurtherReadingCard() {
    val uriHandler = LocalUriHandler.current
    SoftCard {
        SectionHeader("延伸阅读", "公共卫生机构与医学媒体的科普文章")
        Spacer(Modifier.height(8.dp))
        References.READING.forEach { (label, url) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { runCatching { uriHandler.openUri(url) } }
                    .padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "↗",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Text(
            "这些页面用于解释建议背后的科学依据，打开会跳转浏览器并消耗网络。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 15.sp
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
