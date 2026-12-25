package com.easydonald.tvhgo.ui.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.ImageLoader
import com.easydonald.tvhgo.LanSyncActivity
import com.easydonald.tvhgo.LogActivity
import com.easydonald.tvhgo.ui.components.ActionBottomSheet
import com.easydonald.tvhgo.ui.components.CardContainer
import com.easydonald.tvhgo.ui.components.ConfirmDialog
import com.easydonald.tvhgo.ui.components.Formatters
import com.easydonald.tvhgo.ui.components.InlineChoicePills
import com.easydonald.tvhgo.ui.components.SectionHeader
import com.easydonald.tvhgo.ui.components.SettingCardGroup
import com.easydonald.tvhgo.ui.components.SettingRow
import com.easydonald.tvhgo.ui.components.StatusBadge
import com.easydonald.tvhgo.ui.player.BroadcastCodecDetector
import com.easydonald.tvhgo.ui.state.TvhAppState
import com.easydonald.tvhgo.ui.theme.LiquidGlassToggle
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Material 3 风格设置页：服务器主卡片 + 播放直出控件 + 开关/分段选择器 */
@Composable
fun SettingsScreen(state: TvhAppState) {
    val c = LocalTvhColors.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val rev = state.settingsRevision
    val prefs = state.prefs
    val curProfile = remember(rev) { prefs.cur() }

    var showProfileSwitcher by remember { mutableStateOf(false) }
    var deleteProfileIdx by remember { mutableStateOf<Int?>(null) }
    var showStreamProfileSheet by remember { mutableStateOf(false) }
    var showPlayerSheet by remember { mutableStateOf(false) }
    var showScanPlayers by remember { mutableStateOf(false) }
    var scannedPlayers by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var editPlayerIdx by remember { mutableStateOf<Int?>(null) }
    var showLangSheet by remember { mutableStateOf(false) }
    var showUpdateProxyDialog by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var loadingProfiles by remember { mutableStateOf(false) }

    fun openLog(server: Boolean) {
        val i = Intent(ctx, LogActivity::class.java).apply {
            putExtra(LogActivity.EXTRA_SOURCE, if (server) LogActivity.SOURCE_SERVER else LogActivity.SOURCE_APP)
        }
        ctx.startActivity(i)
    }

    val verDisplay = remember {
        runCatching {
            val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            val vn = pi.versionName.orEmpty()
            val vc = if (android.os.Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
            if (vn.isNotEmpty()) "$vn (b$vc)" else "b$vc"
        }.getOrDefault("")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 128.dp)
    ) {
        // ---- 1. 服务器（MD3 Hero Card + 快捷按钮组） ----
        SectionHeader(tr("服务器"), Modifier.padding(horizontal = 14.dp))
        CardContainer(modifier = Modifier.padding(horizontal = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = curProfile.name.ifEmpty { "Tvheadend" },
                        color = c.text,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${curProfile.user.ifEmpty { "—" }}  ·  profile ${curProfile.profile}",
                        color = c.dim,
                        fontSize = 11.sp
                    )
                }
                StatusBadge(
                    text = "${prefs.profiles.size}${tr(" 个")}",
                    fg = c.accent,
                    bg = c.accentSoft
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TonalActionButton(
                    label = tr("切换"),
                    accent = true,
                    modifier = Modifier.weight(1f),
                    onClick = { showProfileSwitcher = true }
                )
                TonalActionButton(
                    label = tr("编辑"),
                    accent = false,
                    modifier = Modifier.weight(1f),
                    onClick = { state.profileEditTarget = prefs.current to false }
                )
                TonalActionButton(
                    label = "+ ${tr("新增")}",
                    accent = false,
                    modifier = Modifier.weight(1f),
                    onClick = { state.profileEditTarget = -1 to false }
                )
            }
        }

        // ---- 2. 播放（MD3 组合控件 + 内联分段验证切换） ----
        SectionHeader(tr("播放"), Modifier.padding(horizontal = 14.dp))
        SettingCardGroup {
            // 默认串流配置
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !loadingProfiles) {
                        loadingProfiles = true
                        scope.launch {
                            val list = withContext(Dispatchers.IO) { runCatching { state.api.profiles() }.getOrDefault(emptyList()) }
                            loadingProfiles = false
                            if (list.isEmpty()) state.toast(tr("读取 profile 失败，请检查权限"))
                            else {
                                state.streamProfiles = list
                                showStreamProfileSheet = true
                            }
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(tr("默认串流配置"), color = c.text, fontSize = 14.sp)
                    Text(if (loadingProfiles) tr("正在读取…") else "profile", color = c.dim, fontSize = 11.sp)
                }
                StatusBadge(state.streamProfile, c.accent, c.accentSoft)
            }

            // 播放器（整行统一入口：点进去即可选择内置/系统/外部播放器，并支持扫描与增删编辑）
            SettingRow(
                label = tr("播放器"),
                value = if (state.playerPkg.isEmpty()) tr("系统选择器") else prefs.playerName().orEmpty(),
                onClick = { showPlayerSheet = true }
            )

            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.6.dp, color = c.line)

            // 串流验证方式：上下两行布局（标题在上，胶囊选项在下，多语言长文本绝不挤压竖排）
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(tr("串流验证方式"), color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                InlineChoicePills(
                    options = listOf(tr("账号密码"), tr("Auth 令牌")),
                    selectedIndex = state.streamMode,
                    onSelect = { which ->
                        prefs.streamMode = which
                        state.streamMode = which
                        prefs.save(ctx)
                        state.api.setUseToken(which == 1)
                        state.toast(if (which == 1) tr("已切换为 Auth 令牌") else tr("已切换为账号密码"))
                        if (which == 1 && state.api.authToken() == null) state.fetchAuthToken()
                        state.settingsRevision++
                    }
                )

                // 仅在选中 Auth 令牌模式时显示令牌状态条
                if (state.streamMode == 1) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceAlt)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val tok = state.authTokenText
                        Text(
                            text = tok ?: tr("未获取"),
                            color = if (tok != null) c.text else c.dim,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tr("刷新"),
                            color = c.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.accentSoft)
                                .clickable { state.fetchAuthToken() }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.6.dp, color = c.line)

            // 内置播放器反交错开关
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { state.updateDeinterlace(!state.deinterlace) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(tr("反交错"), color = c.text, fontSize = 14.sp)
                    Text(tr("消除 1080i/576i 隔行广电画面拉丝"), color = c.dim, fontSize = 11.sp)
                }
                LiquidGlassToggle(
                    checked = state.deinterlace,
                    onCheckedChange = { state.updateDeinterlace(it) }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.6.dp, color = c.line)

            // 广电音频/视频解码支持状态（透明展示本机 AVS/AVS+/2/3 硬解探测）
            val avsCaps = remember { BroadcastCodecDetector.detect() }
            val avsStatus = remember(avsCaps) {
                val list = avsCaps.supportedLabels
                if (list.isEmpty()) tr("未检测到本机 AVS 硬件解码器（可切外部播放器或转码 profile）")
                else "${tr("本机支持：")}${list.joinToString(" / ")}"
            }
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(tr("广电解码（AVS / AVS+ / 2 / 3 · 音频全软解）"), color = c.text, fontSize = 13.sp)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${tr("音频：MP2 / AC-3 / E-AC-3 / DTS / AAC-LATM")}\n$avsStatus",
                    color = c.dim,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }

        // ---- 3. 频道列表（MD3 Switch + 分段切换） ----
        SectionHeader(tr("频道列表"), Modifier.padding(horizontal = 14.dp))
        SettingCardGroup {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val next = !state.showIcons
                        prefs.showIcons = next
                        state.showIcons = next
                        prefs.save(ctx)
                        state.settingsRevision++
                        if (next) state.loadChannels()
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(tr("频道图标"), color = c.text, fontSize = 14.sp)
                    Text(
                        text = if (state.showIcons) tr("显示台标") else tr("显示频道号"),
                        color = c.dim,
                        fontSize = 11.sp
                    )
                }
                LiquidGlassToggle(
                    checked = state.showIcons,
                    onCheckedChange = { checked ->
                        prefs.showIcons = checked
                        state.showIcons = checked
                        prefs.save(ctx)
                        state.settingsRevision++
                        if (checked) state.loadChannels()
                    }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.6.dp, color = c.line)

            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(tr("显示样式"), color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                InlineChoicePills(
                    options = listOf(tr("列表"), tr("卡片")),
                    selectedIndex = if (state.channelGridMode) 1 else 0,
                    onSelect = { which -> state.updateChannelGridMode(which == 1) }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.6.dp, color = c.line)

            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(tr("副标题显示"), color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                InlineChoicePills(
                    options = listOf(tr("分组"), tr("当前节目")),
                    selectedIndex = state.subtitleMode,
                    onSelect = { which ->
                        prefs.subtitleMode = which
                        state.subtitleMode = which
                        prefs.save(ctx)
                        if (which == 1) state.loadNowPlaying()
                        state.settingsRevision++
                    }
                )
            }
        }

        // ---- 4. 外观（日间 / 夜间 / 跟随系统直选 + Android 12+ 动态取色说明 + 语言） ----
        SectionHeader(tr("外观"), Modifier.padding(horizontal = 14.dp))
        SettingCardGroup {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("深色模式"), color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Text(tr("已自动跟随系统动态配色"), color = c.dim, fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                InlineChoicePills(
                    options = listOf(tr("跟随系统"), tr("夜间"), tr("日间")),
                    selectedIndex = state.themeMode,
                    onSelect = { state.updateTheme(it) }
                )
            }

            SettingRow(
                label = tr("界面语言"),
                value = when (state.langVersion) {
                    1 -> tr("繁体中文")
                    2 -> tr("英语")
                    3 -> tr("日语")
                    else -> tr("简体中文")
                },
                onClick = { showLangSheet = true }
            )
        }

        // ---- 5. 日志与缓存 ----
        SectionHeader(tr("日志"), Modifier.padding(horizontal = 14.dp))
        val il = ImageLoader.get()
        val cacheSummary = remember(rev) {
            "${il.diskCount(ctx)}${tr(" 个 · ")}${Formatters.fmtSize(il.diskBytes(ctx))}" +
                if (il.failCount() > 0) " · ${tr("失败")} ${il.failCount()}" else ""
        }
        CardContainer(modifier = Modifier.padding(horizontal = 14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TonalActionButton(
                    label = tr("Tvheadend 日志"),
                    accent = false,
                    modifier = Modifier.weight(1f),
                    onClick = { openLog(true) }
                )
                TonalActionButton(
                    label = tr("App 日志"),
                    accent = false,
                    modifier = Modifier.weight(1f),
                    onClick = { openLog(false) }
                )
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(thickness = 0.6.dp, color = c.line)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(tr("台标缓存"), color = c.text, fontSize = 14.sp)
                    Text(cacheSummary, color = c.dim, fontSize = 11.sp)
                }
                Text(
                    text = tr("清空"),
                    color = c.warn,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.warnSoft)
                        .clickable { showClearCacheConfirm = true }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                )
            }
        }

        // ---- 6. 其它 ----
        SectionHeader(tr("其它"), Modifier.padding(horizontal = 14.dp))
        SettingCardGroup {
            SettingRow(
                label = tr("数据同步与备份"),
                value = tr("局域网加密同步 · 导入/导出配置文件"),
                showDivider = false,
                onClick = { ctx.startActivity(Intent(ctx, LanSyncActivity::class.java)) }
            )
            SettingRow(
                label = tr("检查更新"),
                value = if (state.checkingUpdate) tr("正在检查新版本…")
                else "${tr("当前版本")} v$verDisplay · GitHub Release",
                onClick = { state.checkForUpdates(manual = true) }
            )
            SettingRow(
                label = tr("更新加速镜像"),
                value = state.updateProxy.ifEmpty { tr("自动（直连优先，失败走内置镜像）") },
                onClick = { showUpdateProxyDialog = true }
            )
            SettingRow(label = tr("打开 Tvheadend 网页后台"), onClick = { state.openWebUi() })
            SettingRow(
                label = tr("关于"),
                value = "TvhGO v$verDisplay · ${ctx.packageName}",
                onClick = { state.openAboutUrl() }
            )
        }
    }

    if (showProfileSwitcher) {
        ProfileSwitcherSheet(
            state = state,
            onRequestDelete = { idx ->
                showProfileSwitcher = false
                deleteProfileIdx = idx
            },
            onDismiss = { showProfileSwitcher = false }
        )
    }

    deleteProfileIdx?.let { idx ->
        val p = prefs.profiles.getOrNull(idx)
        if (p != null) {
            ConfirmDialog(
                title = tr("删除配置"),
                message = "${tr("确定删除「")}${p.name}」？",
                confirmText = tr("删除"),
                onConfirm = { state.deleteProfile(idx) },
                onDismiss = { deleteProfileIdx = null }
            )
        }
    }

    if (showStreamProfileSheet) {
        val labels = state.streamProfiles.map { it[0] }
        val sel = labels.indexOf(prefs.profile)
        ActionBottomSheet(
            title = tr("拉流 profile"),
            items = labels,
            selectedIndex = sel,
            onSelect = { idx ->
                val chosen = state.streamProfiles[idx][0]
                state.updateStreamProfile(chosen)
            },
            onDismiss = { showStreamProfileSheet = false }
        )
    }

    if (showPlayerSheet) {
        UnifiedPlayerSheet(
            state = state,
            onSelectPkg = { chosen ->
                prefs.playerPkg = chosen
                state.playerPkg = chosen
                prefs.save(ctx)
                state.settingsRevision++
                showPlayerSheet = false
            },
            onScan = {
                showPlayerSheet = false
                val found = scanInstalledVideoPlayers(ctx)
                if (found.isEmpty()) {
                    state.toast(tr("未扫描到可用的视频播放器"))
                } else {
                    scannedPlayers = found
                    showScanPlayers = true
                }
            },
            onEdit = { idx ->
                showPlayerSheet = false
                editPlayerIdx = idx
            },
            onDismiss = { showPlayerSheet = false }
        )
    }

    if (showScanPlayers) {
        val existingPkgs = prefs.players.map { it.pkg }.toSet()
        val labels = scannedPlayers.map { (appName, pkg) ->
            val mark = if (pkg in existingPkgs) " ✓" else ""
            "$appName$mark  ·  $pkg"
        }
        ActionBottomSheet(
            title = tr("扫描本机播放器"),
            subtitle = tr("点击即可添加并设为当前播放器"),
            items = labels,
            onSelect = { idx ->
                val (appName, pkg) = scannedPlayers[idx]
                if (prefs.players.none { it.pkg == pkg }) {
                    prefs.players.add(com.easydonald.tvhgo.Prefs.Player(appName, pkg))
                }
                prefs.playerPkg = pkg
                state.playerPkg = pkg
                prefs.save(ctx)
                state.settingsRevision++
                state.toast("${tr("已切换播放器：")}$appName")
            },
            onDismiss = { showScanPlayers = false }
        )
    }

    editPlayerIdx?.let { idx ->
        EditPlayerDialog(
            state = state,
            idx = idx,
            onDismiss = { editPlayerIdx = null }
        )
    }

    if (showLangSheet) {
        ActionBottomSheet(
            title = tr("界面语言"),
            items = listOf(tr("简体中文"), tr("繁体中文"), tr("英语"), tr("日语")),
            selectedIndex = prefs.lang,
            onSelect = { state.updateLanguage(it) },
            onDismiss = { showLangSheet = false }
        )
    }

    if (showUpdateProxyDialog) {
        UpdateProxyDialog(
            state = state,
            onDismiss = { showUpdateProxyDialog = false }
        )
    }

    if (showClearCacheConfirm) {
        ConfirmDialog(
            title = tr("台标缓存"),
            message = tr("清空后下次进入频道页会重新下载台标，确定？"),
            confirmText = tr("清空"),
            destructive = true,
            onConfirm = { state.clearIconCache() },
            onDismiss = { showClearCacheConfirm = false }
        )
    }
}

