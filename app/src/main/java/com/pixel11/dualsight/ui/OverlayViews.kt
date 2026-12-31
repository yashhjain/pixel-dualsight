package com.pixel11.dualsight.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Gravity
import android.view.Surface
import android.view.View
import androidx.appcompat.widget.AppCompatTextView
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.min

/**
 * Pure rotation-aware, wrap-around-safe roll angle filter for the electronic horizon.
 */
object RollAngleMath {

    /**
     * Converts raw device gravity (gx, gy) into horizon roll degrees relative to the
     * current display rotation (0° = perfectly level in both portrait and landscape).
     */
    fun computeDisplayRollDegrees(gx: Float, gy: Float, displayRotation: Int): Float {
        val (rx, ry) = when (displayRotation) {
            Surface.ROTATION_90 -> Pair(-gy, gx)
            Surface.ROTATION_180 -> Pair(-gx, -gy)
            Surface.ROTATION_270 -> Pair(gy, -gx)
            else -> Pair(gx, gy)
        }
        return Math.toDegrees(atan2(rx.toDouble(), ry.toDouble())).toFloat()
    }

    /**
     * Shortest signed angular delta in [-180, 180] so low-pass smoothing never
     * spins around ±180°.
     */
    fun shortestAngleDelta(currentDeg: Float, targetDeg: Float): Float {
        var delta = (targetDeg - currentDeg) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return delta
    }

    fun smoothAngle(currentDeg: Float, targetDeg: Float, alpha: Float = 0.20f): Float {
        val delta = shortestAngleDelta(currentDeg, targetDeg)
        val next = currentDeg + delta * alpha.coerceIn(0.01f, 1.0f)
        return when {
            next > 180f -> next - 360f
            next < -180f -> next + 360f
            else -> next
        }
    }
}

class GridOverlayView(context: Context) : View(context) {
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38000000")
        strokeWidth = DrawableFactory.dpF(context, 2f)
        style = Paint.Style.STROKE
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#55FFFFFF")
        strokeWidth = DrawableFactory.dpF(context, 1f)
        style = Paint.Style.STROKE
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val x1 = w / 3f
        val x2 = w * 2f / 3f
        val y1 = h / 3f
        val y2 = h * 2f / 3f

        for (p in arrayOf(shadowPaint, linePaint)) {
            canvas.drawLine(x1, 0f, x1, h, p)
            canvas.drawLine(x2, 0f, x2, h, p)
            canvas.drawLine(0f, y1, w, y1, p)
            canvas.drawLine(0f, y2, w, y2, p)
        }
    }
}

class SpiritLevelView(context: Context) : View(context) {
    private var angleDeg: Float = 0f
    private var wasLevel: Boolean = false
    var onLevelLocked: (() -> Unit)? = null

    private val refPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#55FFFFFF")
        strokeWidth = DrawableFactory.dpF(context, 1.5f)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = DrawableFactory.dpF(context, 2.5f)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = DrawableFactory.dpF(context, 11f)
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
        setShadowLayer(4f, 0f, 1f, Color.parseColor("#AA000000"))
    }

    fun updateAngle(deg: Float) {
        angleDeg = deg
        val isNowLevel = abs(deg) < 1.0f
        if (isNowLevel && !wasLevel) {
            onLevelLocked?.invoke()
        }
        wasLevel = isNowLevel
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val halfLen = min(width, height) * 0.22f
        val tickGap = halfLen * 0.22f
        val isLevel = abs(angleDeg) < 1.0f

        // Static horizontal reference ticks on left and right
        canvas.drawLine(cx - halfLen - tickGap, cy, cx - halfLen - 4f, cy, refPaint)
        canvas.drawLine(cx + halfLen + 4f, cy, cx + halfLen + tickGap, cy, refPaint)

        barPaint.color = if (isLevel) Color.parseColor("#34D399") else Color.parseColor("#CCFACC15")

        canvas.save()
        canvas.rotate(-angleDeg.coerceIn(-45f, 45f), cx, cy)
        canvas.drawLine(cx - halfLen, cy, cx + halfLen, cy, barPaint)
        canvas.restore()

        val label = if (isLevel) "0.0°" else String.format(Locale.US, "%.1f°", abs(angleDeg))
        canvas.drawText(label, cx, cy - DrawableFactory.dpF(context, 14f), textPaint)
    }
}

class HistogramView(context: Context) : View(context) {
    private var currentBins = FloatArray(32) { 0.15f }
    private val bgRect = RectF()
    private val fillPath = Path()
    private val cornerPx = DrawableFactory.dpF(context, 10f)
    private val padPx = DrawableFactory.dpF(context, 4f)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9911131C")
        style = Paint.Style.FILL
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B8FACC15")
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3DFFFFFF")
        style = Paint.Style.STROKE
        strokeWidth = DrawableFactory.dpF(context, 1f)
    }

    fun updateBins(newBins: FloatArray) {
        if (newBins.size == 32) {
            System.arraycopy(newBins, 0, currentBins, 0, 32)
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= padPx * 2 || h <= padPx * 2) return

        bgRect.set(0f, 0f, w, h)
        canvas.drawRoundRect(bgRect, cornerPx, cornerPx, bgPaint)
        canvas.drawRoundRect(bgRect, cornerPx, cornerPx, strokePaint)

        fillPath.reset()
        val bottom = h - padPx
        val usableH = h - padPx * 2.4f
        val stepX = (w - padPx * 2f) / 31f
        fillPath.moveTo(padPx, bottom)
        for (i in 0 until 32) {
            val x = padPx + i * stepX
            val y = bottom - (currentBins[i].coerceIn(0f, 1f) * usableH)
            fillPath.lineTo(x, y)
        }
        fillPath.lineTo(w - padPx, bottom)
        fillPath.close()
        canvas.drawPath(fillPath, fillPaint)
    }
}

/**
 * Single subtle auto-fading status pill that replaces stacked Android Toast spam.
 */
class StatusPillBanner(context: Context) : AppCompatTextView(context) {
    private val hideRunnable = Runnable {
        animate().alpha(0f).setDuration(220).withEndAction {
            visibility = GONE
        }.start()
    }

    init {
        textSize = 11.5f
        setTextColor(Color.WHITE)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER
        background = DrawableFactory.pill(context, "#CC151924", 18, "#38FFFFFF", 1)
        val hPad = DrawableFactory.dp(context, 14)
        val vPad = DrawableFactory.dp(context, 6)
        setPadding(hPad, vPad, hPad, vPad)
        alpha = 0f
        visibility = GONE
    }

    fun showMessage(message: String, durationMs: Long = 1800L, accentBorderHex: String? = null) {
        removeCallbacks(hideRunnable)
        animate().cancel()
        if (accentBorderHex != null) {
            background = DrawableFactory.pill(context, "#D6151924", 18, accentBorderHex, 1)
        } else {
            background = DrawableFactory.pill(context, "#CC151924", 18, "#38FFFFFF", 1)
        }
        text = message
        visibility = VISIBLE
        animate().alpha(1f).setDuration(140).start()
        postDelayed(hideRunnable, durationMs)
    }

    fun clearPending() {
        removeCallbacks(hideRunnable)
        animate().cancel()
    }
}
