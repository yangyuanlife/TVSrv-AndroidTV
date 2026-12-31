package com.yangyuanlife.tvsrv.tv

import androidx.media3.common.Effect
import androidx.media3.effect.Contrast
import androidx.media3.effect.ConvolutionFunction1D
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.SeparableConvolution
import kotlin.math.abs

/**
 * 实时画质增强：用 Media3 GL 特效管线做轻量锐化与轻度对比度/饱和度提升。
 * 处理发生在 GPU 上，逐帧单次可分离卷积，不改变分辨率，适合电视端实时播放。
 * 说明：这是锐化/通透感增强，不是 AI 超分，不能凭空补出丢失的细节。
 */
object VideoEnhance {
    const val LEVELS = 4
    val DECODER_ORDER = listOf("AUTO", "HARDWARE", "SYSTEM", "FFMPEG")

    fun enhanceLabel(level: Int): String = when (level) {
        0 -> "关"
        1 -> "轻度"
        2 -> "标准"
        else -> "强"
    }

    fun decoderLabel(mode: String): String = when (mode) {
        "HARDWARE" -> "硬解"
        "SYSTEM" -> "系统"
        "FFMPEG" -> "FFmpeg"
        else -> "自动"
    }

    fun effects(level: Int): List<Effect> = when (level) {
        1 -> listOf(SharpenConvolution(0.45f))
        2 -> listOf(SharpenConvolution(0.75f), Contrast(0.05f))
        3 -> listOf(
            SharpenConvolution(1.10f),
            Contrast(0.09f),
            HslAdjustment.Builder().adjustSaturation(6f).build()
        )
        else -> emptyList()
    }

    /**
     * 3-tap 可分离锐化核：中心 1+strength，左右各 -strength/2，总和恒为 1。
     * 水平与垂直各卷积一次，等效 5 点十字锐化，GPU 开销很低。
     */
    private class SharpenConvolution(private val strength: Float) : SeparableConvolution() {
        override fun getConvolution(presentationTimeUs: Long): ConvolutionFunction1D =
            object : ConvolutionFunction1D {
                override fun domainStart(): Float = -1.4f
                override fun domainEnd(): Float = 1.4f

                override fun value(samplePosition: Float): Float {
                    val a = abs(samplePosition)
                    return when {
                        a <= 0.3f -> 1f + strength
                        a in 0.7f..1.3f -> -strength * 0.5f
                        else -> 0f
                    }
                }
            }
    }
}
