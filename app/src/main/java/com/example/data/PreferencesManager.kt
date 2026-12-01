package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

private val Context.dataStore by preferencesDataStore(name = "ms_messenger_prefs")

class PreferencesManager(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val WALLPAPER_ID = stringPreferencesKey("wallpaper_id")
        val NOTIFICATION_SOUND = stringPreferencesKey("notification_sound")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val AUTO_DOWNLOAD = stringPreferencesKey("auto_download_media")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val TWO_STEP_PIN_HASH = stringPreferencesKey("two_step_pin_hash")
        val FONT_SCALE = stringPreferencesKey("font_scale")
        val ALWAYS_ON_BACKGROUND = booleanPreferencesKey("always_on_background")
        val CALL_RINGTONE_ENABLED = booleanPreferencesKey("call_ringtone_enabled")
    }

    val themeModeFlow: Flow<String> = context.dataStore.data.map { it[Keys.THEME_MODE] ?: "system" }
    val wallpaperIdFlow: Flow<String> = context.dataStore.data.map { it[Keys.WALLPAPER_ID] ?: "emerald_default" }
    val appLockEnabledFlow: Flow<Boolean> = context.dataStore.data.map { it[Keys.APP_LOCK_ENABLED] ?: false }
    val twoStepPinHashFlow: Flow<String?> = context.dataStore.data.map { it[Keys.TWO_STEP_PIN_HASH] }
    val languageCodeFlow: Flow<String> = context.dataStore.data.map { it[Keys.LANGUAGE_CODE] ?: "en" }
    val alwaysOnBackgroundFlow: Flow<Boolean> = context.dataStore.data.map { it[Keys.ALWAYS_ON_BACKGROUND] ?: true }
    val callRingtoneEnabledFlow: Flow<Boolean> = context.dataStore.data.map { it[Keys.CALL_RINGTONE_ENABLED] ?: true }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setWallpaperId(id: String) {
        context.dataStore.edit { it[Keys.WALLPAPER_ID] = id }
    }

    suspend fun setNotificationSound(sound: String) {
        context.dataStore.edit { it[Keys.NOTIFICATION_SOUND] = sound }
    }

    suspend fun setLanguageCode(code: String) {
        context.dataStore.edit { it[Keys.LANGUAGE_CODE] = code }
    }

    suspend fun setAutoDownload(mode: String) {
        context.dataStore.edit { it[Keys.AUTO_DOWNLOAD] = mode }
    }

    suspend fun setAlwaysOnBackground(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ALWAYS_ON_BACKGROUND] = enabled }
    }

    suspend fun setCallRingtoneEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CALL_RINGTONE_ENABLED] = enabled }
    }

    suspend fun setAppLock(enabled: Boolean, pinHash: String? = null) {
        context.dataStore.edit {
            it[Keys.APP_LOCK_ENABLED] = enabled
            if (pinHash != null) {
                it[Keys.TWO_STEP_PIN_HASH] = pinHash
            } else if (!enabled) {
                it.remove(Keys.TWO_STEP_PIN_HASH)
            }
        }
    }

    fun calculateCacheSizeBytes(): Long {
        fun dirSize(dir: File?): Long {
            if (dir == null || !dir.exists()) return 0L
            return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
        return dirSize(context.cacheDir) + dirSize(context.externalCacheDir)
    }

    fun clearLocalCache(): Long {
        context.cacheDir?.deleteRecursively()
        context.externalCacheDir?.deleteRecursively()
        return calculateCacheSizeBytes()
    }
}
