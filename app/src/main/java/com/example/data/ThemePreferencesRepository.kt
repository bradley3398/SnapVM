package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.StudioTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "snapvm_studio_prefs")

data class StudioPreferences(
    val theme: StudioTheme = StudioTheme.SNAPVM_DARK,
    val defaultBigLittlePinning: Boolean = true,
    val defaultUfsDirectIo: Boolean = true,
    val defaultTcgMultiThread: Boolean = true,
    val targetRefreshFps: Int = 60,
    val turboRgb565: Boolean = true,
    val keepScreenOn: Boolean = true,
    val sustainedPerformanceMode: Boolean = true
)

class ThemePreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_ID = stringPreferencesKey("studio_theme_id")
        val BIG_LITTLE_PIN = booleanPreferencesKey("default_big_little_pinning")
        val UFS_DIRECT_IO = booleanPreferencesKey("default_ufs_direct_io")
        val TCG_MULTI_THREAD = booleanPreferencesKey("default_tcg_multi_thread")
        val TARGET_REFRESH_FPS = intPreferencesKey("target_refresh_fps")
        val TURBO_RGB565 = booleanPreferencesKey("turbo_rgb565")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SUSTAINED_PERF = booleanPreferencesKey("sustained_performance_mode")
    }

    val preferencesFlow: Flow<StudioPreferences> = context.studioDataStore.data.map { prefs ->
        StudioPreferences(
            theme = StudioTheme.fromId(prefs[Keys.THEME_ID] ?: StudioTheme.SNAPVM_DARK.id),
            defaultBigLittlePinning = prefs[Keys.BIG_LITTLE_PIN] ?: true,
            defaultUfsDirectIo = prefs[Keys.UFS_DIRECT_IO] ?: true,
            defaultTcgMultiThread = prefs[Keys.TCG_MULTI_THREAD] ?: true,
            targetRefreshFps = prefs[Keys.TARGET_REFRESH_FPS] ?: 60,
            turboRgb565 = prefs[Keys.TURBO_RGB565] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            sustainedPerformanceMode = prefs[Keys.SUSTAINED_PERF] ?: true
        )
    }

    suspend fun setTheme(theme: StudioTheme) {
        context.studioDataStore.edit { it[Keys.THEME_ID] = theme.id }
    }

    suspend fun setDefaultBigLittlePinning(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.BIG_LITTLE_PIN] = enabled }
    }

    suspend fun setDefaultUfsDirectIo(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.UFS_DIRECT_IO] = enabled }
    }

    suspend fun setDefaultTcgMultiThread(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.TCG_MULTI_THREAD] = enabled }
    }

    suspend fun setTargetRefreshFps(fps: Int) {
        context.studioDataStore.edit { it[Keys.TARGET_REFRESH_FPS] = fps }
    }

    suspend fun setTurboRgb565(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.TURBO_RGB565] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setSustainedPerformanceMode(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.SUSTAINED_PERF] = enabled }
    }
}
