package com.easydonald.tvhgo.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.ImageLoader
import com.easydonald.tvhgo.R
import com.easydonald.tvhgo.ui.theme.LocalTvhColors

/** Material 3 扁平化按钮（干净实色/淡色胶囊，无玻璃高光） */
@Composable
fun FlatActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true
) {
    val c = LocalTvhColors.current
    val shape = RoundedCornerShape(12.dp)
    val bg = when {
        !enabled -> c.surfaceAlt.copy(alpha = 0.5f)
        destructive -> c.warnSoft
        accent -> c.accentSoft
        else -> c.surfaceAlt
    }
    val fg = when {
        !enabled -> c.dim
        destructive -> c.warn
        accent -> c.accent
        else -> c.text
    }
    val borderColor = when {
        !enabled -> c.line
        destructive -> c.warn
        accent -> c.accent
        else -> c.line
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(
                width = if ((accent || destructive) && enabled) 1.dp else 0.6.dp,
                color = borderColor,
                shape = shape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Material 3 扁平化圆形图标按钮 */
@Composable
fun FlatIconButton(
    iconRes: Int,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val c = LocalTvhColors.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(c.surfaceAlt)
            .border(0.6.dp, c.line, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = c.text,
            modifier = Modifier.size(18.dp)
        )
    }
}

/** 扁平化居中弹窗（干净 MD3 实体卡片，横屏自适应滚动，扁平操作按钮自适应换行不截断） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvhCenterDialog(
    title: String,
    onDismiss: () -> Unit,
    dismissOnClickOutside: Boolean = true,
    positiveText: String? = null,
    onPositive: (() -> Unit)? = null,
    destructivePositive: Boolean = false,
    negativeText: String? = null,
    onNegative: (() -> Unit)? = null,
    neutralText: String? = null,
    onNeutral: (() -> Unit)? = null,
    destructiveNeutral: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalTvhColors.current
    val shape = RoundedCornerShape(20.dp)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = dismissOnClickOutside,
            dismissOnBackPress = dismissOnClickOutside
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .padding(vertical = 20.dp)
                .clip(shape)
                .background(c.card)
                .border(0.6.dp, c.line, shape)
        ) {
            Column(modifier = Modifier.padding(top = 18.dp, bottom = 14.dp)) {
                Text(
                    text = title,
                    color = c.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
                )
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(thickness = 0.6.dp, color = c.line)
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    content = content
                )
                if (positiveText != null || negativeText != null || neutralText != null) {
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(thickness = 0.6.dp, color = c.line)
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (neutralText != null && onNeutral != null) {
                            FlatActionButton(
                                label = neutralText,
                                accent = false,
                                destructive = destructiveNeutral,
                                onClick = onNeutral
                            )
                        }
                        if (negativeText != null) {
                            FlatActionButton(
                                label = negativeText,
                                accent = false,
                                onClick = onNegative ?: onDismiss
                            )
                        }
                        if (positiveText != null && onPositive != null) {
                            FlatActionButton(
                                label = positiveText,
                                accent = !destructivePositive,
                                destructive = destructivePositive,
                                onClick = onPositive
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 居中确认框 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String = tr("确定"),
    cancelText: String = tr("取消"),
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalTvhColors.current
    TvhCenterDialog(
        title = title,
        onDismiss = onDismiss,
        positiveText = confirmText,
        destructivePositive = destructive,
        onPositive = {
            onDismiss()
            onConfirm()
        },
        negativeText = cancelText,
        onNegative = onDismiss
    ) {
        Text(text = message, color = c.dim, fontSize = 13.sp, lineHeight = 20.sp)
    }
}

/** 居中详情框（可复制正文） */
@Composable
fun DetailDialog(
    title: String,
    message: String,
    positiveText: String? = null,
    onPositive: (() -> Unit)? = null,
    destructivePositive: Boolean = false,
    neutralText: String? = null,
    onNeutral: (() -> Unit)? = null,
    destructiveNeutral: Boolean = false,
    negativeText: String = tr("关闭"),
    onDismiss: () -> Unit
) {
    val c = LocalTvhColors.current
    TvhCenterDialog(
        title = title,
        onDismiss = onDismiss,
        positiveText = positiveText,
        onPositive = onPositive,
        destructivePositive = destructivePositive,
        neutralText = neutralText,
        onNeutral = onNeutral,
        destructiveNeutral = destructiveNeutral,
        negativeText = negativeText,
        onNegative = onDismiss
    ) {
        SelectionContainer {
            Text(text = message, color = c.dim, fontSize = 13.sp, lineHeight = 20.sp)
        }
    }
}

/** 底部操作菜单 / 选择器（保持在底部符合手势操作习惯） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionBottomSheet(
    title: String,
    subtitle: String? = null,
    items: List<String>,
    selectedIndex: Int = -1,
    destructiveIndices: Set<Int> = emptySet(),
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalTvhColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                .padding(bottom = 22.dp)
        ) {
            Text(
                text = title,
                color = c.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    text = subtitle,
                    color = c.dim,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(thickness = 0.6.dp, color = c.line)
            Spacer(Modifier.height(10.dp))
            val maxSheetListHeight = (LocalConfiguration.current.screenHeightDp * 0.62f).dp
            if (items.isEmpty()) {
                Text(
                    text = tr("暂无可选项"),
                    color = c.dim,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxSheetListHeight)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items.forEachIndexed { idx, label ->
                        val sel = idx == selectedIndex
                        val danger = idx in destructiveIndices
                        val itemShape = RoundedCornerShape(12.dp)
                        val bgColor = when {
                            danger -> c.warnSoft
                            sel -> c.accentSoft
                            else -> c.surfaceAlt
                        }
                        val borderColor = when {
                            danger -> c.warn
                            sel -> c.accent
                            else -> c.line
                        }
                        val textColor = when {
                            danger -> c.warn
                            sel -> c.accent
                            else -> c.text
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(itemShape)
                                .background(bgColor)
                                .border(
                                    width = if (sel || danger) 1.dp else 0.6.dp,
                                    color = borderColor,
                                    shape = itemShape
                                )
                                .clickable {
                                    onDismiss()
                                    onSelect(idx)
                                }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                color = textColor,
                                fontSize = 14.sp,
                                fontWeight = if (sel || danger) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            if (sel) {
                                Text("✓", color = c.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 胶囊搜索框（禁止进页自动抢焦点、光标与文本像素对齐、支持 IME 搜索收起键盘与清除按钮） */
@Composable
fun TvhSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null
) {
    val c = LocalTvhColors.current
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)

    // 防止 Activity 首次进入或切 Tab 时系统默认把焦点交给第一个搜索框导致空闪光标
    LaunchedEffect(Unit) {
        focusManager.clearFocus(force = true)
    }

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(shape)
            .background(c.surfaceAlt)
            .border(
                width = if (focused) 1.dp else 0.6.dp,
                color = if (focused) c.accent else c.line,
                shape = shape
            )
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = c.text,
                fontSize = 14.sp,
                lineHeight = 20.sp
            ),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    focusManager.clearFocus()
                    onSearch?.invoke()
                },
                onDone = {
                    focusManager.clearFocus()
                    onSearch?.invoke()
                }
            ),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = c.dim,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = if (focused) 3.dp else 0.dp)
                        )
                    }
                    innerTextField()
                }
            }
        )
        if (value.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            Icon(
                painter = painterResource(R.drawable.ic_clear),
                contentDescription = null,
                tint = c.dim,
                modifier = Modifier
                    .size(20.dp)
                    .clickable {
                        onValueChange("")
                        focusManager.clearFocus()
                    }
            )
        }
    }
}

