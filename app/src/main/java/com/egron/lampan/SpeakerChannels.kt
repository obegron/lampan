package com.egron.lampan

import com.egron.lampan.audio.ChannelMode

internal val ChannelMode.label: String
    get() = when (this) {
        ChannelMode.STEREO -> "Stereo"
        ChannelMode.LEFT -> "Left only"
        ChannelMode.RIGHT -> "Right only"
        ChannelMode.MONO -> "Mono"
    }

internal val ChannelMode.description: String
    get() = when (this) {
        ChannelMode.STEREO -> "Both channels (default)"
        ChannelMode.LEFT -> "For the left speaker of a pair"
        ChannelMode.RIGHT -> "For the right speaker of a pair"
        ChannelMode.MONO -> "Left and right mixed together"
    }

internal val ChannelMode.spokenLabel: String
    get() = when (this) {
        ChannelMode.STEREO -> "stereo"
        ChannelMode.LEFT -> "left channel only"
        ChannelMode.RIGHT -> "right channel only"
        ChannelMode.MONO -> "mono"
    }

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

internal fun missingChannelNotice(modes: Collection<ChannelMode>): String? =
    when (missingSides(modes)) {
        setOf(StereoSide.LEFT) -> "No speaker is playing the left channel."
        setOf(StereoSide.RIGHT) -> "No speaker is playing the right channel."
        else -> null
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

internal fun deviceStatusText(
    baseStatus: String,
    selected: Boolean,
    channel: ChannelMode,
): String = buildString {
    append(baseStatus)
    if (selected) append(" · Selected")
    if (channel != ChannelMode.STEREO) append(" · ").append(channel.label)
}
