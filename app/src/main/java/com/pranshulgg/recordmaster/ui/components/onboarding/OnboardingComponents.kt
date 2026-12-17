package com.pranshulgg.recordmaster.ui.components.onboarding

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pranshulgg.recordmaster.R
import com.pranshulgg.recordmaster.ui.components.Symbol
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object OnboardingPalette {
    val Background = Color(0xFF0B0F0E)
    val Gold = Color(0xFF9A8840)
    val Purple = Color(0xFF4A3B54)
    val Card = Color(0xFF1A1E1F)
    val Divider = Color(0xFF2A2F30)
    val Body = Color(0xFF9EA3A1)
    val PrimaryText = Color(0xFFE6E8E6)
    val CtaText = Color(0xFF141414)
    val ToggleOffTrack = Color(0xFF2A2430)
    val ToggleOffThumb = Color(0xFF8B8790)
    val ToggleOffBorder = Color(0xFF5A5560)
}

@Composable
fun OnboardingProgressBar(
    totalSteps: Int = 5,
    activeStep: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(totalSteps) { index ->
            val step = index + 1
            val active = step <= activeStep
            val isLast = index == totalSteps - 1
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (active) OnboardingPalette.Gold else OnboardingPalette.Purple)
            ) {
                if (!active && isLast) {
                    // tiny gold dot at right tip of upcoming last segment area
                }
            }
        }
    }
    // Tiny gold dot at the right tip (as in reference) shown after the whole bar
}

@Composable
fun OnboardingProgressBarWithTip(
    totalSteps: Int = 5,
    activeStep: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(totalSteps) { index ->
                val step = index + 1
                val active = step <= activeStep
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (active) OnboardingPalette.Gold else OnboardingPalette.Purple)
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(OnboardingPalette.Gold)
        )
    }
}

@Composable
fun ExpressivePillCta(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "cta-scale",
    )

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = RoundedCornerShape(50),
        color = OnboardingPalette.Gold,
        contentColor = OnboardingPalette.CtaText,
        interactionSource = interactionSource,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                ),
                color = OnboardingPalette.CtaText,
                modifier = Modifier.weight(1f),
            )
            ScallopArrowBadge(
                modifier = Modifier.size(48.dp),
                background = OnboardingPalette.CtaText,
                contentColor = OnboardingPalette.Gold,
            )
        }
    }
}

@Composable
fun ScallopArrowBadge(
    modifier: Modifier = Modifier,
    background: Color = OnboardingPalette.CtaText,
    contentColor: Color = OnboardingPalette.Gold,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val r = min(size.width, size.height) / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            val petals = 12
            val outer = r
            val inner = r * 0.82f
            val path = Path()
            val points = petals * 2
            for (i in 0 until points) {
                val angle = (i.toFloat() / points) * 2f * PI.toFloat() - PI.toFloat() / 2f
                val radius = if (i % 2 == 0) outer else inner
                val x = center.x + cos(angle) * radius
                val y = center.y + sin(angle) * radius
                if (i == 0) path.moveTo(x, y) else {
                    // smooth scallop using quadratic to mid
                    val prevAngle = ((i - 1).toFloat() / points) * 2f * PI.toFloat() - PI.toFloat() / 2f
                    val midAngle = (prevAngle + angle) / 2f
                    val prevRadius = if ((i - 1) % 2 == 0) outer else inner
                    val midR = (prevRadius + radius) / 2f * 1.02f
                    val cx = center.x + cos(midAngle) * midR
                    val cy = center.y + sin(midAngle) * midR
                    path.quadraticTo(cx, cy, x, y)
                }
            }
            path.close()
            drawPath(path = path, color = background)
        }
        Symbol(
            icon = R.drawable.chevron_right_24px,
            desc = null,
            color = contentColor,
            size = 22.dp,
        )
    }
}

@Composable
fun ExpressiveOnboardingSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackWidth = 56.dp
    val trackHeight = 32.dp
    val thumbSize = 24.dp
    val horizontalPadding = 4.dp

    val thumbOffset by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 500f),
        label = "switch-thumb",
    )

    val trackColor = if (checked) OnboardingPalette.Gold else OnboardingPalette.ToggleOffTrack
    val borderColor = if (checked) OnboardingPalette.Gold else OnboardingPalette.ToggleOffBorder
    val thumbColor = if (checked) OnboardingPalette.CtaText else OnboardingPalette.ToggleOffThumb

    Box(
        modifier = modifier
            .width(trackWidth)
            .height(trackHeight)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
            .then(
                if (!checked) Modifier.background(trackColor) else Modifier
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        // border for unchecked
        if (!checked) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawRoundRect(
                    color = borderColor,
                    style = Stroke(width = 2.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
                )
            }
        }
        Box(
            modifier = Modifier
                .padding(horizontal = horizontalPadding)
                .graphicsLayer {
                    translationX = thumbOffset * ((trackWidth - thumbSize - horizontalPadding * 2).toPx())
                }
                .size(thumbSize)
                .clip(CircleShape)
                .background(thumbColor),
            contentAlignment = Alignment.Center,
        ) {
            Symbol(
                icon = if (checked) R.drawable.check else R.drawable.close_24px,
                desc = null,
                color = if (checked) OnboardingPalette.Gold else OnboardingPalette.ToggleOffTrack,
                size = 14.dp,
            )
        }
    }
}

@Composable
fun WavyOnboardingBackground(
    modifier: Modifier = Modifier,
    color: Color = OnboardingPalette.Gold.copy(alpha = 0.35f),
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val stroke = 1.2.dp.toPx()

        fun drawContour(yOffset: Float, xShift: Float, amp: Float, phase: Float) {
            val path = Path()
            val startX = w * 0.15f + xShift
            val endX = w * 1.05f
            val steps = 80
            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val x = startX + (endX - startX) * t
                val y = yOffset +
                    sin((t * 3.2f + phase) * PI.toFloat()) * amp +
                    sin((t * 1.4f + phase * 0.4f) * PI.toFloat()) * (amp * 0.45f)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round))
        }

        // Organic contour lines clustered at top-right, like reference
        drawContour(h * 0.10f, w * 0.10f, h * 0.06f, 0.1f)
        drawContour(h * 0.18f, w * 0.05f, h * 0.08f, 0.6f)
        drawContour(h * 0.28f, w * 0.00f, h * 0.10f, 1.1f)
        drawContour(h * 0.38f, -w * 0.04f, h * 0.09f, 1.7f)
        drawContour(h * 0.48f, -w * 0.10f, h * 0.07f, 2.2f)
        drawContour(h * 0.58f, -w * 0.02f, h * 0.06f, 2.8f)
        drawContour(h * 0.68f, w * 0.06f, h * 0.05f, 3.3f)
    }
}

@Composable
fun OnboardingSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = OnboardingPalette.Gold,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        color = color,
        modifier = modifier,
    )
}
