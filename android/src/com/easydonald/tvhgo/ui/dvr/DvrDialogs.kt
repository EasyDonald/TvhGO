package com.easydonald.tvhgo.ui.dvr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easydonald.tvhgo.Channel
import com.easydonald.tvhgo.DvrEntry
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.ui.components.ActionBottomSheet
import com.easydonald.tvhgo.ui.components.FilterChipPill
import com.easydonald.tvhgo.ui.components.Formatters
import com.easydonald.tvhgo.ui.components.TvhCenterDialog
import com.easydonald.tvhgo.ui.components.TvhDateTimePickerDialog
import com.easydonald.tvhgo.ui.components.TvhFormField
import com.easydonald.tvhgo.ui.components.TvhPickerButton
import com.easydonald.tvhgo.ui.components.TvhSearchBar
import com.easydonald.tvhgo.ui.components.TvhTimePickerDialog
import com.easydonald.tvhgo.ui.state.TvhAppState
import com.easydonald.tvhgo.ui.theme.LiquidGlassToggle
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import java.util.Locale

private val PRI_VALUES = listOf(6, 0, 1, 2, 3, 4)

private fun channelDisplayLabel(ch: Channel): String =
    (if (ch.number > 0) "${ch.number} " else "") + ch.name.orEmpty()

