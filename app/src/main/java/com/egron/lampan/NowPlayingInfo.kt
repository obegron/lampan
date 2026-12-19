package com.egron.lampan

/** Media-session information that can be mirrored to an AirPlay receiver. */
data class NowPlayingInfo(
    val sourcePackage: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val positionMs: Long? = null,
    val durationMs: Long? = null,
    val isPlaying: Boolean = true,
    val artworkJpeg: ByteArray? = null,
    // What the source app lets us control. Buttons it doesn't support stay hidden.
    val canPlayPause: Boolean = false,
    val canSkipNext: Boolean = false,
    val canSkipPrevious: Boolean = false,
    val canSeek: Boolean = false,
    /** `SystemClock.elapsedRealtime()` when [positionMs] was read, so the UI can advance it. */
    val positionReadAtMs: Long = 0L,
) {
    /** The position now, advanced from [positionMs] while playing. */
    fun positionAt(nowMs: Long): Long? {
        val position = positionMs ?: return null
        val advanced = if (isPlaying && positionReadAtMs > 0L) {
            position + (nowMs - positionReadAtMs).coerceAtLeast(0L)
        } else {
            position
        }
        return durationMs?.let { advanced.coerceIn(0L, it) } ?: advanced.coerceAtLeast(0L)
    }
}

/** A transport command sent back to the app that is playing. */
sealed interface MediaCommand {
    data object PlayPause : MediaCommand
    data object Next : MediaCommand
    data object Previous : MediaCommand
    data class SeekTo(val positionMs: Long) : MediaCommand
}
