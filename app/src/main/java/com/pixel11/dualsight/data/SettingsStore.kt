package com.pixel11.dualsight.data

import android.content.Context
import android.content.SharedPreferences
import com.pixel11.dualsight.model.CaptureMode
import com.pixel11.dualsight.model.ColorLook
import com.pixel11.dualsight.model.HudOverlayMode
import com.pixel11.dualsight.model.LayoutMode
import com.pixel11.dualsight.model.LookTarget

class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var layoutMode: LayoutMode
        get() = LayoutMode.fromOrdinal(prefs.getInt(KEY_LAYOUT_MODE, LayoutMode.PIP_CARD.ordinal))
        set(value) = prefs.edit().putInt(KEY_LAYOUT_MODE, value.ordinal).apply()

    var rearLook: ColorLook
        get() = ColorLook.fromOrdinal(prefs.getInt(KEY_REAR_LOOK, ColorLook.NATURAL.ordinal))
        set(value) = prefs.edit().putInt(KEY_REAR_LOOK, value.ordinal).apply()

    var frontLook: ColorLook
        get() = ColorLook.fromOrdinal(prefs.getInt(KEY_FRONT_LOOK, ColorLook.NATURAL.ordinal))
        set(value) = prefs.edit().putInt(KEY_FRONT_LOOK, value.ordinal).apply()

    var lookTarget: LookTarget
        get() = LookTarget.fromOrdinal(prefs.getInt(KEY_LOOK_TARGET, LookTarget.BOTH.ordinal))
        set(value) = prefs.edit().putInt(KEY_LOOK_TARGET, value.ordinal).apply()

    var captureMode: CaptureMode
        get() = CaptureMode.fromOrdinal(prefs.getInt(KEY_CAPTURE_MODE, CaptureMode.PHOTO.ordinal))
        set(value) = prefs.edit().putInt(KEY_CAPTURE_MODE, value.ordinal).apply()

    var hudOverlayMode: HudOverlayMode
        get() = HudOverlayMode.fromOrdinal(prefs.getInt(KEY_HUD_MODE, HudOverlayMode.OFF.ordinal))
        set(value) = prefs.edit().putInt(KEY_HUD_MODE, value.ordinal).apply()

    var proMaxResMode: Boolean
        get() = prefs.getBoolean(KEY_MAX_RES, false)
        set(value) = prefs.edit().putBoolean(KEY_MAX_RES, value).apply()

    var tripleSaveEnabled: Boolean
        get() = prefs.getBoolean(KEY_TRIPLE_SAVE, false)
        set(value) = prefs.edit().putBoolean(KEY_TRIPLE_SAVE, value).apply()

    var swapSlots: Boolean
        get() = prefs.getBoolean(KEY_SWAP_SLOTS, false)
        set(value) = prefs.edit().putBoolean(KEY_SWAP_SLOTS, value).apply()

    var timerSeconds: Int
        get() = prefs.getInt(KEY_TIMER_SECONDS, 0).let { if (it in setOf(0, 3, 5)) it else 0 }
        set(value) = prefs.edit().putInt(KEY_TIMER_SECONDS, value).apply()

    var pipScale: Float
        get() = prefs.getFloat(KEY_PIP_SCALE, 1.0f).coerceIn(0.72f, 1.45f)
        set(value) = prefs.edit().putFloat(KEY_PIP_SCALE, value.coerceIn(0.72f, 1.45f)).apply()

    var customCaption: String
        get() = prefs.getString(KEY_CAPTION, DEFAULT_CAPTION)?.ifBlank { DEFAULT_CAPTION } ?: DEFAULT_CAPTION
        set(value) = prefs.edit().putString(KEY_CAPTION, value.ifBlank { DEFAULT_CAPTION }).apply()

    companion object {
        private const val PREFS_NAME = "dual_sight_pro_prefs"
        private const val KEY_LAYOUT_MODE = "layout_mode"
        private const val KEY_REAR_LOOK = "rear_look"
        private const val KEY_FRONT_LOOK = "front_look"
        private const val KEY_LOOK_TARGET = "look_target"
        private const val KEY_CAPTURE_MODE = "capture_mode"
        private const val KEY_HUD_MODE = "hud_mode"
        private const val KEY_MAX_RES = "max_res"
        private const val KEY_TRIPLE_SAVE = "triple_save"
        private const val KEY_SWAP_SLOTS = "swap_slots"
        private const val KEY_TIMER_SECONDS = "timer_seconds"
        private const val KEY_PIP_SCALE = "pip_scale"
        private const val KEY_CAPTION = "caption"
        const val DEFAULT_CAPTION = "Shot on Dual Sight Pro"
    }
}
