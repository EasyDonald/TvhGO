package com.easydonald.tvhgo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/** 自绘居中日期时间选择器（月历 + 24 小时滚轮合并在一个弹窗内，完全跟随应用主题） */
@Composable
fun TvhDateTimePickerDialog(
    title: String,
    initialMs: Long,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalTvhColors.current
    val initCal = remember(initialMs) { Calendar.getInstance().apply { timeInMillis = initialMs } }
    val todayCal = remember { Calendar.getInstance() }

    var selYear by remember(initialMs) { mutableIntStateOf(initCal.get(Calendar.YEAR)) }
    var selMonth by remember(initialMs) { mutableIntStateOf(initCal.get(Calendar.MONTH)) } // 0..11
    var selDay by remember(initialMs) { mutableIntStateOf(initCal.get(Calendar.DAY_OF_MONTH)) }
    var selHour by remember(initialMs) { mutableIntStateOf(initCal.get(Calendar.HOUR_OF_DAY)) }
    var selMinute by remember(initialMs) { mutableIntStateOf(initCal.get(Calendar.MINUTE)) }

    var viewYear by remember(initialMs) { mutableIntStateOf(initCal.get(Calendar.YEAR)) }
    var viewMonth by remember(initialMs) { mutableIntStateOf(initCal.get(Calendar.MONTH)) }

    val todayYear = todayCal.get(Calendar.YEAR)
    val todayMonth = todayCal.get(Calendar.MONTH)
    val todayDay = todayCal.get(Calendar.DAY_OF_MONTH)

    val weekdayHeaders = remember {
        listOf(tr("一"), tr("二"), tr("三"), tr("四"), tr("五"), tr("六"), tr("日"))
    }

    TvhCenterDialog(
        title = title,
        onDismiss = onDismiss,
        positiveText = tr("确定"),
        onPositive = {
            val out = Calendar.getInstance().apply {
                set(Calendar.YEAR, selYear)
                set(Calendar.MONTH, selMonth)
                set(Calendar.DAY_OF_MONTH, selDay)
                set(Calendar.HOUR_OF_DAY, selHour)
                set(Calendar.MINUTE, selMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            onConfirm(out.timeInMillis)
        },
        negativeText = tr("取消")
    ) {
        // 顶部已选预览 + 快捷回今天
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceAlt)
                .border(0.6.dp, c.line, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = String.format(
                    Locale.US,
                    "%04d-%02d-%02d  %02d:%02d",
                    selYear, selMonth + 1, selDay, selHour, selMinute
                ),
                color = c.accent,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = tr("今天"),
                color = c.text,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(c.card)
                    .border(0.6.dp, c.line, RoundedCornerShape(50))
                    .clickable {
                        selYear = todayYear
                        selMonth = todayMonth
                        selDay = todayDay
                        viewYear = todayYear
                        viewMonth = todayMonth
                    }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        Spacer(Modifier.height(10.dp))

        // 月份切换栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MonthNavButton(label = "‹") {
                if (viewMonth == 0) {
                    viewYear -= 1
                    viewMonth = 11
                } else {
                    viewMonth -= 1
                }
            }
            Text(
                text = String.format(Locale.US, "%04d-%02d", viewYear, viewMonth + 1),
                color = c.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            MonthNavButton(label = "›") {
                if (viewMonth == 11) {
                    viewYear += 1
                    viewMonth = 0
                } else {
                    viewMonth += 1
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // 星期表头（周一起始）
        Row(modifier = Modifier.fillMaxWidth()) {
            weekdayHeaders.forEach { wd ->
                Text(
                    text = wd,
                    color = c.dim,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // 月历网格
        val calGrid = remember(viewYear, viewMonth) { buildMonthCells(viewYear, viewMonth) }
        val rows = calGrid.chunked(7)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            rows.forEach { week ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    week.forEach { day ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (day != null) {
                                val isSel = viewYear == selYear && viewMonth == selMonth && day == selDay
                                val isToday = viewYear == todayYear && viewMonth == todayMonth && day == todayDay
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(if (isSel) c.accent else androidx.compose.ui.graphics.Color.Transparent)
                                        .then(
                                            if (!isSel && isToday) {
                                                Modifier.border(1.dp, c.accent, CircleShape)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable {
                                            selYear = viewYear
                                            selMonth = viewMonth
                                            selDay = day
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = day.toString(),
                                        color = if (isSel) androidx.compose.material3.MaterialTheme.colorScheme.onPrimary else if (isToday) c.accent else c.text,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSel || isToday) FontWeight.Bold else FontWeight.Normal,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = c.line, thickness = 0.6.dp)
        Spacer(Modifier.height(8.dp))

        // 24 小时时间滚轮 + 快捷分钟预设
        TimeWheelSection(
            hour = selHour,
            minute = selMinute,
            onHourChange = { selHour = it },
            onMinuteChange = { selMinute = it }
        )
    }
}

/** 自绘居中纯时间选择器（24 小时滚轮 + 快捷分钟，用于定时录制规则） */
@Composable
fun TvhTimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalTvhColors.current
    var selHour by remember(initialHour, initialMinute) { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var selMinute by remember(initialHour, initialMinute) { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }

    TvhCenterDialog(
        title = title,
        onDismiss = onDismiss,
        positiveText = tr("确定"),
        onPositive = { onConfirm(selHour, selMinute) },
        negativeText = tr("取消")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceAlt)
                .border(0.6.dp, c.line, RoundedCornerShape(12.dp))
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = String.format(Locale.US, "%02d:%02d", selHour, selMinute),
                color = c.accent,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
        Spacer(Modifier.height(10.dp))
        TimeWheelSection(
            hour = selHour,
            minute = selMinute,
            onHourChange = { selHour = it },
            onMinuteChange = { selMinute = it }
        )
    }
}

@Composable
private fun MonthNavButton(label: String, onClick: () -> Unit) {
    val c = LocalTvhColors.current
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.surfaceAlt)
            .border(0.6.dp, c.line, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = c.text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun TimeWheelSection(
    hour: Int,
    minute: Int,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit
) {
    val c = LocalTvhColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            NumberWheel(
                count = 24,
                value = hour,
                onValueChange = onHourChange,
                modifier = Modifier.width(86.dp)
            )
            Text(
                text = ":",
                color = c.accent,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            NumberWheel(
                count = 60,
                value = minute,
                onValueChange = onMinuteChange,
                modifier = Modifier.width(86.dp)
            )
        }

        Spacer(Modifier.height(8.dp))

        // 常用分钟快捷选择
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(0, 15, 30, 45).forEach { m ->
                val active = minute == m
                Text(
                    text = String.format(Locale.US, ":%02d", m),
                    color = if (active) c.accent else c.dim,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) c.accentSoft else c.surfaceAlt)
                        .border(
                            width = if (active) 1.dp else 0.6.dp,
                            color = if (active) c.accent else c.line,
                            shape = RoundedCornerShape(50)
                        )
                        .clickable { onMinuteChange(m) }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun NumberWheel(
    count: Int,
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalTvhColors.current
    val itemHeight = 34.dp
    val itemHeightPx = with(LocalDensity.current) { itemHeight.roundToPx() }
    val safeInitial = value.coerceIn(0, count - 1)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = safeInitial)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val scope = rememberCoroutineScope()

    val centerIndex by remember {
        derivedStateOf {
            val offsetHalf = if (listState.firstVisibleItemScrollOffset > itemHeightPx / 2) 1 else 0
            (listState.firstVisibleItemIndex + offsetHalf).coerceIn(0, count - 1)
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .filter { !it }
            .collect {
                val snapped = centerIndex
                if (snapped != value) onValueChange(snapped)
            }
    }

    LaunchedEffect(value) {
        val target = value.coerceIn(0, count - 1)
        if (!listState.isScrollInProgress && centerIndex != target) {
            listState.animateScrollToItem(target)
        }
    }

    Box(
        modifier = modifier.height(itemHeight * 3),
        contentAlignment = Alignment.Center
    ) {
        // 中间选中高亮条
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight)
                .clip(RoundedCornerShape(10.dp))
                .background(c.accentSoft)
                .border(0.8.dp, c.accent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
        )
        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight * 3)
        ) {
            item(key = "top_pad") { Spacer(Modifier.height(itemHeight)) }
            items(count, key = { it }) { num ->
                val isCenter = num == centerIndex
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .clickable {
                            onValueChange(num)
                            scope.launch { listState.animateScrollToItem(num) }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = String.format(Locale.US, "%02d", num),
                        color = if (isCenter) c.accent else c.dim.copy(alpha = 0.65f),
                        fontSize = if (isCenter) 18.sp else 13.sp,
                        fontWeight = if (isCenter) FontWeight.Bold else FontWeight.Normal,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            item(key = "bot_pad") { Spacer(Modifier.height(itemHeight)) }
        }
    }
}

/** 生成周一起始的月历格子（空位为 null，补齐到 7 的倍数） */
private fun buildMonthCells(year: Int, month: Int): List<Int?> {
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    // Calendar.DAY_OF_WEEK: Sun=1, Mon=2..Sat=7 -> Mon=0..Sun=6
    val leadingBlanks = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
    val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val cells = ArrayList<Int?>(leadingBlanks + maxDay + 6)
    repeat(leadingBlanks) { cells.add(null) }
    for (d in 1..maxDay) cells.add(d)
    while (cells.size % 7 != 0) cells.add(null)
    return cells
}
