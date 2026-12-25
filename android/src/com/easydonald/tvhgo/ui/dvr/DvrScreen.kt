package com.easydonald.tvhgo.ui.dvr

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easydonald.tvhgo.AutoRec
import com.easydonald.tvhgo.DvrEntry
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.ui.components.ActionBottomSheet
import com.easydonald.tvhgo.ui.components.CardContainer
import com.easydonald.tvhgo.ui.components.ConfirmDialog
import com.easydonald.tvhgo.ui.components.DetailDialog
import com.easydonald.tvhgo.ui.components.EmptyStateBox
import com.easydonald.tvhgo.ui.components.FilterChipPill
import com.easydonald.tvhgo.ui.components.Formatters
import com.easydonald.tvhgo.ui.components.StatusBadge
import com.easydonald.tvhgo.ui.components.TvhSearchBar
import com.easydonald.tvhgo.ui.state.TvhAppState
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

@Composable
fun DvrScreen(state: TvhAppState) {
    val c = LocalTvhColors.current
    val focusManager = LocalFocusManager.current
    val rulesListState = rememberLazyListState()
    val entriesListState = rememberLazyListState()

    LaunchedEffect(rulesListState.isScrollInProgress, entriesListState.isScrollInProgress) {
        if (rulesListState.isScrollInProgress || entriesListState.isScrollInProgress) {
            focusManager.clearFocus()
        }
    }

    var createMode by remember { mutableStateOf<Int?>(null) } // 0=recording 1=autorec 2=timerec
    var entryMenu by remember { mutableStateOf<DvrEntry?>(null) }
    var entryDetail by remember { mutableStateOf<DvrEntry?>(null) }
    var entryEdit by remember { mutableStateOf<DvrEntry?>(null) }
    var entryConfirm by remember { mutableStateOf<Pair<Int, DvrEntry>?>(null) } // (kind, entry)

    var ruleMenu by remember { mutableStateOf<AutoRec?>(null) }
    var ruleDetail by remember { mutableStateOf<AutoRec?>(null) }
    var ruleConfirmDelete by remember { mutableStateOf<AutoRec?>(null) }

    val tabNames = listOf(tr("待录制"), tr("已完成"), tr("失败"), tr("已移除"), tr("自动录制"), tr("定时录制"))

    val filteredEntries = remember(state.dvrEntries, state.dvrQuery) {
        val q = state.dvrQuery.trim().lowercase()
        if (q.isEmpty()) state.dvrEntries
        else state.dvrEntries.filter { d ->
            "${d.title} ${d.channelName} ${d.status} ${d.schedStatus}".lowercase().contains(q)
        }
    }

    val filteredRules = remember(state.autoRecs, state.dvrQuery) {
        val q = state.dvrQuery.trim().lowercase()
        if (q.isEmpty()) state.autoRecs
        else state.autoRecs.filter { a ->
            "${a.name} ${a.title} ${a.channelName} ${a.daysOfWeek}".lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
    ) {
        // 横向胶囊筛选芯片（选中带强调色描边）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabNames.forEachIndexed { idx, label ->
                FilterChipPill(
                    label = label,
                    selected = idx == state.dvrTab,
                    onClick = {
                        focusManager.clearFocus()
                        state.selectDvrTab(idx)
                    }
                )
            }
        }

        TvhSearchBar(
            value = state.dvrQuery,
            onValueChange = { state.dvrQuery = it },
            placeholder = tr("搜索录制（标题 / 频道）"),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp)
        )

        val q = state.dvrQuery.trim()
        val summary = if (q.isNotEmpty()) {
            val n = if (state.dvrTab >= 4) filteredRules.size else filteredEntries.size
            val tot = if (state.dvrTab >= 4) state.autoRecs.size else state.dvrEntries.size
            "${state.dvrStatusBase}  ·  ${tr("搜索")} $n/$tot"
        } else state.dvrStatusBase
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            AnimatedContent(
                targetState = summary,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "dvr_summary"
            ) { text ->
                Text(
                    text = text,
                    color = c.dim,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider(thickness = 0.6.dp, color = c.line)

        if (state.dvrTab >= 4) {
            if (filteredRules.isEmpty() && !state.loading) {
                val msg = if (q.isNotEmpty()) tr("暂无匹配的录制规则") else tr("暂无录制规则")
                EmptyStateBox(msg, modifier = Modifier.weight(1f))
            } else {
                LazyColumn(
                    state = rulesListState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 128.dp)
                ) {
                    items(filteredRules, key = { it.uuid }) { a ->
                        AutoRecRow(a = a, onClick = {
                            focusManager.clearFocus()
                            ruleMenu = a
                        })
                    }
                }
            }
        } else {
            if (filteredEntries.isEmpty() && !state.loading) {
                val msg = if (q.isNotEmpty()) tr("暂无匹配的录制记录") else tr("暂无录制记录")
                EmptyStateBox(msg, modifier = Modifier.weight(1f))
            } else {
                LazyColumn(
                    state = entriesListState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 128.dp)
                ) {
                    items(filteredEntries, key = { it.uuid }) { d ->
                        val rec = !d.finished && state.isRecording(d)
                        DvrEntryRow(d = d, isLiveRec = rec, onClick = {
                            focusManager.clearFocus()
                            entryMenu = d
                        })
                    }
                }
            }
        }
    }

    if (state.showDvrCreateMenu) {
        ActionBottomSheet(
            title = tr("新建"),
            items = listOf(tr("新建录制"), tr("新建自动录制规则"), tr("新建定时录制规则")),
            onSelect = { createMode = it },
            onDismiss = { state.showDvrCreateMenu = false }
        )
    }

    when (createMode) {
        0 -> CreateRecordingDialog(state = state, onDismiss = { createMode = null })
        1 -> CreateAutorecDialog(state = state, onDismiss = { createMode = null })
        2 -> CreateTimerecDialog(state = state, onDismiss = { createMode = null })
    }

    entryMenu?.let { d ->
        val tab = state.dvrTab
        val isLiveRec = !d.finished && state.isRecording(d)
        val items = when {
            isLiveRec -> listOf(
                tr("实时详情"),
                tr("播放已录部分"),
                tr("编辑"),
                tr("停止录制"),
                tr("取消录制"),
                tr("删除条目")
            )
            tab == 1 -> listOf(tr("播放"), tr("查看详情"), tr("下载到手机"), tr("删除录制"))
            tab == 2 -> listOf(tr("播放"), tr("查看详情"), tr("重新录制"), tr("下载到手机"), tr("删除录制"))
            tab == 3 -> listOf(tr("查看详情"), tr("重新录制"), tr("删除录制"))
            else -> listOf(tr("查看详情"), tr("编辑"), tr("取消录制"), tr("停止录制"), tr("删除条目"))
        }
        val dangerLabels = setOf(tr("停止录制"), tr("取消录制"), tr("删除录制"), tr("删除条目"))
        val dangerIndices = items.mapIndexedNotNull { idx, label -> if (label in dangerLabels) idx else null }.toSet()
        val head = buildString {
            append(d.title)
            if (isLiveRec) append("  ·  ${tr("录制中")}")
            if (d.errors > 0) append("  ·  ${tr("错误")} ${d.errors}")
        }
        ActionBottomSheet(
            title = head,
            items = items,
            destructiveIndices = dangerIndices,
            onSelect = { idx ->
                when (items[idx]) {
                    tr("播放"), tr("播放已录部分") -> {
                        if (isLiveRec && d.filesize <= 0L) {
                            state.toast(tr("当前还没有可播放的内容"))
                        } else {
                            state.playRecording(d)
                        }
                    }
                    tr("查看详情"), tr("实时详情") -> entryDetail = d
                    tr("下载到手机") -> state.downloadRecording(d)
                    tr("重新录制") -> state.rerecord(d.uuid)
                    tr("编辑") -> entryEdit = d
                    tr("取消录制") -> entryConfirm = 1 to d
                    tr("停止录制") -> entryConfirm = 2 to d
                    else -> entryConfirm = 3 to d
                }
            },
            onDismiss = { entryMenu = null }
        )
    }

    entryDetail?.let { d ->
        RecordingDetailDialog(
            state = state,
            entry = d,
            onConfirmStopOrDelete = { kind ->
                entryDetail = null
                entryConfirm = kind to d
            },
            onDismiss = { entryDetail = null }
        )
    }

    entryEdit?.let { d ->
        EditRecordingDialog(
            state = state,
            entry = d,
            onDismiss = { entryEdit = null }
        )
    }

    entryConfirm?.let { (kind, d) ->
        val title = when (kind) {
            1 -> tr("取消录制")
            2 -> tr("停止录制")
            else -> tr("删除录制")
        }
        ConfirmDialog(
            title = title,
            message = "$title「${d.title}」？",
            confirmText = title,
            destructive = true,
            onConfirm = { state.dvrAction(kind, d.uuid) },
            onDismiss = { entryConfirm = null }
        )
    }

    ruleMenu?.let { a ->
        val sub = buildString {
            append("${tr("名称")}：${a.name.ifEmpty { a.title }}")
            if (a.channelName.isNotEmpty()) append("  ·  ${a.channelName}")
            append("  ·  ${if (a.enabled) tr("启用") else tr("停用")}")
        }
        ActionBottomSheet(
            title = if (a.timerec) tr("定时录制") else tr("自动录制"),
            subtitle = sub,
            items = listOf(if (a.enabled) tr("停用规则") else tr("启用规则"), tr("详情"), tr("删除规则")),
            destructiveIndices = setOf(2),
            onSelect = { idx ->
                when (idx) {
                    0 -> state.toggleRuleEnabled(a)
                    1 -> ruleDetail = a
                    else -> ruleConfirmDelete = a
                }
            },
            onDismiss = { ruleMenu = null }
        )
    }

    ruleDetail?.let { a ->
        val creator = a.creator.trim().ifEmpty { a.owner.trim() }
        val msg = buildString {
            append("${tr("类型")}：${if (a.timerec) tr("定时录制") else tr("自动录制")}\n")
            append("${tr("名称")}：${a.name.ifEmpty { "—" }}\n")
            if (a.title.isNotEmpty()) append("${tr("标题")}：${a.title}\n")
            if (a.channelName.isNotEmpty()) append("${tr("频道")}：${a.channelName}\n")
            if (a.daysOfWeek.isNotEmpty()) append("${tr("星期")}：${a.daysOfWeek}\n")
            if (a.start > 0) append("${tr("开始时间")}：${Formatters.mdhm(a.start)}\n")
            if (a.stop > 0) append("${tr("结束时间")}：${Formatters.mdhm(a.stop)}\n")
            if (a.directory.isNotEmpty()) append("${tr("目录")}：${a.directory}\n")
            if (a.pri > 0) append("${tr("优先级")}：${Formatters.priorityName(a.pri)}\n")
            if (a.comment.isNotEmpty()) append("${tr("备注")}：${a.comment}\n")
            if (creator.isNotEmpty()) append("${tr("创建者")}：$creator\n")
            append("${tr("状态")}：${if (a.enabled) tr("启用") else tr("停用")}\n\n")
            append("${tr("规则 ID")}：${a.uuid}")
        }
        DetailDialog(
            title = if (a.timerec) tr("定时录制") else tr("自动录制"),
            message = msg,
            positiveText = if (a.enabled) tr("停用规则") else tr("启用规则"),
            onPositive = {
                ruleDetail = null
                state.toggleRuleEnabled(a)
            },
            neutralText = tr("删除规则"),
            destructiveNeutral = true,
            onNeutral = {
                ruleDetail = null
                ruleConfirmDelete = a
            },
            onDismiss = { ruleDetail = null }
        )
    }

    ruleConfirmDelete?.let { a ->
        ConfirmDialog(
            title = tr("删除规则"),
            message = "${tr("确定删除规则「")}${a.name.ifEmpty { a.title }}」？",
            confirmText = tr("删除"),
            destructive = true,
            onConfirm = { state.deleteRule(a) },
            onDismiss = { ruleConfirmDelete = null }
        )
    }
}

