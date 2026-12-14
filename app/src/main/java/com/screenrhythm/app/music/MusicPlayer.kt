package com.screenrhythm.app.music

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 一个很小的前台试听播放器：只播放 iTunes 提供的 30 秒预览。 */
class MusicPlayer(private val context: Context) {

    private var player: MediaPlayer? = null
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var focusRequest: AudioFocusRequest? = null

    var isPlaying by mutableStateOf(false)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var positionMs by mutableStateOf(0)
        private set
    var durationMs by mutableStateOf(30_000)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun play(url: String) {
        release()
        error = null
        isLoading = true
        positionMs = 0
        durationMs = 30_000

        requestFocus()

        runCatching {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            mp.setDataSource(url)
            mp.setOnPreparedListener { prepared ->
                isLoading = false
                durationMs = prepared.duration.coerceAtLeast(1)
                prepared.start()
                isPlaying = true
            }
            mp.setOnCompletionListener {
                isPlaying = false
                positionMs = durationMs
            }
            mp.setOnErrorListener { _, what, extra ->
                error = "试听加载失败（$what/$extra）"
                isLoading = false
                isPlaying = false
                true
            }
            mp.prepareAsync()
            player = mp
        }.onFailure {
            error = it.message ?: "无法播放该试听片段"
            isLoading = false
            isPlaying = false
        }
    }

    fun toggle() {
        val mp = player ?: return
        runCatching {
            if (mp.isPlaying) {
                mp.pause()
                isPlaying = false
            } else {
                mp.start()
                isPlaying = true
            }
        }.onFailure {
            error = "播放控制失败"
        }
    }

    fun seekTo(ms: Int) {
        val mp = player ?: return
        runCatching {
            mp.seekTo(ms.coerceIn(0, durationMs))
            positionMs = mp.currentPosition
        }
    }

    fun tick() {
        val mp = player ?: return
        if (mp.isPlaying) positionMs = mp.currentPosition
    }

    fun release() {
        runCatching { player?.release() }
        player = null
        isPlaying = false
        isLoading = false
        positionMs = 0
        abandonFocus()
    }

    private fun requestFocus() {
        runCatching {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                .setOnAudioFocusChangeListener { change ->
                    if (change <= AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                        runCatching {
                            player?.pause()
                            isPlaying = false
                        }
                    }
                }
                .build()
            audioManager.requestAudioFocus(request)
            focusRequest = request
        }
    }

    private fun abandonFocus() {
        runCatching {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            focusRequest = null
        }
    }
}
