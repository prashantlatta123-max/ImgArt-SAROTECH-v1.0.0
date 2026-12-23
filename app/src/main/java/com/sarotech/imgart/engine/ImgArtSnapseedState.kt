package com.sarotech.imgart.engine

import com.sarotech.imgart.ui.BokehShape
import com.sarotech.imgart.ui.ExportFormat
import kotlin.math.pow

data class SelectivePin(
    val u: Float,
    val v: Float,
    val radius: Float = 0.25f,
    val brightness: Float = 0.15f,
    val contrast: Float = 0.1f,
    val saturation: Float = 0.1f
)

data class RenderConfig(
    val fStop: Float = 1.4f,
    val bokehShape: BokehShape = BokehShape.ZEISS_SWIRL,
    val warmSkinProtection: Float = 0.75f,
    val exportFormat: ExportFormat = ExportFormat.JPG,
    val preserveExif: Boolean = true,
    val focusU: Float = 0.5f,
    val focusV: Float = 0.5f,
    val bypassEffects: Boolean = false
)

data class ImgArtSnapseedState(
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val ambiance: Float = 0.15f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val warmth: Float = 0f,
    val toneHigh: Float = 0f,
    val toneMid: Float = 0f,
    val toneLow: Float = 0f,
    val vibrance: Float = 0.1f,
    val shadowTint: FloatArray = floatArrayOf(0f, 0f, 0f),
    val midTint: FloatArray = floatArrayOf(0f, 0f, 0f),
    val highlightTint: FloatArray = floatArrayOf(0f, 0f, 0f),
    val selectivePins: List<SelectivePin> = emptyList(),
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
    val rotateDeg: Float = 0f,
    val denoiseStrength: Float = 0.25f,
    val bloomStrength: Float = 0.15f,
    val bloomThreshold: Float = 0.78f,
    val curveGamma: Float = 1.0f
) {
    companion object {
        fun buildCurveLutBytes(
            blackPoint: Float = 0f,
            whitePoint: Float = 1f,
            gamma: Float = 1f
        ): ByteArray {
            val out = ByteArray(256 * 4)
            val span = (whitePoint - blackPoint).coerceAtLeast(0.05f)
            val invGamma = 1f / gamma.coerceIn(0.35f, 3.0f)
            for (i in 0 until 256) {
                val mapped = (((i / 255f) - blackPoint) / span).coerceIn(0f, 1f).pow(invGamma)
                val v = (mapped * 255f).toInt().coerceIn(0, 255).toByte()
                val idx = i * 4
                out[idx] = v
                out[idx + 1] = v
                out[idx + 2] = v
                out[idx + 3] = 255.toByte()
            }
            return out
        }
    }
}
