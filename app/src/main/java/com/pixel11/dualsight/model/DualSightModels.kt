package com.pixel11.dualsight.model

import android.graphics.ColorMatrix
import android.graphics.RectF
import android.util.Size

enum class LayoutMode(val label: String) {
    PIP_CARD("PiP Card"),
    CIRCLE_BUBBLE("Circle Bubble"),
    SPLIT_70_30("70/30 Split"),
    SPLIT_50_50("50/50 Split"),
    LEFT_RIGHT("Left / Right"),
    POLAROID_DUO("Polaroid Duo");

    val isFloating: Boolean
        get() = this == PIP_CARD || this == CIRCLE_BUBBLE

    companion object {
        fun fromOrdinal(index: Int): LayoutMode =
            entries.getOrElse(index) { PIP_CARD }
    }
}

enum class ColorLook(val label: String) {
    NATURAL("Natural"),
    VIVID_POP("Vivid Pop"),
    GOLDEN_HOUR("Golden Hour"),
    CYBER_TEAL("Cyber Teal"),
    LEICA_MONO("Leica Mono"),
    VINTAGE("Vintage");

    fun toColorMatrix(): ColorMatrix = when (this) {
        NATURAL -> ColorMatrix()
        VIVID_POP -> ColorMatrix().apply { setSaturation(1.45f) }
        GOLDEN_HOUR -> ColorMatrix(
            floatArrayOf(
                1.15f, 0.05f, 0f, 0f, 12f,
                0.02f, 1.05f, 0f, 0f, 6f,
                0f, 0f, 0.85f, 0f, -8f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        CYBER_TEAL -> ColorMatrix(
            floatArrayOf(
                1.08f, -0.04f, 0f, 0f, 0f,
                0f, 1.08f, 0.06f, 0f, 4f,
                -0.05f, 0.08f, 1.18f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        LEICA_MONO -> {
            val bw = ColorMatrix().apply { setSaturation(0f) }
            val contrast = ColorMatrix(
                floatArrayOf(
                    1.25f, 0f, 0f, 0f, -20f,
                    0f, 1.25f, 0f, 0f, -20f,
                    0f, 0f, 1.25f, 0f, -20f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            bw.postConcat(contrast)
            bw
        }
        VINTAGE -> ColorMatrix(
            floatArrayOf(
                0.95f, 0.18f, 0.05f, 0f, 14f,
                0.08f, 0.92f, 0.05f, 0f, 10f,
                0.04f, 0.08f, 0.78f, 0f, 18f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    companion object {
        fun fromOrdinal(index: Int): ColorLook =
            entries.getOrElse(index) { NATURAL }
    }
}

enum class LookTarget(val buttonLabel: String) {
    BOTH("Target: Both Cams"),
    REAR_ONLY("Target: Rear Only"),
    FRONT_ONLY("Target: Front Only");

    fun next(): LookTarget = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromOrdinal(index: Int): LookTarget =
            entries.getOrElse(index) { BOTH }
    }
}

enum class CaptureMode(val tabLabel: String) {
    PHOTO("PHOTO"),
    FREEZE_BOOTH("FREEZE BOOTH"),
    BURST_4X("BURST 4x");

    companion object {
        fun fromOrdinal(index: Int): CaptureMode =
            entries.getOrElse(index) { PHOTO }
    }
}

enum class FlashRingMode(val statusLabel: String) {
    OFF("Flash & Ring-Light Off"),
    REAR_TORCH("Rear Torch On"),
    SELFIE_RING("Selfie Ring-Light On"),
    BOTH("Rear Torch + Ring-Light On");

    val usesRearTorch: Boolean
        get() = this == REAR_TORCH || this == BOTH

    val usesSelfieRing: Boolean
        get() = this == SELFIE_RING || this == BOTH

    fun next(): FlashRingMode = entries[(ordinal + 1) % entries.size]
}

enum class HudOverlayMode(val label: String) {
    OFF("Off"),
    FULL("Grid + Level + Hist"),
    LEVEL_ONLY("Level Only"),
    GRID_ONLY("Grid Only");

    val showGrid: Boolean get() = this == FULL || this == GRID_ONLY
    val showLevel: Boolean get() = this == FULL || this == LEVEL_ONLY
    val showHistogram: Boolean get() = this == FULL

    fun next(): HudOverlayMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromOrdinal(index: Int): HudOverlayMode =
            entries.getOrElse(index) { OFF }
    }
}

data class DiscoveredLens(
    val key: String,
    val ratioLabel: String,
    val subLabel: String,
    val targetZoom: Float
)

data class CameraHardwareProfile(
    val deviceModel: String,
    val rearSensorMp: Int,
    val frontSensorMp: Int,
    val minZoom: Float,
    val maxZoom: Float,
    val bestRear16x9: Size,
    val bestRear4x3: Size,
    val bestFront16x9: Size,
    val bestFront4x3: Size,
    val baseFocalLengthMm: Int,
    val baseAperture: Float,
    val lenses: List<DiscoveredLens>,
    val zoomStops: List<Float>
)

data class CaptureSpec(
    val layoutMode: LayoutMode,
    val stageWidth: Int,
    val stageHeight: Int,
    val outputWidth: Int,
    val outputHeight: Int,
    val primaryRect: RectF,
    val secondaryRect: RectF,
    val swapSlots: Boolean,
    val rearLook: ColorLook,
    val frontLook: ColorLook,
    val rearDigitalScale: Float,
    val pipCornerRadiusPx: Float,
    val polaroidCornerRadiusPx: Float,
    val polaroidBorderStrokePx: Float,
    val polaroidFooterHeightPx: Float,
    val exifLine: String,
    val caption: String,
    val equivalentFocalMm: Int,
    val aperture: Float
)
