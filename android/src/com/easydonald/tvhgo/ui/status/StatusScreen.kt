package com.easydonald.tvhgo.ui.status

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.InputInfo
import com.easydonald.tvhgo.SubInfo
import com.easydonald.tvhgo.TvhApi
import com.easydonald.tvhgo.ui.components.CardContainer
import com.easydonald.tvhgo.ui.components.ConfirmDialog
import com.easydonald.tvhgo.ui.components.DetailDialog
import com.easydonald.tvhgo.ui.components.EmptyStateBox
import com.easydonald.tvhgo.ui.components.FilterChipPill
import com.easydonald.tvhgo.ui.components.Formatters
import com.easydonald.tvhgo.ui.components.MeterBar
import com.easydonald.tvhgo.ui.components.SectionHeader
import com.easydonald.tvhgo.ui.components.StatusBadge
import com.easydonald.tvhgo.ui.state.TvhAppState
import com.easydonald.tvhgo.ui.theme.LocalTvhColors

/** 状态页：参照 TVHClient 的信息层级，严格展示 Tvheadend 状态数据 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusScreen(state: TvhAppState) {
    val c = LocalTvhColors.current

    var subDetail by remember { mutableStateOf<SubInfo?>(null) }
    var inputDetail by remember { mutableStateOf<InputInfo?>(null) }
    var connDetail by remember { mutableStateOf<TvhApi.ConnInfo?>(null) }
    var confirmDropAll by remember { mutableStateOf(false) }

    val tabItems = listOf(
        tr("全部") to null,
        tr("订阅") to if (state.statusLoaded) state.statusSubs.size else null,
        tr("输入流") to if (state.statusLoaded) state.statusInputs.size else null,
        tr("连接") to if (state.statusLoaded) state.statusConns.size else null
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
    ) {
        // 横向胶囊筛选芯片
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabItems.forEachIndexed { idx, (label, count) ->
                FilterChipPill(
                    label = if (count != null) "$label $count" else label,
                    selected = idx == state.statusTab,
                    onClick = { state.statusTab = idx }
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 2.dp)
        ) {
            state.statusError?.let { err ->
                CardContainer(modifier = Modifier.padding(top = 8.dp)) {
                    Text(err, color = c.warn, fontSize = 12.sp)
                }
            }

            if (!state.statusLoaded) {
                if (state.statusError == null) {
                    EmptyStateBox(tr("正在读取状态…"))
                }
            } else {
                // 1. 服务器概览（/api/serverinfo）
                if (state.statusTab == 0) {
                    val si = state.statusServerInfo
                    SectionHeader(tr("服务器"))
                    CardContainer {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = si.name.ifEmpty { "Tvheadend" },
                                    color = c.text,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (si.swVersion.isNotEmpty()) {
                                    Text(
                                        text = si.swVersion,
                                        color = c.dim,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                            if (si.apiVersion.isNotEmpty()) {
                                StatusBadge("API ${si.apiVersion}", c.accent, c.accentSoft)
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // 4 列概览指标条
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.surfaceAlt)
                                .padding(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            StatTile(tr("频道"), state.allChannels.size.toString(), Modifier.weight(1f))
                            StatTile(tr("分组"), state.tagNames.size.toString(), Modifier.weight(1f))
                            StatTile(tr("订阅"), state.statusSubs.size.toString(), Modifier.weight(1f))
                            StatTile(tr("连接"), state.statusConns.size.toString(), Modifier.weight(1f))
                        }

                        // Capabilities 标签流（紧凑排列）
                        val caps = remember(si.capabilities) {
                            si.capabilities.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        }
                        if (caps.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                caps.forEach { cap ->
                                    Text(
                                        text = cap,
                                        color = c.dim,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(c.surfaceAlt)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. 当前订阅（/api/status/subscriptions）
                if (state.statusTab == 0 || state.statusTab == 1) {
                    SectionHeader("${tr("当前订阅（")}${state.statusSubs.size}）")
                    if (state.statusSubs.isEmpty()) {
                        CardContainer { Text(tr("暂无客户端在观看"), color = c.dim, fontSize = 12.sp) }
                    }
                    state.statusSubs.forEach { sub ->
                        SubscriptionCard(sub = sub, onClick = { subDetail = sub })
                    }
                }

                // 3. 输入流（/api/status/inputs）
                if (state.statusTab == 0 || state.statusTab == 2) {
                    SectionHeader("${tr("输入流（")}${state.statusInputs.size}）")
                    if (state.statusInputs.isEmpty()) {
                        CardContainer { Text(tr("当前没有活动的输入流"), color = c.dim, fontSize = 12.sp) }
                    }
                    state.statusInputs.forEach { input ->
                        InputStreamCard(input = input, onClick = { inputDetail = input })
                    }
                }

                // 4. 连接（/api/status/connections）
                if (state.statusTab == 0 || state.statusTab == 3) {
                    SectionHeader("${tr("连接（")}${state.statusConns.size}）")
                    if (state.statusConns.isEmpty()) {
                        CardContainer { Text(tr("暂无连接"), color = c.dim, fontSize = 12.sp) }
                    }
                    state.statusConns.forEach { conn ->
                        ConnectionCard(conn = conn, onClick = { connDetail = conn })
                    }

                    if (state.statusConns.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = tr("断开全部连接"),
                            color = c.warn,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.warnSoft)
                                .clickable { confirmDropAll = true }
                                .padding(vertical = 12.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(124.dp))
        }
    }

    // 订阅居中详情弹窗（1s 实时刷新时自动同步最新码率/错误数据）
    subDetail?.let { snap ->
        val s = state.statusSubs.firstOrNull { it.id == snap.id } ?: snap
        val matched = state.countUserConnections(s.username)
        val ch = state.findChannelByName(s.channel)
        val ua = s.client.trim().ifEmpty { s.title.trim().ifEmpty { "—" } }
        val msg = buildString {
            append("id：${s.id}\n")
            append("${tr("用户")}：${s.username.ifEmpty { "—" }}\n")
            append("${tr("客户端")}：$ua\n")
            append("${tr("频道")}：${s.channel}\n")
            append("${tr("服务")}：${s.service}\n")
            append("profile：${s.profile}\n")
            append("${tr("状态")}：${s.state}\n")
            if (s.descramble.isNotEmpty()) append("descramble：${s.descramble}\n")
            append("${tr("开始")}：${Formatters.mdhm(s.start)}\n")
            append("${tr("错误")}：${s.errors}\n")
            append("in / out：${Formatters.kbps(s.inBps)} / ${Formatters.kbps(s.outBps)}\n")
            append("total_in / total_out：${Formatters.fmtSize(s.totalIn.toLong())} / ${Formatters.fmtSize(s.totalOut.toLong())}\n")
            append("pids (${s.pids})：${s.pidList.ifEmpty { "—" }}\n")
            if (s.hostname.isNotEmpty()) append("hostname：${s.hostname}\n")
            append("\n${tr("该用户当前有")} $matched ${tr("条连接")}")
        }
        DetailDialog(
            title = tr("订阅详情"),
            message = msg,
            positiveText = if (matched > 0) "${tr("断开该用户")}（$matched）" else null,
            destructivePositive = true,
            onPositive = {
                subDetail = null
                state.cancelUserConnections(s.username)
            },
            neutralText = if (ch != null) tr("播放该频道") else null,
            onNeutral = if (ch != null) {
                {
                    subDetail = null
                    state.playUuid(ch.uuid, ch.name)
                }
            } else null,
            onDismiss = { subDetail = null }
        )
    }

    // 输入流居中详情弹窗（1s 实时刷新同步最新信号/码率）
    inputDetail?.let { snap ->
        val i = state.statusInputs.firstOrNull {
            (snap.uuid.isNotEmpty() && it.uuid == snap.uuid) || (it.input == snap.input && it.stream == snap.stream)
        } ?: snap
        val msg = buildString {
            if (i.uuid.isNotEmpty()) append("uuid：${i.uuid}\n")
            append("input：${i.input}\n")
            append("stream：${i.stream}\n")
            append("subs：${i.subs}   weight：${i.weight}\n")
            append("bps：${Formatters.inputKbps(i.bps)} (${i.bps})\n")
            append("pids (${i.pids})：${i.pidList.ifEmpty { "—" }}\n")
            append("signal：${i.signalText()} (raw ${i.signal}, scale ${i.signalScale})\n")
            append("snr：${i.snrText()} (raw ${i.snr}, scale ${i.snrScale})\n")
            append("ber：${i.ber}   unc：${i.unc}\n")
            append("te：${i.te}   cc：${i.cc}\n")
            append("ec_bit：${i.ecBit}   tc_bit：${i.tcBit}\n")
            append("ec_block：${i.ecBlock}   tc_block：${i.tcBlock}")
        }
        DetailDialog(
            title = tr("输入流详情"),
            message = msg,
            onDismiss = { inputDetail = null }
        )
    }

    // 单条连接居中详情 + 断开
    connDetail?.let { snap ->
        val conn = state.statusConns.firstOrNull { it.id == snap.id } ?: snap
        val msg = buildString {
            append("id：${conn.id}\n")
            append("type：${conn.type}\n")
            append("user：${conn.user.ifEmpty { "—" }}\n")
            append("peer：${conn.peer}\n")
            append("server：${conn.server}\n")
            append("streaming：${conn.streaming}\n")
            append("started：${Formatters.mdhm(conn.started)}")
        }
        DetailDialog(
            title = tr("连接详情"),
            message = msg,
            positiveText = tr("断开此连接"),
            onPositive = {
                connDetail = null
                state.cancelSingleConnection(conn.id)
            },
            onDismiss = { connDetail = null }
        )
    }

    if (confirmDropAll) {
        ConfirmDialog(
            title = tr("断开全部连接"),
            message = tr("断开所有客户端与 Tvheadend 的连接（包括你自己的设备），确定？"),
            onConfirm = { state.cancelAllConnections() },
            onDismiss = { confirmDropAll = false }
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    val c = LocalTvhColors.current
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        Text(label, color = c.dim, fontSize = 10.sp)
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color? = null
) {
    val c = LocalTvhColors.current
    Column(modifier = modifier) {
        Text(label, color = c.dim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            text = value,
            color = valueColor ?: c.text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SubscriptionCard(sub: SubInfo, onClick: () -> Unit) {
    val c = LocalTvhColors.current
    val ua = sub.client.trim().ifEmpty { sub.title.trim().ifEmpty { "—" } }
    val who = sub.username.trim().ifEmpty { "—" }
    val stLower = sub.state.lowercase()
    val isBad = stLower.contains("bad") || stLower.contains("fail")
    val isRun = stLower == "running" || sub.state.contains("运行") || sub.state.contains("執行")
    val chTitle = sub.channel.ifEmpty { ua }

    CardContainer(modifier = Modifier.padding(bottom = 6.dp), onClick = onClick) {
        // 第 1 行：频道名 + Profile 标签 + 状态徽章
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = chTitle,
                color = c.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (sub.profile.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = sub.profile,
                    color = c.dim,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (sub.state.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                StatusBadge(
                    text = sub.state,
                    fg = if (isBad) c.warn else if (isRun) c.success else c.accent,
                    bg = if (isBad) c.warnSoft else if (isRun) c.successSoft else c.accentSoft
                )
            }
        }

        // 第 2 行：用户 · 客户端（单行紧凑）
        Text(
            text = "$who  ·  $ua",
            color = c.dim,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp)
        )

        Spacer(Modifier.height(6.dp))

        // 第 3 行：紧凑指标条（入/出 + 累计 + PID，不再截断）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(c.surfaceAlt)
                .padding(horizontal = 9.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricCell(
                label = tr("入 / 出"),
                value = Formatters.ratePair(sub.inBps, sub.outBps),
                modifier = Modifier.weight(1.25f)
            )
            MetricCell(
                label = tr("累计"),
                value = Formatters.sizePair(sub.totalIn.toLong(), sub.totalOut.toLong()),
                modifier = Modifier.weight(1.25f)
            )
            MetricCell(
                label = "PID",
                value = sub.pids.toString(),
                modifier = Modifier.weight(0.45f)
            )
        }

        // 第 4 行：页脚（时间 · 地址 + 错误数）
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Formatters.mdhm(sub.start),
                color = c.dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
            val tail = listOfNotNull(
                sub.hostname.takeIf { it.isNotEmpty() },
                sub.descramble.takeIf { it.isNotEmpty() }
            ).joinToString(" · ")
            if (tail.isNotEmpty()) {
                Text(
                    text = "  ·  $tail",
                    color = c.dim,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (sub.errors > 0) {
                Text(
                    text = "${tr("错误")} ${sub.errors}",
                    color = c.warn,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun InputStreamCard(input: InputInfo, onClick: () -> Unit) {
    val c = LocalTvhColors.current
    val hasSignal = input.signalScale > 0 || input.signal > 0 || input.snrScale > 0 || input.snr > 0
    val hasEc = input.ecBit > 0 || input.tcBit > 0 || input.ecBlock > 0 || input.tcBlock > 0

    CardContainer(modifier = Modifier.padding(bottom = 8.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = input.input,
                color = c.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            StatusBadge("${tr("订阅")} ${input.subs} · ${tr("权重")} ${input.weight}", c.accent, c.accentSoft)
        }

        if (input.stream.isNotEmpty()) {
            Text(
                text = input.stream,
                color = c.dim,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        // 双列并排信号强度 / SNR 进度条（简洁直览，不占双倍高度）
        if (hasSignal) {
            val sigPct = input.signalPercent()
            val snrPct = input.snrPercent()
            val sigColor = if (sigPct in 0..49) c.warn else c.success
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("信号"), color = c.dim, fontSize = 10.sp, modifier = Modifier.weight(1f))
                        Text(
                            text = input.signalText(),
                            color = sigColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (sigPct >= 0) {
                        Spacer(Modifier.height(3.dp))
                        MeterBar(sigPct, sigColor)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("SNR", color = c.dim, fontSize = 10.sp, modifier = Modifier.weight(1f))
                        Text(
                            text = input.snrText(),
                            color = c.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (snrPct >= 0) {
                        Spacer(Modifier.height(3.dp))
                        MeterBar(snrPct, c.accent)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // 4 列核心遥测指标
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(c.surfaceAlt)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricCell(tr("码率"), Formatters.inputKbps(input.bps), Modifier.weight(1.15f))
            MetricCell("PID", input.pids.toString(), Modifier.weight(0.55f))
            MetricCell(
                "BER / UNC",
                "${input.ber} / ${input.unc}",
                Modifier.weight(1f),
                valueColor = if (input.ber > 0 || input.unc > 0) c.warn else null
            )
            MetricCell(
                "TE / CC",
                "${input.te} / ${input.cc}",
                Modifier.weight(1f),
                valueColor = if (input.te > 0 || input.cc > 0) c.warn else null
            )
        }

        if (hasEc) {
            Text(
                text = "EC bit ${input.ecBit}/${input.tcBit}  ·  blk ${input.ecBlock}/${input.tcBlock}",
                color = c.dim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(top = 5.dp)
            )
        }
    }
}

@Composable
private fun ConnectionCard(conn: TvhApi.ConnInfo, onClick: () -> Unit) {
    val c = LocalTvhColors.current
    CardContainer(modifier = Modifier.padding(bottom = 8.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${conn.type}  ·  ${conn.user.ifEmpty { "—" }}",
                color = c.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (conn.streaming > 0) {
                StatusBadge("${tr("串流中")} (${conn.streaming})", c.success, c.successSoft)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "${conn.peer}  →  ${conn.server}",
            color = c.dim,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = "${Formatters.mdhm(conn.started)}  ·  ID ${conn.id}",
            color = c.dim,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
