package com.easydonald.tvhgo

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * GitHub Release 自动更新工具：
 * - 支持直连 GitHub API + 可配置/内置镜像加速前缀自动回退（适配无 CDN 场景）
 * - 流式下载 APK 到应用私有更新目录并回调进度，完成后通过 FileProvider 拉起系统安装器
 */
object AppUpdater {

    const val REPO = "EasyDonald/TvhGO"
    /** 内置 GitHub Pages 静态更新清单路线（国内直连更稳定、无 GitHub API 频率限制） */
    const val PAGES_UPDATE_JSON = "https://easydonald.github.io/TvhGO/update.json"
    private const val LATEST_API = "https://api.github.com/repos/$REPO/releases/latest"
    const val RELEASES_PAGE = "https://github.com/$REPO/releases/latest"

    /** 内置公共 GitHub 加速前缀（仅在直连失败或用户点击镜像下载时作为兜底） */
    val DEFAULT_MIRRORS = listOf(
        "https://gh-proxy.com/",
        "https://ghfast.top/"
    )

    data class ReleaseInfo(
        val tagName: String,
        val versionName: String,
        val notes: String,
        val htmlUrl: String,
        val apkUrl: String,
        val apkSizeBytes: Long
    )

    fun normalizeProxy(raw: String?): String {
        val t = raw.orEmpty().trim()
        if (t.isEmpty()) return ""
        val withScheme = if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
        return if (withScheme.endsWith("/")) withScheme else "$withScheme/"
    }

    fun applyProxy(url: String, proxyPrefix: String): String {
        val p = normalizeProxy(proxyPrefix)
        return if (p.isEmpty()) url else p + url
    }

    /** 检查最新 Release：自定义镜像 -> 内置 github.io 静态清单 -> GitHub API 直连 -> 公共镜像回退 */
    fun checkLatest(customProxy: String): ReleaseInfo {
        val custom = normalizeProxy(customProxy)
        val candidates = buildList {
            if (custom.isNotEmpty()) add(applyProxy(LATEST_API, custom))
            add(PAGES_UPDATE_JSON)
            add(LATEST_API)
            DEFAULT_MIRRORS.forEach { m ->
                val u = applyProxy(LATEST_API, m)
                if (u !in this) add(u)
            }
        }
        var lastErr: Exception? = null
        for (url in candidates) {
            try {
                val jsonText = httpGetText(url, timeoutMs = 6_500)
                val obj = JSONObject(jsonText)
                val tag = obj.optString("tag_name", obj.optString("version", "")).trim()
                if (tag.isEmpty()) continue
                val notes = obj.optString("body", obj.optString("notes", "")).trim()
                val htmlUrl = obj.optString("html_url", RELEASES_PAGE).ifEmpty { RELEASES_PAGE }
                var apkUrl = obj.optString("apk_url", "").trim()
                var apkSize = obj.optLong("apk_size", 0L)
                if (apkUrl.isEmpty()) {
                    val assets = obj.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val a = assets.optJSONObject(i) ?: continue
                            val name = a.optString("name", "").lowercase()
                            if (name.endsWith(".apk")) {
                                apkUrl = a.optString("browser_download_url", "")
                                apkSize = a.optLong("size", 0L)
                                break
                            }
                        }
                    }
                }
                return ReleaseInfo(
                    tagName = tag,
                    versionName = tag.removePrefix("v").removePrefix("V"),
                    notes = notes,
                    htmlUrl = htmlUrl,
                    apkUrl = apkUrl,
                    apkSizeBytes = apkSize
                )
            } catch (e: Exception) {
                lastErr = e
            }
        }
        throw lastErr ?: IllegalStateException("Failed to query GitHub releases")
    }

    /** 比较版本号：remote > local 返回正数 */
    fun compareVersion(remote: String, local: String): Int {
        val r = parseParts(remote)
        val l = parseParts(local)
        val n = maxOf(r.size, l.size)
        for (i in 0 until n) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv.compareTo(lv)
        }
        return 0
    }

    private fun parseParts(v: String): List<Int> {
        val clean = v.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return clean.split(".").map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
    }

    /** 流式下载 APK 到应用私有目录并回调进度 (0..100) */
    fun downloadApk(
        ctx: Context,
        downloadUrl: String,
        tagName: String,
        onProgress: (Int) -> Unit
    ): File {
        val dir = File(ctx.getExternalFilesDir("updates") ?: File(ctx.cacheDir, "updates"), "")
        if (!dir.exists()) dir.mkdirs()
        // 清理旧安装包
        dir.listFiles()?.forEach { if (it.name.endsWith(".apk")) it.delete() }

        val safeTag = tagName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(dir, "TvhGO-$safeTag.apk")
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 10_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "TvhGO-Android")
            }
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            val total = conn.contentLengthLong
            var readTotal = 0L
            var lastPct = -1
            conn.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        readTotal += n
                        if (total > 0L) {
                            val pct = ((readTotal * 100L) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                    output.flush()
                }
            }
            onProgress(100)
            return target
        } finally {
            conn?.disconnect()
        }
    }

    /** 拉起系统 APK 安装器 */
    fun installApk(ctx: Context, apkFile: File) {
        val uri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apkFile)
        } else {
            Uri.fromFile(apkFile)
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            ctx.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            throw IllegalStateException(I18n.tr("未找到系统安装包安装器"))
        }
    }

    private fun httpGetText(url: String, timeoutMs: Int): String {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "TvhGO-Android")
            }
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { br ->
                return br.readText()
            }
        } finally {
            conn?.disconnect()
        }
    }
}
