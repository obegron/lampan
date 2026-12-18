package com.egron.lampan

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertCountEquals
import com.egron.lampan.audio.ChannelMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SpeakerChannelSheetTest {
    @get:Rule val compose = createComposeRule()
    private val mode = mutableStateOf(ChannelMode.STEREO)
    private val selections = mutableListOf<ChannelMode>()
    private var doneCount = 0

    private fun show(streaming: Boolean = false) {
        compose.setContent {
            MaterialTheme {
                SpeakerChannelContent(
                    speakerName = "Rear Left",
                    mode = mode.value,
                    streaming = streaming,
                    onSelect = { selections += it; mode.value = it },
                    onDone = { doneCount++ },
                )
            }
        }
    }

    private fun option(label: String) =
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
            .and(androidx.compose.ui.test.hasText(label)))

    @Test
    fun showsFourRadioOptionsWithStereoSelected() {
        show()
        compose.onNodeWithText("Rear Left").assertIsDisplayed()
        compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertCountEquals(4)
        option("Stereo").assertIsSelected()
        option("Left only").assertIsNotSelected()
    }

    @Test
    fun selectingAppliesImmediatelyAndKeepsSheetOpen() {
        show()
        option("Left only").performClick()
        assertEquals(listOf(ChannelMode.LEFT), selections)
        option("Left only").assertIsSelected()
        assertEquals(0, doneCount)
        compose.onNodeWithText("Done").performClick()
        assertEquals(1, doneCount)
    }

    @Test
    fun streamingHintOnlyWhileStreaming() {
        show(streaming = false)
        compose.onAllNodesWithText("Changes are heard after a moment.").assertCountEquals(0)
    }

    @Test
    fun missingChannelWarningOffersFix() {
        var fixes = 0
        compose.setContent {
            MaterialTheme {
                MissingChannelWarning(
                    notice = "No speaker is playing the right channel.",
                    onFix = { fixes++ },
                )
            }
        }
        compose.onNodeWithText("No speaker is playing the right channel.").assertIsDisplayed()
        compose.onNodeWithText("Fix").performClick()
        assertEquals(1, fixes)
    }

    @Test
    fun pairConfirmationOffersUndoAndTestWhileStreaming() {
        var undone = 0
        compose.setContent {
            MaterialTheme {
                StereoPairConfirmation(
                    leftName = "Rear Left",
                    rightName = "Rear Right",
                    streaming = true,
                    onUndo = { undone++ },
                    onPlayTest = {},
                    onDone = {},
                )
            }
        }
        compose.onNodeWithText("Stereo pair on").assertIsDisplayed()
        compose.onNodeWithText("Play test").assertIsDisplayed()
        compose.onNodeWithText("Undo").performClick()
        assertEquals(1, undone)
    }
}