@Composable
private fun RecordingDetailDialog(
    state: TvhAppState,
    entry: DvrEntry,
    onConfirmStopOrDelete: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var tick by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }
    var current by remember(entry.uuid) { mutableStateOf(entry) }
    val live = !current.finished && state.isRecording(current)

    LaunchedEffect(entry.uuid, live) {
        if (!live) return@LaunchedEffect
        while (isActive) {
            delay(3000L)
            val fresh = withContext(Dispatchers.IO) { runCatching { state.api.dvrEntry(entry.uuid) }.getOrNull() }
            if (fresh != null) current = fresh
            tick = System.currentTimeMillis() / 1000L
        }
    }

    val now = tick
    val recStart = if (current.startReal > 0) current.startReal else current.start
    val elapsed = if (current.finished || !state.isRecording(current)) {
        ((if (current.stopReal > 0) current.stopReal else current.stop) - recStart).coerceAtLeast(0)
    } else {
        (now - recStart).coerceAtLeast(0)
    }
    val st = current.schedStatus.ifEmpty { current.status }
    val creator = current.creator.trim().ifEmpty { current.owner.trim() }
    val msg = buildString {
        append("${tr("标题")}：${current.title}\n")
        append("${tr("频道")}：${current.channelName}\n")
        if (st.isNotEmpty()) append("${tr("状态")}：$st\n")
        append("${tr("时间")}：${Formatters.mdhm(current.start)} - ${Formatters.mdhm(current.stop)}\n")
        append("${tr("已录时长")}：${Formatters.dur(elapsed)}")
        if (!current.finished && state.isRecording(current)) {
            append("（${tr("剩余")} ${Formatters.dur((current.stop - now).coerceAtLeast(0))}）")
        }
        append("\n")
        append("${tr("文件大小")}：${if (current.filesize > 0) Formatters.fmtSize(current.filesize) else "—"}\n")
        append("${tr("错误")}：${current.errors}   ${tr("数据错误")}：${current.dataErrors}\n")
        if (current.filename.isNotEmpty()) append("${tr("文件")}：${current.filename}\n")
        if (current.pri > 0) append("${tr("优先级")}：${Formatters.priorityName(current.pri)}\n")
        if (current.startExtra > 0 || current.stopExtra > 0) {
            append("${tr("前后延长")}：${current.startExtra / 60} / ${current.stopExtra / 60}${tr(" 分钟")}\n")
        }
        if (creator.isNotEmpty()) append("${tr("创建者")}：$creator\n")
        append("${tr("更新时间")}：${Formatters.hm(now)}")
    }

    DetailDialog(
        title = tr("录制详情"),
        message = msg,
        positiveText = if (live) tr("播放已录部分") else tr("播放"),
        onPositive = {
            if (current.filesize <= 0) {
                state.toast(if (live) tr("当前还没有可播放的内容") else tr("该录制没有可用文件"))
            } else {
                onDismiss()
                state.playRecording(current)
            }
        },
        neutralText = if (live) tr("停止录制") else tr("删除"),
        destructiveNeutral = true,
        onNeutral = { onConfirmStopOrDelete(if (live) 2 else 3) },
        onDismiss = onDismiss
    )
}

