package com.easydonald.tvhgo.ui.player

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easydonald.tvhgo.Channel
import com.easydonald.tvhgo.EpgEvent
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.R
import com.easydonald.tvhgo.ui.components.Formatters
import com.easydonald.tvhgo.ui.components.MeterBar
import com.easydonald.tvhgo.ui.components.TvhSearchBar
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import kotlin.math.roundToInt

/** 成熟全屏播放器顶栏：左返回 + 标题/直播点/编码参数/时钟，右纯净矢量图标区 */
@Composable
fun PlayerTopBar(
    title: String,
    channelNumber: Int,
    isLive: Boolean,
    techSummary: String,
    clockText: String,
    hasChannelList: Boolean,
    onBack: () -> Unit,
    onOpenChannels: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenExternal: () -> Unit,
    onOpenInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalTvhColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xDE000000), Color(0x66000000), Color.Transparent)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlayerIconButton(
            iconRes = R.drawable.ic_back,
            contentDescription = tr("返回"),
            onClick = onBack
        )

        Spacer(Modifier.width(6.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (channelNumber > 0) {
                    Text(
                        text = channelNumber.toString(),
                        color = c.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(c.accent.copy(alpha = 0.22f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                Text(
                    text = title.ifEmpty { "TvhGO" },
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isLive) c.success else c.accent)
                )
                Text(
                    text = if (isLive) "LIVE" else "DVR",
                    color = if (isLive) c.success else c.accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                if (techSummary.isNotEmpty()) {
                    Text(
                        text = "·  $techSummary",
                        color = Color(0xCCFFFFFF),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Text(
                    text = clockText,
                    color = Color(0x99FFFFFF),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(Modifier.width(4.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (hasChannelList) {
                PlayerIconButton(
                    iconRes = R.drawable.ic_channels,
                    contentDescription = tr("频道列表"),
                    onClick = onOpenChannels
                )
            }
            if (Build.VERSION.SDK_INT >= 26) {
                PlayerIconButton(
                    iconRes = R.drawable.ic_pip,
                    contentDescription = "PiP",
                    onClick = onEnterPip
                )
            }
            PlayerIconButton(
                iconRes = R.drawable.ic_open_external,
                contentDescription = tr("外部播放器"),
                onClick = onOpenExternal
            )
            PlayerIconButton(
                iconRes = R.drawable.ic_info,
                contentDescription = tr("流信息"),
                onClick = onOpenInfo
            )
        }
    }
}

/** 中央全矢量播放主控区 */
@Composable
fun PlayerCenterControls(
    isPlaying: Boolean,
    canZapChannels: Boolean,
    isLive: Boolean,
    onPrevOrRewind: () -> Unit,
    onPlayPause: () -> Unit,
    onNextOrForward: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (canZapChannels || !isLive) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0x55000000))
                    .clickable(onClick = onPrevOrRewind),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(if (canZapChannels) R.drawable.ic_skip_prev else R.drawable.ic_replay_10),
                    contentDescription = if (canZapChannels) tr("上一台") else "-10s",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color(0x78000000))
                .clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = if (isPlaying) tr("暂停") else tr("播放"),
                tint = Color.White,
                modifier = Modifier.size(34.dp)
            )
        }

        if (canZapChannels || !isLive) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0x55000000))
                    .clickable(onClick = onNextOrForward),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(if (canZapChannels) R.drawable.ic_skip_next else R.drawable.ic_forward_10),
                    contentDescription = if (canZapChannels) tr("下一台") else "+10s",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

/** 独立左侧锁屏/解锁悬浮图标键 */
@Composable
fun PlayerLockButton(
    locked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalTvhColors.current
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color(0x70000000))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(if (locked) R.drawable.ic_lock else R.drawable.ic_unlock),
            contentDescription = if (locked) tr("解锁屏幕") else tr("锁屏"),
            tint = if (locked) c.accent else Color.White,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** 成熟双层底部栏：上层进度/EPG 节目条，下层左侧音轨/字幕/倍速 + 右侧比例/旋转 */
@Composable
fun PlayerBottomBar(
    isLive: Boolean,
    nowEvent: EpgEvent?,
    nowSec: Long,
    positionMs: Long,
    durationMs: Long,
    isScrubbing: Boolean,
    scrubFraction: Float,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    speed: Float,
    resizeLabel: String,
    hasSubtitles: Boolean,
    deinterlace: Boolean,
    preferSoftwareVideo: Boolean,
    canRecord: Boolean,
    isRecordingNow: Boolean,
    audioCodecTag: String,
    onOpenAudio: () -> Unit,
    onOpenSubtitle: () -> Unit,
    onRecordCurrent: () -> Unit,
    onToggleDeinterlace: () -> Unit,
    onToggleDecodeMode: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenAspect: () -> Unit,
    onToggleOrientation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalTvhColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x73000000), Color(0xE6000000))))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (!isLive && durationMs > 0L) {
            val displayPos = if (isScrubbing) (scrubFraction * durationMs).toLong() else positionMs
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Formatters.dur(displayPos / 1000L),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Slider(
                    value = if (isScrubbing) scrubFraction else (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                    onValueChange = onScrubChange,
                    onValueChangeFinished = onScrubFinished,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = c.accent,
                        inactiveTrackColor = Color(0x4DFFFFFF)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                )
                Text(
                    text = Formatters.dur(durationMs / 1000L),
                    color = Color(0xCCFFFFFF),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        } else if (isLive && nowEvent != null && nowEvent.title.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${Formatters.hm(nowEvent.start)} - ${Formatters.hm(nowEvent.stop)}",
                    color = c.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = nowEvent.title,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (nowEvent.stop > nowEvent.start && nowSec in nowEvent.start until nowEvent.stop) {
                val pct = ((nowSec - nowEvent.start) * 100.0 / (nowEvent.stop - nowEvent.start)).roundToInt()
                Spacer(Modifier.height(5.dp))
                MeterBar(percent = pct, fillColor = c.accent)
            }
            Spacer(Modifier.height(6.dp))
        }

        // 下层工具栏：左侧工具项支持横滑避免竖屏溢出裁剪，右侧固定保留旋转按钮
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                PlayerToolAction(
                    iconRes = R.drawable.ic_audiotrack,
                    label = if (audioCodecTag.isNotEmpty()) "${tr("音轨")} $audioCodecTag" else tr("音轨"),
                    active = false,
                    onClick = onOpenAudio
                )
                PlayerToolAction(
                    iconRes = R.drawable.ic_subtitles,
                    label = tr("字幕"),
                    active = hasSubtitles,
                    onClick = onOpenSubtitle
                )
                if (canRecord) {
                    PlayerToolAction(
                        iconRes = R.drawable.ic_nav_dvr,
                        label = if (isRecordingNow) tr("录制中") else tr("录制"),
                        active = isRecordingNow,
                        warnTint = isRecordingNow,
                        onClick = onRecordCurrent
                    )
                }
                PlayerToolAction(
                    iconRes = null,
                    label = tr("反交错"),
                    active = deinterlace,
                    onClick = onToggleDeinterlace
                )
                PlayerToolAction(
                    iconRes = null,
                    label = if (preferSoftwareVideo) tr("软解") else tr("硬解"),
                    active = preferSoftwareVideo,
                    onClick = onToggleDecodeMode
                )
                if (!isLive) {
                    PlayerToolAction(
                        iconRes = null,
                        label = "${speed}x",
                        active = kotlin.math.abs(speed - 1f) > 0.05f,
                        onClick = onOpenSpeed
                    )
                }
                PlayerToolAction(
                    iconRes = R.drawable.ic_aspect,
                    label = resizeLabel,
                    active = false,
                    onClick = onOpenAspect
                )
            }

            Spacer(Modifier.width(4.dp))
            PlayerIconButton(
                iconRes = R.drawable.ic_rotate,
                contentDescription = tr("旋转"),
                onClick = onToggleOrientation
            )
        }
    }
}

