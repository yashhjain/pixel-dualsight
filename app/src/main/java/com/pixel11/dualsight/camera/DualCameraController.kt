package com.pixel11.dualsight.camera

import android.content.Context
import android.util.Log
import android.util.Size
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ConcurrentCamera.SingleCameraConfig
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.pixel11.dualsight.model.CameraHardwareProfile
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.min

data class CameraBindResult(
    val isConcurrentActive: Boolean,
    val rearResolution: Size?,
    val frontResolution: Size?,
    val fallbackReason: String? = null
)

data class ZoomApplyResult(
    val requestedZoom: Float,
    val hardwareZoom: Float,
    val extraDigitalScale: Float
)

data class ExposureInfo(
    val supported: Boolean,
    val minIndex: Int,
    val maxIndex: Int,
    val currentIndex: Int,
    val stepEv: Float
)

class DualCameraController(private val context: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var rearCamera: Camera? = null
    private var frontCamera: Camera? = null
    private var rearPreview: Preview? = null
    private var frontPreview: Preview? = null

    private var isBinding = false
    private var pendingRebindAction: (() -> Unit)? = null
    private val focusSeq = AtomicLong(0L)

    val hasRearCamera: Boolean get() = rearCamera != null
    val hasFrontCamera: Boolean get() = frontCamera != null
    val rearResolution: Size? get() = rearPreview?.resolutionInfo?.resolution
    val frontResolution: Size? get() = if (frontCamera != null) frontPreview?.resolutionInfo?.resolution else null

    fun initialize(
        onReady: () -> Unit,
        onError: (String) -> Unit
    ) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                cameraProvider = future.get()
                onReady()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to obtain ProcessCameraProvider", e)
                onError("Unable to initialize camera service.")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun bindDualCameras(
        lifecycleOwner: LifecycleOwner,
        previewRear: PreviewView,
        previewFront: PreviewView,
        proMaxResMode: Boolean,
        profile: CameraHardwareProfile,
        targetRotation: Int = Surface.ROTATION_0,
        torchEnabled: Boolean = false,
        onResult: (CameraBindResult) -> Unit
    ) {
        val provider = cameraProvider
        if (provider == null) {
            onResult(CameraBindResult(false, null, null, "Camera provider not ready"))
            return
        }
        if (isBinding) {
            pendingRebindAction = {
                bindDualCameras(
                    lifecycleOwner, previewRear, previewFront,
                    proMaxResMode, profile, targetRotation, torchEnabled, onResult
                )
            }
            return
        }
        isBinding = true

        try {
            provider.unbindAll()
            rearCamera = null
            frontCamera = null
            rearPreview = null
            frontPreview = null

            var concurrentBack: CameraSelector? = null
            var concurrentFront: CameraSelector? = null

            for (cameraInfos in provider.availableConcurrentCameraInfos) {
                val back = cameraInfos.firstOrNull {
                    it.lensFacing == CameraSelector.LENS_FACING_BACK
                }?.cameraSelector
                val front = cameraInfos.firstOrNull {
                    it.lensFacing == CameraSelector.LENS_FACING_FRONT
                }?.cameraSelector
                if (back != null && front != null) {
                    concurrentBack = back
                    concurrentFront = front
                    break
                }
            }

            var boundConcurrent = false
            var fallbackReason: String? = null

            if (concurrentBack != null && concurrentFront != null) {
                // Attempt 1: High-res preferred selector -> Attempt 2: Balanced selector -> Attempt 3: Default CameraX stream
                val strategies = listOf(
                    StreamTier.HIGH_RES,
                    StreamTier.STANDARD_RES,
                    StreamTier.DEFAULT_AUTO
                )
                for (tier in strategies) {
                    if (boundConcurrent) break
                    try {
                        provider.unbindAll()
                        val pRear = buildPreview(
                            surfaceProvider = previewRear.surfaceProvider,
                            proMaxResMode = proMaxResMode,
                            profile = profile,
                            isFront = false,
                            tier = tier,
                            targetRotation = targetRotation
                        )
                        val pFront = buildPreview(
                            surfaceProvider = previewFront.surfaceProvider,
                            proMaxResMode = proMaxResMode,
                            profile = profile,
                            isFront = true,
                            tier = tier,
                            targetRotation = targetRotation
                        )

                        val primaryConfig = SingleCameraConfig(
                            concurrentBack,
                            UseCaseGroup.Builder().addUseCase(pRear).build(),
                            lifecycleOwner
                        )
                        val secondaryConfig = SingleCameraConfig(
                            concurrentFront,
                            UseCaseGroup.Builder().addUseCase(pFront).build(),
                            lifecycleOwner
                        )
                        val concurrent = provider.bindToLifecycle(listOf(primaryConfig, secondaryConfig))
                        rearCamera = concurrent.cameras.firstOrNull {
                            it.cameraInfo.lensFacing == CameraSelector.LENS_FACING_BACK
                        } ?: concurrent.cameras.firstOrNull()
                        frontCamera = concurrent.cameras.firstOrNull {
                            it.cameraInfo.lensFacing == CameraSelector.LENS_FACING_FRONT
                        }
                        rearPreview = pRear
                        frontPreview = pFront
                        boundConcurrent = (rearCamera != null && frontCamera != null)
                    } catch (e: Exception) {
                        Log.w(TAG, "Concurrent bind failed at tier $tier", e)
                        boundConcurrent = false
                    }
                }
            } else {
                fallbackReason = "Device does not report concurrent dual-camera support; using rear camera."
            }

            if (!boundConcurrent) {
                try {
                    provider.unbindAll()
                    val pRear = buildPreview(
                        surfaceProvider = previewRear.surfaceProvider,
                        proMaxResMode = proMaxResMode,
                        profile = profile,
                        isFront = false,
                        tier = StreamTier.HIGH_RES,
                        targetRotation = targetRotation
                    )
                    rearCamera = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        pRear
                    )
                    frontCamera = null
                    rearPreview = pRear
                    frontPreview = null
                    if (fallbackReason == null) {
                        fallbackReason = "Dual stream unavailable; running rear camera only."
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Fallback rear camera bind failed", e)
                    fallbackReason = "Camera failed to start: ${e.localizedMessage ?: "unknown error"}"
                }
            }

            if (torchEnabled) {
                setTorch(true)
            }

            onResult(
                CameraBindResult(
                    isConcurrentActive = boundConcurrent,
                    rearResolution = rearResolution,
                    frontResolution = frontResolution,
                    fallbackReason = fallbackReason
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error binding cameras", e)
            onResult(CameraBindResult(false, null, null, "Camera error: ${e.localizedMessage ?: "unexpected"}"))
        } finally {
            isBinding = false
            val queued = pendingRebindAction
            pendingRebindAction = null
            queued?.invoke()
        }
    }

    fun applyZoom(targetZoom: Float, minBound: Float, maxBound: Float): ZoomApplyResult {
        val clamped = targetZoom.coerceIn(minBound, maxBound)
        val cam = rearCamera ?: return ZoomApplyResult(clamped, clamped, 1.0f)

        val zoomState = cam.cameraInfo.zoomState.value
        val hwMin = zoomState?.minZoomRatio ?: 1.0f
        val hwMax = zoomState?.maxZoomRatio ?: maxBound

        val hwTarget = clamped.coerceIn(hwMin, hwMax)
        try {
            cam.cameraControl.setZoomRatio(hwTarget)
        } catch (e: Exception) {
            Log.w(TAG, "setZoomRatio($hwTarget) failed", e)
        }

        val extraScale = if (clamped > hwTarget + 0.02f) {
            (clamped / hwTarget).coerceIn(1.0f, 3.0f)
        } else {
            1.0f
        }
        return ZoomApplyResult(
            requestedZoom = clamped,
            hardwareZoom = hwTarget,
            extraDigitalScale = extraScale
        )
    }

    fun setTorch(enabled: Boolean) {
        val cam = rearCamera ?: return
        if (!cam.cameraInfo.hasFlashUnit()) return
        try {
            cam.cameraControl.enableTorch(enabled)
        } catch (e: Exception) {
            Log.w(TAG, "enableTorch($enabled) failed", e)
        }
    }

    fun focusAt(
        previewView: PreviewView,
        localX: Float,
        localY: Float,
        isFront: Boolean,
        onComplete: (focused: Boolean) -> Unit
    ) {
        val cam = if (isFront) frontCamera else rearCamera
        if (cam == null || previewView.width <= 0 || previewView.height <= 0) {
            onComplete(false)
            return
        }
        val seq = focusSeq.incrementAndGet()
        try {
            val clampedX = localX.coerceIn(0f, previewView.width.toFloat())
            val clampedY = localY.coerceIn(0f, previewView.height.toFloat())
            val point = previewView.meteringPointFactory.createPoint(clampedX, clampedY)
            val action = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
            ).setAutoCancelDuration(5, TimeUnit.SECONDS).build()

            val future = cam.cameraControl.startFocusAndMetering(action)
            future.addListener({
                if (focusSeq.get() != seq) return@addListener
                val focused = try {
                    future.get().isFocusSuccessful
                } catch (_: Exception) {
                    false
                }
                onComplete(focused)
            }, ContextCompat.getMainExecutor(context))
        } catch (e: Exception) {
            Log.w(TAG, "startFocusAndMetering failed", e)
            onComplete(false)
        }
    }

    fun getExposureInfo(isFront: Boolean): ExposureInfo {
        val cam = (if (isFront) frontCamera else rearCamera) ?: rearCamera
            ?: return ExposureInfo(false, -6, 6, 0, 1f / 3f)
        val state = cam.cameraInfo.exposureState
        if (!state.isExposureCompensationSupported) {
            return ExposureInfo(false, 0, 0, 0, 1f / 3f)
        }
        val range = state.exposureCompensationRange
        val step = state.exposureCompensationStep
        val stepEv = step.numerator.toFloat() / max(1f, step.denominator.toFloat())
        return ExposureInfo(
            supported = true,
            minIndex = range.lower ?: -6,
            maxIndex = range.upper ?: 6,
            currentIndex = state.exposureCompensationIndex,
            stepEv = stepEv
        )
    }

    fun applyExposureIndex(isFront: Boolean, index: Int): Float? {
        val cam = (if (isFront) frontCamera else rearCamera) ?: rearCamera ?: return null
        val state = cam.cameraInfo.exposureState
        if (!state.isExposureCompensationSupported) return null
        val range = state.exposureCompensationRange
        val clamped = min(range.upper ?: 6, max(range.lower ?: -6, index))
        return try {
            cam.cameraControl.setExposureCompensationIndex(clamped)
            val step = state.exposureCompensationStep
            (step.numerator.toFloat() / max(1f, step.denominator.toFloat())) * clamped.toFloat()
        } catch (e: Exception) {
            Log.w(TAG, "setExposureCompensationIndex($clamped) failed", e)
            null
        }
    }

    fun updateTargetRotation(displayRotation: Int) {
        rearPreview?.targetRotation = displayRotation
        frontPreview?.targetRotation = displayRotation
    }

    fun unbindAll() {
        pendingRebindAction = null
        try {
            cameraProvider?.unbindAll()
        } catch (e: Exception) {
            Log.w(TAG, "unbindAll failed", e)
        }
        rearCamera = null
        frontCamera = null
        rearPreview = null
        frontPreview = null
    }

    private enum class StreamTier { HIGH_RES, STANDARD_RES, DEFAULT_AUTO }

    private fun buildPreview(
        surfaceProvider: Preview.SurfaceProvider,
        proMaxResMode: Boolean,
        profile: CameraHardwareProfile,
        isFront: Boolean,
        tier: StreamTier,
        targetRotation: Int
    ): Preview {
        val builder = Preview.Builder().setTargetRotation(targetRotation)

        if (tier != StreamTier.DEFAULT_AUTO) {
            val aspectStrategy = if (proMaxResMode) {
                AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
            } else {
                AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            }
            val targetSize = if (isFront) {
                if (proMaxResMode) profile.bestFront4x3 else profile.bestFront16x9
            } else {
                if (proMaxResMode) profile.bestRear4x3 else profile.bestRear16x9
            }
            val resBuilder = ResolutionSelector.Builder()
                .setAspectRatioStrategy(aspectStrategy)
                .setResolutionStrategy(
                    ResolutionStrategy(
                        targetSize,
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
            if (tier == StreamTier.HIGH_RES) {
                resBuilder.setAllowedResolutionMode(
                    ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE
                )
            }
            builder.setResolutionSelector(resBuilder.build())
        }

        return builder.build().apply {
            setSurfaceProvider(surfaceProvider)
        }
    }

    companion object {
        private const val TAG = "DualCameraController"
    }
}
