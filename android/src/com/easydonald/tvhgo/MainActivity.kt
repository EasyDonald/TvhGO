package com.easydonald.tvhgo

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.ui.channels.ChannelsScreen
import com.easydonald.tvhgo.ui.components.ConfirmDialog
import com.easydonald.tvhgo.ui.components.DetailDialog
import com.easydonald.tvhgo.ui.components.FlatActionButton
import com.easydonald.tvhgo.ui.components.FlatIconButton
import com.easydonald.tvhgo.ui.dvr.DvrScreen
import com.easydonald.tvhgo.ui.epg.EpgScreen
import com.easydonald.tvhgo.ui.settings.AppUpdateDialog
import com.easydonald.tvhgo.ui.settings.ServerProfileEditDialog
import com.easydonald.tvhgo.ui.settings.SettingsScreen
import com.easydonald.tvhgo.ui.settings.WelcomeDialog
import com.easydonald.tvhgo.ui.state.TvhAppState
import com.easydonald.tvhgo.ui.status.StatusScreen
import com.easydonald.tvhgo.ui.theme.LiquidBottomNavBar
import com.easydonald.tvhgo.ui.theme.LocalAppBackdrop
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import com.easydonald.tvhgo.ui.theme.TvhTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/** 应用入口：仅负责生命周期、顶栏、底栏与全局弹窗路由 */
class MainActivity : ComponentActivity() {

    private lateinit var appState: TvhAppState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.apply {
            isFocusable = true
            isFocusableInTouchMode = true
            requestFocus()
        }
        appState = TvhAppState(this, lifecycleScope)

