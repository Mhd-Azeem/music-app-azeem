package com.wavelength.music.data.model

/** Transient state for a manually started download. Completed tracks live in Room. */
internal data class DownloadTransfer(
    val track: Track,
    val percent: Int? = null,
    val failed: Boolean = false
)