/** 自绘下拉选择控件（与表单输入框等高对齐，带清晰右侧下拉徽章，避免与静态标题混淆） */
@Composable
fun TvhPickerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null
) {
    val c = LocalTvhColors.current
    if (!label.isNullOrEmpty()) {
        Text(
            text = label,
            color = c.dim,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 10.dp, bottom = 5.dp)
        )
    }
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.surfaceAlt)
            .border(0.8.dp, c.line, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(start = 13.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            color = c.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(c.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_down),
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

/** 表单输入框（固定 46dp 垂直居中、跟随主题聚焦边框、一键清除与密码显隐切换） */
@Composable
fun TvhFormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false,
    imeAction: ImeAction = if (isPassword) ImeAction.Done else ImeAction.Next
) {
    val c = LocalTvhColors.current
    val focusManager = LocalFocusManager.current
    var showPass by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }

    Text(
        text = label,
        color = if (focused) c.accent else c.dim,
        fontSize = 12.sp,
        fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier.padding(top = 10.dp, bottom = 5.dp)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (focused) c.accent.copy(alpha = if (c.isDark) 0.12f else 0.08f)
                else c.surfaceAlt
            )
            .border(
                width = if (focused) 1.3.dp else 0.7.dp,
                color = if (focused) c.accent else c.line,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = c.text,
                fontSize = 14.sp,
                lineHeight = 20.sp
            ),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = imeAction
            ),
            keyboardActions = KeyboardActions(
                onDone = { focusManager.clearFocus() }
            ),
            visualTransformation = if (isPassword && !showPass) {
                PasswordVisualTransformation()
            } else {
                VisualTransformation.None
            },
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            color = c.dim.copy(alpha = 0.75f),
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = if (focused) 3.dp else 0.dp)
                        )
                    }
                    innerTextField()
                }
            }
        )
        if (focused && value.isNotEmpty() && !isPassword) {
            Spacer(Modifier.width(6.dp))
            Icon(
                painter = painterResource(R.drawable.ic_clear),
                contentDescription = null,
                tint = c.dim,
                modifier = Modifier
                    .size(18.dp)
                    .clickable { onValueChange("") }
            )
        }
        if (isPassword) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (showPass) tr("隐藏") else tr("显示"),
                color = c.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.accentSoft)
                    .clickable { showPass = !showPass }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    fg: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        color = fg,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    )
}

