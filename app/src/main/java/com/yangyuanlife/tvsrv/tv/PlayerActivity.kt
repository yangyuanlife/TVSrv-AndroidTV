package com.yangyuanlife.tvsrv.tv

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import androidx.media.session.MediaButtonReceiver
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderManager
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderMode
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegMediaSourceFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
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
    private var mediaSession: MediaSessionCompat? = null
    private var lastToggleAt = 0L
    private var holdSeekActive = false
    private var longPressActive = false
    private var lastHoldSeekAt = 0L
    private var pendingSeekMs = -1L
    private var enhanceLevel = 0
    private var decoderModeName = "AUTO"
    private var ffmpegDemuxTried = false
    private var decoderManager: DecoderManager? = null
    private var effectAutoDisabled = false
    private var watchdogEffectTried = false
    private var lastVideoFormat: Format? = null

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private var playerState by mutableStateOf<ExoPlayer?>(null)
    private var errorState by mutableStateOf("")
    private var errorHint by mutableStateOf("")
    private var controlsVisible by mutableStateOf(false)
    private var playing by mutableStateOf(true)
    private var positionMs by mutableStateOf(0L)
    private var durationMs by mutableStateOf(0L)
    private var seekFeedback by mutableStateOf<SeekFeedback?>(null)

    private lateinit var prefs: Prefs
    private lateinit var server: String
    private lateinit var username: String
    private lateinit var baseRec: Progress
    private var episodeLabels: List<String> = emptyList()
    private var episodeUrls: List<String> = emptyList()
    private var episodeIndex = 0

    private val bg = CoroutineScope(Dispatchers.IO + Job())
    private val mainHandler = Handler(Looper.getMainLooper())
    private val seekHideRunnable = Runnable { seekFeedback = null }
    private val holdSeekEndRunnable = Runnable { endHoldSeek() }
    private val blackScreenWatchdog = Runnable { onBlackScreenWatchdog() }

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

        enhanceLevel = prefs.enhanceLevel()
        decoderModeName = prefs.decoderMode()
        setupMediaSession()
        startPlayer(url)

        setContent {
            val currentPlayer = playerState
            val showControls = controlsVisible
            val err = errorState
            val feedback = seekFeedback
            val playFocus = remember { FocusRequester() }
            LaunchedEffect(showControls) { if (showControls) playFocus.requestFocus() }

            // 持续轮询播放进度，快进进度条与控制条都能实时反映位置
            LaunchedEffect(currentPlayer) {
                while (isActive) {
                    positionMs = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
                    durationMs = player?.duration?.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
                    delay(350)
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
                        enhanceLabel = VideoEnhance.enhanceLabel(enhanceLevel),
                        decoderLabel = VideoEnhance.decoderLabel(activeDecoderName()),
                        playFocus = playFocus,
                        onCycleEnhance = { cycleEnhance() },
                        onCycleDecoder = { cycleDecoder() },
                        onTogglePlay = {
                            val p = player
                            if (p != null) {
                                val willPlay = !p.playWhenReady
                                p.playWhenReady = willPlay
                                // 用中间键点“播放”时，直接恢复播放并收起控制条
                                if (willPlay) hideControls(resume = true)
                            }
                        },
                        onPrev = { switchEpisode(-1) },
                        onNext = { switchEpisode(1) },
                        onClose = { hideControls(resume = true) }
                    )
                } else if (feedback != null && err.isBlank()) {
                    // 快进/快退时只显示进度条，不弹出控制条
                    SeekOverlay(
                        feedback = feedback,
                        positionMs = positionMs,
                        durationMs = durationMs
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
                            if (errorHint.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Text(errorHint, color = Accent, fontSize = 14.sp, maxLines = 4)
                            }
                            Spacer(Modifier.height(24.dp))
                            if (!isFfmpegMode()) {
                                PrimaryButton(
                                    text = "切换 FFmpeg 软解重试",
                                    onClick = { restartPlayer(forceFfmpeg = true) }
                                )
                                Spacer(Modifier.height(16.dp))
                            } else {
                                PrimaryButton(
                                    text = "切换自动模式重试",
                                    onClick = {
                                        decoderModeName = "AUTO"
                                        prefs.saveDecoderMode("AUTO")
                                        restartPlayer()
                                    }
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
     * - 隐藏控制条时按播放/暂停键或方向键中间的 OK/确认键：暂停并弹出控制条；
     *   控制条打开时再按媒体播放/暂停键：恢复播放并关闭控制条；
     *   控制条打开时按 OK/确认键：交给焦点系统点击当前聚焦按钮（默认焦点在“播放”按钮，
     *   点击即恢复播放并收起控制条）
     * - 控制条打开时按返回键：只关闭控制条，不退出播放；关闭后再按返回键才退出播放器
     * - 控制条隐藏时按左/右键：单击快退/快进 10 秒并自动播放；按住不放按 max(10 秒, 总长/60)
     *   持续快退/快进，松手或 1.5 秒无按键后定位到最新位置并自动播放；只显示进度条，不弹出控制条
     * - 控制条打开时按左/右键：交给焦点系统移动按钮焦点
     *
     * 兼容三类电视遥控器：媒体键作为 KeyEvent 送入 Activity、
     * 通过系统媒体会话广播 ACTION_MEDIA_BUTTON、以及把中间 OK 键映射为 DPAD_CENTER/ENTER。
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (errorState.isBlank()) {
            val code = event.keyCode
            if (code != KeyEvent.KEYCODE_DPAD_UP && code != KeyEvent.KEYCODE_DPAD_DOWN &&
                code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT &&
                code != KeyEvent.KEYCODE_ENTER && code != KeyEvent.KEYCODE_DPAD_CENTER) {
                Log.d(TAG, "KeyEvent keyCode=$code action=${event.action} repeat=${event.repeatCount}")
            }
            if (isToggleKey(code)) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    handleMediaToggle()
                } else if (event.action == KeyEvent.ACTION_UP &&
                    SystemClock.elapsedRealtime() - lastToggleAt > 600L
                ) {
                    // 少数遥控器只发 ACTION_UP
                    handleMediaToggle()
                }
                return true
            }
            if (isCenterKey(code) && !controlsVisible) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    Log.i(TAG, "中间 OK 键 -> 暂停并弹出控制条")
                    handleMediaToggle()
                }
                return true
            }
            if (isSeekKey(code) && !controlsVisible) {
                val back = code == KeyEvent.KEYCODE_DPAD_LEFT ||
                    code == KeyEvent.KEYCODE_MEDIA_REWIND
                when (event.action) {
                    KeyEvent.ACTION_DOWN -> beginOrContinueSeek(back)
                    KeyEvent.ACTION_UP, KeyEvent.ACTION_MULTIPLE -> endHoldSeek()
                }
                return true
            }
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                when (code) {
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
                    KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                        switchEpisode(if (code == KeyEvent.KEYCODE_MEDIA_NEXT) 1 else -1)
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    @Suppress("DEPRECATION")
    private fun setupMediaSession() {
        val session = MediaSessionCompat(this, "TVSrvPlayer")
        session.setFlags(
            MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS
        )
        // 显式指定 MediaButtonReceiver，避免 Android 8+ 对隐式广播的限制
        session.setMediaButtonReceiver(
            PendingIntent.getBroadcast(
                this, 0,
                Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(
                    ComponentName(this, MediaButtonReceiver::class.java)
                ),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )
        session.setCallback(object : MediaSessionCompat.Callback() {
            override fun onMediaButtonEvent(mediaButtonEvent: Intent): Boolean {
                val key = mediaButtonEvent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                if (key == null) return super.onMediaButtonEvent(mediaButtonEvent)
                Log.i(TAG, "MediaSession 媒体键 keyCode=${key.keyCode} action=${key.action}")
                if (isToggleKey(key.keyCode) ||
                    (isCenterKey(key.keyCode) && !controlsVisible)
                ) {
                    if (key.action == KeyEvent.ACTION_DOWN) handleMediaToggle()
                    return true
                }
                if (isSeekKey(key.keyCode)) {
                    if (!controlsVisible) {
                        val back = key.keyCode == KeyEvent.KEYCODE_MEDIA_REWIND ||
                            key.keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                        when (key.action) {
                            KeyEvent.ACTION_DOWN -> beginOrContinueSeek(back)
                            KeyEvent.ACTION_UP, KeyEvent.ACTION_MULTIPLE -> endHoldSeek()
                        }
                    }
                    return true
                }
                return super.onMediaButtonEvent(mediaButtonEvent)
            }

            override fun onPlay() = handleMediaToggle()
            override fun onPause() = handleMediaToggle()
        })
        session.setPlaybackState(playbackState())
        session.isActive = true
        mediaSession = session
    }

    @Suppress("DEPRECATION")
    private fun playbackState() = PlaybackStateCompat.Builder()
        .setState(
            if (playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
            player?.currentPosition ?: 0L,
            1f
        )
        .setActions(
            PlaybackStateCompat.ACTION_PLAY or
                PlaybackStateCompat.ACTION_PAUSE or
                PlaybackStateCompat.ACTION_PLAY_PAUSE or
                PlaybackStateCompat.ACTION_SEEK_TO or
                PlaybackStateCompat.ACTION_REWIND or
                PlaybackStateCompat.ACTION_FAST_FORWARD or
                PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
        )
        .build()

    private fun isToggleKey(code: Int) = when (code) {
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_STOP,
        KeyEvent.KEYCODE_HEADSETHOOK -> true
        else -> false
    }

    private fun isCenterKey(code: Int) =
        code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER

    private fun isSeekKey(code: Int) = when (code) {
        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND,
        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> true
        else -> false
    }

    /**
     * 快退/快进规则：
     * - 按一次：按 10 秒步长跳转并立即自动播放
     * - 按住不放：进入长按持续 seek，步长 = max(10 秒, 视频总长 / 60)，进度条随按住时间持续更新
     * - 松手或 1.5 秒无后续按键：定位到最新目标位置并自动播放，同时保存进度
     */
    private fun beginOrContinueSeek(back: Boolean) {
        val p = player ?: return
        val now = SystemClock.elapsedRealtime()
        if (!holdSeekActive) {
            holdSeekActive = true
            longPressActive = false
            pendingSeekMs = -1L
            // 单击后也要自动播放，不把播放状态暂停掉
            p.playWhenReady = true
            seekBy(if (back) -10_000L else 10_000L, report = false)
        } else {
            // 连续按键超过 220ms 即视为长按
            if (!longPressActive && now - lastHoldSeekAt >= 220L) {
                longPressActive = true
                // 长按期间暂停画面持续 seek，避免边播边跳造成卡顿或停住
                p.playWhenReady = false
            }
            if (now - lastHoldSeekAt < 180L) {
                // 遥控器长按 repeat 很密，节流避免 seek 过猛导致卡顿
                mainHandler.removeCallbacks(holdSeekEndRunnable)
                mainHandler.postDelayed(holdSeekEndRunnable, 1_500L)
                return
            }
            val step = adaptiveSeekStepMs()
            seekBy(if (back) -step else step, report = false)
        }
        lastHoldSeekAt = now
        // 1.5 秒没有新的按键事件（含遥控器丢 UP 的情况）就自动前进并播放
        mainHandler.removeCallbacks(holdSeekEndRunnable)
        mainHandler.postDelayed(holdSeekEndRunnable, 1_500L)
        mainHandler.removeCallbacks(seekHideRunnable)
        mainHandler.postDelayed(seekHideRunnable, 2_500L)
    }

    /** 长按步长：视频总长的 1/60，若不足 10 秒则取 10 秒 */
    private fun adaptiveSeekStepMs(): Long {
        val dur = player?.duration?.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        return maxOf(10_000L, dur / 60L)
    }

    /** 松开快退/快进键或看门狗超时：定位到最新位置并自动播放，保存进度 */
    private fun endHoldSeek() {
        if (!holdSeekActive) return
        holdSeekActive = false
        longPressActive = false
        mainHandler.removeCallbacks(holdSeekEndRunnable)
        val p = player
        val target = pendingSeekMs
        pendingSeekMs = -1L
        if (p != null && target >= 0L && kotlin.math.abs(p.currentPosition - target) > 500L) {
            p.seekTo(target)
        }
        // 不检查 playbackState：连续 seek 后常处于 BUFFERING，设为 true 后缓冲完会自动起播
        p?.playWhenReady = true
        reportNow(target)
        mainHandler.removeCallbacks(seekHideRunnable)
        mainHandler.postDelayed(seekHideRunnable, 2_000L)
    }

    private fun handleMediaToggle() {
        val now = SystemClock.elapsedRealtime()
        // 媒体按钮广播与 KeyEvent 可能同时到达，做一次去抖
        if (now - lastToggleAt < 350L) return
        lastToggleAt = now
        Log.i(TAG, "播放/暂停键 -> 切换控制条, 当前显示=$controlsVisible")
        toggleControls()
    }

    private fun toggleControls() {
        if (controlsVisible) {
            hideControls(resume = true)
        } else {
            player?.pause()
            mainHandler.removeCallbacks(seekHideRunnable)
            seekFeedback = null
            controlsVisible = true
        }
    }

    private fun hideControls(resume: Boolean) {
        controlsVisible = false
        if (resume && player?.playbackState == Player.STATE_READY) player?.playWhenReady = true
    }

    private fun seekBy(deltaMs: Long, report: Boolean = true) {
        val p = player ?: return
        val dur = p.duration
        // 连续 seek 时用上一次的目标位置作基准，避免播放器尚未缓冲到位而丢步
        val from = (if (pendingSeekMs >= 0L) pendingSeekMs else p.currentPosition).coerceAtLeast(0L)
        val target = (from + deltaMs).coerceAtLeast(0L).let {
            if (dur != C.TIME_UNSET && dur > 0) it.coerceAtMost(dur) else it
        }
        pendingSeekMs = target
        val actualDelta = target - from
        p.seekTo(target)
        positionMs = target
        durationMs = if (dur != C.TIME_UNSET && dur > 0) dur else 0L
        seekFeedback = SeekFeedback(
            direction = if (deltaMs < 0) -1 else 1,
            deltaMs = actualDelta,
            fromMs = from,
            toMs = target
        )
        mainHandler.removeCallbacks(seekHideRunnable)
        mainHandler.postDelayed(seekHideRunnable, 2_500L)
        if (report) reportNow()
    }

    private fun switchEpisode(delta: Int) {
        if (episodeUrls.size <= 1) return
        val next = (episodeIndex + delta).coerceIn(0, episodeUrls.lastIndex)
        if (next == episodeIndex) return
        reportNow() // 先保存当前剧集的进度，再切换 baseRec
        episodeIndex = next
        baseRec = baseRec.copy(episodeLabel = episodeLabels.getOrNull(next) ?: "第${next + 1}集")
        controlsVisible = false
        seekFeedback = null
        mainHandler.removeCallbacks(seekHideRunnable)
        restartPlayer(url = episodeUrls[next], resume = 0L)
    }

    private fun startPlayer(
        url: String,
        forceFfmpeg: Boolean = false,
        useFfmpegDemux: Boolean = false
    ) {
        val videoMode = if (forceFfmpeg) DecoderMode.FFMPEG
        else runCatching { DecoderMode.valueOf(decoderModeName) }
            .getOrDefault(DecoderMode.AUTO)
        usingSoftware = forceFfmpeg || videoMode == DecoderMode.FFMPEG
        // NextLib 解码管理器：统一硬解 / 系统软解 / FFmpeg 软解模式，失败可无感切换
        val manager = DecoderManager(
            initialVideoMode = videoMode,
            initialAudioMode = DecoderMode.AUTO
        )
        val renderersFactory = NextRenderersFactory(this).setDecoderManager(manager)
        val trackSelector = DefaultTrackSelector(this)
        // 高码率 4K / HDR：加大缓冲，优先按播放时间而非字节阈值加载，减少卡顿
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 2_000, 5_000)
            .setTargetBufferBytes(48 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        // OkHttp 数据源复用连接，应对高码率长时播放更稳定
        val dataSourceFactory = OkHttpDataSource.Factory(httpClient)
            .setUserAgent("TVSrv-AndroidTV/1.3")
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        player = ExoPlayer.Builder(this)
            .setRenderersFactory(renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build()
            .apply {
                decoderManager = manager
                manager.attach(this)
                // 画质增强在 prepare 前设置，避免动态重建 GL 特效管线导致画面卡顿
                setVideoEffects(VideoEnhance.effects(enhanceLevel))
                if (useFfmpegDemux) {
                    // 最后一层兜底：换用 FFmpeg 解封装，兼容 Media3 原生 extractor 不认的容器
                    setMediaSource(
                        FfmpegMediaSourceFactory(dataSourceFactory)
                            .createMediaSource(MediaItem.fromUri(url))
                    )
                } else {
                    setMediaItem(MediaItem.fromUri(url))
                }
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            if (!resumeDone) {
                                resumeDone = true
                                if (resumeMs > 5_000) seekTo(resumeMs)
                            }
                            // 部分电视的硬解首帧/尺寸回调较慢，8 秒内无画面才做排查，且先排除特效干扰
                            if (!autoSoftTried && !usingSoftware && videoWidth <= 0) {
                                autoSoftTried = true
                                mainHandler.removeCallbacks(blackScreenWatchdog)
                                mainHandler.postDelayed(blackScreenWatchdog, 8_000L)
                            }
                        } else if (playbackState == Player.STATE_ENDED && episodeIndex < episodeUrls.lastIndex) {
                            mainHandler.post { if (!released) switchEpisode(1) }
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        playing = isPlaying
                        @Suppress("DEPRECATION")
                        mediaSession?.setPlaybackState(playbackState())
                    }

                    override fun onVideoSizeChanged(size: VideoSize) {
                        videoWidth = size.width
                        lastVideoFormat = player?.videoFormat
                        mainHandler.removeCallbacks(blackScreenWatchdog)
                        Log.i(
                            TAG,
                            "视频尺寸 ${size.width}x${size.height} 解码=${manager.activeVideoMode ?: videoMode} 画质=${enhanceLevel}"
                        )
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "播放错误 ${error.errorCodeName}: ${error.message}", error)
                        if (released) return
                        mainHandler.removeCallbacks(blackScreenWatchdog)
                        val fmt = lastVideoFormat ?: player?.videoFormat
                        if (error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED &&
                            enhanceLevel > 0 && !effectAutoDisabled
                        ) {
                            effectAutoDisabled = true
                            Log.w(TAG, "画质增强特效不受此设备支持，自动关闭并重试")
                            enhanceLevel = 0
                            prefs.saveEnhanceLevel(0)
                            restartPlayer()
                            return
                        }
                        val manual = decoderModeName != "AUTO"
                        val blocked = shouldBlockSoftFallback(fmt)
                        if (!usingSoftware && manual) {
                            errorHint = "已手动选择「${VideoEnhance.decoderLabel(decoderModeName)}」模式，未自动切换；可在下方手动切 FFmpeg 重试"
                            errorState = "播放失败：${error.errorCodeName}\n${error.message.orEmpty()}"
                            return
                        }
                        if (!usingSoftware && blocked) {
                            errorHint = "高规格片源（4K / 10bit / 高码率），软解容易卡顿，未自动切 FFmpeg；可手动重试"
                            errorState = "播放失败：${error.errorCodeName}\n${error.message.orEmpty()}"
                            return
                        }
                        if (!usingSoftware && !ffmpegDemuxTried) {
                            Log.w(TAG, "解码失败，自动切换 FFmpeg 软解重试")
                            restartPlayer(forceFfmpeg = true)
                        } else if (!useFfmpegDemux && !ffmpegDemuxTried) {
                            Log.w(TAG, "软解仍失败，尝试 FFmpeg 解封装重试")
                            ffmpegDemuxTried = true
                            restartPlayer(forceFfmpeg = usingSoftware, useFfmpegDemux = true)
                        } else {
                            errorState = "播放失败：${error.errorCodeName}\n${error.message.orEmpty()}"
                        }
                    }
                })
                prepare()
                playWhenReady = true
            }
        playerState = player
        lastReportMs = resumeMs
    }

    /** 8 秒看门狗：先排除画质特效干扰，再按手动模式 / 软解禁区决定是否允许自动切 FFmpeg */
    private fun onBlackScreenWatchdog() {
        if (released || videoWidth > 0 || player?.playbackState != Player.STATE_READY) return
        if (enhanceLevel > 0 && !watchdogEffectTried) {
            watchdogEffectTried = true
            Log.w(TAG, "8 秒无视频尺寸回调，先关闭画质增强重试（保留当前解码模式）")
            enhanceLevel = 0
            prefs.saveEnhanceLevel(0)
            restartPlayer()
            return
        }
        val fmt = lastVideoFormat ?: player?.videoFormat
        if (decoderModeName != "AUTO") {
            errorHint = "已手动选择「${VideoEnhance.decoderLabel(decoderModeName)}」模式，未自动切换；可在下方手动切 FFmpeg 重试"
            errorState = "未检测到视频画面输出\n可尝试手动切换解码器"
            Log.w(TAG, "手动解码模式 $decoderModeName，不自动切 FFmpeg")
            return
        }
        if (shouldBlockSoftFallback(fmt)) {
            errorHint = "高规格片源（4K / 10bit / 高码率），软解容易卡顿，未自动切 FFmpeg；可手动重试"
            errorState = "未检测到视频画面输出\n可尝试手动切换解码器"
            Log.w(TAG, "高规格片源，看门狗不自动切 FFmpeg")
            return
        }
        Log.w(TAG, "未检测到视频画面输出，自动切换 FFmpeg 软解重试")
        restartPlayer(forceFfmpeg = true)
    }

    /**
     * 软解禁区：4K/2K、高码率（>=12Mbps）、10bit/HDR/高规格编码不自动强切 FFmpeg。
     * 电视 CPU 软解这些片源通常远达不到实时，越切越卡；保留手动切换入口。
     */
    private fun shouldBlockSoftFallback(format: Format?): Boolean {
        if (format == null) return false
        if (format.width >= 2560 || format.height >= 1440) return true
        if (format.bitrate >= 12_000_000) return true
        val c = format.codecs.orEmpty().lowercase()
        return c.startsWith("hvc1.2.4") || c.startsWith("hev1.2.4") ||
            c.startsWith("hvc1.2.6") || c.startsWith("hev1.2.6") ||
            c.startsWith("av01.") || c.startsWith("vp09.") ||
            c.contains("dvh1") || c.contains("dvhe") ||
            c.startsWith("avc1.6e") || c.startsWith("avc1.7a") ||
            c.startsWith("avc3.6e") || c.startsWith("avc3.7a")
    }

    private fun isFfmpegMode() = usingSoftware || decoderModeName == "FFMPEG"

    private fun activeDecoderName() = if (isFfmpegMode()) "FFMPEG" else decoderModeName

    private fun restartPlayer(
        forceFfmpeg: Boolean = false,
        url: String = intent.getStringExtra("url").orEmpty(),
        resume: Long = -1L,
        useFfmpegDemux: Boolean = false
    ) {
        val pos = if (resume >= 0) resume else (player?.currentPosition ?: 0L)
        errorState = ""
        errorHint = ""
        mainHandler.removeCallbacks(blackScreenWatchdog)
        decoderManager?.detach()
        decoderManager = null
        player?.release()
        player = null
        released = false
        holdSeekActive = false
        longPressActive = false
        pendingSeekMs = -1L
        resumeMs = pos.coerceAtLeast(0L)
        resumeDone = false
        videoWidth = 0
        lastVideoFormat = null
        autoSoftTried = false
        ffmpegDemuxTried = useFfmpegDemux
        startPlayer(url, forceFfmpeg, useFfmpegDemux)
    }

    private fun cycleEnhance() {
        enhanceLevel = (enhanceLevel + 1) % VideoEnhance.LEVELS
        prefs.saveEnhanceLevel(enhanceLevel)
        effectAutoDisabled = false
        watchdogEffectTried = false
        Log.i(TAG, "画质增强切换为 ${VideoEnhance.enhanceLabel(enhanceLevel)}")
        restartPlayer()
    }

    private fun cycleDecoder() {
        val idx = VideoEnhance.DECODER_ORDER.indexOf(activeDecoderName()).coerceAtLeast(0)
        decoderModeName = VideoEnhance.DECODER_ORDER[(idx + 1) % VideoEnhance.DECODER_ORDER.size]
        prefs.saveDecoderMode(decoderModeName)
        Log.i(TAG, "解码模式切换为 $decoderModeName")
        restartPlayer()
    }

    private fun reportNow(positionOverride: Long = -1L) {
        val p = player ?: return
        val posMs = (if (positionOverride >= 0L) positionOverride else p.currentPosition).coerceAtLeast(0L)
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
        holdSeekActive = false
        longPressActive = false
        pendingSeekMs = -1L
        mainHandler.removeCallbacksAndMessages(null)
        decoderManager?.detach()
        decoderManager = null
        player?.release()
        player = null
        playerState = null
        @Suppress("DEPRECATION")
        mediaSession?.let {
            it.isActive = false
            it.release()
        }
        mediaSession = null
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
    }
}

private data class SeekFeedback(
    val direction: Int,
    val deltaMs: Long,
    val fromMs: Long,
    val toMs: Long
)

@Composable
private fun BoxScope.SeekOverlay(
    feedback: SeekFeedback,
    positionMs: Long,
    durationMs: Long
) {
    val pct = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val fromPct = if (durationMs > 0) (feedback.fromMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val segStart = minOf(fromPct, pct)
    val segEnd = maxOf(fromPct, pct).coerceAtMost(1f)
    val segWidth = (segEnd - segStart).coerceAtLeast(0.006f)
    val label = when {
        feedback.deltaMs == 0L -> if (feedback.direction < 0) "⏪ 已到片头" else "⏩ 已到片尾"
        feedback.direction < 0 -> "⏪ 快退 ${feedback.deltaMs / 1000} 秒"
        else -> "⏩ 快进 ${feedback.deltaMs / 1000} 秒"
    }
    // 白色文字带轻微阴影，保证在亮/暗画面上都清晰，不需要黑色底板
    val halo = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.7f), blurRadius = 3f))
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 44.dp)
            .width(680.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, style = halo)
            Text(
                "${formatTime(positionMs / 1000)} / ${formatTime(durationMs / 1000)}",
                color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp,
                fontWeight = FontWeight.Medium, style = halo
            )
        }
        // 6dp 半透明白色进度条：底轨 + 已播 + 本次跳转高亮，无黑底、不挡画面
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.28f))
        ) {
            Row(Modifier.fillMaxWidth()) {
                if (pct > 0f) {
                    Box(Modifier.weight(pct).height(6.dp).background(Color.White.copy(alpha = 0.85f)))
                }
                if (pct < 1f) Spacer(Modifier.weight(1f - pct))
            }
            Row(Modifier.fillMaxWidth()) {
                if (segStart > 0f) Spacer(Modifier.weight(segStart))
                Box(Modifier.weight(segWidth).height(6.dp).background(Color.White))
                if (segEnd < 1f) Spacer(Modifier.weight(1f - segEnd))
            }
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
    enhanceLabel: String,
    decoderLabel: String,
    playFocus: FocusRequester,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    onCycleEnhance: () -> Unit,
    onCycleDecoder: () -> Unit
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FocusCard(
                onClick = onCycleEnhance,
                modifier = Modifier.width(210.dp).height(44.dp),
                rounded = 8.dp
            ) {
                Text("✨ 画质：$enhanceLabel", color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(18.dp))
            FocusCard(
                onClick = onCycleDecoder,
                modifier = Modifier.width(210.dp).height(44.dp),
                rounded = 8.dp
            ) {
                Text("⚙ 解码：$decoderLabel", color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "按暂停键或中间 OK 键打开控制条 · 返回键关闭 · 按住左右键持续快退/快进，松手自动播放",
            color = TextMuted, fontSize = 13.sp
        )
    }
}