        setContent {
            key(appState.langVersion) {
                TvhTheme(themeMode = appState.themeMode) {
                    TvhAppShell(
                        state = appState,
                        onExit = { finish() }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        appState.onResume()
    }

    override fun onPause() {
        super.onPause()
        appState.onPause()
    }
}

@Composable
private fun TvhAppShell(
    state: TvhAppState,
    onExit: () -> Unit
) {
    val c = LocalTvhColors.current
    val focusManager = LocalFocusManager.current
    val backdrop = rememberLayerBackdrop()
    var showExitConfirm by remember { mutableStateOf(false) }

    BackHandler {
        focusManager.clearFocus()
        when {
            state.currentTab != TvhAppState.TAB_CH -> state.switchTab(TvhAppState.TAB_CH)
            state.channelTagFilter != null -> state.channelTagFilter = null
            state.channelQuery.isNotEmpty() -> state.channelQuery = ""
            else -> showExitConfirm = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
    ) {
        // 1. 被采集的背景层（绝不在其子树内调用 drawBackdrop(backdrop)，避免 RenderNode 递归崩溃）
        Column(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(c.bg)
        ) {
            // 扁平顶栏：标题区与右侧操作区同行排版，绝不重叠
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 14.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TvhGO",
                        color = c.text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = state.profileSubtitle,
                        color = c.dim,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(8.dp))

                when (state.currentTab) {
                    TvhAppState.TAB_DVR -> {
                        FlatActionButton(
                            label = "+ ${tr("新建")}",
                            accent = true,
                            modifier = Modifier.padding(end = 8.dp),
                            onClick = {
                                focusManager.clearFocus()
                                if (state.allChannels.isEmpty()) state.toast(tr("频道列表还没加载完"))
                                else state.showDvrCreateMenu = true
                            }
                        )
                    }
                    TvhAppState.TAB_EPG -> {
                        Row(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surfaceAlt)
                                .border(0.6.dp, c.line, RoundedCornerShape(12.dp))
                                .padding(2.dp)
                        ) {
                            Text(
                                text = tr("时间轴"),
                                color = if (!state.epgListMode) c.accent else c.dim,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (!state.epgListMode) c.card else Color.Transparent)
                                    .clickable {
                                        focusManager.clearFocus()
                                        if (state.epgListMode) state.updateEpgMode(false)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                            Text(
                                text = tr("列表"),
                                color = if (state.epgListMode) c.accent else c.dim,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (state.epgListMode) c.card else Color.Transparent)
                                    .clickable {
                                        focusManager.clearFocus()
                                        if (!state.epgListMode) state.updateEpgMode(true)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    TvhAppState.TAB_STATUS -> {
                        Row(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (state.statusAutoRefresh) c.successSoft else c.surfaceAlt)
                                .border(
                                    width = 0.8.dp,
                                    color = if (state.statusAutoRefresh) c.success else c.line,
                                    shape = RoundedCornerShape(50)
                                )
                                .clickable { state.toggleStatusAutoRefresh() }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (state.statusAutoRefresh) c.success else c.dim)
                            )
                            Text(
                                text = if (state.statusAutoRefresh) tr("1s 实时") else tr("已暂停"),
                                color = if (state.statusAutoRefresh) c.success else c.dim,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }
                }

                if (state.currentTab != TvhAppState.TAB_SET) {
                    FlatIconButton(
                        iconRes = R.drawable.ic_refresh,
                        contentDescription = tr("刷新"),
                        onClick = {
                            focusManager.clearFocus()
                            state.refreshCurrentTab()
                        }
                    )
                }
            }

            // 页面内容通底渲染（滑动时内容从悬浮液态玻璃底栏下方穿过产生实时光学折射）
            Box(modifier = Modifier.weight(1f)) {
                when (state.currentTab) {
                    TvhAppState.TAB_CH -> ChannelsScreen(state)
                    TvhAppState.TAB_DVR -> DvrScreen(state)
                    TvhAppState.TAB_EPG -> EpgScreen(state)
                    TvhAppState.TAB_STATUS -> StatusScreen(state)
                    TvhAppState.TAB_SET -> SettingsScreen(state)
                }
            }
        }

        // 2. 外层液态玻璃悬浮底栏（通透折射胶囊底栏）
        CompositionLocalProvider(LocalAppBackdrop provides backdrop) {
            val tabs = listOf(
                tr("频道") to R.drawable.ic_nav_tv,
                tr("录制") to R.drawable.ic_nav_dvr,
                "EPG" to R.drawable.ic_nav_epg,
                tr("状态") to R.drawable.ic_nav_status,
                tr("设置") to R.drawable.ic_nav_settings
            )
            LiquidBottomNavBar(
                tabs = tabs,
                selectedIndex = state.currentTab,
                onSelect = {
                    focusManager.clearFocus()
                    state.switchTab(it)
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    // 全局居中扁平化弹窗
    if (state.showWelcomeDialog) {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        WelcomeDialog(
            onStartSetup = {
                state.showWelcomeDialog = false
                state.profileEditTarget = 0 to true
            },
            onOpenSync = {
                state.showWelcomeDialog = false
                ctx.startActivity(Intent(ctx, LanSyncActivity::class.java))
            },
            onLater = { state.showWelcomeDialog = false }
        )
    }

    state.profileEditTarget?.let { (idx, firstRun) ->
        ServerProfileEditDialog(
            state = state,
            idx = idx,
            firstRun = firstRun,
            onDismiss = { state.profileEditTarget = null }
        )
    }

    state.streamLinkDialog?.let { (title, url) ->
        DetailDialog(
            title = title,
            message = url,
            positiveText = tr("复制链接"),
            onPositive = {
                state.copy(url)
                state.streamLinkDialog = null
            },
            onDismiss = { state.streamLinkDialog = null }
        )
    }

    state.tokenErrorDialog?.let { err ->
        DetailDialog(
            title = tr("无法获取 Auth 令牌"),
            message = "${tr("该账号无法从服务器读取播放列表：")}\n$err\n\n${tr("可改用「账号密码」方式，或在设置中重试获取令牌。")}",
            onDismiss = { state.tokenErrorDialog = null }
        )
    }

    state.availableUpdate?.let { info ->
        AppUpdateDialog(
            state = state,
            info = info,
            onDismiss = { state.availableUpdate = null }
        )
    }

    if (showExitConfirm) {
        ConfirmDialog(
            title = tr("退出"),
            message = tr("确定要退出应用吗？"),
            confirmText = tr("退出"),
            onConfirm = onExit,
            onDismiss = { showExitConfirm = false }
        )
    }
}
