package com.easydonald.tvhgo.ui.epg

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easydonald.tvhgo.Channel
import com.easydonald.tvhgo.EpgEvent
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 纯 Jetpack Compose 自绘 EPG 时间轴：
 * 彻底移除 AndroidView 混排，采用统一的暗/亮色卡片配色与左侧色条，支持 2D 拖动与点击。
 */
@Composable
fun EpgTimelineGrid(
    channels: List<Channel>,
    events: List<EpgEvent>,
    winStart: Long,
    winEnd: Long,
    isNowWindow: Boolean,
    scrollToNowTick: Int,
    onEventClick: (EpgEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalTvhColors.current
    val density = LocalDensity.current
    val labelW = with(density) { 96.dp.toPx() }
    val rulerH = with(density) { 28.dp.toPx() }
    val rowH = with(density) { 52.dp.toPx() }
    val pxPerMin = with(density) { 2.6.dp.toPx() }
    val dp1 = with(density) { 1.dp.toPx() }
    val dp3 = with(density) { 3.dp.toPx() }
    val dp4 = with(density) { 4.dp.toPx() }
    val dp6 = with(density) { 6.dp.toPx() }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var scrollX by remember { mutableFloatStateOf(0f) }
    var scrollY by remember { mutableFloatStateOf(0f) }

    val rowOf = remember(channels) {
        channels.mapIndexed { idx, ch -> ch.uuid to idx }.toMap()
    }

    val hhmm = remember { SimpleDateFormat("HH:mm", Locale.CHINA) }

    val bottomNavClearance = with(density) { 128.dp.toPx() }

    fun maxScrollX(): Float {
        val contentW = max(0f, (winEnd - winStart) / 60f * pxPerMin)
        return max(0f, contentW - max(0f, canvasSize.width - labelW))
    }

    fun maxScrollY(): Float {
        return max(0f, channels.size * rowH + bottomNavClearance - max(0f, canvasSize.height - rulerH))
    }

    fun jumpToNow() {
        if (winEnd <= winStart || canvasSize.width <= 0) return
        val now = System.currentTimeMillis() / 1000L
        val target = (now - winStart) / 60f * pxPerMin - (canvasSize.width - labelW) / 3f
        scrollX = target.coerceIn(0f, maxScrollX())
    }

    LaunchedEffect(winStart, winEnd, isNowWindow, canvasSize.width, channels.size) {
        if (isNowWindow) jumpToNow()
        else scrollX = 0f
        scrollY = scrollY.coerceIn(0f, maxScrollY())
    }

    LaunchedEffect(scrollToNowTick) {
        if (scrollToNowTick > 0) jumpToNow()
    }

    if (winEnd <= winStart || channels.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(c.bg),
            contentAlignment = Alignment.Center
        ) {
            Text(tr("按“刷新”加载节目单"), color = c.dim, fontSize = 13.sp)
        }
        return
    }

    val textPaint = remember(density.density) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 11.5f * density.density
        }
    }
    val subPaint = remember(density.density) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 10f * density.density
        }
    }

    // 和谐的左侧色条色盘（不再用刺眼的大面积纯色块）
    val stripeColors = remember(c.isDark) {
        if (c.isDark) {
            listOf(
                Color(0xFF26C6DA), Color(0xFF42A5F5), Color(0xFF66BB6A),
                Color(0xFFAB47BC), Color(0xFFFFA726), Color(0xFFEC407A),
                Color(0xFF5C6BC0), Color(0xFF26A69A)
            )
        } else {
            listOf(
                Color(0xFF00897B), Color(0xFF1E88E5), Color(0xFF43A047),
                Color(0xFF8E24AA), Color(0xFFFB8C00), Color(0xFFD81B60),
                Color(0xFF3949AB), Color(0xFF00ACC1)
            )
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(c.bg)
            .onSizeChanged { canvasSize = it }
            .pointerInput(winStart, winEnd, channels, events) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    scrollX = (scrollX - dragAmount.x).coerceIn(0f, maxScrollX())
                    scrollY = (scrollY - dragAmount.y).coerceIn(0f, maxScrollY())
                }
            }
            .pointerInput(winStart, winEnd, channels, events) {
                detectTapGestures { offset ->
                    if (offset.y < rulerH || offset.x < labelW) return@detectTapGestures
                    val row = ((offset.y - rulerH + scrollY) / rowH).toInt()
                    if (row < 0 || row >= channels.size) return@detectTapGestures
                    val chUuid = channels[row].uuid
                    val sec = winStart + ((offset.x - labelW + scrollX) / pxPerMin * 60f).toLong()
                    val hit = events.firstOrNull { it.channelUuid == chUuid && sec >= it.start && sec < it.stop }
                    if (hit != null) onEventClick(hit)
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val now = System.currentTimeMillis() / 1000L

        fun xFor(sec: Long): Float = labelW + (sec - winStart) / 60f * pxPerMin - scrollX

        val firstRow = max(0, (scrollY / rowH).toInt())
        val lastRow = min(channels.lastIndex, ((scrollY + h - rulerH) / rowH).toInt())

        clipRect(left = 0f, top = rulerH, right = w, bottom = h) {
            // 行背景 + 底分隔线
            for (r in firstRow..lastRow) {
                val y = rulerH + r * rowH - scrollY
                drawRect(
                    color = if (r % 2 == 0) c.rowA else c.rowB,
                    topLeft = Offset(labelW, y),
                    size = Size(w - labelW, rowH)
                )
                drawRect(
                    color = c.line,
                    topLeft = Offset(labelW, y + rowH - dp1),
                    size = Size(w - labelW, dp1)
                )
            }

            // 垂直半小时辅助网格线
            val firstTick = winStart - (winStart % 1800L)
            var gt = firstTick
            while (gt <= winEnd) {
                val gx = xFor(gt)
                if (gx >= labelW && gx <= w) {
                    drawRect(
                        color = c.line.copy(alpha = if (gt % 3600L == 0L) 0.55f else 0.25f),
                        topLeft = Offset(gx, rulerH),
                        size = Size(dp1, h - rulerH)
                    )
                }
                gt += 1800L
            }

            // 节目卡片（统一的深/浅色卡片底 + 左侧细色条 + 正在播高亮）
            for (e in events) {
                val row = rowOf[e.channelUuid] ?: continue
                if (row < firstRow || row > lastRow) continue
                val x1 = xFor(e.start)
                val x2 = xFor(e.stop)
                if (x2 < labelW || x1 > w) continue
                val left = max(x1, labelW) + dp1 * 1.5f
                val right = min(x2, w) - dp1 * 1.5f
                val bw = right - left
                if (bw < dp4) continue

                val top = rulerH + row * rowH - scrollY + dp4
                val bh = rowH - dp4 * 2f
                val live = e.start <= now && e.stop > now
                val stripe = stripeColors[abs(e.channelUuid.hashCode()) % stripeColors.size]

                // 卡片底色
                drawRoundRect(
                    color = if (live) c.accentSoft.copy(alpha = if (c.isDark) 0.28f else 0.22f) else c.card,
                    topLeft = Offset(left, top),
                    size = Size(bw, bh),
                    cornerRadius = CornerRadius(dp6, dp6)
                )
                // 细边框
                drawRoundRect(
                    color = if (live) c.accent.copy(alpha = 0.6f) else c.line,
                    topLeft = Offset(left, top),
                    size = Size(bw, bh),
                    cornerRadius = CornerRadius(dp6, dp6),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = dp1 * 0.8f)
                )
                // 左侧色条
                if (bw > dp6 * 2f) {
                    drawRoundRect(
                        color = if (live) c.accent else stripe,
                        topLeft = Offset(left + dp1, top + dp3),
                        size = Size(dp3, bh - dp3 * 2f),
                        cornerRadius = CornerRadius(dp3, dp3)
                    )
                }

                // DVR 录制小红点
                val hasDvr = e.dvrState.isNotEmpty()
                if (hasDvr && bw > dp6 * 3f) {
                    drawCircle(
                        color = c.warn,
                        radius = dp3,
                        center = Offset(right - dp6, top + dp6 + dp1)
                    )
                }

                // 标题与时间文字
                val padStart = left + dp6 + dp3
                val avail = right - padStart - (if (hasDvr) dp6 * 2f else dp4)
                if (avail > 18f) {
                    textPaint.color = c.text.toArgb()
                    textPaint.typeface = if (live) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
                    val titleStr = clipText(textPaint, e.title, avail)
                    if (titleStr.isNotEmpty()) {
                        drawContext.canvas.nativeCanvas.drawText(
                            titleStr,
                            padStart,
                            top + bh * 0.46f,
                            textPaint
                        )
                    }
                    subPaint.color = (if (live) c.accent else c.dim).toArgb()
                    val timeLabel = "${hhmm.format(Date(e.start * 1000L))}-${hhmm.format(Date(e.stop * 1000L))}"
                    val subStr = clipText(subPaint, timeLabel, avail)
                    if (subStr.isNotEmpty()) {
                        drawContext.canvas.nativeCanvas.drawText(
                            subStr,
                            padStart,
                            top + bh * 0.80f,
                            subPaint
                        )
                    }
                }
            }

            // 当前时刻红色竖线
            if (now in winStart..winEnd) {
                val nx = xFor(now)
                if (nx >= labelW && nx <= w) {
                    drawRect(
                        color = Color(0xFFEF5350),
                        topLeft = Offset(nx, rulerH),
                        size = Size(dp1 * 1.6f, h - rulerH)
                    )
                }
            }

            // 左侧频道列
            drawRect(color = c.labelBg, topLeft = Offset(0f, rulerH), size = Size(labelW, h - rulerH))
            drawRect(color = c.line, topLeft = Offset(labelW - dp1, rulerH), size = Size(dp1, h - rulerH))

            for (r in firstRow..lastRow) {
                val ch = channels[r]
                val y = rulerH + r * rowH - scrollY
                subPaint.color = c.dim.toArgb()
                val num = if (ch.number > 0) ch.number.toString() else ""
                if (num.isNotEmpty()) {
                    drawContext.canvas.nativeCanvas.drawText(num, dp6, y + rowH * 0.36f, subPaint)
                }
                textPaint.color = (if (ch.enabled) c.text else c.dim).toArgb()
                textPaint.typeface = android.graphics.Typeface.DEFAULT_BOLD
                val name = ch.name.orEmpty()
                val availW = labelW - dp6 * 2f
                val nameStr = clipText(textPaint, name, availW)
                drawContext.canvas.nativeCanvas.drawText(nameStr, dp6, y + rowH * 0.72f, textPaint)

                drawRect(
                    color = c.line,
                    topLeft = Offset(0f, y + rowH - dp1),
                    size = Size(labelW, dp1)
                )
            }
        }

        // 顶部时间刻度带（始终最上层）
        drawRect(color = c.rulerBg, topLeft = Offset.Zero, size = Size(w, rulerH))
        drawRect(color = c.labelBg, topLeft = Offset.Zero, size = Size(labelW, rulerH))
        drawRect(color = c.line, topLeft = Offset(labelW - dp1, 0f), size = Size(dp1, rulerH))

        var t = winStart - (winStart % 1800L)
        while (t <= winEnd) {
            val tx = xFor(t)
            if (tx >= labelW - dp1 && tx <= w) {
                val isHour = t % 3600L == 0L
                drawRect(
                    color = if (isHour) c.text else c.line,
                    topLeft = Offset(tx, rulerH - (if (isHour) dp6 + dp3 else dp4)),
                    size = Size(dp1, if (isHour) dp6 + dp3 else dp4)
                )
                val label = hhmm.format(Date(t * 1000L))
                subPaint.color = (if (isHour) c.text else c.dim).toArgb()
                subPaint.typeface = if (isHour) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
                val tw = subPaint.measureText(label)
                if (tx + tw + dp6 < w) {
                    drawContext.canvas.nativeCanvas.drawText(label, tx + dp3, rulerH - dp6 - dp1, subPaint)
                }
            }
            t += 1800L
        }
        subPaint.typeface = android.graphics.Typeface.DEFAULT
        drawRect(color = c.line, topLeft = Offset(0f, rulerH - dp1), size = Size(w, dp1))
    }
}

private fun clipText(paint: android.graphics.Paint, text: String?, maxWidth: Float): String {
    val s = text.orEmpty()
    if (s.isEmpty() || maxWidth <= 0f) return ""
    if (paint.measureText(s) <= maxWidth) return s
    val count = paint.breakText(s, true, maxWidth - paint.measureText("…"), null)
    return if (count <= 0) "" else s.substring(0, count) + "…"
}
