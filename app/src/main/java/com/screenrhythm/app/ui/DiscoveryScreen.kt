package com.screenrhythm.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.screenrhythm.app.music.MusicGenre
import com.screenrhythm.app.music.Playlist
import com.screenrhythm.app.music.Track
import com.screenrhythm.app.net.NetKind
import com.screenrhythm.app.net.NetworkDecision
import com.screenrhythm.app.net.NetworkSnapshot
import com.screenrhythm.app.news.NewsDigest
import com.screenrhythm.app.news.NewsItem
import com.screenrhythm.app.util.Fmt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiscoveryScreen(
    state: UiState,
    onEnter: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefreshNews: () -> Unit,
    onRefreshPlaylist: () -> Unit,
    onOpenNews: (NewsItem) -> Unit,
    onPlayTrack: (Track) -> Unit
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { onEnter() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "发现",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "根据你的使用习惯与自选兴趣，每天更新",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            NetworkChip(state.network)
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Settings, contentDescription = "设置")
            }
        }

        TabRow(
            selectedTabIndex = tab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                text = { Text("今日新闻") }
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                text = { Text("每日歌单") }
            )
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(remember { ScrollState(0) })
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 24.dp)
        ) {
            if (tab == 0) {
                NewsSection(
                    state = state,
                    onRefresh = onRefreshNews,
                    onOpenSettings = onOpenSettings,
                    onOpenNews = onOpenNews
                )
            } else {
                MusicSection(
                    state = state,
                    onRefresh = onRefreshPlaylist,
                    onOpenSettings = onOpenSettings,
                    onPlayTrack = onPlayTrack
                )
            }

            Spacer(Modifier.height(18.dp))
            Text(
                "新闻来自公开 RSS，AI 只负责排序与推荐理由；歌单为 Apple iTunes 的 30 秒试听片段。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun NetworkChip(snapshot: NetworkSnapshot) {
    val color = when {
        !snapshot.masterEnabled || snapshot.kind == NetKind.NONE -> Color(0xFFE57373)
        snapshot.metered -> Color(0xFFF2B880)
        else -> Color(0xFF5ED3B4)
    }
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.14f)) {
        Row(
            Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(5.dp))
            Text(
                snapshot.label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun NewsSection(
    state: UiState,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNews: (NewsItem) -> Unit
) {
    if (state.profileTopics.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "为你关注",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            state.profileTopics.forEach { topic ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                ) {
                    Text(
                        topic.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    when {
        state.newsLoading -> LoadingCard("正在抓取 RSS 并按兴趣排序…")

        state.news == null && state.newsError != null -> DiscoveryError(
            message = state.newsError ?: "无法联网",
            onRetry = onRefresh,
            onSettings = onOpenSettings,
            retryLabel = "联网加载"
        )

        state.news == null -> SoftCard {
            Text(
                "还没有新闻内容。点击下方按钮联网加载今天的候选新闻。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onRefresh) { Text("加载今日新闻") }
        }

        else -> {
            val digest = state.news ?: return
            val sourceCount = digest.items.map { it.source }.distinct().size
            val label = buildString {
                append("${digest.items.size} 条 · $sourceCount 个来源")
                if (digest.aiUsed) append(" · AI 排序与理由") else append(" · 本地兴趣排序")
                append(" · ${digest.topics.take(3).joinToString(" / ")}")
            }
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            if (state.newsError != null) {
                Text(
                    "刷新失败：${state.newsError}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(8.dp))
            }

            digest.items.forEachIndexed { index, item ->
                NewsCard(index + 1, item) { onOpenNews(item) }
                Spacer(Modifier.height(10.dp))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("刷新今日新闻")
                }
                Spacer(Modifier.weight(1f))
                Text(
                    if (digest.aiUsed) "AI 已参与排序" else "未启用 AI",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun NewsCard(index: Int, item: NewsItem, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "$index",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    item.source,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (item.publishedAt > 0) {
                    Text(
                        timeAgo(item.publishedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 21.sp
            )
            if (item.summary.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    item.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 18.sp
                )
            }
            if (!item.reason.isNullOrBlank()) {
                Spacer(Modifier.height(9.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
                ) {
                    Text(
                        "为什么推荐：${item.reason}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        lineHeight = 16.sp
                    )
                }
            }
            if (item.topics.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    item.topics.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MusicSection(
    state: UiState,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayTrack: (Track) -> Unit
) {
    when {
        state.playlistLoading -> LoadingCard("正在生成今天的试听歌单…")

        state.playlist == null && state.playlistError != null -> DiscoveryError(
            message = state.playlistError ?: "无法联网",
            onRetry = onRefresh,
            onSettings = onOpenSettings,
            retryLabel = "联网加载"
        )

        state.playlist == null -> SoftCard {
            Text(
                "还没有歌单。点击下方按钮，根据你选择的音乐类型生成今天的 30 秒试听。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onRefresh) { Text("生成今日歌单") }
        }

        else -> {
            val playlist = state.playlist ?: return
            MoodHeader(playlist)
            Spacer(Modifier.height(10.dp))
            if (state.playlistError != null) {
                Text(
                    "刷新失败：${state.playlistError}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(8.dp))
            }
            playlist.tracks.forEach { track ->
                TrackRow(track) { onPlayTrack(track) }
                Spacer(Modifier.height(6.dp))
            }
            TextButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("换一组")
            }
        }
    }
}

@Composable
private fun MoodHeader(playlist: Playlist) {
    val labels = playlist.genres.mapNotNull { id ->
        com.screenrhythm.app.music.MusicGenres.byId(id)?.label
    }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                            Color.Transparent
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Text(
                "今日氛围",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                labels.ifEmpty { listOf("轻音乐") }.joinToString(" · "),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            val fullCount = playlist.tracks.count { it.isFull }
            val sources = playlist.tracks.map { it.sourceLabel }
                .distinct()
                .joinToString(" / ")
            Text(
                when {
                    fullCount == playlist.tracks.size && fullCount > 0 ->
                        "完整歌曲 · 多源聚合（$sources）"

                    fullCount > 0 -> "多源聚合 · $fullCount 首完整 + 试听"
                    else -> "30 秒试听 · $sources"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "聚合 Audius、Jamendo、iTunes 等公开音乐源；填写 Jamendo Client ID 可加入 CC 完整曲目。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TrackRow(track: Track, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(54.dp).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "♪",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (track.artworkUrl != null) {
                    AsyncImage(
                        model = track.artworkUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    track.genreLabel + " · " + if (track.isFull) {
                        Fmt.clockDuration(track.durationSec * 1000)
                    } else {
                        "30 秒试听"
                    } + " · " + track.sourceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                Modifier.size(38.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "播放",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DiscoveryError(
    message: String,
    onRetry: () -> Unit,
    onSettings: () -> Unit,
    retryLabel: String
) {
    SoftCard {
        Text(
            "暂时无法加载",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 18.sp
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onRetry) { Text(retryLabel) }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onSettings) { Text("网络设置") }
        }
    }
}

@Composable
private fun LoadingCard(text: String) {
    SoftCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun timeAgo(millis: Long): String {
    val diff = System.currentTimeMillis() - millis
    return when {
        diff < 60_000 -> "刚刚"
        diff < 3_600_000 -> "${(diff / 60_000).coerceAtLeast(1)} 分钟前"
        diff < 86_400_000 -> "${diff / 3_600_000} 小时前"
        diff < 7L * 86_400_000 -> "${diff / 86_400_000} 天前"
        else -> SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(millis))
    }
}
