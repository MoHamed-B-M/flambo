package com.pranshulgg.recordmaster.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp as lerpFloat
import kotlin.math.absoluteValue
import kotlinx.coroutines.launch
import com.pranshulgg.recordmaster.R
import com.pranshulgg.recordmaster.ui.components.Symbol

private data class OnboardingPage(
    val eyebrow: String,
    val title: String,
    val subtitle: String,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    val pages = remember {
        listOf(
            OnboardingPage(
                eyebrow = "Flambo 2.0",
                title = "Welcome to\nFlambo 2.0",
                subtitle = "A fresh, expressive way to capture sound. Built to feel fast, calm, and yours.",
            ),
            OnboardingPage(
                eyebrow = "What’s new",
                title = "Smarter recordings.\nLess effort.",
                subtitle = "AI transcription turns speech into text on your device, and auto-backup helps keep long takes safe.",
            ),
            OnboardingPage(
                eyebrow = "Set up",
                title = "Ready when\nyou are",
                subtitle = "Allow microphone access to record audio, and notifications so Flambo can keep recording safely in the background.",
            ),
        )
    }
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val pagerScope = rememberCoroutineScope()

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun hasNotificationPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    var micGranted by remember { mutableStateOf(hasMicPermission()) }
    var notificationsGranted by remember { mutableStateOf(hasNotificationPermission()) }
    var finishAfterPermissionFlow by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {
            notificationsGranted = hasNotificationPermission()
            if (finishAfterPermissionFlow) onFinished()
        }
    )

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            micGranted = granted || hasMicPermission()
            val needsNotificationPermission =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission()
            if (finishAfterPermissionFlow && needsNotificationPermission) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                notificationsGranted = hasNotificationPermission()
                if (finishAfterPermissionFlow) onFinished()
            }
        }
    )

    val infinite = rememberInfiniteTransition(label = "onboarding-bg")
    val rotationA by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 26000, easing = LinearEasing)),
        label = "rotationA",
    )
    val rotationB by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 32000, easing = LinearEasing)),
        label = "rotationB",
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    val drift by infinite.animateFloat(
        initialValue = -18f,
        targetValue = 18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "drift",
    )
    val micPulse by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "micPulse",
    )

    val cookieShape = MaterialShapes.Cookie9Sided.toShape()
    val cloverShape = MaterialShapes.Clover4Leaf.toShape()
    val pillShape = MaterialShapes.Pill.toShape()
    val sunnyShape = MaterialShapes.Sunny.toShape()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(WindowInsets.safeDrawing.asPaddingValues())
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 24.dp, end = 8.dp)
                    .graphicsLayer {
                        rotationZ = rotationA
                        translationY = drift
                        scaleX = pulse
                        scaleY = pulse
                    }
                    .size(240.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = cookieShape,
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 84.dp, end = 72.dp)
                    .graphicsLayer {
                        rotationZ = rotationB * 0.35f
                        scaleX = 1.1f - (pulse - 1f)
                        scaleY = 1.1f - (pulse - 1f)
                    }
                    .size(132.dp)
                    .background(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                        shape = cloverShape,
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 10.dp, bottom = 120.dp)
                    .graphicsLayer {
                        rotationZ = rotationB
                        translationX = -drift
                        scaleX = 1.12f - (pulse - 1f)
                        scaleY = 1.12f - (pulse - 1f)
                    }
                    .size(width = 280.dp, height = 180.dp)
                    .background(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
                        shape = pillShape,
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 28.dp)
                    .graphicsLayer {
                        rotationZ = rotationA * 0.2f
                        scaleX = pulse
                        scaleY = pulse
                    }
                    .size(110.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                        shape = sunnyShape,
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
            ) {
                Text(
                    text = "Flambo",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp),
                )

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) { page ->
                    val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                    val pageScale = lerpFloat(0.88f, 1f, 1f - pageOffset)
                    val pageAlpha = lerpFloat(0.55f, 1f, 1f - pageOffset)
                    val item = pages[page]
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = pageScale
                                scaleY = pageScale
                                alpha = pageAlpha
                                translationX = size.width * 0.12f * ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                            }
                            .padding(top = 24.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = item.eyebrow,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(18.dp))
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(18.dp))
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(0.92f),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = true),
                            contentAlignment = Alignment.Center,
                        ) {
                            when (page) {
                                0 -> {
                                    Box(
                                        modifier = Modifier
                                            .graphicsLayer {
                                                scaleX = micPulse
                                                scaleY = micPulse
                                            }
                                            .size(220.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Symbol(
                                            icon = R.drawable.graphic_eq_24px,
                                            desc = "Microphone",
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            size = 96.dp,
                                        )
                                    }
                                }

                                1 -> {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(14.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        FeaturePill(
                                            title = "AI transcription",
                                            body = "Turn recordings into text on your device with Whisper.",
                                        )
                                        FeaturePill(
                                            title = "Auto-backup",
                                            body = "Save long takes in chunks so progress is safer.",
                                        )
                                    }
                                }

                                else -> {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(14.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        PermissionPill(
                                            title = "Microphone",
                                            body = "Needed to capture your recordings.",
                                            granted = micGranted,
                                            buttonLabel = if (micGranted) "Allowed" else "Allow microphone",
                                            onClick = {
                                                if (hasMicPermission()) {
                                                    micGranted = true
                                                } else {
                                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            },
                                        )
                                        PermissionPill(
                                            title = "Notifications",
                                            body = "Shows recording status while Flambo works in the background.",
                                            granted = notificationsGranted,
                                            buttonLabel = when {
                                                notificationsGranted -> "Allowed"
                                                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> "Not needed"
                                                else -> "Allow notifications"
                                            },
                                            onClick = {
                                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                                    notificationsGranted = true
                                                } else if (hasNotificationPermission()) {
                                                    notificationsGranted = true
                                                } else {
                                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OnboardingPagerIndicator(
                    pageCount = pages.size,
                    currentPage = pagerState.currentPage,
                    currentPageOffsetFraction = pagerState.currentPageOffsetFraction,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 8.dp, bottom = 18.dp),
                )

                val isLastPage = pagerState.currentPage == pages.lastIndex
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                val buttonScale by animateFloatAsState(
                    targetValue = if (pressed) 0.96f else 1f,
                    animationSpec = spring(dampingRatio = 0.5f, stiffness = 400f),
                    label = "onboarding-button-scale",
                )

                Button(
                    onClick = {
                        when {
                            !isLastPage -> {
                                pagerScope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                            }
                            !hasMicPermission() -> {
                                finishAfterPermissionFlow = true
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission() -> {
                                finishAfterPermissionFlow = true
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            else -> onFinished()
                        }
                    },
                    interactionSource = interactionSource,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .graphicsLayer {
                            scaleX = buttonScale
                            scaleY = buttonScale
                        },
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(
                        text = when {
                            !isLastPage -> "Next"
                            !micGranted -> "Allow microphone"
                            !notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> "Allow notifications"
                            else -> "Start Recording"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun FeaturePill(
    title: String,
    body: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PermissionPill(
    title: String,
    body: String,
    granted: Boolean,
    buttonLabel: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onClick,
            enabled = !granted,
            shape = RoundedCornerShape(18.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (granted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primary,
                contentColor = if (granted) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
        ) {
            Text(buttonLabel)
        }
    }
}

@Composable
private fun OnboardingPagerIndicator(
    pageCount: Int,
    currentPage: Int,
    currentPageOffsetFraction: Float,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pageCount) { index ->
            val distance = ((currentPage + currentPageOffsetFraction) - index).absoluteValue.coerceIn(0f, 1f)
            val width = lerp(34.dp, 10.dp, distance)
            val height = lerp(10.dp, 8.dp, distance)
            val color = if (distance < 0.001f) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f + (0.20f * (1f - distance)))
            }
            Box(
                modifier = Modifier
                    .height(height)
                    .width(width)
                    .clip(RoundedCornerShape(50))
                    .background(color)
            )
        }
    }
}
