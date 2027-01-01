package com.wavelength.music.playback

import android.content.Context
import android.content.res.ColorStateList
import android.widget.SeekBar
import com.wavelength.music.data.repository.DEFAULT_CUSTOM_ACCENT_ARGB

internal fun SeekBar.styleTimeline() {
    val tint = context.getSharedPreferences("wavelength_settings", Context.MODE_PRIVATE)
        .getInt("custom_accent_argb", DEFAULT_CUSTOM_ACCENT_ARGB)
    val active = ColorStateList.valueOf(tint)
    thumbTintList = active
    progressTintList = active
    progressBackgroundTintList = ColorStateList.valueOf(0x55FFFFFF)
    contentDescription = "Playback position"
}
