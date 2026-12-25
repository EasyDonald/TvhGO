package com.easydonald.tvhgo

import android.app.PictureInPictureParams
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import android.util.Rational
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.ui.components.ConfirmDialog
import com.easydonald.tvhgo.ui.components.Formatters
import com.easydonald.tvhgo.ui.player.ASPECT_MODE_16_9
import com.easydonald.tvhgo.ui.player.ASPECT_MODE_4_3
import com.easydonald.tvhgo.ui.player.AUDIO_CHANNEL_LEFT
import com.easydonald.tvhgo.ui.player.AUDIO_CHANNEL_RIGHT
import com.easydonald.tvhgo.ui.player.AUDIO_CHANNEL_STEREO
import com.easydonald.tvhgo.ui.player.BroadcastTsPayloadReaderFactory
import com.easydonald.tvhgo.ui.player.ChannelMixAudioProcessor
import com.easydonald.tvhgo.ui.player.DeinterlaceGlEffect
import com.easydonald.tvhgo.ui.player.PlayerAspectSheet
import com.easydonald.tvhgo.ui.player.PlayerAudioTrackSheet
import com.easydonald.tvhgo.ui.player.PlayerBottomBar
import com.easydonald.tvhgo.ui.player.PlayerCenterControls
import com.easydonald.tvhgo.ui.player.PlayerChannelDrawer
import com.easydonald.tvhgo.ui.player.PlayerGestureHud
import com.easydonald.tvhgo.ui.player.PlayerLockButton
import com.easydonald.tvhgo.ui.player.PlayerPill
import com.easydonald.tvhgo.ui.player.PlayerSessionStore
import com.easydonald.tvhgo.ui.player.PlayerSpeedSheet
import com.easydonald.tvhgo.ui.player.PlayerStreamInfoDialog
import com.easydonald.tvhgo.ui.player.PlayerSubtitleSheet
import com.easydonald.tvhgo.ui.player.PlayerTopBar
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import com.easydonald.tvhgo.ui.theme.TvhTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLDecoder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 内置 Media3 ExoPlayer 播放器：
 * - 集成 Jellyfin FFmpeg 音频软解扩展（EXTENSION_RENDERER_MODE_PREFER），原生全支持广电音频：
 *   MP2 / AC-3 / E-AC-3 / DTS / AAC-LATM / TrueHD / MLP / FLAC / ALAC / PCM，视频保持硬件解码
 * - 优化 MPEG-TS 解复用器以适配广电直播多音轨与 DVB 字幕
 * - 全矢量图标成熟全屏 OSD：频道抽屉换台、音轨/字幕/倍速/画面比例/流信息、亮度音量与横向快进手势、锁屏、PiP
 */
