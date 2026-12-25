package com.easydonald.tvhgo.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import kotlin.math.roundToInt

/** 全局 Backdrop 引用：仅在 layerBackdrop 兄弟悬浮层提供，避免递归录制 */
val LocalAppBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * 液态玻璃修饰符（基于 Kyant0/AndroidLiquidGlass）：
 * - Android 13+：vibrancy + blur + AGSL lens 光学折射（支持景深与色散）+ 高光描边
 * - Android 12：vibrancy + blur + 半透明高光描边
 * - Android < 12 或无 Backdrop 时：高光渐层磨砂玻璃
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    blurRadius: Dp = 8.dp,
    refractionHeight: Dp = 14.dp,
    refractionAmount: Dp = 28.dp,
    depthEffect: Boolean = true,
    chromaticAberration: Boolean = false,
    surfaceTint: Color? = null,
    backdrop: Backdrop? = LocalAppBackdrop.current
): Modifier {
    val c = LocalTvhColors.current
    val tint = surfaceTint ?: if (c.isDark) Color(0x52161A20) else Color(0xA6FFFFFF)
    val rimBrush = Brush.verticalGradient(
        listOf(
            if (c.isDark) Color(0x52FFFFFF) else Color(0xB0FFFFFF),
            if (c.isDark) Color(0x16FFFFFF) else Color(0x38FFFFFF),
            if (c.isDark) Color(0x30FFFFFF) else Color(0x70FFFFFF)
        )
    )

    return if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(blurRadius.toPx())
                    if (refractionHeight > 0.dp && refractionAmount > 0.dp) {
                        lens(
                            refractionHeight = refractionHeight.toPx(),
                            refractionAmount = refractionAmount.toPx(),
                            depthEffect = depthEffect,
                            chromaticAberration = chromaticAberration
                        )
                    }
                },
                onDrawSurface = {
                    drawRect(tint)
                }
            )
            .border(0.85.dp, rimBrush, shape)
    } else {
        val fallbackBg = surfaceTint ?: if (c.isDark) Color(0xEB1A1E24) else Color(0xF5FFFFFF)
        val sheen = Brush.verticalGradient(
            listOf(
                if (c.isDark) Color(0x22FFFFFF) else Color(0x66FFFFFF),
                Color.Transparent
            )
        )
        this
            .clip(shape)
            .background(fallbackBg)
            .background(sheen)
            .border(0.85.dp, rimBrush, shape)
    }
}

/** 可拖动液态玻璃开关（LiquidToggle：支持点击 + 横向拖动 + 按压拉伸玻璃滑块） */
@Composable
fun LiquidGlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalTvhColors.current
    val density = LocalDensity.current
    val trackW = 54.dp
    val trackH = 30.dp
    val travelPx = with(density) { 24.dp.toPx() }

    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(if (checked) 1f else 0f) }

    val targetFraction = if (dragging) dragFraction else if (checked) 1f else 0f
    val animFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "toggle_frac"
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (dragging) 30.dp else 24.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "toggle_w"
    )
    val isVisuallyOn = animFraction >= 0.5f
    val trackColor by animateColorAsState(
        targetValue = if (isVisuallyOn) c.accent.copy(alpha = 0.82f) else (if (c.isDark) Color(0x802E343E) else Color(0x4D6B7280)),
        label = "toggle_track"
    )

    Box(
        modifier = modifier
            .width(trackW)
            .height(trackH)
            .liquidGlass(
                shape = CircleShape,
                blurRadius = 5.dp,
                refractionHeight = 8.dp,
                refractionAmount = 16.dp,
                surfaceTint = trackColor
            )
            .pointerInput(checked) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragging = true
                        dragFraction = if (checked) 1f else 0f
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragFraction = (dragFraction + dragAmount / travelPx).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        val next = dragFraction >= 0.5f
                        dragging = false
                        if (next != checked) onCheckedChange(next)
                    },
                    onDragCancel = { dragging = false }
                )
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val maxOffsetPx = with(density) { (trackW - 6.dp - thumbWidth).toPx().coerceAtLeast(0f) }
        Box(
            modifier = Modifier
                .offset { IntOffset((animFraction * maxOffsetPx).roundToInt(), 0) }
                .width(thumbWidth)
                .height(24.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(0.6.dp, Color(0x33000000), CircleShape)
        )
    }
}

