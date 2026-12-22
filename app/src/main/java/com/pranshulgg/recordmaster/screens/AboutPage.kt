package com.pranshulgg.recordmaster.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.pranshulgg.recordmaster.BuildConfig
import com.pranshulgg.recordmaster.R
import com.pranshulgg.recordmaster.ui.components.Symbol
import com.pranshulgg.recordmaster.utils.bottomPadding
import com.pranshulgg.recordmaster.utils.topPadding
import dev.jeziellago.compose.markdowntext.MarkdownText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

private data class FlamboReleaseInfo(
    val tagName: String,
    val htmlUrl: String,
    val changelog: String?
)

private sealed class UpdateUiState {
    data object Checking : UpdateUiState()
    data class UpToDate(val latest: FlamboReleaseInfo?) : UpdateUiState()
    data class Available(val latest: FlamboReleaseInfo) : UpdateUiState()
    data class Error(val message: String) : UpdateUiState()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(snackbarHostState: SnackbarHostState, navController: NavController) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentVersion = remember { "v${BuildConfig.VERSION_NAME}" }

    var updateState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Checking) }
    var showUpdateSheet by remember { mutableStateOf(false) }

    val transitionState = remember { MutableTransitionState(false) }
    LaunchedEffect(Unit) { transitionState.targetState = true }
    val transition = rememberTransition(transitionState, label = "about_enter")
    val contentAlpha by transition.animateFloat(label = "alpha", transitionSpec = { tween(500) }) { if (it) 1f else 0f }
    val contentOffset by transition.animateDp(label = "offset", transitionSpec = { tween(420, easing = FastOutSlowInEasing) }) { if (it) 0.dp else 28.dp }

    suspend fun runUpdateCheck(force: Boolean = false) {
        updateState = UpdateUiState.Checking
        val started = System.currentTimeMillis()
        val result = fetchLatestFlamboRelease("MoHamed-B-M/flambo")
        val elapsed = System.currentTimeMillis() - started
        if (elapsed < 450) delay(450 - elapsed)
        updateState = result.fold(
            onSuccess = { info ->
                if (info == null) UpdateUiState.Error("No release info found")
                else if (isNewerVersion(info.tagName, currentVersion)) UpdateUiState.Available(info)
                else UpdateUiState.UpToDate(info)
            },
            onFailure = { UpdateUiState.Error(it.message ?: "Could not check for updates") }
        )
    }

    LaunchedEffect(Unit) { runUpdateCheck() }

    if (showUpdateSheet) {
        val latest = (updateState as? UpdateUiState.Available)?.latest
            ?: (updateState as? UpdateUiState.UpToDate)?.latest
        UpdateSheet(
            currentVersion = currentVersion,
            latest = latest,
            isUpdateAvailable = updateState is UpdateUiState.Available,
            onDismiss = { showUpdateSheet = false },
            onPrimaryAction = {
                val url = latest?.htmlUrl ?: "https://github.com/MoHamed-B-M/flambo/releases/latest"
                uriHandler.openUri(url)
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.surface
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = innerPadding.calculateTopPadding(),
                    start = innerPadding.calculateStartPadding(LayoutDirection.Ltr),
                    end = innerPadding.calculateEndPadding(LayoutDirection.Ltr)
                )
                .graphicsLayer {
                    alpha = contentAlpha
                    translationY = contentOffset.toPx()
                },
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { Spacer(Modifier.height(topPadding() + 8.dp)) }

            item {
                AboutHeroCard(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    currentVersion = currentVersion,
                    updateState = updateState,
                    onUpdateAction = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        when (updateState) {
                            is UpdateUiState.Available -> showUpdateSheet = true
                            is UpdateUiState.Checking -> Unit
                            is UpdateUiState.Error -> scope.launch { runUpdateCheck(force = true) }
                            is UpdateUiState.UpToDate -> {
                                val latest = (updateState as UpdateUiState.UpToDate).latest
                                if (!latest?.changelog.isNullOrBlank()) showUpdateSheet = true
                                else scope.launch { runUpdateCheck(force = true) }
                            }
                        }
                    },
                    onShowChangelog = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showUpdateSheet = true
                    }
                )
            }

            item {
                AboutSectionLabel("Community & source", Modifier.padding(horizontal = 20.dp))
            }

            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    AboutLinkCard(
                        title = "Source code",
                        subtitle = "github.com/MoHamed-B-M/flambo",
                        icon = R.drawable.code_24px,
                        shape = expressiveCardShape(0, 5),
                        onClick = { uriHandler.openUri("https://github.com/MoHamed-B-M/flambo") }
                    )
                    AboutLinkCard(
                        title = "Report an issue",
                        subtitle = "Bugs, ideas, and rough edges",
                        icon = R.drawable.bug_report_24px,
                        shape = expressiveCardShape(1, 5),
                        onClick = { uriHandler.openUri("https://github.com/MoHamed-B-M/flambo/issues/") }
                    )
                    AboutLinkCard(
                        title = "Email",
                        subtitle = "benmohamedm715@gmail.com",
                        icon = R.drawable.mail_24px,
                        shape = expressiveCardShape(2, 5),
                        onClick = { uriHandler.openUri("mailto:benmohamedm715@gmail.com") }
                    )
                    AboutLinkCard(
                        title = "License",
                        subtitle = "GNU GPL-3.0",
                        icon = R.drawable.license_24px,
                        shape = expressiveCardShape(3, 5),
                        onClick = { uriHandler.openUri("https://github.com/MoHamed-B-M/flambo/blob/main/LICENSE") }
                    )
                    AboutLinkCard(
                        title = "Join our Telegram",
                        subtitle = "Updates and community support",
                        icon = R.drawable.send_24px,
                        shape = expressiveCardShape(4, 5),
                        iconContainerColor = Color(0xFF229ED9).copy(alpha = 0.15f),
                        iconColor = Color(0xFF229ED9),
                        onClick = { uriHandler.openUri("https://t.me/flambomd3") }
                    )
                }
            }

            item {
                AboutSectionLabel("The boring but important bits", Modifier.padding(horizontal = 20.dp))
            }

            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    AboutLinkCard(
                        title = "Terms & conditions",
                        subtitle = "How Flambo is provided",
                        icon = R.drawable.contract_24px,
                        shape = expressiveCardShape(0, 2),
                        onClick = { navController.navigate("OpenTermsConditionScreen") }
                    )
                    AboutLinkCard(
                        title = "Privacy policy",
                        subtitle = "Short version: no tracking",
                        icon = R.drawable.privacy_tip_24px,
                        shape = expressiveCardShape(1, 2),
                        onClick = { navController.navigate("OpenPrivacyPolicyScreen") }
                    )
                }
            }

            item {
                Spacer(Modifier.height(bottomPadding() + 20.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AboutHeroCard(
    modifier: Modifier = Modifier,
    currentVersion: String,
    updateState: UpdateUiState,
    onUpdateAction: () -> Unit,
    onShowChangelog: () -> Unit
) {
    val context = LocalContext.current
    val heroShape = RoundedCornerShape(30.dp)
    val pkgInfo = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
    }
    val versionCode = remember(pkgInfo) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            pkgInfo?.longVersionCode ?: 0L
        } else {
            @Suppress("DEPRECATION")
            (pkgInfo?.versionCode ?: 0).toLong()
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = heroShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(58.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(id = R.drawable.main_app_icon),
                            contentDescription = "Flambo icon",
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Flambo",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Open-source recorder, kept simple.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InfoPill(text = currentVersion, emphasized = true)
                InfoPill(text = "build $versionCode")
                InfoPill(text = BuildConfig.BUILD_TYPE)
            }

            Spacer(Modifier.height(16.dp))

            AnimatedContent(
                targetState = updateState,
                transitionSpec = {
                    (fadeIn(tween(260)) + scaleIn(initialScale = 0.97f, animationSpec = tween(260)))
                        .togetherWith(fadeOut(tween(180)) + scaleOut(targetScale = 0.97f, animationSpec = tween(180)))
                },
                contentKey = { it::class },
                label = "update_state"
            ) { state ->
                when (state) {
                    is UpdateUiState.Checking -> {
                        FilledTonalButton(
                            onClick = {},
                            enabled = false,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Checking for updates…")
                        }
                    }

                    is UpdateUiState.Error -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(
                                onClick = onUpdateAction,
                                shape = CircleShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                ),
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) {
                                Symbol(R.drawable.refresh_24px, size = 18.dp, color = MaterialTheme.colorScheme.onErrorContainer)
                                Spacer(Modifier.width(8.dp))
                                Text("Couldn't check — tap to retry", fontWeight = FontWeight.Medium)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    is UpdateUiState.UpToDate -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().animateContentSize(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onUpdateAction,
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) {
                                Symbol(R.drawable.check, size = 18.dp, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                Spacer(Modifier.width(8.dp))
                                Text("You're on the latest version", fontWeight = FontWeight.Medium)
                                Spacer(Modifier.width(8.dp))
                                Symbol(R.drawable.refresh_24px, size = 16.dp, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                            if (!state.latest?.changelog.isNullOrBlank()) {
                                Button(
                                    onClick = onShowChangelog,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Symbol(R.drawable.notes_24px, size = 18.dp, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                    Spacer(Modifier.width(8.dp))
                                    Text("See what's new", fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }

                    is UpdateUiState.Available -> {
                        Button(
                            onClick = onUpdateAction,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth().height(54.dp)
                        ) {
                            Symbol(R.drawable.refresh_24px, size = 20.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Update available · ${state.latest.tagName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            val signals = listOf("Open source", "No tracking", "On-device")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                signals.forEach { SignalPill(it) }
            }
        }
    }
}

@Composable
private fun InfoPill(text: String, emphasized: Boolean = false) {
    Surface(
        shape = CircleShape,
        color = if (emphasized) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Medium,
            color = if (emphasized) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SignalPill(text: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AboutSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun AboutLinkCard(
    title: String,
    subtitle: String,
    icon: Int,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
    iconContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "link_press"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(iconContainerColor)
            ) {
                Symbol(icon, color = iconColor, size = 20.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Symbol(R.drawable.chevron_right_24px, size = 18.dp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun expressiveCardShape(index: Int, total: Int): androidx.compose.ui.graphics.Shape {
    val outer = 22.dp
    val inner = 6.dp
    return when {
        total <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
        index == total - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
        else -> RoundedCornerShape(inner)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpdateSheet(
    currentVersion: String,
    latest: FlamboReleaseInfo?,
    isUpdateAvailable: Boolean,
    onDismiss: () -> Unit,
    onPrimaryAction: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 22.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = if (isUpdateAvailable) "Update available" else "You're up to date",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isUpdateAvailable) {
                    "${latest?.tagName ?: "A new version"} is available. You're on $currentVersion."
                } else {
                    "Flambo $currentVersion is the latest release."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!latest?.changelog.isNullOrBlank()) {
                Spacer(Modifier.height(18.dp))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            text = "What's changed",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(10.dp))
                        MarkdownText(
                            markdown = latest?.changelog.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            linkColor = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            Button(
                onClick = onPrimaryAction,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Symbol(R.drawable.chevron_right_24px, size = 18.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (isUpdateAvailable) "Open release page" else "View releases on GitHub",
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(8.dp))
            FilledTonalButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Close")
            }
        }
    }
}

private suspend fun fetchLatestFlamboRelease(repo: String): Result<FlamboReleaseInfo?> = withContext(Dispatchers.IO) {
    runCatching {
        val apiUrl = "https://api.github.com/repos/$repo/releases?per_page=10"
        val url = URL(apiUrl)
        var conn: HttpURLConnection? = null
        try {
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Flambo-Android")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                error("GitHub returned HTTP ${conn.responseCode}")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val draft = obj.optBoolean("draft", false)
                val prerelease = obj.optBoolean("prerelease", false)
                if (draft || prerelease) continue
                val tag = obj.optString("tag_name", "").trim()
                if (tag.isBlank()) continue
                return@runCatching FlamboReleaseInfo(
                    tagName = tag,
                    htmlUrl = obj.optString("html_url", "https://github.com/$repo/releases/latest"),
                    changelog = obj.optString("body", "").takeIf { it.isNotBlank() }
                )
            }
            null
        } finally {
            conn?.disconnect()
        }
    }
}

private fun extractVersionParts(raw: String): List<Int> {
    val normalized = raw.trim().removePrefix("v").removePrefix("V")
    val core = normalized.substringBefore('-').substringBefore('+')
    if (core.isBlank()) return emptyList()
    return core.split('.').mapNotNull { it.toIntOrNull() }
}

private fun isNewerVersion(latest: String?, current: String?): Boolean {
    if (latest.isNullOrBlank() || current.isNullOrBlank()) return false
    val l = extractVersionParts(latest)
    val c = extractVersionParts(current)
    if (l.isEmpty() || c.isEmpty()) return false
    val max = maxOf(l.size, c.size)
    for (i in 0 until max) {
        val lv = l.getOrElse(i) { 0 }
        val cv = c.getOrElse(i) { 0 }
        if (lv > cv) return true
        if (lv < cv) return false
    }
    return false
}

// TERMS PAGE

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermsPage(navController: NavController) {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val markdownData = """
These Terms & Conditions apply to the **Flambo** app (the "Application") for mobile devices.  
This app was created by **Pranshul** as an open-source, hobby project. By using the Application, you agree to the following:  

## Use of the Application  
- The Application is provided **as-is**, free of charge, and without any guarantees of reliability, availability, or accuracy.  
- You may use, modify, and distribute the Application in accordance with its open-source license.  
- You may **not** misrepresent the origin of the Application or use its name/trademarks without permission.  

## Data & Privacy  
- The Application does **not collect, store, or share** any personal information.  
- The Application may request permission to send **notifications**, which are handled entirely on your device.  
- For more details, please see the Privacy Policy.  

## Liability  
- The Service Provider (Pranshul) is **not liable** for any direct or indirect damages, losses, or issues that may arise from using the Application.  
- This includes (but is not limited to) inaccurate information, device issues, or mobile data charges.  
- You are responsible for ensuring your device is compatible and has sufficient internet and battery to use the Application.  

## Updates & Availability  
- The Application may be updated from time to time.  
- There is no guarantee that the Application will always remain available, functional, or supported on all operating system versions.  
- The Service Provider may discontinue the Application at any time without prior notice.  

## Changes to These Terms  
These Terms & Conditions may be updated in the future. Updates will be posted in the project repository or within the Application. Continued use of the Application means you accept any revised terms.  

## Contact  
If you have any questions about these Terms & Conditions, please contact:  
benmohamedm715@gmail.com
"""

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = { Text("Terms & Conditions") },
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(
                        onClick = { navController.popBackStack() }
                    ) {
                        Symbol(
                            R.drawable.arrow_back_24px,
                            desc = "Back",
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .padding(top = innerPadding.calculateTopPadding(), start = 16.dp, end = 16.dp)
                .nestedScroll(scrollBehavior.nestedScrollConnection)
        ) {
            item {
                MarkdownText(
                    markdown = markdownData,
                    linkColor = MaterialTheme.colorScheme.tertiary,
                    onLinkClicked = { url ->
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        context.startActivity(intent)
                    }
                )
            }
            item {
                Spacer(Modifier.height(bottomPadding() + 12.dp))
            }
        }
    }

}

// PRIVACY PAGE

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PolicyPage(navController: NavController) {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val markdownData = """
Flambo is an open-source application.  

We respect your privacy. This application:  

- Does **not collect, store, or share** any personal information.  
- Does **not track** your IP address, usage data, or any identifiers.  
- Does **not send data** to us or to third parties.  

## Notifications  
The app may request permission to send you notifications.  
- Granting notification permission is **Required on Android 12+**.  
- Notifications are generated and handled **locally on your device**.  
- No notification data is collected, stored, or shared.  

## Children  
This application does not knowingly collect any personal information from anyone, including children under 13.  

## Changes  
If this Privacy Policy changes, we will update it here. Continued use of the app after changes means you accept the revised policy.  

## Contact  
If you have any questions about privacy while using Flambo, please contact us at:  
benmohamedm715@gmail.com
"""

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = { Text("Privacy policy") },
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(
                        onClick = { navController.popBackStack() }
                    ) {
                        Symbol(
                            R.drawable.arrow_back_24px,
                            desc = "Back",
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .padding(top = innerPadding.calculateTopPadding(), start = 16.dp, end = 16.dp)
                .nestedScroll(scrollBehavior.nestedScrollConnection)
        ) {
            item {
                MarkdownText(
                    markdown = markdownData,
                    linkColor = MaterialTheme.colorScheme.tertiary,
                    onLinkClicked = { url ->
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        context.startActivity(intent)
                    }
                )
            }
            item {
                Spacer(Modifier.height(bottomPadding() + 12.dp))
            }
        }
    }

}
