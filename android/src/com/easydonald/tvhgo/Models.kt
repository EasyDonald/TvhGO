package com.easydonald.tvhgo

import java.util.Locale
import kotlin.math.roundToInt

/** EPG 节目 */
class EpgEvent {
    @JvmField var eventId: Long = 0
    @JvmField var channelUuid: String = ""
    @JvmField var channelName: String = ""
    @JvmField var channelNumber: String = ""
    @JvmField var start: Long = 0
    @JvmField var stop: Long = 0
    @JvmField var title: String = ""
    @JvmField var subtitle: String = ""
    @JvmField var description: String = ""
    @JvmField var dvrUuid: String = ""
    @JvmField var dvrState: String = ""
}

/** 当前订阅（谁在看什么） */
class SubInfo {
    @JvmField var id: Long = 0
    @JvmField var username: String = ""
    @JvmField var client: String = ""
    @JvmField var channel: String = ""
    @JvmField var service: String = ""
    @JvmField var state: String = ""
    @JvmField var profile: String = ""
    @JvmField var title: String = ""
    @JvmField var descramble: String = ""
    @JvmField var inBps: Double = 0.0
    @JvmField var outBps: Double = 0.0
    @JvmField var start: Long = 0
    @JvmField var errors: Int = 0
    @JvmField var hostname: String = ""
    @JvmField var pids: Int = 0
    @JvmField var pidList: String = ""
    @JvmField var totalIn: Double = 0.0
    @JvmField var totalOut: Double = 0.0
}

/** 输入流 / 调谐器 */
class InputInfo {
    @JvmField var uuid: String = ""
    @JvmField var input: String = ""
    @JvmField var stream: String = ""
    @JvmField var subs: Int = 0
    @JvmField var signal: Int = 0
    @JvmField var snr: Int = 0
    @JvmField var weight: Int = 0
    @JvmField var ber: Int = 0
    @JvmField var unc: Int = 0
    @JvmField var signalScale: Int = 0
    @JvmField var snrScale: Int = 0
    @JvmField var pids: Int = 0
    @JvmField var pidList: String = ""
    @JvmField var bps: Long = 0
    @JvmField var te: Int = 0
    @JvmField var cc: Int = 0
    @JvmField var ecBit: Int = 0
    @JvmField var tcBit: Int = 0
    @JvmField var ecBlock: Int = 0
    @JvmField var tcBlock: Int = 0

    /** 按 Tvheadend signal_scale 格式化信号强度：1=相对百分比，2=dBm，0=未知 */
    fun signalText(): String = when (signalScale) {
        1 -> "${signalPercent()}%"
        2 -> String.format(Locale.US, "%.1f dBm", signal * 0.001)
        else -> if (signal > 0) signal.toString() else "—"
    }

    /** 按 Tvheadend snr_scale 格式化信噪比：1=相对百分比，2=dB，0=未知 */
    fun snrText(): String = when (snrScale) {
        1 -> "${snrPercent()}%"
        2 -> String.format(Locale.US, "%.1f dB", snr * 0.001)
        else -> if (snr > 0) snr.toString() else "—"
    }

    /** 相对百分比（0-100），非百分比刻度时返回 -1 */
    fun signalPercent(): Int {
        if (signalScale != 1) return -1
        return (signal * 100.0 / 65535.0).roundToInt().coerceIn(0, 100)
    }

    fun snrPercent(): Int {
        if (snrScale != 1) return -1
        return (snr * 100.0 / 65535.0).roundToInt().coerceIn(0, 100)
    }
}

/** 录制任务 */
class DvrEntry {
    @JvmField var uuid: String = ""
    @JvmField var start: Long = 0
    @JvmField var stop: Long = 0
    @JvmField var channelUuid: String = ""
    @JvmField var channelName: String = ""
    @JvmField var title: String = ""
    @JvmField var subtitle: String = ""
    @JvmField var description: String = ""
    @JvmField var status: String = ""
    @JvmField var schedStatus: String = ""
    @JvmField var filename: String = ""
    @JvmField var configName: String = ""
    @JvmField var filesize: Long = 0
    @JvmField var errors: Int = 0
    @JvmField var dataErrors: Int = 0
    @JvmField var startReal: Long = 0
    @JvmField var stopReal: Long = 0
    @JvmField var playcount: Int = 0
    @JvmField var finished: Boolean = false
    @JvmField var autorec: String = ""
    @JvmField var pri: Int = 0
    @JvmField var startExtra: Int = 0
    @JvmField var stopExtra: Int = 0
    @JvmField var enabled: Boolean = true
    @JvmField var state: String = ""
    @JvmField var owner: String = ""
    @JvmField var creator: String = ""
}

/** 自动录制 / 定时录制规则 */
class AutoRec {
    @JvmField var uuid: String = ""
    @JvmField var enabled: Boolean = true
    @JvmField var name: String = ""
    @JvmField var title: String = ""
    @JvmField var channel: String = ""
    @JvmField var channelName: String = ""
    @JvmField var comment: String = ""
    @JvmField var directory: String = ""
    @JvmField var start: Long = 0
    @JvmField var stop: Long = 0
    @JvmField var pri: Int = 0
    @JvmField var daysOfWeek: String = ""
    @JvmField var timerec: Boolean = false
    @JvmField var owner: String = ""
    @JvmField var creator: String = ""
}
