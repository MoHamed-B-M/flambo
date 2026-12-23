package com.pranshulgg.recordmaster.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Full-screen loading surface shown immediately on cold start while the app
 * warms up its data. Uses a solid Material You background so there is no
 * white/gray flash, with a single large centered official loading indicator.
 */
@Composable
fun ColdStartLoadingScreen(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        OfficialExpressiveLoadingIndicator(
            modifier = Modifier.size(112.dp),
        )
    }
}
