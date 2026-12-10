package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "chat_lanka_prefs")

class AppPreferences(private val context: Context) {

  private object Keys {
    val API_URL = stringPreferencesKey("api_url")
    val JWT_TOKEN = stringPreferencesKey("jwt_token")
    val CURRENT_USER_JSON = stringPreferencesKey("current_user_json")
    val DARK_MODE = booleanPreferencesKey("dark_mode")
    val NOTIF_MESSAGES = booleanPreferencesKey("notif_messages")
    val NOTIF_GROUPS = booleanPreferencesKey("notif_groups")
    val NOTIF_CALLS = booleanPreferencesKey("notif_calls")
    val NOTIF_SOUND = booleanPreferencesKey("notif_sound")
  }

  val apiUrlFlow: Flow<String> =
    context.dataStore.data.map { prefs ->
      val saved = prefs[Keys.API_URL]
      when {
        saved == null -> defaultBuildConfigUrl()
        saved.isBlank() || saved.equals("NONE", ignoreCase = true) -> ""
        else -> normalizeBaseUrl(saved)
      }
    }

  val jwtTokenFlow: Flow<String> =
    context.dataStore.data.map { prefs -> prefs[Keys.JWT_TOKEN].orEmpty() }

  val currentUserJsonFlow: Flow<String> =
    context.dataStore.data.map { prefs -> prefs[Keys.CURRENT_USER_JSON].orEmpty() }

  val darkModeFlow: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[Keys.DARK_MODE] ?: true }

  val notifMessagesFlow: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[Keys.NOTIF_MESSAGES] ?: true }

  val notifGroupsFlow: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[Keys.NOTIF_GROUPS] ?: true }

  val notifCallsFlow: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[Keys.NOTIF_CALLS] ?: true }

  val notifSoundFlow: Flow<Boolean> =
    context.dataStore.data.map { prefs -> prefs[Keys.NOTIF_SOUND] ?: true }

  suspend fun getApiUrl(): String = apiUrlFlow.first()

  suspend fun getJwtToken(): String = jwtTokenFlow.first()

  suspend fun getCurrentUserJson(): String = currentUserJsonFlow.first()

  suspend fun saveApiUrl(url: String) {
    val cleaned = normalizeBaseUrl(url)
    context.dataStore.edit { prefs ->
      prefs[Keys.API_URL] = if (cleaned.isBlank()) "NONE" else cleaned
    }
  }

  suspend fun saveSession(token: String, userJson: String) {
    context.dataStore.edit { prefs ->
      prefs[Keys.JWT_TOKEN] = token
      prefs[Keys.CURRENT_USER_JSON] = userJson
    }
  }

  suspend fun saveUserJson(userJson: String) {
    context.dataStore.edit { prefs -> prefs[Keys.CURRENT_USER_JSON] = userJson }
  }

  suspend fun saveDarkMode(enabled: Boolean) {
    context.dataStore.edit { prefs -> prefs[Keys.DARK_MODE] = enabled }
  }

  suspend fun saveNotificationPrefs(
    messages: Boolean,
    groups: Boolean,
    calls: Boolean,
    sound: Boolean,
  ) {
    context.dataStore.edit { prefs ->
      prefs[Keys.NOTIF_MESSAGES] = messages
      prefs[Keys.NOTIF_GROUPS] = groups
      prefs[Keys.NOTIF_CALLS] = calls
      prefs[Keys.NOTIF_SOUND] = sound
    }
  }

  suspend fun clearSession() {
    context.dataStore.edit { prefs ->
      prefs.remove(Keys.JWT_TOKEN)
      prefs.remove(Keys.CURRENT_USER_JSON)
    }
  }

  companion object {
    fun defaultBuildConfigUrl(): String {
      val primary = BuildConfig.CHAT_LANKA_API_URL.trim()
      if (primary.isNotBlank() && !primary.equals("NONE", ignoreCase = true)) {
        return normalizeBaseUrl(primary)
      }
      val fallback = BuildConfig.BACKEND_BASE_URL.trim()
      if (fallback.isNotBlank() && !fallback.equals("NONE", ignoreCase = true)) {
        return normalizeBaseUrl(fallback)
      }
      return ""
    }

    fun normalizeBaseUrl(raw: String): String {
      val trimmed = raw.trim().trimEnd('/')
      if (trimmed.isBlank() || trimmed.equals("NONE", ignoreCase = true)) return ""
      return if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
      ) {
        trimmed
      } else {
        "https://$trimmed"
      }
    }
  }
}
