package com.pixel11.dualsight.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat

object DrawableFactory {

    fun dp(context: Context, value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()

    fun dpF(context: Context, value: Float): Float =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        )

    fun pill(
        context: Context,
        fillHex: String,
        radiusDp: Int,
        strokeHex: String? = null,
        strokeDp: Int = 0
    ): GradientDrawable = GradientDrawable().apply {
        setColor(Color.parseColor(fillHex))
        cornerRadius = dpF(context, radiusDp.toFloat())
        if (strokeHex != null && strokeDp > 0) {
            setStroke(dp(context, strokeDp), Color.parseColor(strokeHex))
        }
    }

    fun ripplePill(
        context: Context,
        fillHex: String,
        radiusDp: Int,
        strokeHex: String? = null,
        strokeDp: Int = 0,
        rippleHex: String = "#33FFFFFF"
    ): Drawable {
        val content = pill(context, fillHex, radiusDp, strokeHex, strokeDp)
        return RippleDrawable(ColorStateList.valueOf(Color.parseColor(rippleHex)), content, null)
    }

    fun circle(
        context: Context,
        fillHex: String,
        strokeHex: String? = null,
        strokeDp: Int = 0
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(Color.parseColor(fillHex))
        if (strokeHex != null && strokeDp > 0) {
            setStroke(dp(context, strokeDp), Color.parseColor(strokeHex))
        }
    }

    fun rippleCircle(
        context: Context,
        fillHex: String,
        strokeHex: String? = null,
        strokeDp: Int = 0,
        rippleHex: String = "#33FFFFFF"
    ): Drawable {
        val content = circle(context, fillHex, strokeHex, strokeDp)
        return RippleDrawable(ColorStateList.valueOf(Color.parseColor(rippleHex)), content, null)
    }

    fun tintedIcon(context: Context, @DrawableRes resId: Int, tintColor: Int): Drawable? {
        val raw = ContextCompat.getDrawable(context, resId)?.mutate() ?: return null
        DrawableCompat.setTint(raw, tintColor)
        return raw
    }
}
