package com.melaik.badboda.core.ui

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.ripple
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

val LocalFocusRingColor = staticCompositionLocalOf { Color(0xFFFFB37A) }

/**
 * The normal ripple for touches, plus a clear ring when the item has the focus (TV remote,
 * keyboard). With touch nothing changes, because touched items don't take the focus.
 */
object FocusRingIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = FocusRingNode(interactionSource)
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 0x7f0c05
}

private class FocusRingNode(private val source: InteractionSource) :
    DelegatingNode(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private var focused = 0

    init {
        delegate(ripple().create(source))
    }

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect {
                when (it) {
                    is FocusInteraction.Focus -> focused++
                    is FocusInteraction.Unfocus -> focused = (focused - 1).coerceAtLeast(0)
                    else -> return@collect
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (focused > 0) {
            val color = currentValueOf(LocalFocusRingColor)
            val w = 3.dp.toPx()
            val r = 14.dp.toPx().coerceAtMost(size.minDimension / 2)
            drawRoundRect(Color.White.copy(alpha = 0.12f), cornerRadius = CornerRadius(r))
            // accent ring with a white line inside it, so it shows on any colour (also on
            // buttons that are the accent colour themselves)
            drawRoundRect(
                color,
                topLeft = Offset(w / 2, w / 2),
                size = Size(size.width - w, size.height - w),
                cornerRadius = CornerRadius(r),
                style = Stroke(w),
            )
            val i = w + 1.dp.toPx()
            drawRoundRect(
                Color.White,
                topLeft = Offset(i, i),
                size = Size(size.width - i * 2, size.height - i * 2),
                cornerRadius = CornerRadius((r - w).coerceAtLeast(0f)),
                style = Stroke(1.5.dp.toPx()),
            )
        }
    }
}

/** Put inside MaterialTheme: focus ring for plain clickables, stronger focus tint for buttons. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusLocals(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalIndication provides FocusRingIndication,
        LocalFocusRingColor provides MaterialTheme.colorScheme.primary,
        LocalRippleConfiguration provides RippleConfiguration(
            rippleAlpha = RippleAlpha(draggedAlpha = 0.16f, focusedAlpha = 0.38f, hoveredAlpha = 0.08f, pressedAlpha = 0.10f),
        ),
        content = content,
    )
}
