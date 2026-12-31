package com.egron.lampan

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.stateDescription
import android.os.SystemClock
import kotlinx.coroutines.delay
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** The launcher icon's background, so the logo looks like the app icon. */
private val LogoBackground = Color(0xFF0B4541)

private val NowPlayingInfo.hasTrack: Boolean get() = title.isNotBlank()

private val NowPlayingInfo.hasControls: Boolean
    get() = canPlayPause || canSkipNext || canSkipPrevious

@Composable
private fun speakerSummary(names: List<String>): String = when (names.size) {
    0 -> stringResource(R.string.player_your_speakers)
    1 -> names.first()
    2 -> stringResource(R.string.player_two_speakers, names[0], names[1])
    else -> pluralStringResource(R.plurals.player_more_speakers, names.size - 1, names.first(), names.size - 1)
}

private fun NowPlayingInfo.subtitle(): String =
    listOf(artist, album).filter(String::isNotBlank).joinToString(" · ")

/** Compact entry point to the player, shown on the main screen while streaming. */
@Composable
internal fun NowPlayingBar(
    info: NowPlayingInfo?,
    speakerNames: List<String>,
    onOpen: () -> Unit,
    onCommand: (MediaCommand) -> Unit,
) {
    val openPlayerLabel = stringResource(R.string.player_open)
    val artwork by rememberArtwork(info?.artworkJpeg)
    val track = info?.takeIf { it.hasTrack }
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("now_playing_bar")
            // Keep the track text readable to TalkBack; only name the action.
            .semantics { onClick(label = openPlayerLabel) { onOpen(); true } },
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ArtworkOrLogo(artwork.image, size = 48.dp, corner = 10.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track?.title ?: stringResource(R.string.player_streaming_to, speakerSummary(speakerNames)),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track?.subtitle()?.ifBlank { null } ?: stringResource(R.string.player_volume_stop),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (track?.canPlayPause == true) {
                IconButton(onClick = { onCommand(MediaCommand.PlayPause) }) {
                    PlayPauseIcon(track.isPlaying)
                }
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp),
            )
        }
    }
}

/** Full-screen view of what is playing, with transport controls and a way to stop. */
@Composable
internal fun NowPlayingScreen(
    info: NowPlayingInfo?,
    speakerNames: List<String>,
    isDarkTheme: Boolean,
    volumePercent: Int,
    onVolumeChange: (Int) -> Unit,
    onCommand: (MediaCommand) -> Unit,
    onStop: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    speakerVolumes: (@Composable () -> Unit)? = null,
) {
    val artwork by rememberArtwork(info?.artworkJpeg)
    var showSpeakerVolumes by remember { mutableStateOf(false) }
    // Per-speaker volume only adds something when there is more than one speaker.
    val openSpeakerVolumes = if (speakerVolumes != null && speakerNames.size > 1) {
        { showSpeakerVolumes = true }
    } else {
        null
    }
    val colors = MaterialTheme.colorScheme
    val brandTint = ArtworkTint.from(colors.primary.toArgb(), isDarkTheme)
    val tintArgb = artwork.seedArgb?.let { ArtworkTint.from(it, isDarkTheme) } ?: brandTint
    val tint by animateColorAsState(
        targetValue = tintArgb?.let(::Color) ?: colors.background,
        animationSpec = tween(durationMillis = 600),
        label = "nowPlayingTint",
    )
    val track = info?.takeIf { it.hasTrack }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(0f to tint, 0.6f to colors.background))
            .testTag("now_playing_screen"),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            val landscape = maxWidth > maxHeight
            if (landscape) {
                // Height is scarce here: the top bar (with a compact Stop) joins the
                // controls column, which scrolls if text is very large.
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ArtworkPanel(artwork.image)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    ) {
                        PlayerTopBar(speakerNames, onClose, onStop, openSpeakerVolumes)
                        PlayerDetails(track, speakerNames, volumePercent, onVolumeChange, onCommand, compact = true)
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Stop sits in the top bar, away from the thumb's resting place,
                    // and the space it used goes to the artwork.
                    PlayerTopBar(speakerNames, onClose, onStop, openSpeakerVolumes)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ArtworkPanel(artwork.image)
                    }
                    Column(
                        modifier = Modifier.padding(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        PlayerDetails(track, speakerNames, volumePercent, onVolumeChange, onCommand)
                    }
                }
            }
        }
    }
    if (showSpeakerVolumes && speakerVolumes != null) {
        SpeakerVolumeSheet(onDismiss = { showSpeakerVolumes = false }, content = speakerVolumes)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeakerVolumeSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            content()
        }
    }
}

