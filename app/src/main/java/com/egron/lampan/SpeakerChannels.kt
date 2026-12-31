package com.egron.lampan

import android.content.Context
import com.egron.lampan.audio.ChannelMode

internal enum class StereoSide { LEFT, RIGHT }

/** Sides of the stereo image that no speaker in [modes] plays. */
internal fun missingSides(modes: Collection<ChannelMode>): Set<StereoSide> {
    if (modes.isEmpty() || modes.any { it == ChannelMode.STEREO || it == ChannelMode.MONO }) {
        return emptySet()
    }
    return buildSet {
        if (ChannelMode.LEFT !in modes) add(StereoSide.LEFT)
        if (ChannelMode.RIGHT !in modes) add(StereoSide.RIGHT)
    }
}

/**
 * The speaker to open when fixing a missing channel: prefer one whose name
 * marks it as the missing side (e.g. "Rear Right" when right is missing),
 * then any speaker not on Stereo.
 */
internal fun <K> speakerToFixChannel(
    channels: Map<K, ChannelMode>,
    names: Map<K, String>,
): K? {
    val missing = missingSides(channels.values).singleOrNull() ?: return null
    val word = if (missing == StereoSide.LEFT) leftWord else rightWord
    val other = if (missing == StereoSide.LEFT) rightWord else leftWord
    return channels.keys.firstOrNull { key ->
        val name = names[key].orEmpty()
        word.containsMatchIn(name) && !other.containsMatchIn(name)
    } ?: channels.entries.firstOrNull { it.value != ChannelMode.STEREO }?.key
}

private val leftWord = Regex("""\bleft\b""", RegexOption.IGNORE_CASE)
private val rightWord = Regex("""\bright\b""", RegexOption.IGNORE_CASE)

/**
 * Suggests LEFT/RIGHT roles when [names] (key -> speaker name) are exactly two
 * speakers whose names clearly mark one as left and the other as right.
 */
internal fun <K> stereoPairRoles(names: Map<K, String>): Map<K, ChannelMode>? {
    if (names.size != 2) return null
    val roles = names.mapValues { (_, name) ->
        val left = leftWord.containsMatchIn(name)
        val right = rightWord.containsMatchIn(name)
        when {
            left && !right -> ChannelMode.LEFT
            right && !left -> ChannelMode.RIGHT
            else -> return null
        }
    }
    return roles.takeIf { it.values.toSet() == setOf(ChannelMode.LEFT, ChannelMode.RIGHT) }
}

internal fun ChannelMode.label(context: Context): String = when (this) {
    ChannelMode.STEREO -> context.getString(R.string.channel_label_stereo)
    ChannelMode.LEFT -> context.getString(R.string.channel_label_left)
    ChannelMode.RIGHT -> context.getString(R.string.channel_label_right)
    ChannelMode.MONO -> context.getString(R.string.channel_label_mono)
}

internal fun ChannelMode.description(context: Context): String = when (this) {
    ChannelMode.STEREO -> context.getString(R.string.channel_description_stereo)
    ChannelMode.LEFT -> context.getString(R.string.channel_description_left)
    ChannelMode.RIGHT -> context.getString(R.string.channel_description_right)
    ChannelMode.MONO -> context.getString(R.string.channel_description_mono)
}

internal fun ChannelMode.spokenLabel(context: Context): String = when (this) {
    ChannelMode.STEREO -> context.getString(R.string.channel_spokenlabel_stereo)
    ChannelMode.LEFT -> context.getString(R.string.channel_spokenlabel_left)
    ChannelMode.RIGHT -> context.getString(R.string.channel_spokenlabel_right)
    ChannelMode.MONO -> context.getString(R.string.channel_spokenlabel_mono)
}

internal fun missingChannelNoticeId(modes: Collection<ChannelMode>): Int? =
    when (missingSides(modes)) {
        setOf(StereoSide.LEFT) -> R.string.channel_missing_left
        setOf(StereoSide.RIGHT) -> R.string.channel_missing_right
        else -> null
    }

internal fun missingChannelNotice(context: Context, modes: Collection<ChannelMode>): String? =
    missingChannelNoticeId(modes)?.let(context::getString)

internal fun deviceStatusTextId(selected: Boolean, channel: ChannelMode): Int? = when {
    selected && channel != ChannelMode.STEREO -> R.string.channel_device_selected_mode
    selected -> R.string.channel_device_selected
    channel != ChannelMode.STEREO -> R.string.channel_device_mode
    else -> null
}

internal fun deviceStatusText(context: Context, baseStatus: String, selected: Boolean, channel: ChannelMode): String =
    when (val id = deviceStatusTextId(selected, channel)) {
        null -> baseStatus
        R.string.channel_device_selected -> context.getString(id, baseStatus)
        else -> context.getString(id, baseStatus, channel.label(context))
    }