/** 带搜索与分组 Tag 筛选的录制频道选择面板 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DvrChannelPickerSheet(
    state: TvhAppState,
    selectedUuid: String?,
    allowAnyChannel: Boolean = false,
    onSelect: (Channel?) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalTvhColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val maxListHeight = (LocalConfiguration.current.screenHeightDp * 0.52f).dp

    var query by remember { mutableStateOf("") }
    var tagFilter by remember { mutableStateOf<String?>(null) }

    val tags = remember(state.tagNames) {
        state.tagNames.entries.sortedBy { it.value.lowercase() }
    }
    val filtered = remember(state.allChannels, query, tagFilter, state.favoritesVersion) {
        val q = query.trim().lowercase()
        state.allChannels.filter { ch ->
            val matchQuery = q.isEmpty() ||
                ch.name.orEmpty().lowercase().contains(q) ||
                ch.number.toString().contains(q)
            val matchTag = when (tagFilter) {
                null -> true
                TvhAppState.TAG_FAV -> state.isFavorite(ch)
                else -> ch.tags.contains(tagFilter)
            }
            matchQuery && matchTag
        }
    }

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
                .padding(bottom = 22.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("选择频道"),
                    color = c.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${filtered.size}/${state.allChannels.size}",
                    color = c.dim,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(Modifier.height(6.dp))
            TvhSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = tr("搜索频道（名称或频道号）"),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChipPill(
                    label = tr("全部"),
                    selected = tagFilter == null,
                    onClick = { tagFilter = null }
                )
                FilterChipPill(
                    label = "★ ${tr("置顶")}",
                    selected = tagFilter == TvhAppState.TAG_FAV,
                    onClick = { tagFilter = TvhAppState.TAG_FAV }
                )
                tags.forEach { (uuid, name) ->
                    FilterChipPill(
                        label = name,
                        selected = tagFilter == uuid,
                        onClick = { tagFilter = uuid }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxListHeight),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (allowAnyChannel && query.isBlank() && tagFilter == null) {
                    item(key = "__any__") {
                        val sel = selectedUuid.isNullOrEmpty()
                        ChannelPickRow(
                            number = "",
                            name = tr("任意频道"),
                            selected = sel,
                            onClick = {
                                onSelect(null)
                                onDismiss()
                            }
                        )
                    }
                }
                if (filtered.isEmpty()) {
                    item(key = "__empty__") {
                        Text(
                            text = tr("暂无匹配的频道"),
                            color = c.dim,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(vertical = 24.dp, horizontal = 8.dp)
                        )
                    }
                } else {
                    items(filtered, key = { it.uuid }) { ch ->
                        val sel = ch.uuid == selectedUuid
                        ChannelPickRow(
                            number = if (ch.number > 0) ch.number.toString() else "",
                            name = (if (state.isFavorite(ch)) "★ " else "") + ch.name.orEmpty(),
                            selected = sel,
                            onClick = {
                                onSelect(ch)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelPickRow(
    number: String,
    name: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = LocalTvhColors.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) c.accentSoft else c.surfaceAlt)
            .border(
                width = if (selected) 1.dp else 0.6.dp,
                color = if (selected) c.accent else c.line,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (number.isNotEmpty()) {
            Text(
                text = number,
                color = if (selected) c.accent else c.dim,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(end = 10.dp)
            )
        }
        Text(
            text = name,
            color = if (selected) c.accent else c.text,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Text(
                text = "✓",
                color = c.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun CreateRecordingDialog(state: TvhAppState, onDismiss: () -> Unit) {
    val channels = state.allChannels
    val configs = state.dvrConfigs

    var selectedChannel by remember(channels) { mutableStateOf(channels.firstOrNull()) }
    var cfgIdx by remember { mutableIntStateOf(0) }
    var priIdx by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("") }
    var preExtra by remember { mutableStateOf("0") }
    var postExtra by remember { mutableStateOf("0") }

    val initStart = remember { ((System.currentTimeMillis() / 300000L) + 1) * 300000L }
    var startMs by remember { mutableLongStateOf(initStart) }
    var stopMs by remember { mutableLongStateOf(initStart + 3600_000L) }

    var showChPicker by remember { mutableStateOf(false) }
    var showPriPicker by remember { mutableStateOf(false) }
    var showCfgPicker by remember { mutableStateOf(false) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showStopPicker by remember { mutableStateOf(false) }

    val priLabels = remember { PRI_VALUES.map { Formatters.priorityName(it) } }
    val cfgLabels = remember(configs) { configs.map { it[1] } }

    TvhCenterDialog(
        title = tr("新建录制"),
        onDismiss = onDismiss,
        positiveText = tr("创建"),
        onPositive = {
            if (stopMs <= startMs) {
                state.toast(tr("结束时间必须晚于开始时间"))
                return@TvhCenterDialog
            }
            val ch = selectedChannel
            if (ch == null) {
                state.toast(tr("暂无可用频道"))
                return@TvhCenterDialog
            }
            val cfgUuid = if (configs.isNotEmpty()) configs[cfgIdx.coerceIn(0, configs.lastIndex)][0] else ""
            onDismiss()
            state.createRecording(
                start = startMs / 1000L,
                stop = stopMs / 1000L,
                ch = ch,
                title = title.trim(),
                pri = PRI_VALUES[priIdx],
                preMin = preExtra.trim().toIntOrNull() ?: 0,
                postMin = postExtra.trim().toIntOrNull() ?: 0,
                cfgUuid = cfgUuid
            )
        },
        negativeText = tr("取消")
    ) {
        TvhPickerButton(
            label = tr("频道"),
            text = selectedChannel?.let(::channelDisplayLabel) ?: tr("暂无可用频道"),
            onClick = { showChPicker = true },
            modifier = Modifier.fillMaxWidth()
        )

        TvhFormField(label = tr("标题"), value = title, onValueChange = { title = it }, placeholder = tr("录制标题（可留空）"))

        TvhPickerButton(
            label = tr("开始时间"),
            text = Formatters.ymdhmMs(startMs),
            onClick = { showStartPicker = true },
            modifier = Modifier.fillMaxWidth()
        )

        TvhPickerButton(
            label = tr("结束时间"),
            text = Formatters.ymdhmMs(stopMs),
            onClick = { showStopPicker = true },
            modifier = Modifier.fillMaxWidth()
        )

        TvhPickerButton(
            label = tr("优先级"),
            text = priLabels[priIdx],
            onClick = { showPriPicker = true },
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                TvhFormField(label = tr("提前开始（分钟）"), value = preExtra, onValueChange = { preExtra = it }, keyboardType = KeyboardType.Number)
            }
            Column(modifier = Modifier.weight(1f)) {
                TvhFormField(label = tr("延后结束（分钟）"), value = postExtra, onValueChange = { postExtra = it }, keyboardType = KeyboardType.Number, imeAction = ImeAction.Done)
            }
        }

        if (cfgLabels.isNotEmpty()) {
            TvhPickerButton(
                label = tr("录制配置"),
                text = cfgLabels.getOrElse(cfgIdx) { "" },
                onClick = { showCfgPicker = true },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showChPicker) {
        DvrChannelPickerSheet(
            state = state,
            selectedUuid = selectedChannel?.uuid,
            onSelect = { if (it != null) selectedChannel = it },
            onDismiss = { showChPicker = false }
        )
    }
    if (showPriPicker) {
        ActionBottomSheet(tr("优先级"), items = priLabels, selectedIndex = priIdx, onSelect = { priIdx = it }, onDismiss = { showPriPicker = false })
    }
    if (showCfgPicker) {
        ActionBottomSheet(tr("录制配置"), items = cfgLabels, selectedIndex = cfgIdx, onSelect = { cfgIdx = it }, onDismiss = { showCfgPicker = false })
    }
    if (showStartPicker) {
        TvhDateTimePickerDialog(
            title = tr("开始时间"),
            initialMs = startMs,
            onConfirm = { ms ->
                startMs = ms
                if (stopMs <= ms) stopMs = ms + 3600_000L
                showStartPicker = false
            },
            onDismiss = { showStartPicker = false }
        )
    }
    if (showStopPicker) {
        TvhDateTimePickerDialog(
            title = tr("结束时间"),
            initialMs = stopMs,
            onConfirm = { ms ->
                if (ms <= startMs) state.toast(tr("结束时间必须晚于开始时间"))
                else {
                    stopMs = ms
                    showStopPicker = false
                }
            },
            onDismiss = { showStopPicker = false }
        )
    }
}

@Composable
fun EditRecordingDialog(state: TvhAppState, entry: DvrEntry, onDismiss: () -> Unit) {
    val c = LocalTvhColors.current

    var title by remember(entry.uuid) { mutableStateOf(entry.title) }
    var startMs by remember(entry.uuid) { mutableLongStateOf(entry.start * 1000L) }
    var stopMs by remember(entry.uuid) { mutableLongStateOf(entry.stop * 1000L) }
    var preExtra by remember(entry.uuid) { mutableStateOf((entry.startExtra / 60).toString()) }
    var postExtra by remember(entry.uuid) { mutableStateOf((entry.stopExtra / 60).toString()) }
    var enabled by remember(entry.uuid) { mutableStateOf(entry.enabled) }
    var showStartPicker by remember(entry.uuid) { mutableStateOf(false) }
    var showStopPicker by remember(entry.uuid) { mutableStateOf(false) }

    TvhCenterDialog(
        title = tr("编辑录制"),
        onDismiss = onDismiss,
        positiveText = tr("保存"),
        onPositive = {
            if (stopMs <= startMs) {
                state.toast(tr("结束时间必须晚于开始时间"))
                return@TvhCenterDialog
            }
            onDismiss()
            state.updateDvrEntry(
                uuid = entry.uuid,
                title = title.trim(),
                start = startMs / 1000L,
                stop = stopMs / 1000L,
                preSec = (preExtra.trim().toIntOrNull() ?: 0) * 60,
                postSec = (postExtra.trim().toIntOrNull() ?: 0) * 60,
                enabled = enabled
            )
        },
        negativeText = tr("取消")
    ) {
        TvhFormField(label = tr("标题"), value = title, onValueChange = { title = it })
        val creator = entry.creator.trim().ifEmpty { entry.owner.trim() }
        if (creator.isNotEmpty()) {
            Text("${tr("创建者")}：$creator", color = c.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }

        TvhPickerButton(
            label = tr("开始时间"),
            text = Formatters.ymdhmMs(startMs),
            onClick = { showStartPicker = true },
            modifier = Modifier.fillMaxWidth()
        )

        TvhPickerButton(
            label = tr("结束时间"),
            text = Formatters.ymdhmMs(stopMs),
            onClick = { showStopPicker = true },
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                TvhFormField(label = tr("提前开始（分钟）"), value = preExtra, onValueChange = { preExtra = it }, keyboardType = KeyboardType.Number)
            }
            Column(modifier = Modifier.weight(1f)) {
                TvhFormField(label = tr("延后结束（分钟）"), value = postExtra, onValueChange = { postExtra = it }, keyboardType = KeyboardType.Number, imeAction = ImeAction.Done)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(tr("启用该任务"), color = c.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            LiquidGlassToggle(checked = enabled, onCheckedChange = { enabled = it })
        }
    }

    if (showStartPicker) {
        TvhDateTimePickerDialog(
            title = tr("开始时间"),
            initialMs = startMs,
            onConfirm = { ms ->
                startMs = ms
                if (stopMs <= ms) stopMs = ms + 1800_000L
                showStartPicker = false
            },
            onDismiss = { showStartPicker = false }
        )
    }
    if (showStopPicker) {
        TvhDateTimePickerDialog(
            title = tr("结束时间"),
            initialMs = stopMs,
            onConfirm = { ms ->
                if (ms <= startMs) state.toast(tr("结束时间必须晚于开始时间"))
                else {
                    stopMs = ms
                    showStopPicker = false
                }
            },
            onDismiss = { showStopPicker = false }
        )
    }
}

@Composable
fun CreateAutorecDialog(state: TvhAppState, onDismiss: () -> Unit) {
    val priLabels = remember { PRI_VALUES.map { Formatters.priorityName(it) } }

    var title by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }
    var selectedChannel by remember { mutableStateOf<Channel?>(null) }
    var priIdx by remember { mutableIntStateOf(0) }
    var showChPicker by remember { mutableStateOf(false) }
    var showPriPicker by remember { mutableStateOf(false) }

    TvhCenterDialog(
        title = tr("新建自动录制规则"),
        onDismiss = onDismiss,
        positiveText = tr("创建"),
        onPositive = {
            val t = title.trim()
            if (t.isEmpty()) {
                state.toast(tr("节目标题不能为空"))
                return@TvhCenterDialog
            }
            val chUuid = selectedChannel?.uuid.orEmpty()
            val cfgUuid = state.dvrConfigs.firstOrNull()?.get(0).orEmpty()
            onDismiss()
            state.createAutorec(name.trim().ifEmpty { t }, t, chUuid, cfgUuid, PRI_VALUES[priIdx], comment.trim())
        },
        negativeText = tr("取消")
    ) {
        TvhFormField(label = tr("标题"), value = title, onValueChange = { title = it }, placeholder = tr("匹配节目标题（必填）"))
        TvhFormField(label = tr("名称"), value = name, onValueChange = { name = it }, placeholder = tr("规则名称（可留空）"))

        TvhPickerButton(
            label = tr("频道"),
            text = selectedChannel?.let(::channelDisplayLabel) ?: tr("任意频道"),
            onClick = { showChPicker = true },
            modifier = Modifier.fillMaxWidth()
        )

        TvhPickerButton(
            label = tr("优先级"),
            text = priLabels[priIdx],
            onClick = { showPriPicker = true },
            modifier = Modifier.fillMaxWidth()
        )

        TvhFormField(label = tr("备注"), value = comment, onValueChange = { comment = it }, placeholder = tr("备注（可留空）"), imeAction = ImeAction.Done)
    }

    if (showChPicker) {
        DvrChannelPickerSheet(
            state = state,
            selectedUuid = selectedChannel?.uuid,
            allowAnyChannel = true,
            onSelect = { selectedChannel = it },
            onDismiss = { showChPicker = false }
        )
    }
    if (showPriPicker) {
        ActionBottomSheet(tr("优先级"), items = priLabels, selectedIndex = priIdx, onSelect = { priIdx = it }, onDismiss = { showPriPicker = false })
    }
}

@Composable
fun CreateTimerecDialog(state: TvhAppState, onDismiss: () -> Unit) {
    val c = LocalTvhColors.current
    val channels = state.allChannels
    val dayNames = listOf(tr("周一"), tr("周二"), tr("周三"), tr("周四"), tr("周五"), tr("周六"), tr("周日"))

    var selectedChannel by remember(channels) { mutableStateOf(channels.firstOrNull()) }
    var title by remember { mutableStateOf("") }
    var startH by remember { mutableIntStateOf(20) }
    var startM by remember { mutableIntStateOf(0) }
    var stopH by remember { mutableIntStateOf(21) }
    var stopM by remember { mutableIntStateOf(0) }
    val checked = remember { mutableStateListOf(true, true, true, true, true, true, true) }
    var showChPicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showStopTimePicker by remember { mutableStateOf(false) }

    TvhCenterDialog(
        title = tr("新建定时录制规则"),
        onDismiss = onDismiss,
        positiveText = tr("创建"),
        onPositive = {
            val days = (0 until 7).filter { checked[it] }.map { it + 1 }
            if (days.isEmpty()) {
                state.toast(tr("请至少选择一天"))
                return@TvhCenterDialog
            }
            val ch = selectedChannel
            if (ch == null) {
                state.toast(tr("暂无可用频道"))
                return@TvhCenterDialog
            }
            if (startH == stopH && startM == stopM) {
                state.toast(tr("结束时间不能与开始时间相同"))
                return@TvhCenterDialog
            }
            val st = String.format(Locale.US, "%02d:%02d", startH, startM)
            val en = String.format(Locale.US, "%02d:%02d", stopH, stopM)
            val cfgUuid = state.dvrConfigs.firstOrNull()?.get(0).orEmpty()
            val t = title.trim()
            onDismiss()
            state.createTimerec(t.ifEmpty { ch.name }, t, ch.uuid, st, en, days.toIntArray(), cfgUuid)
        },
        negativeText = tr("取消")
    ) {
        TvhPickerButton(
            label = tr("频道"),
            text = selectedChannel?.let(::channelDisplayLabel) ?: tr("暂无可用频道"),
            onClick = { showChPicker = true },
            modifier = Modifier.fillMaxWidth()
        )

        TvhFormField(label = tr("标题"), value = title, onValueChange = { title = it }, placeholder = tr("录制标题（可留空）"))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                TvhPickerButton(
                    label = tr("开始时间"),
                    text = String.format(Locale.US, "%02d:%02d", startH, startM),
                    onClick = { showStartTimePicker = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                TvhPickerButton(
                    label = tr("结束时间"),
                    text = String.format(Locale.US, "%02d:%02d", stopH, stopM),
                    onClick = { showStopTimePicker = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Text(
            text = tr("星期"),
            color = c.dim,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            dayNames.forEachIndexed { idx, label ->
                val sel = checked[idx]
                FilterChipPill(
                    label = label,
                    selected = sel,
                    onClick = { checked[idx] = !sel }
                )
            }
        }
        Spacer(Modifier.height(4.dp))
    }

    if (showChPicker) {
        DvrChannelPickerSheet(
            state = state,
            selectedUuid = selectedChannel?.uuid,
            onSelect = { if (it != null) selectedChannel = it },
            onDismiss = { showChPicker = false }
        )
    }
    if (showStartTimePicker) {
        TvhTimePickerDialog(
            title = tr("开始时间"),
            initialHour = startH,
            initialMinute = startM,
            onConfirm = { h, m ->
                startH = h
                startM = m
                showStartTimePicker = false
            },
            onDismiss = { showStartTimePicker = false }
        )
    }
    if (showStopTimePicker) {
        TvhTimePickerDialog(
            title = tr("结束时间"),
            initialHour = stopH,
            initialMinute = stopM,
            onConfirm = { h, m ->
                stopH = h
                stopM = m
                showStopTimePicker = false
            },
            onDismiss = { showStopTimePicker = false }
        )
    }
}
