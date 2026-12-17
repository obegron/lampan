package com.egron.lampan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.egron.lampan.audio.ChannelMode
import com.egron.lampan.audio.playChannelTestTone

/** Lets the user pick which part of the stereo signal one speaker plays. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpeakerChannelSheet(
    speakerName: String,
    mode: ChannelMode,
    streaming: Boolean,
    onSelect: (ChannelMode) -> Unit,
    onDismiss: () -> Unit,
    onPlayTest: () -> Unit = ::playChannelTestTone,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        SpeakerChannelContent(speakerName, mode, streaming, onSelect, onDismiss, onPlayTest)
    }
}

@Composable
internal fun SpeakerChannelContent(
    speakerName: String,
    mode: ChannelMode,
    streaming: Boolean,
    onSelect: (ChannelMode) -> Unit,
    onDone: () -> Unit,
    onPlayTest: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 16.dp)
            .navigationBarsPadding(),
    ) {
        Text(
            "Audio channel",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            speakerName,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.heightIn(min = 12.dp))
        Column(Modifier.selectableGroup()) {
            ChannelMode.entries.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .selectable(
                            selected = option == mode,
                            role = Role.RadioButton,
                            onClick = { onSelect(option) },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = option == mode, onClick = null)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(option.label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            option.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (streaming) {
            Text(
                "Changes are heard after a moment. The test plays a low tone on " +
                    "the left channel, then a higher tone on the right.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (streaming) {
                TextButton(onClick = onPlayTest) { Text("Play left/right test") }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDone) { Text("Done") }
        }
    }
}

/** Inline suggestion shown when two selected speakers are named as a left/right pair. */
@Composable
internal fun StereoPairTip(
    leftName: String,
    rightName: String,
    onUsePair: () -> Unit,
    onDismiss: () -> Unit,
) = InlineTip(
    title = "Play as a stereo pair?",
    body = "$leftName plays the left channel and $rightName plays the right channel.",
    confirmLabel = "Use as pair",
    onConfirm = onUsePair,
    onDismiss = onDismiss,
)

/** A quiet, dismissible suggestion card with one action. */
@Composable
internal fun InlineTip(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) { Text("Not now") }
                TextButton(onClick = onConfirm) { Text(confirmLabel) }
            }
        }
    }
}

/** One quiet line warning that half of the stereo image isn't playing anywhere. */
@Composable
internal fun MissingChannelNotice(notice: String, onFix: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            notice,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onFix) { Text("Change") }
    }
}
