package com.pranshulgg.recordmaster.screens

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.pranshulgg.recordmaster.BuildConfig
import com.pranshulgg.recordmaster.R
import com.pranshulgg.recordmaster.ui.components.SettingSection
import com.pranshulgg.recordmaster.ui.components.SettingTile
import com.pranshulgg.recordmaster.ui.components.SettingsTileIcon
import com.pranshulgg.recordmaster.ui.components.Symbol
import com.pranshulgg.recordmaster.ui.theme.AppThemeMode

/**
 * Settings is an index of category cards. Each card opens a dedicated
 * sub-screen (see [settingsCategories.kt]) so the top level stays short.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPage(
    navController: NavController,
    context: Context,
    currentTheme: AppThemeMode,
    snackbarHostState: SnackbarHostState,
    onRerunAnnouncement: () -> Unit,
    onManualUpdateCheck: () -> Unit = {}
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var debugTapCount by rememberSaveable { mutableIntStateOf(0) }
    var debugUnlocked by rememberSaveable { mutableStateOf(BuildConfig.DEBUG) }
    val categoryTitleStyle = MaterialTheme.typography.titleLarge.copy(
        fontWeight = FontWeight.SemiBold
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        "Settings",
                        modifier = Modifier.clickable {
                            if (!debugUnlocked) {
                                debugTapCount += 1
                                if (debugTapCount >= 7) {
                                    debugUnlocked = true
                                }
                            }
                        }
                    )
                },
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
                scrollBehavior = scrollBehavior,
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .padding(top = innerPadding.calculateTopPadding())
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                SettingSection(
                    tiles = listOf(
                        SettingTile.NavigationTile(
                            leading = { SettingsTileIcon(R.drawable.routine_24px) },
                            title = "Personalization",
                            headlineStyle = categoryTitleStyle,
                            onClick = { navController.navigate("SettingsPersonalization") }
                        ),
                        SettingTile.NavigationTile(
                            leading = { SettingsTileIcon(R.drawable.graphic_eq_24px) },
                            title = "Recording",
                            headlineStyle = categoryTitleStyle,
                            onClick = { navController.navigate("SettingsRecordingAudio") }
                        ),
                        SettingTile.NavigationTile(
                            leading = { SettingsTileIcon(R.drawable.storage_24px) },
                            title = "Data",
                            headlineStyle = categoryTitleStyle,
                            onClick = { navController.navigate("SettingsDataReliability") }
                        ),
                        SettingTile.NavigationTile(
                            leading = { SettingsTileIcon(R.drawable.info_24px) },
                            title = "System",
                            headlineStyle = categoryTitleStyle,
                            onClick = { navController.navigate("SettingsSystemAbout") }
                        )
                    )
                )
            }

            if (debugUnlocked) {
                item {
                    SettingSection(
                        title = "Debug",
                        tiles = listOf(
                            SettingTile.NavigationTile(
                                leading = { SettingsTileIcon(R.drawable.bug_report_24px) },
                                title = "Debug tools",
                                description = "Announcement replay and remote config tools",
                                onClick = { navController.navigate("SettingsDebug") }
                            )
                        )
                    )
                }
            }
        }
    }
}
