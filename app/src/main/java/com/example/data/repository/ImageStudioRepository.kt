package com.example.data.repository

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import com.example.BuildConfig
import com.example.data.local.AppPreferences
import com.example.data.local.ImageFileHelper
import com.example.data.local.ImageHistoryDao
import com.example.data.local.StudioSettingsSnapshot
import com.example.data.local.toEntity
import com.example.data.model.AspectRatioOption
import com.example.data.model.BackendHealthResult
import com.example.data.model.GeneratedImageItem
import com.example.data.model.ImageQuality
import com.example.data.model.ImageStyle
import com.example.data.model.QuotaSource
import com.example.data.model.QuotaStatus
import com.example.data.model.ReferenceImageItem
import com.example.data.remote.BackendApiClient
import com.example.data.remote.OpenAiImageClient
import com.example.data.remote.OpenAiImagePayload
import com.example.data.remote.StudioApiException
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ImageStudioRepository(
  private val preferences: AppPreferences,
  private val historyDao: ImageHistoryDao,
  private val fileHelper: ImageFileHelper,
  private val openAiClient: OpenAiImageClient = OpenAiImageClient(),
  private val backendClient: BackendApiClient = BackendApiClient(),
) {

  companion object {
    const val MAX_IMAGES_PER_WINDOW = 7
    const val COOLDOWN_DURATION_MS = 20L * 60L * 1000L
  }

  private val quotaMutex = Mutex()

  val settingsFlow: Flow<StudioSettingsSnapshot> = preferences.settingsFlow

  val historyFlow: Flow<List<GeneratedImageItem>> =
    historyDao.observeAll().map { entities -> entities.map { it.toDomain() } }

  fun hasPrototypeApiKey(): Boolean {
    val key = BuildConfig.OPENAI_API_KEY
    return key.isNotBlank() && key != "YOUR_OPENAI_API_KEY" && !key.equals("NONE", ignoreCase = true)
  }

  fun createCameraUri(): Uri = fileHelper.createCameraCaptureUri()

  suspend fun processPickedImage(uri: Uri): Result<ReferenceImageItem> =
    fileHelper.processSelectedUri(uri)

  suspend fun createReferenceFromGenerated(item: GeneratedImageItem): Result<ReferenceImageItem> =
    fileHelper.createReferenceFromLocalFile(
      filePath = item.localFilePath,
      label = "edit_source_${item.id.take(6)}.png",
    )

  suspend fun refreshQuotaStatus(): QuotaStatus {
    val settings = preferences.getSettings()
    if (settings.backendBaseUrl.isNotBlank()) {
      val serverResult =
        runCatching {
          val res =
            backendClient.fetchLimit(
              baseUrl = settings.backendBaseUrl,
              installId = settings.installationId,
              sessionToken = settings.backendToken,
            )
          res.updatedSessionToken?.let { preferences.saveBackendToken(it) }
          res.quota
        }
      if (serverResult.isSuccess) {
        return serverResult.getOrThrow()
      }
    }
    return quotaMutex.withLock { evaluateLocalQuotaState() }
  }

  suspend fun checkBackendHealth(url: String): BackendHealthResult =
    backendClient.checkHealth(url)

  suspend fun updateBackendUrl(url: String) = preferences.updateBackendUrl(url)

  suspend fun updateImageModel(model: String) = preferences.updateImageModel(model)

  suspend fun updateEditModel(model: String) = preferences.updateEditModel(model)

  suspend fun generateOrImageToImage(
    rawPrompt: String,
    style: ImageStyle,
    customStyleText: String,
    aspectRatio: AspectRatioOption,
    quality: ImageQuality,
    requestedCount: Int,
    referenceImages: List<ReferenceImageItem>,
    preserveDetails: Boolean,
  ): Result<Pair<List<GeneratedImageItem>, QuotaStatus>> {
    val cleanPrompt = rawPrompt.trim()
    if (cleanPrompt.isBlank()) {
      return Result.failure(IllegalArgumentException("Please enter an image generation prompt."))
    }

    val fullPrompt = buildStyledPrompt(cleanPrompt, style, customStyleText, preserveDetails, referenceImages.isNotEmpty())
    val settings = preferences.getSettings()

    if (settings.backendBaseUrl.isNotBlank()) {
      return runCatching {
        val model = settings.imageModel
        val response =
          if (referenceImages.isEmpty()) {
            backendClient.generateImages(
              baseUrl = settings.backendBaseUrl,
              installId = settings.installationId,
              sessionToken = settings.backendToken,
              prompt = fullPrompt,
              style = if (style == ImageStyle.CUSTOM) customStyleText.ifBlank { "Custom" } else style.label,
              aspectRatio = aspectRatio,
              quality = quality,
              count = requestedCount,
              model = model,
            )
          } else {
            backendClient.editImages(
              baseUrl = settings.backendBaseUrl,
              installId = settings.installationId,
              sessionToken = settings.backendToken,
              prompt = fullPrompt,
              style = if (style == ImageStyle.CUSTOM) customStyleText.ifBlank { "Custom" } else style.label,
              aspectRatio = aspectRatio,
              quality = quality,
              count = requestedCount,
              model = model,
              preserveDetails = preserveDetails,
              referenceImages = referenceImages,
            )
          }
        response.updatedSessionToken?.let { preferences.saveBackendToken(it) }
        val savedItems =
          persistPayloads(
            payloads = response.images,
            prompt = cleanPrompt,
            editPrompt = null,
            style = style,
            customStyleText = customStyleText,
            aspectRatio = aspectRatio,
            quality = quality,
            modelUsed = response.modelUsed,
            isEdited = false,
          )
        savedItems to response.quota
      }
    }

    // Prototype direct mode with strict local 7-per-20m atomic reservation + refund
    return runCatching {
      val currentQuota = quotaMutex.withLock { reserveLocalQuota(requestedCount) }
      val model = settings.imageModel
      val payloads =
        try {
          if (referenceImages.isEmpty()) {
            openAiClient.generateImages(
              apiKey = BuildConfig.OPENAI_API_KEY,
              model = model,
              prompt = fullPrompt,
              count = requestedCount,
              aspectRatio = aspectRatio,
              quality = quality,
            )
          } else {
            openAiClient.editImages(
              apiKey = BuildConfig.OPENAI_API_KEY,
              model = model,
              prompt = fullPrompt,
              referenceImages = referenceImages,
              count = requestedCount,
              aspectRatio = aspectRatio,
              quality = quality,
            )
          }
        } catch (t: Throwable) {
          // Failed API requests must NEVER consume quota
          quotaMutex.withLock { refundLocalQuota(requestedCount) }
          throw t
        }

      val actualCount = payloads.size.coerceAtMost(requestedCount)
      val unusedToRefund = (requestedCount - actualCount).coerceAtLeast(0)
      val finalQuota =
        quotaMutex.withLock {
          if (unusedToRefund > 0) refundLocalQuota(unusedToRefund) else currentQuota
        }

      val savedItems =
        persistPayloads(
          payloads = payloads,
          prompt = cleanPrompt,
          editPrompt = null,
          style = style,
          customStyleText = customStyleText,
          aspectRatio = aspectRatio,
          quality = quality,
          modelUsed = model,
          isEdited = false,
        )
      savedItems to finalQuota
    }
  }

  suspend fun editExistingImage(
    originalPrompt: String,
    editInstruction: String,
    style: ImageStyle,
    customStyleText: String,
    aspectRatio: AspectRatioOption,
    quality: ImageQuality,
    preserveDetails: Boolean,
    sourceImage: ReferenceImageItem,
  ): Result<Pair<List<GeneratedImageItem>, QuotaStatus>> {
    val cleanEdit = editInstruction.trim()
    if (cleanEdit.isBlank()) {
      return Result.failure(IllegalArgumentException("Please enter an editing instruction."))
    }

    val fullEditPrompt =
      buildStyledPrompt(
        basePrompt = cleanEdit,
        style = style,
        customStyleText = customStyleText,
        preserveDetails = preserveDetails,
        hasReference = true,
      )
    val settings = preferences.getSettings()
    val model = settings.editModel

    if (settings.backendBaseUrl.isNotBlank()) {
      return runCatching {
        val response =
          backendClient.editImages(
            baseUrl = settings.backendBaseUrl,
            installId = settings.installationId,
            sessionToken = settings.backendToken,
            prompt = fullEditPrompt,
            style = if (style == ImageStyle.CUSTOM) customStyleText.ifBlank { "Custom" } else style.label,
            aspectRatio = aspectRatio,
            quality = quality,
            count = 1,
            model = model,
            preserveDetails = preserveDetails,
            referenceImages = listOf(sourceImage),
          )
        response.updatedSessionToken?.let { preferences.saveBackendToken(it) }
        val savedItems =
          persistPayloads(
            payloads = response.images,
            prompt = originalPrompt.ifBlank { cleanEdit },
            editPrompt = cleanEdit,
            style = style,
            customStyleText = customStyleText,
            aspectRatio = aspectRatio,
            quality = quality,
            modelUsed = response.modelUsed,
            isEdited = true,
          )
        savedItems to response.quota
      }
    }

    return runCatching {
      val currentQuota = quotaMutex.withLock { reserveLocalQuota(1) }
      val payloads =
        try {
          openAiClient.editImages(
            apiKey = BuildConfig.OPENAI_API_KEY,
            model = model,
            prompt = fullEditPrompt,
            referenceImages = listOf(sourceImage),
            count = 1,
            aspectRatio = aspectRatio,
            quality = quality,
          )
        } catch (t: Throwable) {
          quotaMutex.withLock { refundLocalQuota(1) }
          throw t
        }
      val savedItems =
        persistPayloads(
          payloads = payloads,
          prompt = originalPrompt.ifBlank { cleanEdit },
          editPrompt = cleanEdit,
          style = style,
          customStyleText = customStyleText,
          aspectRatio = aspectRatio,
          quality = quality,
          modelUsed = model,
          isEdited = true,
        )
      savedItems to currentQuota
    }
  }

  suspend fun downloadImageToGallery(localPath: String): Result<String> =
    fileHelper.downloadToDeviceGallery(localPath)

  suspend fun buildShareIntent(localPath: String, prompt: String): Result<Intent> =
    fileHelper.buildShareIntent(localPath, prompt)

  suspend fun deleteHistoryItem(item: GeneratedImageItem) {
    historyDao.deleteById(item.id)
    fileHelper.deleteLocalFile(item.localFilePath)
  }

  suspend fun clearAllHistory() {
    historyDao.clearAll()
    fileHelper.clearAllGeneratedFiles()
  }

  private suspend fun persistPayloads(
    payloads: List<OpenAiImagePayload>,
    prompt: String,
    editPrompt: String?,
    style: ImageStyle,
    customStyleText: String,
    aspectRatio: AspectRatioOption,
    quality: ImageQuality,
    modelUsed: String,
    isEdited: Boolean,
  ): List<GeneratedImageItem> {
    val now = System.currentTimeMillis()
    val items = mutableListOf<GeneratedImageItem>()
    payloads.forEach { payload ->
      val savedFile =
        when {
          !payload.base64Json.isNullOrBlank() -> fileHelper.saveGeneratedBase64(payload.base64Json)
          !payload.remoteUrl.isNullOrBlank() -> {
            val bytes = openAiClient.downloadImageBytes(payload.remoteUrl)
            fileHelper.saveGeneratedBytes(bytes)
          }
          else -> throw StudioApiException("No image payload received.")
        }
      items.add(
        GeneratedImageItem(
          id = UUID.randomUUID().toString(),
          localFilePath = savedFile.absolutePath,
          prompt = prompt,
          editPrompt = editPrompt,
          styleLabel = style.label,
          customStyleText = customStyleText,
          aspectRatio = aspectRatio.label,
          quality = quality.label,
          modelUsed = modelUsed,
          isEdited = isEdited,
          createdAtMs = now,
        )
      )
    }
    historyDao.insertAll(items.map { it.toEntity() })
    return items
  }

  private fun buildStyledPrompt(
    basePrompt: String,
    style: ImageStyle,
    customStyleText: String,
    preserveDetails: Boolean,
    hasReference: Boolean,
  ): String {
    val parts = mutableListOf(basePrompt)
    val styleInstruction =
      if (style == ImageStyle.CUSTOM) customStyleText.trim() else style.promptInstruction
    if (styleInstruction.isNotBlank()) {
      parts.add("Style direction: $styleInstruction.")
    }
    if (hasReference && preserveDetails) {
      parts.add(
        "Preserve the key subject features, visual composition, and important details from the reference image while applying the requested changes."
      )
    }
    return parts.joinToString(" ")
  }

  private suspend fun evaluateLocalQuotaState(): QuotaStatus {
    val record = preferences.readLocalQuotaRecord()
    val nowEpoch = System.currentTimeMillis()
    val nowElapsed = SystemClock.elapsedRealtime()

    val cooldownExpired =
      when {
        record.usedCount < MAX_IMAGES_PER_WINDOW -> false
        record.cooldownElapsedDeadlineMs != null -> nowElapsed >= record.cooldownElapsedDeadlineMs
        record.cooldownUntilEpochMs != null -> nowEpoch >= record.cooldownUntilEpochMs
        else -> true
      }

    if (cooldownExpired) {
      preferences.saveLocalQuotaRecord(
        usedCount = 0,
        windowStartEpochMs = nowEpoch,
        cooldownUntilEpochMs = null,
        cooldownElapsedDeadlineMs = null,
      )
      return QuotaStatus(
        limit = MAX_IMAGES_PER_WINDOW,
        remaining = MAX_IMAGES_PER_WINDOW,
        used = 0,
        isCooldownActive = false,
        cooldownSeconds = 0,
        cooldownUntilEpochMs = null,
        source = QuotaSource.LOCAL_GUARD,
      )
    }

    val used = record.usedCount.coerceIn(0, MAX_IMAGES_PER_WINDOW)
    val remaining = (MAX_IMAGES_PER_WINDOW - used).coerceAtLeast(0)
    val remainingMs =
      if (used >= MAX_IMAGES_PER_WINDOW) {
        when {
          record.cooldownElapsedDeadlineMs != null ->
            (record.cooldownElapsedDeadlineMs - nowElapsed).coerceAtLeast(0L)
          record.cooldownUntilEpochMs != null ->
            (record.cooldownUntilEpochMs - nowEpoch).coerceAtLeast(0L)
          else -> 0L
        }
      } else {
        0L
      }
    val isCooldown = used >= MAX_IMAGES_PER_WINDOW && remainingMs > 0L
    val computedCooldownUntil =
      if (isCooldown) nowEpoch + remainingMs else null

    return QuotaStatus(
      limit = MAX_IMAGES_PER_WINDOW,
      remaining = remaining,
      used = used,
      isCooldownActive = isCooldown,
      cooldownSeconds = ((remainingMs + 999L) / 1000L).toInt(),
      cooldownUntilEpochMs = computedCooldownUntil,
      source = QuotaSource.LOCAL_GUARD,
    )
  }

  private suspend fun reserveLocalQuota(count: Int): QuotaStatus {
    val current = evaluateLocalQuotaState()
    if (current.isCooldownActive || current.remaining <= 0) {
      throw StudioApiException(
        message = "You have reached your image generation limit of 7 images. Please wait until the 20-minute cooldown ends.",
        isQuotaExceeded = true,
        cooldownSeconds = current.cooldownSeconds,
        cooldownUntilEpochMs = current.cooldownUntilEpochMs,
      )
    }
    if (count < 1 || count > current.remaining) {
      throw StudioApiException(
        message = "Requested $count images, but only ${current.remaining} remaining in your current quota.",
        isQuotaExceeded = false,
      )
    }

    val nowEpoch = System.currentTimeMillis()
    val nowElapsed = SystemClock.elapsedRealtime()
    val existing = preferences.readLocalQuotaRecord()
    val newUsed = (current.used + count).coerceAtMost(MAX_IMAGES_PER_WINDOW)
    val windowStart = if (current.used == 0) nowEpoch else existing.windowStartEpochMs.takeIf { it > 0L } ?: nowEpoch
    val hitLimit = newUsed >= MAX_IMAGES_PER_WINDOW
    val cooldownUntil = if (hitLimit) nowEpoch + COOLDOWN_DURATION_MS else null
    val cooldownElapsedDeadline = if (hitLimit) nowElapsed + COOLDOWN_DURATION_MS else null

    preferences.saveLocalQuotaRecord(
      usedCount = newUsed,
      windowStartEpochMs = windowStart,
      cooldownUntilEpochMs = cooldownUntil,
      cooldownElapsedDeadlineMs = cooldownElapsedDeadline,
    )

    return QuotaStatus(
      limit = MAX_IMAGES_PER_WINDOW,
      remaining = (MAX_IMAGES_PER_WINDOW - newUsed).coerceAtLeast(0),
      used = newUsed,
      isCooldownActive = hitLimit,
      cooldownSeconds = if (hitLimit) (COOLDOWN_DURATION_MS / 1000L).toInt() else 0,
      cooldownUntilEpochMs = cooldownUntil,
      source = QuotaSource.LOCAL_GUARD,
    )
  }

  private suspend fun refundLocalQuota(refundCount: Int): QuotaStatus {
    if (refundCount <= 0) return evaluateLocalQuotaState()
    val record = preferences.readLocalQuotaRecord()
    val updatedUsed = (record.usedCount - refundCount).coerceAtLeast(0)
    preferences.saveLocalQuotaRecord(
      usedCount = updatedUsed,
      windowStartEpochMs = record.windowStartEpochMs,
      cooldownUntilEpochMs = null,
      cooldownElapsedDeadlineMs = null,
    )
    return evaluateLocalQuotaState()
  }
}