@Composable
fun MeterBar(
    percent: Int,
    fillColor: Color,
    modifier: Modifier = Modifier
) {
    val c = LocalTvhColors.current
    val p = percent.coerceIn(0, 100) / 100f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(c.surfaceAlt)
    ) {
        if (p > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(p)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(fillColor)
            )
        }
    }
}

/** MD3 胶囊筛选标签：未选暗底柔和，选中带强调色细描边与淡强调底 */
@Composable
fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalTvhColors.current
    val shape = RoundedCornerShape(50)
    Text(
        text = label,
        color = if (selected) c.accent else c.dim,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(shape)
            .background(if (selected) c.accentSoft else c.surfaceAlt)
            .border(
                width = if (selected) 1.dp else 0.6.dp,
                color = if (selected) c.accent else c.line,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.dp)
    )
}

/** 紧凑胶囊选项组（支持多语言长文本自动换行，不挤压左侧标题） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InlineChoicePills(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val sel = idx == selectedIndex
            FilterChipPill(
                label = label,
                selected = sel,
                onClick = { if (idx != selectedIndex) onSelect(idx) }
            )
        }
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    val c = LocalTvhColors.current
    Text(
        text = title,
        color = c.accent,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp)
    )
}

@Composable
fun CardContainer(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalTvhColors.current
    val base = modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(c.card)
        .border(0.6.dp, c.line, RoundedCornerShape(14.dp))
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(horizontal = 12.dp, vertical = 9.dp)
    Column(modifier = base, content = content)
}

@Composable
fun SettingCardGroup(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalTvhColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .border(0.6.dp, c.line, RoundedCornerShape(16.dp)),
        content = content
    )
}

@Composable
fun SettingRow(
    label: String,
    value: String = "",
    showDivider: Boolean = true,
    onClick: () -> Unit
) {
    val c = LocalTvhColors.current
    if (showDivider) {
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            thickness = 0.6.dp,
            color = c.line
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = c.text, fontSize = 14.sp)
            if (value.isNotEmpty()) {
                Text(value, color = c.dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text("›", color = c.dim, fontSize = 18.sp)
    }
}

/** 异步台标图片（加载失败或无台标时显示频道号，防止 LazyColumn 复用错位） */
@Composable
fun PiconImage(
    iconUrl: String?,
    fallbackNumber: Int,
    modifier: Modifier = Modifier
) {
    val c = LocalTvhColors.current
    val path = iconUrl.orEmpty()
    var bmp by remember(path) { mutableStateOf<Bitmap?>(null) }

    DisposableEffect(path) {
        var active = true
        bmp = null
        if (ImageLoader.usable(path)) {
            ImageLoader.get().load(path) { loaded ->
                if (active) bmp = loaded
            }
        }
        onDispose { active = false }
    }

    Box(
        modifier = modifier
            .size(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (c.isDark) Color(0x14FFFFFF) else Color(0x0F000000)),
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(2.dp)
            )
        } else {
            Text(
                text = if (fallbackNumber > 0) fallbackNumber.toString() else "—",
                color = c.dim,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** 通用空状态提示（避免空列表变成大面积黑屏） */
@Composable
fun EmptyStateBox(message: String, modifier: Modifier = Modifier) {
    val c = LocalTvhColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = message, color = c.dim, fontSize = 13.sp)
    }
}

