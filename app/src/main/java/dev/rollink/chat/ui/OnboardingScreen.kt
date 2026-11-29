package dev.rollink.chat.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rollink.chat.R
import dev.rollink.chat.ui.components.PrimaryButton
import dev.rollink.chat.ui.components.TextAction

private const val ONBOARDING_PAGE_FADE = "onboarding-page"

private enum class OnboardingArt { CHAT, PULSE, CONTROL }

private data class OnboardingPage(
    @StringRes val title: Int,
    @StringRes val body: Int,
    val art: OnboardingArt,
)

private val PAGES = listOf(
    OnboardingPage(R.string.onboarding_title_1, R.string.onboarding_body_1, OnboardingArt.CHAT),
    OnboardingPage(R.string.onboarding_title_2, R.string.onboarding_body_2, OnboardingArt.PULSE),
    OnboardingPage(R.string.onboarding_title_3, R.string.onboarding_body_3, OnboardingArt.CONTROL),
)

/** First-run value pitch shown before the token screen. Shown once, then remembered locally. */
@Composable
fun OnboardingScreen(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    val lastPage = page == PAGES.lastIndex
    BackHandler(enabled = page > 0) { page-- }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .testTag("onboarding-screen"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.ic_brand_mark),
                contentDescription = null,
                modifier = Modifier.size(30.dp),
            )
            BasicText(
                text = stringResource(R.string.app_name),
                modifier = Modifier.padding(start = 9.dp),
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Spacer(Modifier.weight(1f))
            if (!lastPage) {
                TextAction(
                    label = stringResource(R.string.onboarding_skip),
                    onClick = onDone,
                    modifier = Modifier.testTag("onboarding-skip"),
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Crossfade(targetState = page, animationSpec = tween(220), label = ONBOARDING_PAGE_FADE) { index ->
                OnboardingPageContent(index = index, page = PAGES[index])
            }
        }
        PageDots(count = PAGES.size, selected = page)
        PrimaryButton(
            label = stringResource(if (lastPage) R.string.onboarding_start else R.string.onboarding_next),
            onClick = { if (lastPage) onDone() else page++ },
            modifier = Modifier
                .padding(top = 12.dp)
                .testTag(if (lastPage) "onboarding-start" else "onboarding-next"),
        )
        if (page > 0) {
            TextAction(
                label = stringResource(R.string.onboarding_back),
                onClick = { page-- },
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("onboarding-back"),
            )
        } else {
            Spacer(Modifier.height(48.dp))
        }
    }
}

@Composable
private fun OnboardingPageContent(index: Int, page: OnboardingPage) {
    val palette = LocalPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("onboarding-page-$index"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = stringResource(R.string.onboarding_page_of, index + 1, PAGES.size),
            style = TextStyle(color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium),
        )
        OnboardingArtwork(
            art = page.art,
            modifier = Modifier
                .padding(top = 10.dp)
                .size(220.dp),
        )
        BasicText(
            text = stringResource(page.title),
            modifier = Modifier.padding(top = 14.dp),
            style = TextStyle(
                color = palette.textPrimary,
                fontSize = 27.sp,
                lineHeight = 33.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
        )
        BasicText(
            text = stringResource(page.body),
            modifier = Modifier.padding(top = 10.dp),
            style = TextStyle(
                color = palette.textSecondary,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

@Composable
private fun PageDots(count: Int, selected: Int) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .padding(top = 10.dp)
            .testTag("onboarding-dots"),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            Box(
                modifier = Modifier
                    .height(7.dp)
                    .width(if (index == selected) 20.dp else 7.dp)
                    .clip(CircleShape)
                    .background(if (index == selected) palette.brand else palette.divider),
            )
        }
    }
}

@Composable
private fun OnboardingArtwork(art: OnboardingArt, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Canvas(modifier = modifier.clearAndSetSemantics {}) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 2f
        when (art) {
            OnboardingArt.CHAT -> {
                drawCircle(palette.brand.copy(alpha = 0.08f), radius, center)
                drawRoundRect(
                    color = palette.bubbleIn,
                    topLeft = Offset(size.width * 0.16f, size.height * 0.28f),
                    size = Size(size.width * 0.58f, size.height * 0.22f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(18f),
                )
                drawRoundRect(
                    color = palette.brand,
                    topLeft = Offset(size.width * 0.34f, size.height * 0.52f),
                    size = Size(size.width * 0.5f, size.height * 0.2f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(18f),
                )
                repeat(3) { i ->
                    drawCircle(
                        color = if (i == 0) palette.brand else palette.textSecondary.copy(alpha = 0.45f),
                        radius = 5f,
                        center = Offset(size.width * (0.3f + i * 0.09f), size.height * 0.61f),
                    )
                }
            }
            OnboardingArt.PULSE -> {
                drawCircle(palette.brand.copy(alpha = 0.1f), radius * 0.82f, center)
                drawCircle(palette.brand.copy(alpha = 0.2f), radius * 0.58f, center)
                drawCircle(
                    color = palette.brand,
                    radius = radius * 0.36f,
                    center = center,
                    style = Stroke(width = 10f),
                )
                drawCircle(palette.warning, 12f, Offset(center.x + radius * 0.5f, center.y - radius * 0.34f))
                drawCircle(palette.online, 10f, Offset(center.x - radius * 0.55f, center.y + radius * 0.42f))
                drawCircle(palette.brand, 8f, center)
            }
            OnboardingArt.CONTROL -> {
                val shield = Path().apply {
                    moveTo(center.x, size.height * 0.12f)
                    lineTo(size.width * 0.78f, size.height * 0.28f)
                    lineTo(size.width * 0.7f, size.height * 0.68f)
                    quadraticTo(size.width * 0.5f, size.height * 0.9f, size.width * 0.3f, size.height * 0.68f)
                    lineTo(size.width * 0.22f, size.height * 0.28f)
                    close()
                }
                drawPath(shield, palette.brand.copy(alpha = 0.14f))
                drawPath(shield, palette.brand, style = Stroke(width = 8f, cap = StrokeCap.Round))
                drawRoundRect(
                    color = palette.brand,
                    topLeft = Offset(size.width * 0.38f, size.height * 0.43f),
                    size = Size(size.width * 0.24f, size.height * 0.2f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f),
                )
                drawCircle(
                    color = palette.background,
                    radius = 8f,
                    center = Offset(size.width * 0.5f, size.height * 0.53f),
                )
            }
        }
    }
}
