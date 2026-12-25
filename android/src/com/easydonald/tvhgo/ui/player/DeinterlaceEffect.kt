package com.easydonald.tvhgo.ui.player

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * 基于 Media3 OpenGL ES 的实时自适应反交错滤镜（DeinterlaceGlEffect）：
 * - 全程在 GPU 纹理管线中执行，不影响硬件视频解码帧率
 * - 对 1080i / 576i 隔行广电信号自动检测垂直梳状拉丝能量，仅在运动交错区域进行奇偶场混合消除拉丝，
 *   静态区域保留原始像素锐度。
 */
@OptIn(UnstableApi::class)
class DeinterlaceGlEffect : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return DeinterlaceShaderProgram(useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = inputWidth <= 0 || inputHeight <= 0
}

@OptIn(UnstableApi::class)
private class DeinterlaceShaderProgram(useHdr: Boolean) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {

    private val glProgram: GlProgram
    private var texelStepY: Float = 1f / 1080f

    init {
        try {
            glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
        glProgram.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
        )
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        texelStepY = if (inputHeight > 0) 1f / inputHeight.toFloat() else 1f / 1080f
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, /* texUnitIndex= */ 0)
            glProgram.setFloatUniform("uTexelStepY", texelStepY)
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    companion object {
        private val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """.trimIndent()

        private val FRAGMENT_SHADER = """
            precision highp float;
            uniform sampler2D uTexSampler;
            uniform float uTexelStepY;
            varying vec2 vTexSamplingCoord;

            float luma(vec3 c) {
                return dot(c, vec3(0.299, 0.587, 0.114));
            }

            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 center = texture2D(uTexSampler, uv);
                vec4 up = texture2D(uTexSampler, vec2(uv.x, clamp(uv.y - uTexelStepY, 0.0, 1.0)));
                vec4 down = texture2D(uTexSampler, vec2(uv.x, clamp(uv.y + uTexelStepY, 0.0, 1.0)));

                vec4 fieldAvg = 0.5 * (up + down);
                float lc = luma(center.rgb);
                float lu = luma(up.rgb);
                float ld = luma(down.rgb);
                float lAvg = 0.5 * (lu + ld);

                float comb = abs(lc - lAvg);
                float fieldDiff = abs(lu - ld);
                float blend = smoothstep(0.03, 0.14, comb - 0.35 * fieldDiff);

                vec4 deinterlaced = mix(center, 0.5 * center + 0.5 * fieldAvg, blend);
                gl_FragColor = vec4(deinterlaced.rgb, center.a);
            }
        """.trimIndent()
    }
}
