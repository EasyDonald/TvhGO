package com.easydonald.tvhgo.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easydonald.tvhgo.AppUpdater
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.Prefs
import com.easydonald.tvhgo.ServerProfile
import com.easydonald.tvhgo.TvhApi
import com.easydonald.tvhgo.ui.components.ConfirmDialog
import com.easydonald.tvhgo.ui.components.FlatActionButton
import com.easydonald.tvhgo.ui.components.Formatters
import com.easydonald.tvhgo.ui.components.InlineChoicePills
import com.easydonald.tvhgo.ui.components.MeterBar
import com.easydonald.tvhgo.ui.components.TvhCenterDialog
import com.easydonald.tvhgo.ui.components.TvhFormField
import com.easydonald.tvhgo.ui.state.TvhAppState
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URI

/** 拆分后的服务器地址各字段 */
private data class ParsedServerUrl(
    val useHttps: Boolean,
    val host: String,
    val port: String,
    val webroot: String
)

private fun parseServerUrl(raw: String, defaultPortIfEmpty: String = "9981"): ParsedServerUrl {
    val s = raw.trim()
    if (s.isEmpty()) return ParsedServerUrl(false, "", defaultPortIfEmpty, "")
    val withScheme = if (s.contains("://")) s else "http://$s"
    return try {
        val uri = URI(withScheme)
        val isHttps = uri.scheme.equals("https", ignoreCase = true)
        val rawHost = (uri.host ?: "").removePrefix("[").removeSuffix("]")
        val portStr = if (uri.port in 1..65535) uri.port.toString() else ""
        val pathStr = (uri.rawPath ?: "").trimEnd('/')
        if (rawHost.isNotEmpty()) {
            ParsedServerUrl(isHttps, rawHost, portStr, pathStr)
        } else {
            ParsedServerUrl(isHttps, s.substringAfter("://").substringBefore("/"), "", "")
        }
    } catch (_: Exception) {
        val isHttps = s.startsWith("https://", ignoreCase = true)
        val noScheme = s.substringAfter("://")
        ParsedServerUrl(isHttps, noScheme, "", "")
    }
}

private fun assembleServerUrl(
    useHttps: Boolean,
    hostRaw: String,
    portRaw: String,
    webrootRaw: String
): Result<String> {
    val hostClean = hostRaw.trim().removePrefix("[").removeSuffix("]")
    if (hostClean.isEmpty()) return Result.failure(IllegalArgumentException(tr("主机地址不能为空")))

    val p = portRaw.trim()
    val portSuffix = if (p.isEmpty()) {
        ""
    } else {
        val num = p.toIntOrNull()
        if (num == null || num !in 1..65535) {
            return Result.failure(IllegalArgumentException(tr("端口号需在 1 ~ 65535 之间")))
        }
        val isDefault = (!useHttps && num == 80) || (useHttps && num == 443)
        if (isDefault) "" else ":$num"
    }

    val formattedHost = if (hostClean.contains(":")) "[$hostClean]" else hostClean
    val pathClean = webrootRaw.trim().trimEnd('/').let {
        when {
            it.isEmpty() -> ""
            it.startsWith("/") -> it
            else -> "/$it"
        }
    }
    val scheme = if (useHttps) "https" else "http"
    val normalized = TvhApi.normalizeBase("$scheme://$formattedHost$portSuffix$pathClean")
    return if (normalized.isEmpty()) {
        Result.failure(IllegalArgumentException(tr("主机地址不能为空")))
    } else {
        Result.success(normalized)
    }
}

/** 首次使用引导弹窗（居中，支持直接手填或局域网同步/导入配置） */
@Composable
fun WelcomeDialog(
    onStartSetup: () -> Unit,
    onOpenSync: () -> Unit,
    onLater: () -> Unit
) {
    val c = LocalTvhColors.current
    val body = buildString {
        append(tr("连接一台 Tvheadend 服务器即可开始使用。")).append("\n\n")
        append(tr("1. 在 Tvheadend 的 Access Entries 中为账号开启 Web interface / Streaming 权限")).append("\n")
        append(tr("2. 选择协议并填写主机、端口与账号密码（支持无密码局域网访问）")).append("\n")
        append(tr("3. 若已有旧设备或备份文件，可直接通过「局域网同步 / 导入」一键迁移全部配置")).append("\n\n")
        append(tr("TvhGO 使用 HTTP/HTTPS API，无需开放 9982 HTSP 端口；也可直接往主机栏粘贴完整 URL 自动拆分。"))
    }
    TvhCenterDialog(
        title = tr("欢迎使用 TvhGO"),
        onDismiss = onLater,
        positiveText = tr("开始配置"),
        onPositive = onStartSetup,
        neutralText = tr("同步/导入"),
        onNeutral = onOpenSync,
        negativeText = tr("稍后"),
        onNegative = onLater
    ) {
        Text(body, color = c.dim, fontSize = 13.sp, lineHeight = 20.sp)
    }
}

