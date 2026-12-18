package com.pranshulgg.recordmaster.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.pranshulgg.recordmaster.R
import com.pranshulgg.recordmaster.ui.expressive.LocalReducedMotion
import kotlin.math.PI
import kotlin.math.sin

enum class RemoteApplyStatus(val text: String) {
    CREATING_BACKUP("Creating safe backup..."),
    APPLYING_CHANGES("Applying remote changes..."),
    RECOVERING_BACKUP("Recovering safe backup..."),
}

@Composable
fun RemoteApplyProgressIndicator(
    status: RemoteApplyStatus,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val clampedProgress = progress.coerceIn(0f, 1f)
    val transition = rememberInfiniteTransition(label = "remote-apply-progress")

    val animatedRotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "remote-apply-gear",
    )

    val animatedPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "remote-apply-wave-phase",
    )

    val gearRotation = if (reducedMotion) 0f else animatedRotation
    val wavePhase = if (reducedMotion) 0f else animatedPhase

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val waveColor = MaterialTheme.colorScheme.primary
    val gearColor = MaterialTheme.colorScheme.primary

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.graphicsLayer { rotationZ = gearRotation }) {
                    Symbol(
                        icon = R.drawable.settings_outlined_24px,
                        desc = null,
                        color = gearColor,
                        size = 28.dp,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = status.text,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp),
            ) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                val amplitude = h * 0.18f
                val mid = h / 2f
                val strokeWidth = h * 0.22f
                val steps = 96

                fun buildWave(endX: Float): Path {
                    val path = Path()
                    for (i in 0..steps) {
                        val t = i / steps.toFloat()
                        val x = endX * t
                        val y = mid + sin((t * 4f * PI.toFloat()) + wavePhase) * amplitude
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    return path
                }

                drawPath(
                    path = buildWave(w),
                    color = trackColor,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )

                val progressX = (w * clampedProgress).coerceAtLeast(0f)
                if (progressX > 0f) {
                    drawPath(
                        path = buildWave(progressX),
                        color = waveColor,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                }
            }
        }
    }
}
