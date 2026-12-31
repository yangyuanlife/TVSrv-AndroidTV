package com.yangyuanlife.tvsrv.tv

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.LayoutInflater
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.yangyuanlife.tvsrv.tv.ui.Surface
import com.yangyuanlife.tvsrv.tv.ui.TextMain
import com.yangyuanlife.tvsrv.tv.ui.TextMuted
import com.yangyuanlife.tvsrv.tv.ui.formatTime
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
    private var controlsVisible by mutableStateOf(false)
    private var playing by mutableStateOf(true)
    private var positionMs by mutableStateOf(0L)
    private var durationMs by mutableStateOf(0L)

    private lateinit var prefs: Prefs
    private lateinit var server: String
    private lateinit var username: String
    private lateinit var baseRec: Progress
    private var episodeLabels: List<String> = emptyList()
    private var episodeUrls: List<String> = emptyList()
    private var episodeIndex = 0

    private val bg = CoroutineScope(Dispatchers.IO + Job())
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val i = intent
        val url = i.getStringExtra("url").orEmpty()
        server = i.getStringExtra("server").orEmpty()
        username = i.getStringExtra("username").orEmpty()
        resumeMs = i.getLongExtra("resumeMs", 0L).coerceAtLeast(0L)
        episodeLabels = i.getStringArrayListExtra("episodeLabels").orEmpty()
        episodeUrls = i.getStringArrayListExtra("episodeUrls").orEmpty()
        episodeIndex = i.getIntExtra("episodeIndex", 0).coerceIn(0, episodeUrls.lastIndex.coerceAtLeast(0))

        prefs = Prefs(this)
        baseRec = Progress(
            categoryId = i.getStringExtra("categoryId").orEmpty(),
            seriesId = i.getStringExtra("seriesId").orEmpty(),
            seriesName = i.getStringExtra("seriesName").orEmpty(),
            episodeLabel = episodeLabels.getOrNull(episodeIndex)
                ?: i.getStringExtra("episodeLabel").orEmpty()
        )

        if (url.isBlank() || server.isBlank()) {
            finish()
            return
        }

        startPlayer(url, preferSoftware = false)

        setContent {
            val currentPlayer = playerState
            val showControls = controlsVisible
            val err = errorState
            val playFocus = remember { FocusRequester() }
            LaunchedEffect(showControls) { if (showControls) playFocus.requestFocus() }
            LaunchedEffect(showControls) {
                if (!showControls) return@LaunchedEffect
                while (isActive) {
                    positionMs = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
                    durationMs = player?.duration?.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
                    delay(500)
                }
            }

            Box(modifier = Modifier.fillMaxSize().background(Bg)) {
                AndroidView(
                    factory = { ctx ->
                        // 通过 XML 的 surface_type=texture_view 绕开部分 Android TV 的 SurfaceView 黑屏
                        LayoutInflater.from(ctx).inflate(R.layout.player_view, null) as PlayerView
                    },
                    update = { view -> view.setPlayer(currentPlayer) },
                    modifier = Modifier.fillMaxSize()
                )

                if (showControls && err.isBlank()) {
                    ControlBar(
                        title = baseRec.seriesName,
                        episodeLabel = baseRec.episodeLabel,
                        playing = playing,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        canPrev = episodeIndex > 0,
                        canNext = episodeIndex < episodeUrls.lastIndex,
                        hasMultiple = episodeUrls.size > 1,
                        playFocus = playFocus,
                        onTogglePlay = { togglePlay() },
                        onPrev = { switchEpisode(-1) },
                        onNext = { switchEpisode(1) },
                        onClose = { hideControls(resume = true) }
                    )
                }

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

            // 错误态下把返回键交给系统退出；正常播放时的返回键由 dispatchKeyEvent 处理
            BackHandler(enabled = err.isNotBlank()) {
                reportNow()
                releasePlayer()
                finish()
            }
            LaunchedEffect(Unit) {
                while (isActive) {
                    delay(1_000)
                    if (player == null) break
                    val pos = player!!.currentPosition.coerceAtLeast(0L)
                    if (pos - lastReportMs >= 5_000) reportNow()
                }
            }
        }
    }

    /**
     * 遥控器按键规则：
     * - 隐藏控制条时按暂停/播放键：暂停并弹出控制条；控制条打开时再按该键：恢复播放并关闭控制条
     * - 控制条打开时按返回键：只关闭控制条，不退出播放；关闭后再按返回键才退出播放器
     * - 控制条隐藏时按左/右键：立即快退/快进 10 秒，不弹出控制条
     * - 控制条打开时按左/右键：交给焦点系统移动按钮焦点
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && errorState.isBlank()) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_MEDIA_PAUSE,
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.KEYCODE_MEDIA_PLAY -> {
                    toggleControls()
                    return true
                }
                KeyEvent.KEYCODE_BACK -> {
                    if (controlsVisible) {
                        hideControls(resume = true)
                    } else {
                        reportNow()
                        releasePlayer()
                        finish()
                    }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (!controlsVisible) {
                        seekBy(if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -10_000L else 10_000L)
                        return true
                    }
                }
                KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                    switchEpisode(if (event.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) 1 else -1)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun toggleControls() {
        if (controlsVisible) {
            hideControls(resume = true)
        } else {
            player?.pause()
            controlsVisible = true
        }
    }

    private fun hideControls(resume: Boolean) {
        controlsVisible = false
        if (resume && player?.playbackState == Player.STATE_READY) player?.playWhenReady = true
    }

    private fun togglePlay() {
        val p = player ?: return
        p.playWhenReady = !p.playWhenReady
    }

    private fun seekBy(deltaMs: Long) {
        val p = player ?: return
        val dur = p.duration
        val target = (p.currentPosition + deltaMs).coerceAtLeast(0L).let {
            if (dur != C.TIME_UNSET && dur > 0) it.coerceAtMost(dur) else it
        }
        p.seekTo(target)
        positionMs = target
        reportNow()
    }

    private fun switchEpisode(delta: Int) {
        if (episodeUrls.size <= 1) return
        val next = (episodeIndex + delta).coerceIn(0, episodeUrls.lastIndex)
        if (next == episodeIndex) return
        reportNow() // 先保存当前剧集的进度，再切换 baseRec
        episodeIndex = next
        baseRec = baseRec.copy(episodeLabel = episodeLabels.getOrNull(next) ?: "第${next + 1}集")
        controlsVisible = false
        restartPlayer(url = episodeUrls[next], preferSoftware = usingSoftware, resume = 0L)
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
                        } else if (playbackState == Player.STATE_ENDED && episodeIndex < episodeUrls.lastIndex) {
                            mainHandler.post { if (!released) switchEpisode(1) }
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        playing = isPlaying
                    }

                    override fun onVideoSizeChanged(size: VideoSize) {
                        videoWidth = size.width
                        Log.i(TAG, "视频尺寸 ${size.width}x${size.height} 软解=$usingSoftware")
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

    private fun restartPlayer(
        preferSoftware: Boolean,
        url: String = intent.getStringExtra("url").orEmpty(),
        resume: Long = -1L
    ) {
        val pos = if (resume >= 0) resume else (player?.currentPosition ?: 0L)
        errorState = ""
        player?.release()
        player = null
        released = false
        resumeMs = pos.coerceAtLeast(0L)
        resumeDone = false
        videoWidth = 0
        autoSoftTried = false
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
                prefs.saveProgress(server, username, rec)
            } catch (_: Exception) {
                // 本地存储异常时静默，不影响播放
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

@Composable
private fun BoxScope.ControlBar(
    title: String,
    episodeLabel: String,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    canPrev: Boolean,
    canNext: Boolean,
    hasMultiple: Boolean = true,
    playFocus: FocusRequester,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    val pct = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(Color(0xE6101218))
            .padding(horizontal = 48.dp, vertical = 22.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "$title  ·  $episodeLabel",
                color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1
            )
            Text(
                "${formatTime(positionMs / 1000)} / ${formatTime(durationMs / 1000)}",
                color = TextMuted, fontSize = 15.sp
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .background(Surface)
        ) {
            Box(Modifier.fillMaxWidth(pct).height(6.dp).background(Accent))
        }
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasMultiple) {
                FocusCard(
                    onClick = onPrev,
                    modifier = Modifier.width(150.dp).height(52.dp),
                    rounded = 8.dp
                ) {
                    Text("⏮ 上一集", color = if (canPrev) TextMain else TextMuted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(18.dp))
            }
            PrimaryButton(
                text = if (playing) "⏸ 暂停" else "▶ 播放",
                onClick = onTogglePlay,
                modifier = Modifier.focusRequester(playFocus)
            )
            Spacer(Modifier.width(18.dp))
            if (hasMultiple) {
                FocusCard(
                    onClick = onNext,
                    modifier = Modifier.width(150.dp).height(52.dp),
                    rounded = 8.dp
                ) {
                    Text("⏭ 下一集", color = if (canNext) TextMain else TextMuted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(18.dp))
            }
            FocusCard(
                onClick = onClose,
                modifier = Modifier.width(140.dp).height(52.dp),
                rounded = 8.dp
            ) {
                Text("✕ 关闭控制条", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "按暂停键打开控制条 · 有控制条时按返回键关闭 · 关闭后左右键直接快退/快进 10 秒",
            color = TextMuted, fontSize = 13.sp
        )
    }
}
