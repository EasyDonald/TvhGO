package com.easydonald.tvhgo.ui.state

import android.app.Activity
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.util.Base64
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.easydonald.tvhgo.AppLog
import com.easydonald.tvhgo.AutoRec
import com.easydonald.tvhgo.Channel
import com.easydonald.tvhgo.DvrEntry
import com.easydonald.tvhgo.EpgEvent
import com.easydonald.tvhgo.I18n
import com.easydonald.tvhgo.I18n.tr
import com.easydonald.tvhgo.ImageLoader
import com.easydonald.tvhgo.InputInfo
import com.easydonald.tvhgo.Prefs
import com.easydonald.tvhgo.ServerProfile
import com.easydonald.tvhgo.SubInfo
import com.easydonald.tvhgo.TvhApi
import com.easydonald.tvhgo.ui.player.PlayerSessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 应用全局状态与业务动作（替代原 4500 行 MainActivity 中的状态与逻辑） */
class TvhAppState(
    private val activity: Activity,
    private val scope: CoroutineScope
) {
    companion object {
        const val TAB_CH = 0
        const val TAB_DVR = 1
        const val TAB_EPG = 2
        const val TAB_STATUS = 3
        const val TAB_SET = 4
        const val TAG_FAV = "__fav__"
    }

    var prefs: Prefs = Prefs.load(activity)
        private set
    var api: TvhApi = TvhApi.from(prefs)
        private set

    // 全局 UI 状态
    var currentTab by mutableIntStateOf(TAB_CH)
    var loading by mutableStateOf(false)
    var themeMode by mutableIntStateOf(prefs.themeMode)
    var langVersion by mutableIntStateOf(prefs.lang)
    var settingsRevision by mutableIntStateOf(0)
    var profileSubtitle by mutableStateOf(prefs.cur().name.ifEmpty { "Tvheadend" })

    // 设置页响应式状态（避免 lambda 跳过重组）
    var streamMode by mutableIntStateOf(prefs.streamMode)
    var showIcons by mutableStateOf(prefs.showIcons)
    var subtitleMode by mutableIntStateOf(prefs.subtitleMode)
    var streamProfile by mutableStateOf(prefs.profile)
    var playerPkg by mutableStateOf(prefs.playerPkg.orEmpty())
    var deinterlace by mutableStateOf(prefs.deinterlace)
    var authTokenText by mutableStateOf(api.authToken())

    // 首次引导 / 配置弹窗状态
    var showWelcomeDialog by mutableStateOf(!prefs.configured)
    var profileEditTarget by mutableStateOf<Pair<Int, Boolean>?>(null) // (idx, firstRun)
    var streamLinkDialog by mutableStateOf<Pair<String, String>?>(null) // (title, url)
    var tokenErrorDialog by mutableStateOf<String?>(null)

    // 频道页状态
    var allChannels by mutableStateOf<List<Channel>>(emptyList())
    var tagNames by mutableStateOf<Map<String, String>>(emptyMap())
    var nowPlaying by mutableStateOf<Map<String, EpgEvent>>(emptyMap())
    var channelQuery by mutableStateOf("")
    var channelTagFilter by mutableStateOf<String?>(null)
    var channelSort by mutableIntStateOf(prefs.channelSort)
    var channelGridMode by mutableStateOf(prefs.channelGridMode)
    var channelStatusText by mutableStateOf(if (!prefs.configured) tr("尚未配置服务器") else "")
    var serverInfoBanner by mutableStateOf("")
    var favoritesVersion by mutableIntStateOf(0)

    // EPG 页状态
    var epgLoaded by mutableStateOf(false)
    var epgListMode by mutableStateOf(prefs.epgListMode)
    var epgHours by mutableIntStateOf(prefs.epgHours)
    var epgTagFilter by mutableStateOf<String?>(null)
    var epgOffsetSec by mutableLongStateOf(0L)
    var epgFromSec by mutableLongStateOf(0L)
    var epgToSec by mutableLongStateOf(0L)
    var epgSearchQuery by mutableStateOf("")
    var epgServerSearchActive by mutableStateOf(false)
    var epgAll by mutableStateOf<List<EpgEvent>>(emptyList())
    var epgServerResults by mutableStateOf<List<EpgEvent>>(emptyList())
    var epgStatusText by mutableStateOf(tr("拖动浏览，点节目可播放/录制"))

    // 状态页状态
    var statusLoaded by mutableStateOf(false)
    var statusTab by mutableIntStateOf(0) // 0全部 1订阅 2输入流 3连接
    var statusAutoRefresh by mutableStateOf(true)
    var statusError by mutableStateOf<String?>(null)
    var statusServerInfo by mutableStateOf(TvhApi.ServerInfo())
    var statusSubs by mutableStateOf<List<SubInfo>>(emptyList())
    var statusInputs by mutableStateOf<List<InputInfo>>(emptyList())
    var statusConns by mutableStateOf<List<TvhApi.ConnInfo>>(emptyList())
    private var statusTickerJob: Job? = null
    private var statusBusy = false

    // DVR 页状态
    var dvrLoaded by mutableStateOf(false)
    var dvrTab by mutableIntStateOf(0) // 0待录制 1已完成 2失败 3已移除 4自动录制 5定时录制
    var dvrQuery by mutableStateOf("")
    var showDvrCreateMenu by mutableStateOf(false)
    var dvrEntries by mutableStateOf<List<DvrEntry>>(emptyList())
    var autoRecs by mutableStateOf<List<AutoRec>>(emptyList())
    var dvrConfigs by mutableStateOf<List<Array<String>>>(emptyList())
    var dvrStatusBase by mutableStateOf("")

    // 串流配置缓存
    var streamProfiles by mutableStateOf<List<Array<String>>>(emptyList())

    // 自动更新状态
    var updateProxy by mutableStateOf(prefs.updateProxy.orEmpty())
    var checkingUpdate by mutableStateOf(false)
    var availableUpdate by mutableStateOf<com.easydonald.tvhgo.AppUpdater.ReleaseInfo?>(null)
    var updateDownloadProgress by mutableIntStateOf(-1) // -1=未在下载, 0..100=下载百分比

    private var loadGen = 0
    private var dvrGen = 0
    private var iconGen = 0
    private var iconsPreloadedKey = ""

    init {
        I18n.setLang(prefs.lang)
        AppLog.i("APP", "启动 TvhGO (Compose)，配置：" + prefs.cur().name)
        if (prefs.configured) {
            loadChannels()
        }
        // 启动后静默检查一次新版本（不打扰用户，忽略版本不重复提示）
        checkForUpdates(manual = false)
    }

    fun toast(msg: String) {
        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
    }

    fun copy(text: String) {
        val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("tvh", text))
        toast(tr("已复制"))
    }

    fun switchTab(idx: Int) {
        currentTab = idx
        stopStatusTicker()
        when (idx) {
            TAB_STATUS -> {
                if (!statusLoaded) loadStatus(false)
                startStatusTicker()
            }
            TAB_EPG -> if (!epgLoaded) loadEpg()
            TAB_DVR -> if (!dvrLoaded) loadDvr()
        }
    }

    fun refreshCurrentTab() {
        when (currentTab) {
            TAB_CH -> {
                ImageLoader.get().resetFailures()
                iconsPreloadedKey = ""
                loadChannels()
            }
            TAB_STATUS -> loadStatus(false)
            TAB_EPG -> {
                epgServerSearchActive = false
                loadEpg()
            }
            TAB_DVR -> loadDvr()
        }
    }

    fun onResume() {
        // 若刚通过局域网同步或文件导入更新了全部配置，立即全量重载并刷新频道
        if (com.easydonald.tvhgo.LanSyncActivity.configUpdated.getAndSet(false)) {
            val fresh = Prefs.load(activity)
            prefs.profiles.clear()
            prefs.profiles.addAll(fresh.profiles)
            prefs.current = fresh.current
            prefs.profileChosen = fresh.profileChosen
            prefs.configured = fresh.configured
            prefs.players.clear()
            prefs.players.addAll(fresh.players)
            prefs.playerPkg = fresh.playerPkg
            prefs.channelProfiles.clear()
            prefs.channelProfiles.putAll(fresh.channelProfiles)
            prefs.favorites.clear()
            prefs.favorites.addAll(fresh.favorites)
            prefs.showIcons = fresh.showIcons
            prefs.subtitleMode = fresh.subtitleMode
            prefs.channelSort = fresh.channelSort
            prefs.channelGridMode = fresh.channelGridMode
            prefs.deinterlace = fresh.deinterlace
            prefs.streamMode = fresh.streamMode
            prefs.epgListMode = fresh.epgListMode
            prefs.epgHours = fresh.epgHours
            prefs.themeMode = fresh.themeMode
            prefs.lang = fresh.lang
            prefs.authToken = fresh.authToken
            prefs.authTokenKey = fresh.authTokenKey
            prefs.syncFromProfile()

            I18n.setLang(prefs.lang)
            themeMode = prefs.themeMode
            langVersion = prefs.lang
            streamMode = prefs.streamMode
            showIcons = prefs.showIcons
            subtitleMode = prefs.subtitleMode
            channelSort = prefs.channelSort
            channelGridMode = prefs.channelGridMode
            deinterlace = prefs.deinterlace
            epgListMode = prefs.epgListMode
            epgHours = prefs.epgHours
            playerPkg = prefs.playerPkg.orEmpty()
            showWelcomeDialog = false

            api = TvhApi.from(prefs)
            resetData()
            settingsRevision++
            switchTab(TAB_CH)
            loadChannels()
            return
        }

        // 同步 ChannelDetailActivity / PlayerActivity 可能修改的独立配置
        val latest = Prefs.load(activity)
        prefs.channelProfiles.clear()
        prefs.channelProfiles.putAll(latest.channelProfiles)
        if (prefs.deinterlace != latest.deinterlace) {
            prefs.deinterlace = latest.deinterlace
            deinterlace = latest.deinterlace
        }
        if (!latest.authToken.isNullOrEmpty() && latest.authTokenKey == api.accountKey()) {
            prefs.authToken = latest.authToken
            prefs.authTokenKey = latest.authTokenKey
            api = TvhApi.from(prefs)
            authTokenText = api.authToken()
        }
        if (currentTab == TAB_STATUS && statusAutoRefresh) {
            startStatusTicker()
        }
        if (prefs.subtitleMode == 1 && allChannels.isNotEmpty()) {
            refreshExpiredNowPlaying(System.currentTimeMillis() / 1000L)
        }
    }

    fun onPause() {
        stopStatusTicker()
    }

    fun startStatusTicker() {
        stopStatusTicker()
        if (!statusAutoRefresh) return
        statusTickerJob = scope.launch {
            while (isActive && currentTab == TAB_STATUS && statusAutoRefresh) {
                loadStatus(true)
                delay(1000L)
            }
        }
    }

    fun stopStatusTicker() {
        statusTickerJob?.cancel()
        statusTickerJob = null
    }

    fun toggleStatusAutoRefresh() {
        statusAutoRefresh = !statusAutoRefresh
        if (statusAutoRefresh && currentTab == TAB_STATUS) startStatusTicker()
        else stopStatusTicker()
    }

    fun favKey(channelUuid: String): String = "${prefs.base()}|${prefs.user}|$channelUuid"

    fun isFavorite(c: Channel): Boolean = prefs.favorites.contains(favKey(c.uuid))

    fun toggleFavorite(c: Channel) {
        val key = favKey(c.uuid)
        if (!prefs.favorites.remove(key)) prefs.favorites.add(key)
        prefs.save(activity)
        favoritesVersion++
    }

    fun updateChannelSort(sort: Int) {
        channelSort = sort
        prefs.channelSort = sort
        prefs.save(activity)
    }

    fun updateChannelGridMode(grid: Boolean) {
        channelGridMode = grid
        prefs.channelGridMode = grid
        prefs.save(activity)
        settingsRevision++
    }

    fun updateDeinterlace(enabled: Boolean) {
        deinterlace = enabled
        prefs.deinterlace = enabled
        prefs.save(activity)
        settingsRevision++
    }

    fun updateEpgMode(listMode: Boolean) {
        epgListMode = listMode
        prefs.epgListMode = listMode
        prefs.save(activity)
    }

    fun updateEpgHours(hours: Int) {
        epgHours = hours
        prefs.epgHours = hours
        prefs.save(activity)
        loadEpg()
    }

    fun updateTheme(mode: Int) {
        prefs.themeMode = mode
        prefs.save(activity)
        themeMode = mode
        settingsRevision++
    }

    fun updateStreamProfile(chosen: String) {
        prefs.profile = chosen
        prefs.profileChosen = true
        prefs.save(activity)
        api = TvhApi.from(prefs)
        streamProfile = chosen
        settingsRevision++
    }

    fun updateLanguage(lang: Int) {
        prefs.lang = lang
        I18n.setLang(lang)
        prefs.save(activity)
        langVersion = lang
        channelStatusText = ""
        epgStatusText = ""
        dvrStatusBase = ""
        statusError = null
        settingsRevision++
    }

    fun resetData() {
        stopStatusTicker()
        statusBusy = false
        allChannels = emptyList()
        tagNames = emptyMap()
        nowPlaying = emptyMap()
        PlayerSessionStore.clear()
        channelQuery = ""
        channelTagFilter = null
        epgSearchQuery = ""
        epgTagFilter = null
        epgOffsetSec = 0
        epgServerSearchActive = false
        epgAll = emptyList()
        epgServerResults = emptyList()
        epgLoaded = false
        epgStatusText = ""
        serverInfoBanner = ""
        channelStatusText = ""
        statusLoaded = false
        statusError = null
        statusSubs = emptyList()
        statusInputs = emptyList()
        statusConns = emptyList()
        statusServerInfo = TvhApi.ServerInfo()
        dvrLoaded = false
        dvrQuery = ""
        dvrStatusBase = ""
        dvrEntries = emptyList()
        autoRecs = emptyList()
        dvrConfigs = emptyList()
        streamProfiles = emptyList()
        iconsPreloadedKey = ""
        iconGen++
        loadGen++
        dvrGen++
        loading = false
        profileSubtitle = prefs.cur().name.ifEmpty { "Tvheadend" }
        streamProfile = prefs.profile
        authTokenText = api.authToken()
    }

    // ---------------- 频道加载与操作 ----------------

    fun loadChannels() {
        ImageLoader.get().configure(activity, api.base, prefs.user, prefs.pass)
        val gen = ++loadGen
        loading = true
        channelStatusText = tr("正在连接…")
        AppLog.i("API", "加载频道 ${prefs.base()}")
        scope.launch {
            try {
                val (info, tags, chs, profs) = withContext(Dispatchers.IO) {
                    val i = api.serverInfo()
                    val t = api.tags()
                    val c = api.channels()
                    if (prefs.streamMode == 1 && api.authToken() == null) {
                        runCatching { api.refreshToken() }
                    }
                    val p = runCatching { api.profiles() }.getOrDefault(emptyList())
                    Quad(i, t, c, p)
                }
                if (gen != loadGen) return@launch
                if (prefs.streamMode == 1 && !api.authToken().isNullOrEmpty()) {
                    prefs.authToken = api.authToken()
                    prefs.authTokenKey = api.accountKey()
                    prefs.save(activity)
                    authTokenText = api.authToken()
                }
                streamProfiles = profs
                if (!prefs.profileChosen && profs.isNotEmpty() && profs.none { it[0] == prefs.profile }) {
                    val fallback = profs.firstOrNull { it[0] == "pass" }?.get(0) ?: profs[0][0]
                    prefs.profile = fallback
                    prefs.save(activity)
                    api = TvhApi.from(prefs)
                    streamProfile = fallback
                    settingsRevision++
                }
                AppLog.i("API", "频道加载完成：${chs.size} 个频道 / ${tags.size} 个分组")
                serverInfoBanner = info
                tagNames = tags
                allChannels = chs
                PlayerSessionStore.updateChannels(chs)
                channelStatusText = ""
                loading = false
                epgLoaded = false
                dvrConfigs = emptyList()
                preloadIcons(chs)
                if (prefs.subtitleMode == 1) loadNowPlaying()
            } catch (e: Exception) {
                if (gen != loadGen) return@launch
                AppLog.i("API", "频道加载失败：${e.message}")
                loading = false
                channelStatusText = tr("连接失败：") + (e.message ?: "")
                toast(e.message ?: tr("连接失败："))
            }
        }
    }

    private var lastNowPlayingFetchMs = 0L

    fun loadNowPlaying() {
        val gen = loadGen
        lastNowPlayingFetchMs = android.os.SystemClock.elapsedRealtime()
        scope.launch {
            val evs = withContext(Dispatchers.IO) { runCatching { api.epgNow() }.getOrDefault(emptyList()) }
            if (gen != loadGen) return@launch
            val map = LinkedHashMap<String, EpgEvent>()
            for (e in evs) {
                if (e.channelUuid.isNotEmpty() && e.title.isNotEmpty()) map[e.channelUuid] = e
            }
            if (map.isNotEmpty() || nowPlaying.isEmpty()) {
                nowPlaying = map
                PlayerSessionStore.updateNowPlaying(map)
            }
        }
    }

    /** 检查当前缓存的「正在播出」节目是否已有条目过期（跨整点/节目结束），节流后自动拉取最新 EPG */
    fun refreshExpiredNowPlaying(nowSec: Long) {
        if (prefs.subtitleMode != 1 || nowPlaying.isEmpty()) return
        val hasExpired = nowPlaying.values.any { it.stop in 1..nowSec }
        if (!hasExpired) return
        val nowMs = android.os.SystemClock.elapsedRealtime()
        if (nowMs - lastNowPlayingFetchMs < 45_000L) return
        loadNowPlaying()
    }

    private fun preloadIcons(channels: List<Channel>) {
        if (!prefs.showIcons) return
        val key = "${prefs.base()}#${channels.size}#${prefs.user}"
        if (key == iconsPreloadedKey) return
        iconsPreloadedKey = key
        iconGen++
        val paths = channels.mapNotNull { it.iconUrl }
        if (paths.isEmpty()) return
        ImageLoader.get().preload(paths)
    }

    fun toggleChannelEnabled(c: Channel) {
        val next = !c.enabled
        loading = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { api.setEnabled(c.uuid, next) }
                allChannels = allChannels.map { item ->
                    if (item.uuid == c.uuid) {
                        Channel().apply {
                            uuid = item.uuid
                            name = item.name
                            number = item.number
                            iconUrl = item.iconUrl
                            enabled = next
                            tags.addAll(item.tags)
                        }
                    } else item
                }
                loading = false
                toast((if (next) tr("已启用 ") else tr("已禁用 ")) + c.name)
            } catch (e: Exception) {
                loading = false
                toast(tr("操作失败：") + (e.message ?: ""))
            }
        }
    }

    fun updateChannel(c: Channel, name: String, number: Int) {
        loading = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { api.updateChannel(c.uuid, name, number, c.enabled) }
                loading = false
                toast(tr("已保存"))
                loadChannels()
            } catch (e: Exception) {
                loading = false
                toast(tr("保存失败：") + (e.message ?: ""))
            }
        }
    }

    // ---------------- EPG ----------------

    fun loadEpg() {
        val gen = loadGen
        loading = true
        epgStatusText = tr("正在读取 EPG…")
        val now = System.currentTimeMillis() / 1000L
        val from = now - (now % 1800) - 1800 + epgOffsetSec
        val to = from + epgHours * 3600L
        scope.launch {
            try {
                val evs = withContext(Dispatchers.IO) { api.epgWindow(from, to) }
                if (gen != loadGen) return@launch
                loading = false
                epgLoaded = true
                epgFromSec = from
                epgToSec = to
                epgAll = evs
                epgStatusText = "${evs.size}${tr(" 条 · ")}${com.easydonald.tvhgo.ui.components.Formatters.hm(from)}~${com.easydonald.tvhgo.ui.components.Formatters.hm(to)}"
            } catch (e: Exception) {
                if (gen != loadGen) return@launch
                loading = false
                epgStatusText = tr("EPG 读取失败：") + (e.message ?: "")
            }
        }
    }

    fun runEpgServerSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) {
            toast(tr("请输入节目关键词"))
            return
        }
        if (!epgListMode) updateEpgMode(true)
        loading = true
        epgStatusText = tr("正在全库搜索…")
        scope.launch {
            try {
                val res = withContext(Dispatchers.IO) { api.epgSearch(q, null, 200) }
                loading = false
                epgServerSearchActive = true
                epgServerResults = res
                epgStatusText = "${tr("全库结果 ")}${res.size}${tr(" 条")}"
            } catch (e: Exception) {
                loading = false
                toast(tr("搜索失败：") + (e.message ?: ""))
            }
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
                dvrLoaded = false
            } catch (ex: Exception) {
                loading = false
                toast(tr("录制失败：") + (ex.message ?: ""))
            }
        }
    }

    fun createSeriesAutorec(title: String, channelUuid: String) {
        loading = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val cfg = api.dvrConfigUuid()
                    api.createAutorec(title, title, channelUuid, cfg, 6, "")
                }
                loading = false
                toast(tr("已创建自动录制：") + title)
                dvrLoaded = false
            } catch (ex: Exception) {
                loading = false
                toast(tr("创建失败：") + (ex.message ?: ""))
            }
        }
    }

    // ---------------- 状态页 ----------------

    fun loadStatus(silent: Boolean) {
        if (statusBusy) return
        val gen = loadGen
        statusBusy = true
        if (!silent) {
            loading = true
            statusError = null
        }
        scope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    Quad(api.subscriptions(), api.inputs(), api.connectionsList(), api.serverInfoDetail())
                }
                statusBusy = false
                if (gen != loadGen) return@launch
                loading = false
                statusLoaded = true
                statusError = null
                statusSubs = res.a
                statusInputs = res.b
                statusConns = res.c
                statusServerInfo = res.d
            } catch (e: Exception) {
                statusBusy = false
                if (gen != loadGen) return@launch
                loading = false
                statusError = tr("读取失败：") + (e.message ?: "")
            }
        }
    }

    fun findChannelByName(name: String?): Channel? {
        val want = name?.trim().orEmpty()
        if (want.isEmpty()) return null
        return allChannels.firstOrNull { it.name?.trim() == want }
            ?: allChannels.firstOrNull { want.length >= 2 && it.name?.contains(want) == true }
    }

    fun countUserConnections(username: String?): Int =
        if (username.isNullOrEmpty()) 0 else statusConns.count { it.user == username }

    fun cancelSingleConnection(id: Long) {
        loading = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { api.cancelConnection(id) }
                loading = false
                toast(tr("已断开连接"))
                loadStatus(false)
            } catch (e: Exception) {
                loading = false
                toast(tr("断开失败：") + (e.message ?: ""))
            }
        }
    }

    fun cancelUserConnections(username: String) {
        loading = true
        val targets = statusConns.filter { it.user == username }
        scope.launch {
            val (ok, fail) = withContext(Dispatchers.IO) {
                var o = 0
                var f = 0
                for (c in targets) {
                    try { api.cancelConnection(c.id); o++ } catch (_: Exception) { f++ }
                }
                o to f
            }
            loading = false
            toast("${tr("已断开")} $ok" + if (fail > 0) "，${tr("失败")} $fail" else "")
            loadStatus(false)
        }
    }

    fun cancelAllConnections() {
        loading = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { api.cancelAllConnections() }
                loading = false
                toast(tr("已断开全部连接"))
                loadStatus(false)
            } catch (e: Exception) {
                loading = false
                toast(tr("断开失败：") + (e.message ?: ""))
            }
        }
    }

    // ---------------- DVR ----------------

    fun selectDvrTab(idx: Int) {
        if (dvrTab == idx && dvrLoaded) return
        dvrTab = idx
        dvrEntries = emptyList()
        autoRecs = emptyList()
        loadDvr()
    }

    fun isRecording(d: DvrEntry): Boolean {
        if (d.schedStatus.lowercase().contains("record")) return true
        return d.state.equals("running", ignoreCase = true)
    }

    fun loadDvr() {
        val gen = loadGen
        val myDvrGen = ++dvrGen
        loading = true
        val tab = dvrTab
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val e = when (tab) {
                        0 -> api.dvrUpcoming()
                        1 -> api.dvrFinished()
                        2 -> api.dvrFailed()
                        3 -> api.dvrRemoved()
                        else -> emptyList()
                    }
                    val r = if (tab == 4 || tab == 5) api.autorecs(tab == 5) else emptyList()
                    val c = if (dvrConfigs.isEmpty()) runCatching { api.dvrConfigs() }.getOrDefault(emptyList()) else dvrConfigs
                    val ds = if (tab == 1) runCatching { api.diskSpace() }.getOrNull() else null
                    arrayOf(e, r, c, ds)
                }
                @Suppress("UNCHECKED_CAST")
                val entries = result[0] as List<DvrEntry>
                @Suppress("UNCHECKED_CAST")
                val rules = result[1] as List<AutoRec>
                @Suppress("UNCHECKED_CAST")
                val cfgs = result[2] as List<Array<String>>
                val disk = result[3] as? TvhApi.DiskSpace

                if (gen != loadGen || myDvrGen != dvrGen) return@launch
                loading = false
                dvrLoaded = true
                dvrConfigs = cfgs

                val sortedEntries = if (tab == 0) {
                    entries.sortedWith(compareByDescending<DvrEntry> { isRecording(it) }.thenBy { it.start })
                } else {
                    entries.sortedByDescending { it.start }
                }
                val sortedRules = rules.sortedBy { (it.name.ifEmpty { it.title }).lowercase() }

                dvrEntries = sortedEntries
                autoRecs = sortedRules

                val tabNames = listOf(tr("待录制"), tr("已完成"), tr("失败"), tr("已移除"), tr("自动录制"), tr("定时录制"))
                val extra = when {
                    tab >= 4 -> "  ·  ${sortedRules.size}${tr(" 条规则")}"
                    tab == 1 -> {
                        val total = sortedEntries.sumOf { it.filesize }
                        buildString {
                            append("  ·  ").append(sortedEntries.size).append(tr(" 条"))
                            if (total > 0) {
                                append("  ·  ").append(tr("占用")).append(" ")
                                    .append(com.easydonald.tvhgo.ui.components.Formatters.fmtSize(total))
                            }
                            if (disk != null && disk.totalBytes > 0L) {
                                append("  ·  ").append(tr("总存储")).append(" ")
                                    .append(com.easydonald.tvhgo.ui.components.Formatters.fmtSize(disk.totalBytes))
                                if (disk.freeBytes > 0L) {
                                    append("（").append(tr("可用")).append(" ")
                                        .append(com.easydonald.tvhgo.ui.components.Formatters.fmtSize(disk.freeBytes))
                                        .append("）")
                                }
                            }
                        }
                    }
                    else -> "  ·  ${sortedEntries.size}${tr(" 条")}"
                }
                dvrStatusBase = tabNames.getOrElse(tab) { "" } + extra
            } catch (e: Exception) {
                if (gen != loadGen || myDvrGen != dvrGen) return@launch
                loading = false
                dvrStatusBase = tr("读取失败：") + (e.message ?: "")
            }
        }
    }

    fun dvrAction(kind: Int, uuid: String) {
        loading = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    when (kind) {
                        1 -> api.dvrCancel(uuid)
                        2 -> api.dvrStop(uuid)
                        else -> api.dvrDelete(uuid)
                    }
                }
                loading = false
                toast(tr("操作完成"))
                loadDvr()
            } catch (e: Exception) {
                loading = false
                toast(tr("操作失败：") + (e.message ?: ""))
            }
        }
    }

    fun rerecord(uuid: String) {
        loading = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { api.rerecord(uuid) }
                loading = false
                toast(tr("已安排重新录制"))
                loadDvr()
            } catch (e: Exception) {
                loading = false
                toast(tr("操作失败：") + (e.message ?: ""))
            }
        }
    }

    fun updateDvrEntry(uuid: String, title: String, start: Long, stop: Long, preSec: Int, postSec: Int, enabled: Boolean) {
        loading = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { api.updateEntry(uuid, title, start, stop, preSec, postSec, enabled) }
                loading = false
                toast(tr("已保存"))
                loadDvr()
            } catch (e: Exception) {
                loading = false
                toast(tr("保存失败：") + (e.message ?: ""))
            }
        }
    }

    fun createRecording(start: Long, stop: Long, ch: Channel, title: String, pri: Int, preMin: Int, postMin: Int, cfgUuid: String) {
        loading = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { api.createRecording(start, stop, ch.uuid, ch.name, title, pri, preMin, postMin, cfgUuid) }
                loading = false
                toast(tr("已创建录制：") + title.ifEmpty { ch.name })
                dvrTab = 0
                loadDvr()
            } catch (e: Exception) {
                loading = false
                toast(tr("创建失败：") + (e.message ?: ""))
            }
        }
    }

    fun createAutorec(name: String, title: String, chUuid: String, cfgUuid: String, pri: Int, comment: String) {
        loading = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { api.createAutorec(name, title, chUuid, cfgUuid, pri, comment) }
                loading = false
                toast(tr("已创建自动录制：") + title)
                dvrTab = 4
                loadDvr()
            } catch (e: Exception) {
                loading = false
                toast(tr("创建失败：") + (e.message ?: ""))
            }
        }
    }

    fun createTimerec(name: String, title: String, chUuid: String, startHHMM: String, stopHHMM: String, weekdays: IntArray, cfgUuid: String) {
        loading = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { api.createTimerec(name, title, chUuid, startHHMM, stopHHMM, weekdays, cfgUuid, 6) }
                loading = false
                toast(tr("已创建定时录制"))
                dvrTab = 5
                loadDvr()
            } catch (e: Exception) {
                loading = false
                toast(tr("创建失败：") + (e.message ?: ""))
            }
        }
    }

    fun toggleRuleEnabled(a: AutoRec) {
        val next = !a.enabled
        loading = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { api.setRuleEnabled(a.uuid, next) }
                loading = false
                toast(if (next) tr("已启用") else tr("已停用"))
                loadDvr()
            } catch (e: Exception) {
                loading = false
                toast(tr("操作失败：") + (e.message ?: ""))
            }
        }
    }

    fun deleteRule(a: AutoRec) {
        loading = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { api.dvrDelete(a.uuid) }
                loading = false
                toast(tr("已删除规则"))
                loadDvr()
            } catch (e: Exception) {
                loading = false
                toast(tr("操作失败：") + (e.message ?: ""))
            }
        }
    }

    fun downloadRecording(d: DvrEntry) {
        scope.launch {
            try {
                val ticketUrl = withContext(Dispatchers.IO) {
                    runCatching { api.fetchDvrTicketUrl(d.uuid) }.getOrNull()
                }
                val streamToken = api.authToken()
                val useAuthParam = prefs.streamMode == 1 && !streamToken.isNullOrEmpty()
                val url = ticketUrl ?: if (useAuthParam) {
                    "${api.base}/dvrfile/${d.uuid}?auth=${Uri.encode(streamToken)}"
                } else {
                    "${api.base}/dvrfile/${d.uuid}"
                }
                val dm = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val req = DownloadManager.Request(Uri.parse(url))
                if (ticketUrl == null && !prefs.user.isNullOrEmpty()) {
                    val token = Base64.encodeToString("${prefs.user}:${prefs.pass}".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                    req.addRequestHeader("Authorization", "Basic $token")
                }
                val base = d.title.trim().ifEmpty { "recording" }.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                val fileName = "$base-${d.uuid.take(8)}.ts"
                req.setTitle(base)
                req.setDescription("TvhGO")
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                dm.enqueue(req)
                toast(tr("已开始下载"))
            } catch (e: Exception) {
                toast(tr("下载失败：") + (e.message ?: ""))
            }
        }
    }

    // ---------------- 播放与串流链接 ----------------

    fun playChannel(c: Channel) {
        if (!c.enabled) {
            toast(tr("该频道已禁用，先启用再播放"))
            return
        }
        playUuid(c.uuid, c.name)
    }

    fun playUuid(uuid: String, title: String) {
        api.setUseToken(prefs.streamMode == 1)
        if (prefs.streamMode == 1 && api.authToken().isNullOrEmpty()) {
            toast(tr("正在获取 Auth 令牌…"))
            scope.launch {
                val tok = withContext(Dispatchers.IO) {
                    try {
                        api.refreshToken()
                    } catch (e: Exception) {
                        AppLog.i("TOKEN", "播放前获取失败：${e.message}")
                        null
                    }
                }
                if (!tok.isNullOrEmpty()) {
                    prefs.authToken = tok
                    prefs.authTokenKey = api.accountKey()
                    prefs.save(activity)
                    authTokenText = tok
                    settingsRevision++
                } else {
                    toast(tr("令牌获取失败，已回退账号密码方式"))
                }
                startPlayer(api.streamUrlForUuid(uuid, prefs.profileFor(uuid)), title, channelUuid = uuid)
            }
            return
        }
        startPlayer(api.streamUrlForUuid(uuid, prefs.profileFor(uuid)), title, channelUuid = uuid)
    }

    fun playRecording(d: DvrEntry) {
        scope.launch {
            // 优先通过 /play/ticket/dvrfile/<uuid> 换取一次性 ticket（同时兼容 Digest 与 Basic 认证）
            val ticketUrl = withContext(Dispatchers.IO) {
                runCatching { api.fetchDvrTicketUrl(d.uuid) }.getOrNull()
            }
            if (!ticketUrl.isNullOrEmpty()) {
                startPlayer(ticketUrl, d.title)
                return@launch
            }

            // 回退：尝试获取 auth 令牌，并同时携带 Basic Auth
            val prevUseToken = prefs.streamMode == 1
            if (api.authToken().isNullOrEmpty()) {
                val tok = withContext(Dispatchers.IO) {
                    runCatching { api.refreshToken() }.getOrNull()
                }
                if (!tok.isNullOrEmpty()) {
                    prefs.authToken = tok
                    prefs.authTokenKey = api.accountKey()
                    prefs.save(activity)
                    authTokenText = tok
                    settingsRevision++
                }
            }
            api.setUseToken(!api.authToken().isNullOrEmpty())
            val url = api.recordingUrl(d.uuid)
            api.setUseToken(prevUseToken)
            startPlayer(url, d.title)
        }
    }

    fun startPlayer(url: String, title: String, channelUuid: String? = null) {
        if (Prefs.PLAYER_BUILTIN == prefs.playerPkg) {
            val i = Intent(activity, com.easydonald.tvhgo.PlayerActivity::class.java).apply {
                putExtra(com.easydonald.tvhgo.PlayerActivity.EXTRA_URL, url)
                putExtra(com.easydonald.tvhgo.PlayerActivity.EXTRA_TITLE, title)
                if (!channelUuid.isNullOrEmpty()) {
                    putExtra(com.easydonald.tvhgo.PlayerActivity.EXTRA_CHANNEL_UUID, channelUuid)
                }
            }
            activity.startActivity(i)
            return
        }
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(url), "video/*")
            putExtra("title", title)
        }
        if (!prefs.playerPkg.isNullOrEmpty()) {
            i.setPackage(prefs.playerPkg)
            try {
                activity.startActivity(i)
                return
            } catch (_: ActivityNotFoundException) {
                toast(tr("未找到该播放器，改用系统选择器"))
            }
        }
        val plain = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(url), "video/*")
        }
        try {
            activity.startActivity(Intent.createChooser(plain, tr("选择播放器")))
        } catch (_: ActivityNotFoundException) {
            toast(tr("没有可用的播放器，请先安装 VLC"))
        }
    }

    fun requestStreamLink(c: Channel) {
        api.setUseToken(prefs.streamMode == 1)
        if (prefs.streamMode == 1 && api.authToken().isNullOrEmpty()) {
            toast(tr("正在获取 Auth 令牌…"))
            scope.launch {
                try {
                    val tok = withContext(Dispatchers.IO) { api.refreshToken() }
                    prefs.authToken = tok
                    prefs.authTokenKey = api.accountKey()
                    prefs.save(activity)
                    authTokenText = tok
                    settingsRevision++
                    val url = api.streamUrlForUuid(c.uuid, prefs.profileFor(c.uuid))
                    streamLinkDialog = (tr("串流链接 · ") + c.name) to url
                } catch (e: Exception) {
                    AppLog.i("TOKEN", "复制链接前获取失败：${e.message}")
                    tokenErrorDialog = e.message ?: ""
                }
            }
            return
        }
        val url = api.streamUrlForUuid(c.uuid, prefs.profileFor(c.uuid))
        streamLinkDialog = (tr("串流链接 · ") + c.name) to url
    }

    // ---------------- 服务器配置 / 设置 ----------------

    fun saveServerProfile(idx: Int, name: String, server: String, user: String, pass: String) {
        val isNew = idx < 0 || idx >= prefs.profiles.size
        val cleanUrl = TvhApi.normalizeBase(server)
        val finalName = name.trim().ifEmpty { "${tr("配置 ")}${if (isNew) prefs.profiles.size + 1 else idx + 1}" }
        val affectsCurrent = isNew || idx == prefs.current
        if (isNew) {
            prefs.profiles.add(ServerProfile(finalName, cleanUrl, user.trim(), pass, "pass"))
            prefs.current = prefs.profiles.size - 1
            prefs.syncFromProfile()
            prefs.authToken = null
            prefs.authTokenKey = null
        } else {
            val p = prefs.profiles[idx]
            val credsChanged = p.server != cleanUrl || p.user != user.trim() || p.pass != pass
            p.name = finalName
            p.server = cleanUrl
            p.user = user.trim()
            p.pass = pass
            if (idx == prefs.current) {
                prefs.syncFromProfile()
                if (credsChanged) {
                    prefs.authToken = null
                    prefs.authTokenKey = null
                }
            }
        }
        prefs.configured = true
        prefs.save(activity)
        settingsRevision++
        toast(tr("已保存配置：") + finalName)
        if (affectsCurrent) {
            api = TvhApi.from(prefs)
            resetData()
            switchTab(TAB_CH)
            loadChannels()
        }
    }

    fun switchProfile(idx: Int) {
        if (idx == prefs.current || idx !in prefs.profiles.indices) return
        prefs.switchTo(idx)
        prefs.save(activity)
        api = TvhApi.from(prefs)
        resetData()
        settingsRevision++
        AppLog.i("CONF", "切换到配置：${prefs.cur().name} (${prefs.base()})")
        toast(tr("已切换到配置：") + prefs.cur().name)
        switchTab(TAB_CH)
        loadChannels()
    }

    fun deleteProfile(idx: Int) {
        if (prefs.profiles.size <= 1) {
            toast(tr("至少要保留一套配置"))
            return
        }
        if (idx !in prefs.profiles.indices) return
        val wasCurrent = idx == prefs.current
        prefs.profiles.removeAt(idx)
        if (idx < prefs.current) prefs.current--
        else if (prefs.current >= prefs.profiles.size) prefs.current = prefs.profiles.size - 1
        prefs.syncFromProfile()
        prefs.save(activity)
        settingsRevision++
        toast(tr("已删除，当前配置：") + prefs.cur().name)
        if (wasCurrent) {
            api = TvhApi.from(prefs)
            resetData()
            switchTab(TAB_CH)
            loadChannels()
        }
    }

    fun fetchAuthToken() {
        toast(tr("正在获取 Auth 令牌…"))
        scope.launch {
            try {
                val t = withContext(Dispatchers.IO) { api.refreshToken() }
                prefs.authToken = t
                prefs.authTokenKey = api.accountKey()
                prefs.save(activity)
                authTokenText = t
                settingsRevision++
                toast(tr("已获取令牌"))
            } catch (e: Exception) {
                AppLog.i("TOKEN", "获取失败：${e.message}")
                toast(tr("获取失败：") + (e.message ?: ""))
            }
        }
    }

    fun clearIconCache() {
        ImageLoader.get().clearDisk(activity)
        iconsPreloadedKey = ""
        iconGen++
        AppLog.i("ICON", "已清空台标缓存")
        toast(tr("已清空台标缓存"))
        preloadIcons(allChannels)
        settingsRevision++
    }

    fun openWebUi() {
        try {
            var url = prefs.base()
            if (!prefs.user.isNullOrEmpty()) {
                url = url.replaceFirst("://", "://${Uri.encode(prefs.user)}:${Uri.encode(prefs.pass.orEmpty())}@")
            }
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            toast(tr("没有可用的浏览器"))
        }
    }

    fun openAboutUrl() {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/EasyDonald/TvhGO")))
        } catch (_: Exception) {
            toast(tr("没有可用的浏览器"))
        }
    }

    fun currentAppVersion(): String = runCatching {
        activity.packageManager.getPackageInfo(activity.packageName, 0).versionName.orEmpty()
    }.getOrDefault("2.0.1")

    fun updateProxyPrefix(raw: String) {
        val clean = com.easydonald.tvhgo.AppUpdater.normalizeProxy(raw)
        prefs.updateProxy = clean
        updateProxy = clean
        prefs.save(activity)
        settingsRevision++
    }

    fun ignoreUpdate(tag: String) {
        prefs.ignoredUpdateTag = tag
        prefs.save(activity)
        availableUpdate = null
    }

    fun checkForUpdates(manual: Boolean) {
        if (checkingUpdate) return
        checkingUpdate = true
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching { com.easydonald.tvhgo.AppUpdater.checkLatest(prefs.updateProxy.orEmpty()) }
            }
            checkingUpdate = false
            res.fold(
                onSuccess = { info ->
                    val localVer = currentAppVersion()
                    val hasNew = com.easydonald.tvhgo.AppUpdater.compareVersion(info.versionName, localVer) > 0
                    if (hasNew) {
                        if (manual || info.tagName != prefs.ignoredUpdateTag) {
                            availableUpdate = info
                        }
                    } else if (manual) {
                        toast("${tr("当前已是最新版本")} (v$localVer)")
                    }
                },
                onFailure = { err ->
                    AppLog.i("UPDATE", "检查更新失败：${err.message}")
                    if (manual) toast("${tr("检查更新失败：")}${err.message ?: ""}")
                }
            )
        }
    }

    fun downloadAndInstallUpdate(info: com.easydonald.tvhgo.AppUpdater.ReleaseInfo, useMirror: Boolean) {
        if (updateDownloadProgress >= 0) return
        if (info.apkUrl.isEmpty()) {
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.htmlUrl)))
            } catch (_: Exception) {
                toast(tr("没有可用的浏览器"))
            }
            return
        }
        val isGithubHost = info.apkUrl.contains("github.com/", ignoreCase = true)
        val mirrorPrefix = when {
            !useMirror || !isGithubHost -> ""
            prefs.updateProxy.orEmpty().isNotEmpty() -> prefs.updateProxy.orEmpty()
            else -> com.easydonald.tvhgo.AppUpdater.DEFAULT_MIRRORS.first()
        }
        val finalUrl = com.easydonald.tvhgo.AppUpdater.applyProxy(info.apkUrl, mirrorPrefix)
        updateDownloadProgress = 0
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    com.easydonald.tvhgo.AppUpdater.downloadApk(
                        ctx = activity,
                        downloadUrl = finalUrl,
                        tagName = info.tagName,
                        onProgress = { pct ->
                            activity.runOnUiThread { updateDownloadProgress = pct }
                        }
                    )
                }
            }
            updateDownloadProgress = -1
            res.fold(
                onSuccess = { file ->
                    availableUpdate = null
                    runCatching { com.easydonald.tvhgo.AppUpdater.installApk(activity, file) }
                        .onFailure { toast("${tr("无法拉起安装器：")}${it.message ?: ""}") }
                },
                onFailure = { err ->
                    AppLog.i("UPDATE", "下载更新失败：${err.message}")
                    toast("${tr("下载失败：")}${err.message ?: ""}")
                }
            )
        }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
