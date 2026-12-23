package com.pranshulgg.recordmaster.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Official Material 3 Expressive loading indicator used for cold start.
 *
 * Uses [ContainedLoadingIndicator] (the contained variant of the official
 * LoadingIndicator API) so both indicator and container colors are applied.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OfficialExpressiveLoadingIndicator(
    modifier: Modifier = Modifier.size(64.dp),
    color: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer
) {
    ContainedLoadingIndicator(
        modifier = modifier,
        indicatorColor = color,
        containerColor = containerColor
    )
}