@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_TITLE = "title"
        const val EXTRA_CHANNEL_UUID = "channel_uuid"
    }

    private lateinit var prefs: Prefs
    private lateinit var api: TvhApi
    private var rawUrl by mutableStateOf("")
    private var titleText by mutableStateOf("")
    private var channelUuid by mutableStateOf<String?>(null)
    private var inPipMode by mutableStateOf(false)
    private var exoPlayer: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs.load(this)
        I18n.setLang(prefs.lang)
        api = TvhApi.from(prefs)
        api.setUseToken(prefs.streamMode == 1)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUi()

        applyIntentExtras(intent)
        if (rawUrl.isEmpty()) {
            finish()
            return
        }

        setContent {
            TvhTheme(themeMode = 1) {
                PlayerScreen(
                    rawUrl = rawUrl,
                    title = titleText,
                    currentChannelUuid = channelUuid,
                    inPip = inPipMode,
                    onPlayerReady = { exoPlayer = it },
                    onSwitchChannel = { ch -> switchToChannel(ch) },
                    onOpenExternal = { openExternalPlayer(rawUrl, titleText) },
                    onToggleOrientation = { toggleOrientation() },
                    onEnterPip = { enterPip() },
                    onBack = { finish() }
                )
            }
        }
    }

    private fun applyIntentExtras(intent: Intent) {
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        if (url.isNotEmpty()) {
            rawUrl = url
            titleText = intent.getStringExtra(EXTRA_TITLE).orEmpty()
            channelUuid = intent.getStringExtra(EXTRA_CHANNEL_UUID)?.takeIf { it.isNotEmpty() }
        }
    }

    private fun switchToChannel(ch: Channel) {
        api.setUseToken(prefs.streamMode == 1)
        val nextUrl = api.streamUrlForUuid(ch.uuid, prefs.profileFor(ch.uuid))
        channelUuid = ch.uuid
        titleText = ch.name.orEmpty()
        rawUrl = nextUrl
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyIntentExtras(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !inPipMode) hideSystemUi()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipMode = isInPictureInPictureMode
        if (!isInPictureInPictureMode) hideSystemUi()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= 26 && exoPlayer?.isPlaying == true) {
            enterPip()
        }
    }

    override fun onStop() {
        super.onStop()
        exoPlayer?.pause()
        if (inPipMode) finish()
    }

    @Suppress("DEPRECATION")
    private fun hideSystemUi() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
        )
    }

    private fun toggleOrientation() {
        val isLand = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        requestedOrientation = if (isLand) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            val vs = exoPlayer?.videoSize
            val ratio = if (vs != null && vs.width > 0 && vs.height > 0) {
                val aspect = (vs.width.toFloat() / vs.height.toFloat()).coerceIn(0.42f, 2.38f)
                Rational((aspect * 1000).toInt(), 1000)
            } else {
                Rational(16, 9)
            }
            enterPictureInPictureMode(
                PictureInPictureParams.Builder().setAspectRatio(ratio).build()
            )
        } catch (_: Exception) {
        }
    }

    private fun openExternalPlayer(url: String, title: String) {
        exoPlayer?.pause()
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(url), "video/*")
            putExtra("title", title)
        }
        try {
            startActivity(Intent.createChooser(intent, tr("选择播放器")))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, tr("没有可用的播放器"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun setBrightnessFraction(fraction: Float) {
        val lp = window.attributes
        lp.screenBrightness = fraction.coerceIn(0.01f, 1f)
        window.attributes = lp
    }

    /** 读取当前真实亮度：优先窗口覆盖值，否则读取系统当前屏幕亮度而非硬编码 50% */
    private fun currentBrightnessFraction(): Float {
        val cur = window.attributes.screenBrightness
        if (cur in 0f..1f) return cur
        return try {
            val sysVal = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            // 大多数机型为 0..255，部分国产 ROM/高亮度屏上限可能为 1023/2047/4095
            val maxVal = when {
                sysVal > 2047 -> 4095f
                sysVal > 1023 -> 2047f
                sysVal > 255 -> 1023f
                else -> 255f
            }
            (sysVal / maxVal).coerceIn(0.01f, 1f)
        } catch (_: Throwable) {
            0.5f
        }
    }

    /** 将 http://user:pass@host/path 拆出干净 URL 与 Basic Authorization 头 */
    private fun parseUrlAndHeaders(url: String): Pair<String, Map<String, String>> {
        val headers = LinkedHashMap<String, String>()
        val schemeIdx = url.indexOf("://")
        if (schemeIdx < 0) return url to headers
        val rest = url.substring(schemeIdx + 3)
        val slashIdx = rest.indexOf('/')
        val authority = if (slashIdx < 0) rest else rest.substring(0, slashIdx)
        val atIdx = authority.lastIndexOf('@')
        if (atIdx < 0) return url to headers

        val userInfo = authority.substring(0, atIdx)
        val colonIdx = userInfo.indexOf(':')
        val rawUser = if (colonIdx < 0) userInfo else userInfo.substring(0, colonIdx)
        val rawPass = if (colonIdx < 0) "" else userInfo.substring(colonIdx + 1)
        val user = runCatching { URLDecoder.decode(rawUser, "UTF-8") }.getOrDefault(rawUser)
        val pass = runCatching { URLDecoder.decode(rawPass, "UTF-8") }.getOrDefault(rawPass)
        val token = Base64.encodeToString("$user:$pass".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        headers["Authorization"] = "Basic $token"

        val cleanUrl = url.substring(0, schemeIdx + 3) + rest.substring(atIdx + 1)
        return cleanUrl to headers
    }

    @Composable
    private fun PlayerScreen(
        rawUrl: String,
        title: String,
        currentChannelUuid: String?,
        inPip: Boolean,
        onPlayerReady: (ExoPlayer) -> Unit,
        onSwitchChannel: (Channel) -> Unit,
        onOpenExternal: () -> Unit,
        onToggleOrientation: () -> Unit,
        onEnterPip: () -> Unit,
        onBack: () -> Unit
    ) {
        val c = LocalTvhColors.current
        val density = LocalDensity.current
        val edgeHorizPx = with(density) { 36.dp.toPx() }
        val edgeVertPx = with(density) { 52.dp.toPx() }
        val dragSlopPx = with(density) { 24.dp.toPx() }
        val audioManager = remember { getSystemService(Context.AUDIO_SERVICE) as AudioManager }
        val maxVol = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

        val channels = PlayerSessionStore.channels
        val nowPlaying = PlayerSessionStore.nowPlaying
        val currentChannel = remember(channels, currentChannelUuid) {
            currentChannelUuid?.let { id -> channels.firstOrNull { it.uuid == id } }
        }
        val currentChannelIdx = remember(channels, currentChannelUuid) {
            if (currentChannelUuid == null) -1 else channels.indexOfFirst { it.uuid == currentChannelUuid }
        }
        val canZap = currentChannelIdx >= 0 && channels.size > 1

        var showControls by remember { mutableStateOf(true) }
        var locked by remember { mutableStateOf(false) }
        var showLockPill by remember { mutableStateOf(false) }
        var showChannelDrawer by remember { mutableStateOf(false) }
        var showAudioSheet by remember { mutableStateOf(false) }
        var showSubtitleSheet by remember { mutableStateOf(false) }
        var showSpeedSheet by remember { mutableStateOf(false) }
        var showAspectSheet by remember { mutableStateOf(false) }
        var showStreamInfo by remember { mutableStateOf(false) }
        var showRecordConfirm by remember { mutableStateOf(false) }
        var recordBusy by remember { mutableStateOf(false) }
        var recordedChannelUuid by remember(currentChannelUuid) { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()

        var isPlaying by remember { mutableStateOf(false) }
        var isBuffering by remember { mutableStateOf(true) }
        var firstFrameRendered by remember { mutableStateOf(false) }
        var isLive by remember { mutableStateOf(currentChannelUuid != null) }
        var durationMs by remember { mutableLongStateOf(0L) }
        var positionMs by remember { mutableLongStateOf(0L) }
        var bufferedSec by remember { mutableLongStateOf(0L) }
        var videoFormat by remember { mutableStateOf<Format?>(null) }
        var audioFormat by remember { mutableStateOf<Format?>(null) }
        var videoRes by remember { mutableStateOf("") }
        var videoAspectRatio by remember { mutableFloatStateOf(16f / 9f) }
        var errorText by remember { mutableStateOf<String?>(null) }
        var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
        var playbackSpeed by remember { mutableFloatStateOf(1f) }
        var deinterlace by remember { mutableStateOf(prefs.deinterlace) }
        var audioChannelMode by remember { mutableIntStateOf(AUDIO_CHANNEL_STEREO) }
        var preferSoftwareVideo by remember(rawUrl) { mutableStateOf(false) }
        var currentTracks by remember { mutableStateOf(Tracks.EMPTY) }
        val channelMixProcessor = remember { ChannelMixAudioProcessor() }
        var isScrubbing by remember { mutableStateOf(false) }
        var scrubFraction by remember { mutableFloatStateOf(0f) }
        var controlTick by remember { mutableIntStateOf(0) }
        var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }

        var gestureHud by remember { mutableStateOf<Pair<String, Int?>?>(null) }
        var containerSize by remember { mutableStateOf(IntSize.Zero) }

        BackHandler(enabled = showChannelDrawer || locked) {
            when {
                showChannelDrawer -> showChannelDrawer = false
                locked -> showLockPill = true
            }
        }

        // 优先启用 FFmpeg 音频软解扩展（覆盖广电 MP2 / AC-3 / E-AC-3 / DTS / AAC-LATM / TrueHD 等全格式）
        val httpFactory = remember {
            DefaultHttpDataSource.Factory()
                .setUserAgent("TvhGO")
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(10_000)
                .setReadTimeoutMs(15_000)
        }
        // 解码模式或反交错状态变化时重建 ExoPlayer 实例：
        // Media3 的 VideoSink / Surface 管线在已初始化后热切 setVideoEffects 容易导致硬解 (如 MTK HEVC) 报错，
        // 重建实例并在首次 prepare 前配置 VideoEffects 可彻底避免旧管线残留
        val player = remember(preferSoftwareVideo, deinterlace) {
            val codecSelector = if (preferSoftwareVideo) {
                MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                    val list = MediaCodecSelector.DEFAULT.getDecoderInfos(
                        mimeType, requiresSecureDecoder, requiresTunnelingDecoder
                    )
                    if (mimeType.startsWith("video/")) {
                        val sw = list.filter { info ->
                            info.softwareOnly ||
                                info.name.startsWith("c2.android.", ignoreCase = true) ||
                                info.name.startsWith("OMX.google.", ignoreCase = true)
                        }
                        val hw = list.filterNot { it in sw }
                        if (sw.isNotEmpty()) sw + hw else list
                    } else {
                        list
                    }
                }
            } else {
                MediaCodecSelector.DEFAULT
            }

            val renderersFactory = object : DefaultRenderersFactory(this@PlayerActivity) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean
                ): AudioSink {
                    return DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(false)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .setAudioProcessors(arrayOf(channelMixProcessor))
                        .build()
                }
            }
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
                .setEnableDecoderFallback(true)
                .setMediaCodecSelector(codecSelector)

            val baseExtractors = DefaultExtractorsFactory()
                .setConstantBitrateSeekingEnabled(true)
                .setTsExtractorFlags(
                    DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                        DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
                )

            // 包装 ExtractorsFactory：将标准 TsExtractor 替换为支持广电 AVS / AVS+ / AVS2 / AVS3 且完整支持 DVB 字幕解析的 TsExtractor
            val subtitleParserFactory = DefaultSubtitleParserFactory()
            val extractorsFactory = ExtractorsFactory {
                val defaultList = baseExtractors.createExtractors()
                val broadcastTs = TsExtractor(
                    TsExtractor.MODE_SINGLE_PMT,
                    /* flags= */ 0,
                    subtitleParserFactory,
                    TimestampAdjuster(0L),
                    BroadcastTsPayloadReaderFactory(),
                    TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES
                )
                Array<Extractor>(defaultList.size) { idx ->
                    if (defaultList[idx] is TsExtractor) broadcastTs else defaultList[idx]
                }
            }

            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(10_000, 30_000, 1_000, 2_000)
                .build()

            val audioAttrs = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()

            ExoPlayer.Builder(this@PlayerActivity, renderersFactory)
                .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory, extractorsFactory))
                .setLoadControl(loadControl)
                .setAudioAttributes(audioAttrs, true)
                .setHandleAudioBecomingNoisy(true)
                .build()
                .apply {
                    if (deinterlace) {
                        try {
                            setVideoEffects(listOf(DeinterlaceGlEffect()))
                        } catch (t: Throwable) {
                            AppLog.i("PLAYER", "反交错初始化失败，已忽略：${t.message}")
                        }
                    }
                }
        }

        // URL 或新播放器实例就绪时准备播放（保留点播/录制进度）
        LaunchedEffect(player, rawUrl) {
            val resumePos = if (!isLive && currentChannelUuid == null) {
                when {
                    player.currentMediaItem != null && player.currentPosition > 0L -> player.currentPosition
                    positionMs > 0L -> positionMs
                    else -> C.TIME_UNSET
                }
            } else C.TIME_UNSET
            errorText = null
            isBuffering = true
            firstFrameRendered = false
            videoFormat = null
            audioFormat = null
            videoRes = ""
            isLive = currentChannelUuid != null
            val (cleanUrl, headers) = parseUrlAndHeaders(rawUrl)
            httpFactory.setDefaultRequestProperties(headers)
            player.stop()
            player.clearMediaItems()
            player.setMediaItem(MediaItem.fromUri(cleanUrl))
            if (resumePos != C.TIME_UNSET && currentChannelUuid == null) {
                player.seekTo(resumePos)
            }
            player.playbackParameters = PlaybackParameters(if (currentChannelUuid != null) 1f else playbackSpeed)
            player.playWhenReady = true
            player.prepare()
        }

        DisposableEffect(player) {
            onPlayerReady(player)
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }

                override fun onRenderedFirstFrame() {
                    firstFrameRendered = true
                    isBuffering = false
                    AppLog.i("PLAYER", "首帧已渲染 (${if (preferSoftwareVideo) "软解" else "硬解"}, 反交错=$deinterlace)")
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                    if (playbackState == Player.STATE_READY) {
                        errorText = null
                        isLive = currentChannelUuid != null || player.isCurrentMediaItemLive || player.duration == C.TIME_UNSET
                        durationMs = if (player.duration > 0) player.duration else 0L
                        videoFormat = player.videoFormat
                        audioFormat = player.audioFormat
                    }
                }

                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.width > 0 && videoSize.height > 0) {
                        videoRes = "${videoSize.width}×${videoSize.height}"
                        val dar = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                        if (dar > 0.1f && dar < 10f) {
                            videoAspectRatio = dar
                        }
                    }
                    videoFormat = player.videoFormat
                }

                override fun onTracksChanged(tracks: Tracks) {
                    currentTracks = tracks
                    videoFormat = player.videoFormat
                    audioFormat = player.audioFormat
                    val v = player.videoFormat
                    val a = player.audioFormat
                    if (v != null || a != null) {
                        AppLog.i(
                            "PLAYER",
                            "轨道就绪: video=${v?.sampleMimeType ?: "-"} ${v?.width ?: 0}x${v?.height ?: 0}, audio=${a?.sampleMimeType ?: "-"} (${if (preferSoftwareVideo) "软解" else "硬解"})"
                        )
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    // 1. GPU 反交错帧处理失败：关闭反交错并持久化，避免反复崩溃
                    if (deinterlace && (error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED ||
                            error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED)
                    ) {
                        AppLog.i("PLAYER", "反交错渲染失败，自动回退关闭：${error.errorCodeName}")
                        deinterlace = false
                        prefs.deinterlace = false
                        prefs.save(this@PlayerActivity)
                        Toast.makeText(this@PlayerActivity, tr("当前设备不支持 GPU 反交错，已自动关闭"), Toast.LENGTH_SHORT).show()
                        return
                    }
                    // 2. 硬件视频解码器（如部分 MTK HEVC 硬解）在开启反交错或遇到特殊广电流时解码失败：
                    // 先尝试临时关闭反交错直出 SurfaceView，若仍失败则自动回退到系统软件解码器（c2.android.*）
                    val isDecodeFailure = error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                        error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
                    if (isDecodeFailure && deinterlace) {
                        AppLog.i("PLAYER", "硬解与反交错不兼容，尝试关闭反交错重播：${error.cause?.message ?: error.errorCodeName}")
                        deinterlace = false
                        Toast.makeText(this@PlayerActivity, tr("硬解与反交错不兼容，已尝试关闭反交错"), Toast.LENGTH_SHORT).show()
                        return
                    }
                    if (isDecodeFailure && !preferSoftwareVideo) {
                        AppLog.i("PLAYER", "硬件解码失败，自动切换软件解码：${error.cause?.message ?: error.errorCodeName}")
                        preferSoftwareVideo = true
                        Toast.makeText(this@PlayerActivity, tr("硬件解码失败，已自动切换软件解码"), Toast.LENGTH_SHORT).show()
                        return
                    }
                    isBuffering = false
                    val causeMsg = error.cause?.let { c ->
                        val name = c.javaClass.simpleName
                        val msg = c.message?.take(120).orEmpty()
                        if (msg.isNotEmpty()) "$name: $msg" else name
                    }
                    errorText = listOfNotNull(
                        error.errorCodeName,
                        causeMsg
                    ).joinToString("\n")
                    showControls = true
                }
            }
            player.addListener(listener)
            onDispose {
                player.removeListener(listener)
                player.release()
                exoPlayer = null
            }
        }

        // 硬件解码静默卡死看门狗：部分机型硬解在收到流数据后不报错但一直不出首帧，8 秒后自动回退软件解码
        LaunchedEffect(player, rawUrl, preferSoftwareVideo, deinterlace) {
            delay(8_000L)
            if (!firstFrameRendered && errorText == null && !preferSoftwareVideo &&
                (isBuffering || player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY)
            ) {
                val hasVideoTrack = player.videoFormat != null ||
                    currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO }
                if (hasVideoTrack || player.bufferedPosition > 0L || player.totalBufferedDuration > 0L) {
                    AppLog.i("PLAYER", "8s 未出首帧（state=${player.playbackState}, buf=${player.totalBufferedDuration}ms），自动切换软件解码")
                    if (deinterlace) deinterlace = false
                    preferSoftwareVideo = true
                    Toast.makeText(this@PlayerActivity, tr("硬解长时间无画面，已自动切换软件解码"), Toast.LENGTH_SHORT).show()
                }
            }
        }

        // 定时刷新进度、缓冲与时钟
        LaunchedEffect(player) {
            while (true) {
                if (!isScrubbing) {
                    positionMs = player.currentPosition.coerceAtLeast(0L)
                }
                if (player.duration > 0) durationMs = player.duration
                bufferedSec = ((player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)) / 1000L
                nowSec = System.currentTimeMillis() / 1000L
                delay(500L)
            }
        }

        val anyOverlayOpen = showChannelDrawer || showAudioSheet || showSubtitleSheet ||
            showSpeedSheet || showAspectSheet || showStreamInfo || showRecordConfirm

        // 控制栏 3.5 秒自动隐藏
        LaunchedEffect(showControls, isPlaying, errorText, anyOverlayOpen, isScrubbing, controlTick) {
            if (showControls && isPlaying && errorText == null && !anyOverlayOpen && !isScrubbing) {
                delay(3500L)
                showControls = false
            }
        }

        // 锁屏解锁按钮 3 秒自动淡出
        LaunchedEffect(showLockPill, locked) {
            if (locked && showLockPill) {
                delay(3000L)
                showLockPill = false
            }
        }

        // 短暂手势提示自动消失
        LaunchedEffect(gestureHud) {
            if (gestureHud != null && gestureHud?.second == null) {
                delay(900L)
                gestureHud = null
            }
        }

        fun zapRelative(delta: Int) {
            if (!canZap) return
            val nextIdx = (currentChannelIdx + delta + channels.size) % channels.size
            onSwitchChannel(channels[nextIdx])
            controlTick++
        }

        fun seekRelative(deltaMs: Long) {
            if (isLive || durationMs <= 0L) return
            val target = (player.currentPosition + deltaMs).coerceIn(0L, durationMs)
            positionMs = target
            player.seekTo(target)
            gestureHud = (if (deltaMs > 0) "+10s" else "-10s") to null
            controlTick++
        }

        val audioCodecTag = remember(audioFormat) {
            audioFormat?.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US)
                ?.replace("MPEG-L2", "MP2")
                ?.replace("EAC3", "E-AC3")
                .orEmpty()
        }

        val techSummary = remember(videoRes, videoFormat, audioCodecTag) {
            buildList {
                if (videoRes.isNotEmpty()) add(videoRes)
                val fps = videoFormat?.frameRate ?: 0f
                if (fps > 0f) add("${fps.roundToInt()}fps")
                videoFormat?.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US)?.let { add(it) }
                if (audioCodecTag.isNotEmpty()) add(audioCodecTag)
            }.joinToString(" · ")
        }

        val hasSubtitles = remember(currentTracks) {
            currentTracks.groups.any { g -> g.type == C.TRACK_TYPE_TEXT && g.isSelected }
        }

        val resizeLabel = when (resizeMode) {
            ASPECT_MODE_16_9 -> "16:9"
            ASPECT_MODE_4_3 -> "4:3"
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> tr("铺满")
            AspectRatioFrameLayout.RESIZE_MODE_FILL -> tr("拉伸")
            AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH -> tr("等宽")
            AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT -> tr("等高")
            else -> tr("适应")
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { containerSize = it }
                .pointerInput(locked, isLive, durationMs, showChannelDrawer) {
                    if (showChannelDrawer) return@pointerInput
                    if (isLive || durationMs <= 0L) {
                        // 直播模式仅响应单击切换控制栏（零延迟，绝不因连点两下误暂停直播）
                        detectTapGestures(
                            onTap = {
                                if (locked) showLockPill = !showLockPill
                                else showControls = !showControls
                            }
                        )
                    } else {
                        // 录播模式：单击切换控制栏，左右 1/3 双击快退/快进 10s
                        detectTapGestures(
                            onTap = {
                                if (locked) showLockPill = !showLockPill
                                else showControls = !showControls
                            },
                            onDoubleTap = { offset ->
                                if (locked) return@detectTapGestures
                                val w = containerSize.width.coerceAtLeast(1)
                                when {
                                    offset.x < w * 0.30f -> seekRelative(-10_000L)
                                    offset.x > w * 0.70f -> seekRelative(10_000L)
                                }
                            }
                        )
                    }
                }
                .pointerInput(locked, isLive, showChannelDrawer) {
                    // 单一防误触滑动状态机：
                    // 1. 屏幕四周边缘安全禁区（左/右 36dp、顶/底 52dp）不响应，避免抢系统返回/通知栏/手势条
                    // 2. 必须滑动超过 24dp 且明确锁定主方向（1.35x）才激活，并在激活瞬间实时读取本机亮度/音量作为起点
                    // 3. 激活后从 0 位移开始平滑递增/递减，杜绝在某值附近来回跳动
                    if (locked || showChannelDrawer) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val w = containerSize.width.toFloat()
                        val h = containerSize.height.toFloat()
                        if (w <= 0f || h <= 0f) return@awaitEachGesture
                        val sx = down.position.x
                        val sy = down.position.y
                        // 边缘禁区直接放行
                        if (sx < edgeHorizPx || sx > w - edgeHorizPx || sy < edgeVertPx || sy > h - edgeVertPx) {
                            return@awaitEachGesture
                        }

                        var mode = 0 // 0=未激活, 1=左亮度, 2=右音量, 3=横向快进退(仅录播)
                        var slopDx = 0f
                        var slopDy = 0f
                        var activeDx = 0f
                        var activeDy = 0f
                        var startBrightness = 0.5f
                        var startVolumeFrac = 0.5f
                        var lastAppliedVol = -1
                        var startPos = 0L
                        var targetPos = 0L
                        val curDuration = durationMs

                        while (true) {
                            val event = awaitPointerEvent()
                            // 多指触控时中止单指手势，防误触
                            if (event.changes.size > 1) break
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break

                            val delta = change.positionChange()

                            if (mode == 0) {
                                slopDx += delta.x
                                slopDy += delta.y
                                val adx = abs(slopDx)
                                val ady = abs(slopDy)
                                if (adx < dragSlopPx && ady < dragSlopPx) continue
                                mode = when {
                                    ady > adx * 1.35f -> {
                                        if (sx < w / 2f) {
                                            startBrightness = currentBrightnessFraction()
                                            1
                                        } else {
                                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                            lastAppliedVol = curVol
                                            startVolumeFrac = curVol.toFloat() / maxVol.toFloat()
                                            2
                                        }
                                    }
                                    !isLive && curDuration > 0L && adx > ady * 1.35f -> {
                                        startPos = player.currentPosition.coerceAtLeast(0L)
                                        targetPos = startPos
                                        isScrubbing = true
                                        3
                                    }
                                    else -> break
                                }
                                activeDx = 0f
                                activeDy = 0f
                                change.consume()
                                continue
                            }

                            activeDx += delta.x
                            activeDy += delta.y
                            change.consume()
                            when (mode) {
                                1 -> {
                                    val span = (h * 0.65f).coerceAtLeast(240f)
                                    val next = (startBrightness - activeDy / span).coerceIn(0.01f, 1f)
                                    setBrightnessFraction(next)
                                    gestureHud = tr("亮度") to (next * 100f).roundToInt()
                                }
                                2 -> {
                                    val span = (h * 0.65f).coerceAtLeast(240f)
                                    val next = (startVolumeFrac - activeDy / span).coerceIn(0f, 1f)
                                    val volIdx = (next * maxVol).roundToInt().coerceIn(0, maxVol)
                                    if (volIdx != lastAppliedVol) {
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volIdx, 0)
                                        lastAppliedVol = volIdx
                                    }
                                    gestureHud = tr("音量") to ((volIdx * 100f) / maxVol).roundToInt()
                                }
                                3 -> {
                                    val deltaMs = ((activeDx / w.coerceAtLeast(300f)) * 90_000f).toLong()
                                    targetPos = (startPos + deltaMs).coerceIn(0L, curDuration)
                                    scrubFraction = (targetPos.toFloat() / curDuration.toFloat()).coerceIn(0f, 1f)
                                    val diffSec = (targetPos - startPos) / 1000L
                                    val sign = if (diffSec >= 0) "+" else ""
                                    gestureHud = "${Formatters.dur(targetPos / 1000L)}  (${sign}${diffSec}s)" to null
                                }
                            }
                        }

                        if (mode == 3) {
                            positionMs = targetPos
                            player.seekTo(targetPos)
                            isScrubbing = false
                            controlTick++
                        }
                        if (mode != 0) gestureHud = null
                    }
                }
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                val cw = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val ch = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val containerRatio = cw / ch
                val vRatio = videoAspectRatio.coerceIn(0.2f, 5f)

                // PlayerView 始终以 RESIZE_MODE_FIT 居中渲染自然比例 (drawnW x drawnH)，
                // 再直接对 TextureView 施加精确 (scaleX, scaleY) 矩阵变形：
                // 彻底绕开 SurfaceView/Media3/DeinterlaceGlEffect 锁死原始比例的问题，同时不拉伸字幕。
                val drawnW: Float
                val drawnH: Float
                if (containerRatio > vRatio) {
                    drawnH = ch
                    drawnW = ch * vRatio
                } else {
                    drawnW = cw
                    drawnH = cw / vRatio
                }

                val (sx, sy) = when (resizeMode) {
                    ASPECT_MODE_16_9 -> {
                        val tr = 16f / 9f
                        val tw = if (containerRatio > tr) ch * tr else cw
                        val th = if (containerRatio > tr) ch else cw / tr
                        (tw / drawnW) to (th / drawnH)
                    }
                    ASPECT_MODE_4_3 -> {
                        val tr = 4f / 3f
                        val tw = if (containerRatio > tr) ch * tr else cw
                        val th = if (containerRatio > tr) ch else cw / tr
                        (tw / drawnW) to (th / drawnH)
                    }
                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> {
                        (cw / drawnW) to (ch / drawnH)
                    }
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> {
                        val s = maxOf(cw / drawnW, ch / drawnH)
                        s to s
                    }
                    AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH -> {
                        val s = cw / drawnW
                        s to s
                    }
                    AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT -> {
                        val s = ch / drawnH
                        s to s
                    }
                    else -> 1f to 1f
                }

                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.view_tvh_player, null, false) as PlayerView).apply {
                            useController = false
                            clipChildren = true
                            this.player = player
                            this.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            (videoSurfaceView?.parent as? android.view.ViewGroup)?.clipChildren = false
                        }
                    },
                    update = { pv ->
                        if (pv.player !== player) pv.player = player
                        pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        pv.clipChildren = true
                        pv.videoSurfaceView?.let { sv ->
                            (sv.parent as? android.view.ViewGroup)?.clipChildren = false
                            sv.scaleX = sx
                            sv.scaleY = sy
                        }
                    }
                )
            }

            // 缓冲指示
            if (isBuffering && errorText == null) {
                CircularProgressIndicator(
                    color = c.accent,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // 居中手势 HUD
            gestureHud?.let { (label, pct) ->
                PlayerGestureHud(
                    label = label,
                    percent = pct,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // 错误提示
            errorText?.let { err ->
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 28.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xE615181E))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(tr("播放失败"), color = c.warn, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(err, color = Color(0xFFCCCCCC), fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PlayerPill(tr("重试"), accent = true) {
                            errorText = null
                            isBuffering = true
                            player.prepare()
                            player.play()
                        }
                        PlayerPill(tr("外部播放器"), accent = false, onClick = onOpenExternal)
                    }
                }
            }

            // 左侧独立锁屏/解锁悬浮键
            AnimatedVisibility(
                visible = !inPip && !showChannelDrawer && ((locked && showLockPill) || (!locked && showControls)),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 16.dp)
            ) {
                PlayerLockButton(
                    locked = locked,
                    onClick = {
                        if (locked) {
                            locked = false
                            showLockPill = false
                            showControls = true
                        } else {
                            locked = true
                            showControls = false
                            showLockPill = true
                        }
                    }
                )
            }

            // 完整全屏 OSD 控制层
            AnimatedVisibility(
                visible = showControls && !locked && !inPip && !showChannelDrawer,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerTopBar(
                        title = title,
                        channelNumber = currentChannel?.number ?: 0,
                        isLive = isLive,
                        techSummary = techSummary,
                        clockText = Formatters.hm(nowSec),
                        hasChannelList = channels.isNotEmpty(),
                        onBack = onBack,
                        onOpenChannels = {
                            showChannelDrawer = true
                            controlTick++
                        },
                        onEnterPip = onEnterPip,
                        onOpenExternal = onOpenExternal,
                        onOpenInfo = {
                            showStreamInfo = true
                            controlTick++
                        },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )

                    if (!isBuffering && errorText == null && gestureHud == null) {
                        PlayerCenterControls(
                            isPlaying = isPlaying,
                            canZapChannels = canZap,
                            isLive = isLive,
                            onPrevOrRewind = { if (canZap) zapRelative(-1) else seekRelative(-10_000L) },
                            onPlayPause = {
                                if (player.isPlaying) player.pause() else player.play()
                                controlTick++
                            },
                            onNextOrForward = { if (canZap) zapRelative(1) else seekRelative(10_000L) },
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    PlayerBottomBar(
                        isLive = isLive,
                        nowEvent = currentChannelUuid?.let { nowPlaying[it] },
                        nowSec = nowSec,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        isScrubbing = isScrubbing,
                        scrubFraction = scrubFraction,
                        onScrubChange = { frac ->
                            isScrubbing = true
                            scrubFraction = frac.coerceIn(0f, 1f)
                        },
                        onScrubFinished = {
                            val target = (scrubFraction * durationMs).toLong()
                            positionMs = target
                            player.seekTo(target)
                            isScrubbing = false
                            controlTick++
                        },
                        speed = playbackSpeed,
                        resizeLabel = resizeLabel,
                        hasSubtitles = hasSubtitles,
                        deinterlace = deinterlace,
                        preferSoftwareVideo = preferSoftwareVideo,
                        canRecord = isLive && !currentChannelUuid.isNullOrEmpty(),
                        isRecordingNow = !currentChannelUuid.isNullOrEmpty() && recordedChannelUuid == currentChannelUuid,
                        audioCodecTag = buildString {
                            if (audioCodecTag.isNotEmpty()) append(audioCodecTag)
                            val chTag = when (audioChannelMode) {
                                AUDIO_CHANNEL_LEFT -> "L"
                                AUDIO_CHANNEL_RIGHT -> "R"
                                else -> ""
                            }
                            if (chTag.isNotEmpty()) {
                                if (isNotEmpty()) append("·")
                                append(chTag)
                            }
                        },
                        onOpenAudio = { showAudioSheet = true; controlTick++ },
                        onOpenSubtitle = { showSubtitleSheet = true; controlTick++ },
                        onRecordCurrent = {
                            if (!recordBusy) {
                                showRecordConfirm = true
                                controlTick++
                            }
                        },
                        onToggleDeinterlace = {
                            val next = !deinterlace
                            deinterlace = next
                            prefs.deinterlace = next
                            prefs.save(this@PlayerActivity)
                            gestureHud = (if (next) tr("反交错：开") else tr("反交错：关")) to null
                            controlTick++
                        },
                        onToggleDecodeMode = {
                            preferSoftwareVideo = !preferSoftwareVideo
                            gestureHud = (if (preferSoftwareVideo) tr("已切换：软件解码") else tr("已切换：硬件解码")) to null
                            controlTick++
                        },
                        onOpenSpeed = { showSpeedSheet = true; controlTick++ },
                        onOpenAspect = { showAspectSheet = true; controlTick++ },
                        onToggleOrientation = { onToggleOrientation(); controlTick++ },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }

            // 右侧频道换台抽屉
            AnimatedVisibility(
                visible = showChannelDrawer && !inPip,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                PlayerChannelDrawer(
                    channels = channels,
                    nowPlaying = nowPlaying,
                    currentChannelUuid = currentChannelUuid,
                    onSelectChannel = { ch ->
                        showChannelDrawer = false
                        if (ch.uuid != currentChannelUuid) onSwitchChannel(ch)
                    },
                    onDismiss = { showChannelDrawer = false }
                )
            }
        }

        if (showAudioSheet) {
            PlayerAudioTrackSheet(
                player = player,
                tracks = currentTracks,
                audioChannelMode = audioChannelMode,
                onSelectChannelMode = { mode ->
                    audioChannelMode = mode
                    channelMixProcessor.channelMode = mode
                    val hint = when (mode) {
                        AUDIO_CHANNEL_LEFT -> tr("已切换：左声道")
                        AUDIO_CHANNEL_RIGHT -> tr("已切换：右声道")
                        else -> tr("已切换：立体声")
                    }
                    gestureHud = hint to null
                    controlTick++
                },
                onDismiss = { showAudioSheet = false }
            )
        }
        if (showSubtitleSheet) {
            PlayerSubtitleSheet(player = player, tracks = currentTracks, onDismiss = { showSubtitleSheet = false })
        }
        if (showSpeedSheet) {
            PlayerSpeedSheet(
                currentSpeed = playbackSpeed,
                onSelectSpeed = { sp ->
                    playbackSpeed = sp
                    player.playbackParameters = PlaybackParameters(sp)
                },
                onDismiss = { showSpeedSheet = false }
            )
        }
        if (showAspectSheet) {
            PlayerAspectSheet(
                currentMode = resizeMode,
                onSelectMode = { resizeMode = it },
                onDismiss = { showAspectSheet = false }
            )
        }
        if (showStreamInfo) {
            PlayerStreamInfoDialog(
                title = title,
                profileName = currentChannelUuid?.let { prefs.profileFor(it) } ?: prefs.profile,
                isLive = isLive,
                videoFormat = videoFormat,
                audioFormat = audioFormat,
                bufferedSec = bufferedSec,
                onDismiss = { showStreamInfo = false }
            )
        }
        if (showRecordConfirm && !currentChannelUuid.isNullOrEmpty()) {
            val chUuid = currentChannelUuid
            val curEv = nowPlaying[chUuid]?.takeIf { it.stop > nowSec && it.title.isNotEmpty() }
            val confirmMsg = if (curEv != null) {
                "${tr("从当前开始录制「")}${curEv.title}」（${tr("至")} ${Formatters.hm(curEv.stop)}）？"
            } else {
                "${tr("立即录制当前频道「")}$title」（${tr("默认 1 小时")}）？"
            }
            ConfirmDialog(
                title = tr("录制当前节目"),
                message = confirmMsg,
                confirmText = tr("开始录制"),
                onConfirm = {
                    if (recordBusy) return@ConfirmDialog
                    recordBusy = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching {
                                val api = TvhApi.from(prefs)
                                val cfg = api.dvrConfigUuid()
                                if (curEv != null) {
                                    api.recordEventSmart(curEv, cfg, 6)
                                    curEv.title
                                } else {
                                    val start = System.currentTimeMillis() / 1000L
                                    api.createRecording(start, start + 3600L, chUuid, title, title, 6, 0, 0, cfg)
                                    title
                                }
                            }
                        }
                        recordBusy = false
                        res.fold(
                            onSuccess = { recName ->
                                recordedChannelUuid = chUuid
                                gestureHud = "${tr("已开始录制：")}$recName" to null
                                Toast.makeText(this@PlayerActivity, "${tr("已开始录制：")}$recName", Toast.LENGTH_SHORT).show()
                            },
                            onFailure = { err ->
                                Toast.makeText(this@PlayerActivity, "${tr("录制失败：")}${err.message ?: ""}", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                },
                onDismiss = { showRecordConfirm = false }
            )
        }
    }
}
