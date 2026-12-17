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
        setOf(StereoSide.LEFT) -> "Left channel isn't playing on any speaker."
        setOf(StereoSide.RIGHT) -> "Right channel isn't playing on any speaker."
        else -> null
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
