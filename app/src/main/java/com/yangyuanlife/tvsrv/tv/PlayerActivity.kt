package com.yangyuanlife.tvsrv.tv

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.ui.PlayerView
import com.yangyuanlife.tvsrv.tv.ui.Accent
import com.yangyuanlife.tvsrv.tv.ui.Bg
import com.yangyuanlife.tvsrv.tv.ui.FocusCard
import com.yangyuanlife.tvsrv.tv.ui.PrimaryButton
import com.yangyuanlife.tvsrv.tv.ui.TextMain
import com.yangyuanlife.tvsrv.tv.ui.TextMuted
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
    private var videoWidth = 0
    private var autoSoftTried = false
    private var usingSoftware = false
    private var playerState by mutableStateOf<ExoPlayer?>(null)
    private var errorState by mutableStateOf("")
    private lateinit var api: TvApi
    private lateinit var baseRec: Progress
    private val bg = CoroutineScope(Dispatchers.IO + Job())
    private val mainHandler = Handler(Looper.getMainLooper())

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

        startPlayer(url, preferSoftware = false)

        setContent {
            val currentPlayer = playerState
            Box(modifier = Modifier.fillMaxSize().background(Bg)) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = true
                            // TextureView 对部分 Android TV 的 SurfaceView 黑屏更兼容
                            setSurfaceType(PlayerView.SURFACE_TYPE_TEXTURE_VIEW)
                            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                            controllerShowTimeoutMs = 3500
                        }
                    },
                    update = { view -> view.setPlayer(currentPlayer) },
                    modifier = Modifier.fillMaxSize()
                )

                val err = errorState
                if (err.isNotBlank()) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color(0xDD0B0D12)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(40.dp)) {
                            Text("画面解码失败", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(12.dp))
                            Text(err, color = TextMuted, fontSize = 16.sp, maxLines = 4)
                            Spacer(Modifier.height(24.dp))
                            if (!usingSoftware) {
                                    PrimaryButton(
                                        text = "切换系统软解重试",
                                        onClick = { restartPlayer(preferSoftware = true) }
                                    )
                                Spacer(Modifier.height(16.dp))
                            }
                            FocusCard(
                                onClick = { reportNow(); releasePlayer(); finish() },
                                modifier = Modifier.width(160.dp).height(48.dp),
                                rounded = 8.dp
                            ) {
                                Text("返回", color = Accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            BackHandler {
                reportNow()
                releasePlayer()
                finish()
            }
            LaunchedEffect(Unit) {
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

    private fun startPlayer(url: String, preferSoftware: Boolean) {
        usingSoftware = preferSoftware
        val renderersFactory = DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            // 硬件解码失败时自动回退到系统软件解码器
            .setEnableDecoderFallback(true)
        if (preferSoftware) {
            renderersFactory.setMediaCodecSelector(SOFTWARE_CODECS)
        }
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
                        if (playbackState == Player.STATE_READY) {
                            if (!resumeDone) {
                                resumeDone = true
                                if (resumeMs > 5_000) seekTo(resumeMs)
                            }
                            // 有些电视硬解不报错但只出声音不出画面，4 秒后自动切软解兜底一次
                            if (!autoSoftTried && !usingSoftware && videoWidth <= 0) {
                                autoSoftTried = true
                                mainHandler.postDelayed({
                                    if (!released && videoWidth <= 0 && player?.playbackState == Player.STATE_READY) {
                                        Log.w(TAG, "未检测到视频画面输出，自动切换软解重试")
                                        restartPlayer(preferSoftware = true)
                                    }
                                }, 4_000)
                            }
                        }
                    }

                    override fun onVideoSizeChanged(size: VideoSize) {
                        videoWidth = size.width
                        Log.i(TAG, "视频尺寸 ${size.width}x${size.height} rotation=${size.rotationDegrees} 软解=$usingSoftware")
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "播放错误 ${error.errorCodeName}: ${error.message}", error)
                        errorState = "播放失败：${error.errorCodeName}\n${error.message.orEmpty()}"
                    }
                })
                prepare()
                playWhenReady = true
            }
        playerState = player
        lastReportMs = resumeMs
    }

    private fun restartPlayer(preferSoftware: Boolean) {
        val pos = player?.currentPosition ?: 0L
        val url = intent.getStringExtra("url").orEmpty()
        errorState = ""
        player?.release()
        player = null
        released = false
        resumeMs = pos.coerceAtLeast(0L)
        resumeDone = false
        videoWidth = 0
        startPlayer(url, preferSoftware)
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
        mainHandler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        playerState = null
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

    companion object {
        private const val TAG = "TVSrvPlayer"

        // 只保留系统软件解码器（OMX.google / c2.android 等），绕开电视有缺陷的硬件解码
        private val SOFTWARE_CODECS = MediaCodecSelector { mime, secure, tunneling ->
            val all = MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling)
            val sw = all.filter { info ->
                val n = info.name
                n.startsWith("OMX.google.") || n.startsWith("c2.android.") ||
                    n.contains("software", ignoreCase = true) || n.contains(".sw.", ignoreCase = true)
            }
            sw.ifEmpty { all }
        }
    }
}
