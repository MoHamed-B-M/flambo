package com.pranshulgg.recordmaster.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.rectangle

/**
 * The official Material 3 Expressive loading indicator with a tinted container.
 *
 * `ContainedLoadingIndicator` is the contained variant of `LoadingIndicator`
 * that accepts both `color` and `containerColor` in Material 3 1.5.x.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OfficialExpressiveLoadingIndicator(modifier: Modifier = Modifier) {
    ContainedLoadingIndicator(
        modifier = modifier,
        indicatorColor = MaterialTheme.colorScheme.primary,
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
    )
}

/**
 * A large, continuously rotating shape-morphing loading indicator.
 *
 * The corner radius smoothly interpolates between 8.dp and 32.dp while the
 * whole shape rotates a full turn every 1.8 seconds. Smooth corners come from
 * `RoundedPolygon.rectangle` + `CornerRounding(smoothing = 0.6f)`, the Material
 * Shapes equivalent available in this project (Compose UI 1.9.4 does not ship
 * `AbsoluteSmoothCornerShape` / `SmoothCornerShape`).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveShapeMorphLoadingIndicator(
    size: Dp = 140.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "shapeMorph")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
        ),
        label = "rotation",
    )
    val fraction by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "cornerMorph",
    )

    val cornerRadius = 8.dp + (32.dp - 8.dp) * fraction
    val morphShape = RoundedPolygon.rectangle(
        width = 1f,
        height = 1f,
        rounding = CornerRounding(
            radius = (cornerRadius / size).coerceIn(0f, 0.5f),
            smoothing = 0.6f,
        ),
    ).toShape()

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                rotationZ = rotation
                shape = morphShape
                clip = true
            }
            .background(color),
    )
}
