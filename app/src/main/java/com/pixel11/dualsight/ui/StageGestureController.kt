package com.pixel11.dualsight.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Unified, conflict-free gesture handler for the camera viewfinder stage.
 *
 * - Single tap on stage or floating PiP -> tap-to-focus the touched camera
 * - Double tap inside floating PiP -> swap primary/secondary cameras
 * - Drag inside floating PiP -> reposition with smooth magnetic corner snap
 * - Pinch inside floating PiP -> resize PiP card
 * - Pinch anywhere else on stage -> smooth continuous rear optical/digital zoom
 */
class StageGestureController(
    context: Context,
    private val stageCard: FrameLayout,
    private val getIsFloatingLayout: () -> Boolean,
    private val getFloatingContainer: () -> View,
    private val getIsFrontAtPoint: (stageX: Float, stageY: Float) -> Boolean,
    private val onTapToFocus: (stageX: Float, stageY: Float, isFront: Boolean) -> Unit,
    private val onStagePinchZoom: (scaleFactor: Float) -> Unit,
    private val onPipPinchResize: (scaleFactor: Float) -> Unit,
    private val onPipMoved: (newX: Float, newY: Float, snapFinal: Boolean) -> Unit,
    private val onPipDoubleTapSwap: () -> Unit
) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val edgeMarginPx = DrawableFactory.dp(context, 10).toFloat()
    private val topSafeMarginPx = DrawableFactory.dp(context, 42).toFloat()

    private var isDraggingPip = false
    private var pipTouchStartedInside = false
    private var isPinchingPip = false
    private var isMultiTouchGesture = false
    private var hasExceededSlop = false

    private var downX = 0f
    private var downY = 0f
    private var dragOffsetX = 0f
    private var dragOffsetY = 0f

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isMultiTouchGesture = true
                isDraggingPip = false
                isPinchingPip = getIsFloatingLayout() &&
                    isPointInsideView(detector.focusX, detector.focusY, getFloatingContainer())
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val factor = detector.scaleFactor
                if (!factor.isFinite() || factor <= 0f) return true
                if (isPinchingPip) {
                    onPipPinchResize(factor)
                } else {
                    onStagePinchZoom(factor)
                }
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (getIsFloatingLayout() && isPointInsideView(e.x, e.y, getFloatingContainer())) {
                    onPipDoubleTapSwap()
                    return true
                }
                return false
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (!isMultiTouchGesture && !hasExceededSlop) {
                    val isFront = getIsFrontAtPoint(e.x, e.y)
                    onTapToFocus(e.x, e.y, isFront)
                    return true
                }
                return false
            }
        }
    )

    @SuppressLint("ClickableViewAccessibility")
    fun attach() {
        stageCard.setOnTouchListener { _, event ->
            // Feed COMPLETE event stream to both detectors so scale & double-tap never glitch
            scaleDetector.onTouchEvent(event)
            gestureDetector.onTouchEvent(event)

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    isMultiTouchGesture = false
                    hasExceededSlop = false
                    isDraggingPip = false
                    isPinchingPip = false

                    val floating = getFloatingContainer()
                    pipTouchStartedInside = getIsFloatingLayout() &&
                        isPointInsideView(event.x, event.y, floating)
                    if (pipTouchStartedInside) {
                        dragOffsetX = floating.x - event.x
                        dragOffsetY = floating.y - event.y
                    }
                }

                MotionEvent.ACTION_POINTER_DOWN -> {
                    isMultiTouchGesture = true
                    isDraggingPip = false
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = abs(event.x - downX)
                    val dy = abs(event.y - downY)
                    if (dx > touchSlop || dy > touchSlop) {
                        hasExceededSlop = true
                    }

                    if (pipTouchStartedInside && !isMultiTouchGesture && !scaleDetector.isInProgress && hasExceededSlop) {
                        isDraggingPip = true
                        val floating = getFloatingContainer()
                        val maxX = (stageCard.width - floating.width - edgeMarginPx).coerceAtLeast(edgeMarginPx)
                        val maxY = (stageCard.height - floating.height - edgeMarginPx).coerceAtLeast(topSafeMarginPx)
                        val clampedX = (event.x + dragOffsetX).coerceIn(edgeMarginPx, maxX)
                        val clampedY = (event.y + dragOffsetY).coerceIn(topSafeMarginPx, maxY)
                        onPipMoved(clampedX, clampedY, false)
                    }
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (isDraggingPip) {
                        val floating = getFloatingContainer()
                        val snapped = computeSnappedPosition(
                            currentX = floating.x,
                            currentY = floating.y,
                            viewW = floating.width.toFloat(),
                            viewH = floating.height.toFloat(),
                            stageW = stageCard.width.toFloat(),
                            stageH = stageCard.height.toFloat(),
                            marginX = edgeMarginPx,
                            marginTop = topSafeMarginPx,
                            marginBottom = edgeMarginPx
                        )
                        onPipMoved(snapped.first, snapped.second, true)
                    }
                    isDraggingPip = false
                    pipTouchStartedInside = false
                    isPinchingPip = false
                }
            }
            true
        }
    }

    private fun isPointInsideView(stageX: Float, stageY: Float, view: View): Boolean {
        return stageX >= view.x &&
            stageX <= view.x + view.width &&
            stageY >= view.y &&
            stageY <= view.y + view.height
    }

    companion object {
        /**
         * Magnetically snaps a floating PiP view to the left or right edge while keeping
         * its vertical position clamped within safe bounds (or snapping near top/bottom corners).
         */
        fun computeSnappedPosition(
            currentX: Float,
            currentY: Float,
            viewW: Float,
            viewH: Float,
            stageW: Float,
            stageH: Float,
            marginX: Float,
            marginTop: Float,
            marginBottom: Float
        ): Pair<Float, Float> {
            val maxX = (stageW - viewW - marginX).coerceAtLeast(marginX)
            val maxY = (stageH - viewH - marginBottom).coerceAtLeast(marginTop)
            val centerX = currentX + viewW * 0.5f
            val snapX = if (centerX < stageW * 0.5f) marginX else maxX

            // Light magnetic snap to top/bottom corners if within 48px of edge
            val cornerSnapThreshold = 48f
            val clampedY = currentY.coerceIn(marginTop, maxY)
            val snapY = when {
                clampedY - marginTop < cornerSnapThreshold -> marginTop
                maxY - clampedY < cornerSnapThreshold -> maxY
                else -> clampedY
            }
            return Pair(snapX, snapY)
        }
    }
}
