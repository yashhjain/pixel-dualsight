package com.pixel11.dualsight.imaging

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import com.pixel11.dualsight.model.CaptureSpec
import com.pixel11.dualsight.model.ColorLook
import com.pixel11.dualsight.model.LayoutMode
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure background-safe image compositor.
 * Performs aspect-preserving center crops so Dual Sight composites and Burst grids
 * never stretch or distort camera frames.
 */
object DualPhotoCompositor {

    data class CropBounds(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int
    ) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
        fun toRect(): Rect = Rect(left, top, right, bottom)
    }

    /**
     * Computes integer source [CropBounds] that center-crop a source bitmap of size
     * [srcWidth] x [srcHeight] to match the aspect ratio of [dstWidth] x [dstHeight],
     * optionally zoomed inward by [digitalZoomScale] (>= 1.0f).
     */
    fun computeCenterCropBounds(
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Float,
        dstHeight: Float,
        digitalZoomScale: Float = 1.0f
    ): CropBounds {
        if (srcWidth <= 0 || srcHeight <= 0) return CropBounds(0, 0, 1, 1)
        val safeDstW = dstWidth.coerceAtLeast(1f)
        val safeDstH = dstHeight.coerceAtLeast(1f)
        val safeZoom = digitalZoomScale.coerceIn(1.0f, 4.0f)

        val srcAspect = srcWidth.toFloat() / srcHeight.toFloat()
        val dstAspect = safeDstW / safeDstH

        var cropW: Float
        var cropH: Float
        if (srcAspect > dstAspect) {
            // Source is wider than destination -> trim left & right
            cropH = srcHeight.toFloat()
            cropW = cropH * dstAspect
        } else {
            // Source is taller than destination -> trim top & bottom
            cropW = srcWidth.toFloat()
            cropH = cropW / dstAspect
        }

        cropW /= safeZoom
        cropH /= safeZoom

        val left = ((srcWidth - cropW) * 0.5f).roundToInt().coerceIn(0, max(0, srcWidth - 1))
        val top = ((srcHeight - cropH) * 0.5f).roundToInt().coerceIn(0, max(0, srcHeight - 1))
        val right = (left + cropW.roundToInt()).coerceIn(left + 1, srcWidth)
        val bottom = (top + cropH.roundToInt()).coerceIn(top + 1, srcHeight)
        return CropBounds(left, top, right, bottom)
    }

    fun computeCenterCropRect(
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Float,
        dstHeight: Float,
        digitalZoomScale: Float = 1.0f
    ): Rect = computeCenterCropBounds(srcWidth, srcHeight, dstWidth, dstHeight, digitalZoomScale).toRect()

    fun composeDualPhoto(
        rearBmp: Bitmap?,
        frontBmp: Bitmap?,
        spec: CaptureSpec
    ): Bitmap {
        val outW = spec.outputWidth.coerceAtLeast(320)
        val outH = spec.outputHeight.coerceAtLeast(320)
        val combined = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(combined)
        canvas.drawColor(
            if (spec.layoutMode == LayoutMode.POLAROID_DUO) Color.parseColor("#F8FAFC")
            else Color.BLACK
        )

        val scaleX = outW.toFloat() / spec.stageWidth.coerceAtLeast(1).toFloat()
        val scaleY = outH.toFloat() / spec.stageHeight.coerceAtLeast(1).toFloat()
        val uniformScale = (scaleX + scaleY) * 0.5f

        val rearPaint = buildLookPaint(spec.rearLook)
        val frontPaint = buildLookPaint(spec.frontLook)

        val primaryBmp = if (spec.swapSlots) frontBmp else rearBmp
        val secondaryBmp = if (spec.swapSlots) rearBmp else frontBmp
        val primaryPaint = if (spec.swapSlots) frontPaint else rearPaint
        val secondaryPaint = if (spec.swapSlots) rearPaint else frontPaint
        val primaryZoomScale = if (spec.swapSlots) 1.0f else spec.rearDigitalScale
        val secondaryZoomScale = if (spec.swapSlots) spec.rearDigitalScale else 1.0f

        val primaryDst = scaleRect(spec.primaryRect, scaleX, scaleY)
        val secondaryDst = scaleRect(spec.secondaryRect, scaleX, scaleY)

        if (primaryBmp != null) {
            val src = computeCenterCropRect(
                primaryBmp.width,
                primaryBmp.height,
                primaryDst.width(),
                primaryDst.height(),
                primaryZoomScale
            )
            if (spec.layoutMode == LayoutMode.POLAROID_DUO) {
                val r = spec.polaroidCornerRadiusPx * uniformScale
                canvas.save()
                canvas.clipPath(Path().apply { addRoundRect(primaryDst, r, r, Path.Direction.CW) })
                canvas.drawBitmap(primaryBmp, src, primaryDst, primaryPaint)
                canvas.restore()
            } else {
                canvas.drawBitmap(primaryBmp, src, primaryDst, primaryPaint)
            }
        }

        if (secondaryBmp != null) {
            val src = computeCenterCropRect(
                secondaryBmp.width,
                secondaryBmp.height,
                secondaryDst.width(),
                secondaryDst.height(),
                secondaryZoomScale
            )
            val pipRad = spec.pipCornerRadiusPx * uniformScale
            val polRad = spec.polaroidCornerRadiusPx * uniformScale

            canvas.save()
            when (spec.layoutMode) {
                LayoutMode.CIRCLE_BUBBLE -> {
                    canvas.clipPath(Path().apply { addOval(secondaryDst, Path.Direction.CW) })
                }
                LayoutMode.PIP_CARD -> {
                    canvas.clipPath(Path().apply { addRoundRect(secondaryDst, pipRad, pipRad, Path.Direction.CW) })
                }
                LayoutMode.POLAROID_DUO -> {
                    canvas.clipPath(Path().apply { addRoundRect(secondaryDst, polRad, polRad, Path.Direction.CW) })
                }
                else -> Unit
            }
            canvas.drawBitmap(secondaryBmp, src, secondaryDst, secondaryPaint)
            canvas.restore()

            if (spec.layoutMode.isFloating) {
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = Color.WHITE
                    strokeWidth = spec.polaroidBorderStrokePx * uniformScale
                }
                if (spec.layoutMode == LayoutMode.CIRCLE_BUBBLE) {
                    canvas.drawOval(secondaryDst, borderPaint)
                } else {
                    canvas.drawRoundRect(secondaryDst, pipRad, pipRad, borderPaint)
                }
            }
        }

        if (spec.layoutMode == LayoutMode.POLAROID_DUO) {
            val footerTop = outH - (spec.polaroidFooterHeightPx * scaleY)
            val maxTextWidth = outW * 0.90f

            val exifPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#334155")
                textSize = (spec.polaroidFooterHeightPx * 0.20f) * scaleY
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            fitTextSize(exifPaint, spec.exifLine, maxTextWidth)

            val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = (spec.polaroidFooterHeightPx * 0.24f) * scaleY
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
            }
            fitTextSize(capPaint, spec.caption, maxTextWidth)

            canvas.drawText(
                spec.exifLine,
                outW / 2f,
                footerTop + (spec.polaroidFooterHeightPx * 0.38f) * scaleY,
                exifPaint
            )
            canvas.drawText(
                spec.caption,
                outW / 2f,
                footerTop + (spec.polaroidFooterHeightPx * 0.76f) * scaleY,
                capPaint
            )
        }

        return combined
    }

    fun composeBurstFrame(
        rearBmp: Bitmap?,
        frontBmp: Bitmap?,
        rearLook: ColorLook,
        frontLook: ColorLook,
        swapSlots: Boolean,
        rearDigitalScale: Float = 1.0f
    ): Bitmap {
        val w = 720
        val h = 960
        val halfH = h / 2f
        val frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frame)
        canvas.drawColor(Color.BLACK)

        val topBmp = if (swapSlots) frontBmp else rearBmp
        val botBmp = if (swapSlots) rearBmp else frontBmp
        val topPaint = buildLookPaint(if (swapSlots) frontLook else rearLook)
        val botPaint = buildLookPaint(if (swapSlots) rearLook else frontLook)
        val topZoom = if (swapSlots) 1.0f else rearDigitalScale
        val botZoom = if (swapSlots) rearDigitalScale else 1.0f

        val topDst = RectF(0f, 0f, w.toFloat(), halfH)
        val botDst = RectF(0f, halfH, w.toFloat(), h.toFloat())

        if (topBmp != null) {
            val src = computeCenterCropRect(topBmp.width, topBmp.height, topDst.width(), topDst.height(), topZoom)
            canvas.drawBitmap(topBmp, src, topDst, topPaint)
        }
        if (botBmp != null) {
            val src = computeCenterCropRect(botBmp.width, botBmp.height, botDst.width(), botDst.height(), botZoom)
            canvas.drawBitmap(botBmp, src, botDst, botPaint)
        }
        return frame
    }

    fun composeBurstGrid(frames: List<Bitmap>): Bitmap {
        val gridBmp = Bitmap.createBitmap(1460, 1940, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(gridBmp)
        canvas.drawColor(Color.parseColor("#F8FAFC"))

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val coords = listOf(
            RectF(10f, 10f, 725f, 965f),
            RectF(735f, 10f, 1450f, 965f),
            RectF(10f, 975f, 725f, 1930f),
            RectF(735f, 975f, 1450f, 1930f)
        )
        val radius = 16f
        for (i in 0 until min(4, frames.size)) {
            val dst = coords[i]
            val frame = frames[i]
            val src = computeCenterCropRect(frame.width, frame.height, dst.width(), dst.height())
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) })
            canvas.drawBitmap(frame, src, dst, paint)
            canvas.restore()
        }
        return gridBmp
    }

    fun computeLuminanceBins(bmp: Bitmap): FloatArray {
        val bins = IntArray(32)
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return FloatArray(32)

        val stepX = max(1, w / 28)
        val stepY = max(1, h / 28)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val c = bmp.getPixel(x, y)
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val lum = ((r * 77 + g * 150 + b * 29) shr 8).coerceIn(0, 255)
                bins[lum shr 3] += 1
                x += stepX
            }
            y += stepY
        }
        var maxBin = 1
        for (value in bins) {
            if (value > maxBin) maxBin = value
        }
        return FloatArray(32) { i -> bins[i].toFloat() / maxBin.toFloat() }
    }

    private fun buildLookPaint(look: ColorLook): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
            if (look != ColorLook.NATURAL) {
                colorFilter = ColorMatrixColorFilter(look.toColorMatrix())
            }
        }

    private fun scaleRect(rect: RectF, sx: Float, sy: Float): RectF =
        RectF(rect.left * sx, rect.top * sy, rect.right * sx, rect.bottom * sy)

    private fun fitTextSize(paint: Paint, text: String, maxWidth: Float) {
        if (text.isEmpty() || maxWidth <= 0f) return
        val measured = paint.measureText(text)
        if (measured > maxWidth) {
            paint.textSize = (paint.textSize * (maxWidth / measured)).coerceAtLeast(10f)
        }
    }
}
