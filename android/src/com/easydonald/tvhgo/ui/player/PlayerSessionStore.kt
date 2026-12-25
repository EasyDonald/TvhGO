package com.easydonald.tvhgo.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.easydonald.tvhgo.Channel
import com.easydonald.tvhgo.EpgEvent

/**
 * 进程内播放会话缓存：为 PlayerActivity 提供频道列表与当前 EPG，
 * 支持播放页内侧滑换台、上下切台与正在播节目进度展示，避免 Intent 传输大数据超限。
 */
object PlayerSessionStore {
    var channels by mutableStateOf<List<Channel>>(emptyList())
        private set

    var nowPlaying by mutableStateOf<Map<String, EpgEvent>>(emptyMap())
        private set

    fun updateChannels(list: List<Channel>) {
        channels = list
    }

    fun updateNowPlaying(map: Map<String, EpgEvent>) {
        nowPlaying = map
    }

    fun clear() {
        channels = emptyList()
        nowPlaying = emptyMap()
    }
}