/** 新增 / 编辑服务器配置弹窗（拆分协议 / 主机 / 端口 / 路径 + 智能粘贴 + 内联连接测试） */
@Composable
fun ServerProfileEditDialog(
    state: TvhAppState,
    idx: Int,
    firstRun: Boolean,
    onDismiss: () -> Unit
) {
    val c = LocalTvhColors.current
    val scope = rememberCoroutineScope()
    val isNew = idx < 0 || idx >= state.prefs.profiles.size
    val src = remember(idx) { if (isNew) ServerProfile() else state.prefs.profiles[idx] }
    val initialParsed = remember(idx, firstRun) {
        if (isNew || (firstRun && src.server == "http://192.168.1.10:9981")) {
            ParsedServerUrl(useHttps = false, host = "", port = "9981", webroot = "")
        } else {
            parseServerUrl(src.server, defaultPortIfEmpty = "")
        }
    }

    var name by remember(idx) { mutableStateOf(if (isNew) "${tr("配置 ")}${state.prefs.profiles.size + 1}" else src.name) }
    var useHttps by remember(idx) { mutableStateOf(initialParsed.useHttps) }
    var host by remember(idx) { mutableStateOf(initialParsed.host) }
    var port by remember(idx) { mutableStateOf(initialParsed.port) }
    var webroot by remember(idx) { mutableStateOf(initialParsed.webroot) }
    var user by remember(idx) { mutableStateOf(src.user) }
    var pass by remember(idx) { mutableStateOf(src.pass) }

    // null = 隐藏, Pair(statusType: 0=testing, 1=ok, 2=err, message)
    var testBanner by remember(idx) { mutableStateOf<Pair<Int, String>?>(null) }
    val testing = testBanner?.first == 0

    TvhCenterDialog(
        title = if (firstRun) tr("首次使用：填写服务器") else if (isNew) tr("新增配置") else tr("编辑配置"),
        onDismiss = onDismiss,
        positiveText = tr("保存"),
        onPositive = {
            val built = assembleServerUrl(useHttps, host, port, webroot)
            built.onFailure { err ->
                testBanner = 2 to (err.message ?: tr("主机地址不能为空"))
                return@TvhCenterDialog
            }
            val clean = built.getOrThrow()
            onDismiss()
            state.saveServerProfile(if (isNew) -1 else idx, name, clean, user, pass)
        },
        negativeText = tr("取消")
    ) {
        TvhFormField(label = tr("名称"), value = name, onValueChange = { name = it }, placeholder = tr("例如：家里 / 机房"))

        Text(
            text = tr("协议"),
            color = c.dim,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
        )
        InlineChoicePills(
            options = listOf("HTTP", "HTTPS"),
            selectedIndex = if (useHttps) 1 else 0,
            onSelect = { sel ->
                val nextHttps = sel == 1
                if (nextHttps != useHttps) {
                    if (nextHttps && port == "9981") port = "443"
                    else if (!nextHttps && port == "443") port = "9981"
                    useHttps = nextHttps
                }
            }
        )

        TvhFormField(
            label = tr("主机 / IP"),
            value = host,
            onValueChange = { input ->
                val trimmed = input.trim()
                val looksLikeFullUrl = trimmed.contains("://")
                val looksLikePastedHostPort = !looksLikeFullUrl &&
                    (trimmed.length - host.length >= 4) &&
                    trimmed.count { it == ':' } == 1 &&
                    trimmed.substringAfter(':').substringBefore('/').all { it.isDigit() } &&
                    trimmed.substringAfter(':').substringBefore('/').isNotEmpty()
                if (looksLikeFullUrl || looksLikePastedHostPort) {
                    val parsed = parseServerUrl(trimmed, defaultPortIfEmpty = "")
                    if (parsed.host.isNotEmpty()) {
                        if (looksLikeFullUrl) useHttps = parsed.useHttps
                        host = parsed.host
                        if (parsed.port.isNotEmpty() || looksLikeFullUrl) port = parsed.port
                        if (parsed.webroot.isNotEmpty()) webroot = parsed.webroot
                        return@TvhFormField
                    }
                }
                host = input
            },
            placeholder = "192.168.1.10 / example.com",
            keyboardType = KeyboardType.Uri
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(0.42f)) {
                TvhFormField(
                    label = tr("端口"),
                    value = port,
                    onValueChange = { port = it.filter { ch -> ch.isDigit() }.take(5) },
                    placeholder = if (useHttps) "443" else "9981",
                    keyboardType = KeyboardType.Number
                )
            }
            Column(modifier = Modifier.weight(0.58f)) {
                TvhFormField(
                    label = tr("路径（选填）"),
                    value = webroot,
                    onValueChange = { webroot = it },
                    placeholder = "/tvh",
                    keyboardType = KeyboardType.Uri
                )
            }
        }

        TvhFormField(label = tr("用户名"), value = user, onValueChange = { user = it }, placeholder = "admin")
        TvhFormField(label = tr("密码"), value = pass, onValueChange = { pass = it }, isPassword = true, imeAction = ImeAction.Done)

        Spacer(Modifier.height(12.dp))
        FlatActionButton(
            label = if (testing) tr("正在测试连接…") else tr("测试连接"),
            accent = true,
            enabled = !testing,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val built = assembleServerUrl(useHttps, host, port, webroot)
                built.onFailure { err ->
                    testBanner = 2 to (err.message ?: tr("请先填写主机地址"))
                    return@FlatActionButton
                }
                val base = built.getOrThrow()
                testBanner = 0 to tr("正在测试连接…")
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            val si = TvhApi(base, user.trim(), pass, "pass").testConnection()
                            si.name.ifEmpty { "Tvheadend" } + if (si.swVersion.isEmpty()) "" else " ${si.swVersion}"
                        }
                    }
                    testBanner = res.fold(
                        onSuccess = { 1 to "✓ ${tr("连接成功：")}$it" },
                        onFailure = { 2 to "✗ ${tr("连接失败：")}${it.message ?: ""}" }
                    )
                }
            }
        )

        testBanner?.let { (kind, msg) ->
            Spacer(Modifier.height(8.dp))
            val fg = when (kind) { 1 -> c.success; 2 -> c.warn; else -> c.dim }
            val bg = when (kind) { 1 -> c.successSoft; 2 -> c.warnSoft; else -> c.surfaceAlt }
            Text(
                text = msg,
                color = fg,
                fontSize = 11.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(bg)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}

/** 添加 / 编辑外部播放器弹窗（居中） */
@Composable
fun EditPlayerDialog(
    state: TvhAppState,
    idx: Int,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val prefs = state.prefs
    val isNew = idx < 0 || idx >= prefs.players.size
    val src = remember(idx) { if (isNew) Prefs.Player("", "") else prefs.players[idx] }

    var name by remember(idx) { mutableStateOf(src.name) }
    var pkg by remember(idx) { mutableStateOf(src.pkg) }
    var confirmDelete by remember(idx) { mutableStateOf(false) }

    TvhCenterDialog(
        title = if (isNew) tr("添加播放器") else tr("编辑播放器"),
        onDismiss = onDismiss,
        positiveText = tr("保存"),
        onPositive = {
            val pk = pkg.trim()
            if (pk.isEmpty()) {
                state.toast(tr("包名不能为空"))
                return@TvhCenterDialog
            }
            val dupIdx = prefs.players.indexOfFirst { it.pkg == pk }
            if (dupIdx >= 0 && (isNew || dupIdx != idx)) {
                state.toast(tr("该包名已存在"))
                return@TvhCenterDialog
            }
            val nm = name.trim().ifEmpty { pk }
            val oldPkg = if (isNew) null else prefs.players[idx].pkg
            val pl = Prefs.Player(nm, pk)
            if (isNew) prefs.players.add(pl) else prefs.players[idx] = pl
            if (prefs.playerPkg.isNullOrEmpty() || isNew || oldPkg == prefs.playerPkg) {
                prefs.playerPkg = pk
                state.playerPkg = pk
            }
            prefs.save(ctx)
            state.settingsRevision++
            onDismiss()
        },
        negativeText = tr("取消"),
        neutralText = if (isNew) null else tr("删除"),
        destructiveNeutral = true,
        onNeutral = if (isNew) null else {
            { confirmDelete = true }
        }
    ) {
        TvhFormField(label = tr("名称"), value = name, onValueChange = { name = it }, placeholder = tr("例如：VLC / MX Player"))
        TvhFormField(label = tr("包名"), value = pkg, onValueChange = { pkg = it }, placeholder = "org.videolan.vlc", imeAction = ImeAction.Done)
    }

    if (confirmDelete && !isNew) {
        ConfirmDialog(
            title = tr("删除播放器"),
            message = "${tr("确定删除「")}${src.name.ifEmpty { src.pkg }}」？",
            confirmText = tr("删除"),
            destructive = true,
            onConfirm = {
                if (idx in prefs.players.indices) {
                    val removed = prefs.players.removeAt(idx)
                    if (removed.pkg == prefs.playerPkg) {
                        val fallback = prefs.players.firstOrNull()?.pkg ?: Prefs.PLAYER_BUILTIN
                        prefs.playerPkg = fallback
                        state.playerPkg = fallback
                    }
                    prefs.save(ctx)
                    state.settingsRevision++
                }
                onDismiss()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

/** 发现新版本弹窗（支持镜像加速下载 / GitHub 直连下载 / 忽略此版本 / 实时下载进度） */
@Composable
fun AppUpdateDialog(
    state: TvhAppState,
    info: AppUpdater.ReleaseInfo,
    onDismiss: () -> Unit
) {
    val c = LocalTvhColors.current
    val ctx = LocalContext.current
    val pct = state.updateDownloadProgress
    val downloading = pct >= 0

    TvhCenterDialog(
        title = "${tr("发现新版本")} ${info.tagName}",
        onDismiss = { if (!downloading) onDismiss() },
        dismissOnClickOutside = !downloading,
        positiveText = if (downloading) "${tr("下载中")} $pct%" else tr("镜像加速下载"),
        onPositive = {
            if (!downloading) state.downloadAndInstallUpdate(info, useMirror = true)
        },
        neutralText = if (downloading) null else tr("直连下载"),
        onNeutral = if (downloading) null else {
            { state.downloadAndInstallUpdate(info, useMirror = false) }
        },
        negativeText = if (downloading) null else tr("稍后"),
        onNegative = { onDismiss() }
    ) {
        val sizeText = if (info.apkSizeBytes > 0L) "  ·  ${Formatters.fmtSize(info.apkSizeBytes)}" else ""
        Text(
            text = "${tr("当前版本")} v${state.currentAppVersion()}  →  ${info.tagName}$sizeText",
            color = c.accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = info.notes.ifEmpty { tr("修复已知问题并优化使用体验。") },
            color = c.dim,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )

        if (downloading) {
            Spacer(Modifier.height(12.dp))
            MeterBar(percent = pct, fillColor = c.accent)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${tr("正在下载安装包…")} $pct%",
                color = c.dim,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        } else {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FlatActionButton(
                    label = tr("忽略此版本"),
                    accent = false,
                    modifier = Modifier.weight(1f),
                    onClick = { state.ignoreUpdate(info.tagName) }
                )
                FlatActionButton(
                    label = tr("浏览器打开"),
                    accent = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        runCatching {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.htmlUrl)))
                        }
                    }
                )
            }
        }
    }
}

/** 自定义 GitHub 更新加速镜像前缀弹窗 */
@Composable
fun UpdateProxyDialog(
    state: TvhAppState,
    onDismiss: () -> Unit
) {
    val c = LocalTvhColors.current
    var text by remember { mutableStateOf(state.updateProxy) }
    TvhCenterDialog(
        title = tr("更新加速镜像"),
        onDismiss = onDismiss,
        positiveText = tr("保存"),
        onPositive = {
            state.updateProxyPrefix(text)
            onDismiss()
        },
        neutralText = tr("恢复默认"),
        onNeutral = {
            state.updateProxyPrefix("")
            onDismiss()
        },
        negativeText = tr("取消")
    ) {
        Text(
            text = tr("留空时默认先直连 GitHub，失败后自动回退内置加速镜像；你也可以填写自己的代理前缀（例如 https://gh-proxy.com/）。"),
            color = c.dim,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
        TvhFormField(
            label = tr("加速镜像前缀（选填）"),
            value = text,
            onValueChange = { text = it },
            placeholder = "https://gh-proxy.com/",
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Done
        )
    }
}
