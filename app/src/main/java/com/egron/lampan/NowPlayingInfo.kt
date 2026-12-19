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
)

/** A transport command sent back to the app that is playing. */
enum class MediaCommand { PlayPause, Next, Previous }
