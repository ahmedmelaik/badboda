package com.melaik.badboda.feature.music

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Current sleep timer: either a clock time or "at the end of this track". */
data class SleepTimerState(
    val endAtMillis: Long? = null,
    val endOfTrack: Boolean = false,
)

/**
 * Sleep timer shared by the UI and [MusicService]: the service watches it and
 * pauses the music (fading out) when time is up or the track ends.
 */
object SleepTimer {
    private val state = MutableStateFlow<SleepTimerState?>(null)
    val current: StateFlow<SleepTimerState?> = state.asStateFlow()

    fun startMinutes(minutes: Int) {
        state.value = SleepTimerState(endAtMillis = System.currentTimeMillis() + minutes * 60_000L)
    }

    fun startEndOfTrack() {
        state.value = SleepTimerState(endOfTrack = true)
    }

    fun cancel() {
        state.value = null
    }
}
