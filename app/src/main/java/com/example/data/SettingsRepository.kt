package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.CaptureSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.briefCastPrefs: DataStore<Preferences> by preferencesDataStore(name = "briefcast_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SCROLL_DELAY_MS = longPreferencesKey("scroll_delay_ms")
        val MAX_SCROLL_STEPS = intPreferencesKey("max_scroll_steps")
        val INCLUDE_RAW_TRANSCRIPT = booleanPreferencesKey("include_raw_transcript")
        val SAVE_COPY_TO_DOWNLOADS = booleanPreferencesKey("save_copy_to_downloads")
        val TRACKBALL_OPACITY = floatPreferencesKey("trackball_opacity")
    }

    val settingsFlow: Flow<CaptureSettings> = context.briefCastPrefs.data.map { prefs ->
        CaptureSettings(
            scrollDelayMs = prefs[Keys.SCROLL_DELAY_MS] ?: 850L,
            maxScrollSteps = prefs[Keys.MAX_SCROLL_STEPS] ?: 45,
            includeRawTranscript = prefs[Keys.INCLUDE_RAW_TRANSCRIPT] ?: true,
            saveCopyToDownloads = prefs[Keys.SAVE_COPY_TO_DOWNLOADS] ?: true,
            trackballOpacity = prefs[Keys.TRACKBALL_OPACITY] ?: 0.92f
        )
    }

    suspend fun currentSettings(): CaptureSettings = settingsFlow.first()

    suspend fun updateScrollDelay(delayMs: Long) {
        context.briefCastPrefs.edit { it[Keys.SCROLL_DELAY_MS] = delayMs }
    }

    suspend fun updateMaxScrollSteps(maxSteps: Int) {
        context.briefCastPrefs.edit { it[Keys.MAX_SCROLL_STEPS] = maxSteps.coerceIn(10, 120) }
    }

    suspend fun updateIncludeRawTranscript(include: Boolean) {
        context.briefCastPrefs.edit { it[Keys.INCLUDE_RAW_TRANSCRIPT] = include }
    }

    suspend fun updateSaveCopyToDownloads(save: Boolean) {
        context.briefCastPrefs.edit { it[Keys.SAVE_COPY_TO_DOWNLOADS] = save }
    }

    suspend fun updateTrackballOpacity(opacity: Float) {
        context.briefCastPrefs.edit { it[Keys.TRACKBALL_OPACITY] = opacity.coerceIn(0.45f, 1.0f) }
    }
}