/** 通用时间 / 大小格式化工具（ThreadLocal 保证多线程安全） */
object Formatters {
    private val hm = object : ThreadLocal<java.text.SimpleDateFormat>() {
        override fun initialValue() = java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA)
    }
    private val mdhm = object : ThreadLocal<java.text.SimpleDateFormat>() {
        override fun initialValue() = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA)
    }
    private val ymdhm = object : ThreadLocal<java.text.SimpleDateFormat>() {
        override fun initialValue() = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA)
    }

    fun hm(sec: Long): String = if (sec <= 0) "—" else hm.get()!!.format(java.util.Date(sec * 1000L))
    fun mdhm(sec: Long): String = if (sec <= 0) "—" else mdhm.get()!!.format(java.util.Date(sec * 1000L))
    fun ymdhmMs(ms: Long): String = ymdhm.get()!!.format(java.util.Date(ms))

    fun fmtSize(bytes: Long): String {
        if (bytes <= 0) return "0 MB"
        if (bytes >= 1099511627776L) return String.format(java.util.Locale.US, "%.2f TB", bytes / 1099511627776.0)
        if (bytes >= 1073741824L) return String.format(java.util.Locale.US, "%.2f GB", bytes / 1073741824.0)
        return String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0)
    }

    /** 订阅码率（Bytes/s -> kbps，与 Tvheadend 网页端一致统一按 kbps 显示） */
    fun kbps(bytesPerSec: Double): String {
        if (bytesPerSec <= 0) return "0 kbps"
        val kb = bytesPerSec / 125.0
        return String.format(java.util.Locale.US, "%.0f kbps", kb)
    }

    fun ratePair(inBytesPerSec: Double, outBytesPerSec: Double): String {
        val inKb = (inBytesPerSec.coerceAtLeast(0.0)) / 125.0
        val outKb = (outBytesPerSec.coerceAtLeast(0.0)) / 125.0
        return String.format(java.util.Locale.US, "%.0f/%.0f kbps", inKb, outKb)
    }

    fun sizePair(inBytes: Long, outBytes: Long): String {
        val a = inBytes.coerceAtLeast(0L)
        val b = outBytes.coerceAtLeast(0L)
        return if (a >= 1073741824L || b >= 1073741824L) {
            String.format(java.util.Locale.US, "%.2f/%.2f GB", a / 1073741824.0, b / 1073741824.0)
        } else {
            String.format(java.util.Locale.US, "%.1f/%.1f MB", a / 1048576.0, b / 1048576.0)
        }
    }

    /** 将 bits/sec 格式化为 kbps / Mbps（用于播放器码率等） */
    fun bps(bitsPerSec: Long): String {
        if (bitsPerSec <= 0L) return "0 kbps"
        val kb = bitsPerSec / 1000.0
        if (kb >= 1000.0) return String.format(java.util.Locale.US, "%.2f Mbps", kb / 1000.0)
        return String.format(java.util.Locale.US, "%.0f kbps", kb)
    }

    /** Tvheadend /api/status/inputs 的 bps 字段单位为 bits/sec，与网页端一致统一按 kbps 显示 */
    fun inputKbps(bitsPerSec: Long): String {
        if (bitsPerSec <= 0L) return "0 kbps"
        return String.format(java.util.Locale.US, "%.0f kbps", bitsPerSec / 1000.0)
    }

    fun dur(sec: Long): String {
        val total = sec.coerceAtLeast(0)
        val hh = total / 3600
        val mm = (total % 3600) / 60
        val ss = total % 60
        return if (hh > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", hh, mm, ss)
        else String.format(java.util.Locale.US, "%d:%02d", mm, ss)
    }

    fun shorten(s: String?, n: Int): String {
        val t = s.orEmpty()
        return if (t.length <= n) t else t.substring(0, n - 1) + "…"
    }

    fun priorityName(pri: Int): String = when (pri) {
        0 -> "${tr("重要")} (0)"
        1 -> "${tr("高")} (1)"
        2 -> "${tr("普通")} (2)"
        3 -> "${tr("低")} (3)"
        4 -> "${tr("不重要")} (4)"
        else -> "${tr("默认")} (6)"
    }
}
