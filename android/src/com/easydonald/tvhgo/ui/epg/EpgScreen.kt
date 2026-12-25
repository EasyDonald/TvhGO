package com.easydonald.tvhgo.ui.epg

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easydonald.tvhgo.Channel
import com.easydonald.tvhgo.EpgEvent
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.TvhApi
import com.easydonald.tvhgo.ui.components.ActionBottomSheet
import com.easydonald.tvhgo.ui.components.CardContainer
import com.easydonald.tvhgo.ui.components.ConfirmDialog
import com.easydonald.tvhgo.ui.components.DetailDialog
import com.easydonald.tvhgo.ui.components.EmptyStateBox
import com.easydonald.tvhgo.ui.components.FilterChipPill
import com.easydonald.tvhgo.ui.components.Formatters
import com.easydonald.tvhgo.ui.components.MeterBar
import com.easydonald.tvhgo.ui.components.StatusBadge
import com.easydonald.tvhgo.ui.components.TvhSearchBar
import com.easydonald.tvhgo.ui.state.TvhAppState
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import kotlin.math.roundToInt

@Composable
fun EpgScreen(state: TvhAppState) {
    val c = LocalTvhColors.current
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) focusManager.clearFocus()
    }

    var showTagSheet by remember { mutableStateOf(false) }
    var showSpanSheet by remember { mutableStateOf(false) }
    var menuEvent by remember { mutableStateOf<EpgEvent?>(null) }
    var detailEvent by remember { mutableStateOf<EpgEvent?>(null) }
    var seriesEvent by remember { mutableStateOf<EpgEvent?>(null) }
    var scrollToNowTick by remember { mutableIntStateOf(0) }

    // 列表模式回到「现在」时滚回顶部
    LaunchedEffect(scrollToNowTick) {
        if (scrollToNowTick > 0 && state.epgListMode) {
            listState.animateScrollToItem(0)
        }
    }

    // 切换到列表模式时若之前在时间轴回退过，自动归零回当前时间
    LaunchedEffect(state.epgListMode) {
        if (state.epgListMode && state.epgOffsetSec < 0L) {
            state.epgOffsetSec = 0L
            state.loadEpg()
        }
    }

    val byUuid = remember(state.allChannels) { state.allChannels.associateBy { it.uuid } }

    fun matchesTag(chUuid: String): Boolean {
        val tag = state.epgTagFilter ?: return true
        if (!state.tagNames.containsKey(tag)) return true
        val ch = byUuid[chUuid] ?: return false
        return ch.tags.contains(tag)
    }

    val (timelineRows, timelineEvents) = remember(
        state.epgAll,
        state.epgTagFilter,
        state.allChannels,
        state.favoritesVersion
    ) {
        val evs = state.epgAll.filter { matchesTag(it.channelUuid) }
        val seen = HashSet<String>()
        val rows = ArrayList<Channel>()
        for (e in evs) {
            if (!seen.add(e.channelUuid)) continue
            val ch = byUuid[e.channelUuid] ?: Channel().apply {
                uuid = e.channelUuid
                name = e.channelName
                number = e.channelNumber.toIntOrNull() ?: 0
            }
            rows.add(ch)
        }
        rows.sortWith(
            compareByDescending<Channel> { state.isFavorite(it) }
                .thenBy { it.number }
                .thenBy { it.name.orEmpty().lowercase() }
        )
        rows to evs
    }

    val listEvents = remember(
        state.epgAll,
        state.epgServerResults,
        state.epgServerSearchActive,
        state.epgSearchQuery,
        state.epgTagFilter,
        state.allChannels
    ) {
        val src = if (state.epgServerSearchActive) state.epgServerResults else state.epgAll
        val q = state.epgSearchQuery.trim().lowercase()
        src.filter { e ->
            if (!matchesTag(e.channelUuid)) return@filter false
            if (!state.epgServerSearchActive && q.isNotEmpty()) {
                val hay = "${e.title} ${e.channelName} ${e.subtitle} ${e.description}".lowercase()
                if (!hay.contains(q)) return@filter false
            }
            true
        }.sortedWith(compareBy<EpgEvent> { it.start }.thenBy { it.channelName.lowercase() })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
    ) {
        // 第 1 行：搜索框 + 全库搜索
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvhSearchBar(
                value = state.epgSearchQuery,
                onValueChange = { q ->
                    state.epgSearchQuery = q
                    if (state.epgServerSearchActive) {
                        state.epgServerSearchActive = false
                        state.epgServerResults = emptyList()
                    }
                    if (q.isNotEmpty() && !state.epgListMode) {
                        state.updateEpgMode(true)
                    }
                },
                placeholder = tr("搜索节目（标题 / 频道）"),
                onSearch = {
                    if (state.epgSearchQuery.trim().isNotEmpty()) {
                        state.runEpgServerSearch(state.epgSearchQuery)
                    }
                },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            FilterChipPill(
                label = tr("搜全部"),
                selected = state.epgServerSearchActive,
                onClick = {
                    focusManager.clearFocus()
                    state.runEpgServerSearch(state.epgSearchQuery)
                }
            )
        }

        // 第 2 行：时间导航 + 分组 + 跨度（Tvheadend 不保留已播节目，时间轴与列表均不显示 -3h）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavPill(tr("现在"), accent = state.epgOffsetSec == 0L) {
                focusManager.clearFocus()
                state.epgServerSearchActive = false
                if (state.epgOffsetSec != 0L) {
                    state.epgOffsetSec = 0L
                    state.loadEpg()
                }
                scrollToNowTick++
            }
            if (state.epgOffsetSec > 0L) {
                NavPill("${Formatters.hm(state.epgFromSec)}~${Formatters.hm(state.epgToSec)}", accent = true) {
                    focusManager.clearFocus()
                    state.epgServerSearchActive = false
                    state.epgOffsetSec = 0L
                    state.loadEpg()
                    scrollToNowTick++
                }
            }
            NavPill("+3h ›", accent = false) {
                focusManager.clearFocus()
                state.epgOffsetSec += 3 * 3600L
                state.epgServerSearchActive = false
                state.loadEpg()
            }

            val tagLabel = state.epgTagFilter?.let { state.tagNames[it] } ?: tr("全部分组")
            FilterChipPill(
                label = tagLabel,
                selected = state.epgTagFilter != null,
                onClick = {
                    focusManager.clearFocus()
                    showTagSheet = true
                },
                modifier = Modifier.widthIn(max = 120.dp)
            )
            FilterChipPill(
                label = "${state.epgHours}h",
                selected = false,
                onClick = {
                    focusManager.clearFocus()
                    showSpanSheet = true
                }
            )
        }

        HorizontalDivider(thickness = 0.6.dp, color = c.line)

        if (!state.epgListMode) {
            if (timelineRows.isEmpty()) {
                val msg = when {
                    state.loading -> tr("正在读取节目单…")
                    state.epgStatusText.isNotEmpty() -> state.epgStatusText
                    state.epgTagFilter != null -> tr("当前分组暂无节目单")
                    else -> tr("暂无节目单")
                }
                EmptyStateBox(msg, modifier = Modifier.weight(1f))
            } else {
                EpgTimelineGrid(
                    channels = timelineRows,
                    events = timelineEvents,
                    winStart = state.epgFromSec,
                    winEnd = state.epgToSec,
                    isNowWindow = state.epgOffsetSec == 0L,
                    scrollToNowTick = scrollToNowTick,
                    onEventClick = {
                        focusManager.clearFocus()
                        menuEvent = it
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        } else {
            if (listEvents.isEmpty()) {
                val msg = when {
                    state.loading -> tr("正在读取节目单…")
                    state.epgStatusText.isNotEmpty() -> state.epgStatusText
                    else -> tr("暂无匹配的节目")
                }
                EmptyStateBox(msg, modifier = Modifier.weight(1f))
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 128.dp)
                ) {
                    items(listEvents, key = { "${it.eventId}_${it.channelUuid}_${it.start}" }) { e ->
                        EpgListCard(
                            event = e,
                            showDate = state.epgServerSearchActive,
                            onClick = {
                                focusManager.clearFocus()
                                menuEvent = e
                            }
                        )
                    }
                }
            }
        }
    }

    if (showTagSheet) {
        val keys = buildList<String?> {
            add(null)
            addAll(state.tagNames.keys)
        }
        val labels = buildList {
            add(tr("全部分组"))
            addAll(state.tagNames.values)
        }
        val sel = keys.indexOf(state.epgTagFilter).coerceAtLeast(0)
        ActionBottomSheet(
            title = tr("选择分组"),
            items = labels,
            selectedIndex = sel,
            onSelect = { state.epgTagFilter = keys[it] },
            onDismiss = { showTagSheet = false }
        )
    }

    if (showSpanSheet) {
        val spans = listOf(6, 12, 24)
        val sel = spans.indexOf(state.epgHours).coerceAtLeast(0)
        ActionBottomSheet(
            title = tr("EPG 时间跨度"),
            items = listOf("6h", "12h", "24h"),
            selectedIndex = sel,
            onSelect = { state.updateEpgHours(spans[it]) },
            onDismiss = { showSpanSheet = false }
        )
    }

    menuEvent?.let { e ->
        val live = TvhApi.isLive(e)
        val ended = e.stop > 0 && e.stop <= System.currentTimeMillis() / 1000L
        val items = listOf(
            tr("播放该频道"),
            if (ended) tr("节目已结束") else if (live) tr("从当前开始录制") else tr("录制此节目"),
            tr("自动录制同系列"),
            tr("查看详情")
        )
        val chPrefix = if (e.channelNumber.isEmpty()) "" else "${e.channelNumber} "
        ActionBottomSheet(
            title = "$chPrefix${e.channelName}\n${e.title}",
            items = items,
            onSelect = { idx ->
                when (idx) {
                    0 -> state.playUuid(e.channelUuid, e.channelName)
                    1 -> if (ended) state.toast(tr("节目已结束，无法录制")) else state.recordEvent(e)
                    2 -> seriesEvent = e
                    else -> detailEvent = e
                }
            },
            onDismiss = { menuEvent = null }
        )
    }

    detailEvent?.let { e ->
        val live = TvhApi.isLive(e)
        val ended = e.stop > 0 && e.stop <= System.currentTimeMillis() / 1000L
        val msg = buildString {
            append("${Formatters.mdhm(e.start)} - ${Formatters.mdhm(e.stop)}\n")
            if (e.channelNumber.isNotEmpty()) append("${e.channelNumber} ")
            append(e.channelName)
            if (e.dvrState.isNotEmpty()) append("  ·  DVR: ${e.dvrState}")
            append("\n\n${e.title}")
            if (e.subtitle.isNotEmpty()) append("\n${e.subtitle}")
            if (e.description.isNotEmpty()) append("\n\n${e.description}")
        }
        DetailDialog(
            title = tr("节目详情"),
            message = msg,
            positiveText = if (!ended) (if (live) tr("从当前开始录制") else tr("录制此节目")) else null,
            onPositive = {
                detailEvent = null
                state.recordEvent(e)
            },
            neutralText = tr("播放该频道"),
            onNeutral = {
                detailEvent = null
                state.playUuid(e.channelUuid, e.channelName)
            },
            onDismiss = { detailEvent = null }
        )
    }

    seriesEvent?.let { e ->
        ConfirmDialog(
            title = tr("自动录制同系列"),
            message = "${tr("将为频道「")}${e.channelName}${tr("」中标题包含「")}${e.title}${tr("」的节目创建自动录制规则。")}",
            confirmText = tr("创建"),
            onConfirm = { state.createSeriesAutorec(e.title, e.channelUuid) },
            onDismiss = { seriesEvent = null }
        )
    }
}

