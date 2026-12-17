package com.pranshulgg.recordmaster.screens.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pranshulgg.recordmaster.ui.components.onboarding.OnboardingPalette

private data class PrivacySection(
    val number: Int,
    val title: String,
    val bullets: List<String>,
)

/**
 * Step 2: a compact, scrollable summary of Flambo's privacy promise and terms,
 * aligned with the full Privacy Policy and Terms screens in Settings > About.
 */
@Composable
fun PrivacyTermsScreen(
    modifier: Modifier = Modifier,
) {
    val sections = remember {
        listOf(
            PrivacySection(
                number = 1,
                title = "Our privacy promise",
                bullets = listOf(
                    "Flambo is an open-source app: we do not collect, store, or share your personal information.",
                    "We do not track your IP address, usage data, or any identifiers.",
                    "Your recordings stay on your device unless you choose to share them.",
                ),
            ),
            PrivacySection(
                number = 2,
                title = "Notifications",
                bullets = listOf(
                    "On Android 12 and above, notification permission is required so recording can safely continue in the background.",
                    "Notifications are created and handled entirely on your device.",
                    "No notification data is collected or shared.",
                ),
            ),
            PrivacySection(
                number = 3,
                title = "On-device AI",
                bullets = listOf(
                    "Transcription runs on your device with local models.",
                    "Audio is not uploaded to us or to third parties for transcription.",
                ),
            ),
            PrivacySection(
                number = 4,
                title = "Your data & controls",
                bullets = listOf(
                    "You can delete recordings, empty Recently deleted, and clear preferences at any time.",
                    "Imported files keep their original location on your device.",
                ),
            ),
            PrivacySection(
                number = 5,
                title = "Terms of use",
                bullets = listOf(
                    "Flambo is provided as-is, free of charge, under its open-source license.",
                    "You may use and modify it, but not misrepresent its origin or trademarks.",
                    "The author is not liable for damages arising from its use.",
                ),
            ),
            PrivacySection(
                number = 6,
                title = "Changes & contact",
                bullets = listOf(
                    "Updates to this notice will be posted here and in the app.",
                    "Questions? Email benmohamedm715@gmail.com.",
                ),
            ),
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp)
            .padding(top = 16.dp, bottom = 24.dp),
    ) {
        Text(
            text = "Privacy & Terms",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = OnboardingPalette.PrimaryText,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Last updated: December 2026",
            style = MaterialTheme.typography.bodyMedium,
            color = OnboardingPalette.Body,
        )

        Spacer(Modifier.height(24.dp))

        sections.forEach { section ->
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = "${section.number}.",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = OnboardingPalette.Gold,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = OnboardingPalette.Gold,
                )
            }

            Spacer(Modifier.height(10.dp))

            section.bullets.forEach { bullet ->
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnboardingPalette.Gold,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = bullet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnboardingPalette.Body,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(6.dp))
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
