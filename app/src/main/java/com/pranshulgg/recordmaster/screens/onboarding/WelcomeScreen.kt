package com.pranshulgg.recordmaster.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pranshulgg.recordmaster.ui.components.onboarding.OnboardingPalette
import com.pranshulgg.recordmaster.ui.components.onboarding.WavyOnboardingBackground

/**
 * Step 1 of the redesigned onboarding flow: a calm greeting over the wavy
 * olive artwork, followed by the product promise and three capability chips.
 */
@Composable
fun WelcomeScreen(
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        WavyOnboardingBackground(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth(0.9f)
                .height(340.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp)
                .padding(top = 56.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = "Hi there",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                color = OnboardingPalette.Body,
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = buildAnnotatedString {
                    append("Welcome to ")
                    addStyle(
                        style = SpanStyle(color = OnboardingPalette.Gold),
                        start = length,
                        end = length + "Flambo".length,
                    )
                    append("Flambo")
                },
                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                color = OnboardingPalette.PrimaryText,
            )

            Spacer(Modifier.height(36.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                WelcomeChip(label = "System default")
                WelcomeChip(label = "Material 3 Expressive")
                WelcomeChip(label = "On-device AI")
            }
        }
    }
}

@Composable
private fun WelcomeChip(
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(OnboardingPalette.Card)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(50))
                .background(OnboardingPalette.Gold),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = OnboardingPalette.PrimaryText,
        )
    }
}
