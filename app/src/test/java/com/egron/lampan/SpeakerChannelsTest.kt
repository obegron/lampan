package com.egron.lampan

import com.egron.lampan.audio.ChannelMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SpeakerChannelsTest {

    @Test
    fun noMissingSideWhenAnySpeakerPlaysBoth() {
        assertEquals(emptySet<StereoSide>(), missingSides(listOf(ChannelMode.LEFT, ChannelMode.STEREO)))
        assertEquals(emptySet<StereoSide>(), missingSides(listOf(ChannelMode.MONO)))
        assertEquals(emptySet<StereoSide>(), missingSides(emptyList()))
    }

    @Test
    fun completePairHasNoMissingSide() {
        assertEquals(emptySet<StereoSide>(), missingSides(listOf(ChannelMode.LEFT, ChannelMode.RIGHT)))
    }

    @Test
    fun reportsMissingSide() {
        assertEquals(setOf(StereoSide.RIGHT), missingSides(listOf(ChannelMode.LEFT)))
        assertEquals(setOf(StereoSide.RIGHT), missingSides(listOf(ChannelMode.LEFT, ChannelMode.LEFT)))
        assertEquals(setOf(StereoSide.LEFT), missingSides(listOf(ChannelMode.RIGHT)))
        assertEquals("No speaker is playing the right channel.", missingChannelNotice(listOf(ChannelMode.LEFT)))
        assertNull(missingChannelNotice(listOf(ChannelMode.LEFT, ChannelMode.RIGHT)))
    }

    @Test
    fun suggestsRolesForNamedPair() {
        val roles = stereoPairRoles(
            mapOf(
                "a" to "Living Room Music Frame Rear Left",
                "b" to "Living Room Music Frame Rear Right",
            ),
        )
        assertEquals(mapOf("a" to ChannelMode.LEFT, "b" to ChannelMode.RIGHT), roles)
        assertEquals(
            mapOf("a" to ChannelMode.RIGHT, "b" to ChannelMode.LEFT),
            stereoPairRoles(mapOf("a" to "RIGHT speaker", "b" to "left speaker")),
        )
    }

    @Test
    fun noSuggestionWithoutClearPair() {
        assertNull(stereoPairRoles(mapOf("a" to "Leftover Room", "b" to "Kitchen Right")))
        assertNull(stereoPairRoles(mapOf("a" to "Rear Left", "b" to "Front Left")))
        assertNull(stereoPairRoles(mapOf("a" to "Family Room", "b" to "Kitchen")))
        assertNull(stereoPairRoles(mapOf("a" to "Left Right", "b" to "Rear Right")))
        assertNull(stereoPairRoles(mapOf("a" to "Rear Left")))
        assertNull(
            stereoPairRoles(mapOf("a" to "Rear Left", "b" to "Rear Right", "c" to "Family Room")),
        )
    }

    @Test
    fun statusTextShowsOnlyNonDefaultChannel() {
        assertEquals("Available", deviceStatusText("Available", false, ChannelMode.STEREO))
        assertEquals("Available · Selected", deviceStatusText("Available", true, ChannelMode.STEREO))
        assertEquals(
            "Available · Selected · Left only",
            deviceStatusText("Available", true, ChannelMode.LEFT),
        )
        assertEquals("AirPlay 2 · Mono", deviceStatusText("AirPlay 2", false, ChannelMode.MONO))
    }

    @Test
    fun fixOpensTheSpeakerNamedForTheMissingSide() {
        val channels = mapOf("a" to ChannelMode.LEFT, "b" to ChannelMode.LEFT)
        val names = mapOf("a" to "Rear Left", "b" to "Rear Right")
        assertEquals("b", speakerToFixChannel(channels, names))
    }

    @Test
    fun fixFallsBackToFirstNonStereoSpeaker() {
        val channels = mapOf("a" to ChannelMode.LEFT, "b" to ChannelMode.LEFT)
        val names = mapOf("a" to "Kitchen", "b" to "Den")
        assertEquals("a", speakerToFixChannel(channels, names))
        assertNull(speakerToFixChannel(mapOf("a" to ChannelMode.STEREO), names))
    }
}