/**
 * 悬浮可拖动液态玻璃胶囊底栏（Kyant LiquidBottomTabs 风格）：
 * - 整条底栏实时折射下方滚动内容
 * - 支持直接横向拖动玻璃透镜胶囊在 5 个 Tab 间滑动切换，拖动时胶囊弹簧放大并带色散镜头折射
 */
@Composable
fun LiquidBottomNavBar(
    tabs: List<Pair<String, Int>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalTvhColors.current
    val count = tabs.size
    if (count == 0) return

    val barShape = RoundedCornerShape(32.dp)
    val barTint = if (c.isDark) Color(0x3A101318) else Color(0x88FFFFFF)
    val lensTint = if (c.isDark) Color(0x28FFFFFF) else Color(0x66FFFFFF)
    val unselectedIconColor = if (c.isDark) Color(0xEBFFFFFF) else Color(0xCC1B1F24)
    val unselectedLabelColor = if (c.isDark) Color(0xB3FFFFFF) else c.dim

    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(selectedIndex.toFloat()) }

    val animPos by animateFloatAsState(
        targetValue = if (dragging) dragPos else selectedIndex.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "nav_pos"
    )
    val lensScaleX by animateFloatAsState(
        targetValue = if (dragging) 1.12f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "nav_sx"
    )
    val lensScaleY by animateFloatAsState(
        targetValue = if (dragging) 1.08f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "nav_sy"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .liquidGlass(
                    shape = barShape,
                    blurRadius = 6.dp,
                    refractionHeight = 18.dp,
                    refractionAmount = 36.dp,
                    depthEffect = true,
                    chromaticAberration = true,
                    surfaceTint = barTint
                )
                .padding(horizontal = 5.dp, vertical = 5.dp)
        ) {
            val density = LocalDensity.current
            val tabW = maxWidth / count
            val tabWPx = with(density) { tabW.toPx() }.coerceAtLeast(1f)

            // 可滑动的独立液态玻璃透镜胶囊（中性通透高光，突出选中态折射）
            Box(
                modifier = Modifier
                    .offset { IntOffset((animPos * tabWPx).roundToInt(), 0) }
                    .width(tabW)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = lensScaleX
                        scaleY = lensScaleY
                    }
                    .liquidGlass(
                        shape = RoundedCornerShape(26.dp),
                        blurRadius = 3.dp,
                        refractionHeight = 16.dp,
                        refractionAmount = 34.dp,
                        depthEffect = true,
                        chromaticAberration = true,
                        surfaceTint = lensTint
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(count, selectedIndex) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                dragging = true
                                dragPos = (offset.x / tabWPx - 0.5f).coerceIn(0f, (count - 1).toFloat())
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragPos = (dragPos + dragAmount / tabWPx).coerceIn(0f, (count - 1).toFloat())
                            },
                            onDragEnd = {
                                val target = dragPos.roundToInt().coerceIn(0, count - 1)
                                dragging = false
                                if (target != selectedIndex) onSelect(target)
                            },
                            onDragCancel = { dragging = false }
                        )
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                val visualSel = if (dragging) dragPos.roundToInt().coerceIn(0, count - 1) else selectedIndex
                tabs.forEachIndexed { idx, (label, iconRes) ->
                    val sel = idx == visualSel
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelect(idx) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = label,
                            tint = if (sel) c.accent else unselectedIconColor,
                            modifier = Modifier.size(21.dp)
                        )
                        Text(
                            text = label,
                            color = if (sel) c.accent else unselectedLabelColor,
                            fontSize = 10.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
