package com.easydonald.tvhgo

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.ui.components.DetailDialog
import com.easydonald.tvhgo.ui.components.FlatActionButton
import com.easydonald.tvhgo.ui.components.TvhCenterDialog
import com.easydonald.tvhgo.ui.components.TvhFormField
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import com.easydonald.tvhgo.ui.theme.TvhTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.cos
import kotlin.math.sin

/** 局域网数据同步与配置备份页（支持附近设备雷达发现、AES-256-GCM 加密传输、手动 IP 直连及 JSON 导入导出） */
class LanSyncActivity : ComponentActivity() {

    companion object {
        /** 标记配置已通过同步/导入更新，MainActivity.onResume 时自动重载 */
        val configUpdated = AtomicBoolean(false)
    }

    private lateinit var prefs: Prefs

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            val json = ConfigBackup.exportJson(prefs)
            contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            toast(tr("配置已导出"))
        } catch (e: Exception) {
            toast("${tr("导出失败：")}${e.message ?: ""}")
        }
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            val json = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                .orEmpty()
            val summary = ConfigBackup.importJson(this, json, prefs)
            configUpdated.set(true)
            toast("${tr("已导入")} ${summary.profilesCount} ${tr("套服务器配置")}")
            finish()
        } catch (e: Exception) {
            toast("${tr("导入失败：")}${e.message ?: ""}")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs.load(this)
        I18n.setLang(prefs.lang)

        setContent {
            TvhTheme(themeMode = 1) {
                LanSyncScreen()
            }
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    @Composable
    private fun LanSyncScreen() {
        val c = LocalTvhColors.current
        val scope = rememberCoroutineScope()

        // 4 位一次性随机配对码（接收方展示，发送方输入后用于 AES-256-GCM 加密）
        val myPin = remember { String.format(Locale.US, "%04d", SecureRandom().nextInt(10000)) }

        var peers by remember { mutableStateOf<List<LanSyncEngine.Peer>>(emptyList()) }
        var localIp by remember { mutableStateOf("—") }
        var localPort by remember { mutableStateOf(0) }
        var showHelp by remember { mutableStateOf(false) }
        var showManualSend by remember { mutableStateOf(false) }
        var sendTarget by remember { mutableStateOf<LanSyncEngine.Peer?>(null) }
        var incoming by remember { mutableStateOf<Triple<String, String, ByteArray>?>(null) }
        var sending by remember { mutableStateOf(false) }

        val engine = remember {
            LanSyncEngine(
                context = this@LanSyncActivity,
                profileCountProvider = { prefs.profiles.size },
                onPeersUpdated = { list -> runOnUiThread { peers = list } },
                onIncomingPayload = { sender, ip, blob ->
                    runOnUiThread { incoming = Triple(sender, ip, blob) }
                }
            )
        }

        DisposableEffect(engine) {
            engine.start()
            localIp = engine.localIpv4()
            localPort = engine.tcpPort
            onDispose { engine.stop() }
        }

        val bgBrush = Brush.radialGradient(
            colors = listOf(Color(0xFF1F162B), Color(0xFF11131B), Color(0xFF0A0B10)),
            radius = 900f
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 顶栏：关闭 × | 数据同步 | 帮助 ?
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0x22FFFFFF))
                            .border(0.6.dp, Color(0x30FFFFFF), CircleShape)
                            .clickable { finish() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_clear),
                            contentDescription = tr("关闭"),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = tr("数据同步"),
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0x22FFFFFF))
                            .border(0.6.dp, Color(0x30FFFFFF), CircleShape)
                            .clickable { showHelp = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_info),
                            contentDescription = tr("说明"),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // 雷达波纹 + 本机图标
                RadarScanner(
                    deviceName = engine.deviceName,
                    localIp = localIp,
                    localPort = localPort,
                    pin = myPin,
                    peerCount = peers.size
                )

                Text(
                    text = if (peers.isEmpty()) tr("正在查找附近的设备…") else "${tr("发现")} ${peers.size} ${tr("台附近设备")}",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = tr("请确认两台设备连接到同一局域网并打开本页面。"),
                    color = Color(0x99FFFFFF),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(14.dp))

                // 附近设备列表
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    peers.forEach { peer ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0x1CFFFFFF))
                                .border(0.8.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                                .clickable(enabled = !sending) { sendTarget = peer }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = peer.name,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${peer.ip}:${peer.tcpPort}  ·  ${peer.profileCount} ${tr("套配置")}",
                                    color = Color(0x99FFFFFF),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Text(
                                text = tr("发送配置"),
                                color = c.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.accentSoft)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // 离线文件备份与手动直连工具行
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlatActionButton(
                        label = tr("导出文件"),
                        accent = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            exportLauncher.launch("TvhGO_backup_$stamp.json")
                        }
                    )
                    FlatActionButton(
                        label = tr("导入文件"),
                        accent = false,
                        modifier = Modifier.weight(1f),
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/*", "*/*")) }
                    )
                    FlatActionButton(
                        label = tr("IP 直连"),
                        accent = true,
                        modifier = Modifier.weight(1f),
                        onClick = { showManualSend = true }
                    )
                }

                Spacer(Modifier.height(12.dp))

                // 底部加密传输标识
                Row(
                    modifier = Modifier.padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_lock),
                        contentDescription = null,
                        tint = Color(0x88FFFFFF),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = tr("仅在局域网内加密传输"),
                        color = Color(0x88FFFFFF),
                        fontSize = 11.sp
                    )
                }
            }
        }

        // 向选中的附近设备发送配置（输入对方屏幕上的 4 位配对码）
        sendTarget?.let { target ->
            var pinInput by remember(target.id) { mutableStateOf("") }
            TvhCenterDialog(
                title = "${tr("发送到")} ${target.name}",
                onDismiss = { sendTarget = null },
                positiveText = if (sending) tr("发送中…") else tr("加密发送"),
                onPositive = {
                    val p = pinInput.trim()
                    if (p.length != 4) {
                        toast(tr("请输入对方屏幕显示的 4 位配对码"))
                        return@TvhCenterDialog
                    }
                    if (!prefs.configured) {
                        toast(tr("本机尚未配置服务器"))
                        return@TvhCenterDialog
                    }
                    sending = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching {
                                val json = ConfigBackup.exportJson(prefs)
                                val enc = ConfigBackup.encrypt(json, p)
                                engine.sendConfig(target.ip, target.tcpPort, enc)
                            }
                        }
                        sending = false
                        sendTarget = null
                        res.fold(
                            onSuccess = { toast(tr("已加密发送，请在对方设备上确认接收")) },
                            onFailure = { toast("${tr("发送失败：")}${it.message ?: ""}") }
                        )
                    }
                },
                negativeText = tr("取消")
            ) {
                Text(
                    text = "${tr("将同步本机全部")} ${prefs.profiles.size} ${tr("套服务器配置、外部播放器、频道置顶与播放偏好。")}",
                    color = c.dim,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
                TvhFormField(
                    label = tr("对方 4 位配对码"),
                    value = pinInput,
                    onValueChange = { if (it.length <= 4) pinInput = it.filter { ch -> ch.isDigit() } },
                    placeholder = "0000",
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                )
            }
        }

        // 手动 IP:端口直连发送（兼容路由器开启 AP 隔离广播场景）
        if (showManualSend) {
            var addrInput by remember { mutableStateOf("") }
            var pinInput by remember { mutableStateOf("") }
            TvhCenterDialog(
                title = tr("手动 IP 直连发送"),
                onDismiss = { showManualSend = false },
                positiveText = if (sending) tr("发送中…") else tr("加密发送"),
                onPositive = {
                    val parts = addrInput.trim().split(":")
                    val ip = parts.getOrNull(0).orEmpty().trim()
                    val port = parts.getOrNull(1)?.toIntOrNull() ?: 0
                    val p = pinInput.trim()
                    if (ip.isEmpty() || port <= 0) {
                        toast(tr("请填写对方显示的 IP:端口"))
                        return@TvhCenterDialog
                    }
                    if (p.length != 4) {
                        toast(tr("请输入对方 4 位配对码"))
                        return@TvhCenterDialog
                    }
                    sending = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching {
                                val json = ConfigBackup.exportJson(prefs)
                                val enc = ConfigBackup.encrypt(json, p)
                                engine.sendConfig(ip, port, enc)
                            }
                        }
                        sending = false
                        showManualSend = false
                        res.fold(
                            onSuccess = { toast(tr("已加密发送，请在对方设备上确认接收")) },
                            onFailure = { toast("${tr("发送失败：")}${it.message ?: ""}") }
                        )
                    }
                },
                negativeText = tr("取消")
            ) {
                TvhFormField(
                    label = tr("目标设备地址 (IP:端口)"),
                    value = addrInput,
                    onValueChange = { addrInput = it },
                    placeholder = "192.168.1.20:45678",
                    keyboardType = KeyboardType.Uri
                )
                TvhFormField(
                    label = tr("对方 4 位配对码"),
                    value = pinInput,
                    onValueChange = { if (it.length <= 4) pinInput = it.filter { ch -> ch.isDigit() } },
                    placeholder = "0000",
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                )
            }
        }

        // 收到局域网配置同步请求
        incoming?.let { (senderName, senderIp, blob) ->
            TvhCenterDialog(
                title = tr("收到配置同步"),
                onDismiss = { incoming = null },
                positiveText = tr("接收并导入"),
                onPositive = {
                    try {
                        val plain = ConfigBackup.decrypt(blob, myPin)
                        val summary = ConfigBackup.importJson(this@LanSyncActivity, plain, prefs)
                        configUpdated.set(true)
                        incoming = null
                        toast("${tr("同步成功：已导入")} ${summary.profilesCount} ${tr("套服务器配置")}")
                        finish()
                    } catch (_: Exception) {
                        incoming = null
                        toast(tr("解密失败：配对码不匹配或数据已损坏"))
                    }
                },
                negativeText = tr("拒绝")
            ) {
                Text(
                    text = "${tr("来自设备：")}$senderName ($senderIp)\n\n${tr("确认接收后将用对方发送的服务器列表、频道置顶、播放器及偏好设置覆盖本机配置。")}",
                    color = c.dim,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
            }
        }

        if (showHelp) {
            DetailDialog(
                title = tr("数据同步说明"),
                message = buildString {
                    append(tr("1. 换机或新设备初次使用时，两台手机连入同一 Wi-Fi 并同时打开「数据同步」。")).append("\n\n")
                    append(tr("2. 在旧设备列表中点击新设备，输入新设备屏幕上显示的 4 位配对码，即可通过 AES-256-GCM 局域网端到端加密传送全部配置。")).append("\n\n")
                    append(tr("3. 若路由器禁用了局域网广播，可点击「IP 直连」填写对方显示的 IP:端口，或使用「导出文件 / 导入文件」离线迁移。"))
                },
                onDismiss = { showHelp = false }
            )
        }
    }
}

