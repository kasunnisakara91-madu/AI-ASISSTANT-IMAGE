package com.example.data.local

import android.content.Context
import android.os.SystemClock
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "ai_assistant_studio_prefs")

data class StudioSettingsSnapshot(
  val installationId: String,
  val backendToken: String,
  val backendBaseUrl: String,
  val imageModel: String,
  val editModel: String,
)

data class LocalQuotaRecord(
  val usedCount: Int,
  val cooldownUntilEpochMs: Long?,
  val cooldownElapsedDeadlineMs: Long?,
  val windowStartEpochMs: Long,
)

class AppPreferences(private val context: Context) {

  private object Keys {
    val INSTALLATION_ID = stringPreferencesKey("installation_id")
    val BACKEND_TOKEN = stringPreferencesKey("backend_token")
    val BACKEND_BASE_URL = stringPreferencesKey("backend_base_url")
    val IMAGE_MODEL = stringPreferencesKey("image_model")
    val EDIT_MODEL = stringPreferencesKey("edit_model")

    val LOCAL_QUOTA_USED = intPreferencesKey("local_quota_used")
    val LOCAL_WINDOW_START_EPOCH_MS = longPreferencesKey("local_window_start_epoch_ms")
    val LOCAL_COOLDOWN_UNTIL_EPOCH_MS = longPreferencesKey("local_cooldown_until_epoch_ms")
    val LOCAL_COOLDOWN_ELAPSED_DEADLINE_MS =
      longPreferencesKey("local_cooldown_elapsed_deadline_ms")
    val LAST_BOOT_UPTIME_ELAPSED_MS = longPreferencesKey("last_boot_uptime_elapsed_ms")
  }

  private val defaultImageModel =
    BuildConfig.OPENAI_IMAGE_MODEL.takeIf { it.isNotBlank() } ?: "gpt-image-2.6-flare"
  private val defaultEditModel =
    BuildConfig.OPENAI_EDIT_MODEL.takeIf { it.isNotBlank() } ?: "gpt-image-2.6-sunburst"
  private val defaultBackendUrl =
    BuildConfig.BACKEND_BASE_URL
      .trim()
      .takeUnless { it.equals("NONE", ignoreCase = true) }
      ?.trimEnd('/') ?: ""

  val settingsFlow: Flow<StudioSettingsSnapshot> =
    context.studioDataStore.data.map { prefs ->
      StudioSettingsSnapshot(
        installationId = prefs[Keys.INSTALLATION_ID] ?: "",
        backendToken = prefs[Keys.BACKEND_TOKEN] ?: "",
        backendBaseUrl = prefs[Keys.BACKEND_BASE_URL] ?: defaultBackendUrl,
        imageModel = prefs[Keys.IMAGE_MODEL]?.ifBlank { defaultImageModel } ?: defaultImageModel,
        editModel = prefs[Keys.EDIT_MODEL]?.ifBlank { defaultEditModel } ?: defaultEditModel,
      )
    }

  suspend fun ensureInstallationId(): String {
    val existing = context.studioDataStore.data.first()[Keys.INSTALLATION_ID]
    if (!existing.isNullOrBlank()) return existing
    val generated = UUID.randomUUID().toString()
    context.studioDataStore.edit { it[Keys.INSTALLATION_ID] = generated }
    return generated
  }

  suspend fun getSettings(): StudioSettingsSnapshot {
    val installId = ensureInstallationId()
    return settingsFlow.first().copy(installationId = installId)
  }

  suspend fun saveBackendToken(token: String) {
    context.studioDataStore.edit { it[Keys.BACKEND_TOKEN] = token }
  }

  suspend fun updateBackendUrl(url: String) {
    val normalized = url.trim().trimEnd('/')
    context.studioDataStore.edit {
      it[Keys.BACKEND_BASE_URL] = normalized
      it[Keys.BACKEND_TOKEN] = ""
    }
  }

  suspend fun updateImageModel(model: String) {
    val clean = model.trim().ifBlank { defaultImageModel }
    context.studioDataStore.edit { it[Keys.IMAGE_MODEL] = clean }
  }

  suspend fun updateEditModel(model: String) {
    val clean = model.trim().ifBlank { defaultEditModel }
    context.studioDataStore.edit { it[Keys.EDIT_MODEL] = clean }
  }

  suspend fun readLocalQuotaRecord(): LocalQuotaRecord {
    val prefs = context.studioDataStore.data.first()
    val nowElapsed = SystemClock.elapsedRealtime()
    val savedLastElapsed = prefs[Keys.LAST_BOOT_UPTIME_ELAPSED_MS] ?: nowElapsed
    // If device rebooted (elapsedRealtime reset below saved value), clear elapsed deadline so epoch fallback applies
    val storedElapsedDeadline = prefs[Keys.LOCAL_COOLDOWN_ELAPSED_DEADLINE_MS]
    val validElapsedDeadline =
      if (storedElapsedDeadline != null && nowElapsed >= savedLastElapsed) {
        storedElapsedDeadline
      } else {
        null
      }

    return LocalQuotaRecord(
      usedCount = prefs[Keys.LOCAL_QUOTA_USED] ?: 0,
      cooldownUntilEpochMs = prefs[Keys.LOCAL_COOLDOWN_UNTIL_EPOCH_MS],
      cooldownElapsedDeadlineMs = validElapsedDeadline,
      windowStartEpochMs = prefs[Keys.LOCAL_WINDOW_START_EPOCH_MS] ?: 0L,
    )
  }

  suspend fun saveLocalQuotaRecord(
    usedCount: Int,
    windowStartEpochMs: Long,
    cooldownUntilEpochMs: Long?,
    cooldownElapsedDeadlineMs: Long?,
  ) {
    context.studioDataStore.edit { prefs ->
      prefs[Keys.LOCAL_QUOTA_USED] = usedCount
      prefs[Keys.LOCAL_WINDOW_START_EPOCH_MS] = windowStartEpochMs
      prefs[Keys.LAST_BOOT_UPTIME_ELAPSED_MS] = SystemClock.elapsedRealtime()
      if (cooldownUntilEpochMs != null) {
        prefs[Keys.LOCAL_COOLDOWN_UNTIL_EPOCH_MS] = cooldownUntilEpochMs
      } else {
        prefs.remove(Keys.LOCAL_COOLDOWN_UNTIL_EPOCH_MS)
      }
      if (cooldownElapsedDeadlineMs != null) {
        prefs[Keys.LOCAL_COOLDOWN_ELAPSED_DEADLINE_MS] = cooldownElapsedDeadlineMs
      } else {
        prefs.remove(Keys.LOCAL_COOLDOWN_ELAPSED_DEADLINE_MS)
      }
    }
  }
}