@Composable
private fun PlayerTopBar(
    speakerNames: List<String>,
    onClose: () -> Unit,
    onStop: () -> Unit,
    onOpenSpeakerVolumes: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose, modifier = Modifier.testTag("close_player")) {
            Icon(painterResource(R.drawable.ic_expand_more), contentDescription = stringResource(R.string.player_close))
        }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
        SpeakerChip(speakerNames, onOpenSpeakerVolumes)
        }
        Spacer(modifier = Modifier.size(8.dp))
        StopButton(onStop)
    }
}

/** Names the speakers; opens per-speaker volume when there are several. */
@Composable
private fun SpeakerChip(speakerNames: List<String>, onOpen: (() -> Unit)?) {
    val speakerVolumesLabel = stringResource(R.string.player_speakers)
    val shape = RoundedCornerShape(50)
    val color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .heightIn(min = 40.dp)
                .padding(start = 14.dp, end = if (onOpen != null) 8.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = speakerSummary(speakerNames),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (onOpen != null) {
                Icon(
                    painterResource(R.drawable.ic_expand_more),
                    contentDescription = null,
                    modifier = Modifier.padding(start = 2.dp).size(20.dp),
                )
            }
        }
    }
    if (onOpen != null) {
        Surface(
            onClick = onOpen,
            shape = shape,
            color = color,
            modifier = Modifier
                .testTag("speaker_chip")
                .semantics { onClick(label = speakerVolumesLabel) { onOpen(); true } },
            content = content,
        )
    } else {
        Surface(shape = shape, color = color, content = content)
    }
}

@Composable
private fun ArtworkPanel(image: ImageBitmap?) {
    // A thumbnail-sized hero (very large text, short screens) is clutter, not a hero.
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        if (maxHeight >= 96.dp) ArtworkCrossfade(image)
    }
}

@Composable
private fun ArtworkCrossfade(image: ImageBitmap?) {
    Crossfade(targetState = image, animationSpec = tween(400), label = "artwork") { current ->
        Box(
            modifier = Modifier
                .sizeIn(maxWidth = 320.dp, maxHeight = 320.dp)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            if (current != null) {
                Image(
                    bitmap = current,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(24.dp)),
                )
            } else {
                LogoMark(modifier = Modifier.fillMaxSize(0.75f).testTag("player_logo"))
            }
        }
    }
}

@Composable
private fun ColumnScope.PlayerDetails(
    track: NowPlayingInfo?,
    speakerNames: List<String>,
    volumePercent: Int,
    onVolumeChange: (Int) -> Unit,
    onCommand: (MediaCommand) -> Unit,
    compact: Boolean = false,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = track?.title ?: stringResource(R.string.player_streaming_phone),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = if (compact) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        val subtitle = track?.subtitle()?.ifBlank { null }
            ?: if (track == null) stringResource(R.string.player_play_something, speakerSummary(speakerNames)) else null
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (track?.durationMs != null && track.positionMs != null) {
        PositionRow(track, onCommand)
    }
    if (track != null && track.hasControls) {
        TransportRow(track, onCommand, playSize = if (compact) 56.dp else 72.dp)
    }
    VolumeRow(volumePercent, onVolumeChange)
}

