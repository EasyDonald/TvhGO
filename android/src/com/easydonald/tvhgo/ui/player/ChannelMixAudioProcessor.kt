package com.easydonald.tvhgo.ui.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

const val AUDIO_CHANNEL_STEREO = 0
const val AUDIO_CHANNEL_LEFT = 1
const val AUDIO_CHANNEL_RIGHT = 2

/**
 * 实时双语声道切换处理器（适用于左右声道分别承载不同语言的广电电视流）：
 * - AUDIO_CHANNEL_STEREO: 保持原始立体声
 * - AUDIO_CHANNEL_LEFT:   仅输出左声道并复制到双耳 (L -> L, L)
 * - AUDIO_CHANNEL_RIGHT:  仅输出右声道并复制到双耳 (R -> R, R)
 *
 * 支持播放中无感热切换，无需重建 ExoPlayer。
 */
@OptIn(UnstableApi::class)
class ChannelMixAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var channelMode: Int = AUDIO_CHANNEL_STEREO

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount != 2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val pos = inputBuffer.position()
        val limit = inputBuffer.limit()
        val size = limit - pos
        if (size <= 0) return

        val out = replaceOutputBuffer(size)
        val mode = channelMode
        if (mode == AUDIO_CHANNEL_STEREO) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        // 16-bit 立体声 PCM：每帧 4 字节 [L_lo, L_hi, R_lo, R_hi]
        var i = pos
        while (i + 3 < limit) {
            if (mode == AUDIO_CHANNEL_LEFT) {
                val lo = inputBuffer.get(i)
                val hi = inputBuffer.get(i + 1)
                out.put(lo).put(hi).put(lo).put(hi)
            } else {
                val lo = inputBuffer.get(i + 2)
                val hi = inputBuffer.get(i + 3)
                out.put(lo).put(hi).put(lo).put(hi)
            }
            i += 4
        }
        // 尾余不足一帧时原样补齐（理论上 PCM 帧对齐不会触发）
        while (i < limit) {
            out.put(inputBuffer.get(i))
            i++
        }
        inputBuffer.position(limit)
        out.flip()
    }
}
