package com.melaik.badboda.feature.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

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