@Composable
private fun TonalActionButton(
    label: String,
    accent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalTvhColors.current
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (accent) c.accentSoft else c.surfaceAlt)
            .border(
                width = if (accent) 1.dp else 0.6.dp,
                color = if (accent) c.accent else c.line,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (accent) c.accent else c.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileSwitcherSheet(
    state: TvhAppState,
    onRequestDelete: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalTvhColors.current
    val prefs = state.prefs
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.card,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 22.dp)) {
            Text(tr("切换服务器"), color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
            Spacer(Modifier.height(6.dp))
            prefs.profiles.forEachIndexed { idx, sp ->
                val cur = idx == prefs.current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surfaceAlt)
                        .clickable {
                            onDismiss()
                            state.switchProfile(idx)
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = (if (cur) "● " else "○ ") + sp.name,
                            color = if (cur) c.accent else c.text,
                            fontSize = 15.sp,
                            fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal
                        )
                        if (!sp.user.isNullOrEmpty()) {
                            Text(sp.user, color = c.dim, fontSize = 11.sp)
                        }
                    }
                    if (prefs.profiles.size > 1) {
                        Text(
                            text = tr("删除"),
                            color = c.warn,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable { onRequestDelete(idx) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnifiedPlayerSheet(
    state: TvhAppState,
    onSelectPkg: (String) -> Unit,
    onScan: () -> Unit,
    onEdit: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalTvhColors.current
    val prefs = state.prefs
    val curPkg = state.playerPkg

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.card,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 22.dp)) {
            Text(
                text = tr("播放器"),
                color = c.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
            )
            Spacer(Modifier.height(6.dp))

            // 内置播放器
            val builtinSel = curPkg == com.easydonald.tvhgo.Prefs.PLAYER_BUILTIN
            PlayerOptionRow(
                title = tr("内置播放器") + " (Media3)",
                subtitle = tr("支持广电音频软解、反交错、换台抽屉与 PiP"),
                selected = builtinSel,
                onClick = { onSelectPkg(com.easydonald.tvhgo.Prefs.PLAYER_BUILTIN) }
            )

            // 系统选择器
            val sysSel = curPkg.isEmpty()
            PlayerOptionRow(
                title = tr("系统选择器"),
                subtitle = tr("每次播放时由系统选择外部应用"),
                selected = sysSel,
                onClick = { onSelectPkg("") }
            )

            // 已添加的外部播放器（点击选中，右侧「编辑」可修改或删除）
            prefs.players.forEachIndexed { idx, pl ->
                val sel = curPkg == pl.pkg
                PlayerOptionRow(
                    title = pl.name,
                    subtitle = pl.pkg,
                    selected = sel,
                    onClick = { onSelectPkg(pl.pkg) },
                    onEdit = { onEdit(idx) }
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = tr("扫描本机播放器"),
                    color = c.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.accentSoft)
                        .border(0.8.dp, c.accent, RoundedCornerShape(12.dp))
                        .clickable(onClick = onScan)
                        .padding(vertical = 12.dp)
                )
                Text(
                    text = "+ ${tr("手动添加")}",
                    color = c.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surfaceAlt)
                        .border(0.6.dp, c.line, RoundedCornerShape(12.dp))
                        .clickable { onEdit(-1) }
                        .padding(vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun PlayerOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    onEdit: (() -> Unit)? = null
) {
    val c = LocalTvhColors.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(shape)
            .background(if (selected) c.accentSoft else c.surfaceAlt)
            .border(
                width = if (selected) 1.dp else 0.6.dp,
                color = if (selected) c.accent else c.line,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = (if (selected) "✓ " else "") + title,
                color = if (selected) c.accent else c.text,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = c.dim,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onEdit != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = tr("编辑"),
                color = c.dim,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.card)
                    .clickable(onClick = onEdit)
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            )
        }
    }
}

/** 扫描本机已安装且支持视频播放的应用，返回 (应用名, 包名) 列表 */
internal fun scanInstalledVideoPlayers(ctx: Context): List<Pair<String, String>> {
    val pm = ctx.packageManager
    val probe = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse("http://127.0.0.1/stream.ts"), "video/*")
    }
    val resolves = try {
        pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
    } catch (_: Exception) {
        emptyList()
    }
    val seen = LinkedHashMap<String, String>()
    for (ri in resolves) {
        val ai = ri.activityInfo ?: continue
        val pkg = ai.packageName ?: continue
        if (pkg == ctx.packageName || seen.containsKey(pkg)) continue
        val label = runCatching { ri.loadLabel(pm).toString().trim() }.getOrDefault("")
        seen[pkg] = label.ifEmpty { pkg }
    }
    return seen.entries
        .map { (pkg, name) -> name to pkg }
        .sortedBy { it.first.lowercase() }
}