/** 居中手势提示 HUD（亮度 / 音量 / 拖动进度） */
@Composable
fun PlayerGestureHud(
    label: String,
    percent: Int?,
    modifier: Modifier = Modifier
) {
    val c = LocalTvhColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xC4101318))
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (percent != null) "$label  $percent%" else label,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
        if (percent != null) {
            Spacer(Modifier.height(8.dp))
            MeterBar(
                percent = percent,
                fillColor = c.accent,
                modifier = Modifier.width(128.dp)
            )
        }
    }
}

/** 右侧直播换台抽屉 */
@Composable
fun PlayerChannelDrawer(
    channels: List<Channel>,
    nowPlaying: Map<String, EpgEvent>,
    currentChannelUuid: String?,
    onSelectChannel: (Channel) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalTvhColors.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(channels, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) channels
        else channels.filter { ch ->
            ch.name.orEmpty().lowercase().contains(q) || ch.number.toString().contains(q)
        }
    }
    val listState = rememberLazyListState()

    LaunchedEffect(currentChannelUuid) {
        val idx = filtered.indexOfFirst { it.uuid == currentChannelUuid }
        if (idx >= 0) listState.scrollToItem((idx - 2).coerceAtLeast(0))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0x73000000))
            .clickable(onClick = onDismiss)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(300.dp)
                .background(Color(0xF212161D))
                .clickable(enabled = false) {}
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${tr("频道列表")} (${filtered.size})",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                PlayerIconButton(
                    iconRes = R.drawable.ic_clear,
                    contentDescription = tr("关闭"),
                    onClick = onDismiss
                )
            }

            TvhSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = tr("搜索频道"),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )

            Spacer(Modifier.height(4.dp))
            HorizontalDivider(thickness = 0.6.dp, color = Color(0x28FFFFFF))

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { it.uuid }) { ch ->
                    val active = ch.uuid == currentChannelUuid
                    val ep = nowPlaying[ch.uuid]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) c.accent.copy(alpha = 0.22f) else Color(0x18FFFFFF))
                            .let {
                                if (active) it.border(1.dp, c.accent, RoundedCornerShape(12.dp)) else it
                            }
                            .clickable { onSelectChannel(ch) }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (ch.number > 0) ch.number.toString() else "—",
                            color = if (active) c.accent else Color(0xAAFFFFFF),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.width(34.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ch.name.orEmpty(),
                                color = if (active) c.accent else Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (ep != null && ep.title.isNotEmpty()) {
                                Text(
                                    text = "${Formatters.hm(ep.start)} ${ep.title}",
                                    color = Color(0x99FFFFFF),
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerIconButton(
    iconRes: Int,
    contentDescription: String?,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
private fun PlayerToolAction(
    iconRes: Int?,
    label: String,
    active: Boolean,
    warnTint: Boolean = false,
    onClick: () -> Unit
) {
    val c = LocalTvhColors.current
    val fg = when {
        warnTint -> c.warn
        active -> c.accent
        else -> Color.White
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun PlayerPill(label: String, accent: Boolean, onClick: () -> Unit) {
    val c = LocalTvhColors.current
    val shape = RoundedCornerShape(10.dp)
    Text(
        text = label,
        color = if (accent) c.accent else Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(shape)
            .background(if (accent) c.accent.copy(alpha = 0.22f) else Color(0x38FFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    )
}
