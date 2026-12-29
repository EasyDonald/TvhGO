package com.easydonald.tvhgo.ui.player

import android.media.MediaCodecList
import android.util.SparseArray
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.ElementaryStreamReader
import androidx.media3.extractor.ts.PesReader
import androidx.media3.extractor.ts.TsPayloadReader
import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * 广电 AVS / AVS+ / AVS2 / AVS3 视频解码器探测与 MPEG-TS 解复用扩展：
 * - 探测本机 MediaCodecList 注册的 AVS / AVS+ / AVS2 / AVS3 硬件或系统解码器
 * - 扩展 Media3 DefaultTsPayloadReaderFactory，识别中国广电 MPEG-TS 规范的 stream_type：
 *   0x42 (AVS / AVS+)、0xD2 (AVS2)、0xD4 (AVS3)，按起始码组装访问单元送入 Media3 渲染管线。
 */
object BroadcastCodecDetector {

    data class AvsCapabilities(
        val avsMime: String?,
        val avs2Mime: String?,
        val avs3Mime: String?
    ) {
        val supportedLabels: List<String>
            get() = buildList {
                if (avsMime != null) add("AVS/AVS+")
                if (avs2Mime != null) add("AVS2")
                if (avs3Mime != null) add("AVS3")
            }
    }

    @Volatile
    private var cached: AvsCapabilities? = null

    fun detect(): AvsCapabilities {
        cached?.let { return it }
        var avsMime: String? = null
        var avs2Mime: String? = null
        var avs3Mime: String? = null
        try {
            val list = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            for (info in list) {
                if (info.isEncoder) continue
                for (type in info.supportedTypes) {
                    val lower = type.lowercase(Locale.US)
                    if (!lower.startsWith("video/")) continue
                    when {
                        lower.contains("avs3") -> if (avs3Mime == null) avs3Mime = type
                        lower.contains("avs2") -> if (avs2Mime == null) avs2Mime = type
                        lower.contains("cavs") || lower.contains("avs+") || lower == "video/avs" || lower.endsWith(".avs") ->
                            if (avsMime == null) avsMime = type
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return AvsCapabilities(avsMime, avs2Mime, avs3Mime).also { cached = it }
    }
}

/**
 * 支持广电 AVS / AVS+ / AVS2 / AVS3 的 MPEG-TS PayloadReader 工厂：
 * 对标准 H.264/HEVC/MPEG-2/MP2/AC-3/E-AC-3/DTS/DVB 字幕等完全委托给 DefaultTsPayloadReaderFactory，
 * 额外接管 0x42 (AVS/AVS+)、0xD2 (AVS2)、0xD4 (AVS3) 广电视频流。
 *
 * 注意：禁止开启 FLAG_DETECT_ACCESS_UNITS——否则 Media3 H264Reader 会按 bottomFieldFlag
 * 把 1080i PAFF 隔行广播流的顶场与底场拆成两个残缺样本，
 * 导致硬解黑屏卡死、软解定格花屏与绿屏。
 */
@OptIn(UnstableApi::class)
class BroadcastTsPayloadReaderFactory(
    flags: Int = DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES
) : TsPayloadReader.Factory {

    private val delegate = DefaultTsPayloadReaderFactory(flags)

    override fun createInitialPayloadReaders(): SparseArray<TsPayloadReader> {
        return delegate.createInitialPayloadReaders()
    }

    override fun createPayloadReader(
        streamType: Int,
        esInfo: TsPayloadReader.EsInfo
    ): TsPayloadReader? {
        val caps = BroadcastCodecDetector.detect()
        return when (streamType) {
            STREAM_TYPE_AVS -> PesReader(AvsElementaryStreamReader(caps.avsMime ?: "video/avs", "AVS/AVS+"))
            STREAM_TYPE_AVS2 -> PesReader(AvsElementaryStreamReader(caps.avs2Mime ?: "video/avs2", "AVS2"))
            STREAM_TYPE_AVS3 -> PesReader(AvsElementaryStreamReader(caps.avs3Mime ?: "video/avs3", "AVS3"))
            else -> delegate.createPayloadReader(streamType, esInfo)
        }
    }

    companion object {
        const val STREAM_TYPE_AVS = 0x42
        const val STREAM_TYPE_AVS2 = 0xD2
        const val STREAM_TYPE_AVS3 = 0xD4
    }
}

/**
 * 广电 AVS / AVS+ / AVS2 / AVS3 基本流解析器：
 * 按 MPEG 起始码（00 00 01 B0 序列头 / B3 I帧 / B6 P/B帧）切分完整访问单元并输出到 Media3 TrackOutput。
 */
@OptIn(UnstableApi::class)
private class AvsElementaryStreamReader(
    private val mimeType: String,
    private val codecLabel: String
) : ElementaryStreamReader {

    private var trackOutput: TrackOutput? = null
    private var formatSent = false
    private var sampleTimeUs: Long = C.TIME_UNSET
    private var isKeyframe = false
    private val buffer = ByteArrayOutputStream(65536)

    override fun seek() {
        buffer.reset()
        sampleTimeUs = C.TIME_UNSET
        isKeyframe = false
    }

    override fun createTracks(extractorOutput: ExtractorOutput, idGenerator: TsPayloadReader.TrackIdGenerator) {
        idGenerator.generateNewId()
        trackOutput = extractorOutput.track(idGenerator.trackId, C.TRACK_TYPE_VIDEO)
        if (!formatSent) {
            trackOutput?.format(
                Format.Builder()
                    .setId(idGenerator.formatId)
                    .setSampleMimeType(mimeType)
                    .setCodecs(codecLabel)
                    .build()
            )
            formatSent = true
        }
    }

    override fun packetStarted(pesTimeUs: Long, flags: Int) {
        if (buffer.size() > 0 && sampleTimeUs != C.TIME_UNSET) {
            flushSample()
        }
        if (pesTimeUs != C.TIME_UNSET) {
            sampleTimeUs = pesTimeUs
        }
    }

    override fun consume(data: ParsableByteArray) {
        val len = data.bytesLeft()
        if (len <= 0) return
        val start = data.position
        val bytes = data.data
        // 检测 AVS/AVS2/AVS3 序列头 (0xB0) 或 I 帧起始码 (0xB3) 标记关键帧
        var i = start
        val end = start + len - 3
        while (i < end) {
            if (bytes[i].toInt() == 0 && bytes[i + 1].toInt() == 0 && bytes[i + 2].toInt() == 1) {
                val sc = bytes[i + 3].toInt() and 0xFF
                if (sc == 0xB0 || sc == 0xB3) {
                    isKeyframe = true
                    break
                }
            }
            i++
        }
        buffer.write(bytes, start, len)
        data.skipBytes(len)
    }

    override fun packetFinished(isEndOfInput: Boolean) {
        if (buffer.size() > 0 && sampleTimeUs != C.TIME_UNSET) {
            flushSample()
        }
    }

    private fun flushSample() {
        val out = trackOutput ?: return
        val bytes = buffer.toByteArray()
        buffer.reset()
        if (bytes.isEmpty()) return
        out.sampleData(ParsableByteArray(bytes), bytes.size)
        val flags = if (isKeyframe) C.BUFFER_FLAG_KEY_FRAME else 0
        out.sampleMetadata(sampleTimeUs, flags, bytes.size, 0, null)
        isKeyframe = false
    }
}