@Composable
private fun DvrEntryRow(d: DvrEntry, isLiveRec: Boolean, onClick: () -> Unit) {
    val c = LocalTvhColors.current
    CardContainer(modifier = Modifier.padding(bottom = 7.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${Formatters.mdhm(d.start)} - ${Formatters.hm(d.stop)}",
                color = c.dim,
                fontSize = 10.sp,
                modifier = Modifier.weight(1f)
            )
            if (isLiveRec) StatusBadge(tr("录制中"), c.warn, c.warnSoft)
        }
        Spacer(Modifier.height(3.dp))
        Text(d.title, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        val creator = d.creator.trim().ifEmpty { d.owner.trim() }
        val meta = buildString {
            append(d.channelName)
            if (d.finished) {
                if (d.filesize > 0) append("  ·  ${Formatters.fmtSize(d.filesize)}")
                if (d.errors > 0) append("  ·  ${tr("错误")} ${d.errors}")
            } else {
                val st = d.schedStatus.ifEmpty { d.status }
                if (st.isNotEmpty()) append("  ·  $st")
                if (isLiveRec) {
                    if (d.filesize > 0) append("  ·  ${tr("已录")} ${Formatters.fmtSize(d.filesize)}")
                    if (d.errors > 0) append("  ·  ${tr("错误")} ${d.errors}")
                }
                if (d.autorec.isNotEmpty()) append("  ·  ${tr("自动录制")}")
            }
            if (creator.isNotEmpty()) append("  ·  ${tr("创建者")} $creator")
        }
        Text(meta, color = c.dim, fontSize = 11.sp)
    }
}

@Composable
private fun AutoRecRow(a: AutoRec, onClick: () -> Unit) {
    val c = LocalTvhColors.current
    CardContainer(modifier = Modifier.padding(bottom = 7.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (a.timerec) tr("定时录制") else tr("自动录制"),
                color = c.dim,
                fontSize = 10.sp,
                modifier = Modifier.weight(1f)
            )
            StatusBadge(
                text = if (a.enabled) tr("启用") else tr("停用"),
                fg = if (a.enabled) c.accent else c.warn,
                bg = if (a.enabled) c.accentSoft else c.warnSoft
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(a.name.ifEmpty { a.title }, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        val creator = a.creator.trim().ifEmpty { a.owner.trim() }
        val meta = listOfNotNull(
            a.channelName.takeIf { it.isNotEmpty() },
            a.daysOfWeek.takeIf { it.isNotEmpty() },
            if (a.start > 0) Formatters.mdhm(a.start) else null,
            creator.takeIf { it.isNotEmpty() }?.let { "${tr("创建者")} $it" }
        ).joinToString("  ·  ")
        if (meta.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(meta, color = c.dim, fontSize = 11.sp)
        }
    }
}
