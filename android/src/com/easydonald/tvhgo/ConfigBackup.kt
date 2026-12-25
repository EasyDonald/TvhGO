package com.easydonald.tvhgo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * TvhGO 完整配置备份与局域网加密工具：
 * - 序列化/反序列化服务器列表、外部播放器、频道独立 profile、置顶频道及界面/播放偏好
 * - 使用标准 AES-256-GCM（随机 12 字节 IV + SHA-256 派生密钥）实现局域网端到端加密传输
 */
object ConfigBackup {

    private const val FORMAT_TAG = "tvhgo_backup"
    private const val FORMAT_VERSION = 1

    data class ImportSummary(
        val profilesCount: Int,
        val playersCount: Int,
        val favoritesCount: Int
    )

    fun exportJson(prefs: Prefs): String {
        prefs.syncToProfile()
        val root = JSONObject()
        root.put("format", FORMAT_TAG)
        root.put("version", FORMAT_VERSION)
        root.put("exported_at", System.currentTimeMillis())

        val profs = JSONArray()
        for (p in prefs.profiles) {
            profs.put(
                JSONObject().apply {
                    put("name", p.name.orEmpty())
                    put("server", p.server.orEmpty())
                    put("user", p.user.orEmpty())
                    put("pass", p.pass.orEmpty())
                    put("profile", p.profile.orEmpty())
                }
            )
        }
        root.put("profiles", profs)
        root.put("current_profile", prefs.current)
        root.put("profile_chosen", prefs.profileChosen)

        val players = JSONArray()
        for (pl in prefs.players) {
            players.put(
                JSONObject().apply {
                    put("name", pl.name.orEmpty())
                    put("pkg", pl.pkg.orEmpty())
                }
            )
        }
        root.put("players", players)
        root.put("player_pkg", prefs.playerPkg.orEmpty())

        val cp = JSONObject()
        for ((k, v) in prefs.channelProfiles) {
            cp.put(k, v)
        }
        root.put("channel_profiles", cp)

        val favs = JSONArray()
        for (f in prefs.favorites) favs.put(f)
        root.put("favorites", favs)

        root.put("show_icons", prefs.showIcons)
        root.put("subtitle_mode", prefs.subtitleMode)
        root.put("channel_sort", prefs.channelSort)
        root.put("channel_grid_mode", prefs.channelGridMode)
        root.put("deinterlace", prefs.deinterlace)
        root.put("stream_mode", prefs.streamMode)
        root.put("epg_list_mode", prefs.epgListMode)
        root.put("epg_hours", prefs.epgHours)
        root.put("theme_mode", prefs.themeMode)
        root.put("lang", prefs.lang)
        return root.toString(2)
    }

    fun importJson(ctx: Context, rawJson: String, target: Prefs): ImportSummary {
        val root = JSONObject(rawJson)
        if (root.optString("format") != FORMAT_TAG) {
            throw IllegalArgumentException(I18n.tr("无效的 TvhGO 配置文件"))
        }

        val profsArr = root.optJSONArray("profiles")
        val newProfiles = ArrayList<ServerProfile>()
        if (profsArr != null) {
            for (i in 0 until profsArr.length()) {
                val o = profsArr.optJSONObject(i) ?: continue
                val srv = TvhApi.normalizeBase(o.optString("server", ""))
                if (srv.isEmpty()) continue
                newProfiles.add(
                    ServerProfile(
                        o.optString("name", "Tvheadend"),
                        srv,
                        o.optString("user", ""),
                        o.optString("pass", ""),
                        o.optString("profile", "pass").ifEmpty { "pass" }
                    )
                )
            }
        }
        if (newProfiles.isEmpty()) {
            throw IllegalArgumentException(I18n.tr("配置中没有有效的服务器信息"))
        }

        target.profiles.clear()
        target.profiles.addAll(newProfiles)
        val cur = root.optInt("current_profile", 0)
        target.current = cur.coerceIn(0, target.profiles.lastIndex)
        target.profileChosen = root.optBoolean("profile_chosen", false)
        target.configured = true
        target.authToken = ""
        target.authTokenKey = ""

        val playersArr = root.optJSONArray("players")
        if (playersArr != null) {
            val newPlayers = ArrayList<Prefs.Player>()
            for (i in 0 until playersArr.length()) {
                val o = playersArr.optJSONObject(i) ?: continue
                val pkg = o.optString("pkg", "").trim()
                if (pkg.isEmpty()) continue
                val nm = o.optString("name", pkg).trim().ifEmpty { pkg }
                newPlayers.add(Prefs.Player(nm, pkg))
            }
            target.players.clear()
            target.players.addAll(newPlayers)
        }
        if (root.has("player_pkg")) {
            target.playerPkg = root.optString("player_pkg", Prefs.PLAYER_BUILTIN)
        }

        val cpObj = root.optJSONObject("channel_profiles")
        if (cpObj != null) {
            target.channelProfiles.clear()
            val it = cpObj.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = cpObj.optString(k, "")
                if (v.isNotEmpty()) target.channelProfiles[k] = v
            }
        }

