package com.screenrhythm.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.screenrhythm.app.music.MusicPlayer
import com.screenrhythm.app.music.Track
import com.screenrhythm.app.util.Fmt
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun PlayerScreen(
    track: Track,
    player: MusicPlayer,
    onClose: () -> Unit,
    onToggle: () -> Unit,
    onSeek: (Int) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }

    LaunchedEffect(player.isPlaying) {
        while (player.isPlaying) {
            player.tick()
            delay(400)
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF0B1014))) {
        SceneryArt(track.mood)
        AsyncImage(
            model = track.sceneryUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.92f)
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        Color.Black.copy(alpha = 0.30f),
                        Color.Black.copy(alpha = 0.10f),
                        Color.Black.copy(alpha = 0.82f)
                    )
                )
            )
        )

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "关闭", tint = Color.White)
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.16f)
                ) {
                    Text(
                        if (track.isFull) "完整歌曲" else "30 秒试听",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = track.artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(14.dp))
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        track.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        track.genreLabel + " · 氛围风景",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.62f)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            if (track.note.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.12f)
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Text(
                            "歌曲手记",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.56f)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            track.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.92f),
                            lineHeight = 20.sp
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            val max = player.durationMs.coerceAtLeast(1).toFloat()
            Slider(
                value = if (dragging) dragValue else player.positionMs.toFloat().coerceIn(0f, max),
                onValueChange = {
                    dragging = true
                    dragValue = it
                },
                onValueChangeFinished = {
                    onSeek(dragValue.toInt())
                    dragging = false
                },
                valueRange = 0f..max,
                colors = androidx.compose.material3.SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                )
            )
            Row(Modifier.fillMaxWidth()) {
                Text(
                    Fmt.clockDuration(player.positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.65f)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    Fmt.clockDuration(player.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
            ) {
                IconButton(onClick = onPrevious) {
                    Icon(
                        Icons.Default.KeyboardArrowLeft,
                        contentDescription = "上一首",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(Modifier.width(18.dp))
                Box(
                    Modifier.size(66.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.20f))
                        .clickable { onToggle() },
                    contentAlignment = Alignment.Center
                ) {
                    if (player.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        PlayPauseGlyph(player.isPlaying)
                    }
                }
                Spacer(Modifier.width(18.dp))
                IconButton(onClick = onNext) {
                    Icon(
                        Icons.Default.KeyboardArrowRight,
                        contentDescription = "下一首",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            if (player.error != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    player.error ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFFB4AB),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(
                buildString {
                    append("氛围图 · Lorem Picsum ｜ ${track.sourceLabel}")
                    if (track.isFull) append("（完整播放）")
                    if (track.licenseUrl != null) append(" ｜ CC 授权")
                },
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.52f)
            )
        }
    }
}

@Composable
private fun PlayPauseGlyph(playing: Boolean) {
    Canvas(Modifier.size(26.dp)) {
        if (playing) {
            val barWidth = size.width * 0.22f
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(size.width * 0.18f, 0f),
                size = Size(barWidth, size.height),
                cornerRadius = CornerRadius(2f, 2f)
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(size.width * 0.60f, 0f),
                size = Size(barWidth, size.height),
                cornerRadius = CornerRadius(2f, 2f)
            )
        } else {
            val path = Path().apply {
                moveTo(size.width * 0.28f, 0f)
                lineTo(size.width, size.height / 2f)
                lineTo(size.width * 0.28f, size.height)
                close()
            }
            drawPath(path, Color.White)
        }
    }
}

/** 没有网络图片时的本地"风景"兜底：渐变天空 + 山峦 + 太阳。 */
@Composable
private fun SceneryArt(mood: String) {
    val palettes = listOf(
        listOf(Color(0xFF0B1B2B), Color(0xFF123B4A), Color(0xFF2B6E6A)),
        listOf(Color(0xFF1B1230), Color(0xFF3A2450), Color(0xFF8A5A6E)),
        listOf(Color(0xFF141A10), Color(0xFF2C3A1E), Color(0xFF6D7F4B)),
        listOf(Color(0xFF101423), Color(0xFF2A3350), Color(0xFF7A7FA8))
    )
    val colors = palettes[abs(mood.hashCode()) % palettes.size]
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(colors))
        drawCircle(
            color = Color.White.copy(alpha = 0.22f),
            radius = size.minDimension * 0.16f,
            center = Offset(size.width * 0.72f, size.height * 0.28f)
        )
        val back = Path().apply {
            moveTo(0f, size.height * 0.72f)
            lineTo(size.width * 0.28f, size.height * 0.48f)
            lineTo(size.width * 0.55f, size.height * 0.70f)
            lineTo(size.width * 0.78f, size.height * 0.52f)
            lineTo(size.width, size.height * 0.74f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(back, Color.Black.copy(alpha = 0.25f))

        val front = Path().apply {
            moveTo(0f, size.height * 0.82f)
            lineTo(size.width * 0.22f, size.height * 0.66f)
            lineTo(size.width * 0.46f, size.height * 0.84f)
            lineTo(size.width * 0.72f, size.height * 0.62f)
            lineTo(size.width, size.height * 0.86f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(front, Color.Black.copy(alpha = 0.38f))
    }
}
