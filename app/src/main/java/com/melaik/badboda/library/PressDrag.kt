package com.melaik.badboda.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.indication
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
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
    // TV remote / keyboard: OK opens, holding OK (or the menu key) is the long press
    val focusSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    var focused by remember { androidx.compose.runtime.mutableStateOf(false) }
    val heldLong = remember { booleanArrayOf(false) }
    androidx.compose.runtime.LaunchedEffect(focused) {
        scale.animateTo(if (focused) 1.04f else 1f, spring(dampingRatio = 0.7f))
    }
    this
        .onFocusChanged { focused = it.isFocused }
        .onKeyEvent { e ->
            val n = e.nativeKeyEvent
            when (n.keyCode) {
                android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER,
                android.view.KeyEvent.KEYCODE_NUMPAD_ENTER, android.view.KeyEvent.KEYCODE_BUTTON_A -> {
                    if (n.action == android.view.KeyEvent.ACTION_DOWN) {
                        if (n.repeatCount == 0) heldLong[0] = false
                        if (n.isLongPress && !heldLong[0]) {
                            heldLong[0] = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            long.value()
                        }
                    } else if (n.action == android.view.KeyEvent.ACTION_UP) {
                        if (heldLong[0]) release.value() else click.value()
                        heldLong[0] = false
                    }
                    true
                }
                android.view.KeyEvent.KEYCODE_MENU -> {
                    if (n.action == android.view.KeyEvent.ACTION_UP) {
                        long.value()
                        release.value()
                    }
                    true
                }
                else -> false
            }
        }
        .focusable(interactionSource = focusSource)
        .indication(focusSource, androidx.compose.foundation.LocalIndication.current)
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

/**
 * Pull the item to the right to show a few buttons behind it (always the physical right,
 * also in Arabic). Pull it back, tap it, or open another one to close.
 */
@androidx.compose.runtime.Composable
fun SwipeReveal(
    revealed: Boolean,
    onReveal: (Boolean) -> Unit,
    vertical: Boolean,
    actions: List<Triple<androidx.compose.ui.graphics.vector.ImageVector, String, () -> Unit>>,
    modifier: Modifier = Modifier,
    content: @androidx.compose.runtime.Composable () -> Unit,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val button = 46.dp
    val width = if (vertical) button + 8.dp else button * actions.size + 8.dp
    val max = with(density) { width.toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val latestReveal = rememberUpdatedState(onReveal)
    androidx.compose.runtime.LaunchedEffect(revealed) {
        offset.animateTo(if (revealed) max else 0f, spring(dampingRatio = 0.75f, stiffness = 500f))
    }
    androidx.compose.foundation.layout.Box(modifier) {
        val shown = (offset.value / max).coerceIn(0f, 1f)
        if (shown > 0f) {
            val buttons: @androidx.compose.runtime.Composable () -> Unit = {
                actions.forEach { (icon, label, onClick) ->
                    androidx.compose.material3.IconButton(
                        onClick = onClick,
                        modifier = Modifier.size(button),
                    ) {
                        androidx.compose.foundation.layout.Box(
                            Modifier.size(38.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                .background(androidx.compose.material3.MaterialTheme.colorScheme.primary),
                            contentAlignment = androidx.compose.ui.Alignment.Center,
                        ) {
                            androidx.compose.material3.Icon(
                                icon,
                                label,
                                tint = androidx.compose.material3.MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            val place = Modifier.align(androidx.compose.ui.AbsoluteAlignment.CenterLeft)
                .graphicsLayer { alpha = shown; scaleX = 0.7f + 0.3f * shown; scaleY = 0.7f + 0.3f * shown }
            if (vertical) {
                androidx.compose.foundation.layout.Column(place) { buttons() }
            } else {
                androidx.compose.foundation.layout.Row(place) { buttons() }
            }
        }
        androidx.compose.foundation.layout.Box(
            Modifier
                .absoluteOffset { androidx.compose.ui.unit.IntOffset(offset.value.toInt(), 0) }
                .pointerInput(max) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val open = offset.value > max * 0.45f
                            scope.launch { offset.animateTo(if (open) max else 0f, spring(dampingRatio = 0.75f, stiffness = 500f)) }
                            latestReveal.value(open)
                        },
                        onDragCancel = {
                            scope.launch { offset.animateTo(if (revealed) max else 0f) }
                        },
                    ) { change, amount ->
                        change.consume()
                        // a little past the end, with resistance
                        val next = offset.value + amount
                        val limited = if (next > max) max + (next - max) * 0.25f else next.coerceAtLeast(0f)
                        scope.launch { offset.snapTo(limited.coerceAtMost(max * 1.3f)) }
                    }
                },
        ) { content() }
    }
}