@Composable
private fun RadarScanner(
    deviceName: String,
    localIp: String,
    localPort: Int,
    pin: String,
    peerCount: Int
) {
    val c = LocalTvhColors.current
    val inf = rememberInfiniteTransition(label = "radar")
    val pulse by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "radar_pulse"
    )
    val orbit by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
        label = "radar_orbit"
    )

    Box(
        modifier = Modifier
            .size(230.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f - 6.dp.toPx()

            // 3 圈静态同心圆
            listOf(0.45f, 0.72f, 1.0f).forEach { frac ->
                drawCircle(
                    color = Color(0x28FFFFFF),
                    radius = maxR * frac,
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            // 动态扩散脉冲圈
            val pulseR = maxR * (0.28f + 0.72f * pulse)
            drawCircle(
                color = c.accent.copy(alpha = (1f - pulse) * 0.45f),
                radius = pulseR,
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )

            // 轨道光点
            val rad1 = Math.toRadians(orbit.toDouble())
            val rad2 = Math.toRadians((orbit + 145f).toDouble())
            val rad3 = Math.toRadians((orbit + 250f).toDouble())
            drawCircle(
                color = Color(0xFFE86A82),
                radius = 4.dp.toPx(),
                center = Offset(
                    center.x + (maxR * 0.72f * cos(rad1)).toFloat(),
                    center.y + (maxR * 0.72f * sin(rad1)).toFloat()
                )
            )
            drawCircle(
                color = Color(0xFF9C8CFF),
                radius = 4.5.dp.toPx(),
                center = Offset(
                    center.x + (maxR * 1.0f * cos(rad2)).toFloat(),
                    center.y + (maxR * 1.0f * sin(rad2)).toFloat()
                )
            )
            if (peerCount > 0) {
                drawCircle(
                    color = c.success,
                    radius = 5.dp.toPx(),
                    center = Offset(
                        center.x + (maxR * 0.45f * cos(rad3)).toFloat(),
                        center.y + (maxR * 0.45f * sin(rad3)).toFloat()
                    )
                )
            }
        }

        // 中央本机手机卡片
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .height(74.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFF3A4356), Color(0xFF1A1F2B)))
                    )
                    .border(1.2.dp, Color(0x77FFFFFF), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = pin,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${tr("本机")} · $deviceName",
                color = Color(0xCCFFFFFF),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (localPort > 0) "$localIp:$localPort  ·  PIN $pin" else "PIN $pin",
                color = c.accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
