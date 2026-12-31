package com.pixel11.dualsight.camera

import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.params.StreamConfigurationMap
import android.os.Build
import android.util.Log
import android.util.Range
import android.util.Size
import com.pixel11.dualsight.model.CameraHardwareProfile
import com.pixel11.dualsight.model.DiscoveredLens
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object HardwareProfileDiscovery {

    private const val TAG = "HardwareProfile"
    private const val FULL_FRAME_DIAGONAL_MM = 43.27f

    fun discover(context: Context): CameraHardwareProfile {
        val deviceModel = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android"
        var maxRearPixels = 0L
        var maxFrontPixels = 0L
        var minZ = 1.0f
        var maxZ = 8.0f
        var bestRear16x9 = Size(1920, 1080)
        var bestRear4x3 = Size(1440, 1080)
        var bestFront16x9 = Size(1920, 1080)
        var bestFront4x3 = Size(1440, 1080)
        var baseFocalMm = 24
        var baseAperture = 1.7f
        var foundBaseOptics = false

        try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            if (cm != null) {
                for (camId in cm.cameraIdList) {
                    val chars = cm.getCameraCharacteristics(camId)
                    val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: continue
                    val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                    val activeRect = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
                    val mpCount = when {
                        pixelArray != null -> pixelArray.width.toLong() * pixelArray.height.toLong()
                        activeRect != null -> activeRect.width().toLong() * activeRect.height().toLong()
                        else -> 0L
                    }

                    val streamMap: StreamConfigurationMap? =
                        chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    val sizeList = streamMap?.getOutputSizes(SurfaceTexture::class.java)?.toList().orEmpty()

                    if (facing == CameraCharacteristics.LENS_FACING_BACK) {
                        if (mpCount > maxRearPixels) maxRearPixels = mpCount

                        if (!foundBaseOptics) {
                            val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                            val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                            val apertures = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
                            if (focalLengths != null && focalLengths.isNotEmpty() && sensorSize != null) {
                                val eq = compute35mmEquivalentMm(
                                    focalLengthMm = focalLengths[0],
                                    sensorWidthMm = sensorSize.width,
                                    sensorHeightMm = sensorSize.height
                                )
                                if (eq in 16..35) {
                                    baseFocalMm = eq
                                    foundBaseOptics = true
                                }
                            }
                            if (apertures != null && apertures.isNotEmpty() && apertures[0] > 0.5f) {
                                baseAperture = apertures[0]
                            }
                        }

                        val zRange: Range<Float>? = chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
                        if (zRange != null) {
                            minZ = min(minZ, zRange.lower ?: 1.0f)
                            maxZ = max(maxZ, zRange.upper ?: 8.0f)
                        } else {
                            val digMax = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 8.0f
                            maxZ = max(maxZ, digMax)
                        }

                        val candidate16x9 = pickBestResolution(sizeList, 16f / 9f)
                        val candidate4x3 = pickBestResolution(sizeList, 4f / 3f)
                        if (areaOf(candidate16x9) > areaOf(bestRear16x9)) bestRear16x9 = candidate16x9
                        if (areaOf(candidate4x3) > areaOf(bestRear4x3)) bestRear4x3 = candidate4x3
                    } else if (facing == CameraCharacteristics.LENS_FACING_FRONT) {
                        if (mpCount > maxFrontPixels) maxFrontPixels = mpCount
                        val candidate16x9 = pickBestResolution(sizeList, 16f / 9f)
                        val candidate4x3 = pickBestResolution(sizeList, 4f / 3f)
                        if (areaOf(candidate16x9) > areaOf(bestFront16x9)) bestFront16x9 = candidate16x9
                        if (areaOf(candidate4x3) > areaOf(bestFront4x3)) bestFront4x3 = candidate4x3
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Hardware profile discovery fell back to safe defaults", e)
        }

        val rearMp = if (maxRearPixels > 0) max(12, (maxRearPixels / 1_000_000.0).roundToInt()) else 50
        val frontMp = if (maxFrontPixels > 0) max(8, (maxFrontPixels / 1_000_000.0).roundToInt()) else 12
        val clampedMinZ = minZ.coerceIn(0.4f, 1.0f)
        val clampedMaxZ = maxZ.coerceIn(2.0f, 30.0f)
        val lenses = buildDiscoveredLenses(clampedMinZ, clampedMaxZ)
        val zoomStops = buildZoomStops(clampedMinZ, clampedMaxZ, lenses)

        return CameraHardwareProfile(
            deviceModel = deviceModel,
            rearSensorMp = rearMp,
            frontSensorMp = frontMp,
            minZoom = clampedMinZ,
            maxZoom = clampedMaxZ,
            bestRear16x9 = bestRear16x9,
            bestRear4x3 = bestRear4x3,
            bestFront16x9 = bestFront16x9,
            bestFront4x3 = bestFront4x3,
            baseFocalLengthMm = baseFocalMm,
            baseAperture = baseAperture,
            lenses = lenses,
            zoomStops = zoomStops
        )
    }

    internal fun compute35mmEquivalentMm(
        focalLengthMm: Float,
        sensorWidthMm: Float,
        sensorHeightMm: Float
    ): Int {
        if (focalLengthMm <= 0f || sensorWidthMm <= 0f || sensorHeightMm <= 0f) return 24
        val sensorDiag = hypot(sensorWidthMm.toDouble(), sensorHeightMm.toDouble()).toFloat()
        if (sensorDiag <= 0.1f) return 24
        val cropFactor = FULL_FRAME_DIAGONAL_MM / sensorDiag
        return (focalLengthMm * cropFactor).roundToInt().coerceIn(10, 400)
    }

    internal fun buildDiscoveredLenses(minZoom: Float, maxZoom: Float): List<DiscoveredLens> {
        val result = mutableListOf<DiscoveredLens>()
        if (minZoom < 0.9f) {
            val uwVal = (minZoom * 10f).roundToInt() / 10f
            result.add(DiscoveredLens("UW", formatZoomLabel(uwVal), "Ultra", uwVal))
        }
        result.add(DiscoveredLens("WIDE", "1x", "Wide", 1.0f))
        if (maxZoom >= 2.0f) {
            result.add(DiscoveredLens("CROP_2X", "2x", "Portrait", 2.0f))
        }
        if (maxZoom >= 5.0f) {
            result.add(DiscoveredLens("TELE", "5x", "Tele", 5.0f))
        } else if (maxZoom >= 3.0f) {
            result.add(DiscoveredLens("TELE", "3x", "Tele", 3.0f))
        }
        return result
    }

    internal fun buildZoomStops(
        minZoom: Float,
        maxZoom: Float,
        lenses: List<DiscoveredLens>
    ): List<Float> {
        val raw = mutableListOf<Float>()
        if (minZoom < 0.92f) {
            raw.add((minZoom * 10f).roundToInt() / 10f)
        }
        raw.add(1.0f)
        if (maxZoom >= 2.0f) raw.add(2.0f)
        for (lens in lenses) {
            if (lens.targetZoom > 1.4f && lens.targetZoom <= maxZoom) {
                raw.add(lens.targetZoom)
            }
        }
        if (raw.none { it > 2.5f } && maxZoom >= 4.0f) {
            raw.add(min(5.0f, maxZoom))
        }
        val topPreset = when {
            maxZoom >= 10.0f -> 10.0f
            maxZoom >= 8.0f -> 8.0f
            else -> (maxZoom * 10f).roundToInt() / 10f
        }
        if (topPreset > 2.0f) raw.add(topPreset)

        val unique = mutableListOf<Float>()
        for (s in raw.sorted()) {
            if (unique.none { abs(it - s) < 0.08f }) {
                unique.add(s)
            }
        }
        return unique.take(6)
    }

    data class PixelSize(val width: Int, val height: Int) {
        val area: Long get() = width.toLong() * height.toLong()
    }

    internal fun pickBestPixelSize(
        sizes: List<PixelSize>,
        targetAspect: Float,
        maxPixels: Long = 12_500_000L
    ): PixelSize {
        if (sizes.isEmpty()) return PixelSize(1920, 1080)
        val bounded = sizes.filter { it.area <= maxPixels }.ifEmpty { sizes }
        val matchingAspect = bounded.filter { s ->
            val ratio = s.width.toFloat() / s.height.toFloat().coerceAtLeast(1f)
            abs(ratio - targetAspect) < 0.12f
        }
        val pool = matchingAspect.ifEmpty { bounded }
        return pool.maxByOrNull { it.area } ?: PixelSize(1920, 1080)
    }

    internal fun pickBestResolution(
        sizes: List<Size>,
        targetAspect: Float,
        maxPixels: Long = 12_500_000L
    ): Size {
        val best = pickBestPixelSize(sizes.map { PixelSize(it.width, it.height) }, targetAspect, maxPixels)
        return Size(best.width, best.height)
    }

    fun resolveLensForZoom(lenses: List<DiscoveredLens>, zoomVal: Float): DiscoveredLens? {
        if (lenses.isEmpty()) return null
        val sorted = lenses.sortedBy { it.targetZoom }
        var chosen = sorted.first()
        for (lens in sorted) {
            if (zoomVal >= lens.targetZoom * 0.92f) {
                chosen = lens
            }
        }
        return chosen
    }

    fun formatZoomLabel(z: Float): String {
        val rounded1 = (z * 10f).roundToInt() / 10f
        return if (abs(rounded1 - rounded1.roundToInt()) < 0.05f) {
            "${rounded1.roundToInt()}x"
        } else {
            "${rounded1}x"
        }
    }

    private fun areaOf(size: Size): Long = size.width.toLong() * size.height.toLong()
}
