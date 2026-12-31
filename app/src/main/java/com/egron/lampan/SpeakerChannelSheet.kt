package com.egron.lampan

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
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
            // Scrolls when large text makes the options taller than the sheet.
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 16.dp)
            .navigationBarsPadding(),
    ) {
        Text(
            stringResource(R.string.channel_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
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
                        )
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = option == mode, onClick = null)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(option.label(LocalContext.current), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            option.description(LocalContext.current),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (streaming) {
            Text(
                stringResource(R.string.channel_test_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (streaming) {
                TextButton(onClick = onPlayTest) { Text(stringResource(R.string.channel_test)) }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDone) { Text(stringResource(R.string.channel_done)) }
        }
    }
}

internal data class TipAction(val label: String, val onClick: () -> Unit)

/** A quiet suggestion or confirmation card. TalkBack announces it when it appears. */
@Composable
internal fun InlineTip(
    title: String,
    body: String,
    actions: List<TipAction>,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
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
                actions.forEach { action ->
                    TextButton(onClick = action.onClick) { Text(action.label) }
                }
            }
        }
    }
}

/** Suggestion shown when two selected speakers are named as a left/right pair. */
@Composable
internal fun StereoPairTip(onUsePair: () -> Unit, onNotNow: () -> Unit) = InlineTip(
    title = stringResource(R.string.channel_pair_title),
    body = stringResource(R.string.channel_pair_help),
    actions = listOf(TipAction(stringResource(R.string.channel_not_now), onNotNow), TipAction(stringResource(R.string.channel_use_pair), onUsePair)),
)

/** Confirms stringResource(R.string.channel_use_pair) in place of the tip, with undo and a way to hear it. */
@Composable
internal fun StereoPairConfirmation(
    leftName: String,
    rightName: String,
    streaming: Boolean,
    onUndo: () -> Unit,
    onPlayTest: () -> Unit,
    onDone: () -> Unit,
) = InlineTip(
    title = stringResource(R.string.channel_pair_on),
    body = stringResource(R.string.channel_pair_confirmation, leftName, rightName),
    actions = buildList {
        add(TipAction(stringResource(R.string.channel_undo), onUndo))
        if (streaming) add(TipAction(stringResource(R.string.channel_play_test), onPlayTest))
        add(TipAction(stringResource(R.string.channel_done), onDone))
    },
)

/** Warns that half of the stereo image isn't playing on any speaker. */
@Composable
internal fun MissingChannelWarning(notice: String, onFix: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_warning),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                notice,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onFix) {
                Text(stringResource(R.string.channel_fix), color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}
