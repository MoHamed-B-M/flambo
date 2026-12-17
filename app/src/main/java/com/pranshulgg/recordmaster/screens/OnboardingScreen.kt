package com.pranshulgg.recordmaster.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pranshulgg.recordmaster.screens.onboarding.AllSetScreen
import com.pranshulgg.recordmaster.screens.onboarding.CommunityScreen
import com.pranshulgg.recordmaster.screens.onboarding.PermissionsScreen
import com.pranshulgg.recordmaster.screens.onboarding.PrivacyTermsScreen
import com.pranshulgg.recordmaster.screens.onboarding.WelcomeScreen
import com.pranshulgg.recordmaster.ui.components.onboarding.ExpressivePillCta
import com.pranshulgg.recordmaster.ui.components.onboarding.OnboardingPalette
import com.pranshulgg.recordmaster.ui.components.onboarding.OnboardingProgressBarWithTip
import kotlinx.coroutines.launch

private const val OnboardingStepCount = 5

/**
 * Host for the redesigned, dark Material 3 Expressive onboarding flow.
 * Each step is a page in a horizontal pager with shared segmented progress and
 * a pill CTA. The final CTA delegates to [onFinished], which marks onboarding
 * complete and navigates Home.
 */
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { OnboardingStepCount })
    val pagerScope = rememberCoroutineScope()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = OnboardingPalette.Background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(WindowInsets.safeDrawing.asPaddingValues())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                Spacer(Modifier.height(8.dp))

                OnboardingProgressBarWithTip(
                    totalSteps = OnboardingStepCount,
                    activeStep = pagerState.currentPage + 1,
                )

                Spacer(Modifier.height(24.dp))

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) { page ->
                    when (page) {
                        0 -> WelcomeScreen()
                        1 -> PrivacyTermsScreen()
                        2 -> CommunityScreen()
                        3 -> PermissionsScreen()
                        4 -> AllSetScreen()
                    }
                }

                Spacer(Modifier.height(16.dp))

                ExpressivePillCta(
                    text = onboardingCtaLabel(pagerState.currentPage),
                    onClick = {
                        if (pagerState.currentPage < OnboardingStepCount - 1) {
                            pagerScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        } else {
                            onFinished()
                        }
                    },
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }
    }
}

private fun onboardingCtaLabel(page: Int): String = when (page) {
    0 -> "Get started"
    1 -> "Agree & continue"
    2 -> "Continue"
    3 -> "Continue"
    else -> "Start recording"
}
