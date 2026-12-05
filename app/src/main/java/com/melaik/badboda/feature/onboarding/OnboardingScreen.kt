package com.melaik.badboda.feature.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.melaik.badboda.R
import com.melaik.badboda.core.model.BadbodaThemeStyle
import com.melaik.badboda.core.ui.designsystem.AppIcons
import com.melaik.badboda.core.ui.theme.colorScheme
import com.melaik.badboda.core.ui.theme.displayName
import com.melaik.badboda.core.ui.theme.spec
import kotlinx.coroutines.launch

private data class FeaturePage(
    val icon: ImageVector,
    val extraIcons: List<ImageVector>,
    val title: Int,
    val description: Int,
)

private val featurePages = listOf(
    FeaturePage(AppIcons.Player, listOf(AppIcons.MusicNote, AppIcons.Video), R.string.onboarding_welcome_title, R.string.onboarding_welcome_desc),
    FeaturePage(AppIcons.Folder, listOf(AppIcons.Video, AppIcons.Playlist), R.string.onboarding_videos_title, R.string.onboarding_videos_desc),
    FeaturePage(AppIcons.Music, listOf(AppIcons.MusicFavorite, AppIcons.MusicQueue), R.string.onboarding_music_title, R.string.onboarding_music_desc),
    FeaturePage(AppIcons.Appearance, listOf(AppIcons.MusicPlaying, AppIcons.Appearance), R.string.onboarding_themes_title, R.string.onboarding_themes_desc),
)

/**
 * First-launch flow: a few pages that show what the app can do, then a theme picker.
 * The pages use the Cinema Night look; skipping keeps Cinema Night.
 */
@Composable
fun OnboardingScreen(
    selectedStyle: BadbodaThemeStyle,
    onSelectStyle: (BadbodaThemeStyle) -> Unit,
    onFinish: () -> Unit,
    onSkip: () -> Unit,
) {
    val pageCount = featurePages.size + 1
    val pagerState = rememberPagerState(pageCount = { pageCount })
    val scope = rememberCoroutineScope()
    val isThemePage = pagerState.currentPage == pageCount - 1

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onSkip) {
                Text(
                    text = stringResource(R.string.onboarding_skip),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f),
        ) { page ->
            if (page < featurePages.size) {
                FeaturePageContent(featurePages[page])
            } else {
                ThemePickerPage(selectedStyle = selectedStyle, onSelectStyle = onSelectStyle)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                repeat(pageCount) { index ->
                    val selected = index == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .width(if (selected) 24.dp else 8.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                                },
                            ),
                    )
                }
            }
            Button(
                onClick = {
                    if (isThemePage) {
                        onFinish()
                    } else {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
            ) {
                AnimatedContent(targetState = isThemePage, label = "onboarding_button") { last ->
                    Text(
                        text = stringResource(
                            if (last) R.string.onboarding_start else R.string.onboarding_next,
                        ),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun FeaturePageContent(page: FeaturePage) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // illustration: one big flat circle with the main icon and two small orbiting badges
        Box(modifier = Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(220.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(colors.primary.copy(alpha = 0.30f), colors.primary.copy(alpha = 0.04f)),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .size(132.dp)
                    .clip(RoundedCornerShape(40.dp))
                    .background(colors.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(page.icon, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(72.dp))
            }
            page.extraIcons.forEachIndexed { index, icon ->
                Box(
                    modifier = Modifier
                        .align(if (index == 0) Alignment.TopEnd else Alignment.BottomStart)
                        .padding(18.dp)
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(28.dp))
                }
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
        Text(
            text = stringResource(page.title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(page.description),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ThemePickerPage(
    selectedStyle: BadbodaThemeStyle,
    onSelectStyle: (BadbodaThemeStyle) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text(
            text = stringResource(R.string.onboarding_pick_theme),
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = stringResource(R.string.onboarding_pick_theme_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            items(BadbodaThemeStyle.entries) { style ->
                ThemeCard(
                    style = style,
                    selected = style == selectedStyle,
                    onClick = { onSelectStyle(style) },
                )
            }
        }
    }
}

/** Mini screenshot-like preview of a theme. */
@Composable
fun ThemeCard(style: BadbodaThemeStyle, selected: Boolean, onClick: () -> Unit) {
    val scheme = style.colorScheme()
    val background = scheme?.background ?: Color(0xFF3447C9)
    val card = scheme?.surfaceContainerHigh ?: Color(0xFF4A5BDB)
    val accent = scheme?.primary ?: Color(0xFFFFC21A)
    val text = scheme?.onBackground ?: Color.White
    val dots = style.spec().glossyColors.take(4)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(24.dp),
            )
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.1f)
                .background(background)
                .padding(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(card),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    dots.forEach { c ->
                        Box(Modifier.size(18.dp).clip(RoundedCornerShape(6.dp)).background(c))
                    }
                }
                Box(
                    Modifier
                        .width(60.dp)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(text.copy(alpha = 0.6f)),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Play,
                    contentDescription = null,
                    tint = scheme?.onPrimary ?: Color(0xFF2A1E00),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = style.displayName(),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            if (selected) {
                Icon(
                    AppIcons.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
