package com.egron.lampan.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

private const val SAMPLE_RATE = 44_100
private const val TONE_MS = 600
private const val GAP_MS = 300
private const val LEFT_HZ = 440.0
private const val RIGHT_HZ = 880.0
private const val AMPLITUDE = 0.3

/**
 * Interleaved 16-bit stereo PCM: a low tone on the left channel only, a short
 * gap, then a higher tone on the right channel only. The pitches differ so the
 * sides can be told apart even on a speaker set to Mono.
 */
internal fun channelTestPcm(): ShortArray {
    val toneFrames = SAMPLE_RATE * TONE_MS / 1000
    val gapFrames = SAMPLE_RATE * GAP_MS / 1000
    val fadeFrames = SAMPLE_RATE / 100 // 10 ms fade avoids clicks
    val pcm = ShortArray((toneFrames * 2 + gapFrames) * 2)
    fun writeTone(startFrame: Int, hz: Double, channel: Int) {
        for (i in 0 until toneFrames) {
            val fade = min(1.0, min(i, toneFrames - 1 - i) / fadeFrames.toDouble())
            val sample = AMPLITUDE * fade * sin(2 * PI * hz * i / SAMPLE_RATE)
            pcm[(startFrame + i) * 2 + channel] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
    }
    writeTone(0, LEFT_HZ, channel = 0)
    writeTone(toneFrames + gapFrames, RIGHT_HZ, channel = 1)
    return pcm
}

/** Plays [channelTestPcm] as media audio, so a running stream captures it. */
fun playChannelTestTone() {
    val pcm = channelTestPcm()
    val track = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .build(),
        )
        .setTransferMode(AudioTrack.MODE_STATIC)
        .setBufferSizeInBytes(pcm.size * 2)
        .build()
    track.write(pcm, 0, pcm.size)
    track.play()
    val durationMs = (pcm.size / 2) * 1000L / SAMPLE_RATE
    Handler(Looper.getMainLooper()).postDelayed({ track.release() }, durationMs + 500)
}
