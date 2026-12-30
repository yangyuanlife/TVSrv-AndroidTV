package com.yangyuanlife.tvsrv.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.yangyuanlife.tvsrv.tv.ui.Bg
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PlayerActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    private var released = false
    private var lastReportMs = 0L
    private var resumeDone = false
    private var resumeMs = 0L
    private lateinit var api: TvApi
    private lateinit var baseRec: Progress
    private val bg = CoroutineScope(Dispatchers.IO + Job())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val i = intent
        val url = i.getStringExtra("url").orEmpty()
        val server = i.getStringExtra("server").orEmpty()
        val token = i.getStringExtra("token").orEmpty()
        resumeMs = i.getLongExtra("resumeMs", 0L).coerceAtLeast(0L)

        api = TvApi(server, token)
        baseRec = Progress(
            categoryId = i.getStringExtra("categoryId").orEmpty(),
            seriesId = i.getStringExtra("seriesId").orEmpty(),
            seriesName = i.getStringExtra("seriesName").orEmpty(),
            episodeLabel = i.getStringExtra("episodeLabel").orEmpty()
        )

        if (url.isBlank() || server.isBlank()) {
            finish()
            return
        }

        val renderersFactory = DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(8_000, 24_000, 1_000, 2_000)
            .build()

        player = ExoPlayer.Builder(this)
            .setRenderersFactory(renderersFactory)
            .setLoadControl(loadControl)
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(url))
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY && !resumeDone) {
                            resumeDone = true
                            if (resumeMs > 5_000) seekTo(resumeMs)
                        }
                    }
                })
                prepare()
                playWhenReady = true
            }
        lastReportMs = resumeMs

        setContent {
            BackHandler {
                reportNow()
                releasePlayer()
                finish()
            }
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = true
                        setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                        controllerShowTimeoutMs = 3500
                        setPlayer(player)
                    }
                },
                modifier = Modifier.fillMaxSize().background(Bg)
            )
            androidx.compose.runtime.LaunchedEffect(Unit) {
                while (isActive) {
                    delay(1_000)
                    val p = player ?: break
                    val pos = p.currentPosition.coerceAtLeast(0L)
                    if (pos - lastReportMs >= 5_000) {
                        reportNow()
                    }
                }
            }
        }
    }

    private fun reportNow() {
        val p = player ?: return
        val posMs = p.currentPosition.coerceAtLeast(0L)
        if (posMs <= 0) return
        val rawDur = p.duration
        val durSec = if (rawDur == C.TIME_UNSET || rawDur <= 0) 0.0 else rawDur / 1000.0
        lastReportMs = posMs
        val rec = baseRec.copy(position = posMs / 1000.0, duration = durSec)
        bg.launch {
            try {
                api.saveProgress(rec)
            } catch (_: Exception) {
                // 网络异常时静默，不影响播放
            }
        }
    }

    private fun releasePlayer() {
        if (released) return
        released = true
        player?.release()
        player = null
    }

    override fun onStop() {
        super.onStop()
        reportNow()
    }

    override fun onDestroy() {
        super.onDestroy()
        reportNow()
        releasePlayer()
    }
}
