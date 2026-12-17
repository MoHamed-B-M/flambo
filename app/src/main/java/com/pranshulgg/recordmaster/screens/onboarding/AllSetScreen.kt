package com.pranshulgg.recordmaster.screens.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.pranshulgg.recordmaster.R
import com.pranshulgg.recordmaster.RecordMasterApp
import com.pranshulgg.recordmaster.core.data.StorageVolumes
import com.pranshulgg.recordmaster.ui.components.Symbol
import com.pranshulgg.recordmaster.ui.components.onboarding.OnboardingPalette

/**
 * Final step: recap the choices made during onboarding. The host CTA finishes
 * onboarding (MainActivity stamps the preference and navigates Home).
 */
@Composable
fun AllSetScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as RecordMasterApp }
    val folderUri by app.prefs.recordingsFolderUriFlow.collectAsState(initial = "")
    val autoUpdate by app.prefs.autoUpdateCheckFlow.collectAsState(initial = false)

    val notificationsGranted =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    val folderLabel = if (folderUri.isBlank()) {
        "Default folder"
    } else {
        StorageVolumes.folderDisplayName(context, folderUri)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp)
            .padding(top = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(OnboardingPalette.Gold),
            contentAlignment = Alignment.Center,
        ) {
            Symbol(
                icon = R.drawable.check,
                desc = null,
                color = OnboardingPalette.CtaText,
                size = 42.dp,
            )
        }

        Spacer(Modifier.height(20.dp))

        Text(
            text = "All Set!",
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            color = OnboardingPalette.PrimaryText,
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = "Flambo is ready when you are.",
            style = MaterialTheme.typography.bodyMedium,
            color = OnboardingPalette.Body,
        )

        Spacer(Modifier.height(32.dp))

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = OnboardingPalette.Card,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                SummaryRow(label = "Notifications", value = if (notificationsGranted) "Enabled" else "Not enabled")
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    thickness = 1.dp,
                    color = OnboardingPalette.Divider,
                )
                SummaryRow(label = "Storage folder", value = folderLabel)
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    thickness = 1.dp,
                    color = OnboardingPalette.Divider,
                )
                SummaryRow(label = "Automatic update check", value = if (autoUpdate) "On" else "Off")
            }
        }
    }
}

@Composable
private fun SummaryRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Symbol(
            icon = R.drawable.check,
            desc = null,
            color = OnboardingPalette.Gold,
            size = 18.dp,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = OnboardingPalette.PrimaryText,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = OnboardingPalette.Body,
        )
    }
}
