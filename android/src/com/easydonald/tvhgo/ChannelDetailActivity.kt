package com.easydonald.tvhgo

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.ui.components.ActionBottomSheet
import com.easydonald.tvhgo.ui.components.CardContainer
import com.easydonald.tvhgo.ui.components.ConfirmDialog
import com.easydonald.tvhgo.ui.components.DetailDialog
import com.easydonald.tvhgo.ui.components.FilterChipPill
import com.easydonald.tvhgo.ui.components.FlatActionButton
import com.easydonald.tvhgo.ui.components.FlatIconButton
import com.easydonald.tvhgo.ui.components.Formatters
import com.easydonald.tvhgo.ui.components.MeterBar
import com.easydonald.tvhgo.ui.components.StatusBadge
import com.easydonald.tvhgo.ui.components.TvhSearchBar
import com.easydonald.tvhgo.ui.theme.LocalTvhColors
import com.easydonald.tvhgo.ui.theme.TvhTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** 频道详情页：按天 EPG（7 天）+ 搜索 + 录制 + 追剧规则 + 独立串流配置 */
class ChannelDetailActivity : ComponentActivity() {

    private lateinit var prefs: Prefs
    private lateinit var api: TvhApi
    private var uuid: String = ""
    private var channelName: String = ""
    private var number: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.apply {
            isFocusable = true
            isFocusableInTouchMode = true
            requestFocus()
        }
        prefs = Prefs.load(this)
        I18n.setLang(prefs.lang)
        api = TvhApi.from(prefs)
        uuid = intent.getStringExtra("uuid").orEmpty()
        channelName = intent.getStringExtra("name").orEmpty()
        number = intent.getIntExtra("number", 0)
        if (uuid.isEmpty()) {
            finish()
            return
        }

        setContent {
            TvhTheme(themeMode = prefs.themeMode) {
                ChannelDetailScreen()
            }
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun copy(s: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("tvh", s))
        toast(tr("已复制"))
    }

    private fun ensureTokenBlocking(): Boolean {
        if (prefs.streamMode != 1) return true
        api.setUseToken(true)
        if (!api.authToken().isNullOrEmpty()) return true
        return try {
            api.refreshToken()
            prefs.authToken = api.authToken()
            prefs.authTokenKey = api.accountKey()
            prefs.save(this)
            true
        } catch (e: Exception) {
            AppLog.i("TOKEN", "详情页获取失败：${e.message}")
            false
        }
    }

