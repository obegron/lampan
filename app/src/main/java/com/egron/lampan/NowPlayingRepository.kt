package com.egron.lampan

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shares the current track between [AudioCaptureService] and the UI.
 *
 * Both run in the same process, and artwork can be up to 1 MB, so a
 * StateFlow is used rather than a broadcast extra.
 */
object NowPlayingRepository {
    private val state = MutableStateFlow<NowPlayingInfo?>(null)
    val info: StateFlow<NowPlayingInfo?> = state.asStateFlow()

    @Volatile
    var commandSink: ((MediaCommand) -> Unit)? = null

    fun publish(info: NowPlayingInfo?) {
        state.value = info
    }

    fun clear() {
        commandSink = null
        state.value = null
    }

    fun send(command: MediaCommand) {
        val sink = commandSink ?: return
        // Flip the icon immediately; the next media-session callback corrects it.
        if (command == MediaCommand.PlayPause) {
            state.update { it?.copy(isPlaying = !it.isPlaying) }
        }
        sink(command)
    }
}