@Composable
private fun NavPill(label: String, accent: Boolean, onClick: () -> Unit) {
    val c = LocalTvhColors.current
    val shape = RoundedCornerShape(50)
    Text(
        text = label,
        color = if (accent) c.accent else c.text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(shape)
            .background(if (accent) c.accentSoft else c.surfaceAlt)
            .border(if (accent) 1.dp else 0.6.dp, if (accent) c.accent else c.line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    )
}

@Composable
private fun EpgListCard(event: EpgEvent, showDate: Boolean, onClick: () -> Unit) {
    val c = LocalTvhColors.current
    val now = System.currentTimeMillis() / 1000L
    val live = event.start <= now && event.stop > now

    CardContainer(modifier = Modifier.padding(bottom = 7.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val timeStr = if (showDate) {
                "${Formatters.mdhm(event.start)} - ${Formatters.hm(event.stop)}"
            } else {
                "${Formatters.hm(event.start)} - ${Formatters.hm(event.stop)}"
            }
            val chLabel = (if (event.channelNumber.isEmpty()) "" else "${event.channelNumber} ") + event.channelName
            Text(
                text = "$timeStr  ·  $chLabel",
                color = if (live) c.accent else c.dim,
                fontSize = 10.sp,
                fontWeight = if (live) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (live) StatusBadge(tr("正在播"), c.accent, c.accentSoft)
            if (event.dvrState.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                StatusBadge(event.dvrState, c.warn, c.warnSoft)
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(event.title, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (event.subtitle.isNotEmpty()) {
            Text(Formatters.shorten(event.subtitle, 80), color = c.dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (live && event.stop > event.start) {
            Spacer(Modifier.height(5.dp))
            val pct = ((now - event.start) * 100.0 / (event.stop - event.start)).roundToInt()
            MeterBar(percent = pct, fillColor = c.accent)
        }
    }
}
