package com.egron.lampan.audio

/** Which part of the captured stereo signal a speaker plays. */
enum class ChannelMode { STEREO, LEFT, RIGHT, MONO }

/**
 * Remaps interleaved 16-bit little-endian stereo PCM for one speaker. The
 * output stays two-channel (L,L / R,R / M,M) because every receiver stream is
 * declared as stereo. STEREO returns [pcm] itself; other modes return a new
 * array so a buffer shared between receivers is never modified. A trailing
 * partial frame is copied unchanged.
 */
fun remapStereoPcm16(pcm: ByteArray, mode: ChannelMode): ByteArray {
    if (mode == ChannelMode.STEREO) return pcm
    val out = pcm.copyOf()
    var i = 0
    while (i + 3 < pcm.size) {
        val left = (pcm[i].toInt() and 0xFF) or (pcm[i + 1].toInt() shl 8)
        val right = (pcm[i + 2].toInt() and 0xFF) or (pcm[i + 3].toInt() shl 8)
        val sample = when (mode) {
            ChannelMode.LEFT -> left
            ChannelMode.RIGHT -> right
            ChannelMode.MONO -> (left + right) shr 1
            ChannelMode.STEREO -> error("unreachable")
        }
        val low = (sample and 0xFF).toByte()
        val high = (sample shr 8).toByte()
        out[i] = low
        out[i + 1] = high
        out[i + 2] = low
        out[i + 3] = high
        i += 4
    }
    return out
}
