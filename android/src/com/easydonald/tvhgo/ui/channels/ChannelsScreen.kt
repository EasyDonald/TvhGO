package com.easydonald.tvhgo.ui.channels

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easydonald.tvhgo.Channel
import com.easydonald.tvhgo.ChannelDetailActivity
import com.easydonald.tvhgo.EpgEvent
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.R
import com.easydonald.tvhgo.ui.components.ActionBottomSheet
import com.easydonald.tvhgo.ui.components.EmptyStateBox
import com.easydonald.tvhgo.ui.components.FilterChipPill
import com.easydonald.tvhgo.ui.components.FlatIconButton
import com.easydonald.tvhgo.ui.components.Formatters
import com.easydonald.tvhgo.ui.components.MeterBar
import com.easydonald.tvhgo.ui.components.PiconImage
import com.easydonald.tvhgo.ui.components.TvhCenterDialog
import com.easydonald.tvhgo.ui.components.TvhFormField
import com.easydonald.tvhgo.ui.components.TvhSearchBar
import com.easydonald.tvhgo.ui.state.TvhAppState
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun ChannelsScreen(state: TvhAppState) {
    val c = LocalTvhColors.current
    val ctx = LocalContext.current
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()

    var showSortSheet by remember { mutableStateOf(false) }
    var menuChannel by remember { mutableStateOf<Channel?>(null) }
    var editChannel by remember { mutableStateOf<Channel?>(null) }
    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }

    // 滚动列表或网格时自动收起键盘
    LaunchedEffect(listState.isScrollInProgress, gridState.isScrollInProgress) {
        if (listState.isScrollInProgress || gridState.isScrollInProgress) {
            focusManager.clearFocus()
        }
    }

    // 每 30 秒推进进度条，若有节目跨整点结束则自动在后台拉取新一轮「正在播出」EPG
    LaunchedEffect(state.subtitleMode) {
        if (state.subtitleMode != 1) return@LaunchedEffect
        while (true) {
            nowSec = System.currentTimeMillis() / 1000L
            state.refreshExpiredNowPlaying(nowSec)
            delay(30_000L)
        }
    }

    val favVer = state.favoritesVersion
    val filtered = remember(
        state.allChannels,
        state.channelQuery,
        state.channelTagFilter,
        state.channelSort,
        state.tagNames,
        favVer
    ) {
        val q = state.channelQuery.trim().lowercase()
        val tag = state.channelTagFilter
        val list = state.allChannels.filter { ch ->
            val name = ch.name.orEmpty()
            val matchQuery = q.isEmpty() || name.lowercase().contains(q) || ch.number.toString().contains(q)
            val matchTag = when {
                tag == null -> true
                tag == TvhAppState.TAG_FAV -> state.isFavorite(ch)
                state.tagNames.containsKey(tag) -> ch.tags.contains(tag)
                else -> true
            }
            matchQuery && matchTag
        }
        val favCmp = compareByDescending<Channel> { state.isFavorite(it) }
        when (state.channelSort) {
            1 -> list.sortedWith(favCmp.thenByDescending { it.number }.thenBy { it.name.orEmpty().lowercase() })
            2 -> list.sortedWith(favCmp.thenBy { it.name.orEmpty().lowercase() })
            else -> list.sortedWith(favCmp.thenBy { it.number }.thenBy { it.name.orEmpty().lowercase() })
        }
    }

    val tagEntries = remember(state.tagNames) {
        buildList<Pair<String?, String>> {
            add(null to tr("全部"))
            add(TvhAppState.TAG_FAV to "★ ${tr("置顶")}")
            state.tagNames.forEach { (k, v) -> add(k to v) }
        }
    }

    val sortLabel = when (state.channelSort) {
        1 -> "9→1"
        2 -> "A→Z"
        else -> "1→9"
    }

    fun openDetail(ch: Channel) {
        focusManager.clearFocus()
        val i = Intent(ctx, ChannelDetailActivity::class.java).apply {
            putExtra("uuid", ch.uuid)
            putExtra("name", ch.name)
            putExtra("number", ch.number)
        }
        ctx.startActivity(i)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
    ) {
        // 顶部精简工具区：第 1 行搜索框 + 视图模式切换 + 排序，第 2 行横向分组芯片条
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvhSearchBar(
                    value = state.channelQuery,
                    onValueChange = { state.channelQuery = it },
                    placeholder = tr("搜索频道（名称或频道号）"),
                    modifier = Modifier.weight(1f)
                )
                FlatIconButton(
                    iconRes = if (state.channelGridMode) R.drawable.ic_view_list else R.drawable.ic_view_grid,
                    contentDescription = if (state.channelGridMode) tr("列表模式") else tr("卡片模式"),
                    onClick = {
                        focusManager.clearFocus()
                        state.updateChannelGridMode(!state.channelGridMode)
                    },
                    size = 40.dp
                )
                FilterChipPill(
                    label = sortLabel,
                    selected = state.channelSort != 0,
                    onClick = {
                        focusManager.clearFocus()
                        showSortSheet = true
                    }
                )
            }

            // 横向可滚动分组标签条 + 独立间隔后的频道总数徽章（不再与滚动边缘文字黏连）
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 14.dp, end = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tagEntries.forEach { (key, label) ->
                        FilterChipPill(
                            label = label,
                            selected = state.channelTagFilter == key,
                            onClick = {
                                focusManager.clearFocus()
                                state.channelTagFilter = key
                            }
                        )
                    }
                }
                if (state.allChannels.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .width(0.8.dp)
                            .height(16.dp)
                            .background(c.line)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${filtered.size}/${state.allChannels.size}",
                        color = c.dim,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .padding(end = 14.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.surfaceAlt)
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }
        }

        HorizontalDivider(thickness = 0.6.dp, color = c.line)

        if (filtered.isEmpty()) {
            val emptyMsg = when {
                state.loading -> tr("正在加载频道…")
                state.allChannels.isEmpty() -> state.channelStatusText.ifEmpty { tr("暂无频道") }
                else -> tr("暂无匹配的频道")
            }
            EmptyStateBox(
                message = emptyMsg,
                modifier = Modifier.weight(1f)
            )
        } else if (state.channelGridMode) {
            // APTV 风格双列频道卡片框架模式（点击直接播放，右上角进节目单，长按弹菜单）
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = gridState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 128.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.uuid }) { ch ->
                    ChannelGridCard(
                        channel = ch,
                        isFav = state.isFavorite(ch),
                        showIcons = state.showIcons,
                        subtitleMode = state.subtitleMode,
                        nowEvent = state.nowPlaying[ch.uuid],
                        nowSec = nowSec,
                        tagNames = state.tagNames,
                        onPlay = {
                            focusManager.clearFocus()
                            state.playChannel(ch)
                        },
                        onOpenDetail = { openDetail(ch) },
                        onLongClick = {
                            focusManager.clearFocus()
                            menuChannel = ch
                        }
                    )
                }
            }
        } else {
            // 经典列表模式（点击进节目单，右侧按钮直接播放，长按弹菜单）
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 128.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.uuid }) { ch ->
                    ChannelRow(
                        channel = ch,
                        isFav = state.isFavorite(ch),
                        showIcons = state.showIcons,
                        subtitleMode = state.subtitleMode,
                        nowEvent = state.nowPlaying[ch.uuid],
                        nowSec = nowSec,
                        tagNames = state.tagNames,
                        onClick = { openDetail(ch) },
                        onLongClick = {
                            focusManager.clearFocus()
                            menuChannel = ch
                        },
                        onQuickPlay = {
                            focusManager.clearFocus()
                            state.playChannel(ch)
                        }
                    )
                }
            }
        }
    }

    if (showSortSheet) {
        val opts = listOf(tr("频道号 1→9"), tr("频道号 9→1"), tr("名称 A→Z"))
        ActionBottomSheet(
            title = tr("频道排序"),
            items = opts,
            selectedIndex = state.channelSort,
            onSelect = { state.updateChannelSort(it) },
            onDismiss = { showSortSheet = false }
        )
    }

    menuChannel?.let { ch ->
        val fav = state.isFavorite(ch)
        val items = listOf(
            tr("播放"),
            tr("复制串流链接"),
            tr("查看节目单 (EPG)"),
            if (fav) tr("取消置顶") else tr("置顶频道"),
            tr("编辑频道"),
            if (ch.enabled) tr("禁用频道") else tr("启用频道"),
            tr("复制频道 ID")
        )
        ActionBottomSheet(
            title = "${ch.number}  ${ch.name}",
            items = items,
            onSelect = { idx ->
                when (idx) {
                    0 -> state.playChannel(ch)
                    1 -> state.requestStreamLink(ch)
                    2 -> openDetail(ch)
                    3 -> state.toggleFavorite(ch)
                    4 -> editChannel = ch
                    5 -> state.toggleChannelEnabled(ch)
                    6 -> state.copy(ch.uuid)
                }
            },
            onDismiss = { menuChannel = null }
        )
    }

    editChannel?.let { ch ->
        EditChannelDialog(
            channel = ch,
            onSave = { name, num ->
                if (name.isEmpty()) {
                    state.toast(tr("名称不能为空"))
                } else {
                    editChannel = null
                    state.updateChannel(ch, name, num)
                }
            },
            onDismiss = { editChannel = null }
        )
    }
}

