package com.pranshulgg.recordmaster

import com.pranshulgg.recordmaster.core.data.RemoteConfigJson
import com.pranshulgg.recordmaster.core.domain.AppFont
import com.pranshulgg.recordmaster.helpers.PreferencesHelper
import com.pranshulgg.recordmaster.ui.theme.AppThemeMode
import com.pranshulgg.recordmaster.ui.theme.AppearancePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Coordinates cold-start warm-up off the main thread.
 *
 * [isAppReady] flips to true only after the font/theme snapshot, Room, the
 * default folder scan + StorageWatcher, and the cached remote config have been
 * loaded. Each step is guarded so a failure never leaves the loading screen
 * stuck; the cached config read has a short timeout and never touches the network.
 */
class AppStartupState(private val app: RecordMasterApp) {

    data class CachedAppearance(
        val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
        val colorSeed: String = DEFAULT_SEED_COLOR,
        val useDynamicColor: Boolean = false,
        val useExpressiveColor: Boolean = true,
        val useBlackAndWhite: Boolean = false,
        val useAmoledMode: Boolean = false,
        val selectedFont: AppFont = AppFont.DEFAULT,
        val customFontName: String? = null,
    )

    private val _isAppReady = MutableStateFlow(false)
    val isAppReady: StateFlow<Boolean> = _isAppReady.asStateFlow()

    private val _cachedAppearance = MutableStateFlow<CachedAppearance?>(null)
    val cachedAppearance: StateFlow<CachedAppearance?> = _cachedAppearance.asStateFlow()

    private val started = AtomicBoolean(false)

    /** Safe to call from [RecordMasterApp.onCreate]; runs at most once. */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        app.appScope.launch {
            withContext(Dispatchers.IO) {
                // 1. Font preferences + cached theme (no runBlocking on the main thread).
                val appearance = runCatching {
                    CachedAppearance(
                        themeMode = AppThemeMode.current(),
                        colorSeed = PreferencesHelper.getString("seedColor") ?: DEFAULT_SEED_COLOR,
                        useDynamicColor = PreferencesHelper.getBool("useDynamicColors") ?: false,
                        useExpressiveColor = PreferencesHelper.getBool("useExpressiveColor") ?: true,
                        useBlackAndWhite = AppearancePreferences.blackAndWhite,
                        useAmoledMode = AppearancePreferences.amoledMode,
                        selectedFont = app.fontPrefs.selectedFont(),
                        customFontName = app.fontPrefs.customFontNameFlow.first(),
                    )
                }.getOrDefault(CachedAppearance())
                _cachedAppearance.value = appearance

                // 2. Room warm-up: open the database and run a cheap query so
                //    schema creation/migration happens before the UI observes it.
                runCatching { app.database.recordingDao().activeTitles() }

                // 3. Remove stale transcription parts, then scan the default
                //    folder and arm the StorageWatcher.
                runCatching { app.transcription.modelManager.cleanupStaleParts() }
                runCatching { app.warmUpStorage() }

                // 4. Cached remote config only (non-blocking, no network fetch).
                withTimeoutOrNull(CACHE_LOAD_TIMEOUT_MS) {
                    runCatching {
                        val json = app.prefs.activeRemoteConfigJson()
                        if (json.isNotBlank()) RemoteConfigJson.fromJson(json)
                    }
                }
            }
            _isAppReady.value = true
        }
    }

    companion object {
        const val DEFAULT_SEED_COLOR = "0xff0000FF"
        private const val CACHE_LOAD_TIMEOUT_MS = 1_500L
    }
}
