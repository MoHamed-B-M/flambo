package com.pranshulgg.recordmaster.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pranshulgg.recordmaster.core.data.RemoteAnnouncement

@Composable
fun RemoteAnnouncementDialog(
    announcement: RemoteAnnouncement,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val actionLabel = announcement.buttonText?.takeIf { it.isNotBlank() } ?: "OK"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = announcement.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = announcement.message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!announcement.actionUrl.isNullOrBlank() && announcement.buttonText.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = announcement.actionUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val url = announcement.actionUrl?.takeIf { it.isNotBlank() }
                    if (url != null) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    }
                    onDismiss()
                }
            ) {
                Text(actionLabel)
            }
        },
        dismissButton = if (announcement.actionUrl.isNullOrBlank()) {
            null
        } else {
            {
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        },
    )
}