        val favArr = root.optJSONArray("favorites")
        if (favArr != null) {
            target.favorites.clear()
            for (i in 0 until favArr.length()) {
                val f = favArr.optString(i, "")
                if (f.isNotEmpty()) target.favorites.add(f)
            }
        }

        if (root.has("show_icons")) target.showIcons = root.optBoolean("show_icons", target.showIcons)
        if (root.has("subtitle_mode")) target.subtitleMode = root.optInt("subtitle_mode", target.subtitleMode)
        if (root.has("channel_sort")) target.channelSort = root.optInt("channel_sort", target.channelSort)
        if (root.has("channel_grid_mode")) target.channelGridMode = root.optBoolean("channel_grid_mode", target.channelGridMode)
        if (root.has("deinterlace")) target.deinterlace = root.optBoolean("deinterlace", target.deinterlace)
        if (root.has("stream_mode")) {
            val sm = root.optInt("stream_mode", 0)
            target.streamMode = if (sm == 1) 1 else 0
        }
        if (root.has("epg_list_mode")) target.epgListMode = root.optBoolean("epg_list_mode", target.epgListMode)
        if (root.has("epg_hours")) {
            val h = root.optInt("epg_hours", 6)
            if (h == 6 || h == 12 || h == 24) target.epgHours = h
        }
        if (root.has("theme_mode")) target.themeMode = root.optInt("theme_mode", target.themeMode).coerceIn(0, 2)
        if (root.has("lang")) target.lang = root.optInt("lang", target.lang).coerceIn(0, 3)

        target.syncFromProfile()
        target.save(ctx)
        return ImportSummary(
            profilesCount = target.profiles.size,
            playersCount = target.players.size,
            favoritesCount = target.favorites.size
        )
    }

    /** AES-256-GCM 加密（输出: 12B IV + 密文含 16B GCM Tag） */
    fun encrypt(plainText: String, pin: String): ByteArray {
        val key = deriveKey(pin)
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val enc = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val out = ByteArrayOutputStream(12 + enc.size)
        DataOutputStream(out).use { dos ->
            dos.write(iv)
            dos.write(enc)
        }
        return out.toByteArray()
    }

    /** AES-256-GCM 解密（配对码错误或密文被篡改时抛出异常） */
    fun decrypt(blob: ByteArray, pin: String): String {
        if (blob.size < 29) throw IllegalArgumentException("Invalid encrypted payload")
        val key = deriveKey(pin)
        val dis = DataInputStream(ByteArrayInputStream(blob))
        val iv = ByteArray(12)
        dis.readFully(iv)
        val enc = ByteArray(blob.size - 12)
        dis.readFully(enc)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(enc), Charsets.UTF_8)
    }

    private fun deriveKey(pin: String): SecretKeySpec {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest("TvhGO-LAN-SYNC-V1:$pin".toByteArray(Charsets.UTF_8))
        return SecretKeySpec(digest, "AES")
    }
}