/** Elapsed time and length; draggable to jump when the source app allows seeking. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PositionRow(track: NowPlayingInfo, onCommand: (MediaCommand) -> Unit) {
    val duration = track.durationMs ?: return
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(track.isPlaying, track.positionReadAtMs) {
        now = SystemClock.elapsedRealtime()
        while (track.isPlaying) {
            delay(500)
            now = SystemClock.elapsedRealtime()
        }
    }
    var dragging by remember(track.title) { mutableStateOf<Float?>(null) }
    val shown = dragging?.toLong() ?: track.positionAt(now) ?: 0L
    // While playing, describe the position in 10-second steps so TalkBack
    // doesn't re-read it every half second; dragging reports it exactly.
    val spokenPosition = if (dragging != null) shown else shown / 10_000 * 10_000
    val songPositionLabel = stringResource(R.string.player_song_position)
    val timeLabel = stringResource(R.string.player_time_of, formatTrackTime(spokenPosition), formatTrackTime(duration))
    Column(modifier = Modifier.fillMaxWidth()) {
        if (track.canSeek) {
            Slider(
                value = shown.toFloat(),
                onValueChange = { dragging = it },
                onValueChangeFinished = {
                    dragging?.let { onCommand(MediaCommand.SeekTo(it.toLong())) }
                    dragging = null
                },
                valueRange = 0f..duration.toFloat(),
                // Thinner than the volume slider so the two don't read as the same control.
                track = { FlatTrack(it, Modifier.height(6.dp)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("seek_bar")
                    .semantics {
                        contentDescription = songPositionLabel
                        stateDescription = timeLabel
                    },
            )
        } else {
            LinearProgressIndicator(
                progress = { (shown.toFloat() / duration).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
                    .height(6.dp)
                    .testTag("song_progress")
                    .semantics { stateDescription = timeLabel },
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                drawStopIndicator = {},
            )
        }
        val timeStyle = MaterialTheme.typography.bodySmall
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(formatTrackTime(shown), style = timeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.weight(1f))
            Text(formatTrackTime(duration), style = timeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

internal fun formatTrackTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = totalSeconds % 3600 / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/** The flat slider track used by Lampan's volume sliders. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FlatTrack(state: SliderState, modifier: Modifier = Modifier) {
    SliderDefaults.Track(
        state,
        modifier = modifier,
        colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant),
        drawStopIndicator = null,
        drawTick = { _, _ -> },
    )
}

@Composable
private fun TransportRow(track: NowPlayingInfo, onCommand: (MediaCommand) -> Unit, playSize: Dp) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Unsupported buttons keep their space so play/pause stays centred.
        SideButton(track.canSkipPrevious, R.drawable.ic_skip_previous, stringResource(R.string.player_previous)) {
            onCommand(MediaCommand.Previous)
        }
        if (track.canPlayPause) {
            FilledIconButton(
                onClick = { onCommand(MediaCommand.PlayPause) },
                modifier = Modifier.size(playSize).testTag("play_pause"),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                PlayPauseIcon(track.isPlaying, size = playSize / 2)
            }
        } else {
            Spacer(modifier = Modifier.size(playSize))
        }
        SideButton(track.canSkipNext, R.drawable.ic_skip_next, stringResource(R.string.player_next)) {
            onCommand(MediaCommand.Next)
        }
    }
}

@Composable
private fun SideButton(visible: Boolean, icon: Int, label: String, onClick: () -> Unit) {
    if (visible) {
        IconButton(onClick = onClick, modifier = Modifier.size(56.dp)) {
            Icon(
                painter = painterResource(icon),
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(32.dp),
            )
        }
    } else {
        Spacer(modifier = Modifier.size(56.dp))
    }
}

@Composable
private fun PlayPauseIcon(isPlaying: Boolean, size: Dp = 24.dp) {
    Icon(
        painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
        contentDescription = if (isPlaying) stringResource(R.string.player_pause) else stringResource(R.string.player_play),
        modifier = Modifier.size(size),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VolumeRow(volumePercent: Int, onVolumeChange: (Int) -> Unit) {
    val allVolumeLabel = stringResource(R.string.player_all_volume)
    var dragging by remember { mutableStateOf<Float?>(null) }
    val value = dragging ?: volumePercent.toFloat()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_volume),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Slider(
            value = value,
            onValueChange = { next ->
                val previous = value.roundToInt()
                dragging = next
                if (next.roundToInt() != previous) onVolumeChange(next.roundToInt())
            },
            onValueChangeFinished = {
                dragging?.let { onVolumeChange(it.roundToInt()) }
                dragging = null
            },
            valueRange = 0f..100f,
            // Lighter than the main screen's sliders, still thicker than the seek bar.
            track = { FlatTrack(it, Modifier.height(10.dp)) },
            modifier = Modifier
                .weight(1f)
                .testTag("player_volume")
                .semantics { contentDescription = allVolumeLabel },
        )
        Text(
            stringResource(R.string.speaker_percent, value.roundToInt()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 40.dp),
        )
    }
}

@Composable
private fun StopButton(onStop: () -> Unit) {
    val stopStreamLabel = stringResource(R.string.player_stop_stream)
    OutlinedButton(
        onClick = onStop,
        modifier = Modifier
            .heightIn(min = 40.dp)
            .testTag("player_stop")
            .semantics { contentDescription = stopStreamLabel },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) {
        // The top bar is short of width; TalkBack still hears "Stop streaming".
        Text(stringResource(R.string.player_stop))
    }
}

@Composable
private fun ArtworkOrLogo(image: ImageBitmap?, size: Dp, corner: Dp) {
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(RoundedCornerShape(corner)),
        )
    } else {
        LogoMark(modifier = Modifier.size(size))
    }
}

@Composable
private fun LogoMark(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(LogoBackground),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.fillMaxSize(),
        )
    }
}
