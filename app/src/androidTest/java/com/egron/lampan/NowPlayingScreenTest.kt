package com.egron.lampan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.egron.lampan.ui.theme.LampanTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NowPlayingScreenTest {
    @get:Rule val compose = createComposeRule()

    private val track = NowPlayingInfo(
        sourcePackage = "com.example.music",
        title = "Harbour Lights",
        artist = "The Lamps",
        album = "Evening",
        isPlaying = true,
        canPlayPause = true,
        canSkipNext = true,
        canSkipPrevious = true,
    )

    private fun show(
        info: NowPlayingInfo?,
        onCommand: (MediaCommand) -> Unit = {},
        onStop: () -> Unit = {},
    ) {
        compose.setContent {
            LampanTheme(darkTheme = true) {
                NowPlayingScreen(
                    info = info,
                    speakerNames = listOf("Kitchen"),
                    isDarkTheme = true,
                    volumePercent = 40,
                    onVolumeChange = {},
                    onCommand = onCommand,
                    onStop = onStop,
                    onClose = {},
                )
            }
        }
    }

    @Test fun showsTrackAndSendsCommands() {
        val sent = mutableListOf<MediaCommand>()
        show(track, onCommand = sent::add)
        compose.onNodeWithText("Harbour Lights").assertIsDisplayed()
        compose.onNodeWithText("The Lamps · Evening").assertIsDisplayed()
        compose.onNodeWithContentDescription("Previous track").performClick()
        compose.onNodeWithContentDescription("Pause").performClick()
        compose.onNodeWithContentDescription("Next track").performClick()
        assertEquals(listOf(MediaCommand.Previous, MediaCommand.PlayPause, MediaCommand.Next), sent)
    }

    @Test fun playPauseLabelFollowsState() {
        var info by mutableStateOf(track)
        compose.setContent {
            LampanTheme(darkTheme = false) {
                NowPlayingScreen(
                    info = info, speakerNames = emptyList(), isDarkTheme = false,
                    volumePercent = 40, onVolumeChange = {}, onCommand = {},
                    onStop = {}, onClose = {},
                )
            }
        }
        compose.onNodeWithContentDescription("Pause").assertIsDisplayed()
        info = track.copy(isPlaying = false)
        compose.onNodeWithContentDescription("Play").assertIsDisplayed()
    }

    @Test fun seekBarShowsTimeAndOnlyWhenSeekable() {
        val timed = track.copy(positionMs = 65_000, durationMs = 240_000, isPlaying = false)
        show(timed.copy(canSeek = true))
        compose.onNodeWithTag("seek_bar").assertIsDisplayed()
        compose.onNodeWithText("1:05").assertIsDisplayed()
        compose.onNodeWithText("4:00").assertIsDisplayed()
    }

    @Test fun progressWithoutSeekingIsReadOnly() {
        show(track.copy(positionMs = 65_000, durationMs = 240_000, isPlaying = false, canSeek = false))
        compose.onNodeWithTag("song_progress").assertIsDisplayed()
        compose.onNodeWithTag("seek_bar").assertDoesNotExist()
    }

    @Test fun speakerChipOpensPerSpeakerVolumesWithSeveralSpeakers() {
        compose.setContent {
            LampanTheme(darkTheme = true) {
                NowPlayingScreen(
                    info = track, speakerNames = listOf("Kitchen", "Living room"), isDarkTheme = true,
                    volumePercent = 40, onVolumeChange = {}, onCommand = {},
                    onStop = {}, onClose = {},
                    speakerVolumes = { androidx.compose.material3.Text("Per-speaker volumes") },
                )
            }
        }
        compose.onNodeWithText("Per-speaker volumes").assertDoesNotExist()
        compose.onNodeWithTag("speaker_chip").performClick()
        compose.onNodeWithText("Per-speaker volumes").assertIsDisplayed()
    }

    @Test fun singleSpeakerChipIsNotAButton() {
        show(track)
        compose.onNodeWithTag("speaker_chip").assertDoesNotExist()
        compose.onNodeWithText("Kitchen").assertIsDisplayed()
    }

    @Test fun unsupportedControlsAreHidden() {
        show(track.copy(canPlayPause = false, canSkipNext = false, canSkipPrevious = false))
        compose.onNodeWithTag("play_pause").assertDoesNotExist()
        compose.onNodeWithContentDescription("Next track").assertDoesNotExist()
        compose.onNodeWithContentDescription("Previous track").assertDoesNotExist()
    }

    @Test fun withoutTrackShowsLogoAndStopStillWorks() {
        var stopped = false
        show(null, onStop = { stopped = true })
        compose.onNodeWithTag("player_logo").assertIsDisplayed()
        compose.onNodeWithText("Streaming from your phone").assertIsDisplayed()
        compose.onNodeWithTag("play_pause").assertDoesNotExist()
        compose.onNodeWithTag("player_stop").performClick()
        assertEquals(true, stopped)
    }
}