    private fun startPlayer() {
        api.setUseToken(prefs.streamMode == 1)
        val url = api.streamUrlForUuid(uuid, prefs.profileFor(uuid))
        if (Prefs.PLAYER_BUILTIN == prefs.playerPkg) {
            val i = Intent(this, PlayerActivity::class.java).apply {
                putExtra(PlayerActivity.EXTRA_URL, url)
                putExtra(PlayerActivity.EXTRA_TITLE, channelName)
                putExtra(PlayerActivity.EXTRA_CHANNEL_UUID, uuid)
            }
            startActivity(i)
            return
        }
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(url), "video/*")
            putExtra("title", channelName)
        }
        if (!prefs.playerPkg.isNullOrEmpty()) {
            i.setPackage(prefs.playerPkg)
            try {
                startActivity(i)
                return
            } catch (_: ActivityNotFoundException) {}
        }
        try {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), "video/*"), tr("选择播放器")))
        } catch (_: ActivityNotFoundException) {
            toast(tr("没有可用的播放器"))
        }
    }

    @Composable
    private fun ChannelDetailScreen() {
        val c = LocalTvhColors.current
        val scope = rememberCoroutineScope()
        val dayFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.CHINA) }
        val dayShow = remember { SimpleDateFormat("MM-dd", Locale.CHINA) }

        var loading by remember { mutableStateOf(true) }
        var loadError by remember { mutableStateOf<String?>(null) }
        var reloadTick by remember { mutableStateOf(0) }
        var actionBusy by remember { mutableStateOf(false) }
        var nowSec by remember { mutableStateOf(System.currentTimeMillis() / 1000L) }
        var allEvents by remember { mutableStateOf<List<EpgEvent>>(emptyList()) }
        var booked by remember { mutableStateOf<Set<String>>(emptySet()) }
        var profiles by remember { mutableStateOf<List<Array<String>>>(emptyList()) }
        var currentProfile by remember { mutableStateOf(prefs.profileFor(uuid)) }
        var selectedDay by remember { mutableStateOf("") }
        var searchQuery by remember { mutableStateOf("") }

        LaunchedEffect(Unit) {
            while (true) {
                delay(30_000L)
                nowSec = System.currentTimeMillis() / 1000L
            }
        }

        var showProfileSheet by remember { mutableStateOf(false) }
        var linkDialogUrl by remember { mutableStateOf<String?>(null) }
        var menuEvent by remember { mutableStateOf<EpgEvent?>(null) }
        var detailEvent by remember { mutableStateOf<EpgEvent?>(null) }
        var seriesEvent by remember { mutableStateOf<EpgEvent?>(null) }

        val days = remember(allEvents) {
            allEvents.map { dayFmt.format(Date(it.start * 1000L)) }.distinct()
        }

        val dayEvents = remember(allEvents, selectedDay, searchQuery) {
            val q = searchQuery.trim().lowercase()
            if (q.isNotEmpty()) {
                allEvents.filter { e ->
                    "${e.title} ${e.subtitle} ${e.description}".lowercase().contains(q)
                }
            } else {
                allEvents.filter { dayFmt.format(Date(it.start * 1000L)) == selectedDay }
            }
        }

        fun isBooked(e: EpgEvent): Boolean =
            e.dvrState.isNotEmpty() || e.dvrUuid.isNotEmpty() || booked.contains("${e.start}|${e.title}")

        fun collectChannelBooked(list: List<DvrEntry>): Set<String> =
            list.filter { d ->
                if (d.channelUuid.isNotEmpty()) d.channelUuid == uuid
                else d.channelName == channelName
            }.map { "${it.start}|${it.title}" }.toSet()

        fun triggerPlay() {
            if (actionBusy) return
            if (prefs.streamMode == 1 && api.authToken().isNullOrEmpty()) {
                actionBusy = true
                toast(tr("正在获取 Auth 令牌…"))
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { ensureTokenBlocking() }
                    actionBusy = false
                    if (!ok) toast(tr("无法获取 Auth 令牌，已使用账号密码方式"))
                    startPlayer()
                }
            } else {
                startPlayer()
            }
        }

        fun triggerLink() {
            if (actionBusy) return
            if (prefs.streamMode == 1 && api.authToken().isNullOrEmpty()) {
                actionBusy = true
                toast(tr("正在获取 Auth 令牌…"))
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { ensureTokenBlocking() }
                    actionBusy = false
                    if (!ok) toast(tr("无法获取 Auth 令牌，已使用账号密码方式"))
                    api.setUseToken(prefs.streamMode == 1)
                    linkDialogUrl = api.streamUrlForUuid(uuid, prefs.profileFor(uuid))
                }
            } else {
                api.setUseToken(prefs.streamMode == 1)
                linkDialogUrl = api.streamUrlForUuid(uuid, prefs.profileFor(uuid))
            }
        }

        fun recordEvent(e: EpgEvent) {
            loading = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val cfg = api.dvrConfigUuid()
                        api.recordEventSmart(e, cfg, 6)
                    }
                    loading = false
                    toast((if (TvhApi.isLive(e)) tr("已开始录制：") else tr("已预约录制：")) + e.title)
                    booked = booked + "${e.start}|${e.title}"
                } catch (ex: Exception) {
                    loading = false
                    toast(tr("录制失败：") + (ex.message ?: ""))
                }
            }
        }

        LaunchedEffect(uuid, reloadTick) {
            loading = true
            loadError = null
            try {
                val (evs, profs, bks) = withContext(Dispatchers.IO) {
                    val now = System.currentTimeMillis() / 1000L
                    val e = api.epgChannelWindow(uuid, now - 3600, now + 7 * 24 * 3600L)
                    val p = runCatching { api.profiles() }.getOrDefault(emptyList())
                    val b = runCatching { collectChannelBooked(api.dvrUpcoming()) }.getOrDefault(emptySet())
                    Triple(e, p, b)
                }
                allEvents = evs
                profiles = profs
                booked = bks
                val today = dayFmt.format(Date())
                val dList = evs.map { dayFmt.format(Date(it.start * 1000L)) }.distinct()
                selectedDay = if (dList.contains(today)) today else dList.firstOrNull().orEmpty()
                loading = false
            } catch (e: Exception) {
                loading = false
                loadError = tr("读取失败：") + (e.message ?: "")
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(c.bg)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // 顶栏（扁平圆形操作按钮）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlatIconButton(
                    iconRes = R.drawable.ic_back,
                    contentDescription = tr("返回"),
                    onClick = { finish() },
                    size = 36.dp
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(channelName, color = c.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = (if (number > 0) "${tr("频道 ")}$number  ·  " else "") + currentProfile,
                        color = c.dim,
                        fontSize = 10.sp
                    )
                }
                FlatIconButton(
                    iconRes = R.drawable.ic_tune,
                    contentDescription = tr("串流配置"),
                    onClick = { showProfileSheet = true },
                    size = 34.dp
                )
                Spacer(Modifier.width(6.dp))
                FlatIconButton(
                    iconRes = R.drawable.ic_link,
                    contentDescription = tr("串流链接"),
                    onClick = { triggerLink() },
                    size = 34.dp
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(c.accent)
                        .clickable { triggerPlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(painterResource(R.drawable.ic_play), contentDescription = tr("播放"), tint = c.bg, modifier = Modifier.size(18.dp))
                }
            }

            if (loading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(3.dp), color = c.accent, trackColor = c.surfaceAlt)
            }

            // 按天标签（胶囊筛选芯片）
            if (days.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val today = dayFmt.format(Date())
                    val tomorrow = dayFmt.format(Date(System.currentTimeMillis() + 24 * 3600 * 1000L))
                    days.forEach { d ->
                        val sel = d == selectedDay && searchQuery.isBlank()
                        val dLabel = when (d) {
                            today -> tr("今天")
                            tomorrow -> tr("明天")
                            else -> runCatching { dayShow.format(dayFmt.parse(d)!!) }.getOrDefault(d)
                        }
                        val wk = weekdayLabel(d, dayFmt)
                        FilterChipPill(
                            label = "$dLabel ($wk)",
                            selected = sel,
                            onClick = {
                                searchQuery = ""
                                selectedDay = d
                            }
                        )
                    }
                }
            }

            TvhSearchBar(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = tr("搜索本频道节目"),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            )

            Text(
                text = when {
                    loading && allEvents.isEmpty() -> tr("正在读取节目单…")
                    loadError != null -> loadError!!
                    else -> "${dayEvents.size}${tr(" 个节目 · 点节目可录制/播放")}"
                },
                color = if (loadError != null) c.warn else c.dim,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
            )

            if (dayEvents.isEmpty() && !loading) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = loadError ?: if (allEvents.isEmpty()) tr("暂无节目单") else tr("暂无匹配的节目"),
                        color = if (loadError != null) c.warn else c.dim,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                    if (loadError != null) {
                        Spacer(Modifier.height(12.dp))
                        FlatActionButton(
                            label = tr("重试"),
                            accent = true,
                            onClick = { reloadTick++ }
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                ) {
                items(dayEvents, key = { "${it.eventId}_${it.start}" }) { e ->
                    val now = nowSec
                    val live = e.start <= now && e.stop > now
                    val ended = e.stop in 1..now
                    val done = isBooked(e)
                    CardContainer(
                        modifier = Modifier.padding(bottom = 8.dp),
                        onClick = { menuEvent = e }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${Formatters.hm(e.start)} - ${Formatters.hm(e.stop)}",
                                        color = if (live) c.accent else c.dim,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    if (live) {
                                        Spacer(Modifier.width(6.dp))
                                        StatusBadge(tr("正在播"), c.accent, c.accentSoft)
                                    }
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(e.title, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                if (e.subtitle.isNotEmpty()) {
                                    Text(Formatters.shorten(e.subtitle, 65), color = c.dim, fontSize = 11.sp)
                                }
                                if (live && e.stop > e.start) {
                                    Spacer(Modifier.height(5.dp))
                                    val pct = ((now - e.start) * 100.0 / (e.stop - e.start)).roundToInt()
                                    MeterBar(percent = pct, fillColor = c.accent)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            val canRec = !done && !ended
                            Text(
                                text = when {
                                    done -> tr("已预约")
                                    ended -> "—"
                                    else -> tr("录制")
                                },
                                color = if (canRec) c.accent else c.dim,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (canRec) c.accentSoft else Color.Transparent)
                                    .let { if (canRec) it.border(0.8.dp, c.accent, RoundedCornerShape(50)) else it }
                                    .clickable(enabled = !ended) {
                                        if (done) toast(tr("该节目已预约录制")) else recordEvent(e)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
            }
        }

        if (showProfileSheet) {
            val labels = buildList {
                add("${tr("跟随默认")} (${prefs.profile})")
                addAll(profiles.map { it[0] })
            }
            val sel = if (prefs.channelProfiles[uuid].isNullOrEmpty()) 0
            else (profiles.indexOfFirst { it[0] == currentProfile } + 1).coerceAtLeast(0)
            ActionBottomSheet(
                title = tr("串流配置"),
                items = labels,
                selectedIndex = sel,
                onSelect = { idx ->
                    if (idx == 0) prefs.setProfileFor(uuid, null)
                    else prefs.setProfileFor(uuid, profiles[idx - 1][0])
                    prefs.save(this@ChannelDetailActivity)
                    currentProfile = prefs.profileFor(uuid)
                },
                onDismiss = { showProfileSheet = false }
            )
        }

        linkDialogUrl?.let { url ->
            DetailDialog(
                title = "${tr("串流链接 · ")}$channelName",
                message = url,
                positiveText = tr("复制链接"),
                onPositive = {
                    copy(url)
                    linkDialogUrl = null
                },
                onDismiss = { linkDialogUrl = null }
            )
        }

        menuEvent?.let { e ->
            val live = TvhApi.isLive(e)
            val ended = e.stop > 0 && e.stop <= System.currentTimeMillis() / 1000L
            val recLabel = when {
                isBooked(e) -> tr("已预约录制")
                ended -> tr("节目已结束")
                live -> tr("从当前开始录制")
                else -> tr("录制此节目")
            }
            ActionBottomSheet(
                title = "${Formatters.hm(e.start)} - ${Formatters.hm(e.stop)}\n${e.title}",
                items = listOf(recLabel, tr("自动录制同系列"), tr("播放该频道"), tr("查看详情")),
                onSelect = { idx ->
                    when (idx) {
                        0 -> when {
                            isBooked(e) -> toast(tr("该节目已预约录制"))
                            ended -> toast(tr("节目已结束，无法录制"))
                            else -> recordEvent(e)
                        }
                        1 -> seriesEvent = e
                        2 -> triggerPlay()
                        else -> detailEvent = e
                    }
                },
                onDismiss = { menuEvent = null }
            )
        }

        detailEvent?.let { e ->
            val live = TvhApi.isLive(e)
            val ended = e.stop > 0 && e.stop <= System.currentTimeMillis() / 1000L
            val msg = buildString {
                append("${Formatters.hm(e.start)} - ${Formatters.hm(e.stop)}\n\n")
                append(e.title)
                if (e.subtitle.isNotEmpty()) append("\n${e.subtitle}")
                if (e.description.isNotEmpty()) append("\n\n${e.description}")
            }
            DetailDialog(
                title = tr("节目详情"),
                message = msg,
                positiveText = if (!ended && !isBooked(e)) (if (live) tr("从当前开始录制") else tr("录制此节目")) else null,
                onPositive = {
                    detailEvent = null
                    recordEvent(e)
                },
                neutralText = tr("播放该频道"),
                onNeutral = {
                    detailEvent = null
                    triggerPlay()
                },
                onDismiss = { detailEvent = null }
            )
        }

        seriesEvent?.let { e ->
            ConfirmDialog(
                title = tr("自动录制同系列"),
                message = "${tr("将为频道「")}$channelName${tr("」中标题包含「")}${e.title}${tr("」的节目创建自动录制规则。")}",
                confirmText = tr("创建"),
                onConfirm = {
                    loading = true
                    scope.launch {
                        try {
                            val freshBooked = withContext(Dispatchers.IO) {
                                val cfg = api.dvrConfigUuid()
                                api.createAutorec(e.title, e.title, uuid, cfg, 6, "")
                                runCatching { collectChannelBooked(api.dvrUpcoming()) }.getOrNull()
                            }
                            if (freshBooked != null) booked = freshBooked
                            loading = false
                            toast(tr("已创建自动录制：") + e.title)
                        } catch (ex: Exception) {
                            loading = false
                            toast(tr("创建失败：") + (ex.message ?: ""))
                        }
                    }
                },
                onDismiss = { seriesEvent = null }
            )
        }
    }

    private fun weekdayLabel(d: String, fmt: SimpleDateFormat): String = try {
        val cal = Calendar.getInstance().apply { time = fmt.parse(d)!! }
        when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SUNDAY -> tr("周日")
            Calendar.MONDAY -> tr("周一")
            Calendar.TUESDAY -> tr("周二")
            Calendar.WEDNESDAY -> tr("周三")
            Calendar.THURSDAY -> tr("周四")
            Calendar.FRIDAY -> tr("周五")
            else -> tr("周六")
        }
    } catch (_: Exception) { "" }
}
