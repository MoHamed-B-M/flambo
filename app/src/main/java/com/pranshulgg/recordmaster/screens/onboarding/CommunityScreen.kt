package com.pranshulgg.recordmaster.screens.onboarding

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pranshulgg.recordmaster.R
import com.pranshulgg.recordmaster.ui.components.Symbol
import com.pranshulgg.recordmaster.ui.components.onboarding.OnboardingPalette

private data class CommunityLink(
    val title: String,
    val subtitle: String,
    val icon: Int,
    val url: String,
)

/**
 * Step 4: links to the project's community destinations. Each row opens the
 * link in a browser using [Intent.ACTION_VIEW].
 */
@Composable
fun CommunityScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val links = remember {
        listOf(
            CommunityLink(
                title = "GitHub",
                subtitle = "Source code, issues, and releases",
                icon = R.drawable.code_24px,
                url = "https://github.com/MoHamed-B-M/flambo",
            ),
            CommunityLink(
                title = "Telegram",
                subtitle = "Updates and community support",
                icon = R.drawable.send_24px,
                url = "https://t.me/flambomd3",
            ),
            CommunityLink(
                title = "Website",
                subtitle = "Screenshots and release news",
                icon = R.drawable.home_24px,
                url = "https://mohamed-b-m.github.io/flambo/",
            ),
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp)
            .padding(top = 16.dp),
    ) {
        Text(
            text = "Join Our Community",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = OnboardingPalette.PrimaryText,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Follow along, ask questions, and share feedback.",
            style = MaterialTheme.typography.bodyMedium,
            color = OnboardingPalette.Body,
        )

        Spacer(Modifier.height(28.dp))

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = OnboardingPalette.Card,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                links.forEachIndexed { index, link ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link.url)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(OnboardingPalette.Purple.copy(alpha = 0.5f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Symbol(
                                icon = link.icon,
                                desc = null,
                                color = OnboardingPalette.Gold,
                                size = 20.dp,
                            )
                        }

                        Spacer(Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = link.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = OnboardingPalette.PrimaryText,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = link.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = OnboardingPalette.Body,
                            )
                        }

                        Spacer(Modifier.width(10.dp))

                        ExternalLinkGlyph(modifier = Modifier.size(20.dp))
                    }

                    if (index < links.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            thickness = 1.dp,
                            color = OnboardingPalette.Divider,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExternalLinkGlyph(
    modifier: Modifier = Modifier,
    color: Color = OnboardingPalette.Gold,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()

        val boxSize = w * 0.6f
        drawRoundRect(
            color = color,
            topLeft = Offset(0f, h - boxSize),
            size = Size(boxSize, boxSize),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = Stroke(width = stroke),
        )

        val arrowStart = Offset(w * 0.36f, h * 0.64f)
        val arrowEnd = Offset(w * 0.96f, h * 0.06f)
        drawLine(color, arrowStart, arrowEnd, strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.58f, h * 0.06f), arrowEnd, strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color, arrowEnd, Offset(w * 0.96f, h * 0.44f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}