/** APTV 风格独立频道卡片框架（上台标视窗 + 下节目信息与进度） */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelGridCard(
    channel: Channel,
    isFav: Boolean,
    showIcons: Boolean,
    subtitleMode: Int,
    nowEvent: EpgEvent?,
    nowSec: Long,
    tagNames: Map<String, String>,
    onPlay: () -> Unit,
    onOpenDetail: () -> Unit,
    onLongClick: () -> Unit
) {
    val c = LocalTvhColors.current
    val shape = RoundedCornerShape(16.dp)
    val subtitle = if (subtitleMode == 1) {
        if (nowEvent != null && nowEvent.title.isNotEmpty()) nowEvent.title else ""
    } else {
        channel.tags.mapNotNull { tagNames[it] }.take(2).joinToString(" · ")
    }
    val progressPct = if (subtitleMode == 1 && nowEvent != null && nowEvent.stop > nowEvent.start && nowSec in nowEvent.start until nowEvent.stop) {
        ((nowSec - nowEvent.start) * 100.0 / (nowEvent.stop - nowEvent.start)).roundToInt()
    } else -1

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .border(0.6.dp, c.line, shape)
            .combinedClickable(onClick = onPlay, onLongClick = onLongClick)
    ) {
        // 上半：台标/频道号展示视窗
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
                .background(c.surfaceAlt)
                .padding(8.dp)
        ) {
            // 左上频道号徽章
            if (channel.number > 0) {
                Text(
                    text = channel.number.toString(),
                    color = c.dim,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.card.copy(alpha = 0.85f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }

            // 右上节目单详情按钮
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(c.card.copy(alpha = 0.85f))
                    .clickable(onClick = onOpenDetail),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_info),
                    contentDescription = tr("查看节目单 (EPG)"),
                    tint = c.dim,
                    modifier = Modifier.size(14.dp)
                )
            }

            // 居中台标或大号频道号
            if (showIcons) {
                PiconImage(
                    iconUrl = channel.iconUrl,
                    fallbackNumber = channel.number,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(48.dp)
                )
            } else {
                Text(
                    text = if (channel.number > 0) channel.number.toString() else channel.name.orEmpty().take(2),
                    color = if (channel.enabled) c.accent else c.dim,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        // 下半：频道名 + 当前节目 + 细进度条
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp)
        ) {
            Text(
                text = (if (isFav) "★ " else "") + channel.name.orEmpty(),
                color = if (channel.enabled) c.text else c.dim,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle.ifEmpty { if (!channel.enabled) tr("已禁用") else "—" },
                color = c.dim,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (progressPct >= 0) {
                Spacer(Modifier.height(6.dp))
                MeterBar(percent = progressPct, fillColor = c.accent)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelRow(
    channel: Channel,
    isFav: Boolean,
    showIcons: Boolean,
    subtitleMode: Int,
    nowEvent: EpgEvent?,
    nowSec: Long,
    tagNames: Map<String, String>,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onQuickPlay: () -> Unit
) {
    val c = LocalTvhColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(c.card)
            .border(0.6.dp, c.line, RoundedCornerShape(15.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showIcons) {
            PiconImage(iconUrl = channel.iconUrl, fallbackNumber = channel.number)
        } else {
            Box(
                modifier = Modifier
                    .width(46.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.surfaceAlt),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (channel.number > 0) channel.number.toString() else "—",
                    color = c.dim,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = (if (isFav) "★ " else "") + channel.name.orEmpty(),
                    color = if (channel.enabled) c.text else c.dim,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!channel.enabled) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = tr("已禁用"),
                        color = c.dim,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.surfaceAlt)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }

            val subtitle = if (subtitleMode == 1) {
                if (nowEvent != null && nowEvent.title.isNotEmpty()) {
                    "${Formatters.hm(nowEvent.start)}-${Formatters.hm(nowEvent.stop)}  ${nowEvent.title}"
                } else ""
            } else {
                channel.tags.mapNotNull { tagNames[it] }.take(2).joinToString(" · ")
            }

            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = c.dim,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (subtitleMode == 1 && nowEvent != null && nowEvent.stop > nowEvent.start) {
                if (nowSec in nowEvent.start until nowEvent.stop) {
                    val pct = ((nowSec - nowEvent.start) * 100.0 / (nowEvent.stop - nowEvent.start)).roundToInt()
                    Spacer(Modifier.height(6.dp))
                    MeterBar(percent = pct, fillColor = c.accent)
                }
            }
        }

        Spacer(Modifier.width(10.dp))

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(c.accentSoft)
                .clickable(onClick = onQuickPlay),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_play),
                contentDescription = tr("播放"),
                tint = if (channel.enabled) c.accent else c.dim,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun EditChannelDialog(
    channel: Channel,
    onSave: (String, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(channel.uuid) { mutableStateOf(channel.name.orEmpty()) }
    var numberText by remember(channel.uuid) { mutableStateOf(channel.number.toString()) }

    TvhCenterDialog(
        title = tr("编辑频道"),
        onDismiss = onDismiss,
        positiveText = tr("保存"),
        onPositive = {
            val num = numberText.trim().toIntOrNull() ?: channel.number
            onSave(name.trim(), num)
        },
        negativeText = tr("取消")
    ) {
        TvhFormField(label = tr("名称"), value = name, onValueChange = { name = it })
        TvhFormField(
            label = tr("频道号"),
            value = numberText,
            onValueChange = { numberText = it },
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done
        )
    }
}
