package com.melaik.badboda.feature.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.melaik.badboda.ui.Palette

/** A panel that slides in from the side of the player. */
@Composable
fun BoxScope.OverlayView(
    show: Boolean,
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = show,
        enter = slideInHorizontally { it },
        exit = slideOutHorizontally { it },
        modifier = modifier.align(Alignment.CenterEnd),
    ) {
        Column(
            Modifier.fillMaxHeight().safeDrawingPadding().padding(12.dp).widthIn(max = 420.dp)
                .clip(RoundedCornerShape(24.dp)).background(Palette.Surface.copy(alpha = 0.97f)),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = Palette.Accent,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
            content()
        }
    }
}
