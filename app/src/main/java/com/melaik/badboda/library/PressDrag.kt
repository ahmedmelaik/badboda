package com.melaik.badboda.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign

/**
 * Tap and long-press, plus a "rubber band" feel: after a long press the item can be pulled a
 * little with the finger (it resists more the further you pull) and springs back when let go.
 * Nothing is actually moved.
 */
fun Modifier.pressAndStretch(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onLongRelease: () -> Unit = {},
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val offset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scale = remember { Animatable(1f) }
    val click = rememberUpdatedState(onClick)
    val long = rememberUpdatedState(onLongClick)
    val release = rememberUpdatedState(onLongRelease)
    this
        .pointerInput(Unit) {
            val maxPull = 36.dp.toPx()
            fun stretch(d: Float): Float = sign(d) * maxPull * (1f - exp(-abs(d) / (maxPull * 2.2f)))
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var tapped = false
                val endedEarly = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                        if (change.changedToUp()) {
                            tapped = !change.isConsumed
                            return@withTimeoutOrNull true
                        }
                        val moved = (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                        if (change.isConsumed || moved) return@withTimeoutOrNull true
                    }
                    @Suppress("UNREACHABLE_CODE")
                    true
                }
                if (endedEarly != null) {
                    if (tapped) {
                        scope.launch {
                            scale.animateTo(0.96f, spring(stiffness = Spring.StiffnessHigh))
                            scale.animateTo(1f, spring(dampingRatio = 0.5f))
                        }
                        click.value()
                    }
                    return@awaitEachGesture
                }
                // long press
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                long.value()
                scope.launch { scale.animateTo(1.04f, spring(dampingRatio = 0.6f)) }
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val d = change.position - down.position
                    change.consume()
                    scope.launch { offset.snapTo(Offset(stretch(d.x), stretch(d.y))) }
                }
                scope.launch {
                    offset.animateTo(Offset.Zero, spring(dampingRatio = 0.42f, stiffness = 420f))
                }
                scope.launch { scale.animateTo(1f, spring(dampingRatio = 0.5f)) }
                release.value()
            }
        }
        .graphicsLayer {
            translationX = offset.value.x
            translationY = offset.value.y
            scaleX = scale.value
            scaleY = scale.value
        }
}
