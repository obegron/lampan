package com.egron.lampan.audio

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class ChannelRemapTest {

    private fun pcm(vararg samples: Int): ByteArray =
        ByteArray(samples.size * 2).also { out ->
            samples.forEachIndexed { index, sample ->
                out[index * 2] = (sample and 0xFF).toByte()
                out[index * 2 + 1] = (sample shr 8).toByte()
            }
        }

    @Test
    fun stereoReturnsSameInstance() {
        val input = pcm(1, 2, 3, 4)
        assertSame(input, remapStereoPcm16(input, ChannelMode.STEREO))
    }

    @Test
    fun leftDuplicatesLeftSampleIncludingExtremes() {
        val input = pcm(32_767, -32_768, -32_768, 32_767, 1_000, -2)
        assertArrayEquals(
            pcm(32_767, 32_767, -32_768, -32_768, 1_000, 1_000),
            remapStereoPcm16(input, ChannelMode.LEFT),
        )
    }

    @Test
    fun rightDuplicatesRightSampleIncludingExtremes() {
        val input = pcm(32_767, -32_768, -32_768, 32_767, 1_000, -2)
        assertArrayEquals(
            pcm(-32_768, -32_768, 32_767, 32_767, -2, -2),
            remapStereoPcm16(input, ChannelMode.RIGHT),
        )
    }

    @Test
    fun monoAveragesWithoutOverflow() {
        val input = pcm(32_767, 32_767, -32_768, -32_768, 100, -100, 3, 4)
        assertArrayEquals(
            pcm(32_767, 32_767, -32_768, -32_768, 0, 0, 3, 3),
            remapStereoPcm16(input, ChannelMode.MONO),
        )
    }

    @Test
    fun keepsTrailingPartialFrameAndLeavesInputUntouched() {
        val input = pcm(10, 20) + byteArrayOf(7, 8, 9)
        val original = input.copyOf()

        val output = remapStereoPcm16(input, ChannelMode.LEFT)

        assertNotSame(input, output)
        assertArrayEquals(original, input)
        assertArrayEquals(pcm(10, 10) + byteArrayOf(7, 8, 9), output)
    }

    @Test
    fun keepsCaptureBufferSize() {
        val input = ByteArray(1_408) { it.toByte() }
        ChannelMode.entries.forEach { mode ->
            assertEquals(1_408, remapStereoPcm16(input, mode).size)
        }
    }
}

class ChannelTestToneTest {
    @Test
    fun leftToneOnlyOnLeftThenRightToneOnlyOnRight() {
        val pcm = channelTestPcm()
        val frames = pcm.size / 2
        val toneFrames = 44_100 * 600 / 1000
        val left = (0 until toneFrames).map { pcm[it * 2].toInt() }
        val leftOnRight = (0 until toneFrames).map { pcm[it * 2 + 1].toInt() }
        val right = (frames - toneFrames until frames).map { pcm[it * 2 + 1].toInt() }
        val rightOnLeft = (frames - toneFrames until frames).map { pcm[it * 2].toInt() }
        org.junit.jupiter.api.Assertions.assertTrue(left.maxOf { kotlin.math.abs(it) } > 5_000)
        org.junit.jupiter.api.Assertions.assertTrue(right.maxOf { kotlin.math.abs(it) } > 5_000)
        assertEquals(0, leftOnRight.maxOf { kotlin.math.abs(it) })
        assertEquals(0, rightOnLeft.maxOf { kotlin.math.abs(it) })
    }
}
