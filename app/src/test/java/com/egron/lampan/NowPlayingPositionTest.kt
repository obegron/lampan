package com.egron.lampan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NowPlayingPositionTest {
    private val track = NowPlayingInfo(
        sourcePackage = "com.example.music",
        title = "Harbour Lights",
        positionMs = 60_000,
        durationMs = 240_000,
        isPlaying = true,
        positionReadAtMs = 1_000,
    )

    @Test fun advancesWhilePlaying() {
        assertEquals(65_000L, track.positionAt(6_000))
    }

    @Test fun holdsWhilePaused() {
        assertEquals(60_000L, track.copy(isPlaying = false).positionAt(6_000))
    }

    @Test fun neverPassesTheEnd() {
        assertEquals(240_000L, track.positionAt(1_000_000))
    }

    @Test fun ignoresClockGoingBackwards() {
        assertEquals(60_000L, track.positionAt(0))
    }

    @Test fun unknownPositionStaysUnknown() {
        assertNull(track.copy(positionMs = null).positionAt(6_000))
    }

    @Test fun formatsMinutesAndHours() {
        assertEquals("0:00", formatTrackTime(0))
        assertEquals("0:05", formatTrackTime(5_999))
        assertEquals("4:00", formatTrackTime(240_000))
        assertEquals("1:02:03", formatTrackTime(3_723_000))
    }
}
