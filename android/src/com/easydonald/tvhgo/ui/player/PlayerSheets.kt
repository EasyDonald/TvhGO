package com.easydonald.tvhgo.ui.player

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.ui.components.ActionBottomSheet
import com.easydonald.tvhgo.ui.components.DetailDialog
import com.easydonald.tvhgo.ui.components.Formatters
import com.easydonald.tvhgo.ui.components.InlineChoicePills
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import java.util.Locale

internal data class TrackEntry(
    val label: String,
    val group: Tracks.Group,
    val trackIndex: Int,
    val selected: Boolean
)

@OptIn(UnstableApi::class)
internal fun collectTracks(tracks: Tracks, trackType: Int): List<TrackEntry> {
    val out = ArrayList<TrackEntry>()
    for (g in tracks.groups) {
        if (g.type != trackType) continue
        for (i in 0 until g.length) {
            if (!g.isTrackSupported(i)) continue
            val f = g.getTrackFormat(i)
            val lang = f.language?.takeIf { it.isNotBlank() && it != "und" }
                ?.let { Locale.forLanguageTag(it).displayLanguage.ifBlank { it } }
            val parts = buildList {
                f.label?.takeIf { it.isNotBlank() }?.let { add(it) }
                if (lang != null && none { it.equals(lang, ignoreCase = true) }) add(lang)
                f.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US)?.let { add(it) }
                if (trackType == C.TRACK_TYPE_AUDIO) {
                    if (f.channelCount > 0) add(if (f.channelCount == 6) "5.1" else "${f.channelCount}ch")
                    if (f.bitrate > 0) add("${f.bitrate / 1000} kbps")
                }
            }
            val defaultName = if (trackType == C.TRACK_TYPE_AUDIO) "${tr("音轨")} #${out.size + 1}"
            else "${tr("字幕")} #${out.size + 1}"
            out.add(
                TrackEntry(
                    label = parts.joinToString(" · ").ifEmpty { defaultName },
                    group = g,
                    trackIndex = i,
                    selected = g.isTrackSelected(i)
                )
            )
        }
    }
    return out
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerAudioTrackSheet(
    player: ExoPlayer,
    tracks: Tracks,
    audioChannelMode: Int,
    onSelectChannelMode: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalTvhColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val maxListHeight = (LocalConfiguration.current.screenHeightDp * 0.48f).dp

    val audioTracks = remember(tracks) { collectTracks(tracks, C.TRACK_TYPE_AUDIO) }
    val labels = buildList {
        add(tr("自动"))
        addAll(audioTracks.map { it.label })
    }
    val hasOverride = player.trackSelectionParameters.overrides.values.any { it.type == C.TRACK_TYPE_AUDIO }
    val selectedIdx = if (!hasOverride) 0 else (audioTracks.indexOfFirst { it.selected } + 1).coerceAtLeast(0)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.card,
        contentColor = c.text,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = tr("音轨与声道"),
                color = c.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )

            Spacer(Modifier.height(6.dp))
            Text(
                text = tr("声道模式（双语左右声道切换）"),
                color = c.dim,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
            InlineChoicePills(
                options = listOf(tr("立体声"), tr("左声道"), tr("右声道")),
                selectedIndex = audioChannelMode.coerceIn(0, 2),
                onSelect = onSelectChannelMode,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(thickness = 0.6.dp, color = c.line)
            Spacer(Modifier.height(8.dp))

            Text(
                text = if (audioTracks.isEmpty()) tr("当前流未检测到多音轨") else tr("音轨"),
                color = c.dim,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxListHeight),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(labels) { idx, label ->
                    val sel = idx == selectedIdx
                    val shape = RoundedCornerShape(12.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(if (sel) c.accentSoft else c.surfaceAlt)
                            .border(
                                width = if (sel) 1.dp else 0.6.dp,
                                color = if (sel) c.accent else c.line,
                                shape = shape
                            )
                            .clickable {
                                val builder = player.trackSelectionParameters.buildUpon()
                                if (idx == 0) {
                                    builder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                                } else {
                                    val entry = audioTracks[idx - 1]
                                    builder.setOverrideForType(TrackSelectionOverride(entry.group.mediaTrackGroup, entry.trackIndex))
                                }
                                player.trackSelectionParameters = builder.build()
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = (if (sel) "✓ " else "") + label,
                            color = if (sel) c.accent else c.text,
                            fontSize = 14.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerSubtitleSheet(
    player: ExoPlayer,
    tracks: Tracks,
    onDismiss: () -> Unit
) {
    val textTracks = remember(tracks) { collectTracks(tracks, C.TRACK_TYPE_TEXT) }
    val disabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
    val labels = buildList {
        add(tr("关闭字幕"))
        addAll(textTracks.map { it.label })
    }
    val selectedIdx = if (disabled) 0 else (textTracks.indexOfFirst { it.selected } + 1).coerceAtLeast(0)

    ActionBottomSheet(
        title = tr("字幕"),
        subtitle = if (textTracks.isEmpty()) tr("当前流未检测到内嵌字幕") else null,
        items = labels,
        selectedIndex = selectedIdx,
        onSelect = { idx ->
            val builder = player.trackSelectionParameters.buildUpon()
            if (idx == 0) {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
            } else {
                val entry = textTracks[idx - 1]
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                builder.setOverrideForType(TrackSelectionOverride(entry.group.mediaTrackGroup, entry.trackIndex))
            }
            player.trackSelectionParameters = builder.build()
        },
        onDismiss = onDismiss
    )
}

@Composable
fun PlayerSpeedSheet(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    val labels = speeds.map { "${it}x" }
    val sel = speeds.indexOfFirst { kotlin.math.abs(it - currentSpeed) < 0.05f }.coerceAtLeast(2)
    ActionBottomSheet(
        title = tr("播放倍速"),
        items = labels,
        selectedIndex = sel,
        onSelect = { onSelectSpeed(speeds[it]) },
        onDismiss = onDismiss
    )
}

const val ASPECT_MODE_16_9 = 100
const val ASPECT_MODE_4_3 = 101

@OptIn(UnstableApi::class)
@Composable
fun PlayerAspectSheet(
    currentMode: Int,
    onSelectMode: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val modes = listOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT to tr("适应画面（默认）"),
        ASPECT_MODE_16_9 to tr("强制 16:9"),
        ASPECT_MODE_4_3 to tr("强制 4:3"),
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to tr("等比铺满（裁边）"),
        AspectRatioFrameLayout.RESIZE_MODE_FILL to tr("拉伸铺满"),
        AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH to tr("固定宽度"),
        AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT to tr("固定高度")
    )
    val sel = modes.indexOfFirst { it.first == currentMode }.coerceAtLeast(0)
    ActionBottomSheet(
        title = tr("画面比例"),
        items = modes.map { it.second },
        selectedIndex = sel,
        onSelect = { onSelectMode(modes[it].first) },
        onDismiss = onDismiss
    )
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerStreamInfoDialog(
    title: String,
    profileName: String,
    isLive: Boolean,
    videoFormat: Format?,
    audioFormat: Format?,
    bufferedSec: Long,
    onDismiss: () -> Unit
) {
    val msg = buildString {
        append("${tr("频道 / 标题")}：$title\n")
        append("${tr("模式")}：${if (isLive) "LIVE" else "DVR / VOD"}")
        if (profileName.isNotEmpty()) append("  ·  profile $profileName")
        append("\n${tr("缓冲余量")}：${bufferedSec}s\n\n")

        append("— ${tr("视频流")} —\n")
        if (videoFormat != null) {
            if (videoFormat.width > 0 && videoFormat.height > 0) {
                append("${tr("分辨率")}：${videoFormat.width} × ${videoFormat.height}\n")
            }
            if (videoFormat.frameRate > 0f) {
                append("${tr("帧率")}：${String.format(Locale.US, "%.2f fps", videoFormat.frameRate)}\n")
            }
            val vCodec = listOfNotNull(videoFormat.sampleMimeType, videoFormat.codecs).joinToString(" / ")
            if (vCodec.isNotEmpty()) append("${tr("编码")}：$vCodec\n")
            if (videoFormat.bitrate > 0) {
                append("${tr("码率")}：${Formatters.bps(videoFormat.bitrate.toLong())}\n")
            }
        } else {
            append("${tr("暂无视频轨信息")}\n")
        }

        append("\n— ${tr("音频流")} —\n")
        if (audioFormat != null) {
            val aCodec = listOfNotNull(audioFormat.sampleMimeType, audioFormat.codecs).joinToString(" / ")
            if (aCodec.isNotEmpty()) append("${tr("编码")}：$aCodec\n")
            if (audioFormat.channelCount > 0) {
                val ch = if (audioFormat.channelCount == 6) "5.1 (6ch)" else "${audioFormat.channelCount}ch"
                append("${tr("声道")}：$ch\n")
            }
            if (audioFormat.sampleRate > 0) {
                append("${tr("采样率")}：${audioFormat.sampleRate} Hz\n")
            }
            if (audioFormat.bitrate > 0) {
                append("${tr("码率")}：${audioFormat.bitrate / 1000} kbps\n")
            }
            audioFormat.language?.takeIf { it.isNotBlank() && it != "und" }?.let {
                append("${tr("语言")}：$it\n")
            }
        } else {
            append("${tr("暂无音频轨信息")}\n")
        }
    }.trimEnd()

    DetailDialog(
        title = tr("流媒体技术信息"),
        message = msg,
        onDismiss = onDismiss
    )
}
