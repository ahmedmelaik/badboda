package com.melaik.badboda.core.common

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember

/**
 * Where each list was scrolled to, kept while the app runs: coming back from a folder, another
 * tab or the player puts you at the same spot instead of the top.
 */
object ScrollMemory {
    private val spots = HashMap<String, Pair<Int, Int>>()

    fun get(key: String): Pair<Int, Int> = synchronized(spots) { spots[key] } ?: (0 to 0)
    fun put(key: String, index: Int, offset: Int) = synchronized(spots) { spots[key] = index to offset }
    fun forget(key: String) = synchronized(spots) { spots.remove(key) }
}

@Composable
fun rememberListSpot(key: String): LazyListState {
    val state = remember(key) { ScrollMemory.get(key).let { (i, o) -> LazyListState(i, o) } }
    DisposableEffect(key, state) {
        onDispose { ScrollMemory.put(key, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) }
    }
    return state
}

@Composable
fun rememberGridSpot(key: String): LazyGridState {
    val state = remember(key) { ScrollMemory.get(key).let { (i, o) -> LazyGridState(i, o) } }
    DisposableEffect(key, state) {
        onDispose { ScrollMemory.put(key, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) }
    }
    return state
}

@Composable
fun rememberStaggeredSpot(key: String): LazyStaggeredGridState {
    val state = remember(key) { ScrollMemory.get(key).let { (i, o) -> LazyStaggeredGridState(i, o) } }
    DisposableEffect(key, state) {
        onDispose { ScrollMemory.put(key, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) }
    }
    return state
}
