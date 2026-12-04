package com.wavelength.music.data.remote.jiosaavn

import com.wavelength.music.data.model.JioSaavnSong

fun JioSaavnSongDto.toDomain(): JioSaavnSong = JioSaavnSong(
    id = id,
    name = (name ?: "Unknown title").decodeHtmlEntities(),
    album = album?.name.orEmpty().decodeHtmlEntities(),
    artist = artists.resolveArtistName().decodeHtmlEntities(),
    durationSeconds = duration ?: 0,
    imageUrl = image.lastOrNull()?.resolvedUrl ?: image.firstOrNull()?.resolvedUrl.orEmpty(),
    streamUrl = downloadUrl.lastOrNull()?.resolvedUrl ?: downloadUrl.firstOrNull()?.resolvedUrl.orEmpty(),
    language = language.orEmpty().trim().lowercase(),
    replayCredits = artists.replayEligibleCredits()
)

private fun JioSaavnArtistsDto?.resolveArtistName(): String {
    val names = this?.primary?.mapNotNull { it.name }?.filter { it.isNotBlank() }.orEmpty()
    if (names.isNotEmpty()) return names.joinToString(", ")
    return this?.all?.firstOrNull { !it.name.isNullOrBlank() }?.name ?: "Unknown artist"
}

// JioSaavn's API commonly HTML-escapes song/artist names (e.g. "&amp;", "&quot;").
private fun String.decodeHtmlEntities(): String = this
    .replace("&amp;", "&")
    .replace("&quot;", "\"")
    .replace("&#039;", "'")
    .replace("&lt;", "<")
    .replace("&gt;", ">")

private fun JioSaavnArtistsDto?.replayEligibleCredits(): String {
    val primary = this?.primary.orEmpty() + this?.featured.orEmpty()
    val all = primary + this?.all.orEmpty()
    val eligible = all.filter { artist ->
        val role = artist.role.orEmpty().trim().lowercase()
        role in setOf("singer", "artist", "primary_artists", "featured_artists", "music", "composer", "music_director", "vocalist", "performer") ||
            (role.isBlank() && artist in primary && all.none { other ->
                other.id == artist.id && other.name == artist.name && !other.role.isNullOrBlank()
            })
    }.filter { !it.name.isNullOrBlank() }.distinctBy { it.id.orEmpty().ifBlank { it.name.orEmpty() } }
    return "v2\n" + eligible.joinToString("\n") { it.id.orEmpty() + "\t" + it.name.orEmpty().decodeHtmlEntities() }
}
