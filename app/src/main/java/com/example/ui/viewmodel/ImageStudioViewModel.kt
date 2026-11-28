package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.ImageFileHelper
import com.example.data.model.AspectRatioOption
import com.example.data.model.BackendHealthResult
import com.example.data.model.GeneratedImageItem
import com.example.data.model.ImageQuality
import com.example.data.model.ImageStyle
import com.example.data.model.QuotaStatus
import com.example.data.model.ReferenceImageItem
import com.example.data.remote.StudioApiException
import com.example.data.repository.ImageStudioRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class StudioDestination(val route: String, val label: String) {
  HOME("home", "Home"),
  GENERATOR("generator", "Generate"),
  EDITOR("editor", "Editor"),
  RESULTS("results", "Results"),
  HISTORY("history", "History"),
  SETTINGS("settings", "Settings"),
}

sealed interface StudioEffect {
  data class NavigateTo(val destination: StudioDestination) : StudioEffect
  data class ShowToast(val message: String) : StudioEffect
  data class LaunchShare(val intent: Intent) : StudioEffect
}

data class StudioUiState(
  val prompt: String = "",
  val selectedStyle: ImageStyle = ImageStyle.CINEMATIC,
  val customStyleText: String = "",
  val aspectRatio: AspectRatioOption = AspectRatioOption.SQUARE,
  val quality: ImageQuality = ImageQuality.HIGH,
  val imageCount: Int = 1,
  val preserveDetails: Boolean = true,
  val referenceImages: List<ReferenceImageItem> = emptyList(),
  val isUploadingImage: Boolean = false,
  val uploadError: String? = null,

  val editorSourceImage: ReferenceImageItem? = null,
  val editorOriginalPrompt: String = "",
  val editInstruction: String = "",
  val editChain: List<GeneratedImageItem> = emptyList(),

  val activeResults: List<GeneratedImageItem> = emptyList(),
  val selectedResultIndex: Int = 0,
  val historyItems: List<GeneratedImageItem> = emptyList(),

  val quotaStatus: QuotaStatus = QuotaStatus(),
  val remainingCooldownSeconds: Int = 0,
  val isGenerating: Boolean = false,
  val isEditing: Boolean = false,
  val errorMessage: String? = null,
  val isModelError: Boolean = false,

  val backendBaseUrl: String = "",
  val imageModel: String = "gpt-image-2.6-flare",
  val editModel: String = "gpt-image-2.6-sunburst",
  val hasPrototypeApiKey: Boolean = false,
  val healthResult: BackendHealthResult? = null,
  val isCheckingHealth: Boolean = false,
) {
  val isLockedByQuota: Boolean
    get() = quotaStatus.isCooldownActive || quotaStatus.remaining <= 0

  val maxAllowedCount: Int
    get() = quotaStatus.remaining.coerceIn(0, 4)
}

class ImageStudioViewModel(application: Application) : AndroidViewModel(application) {

  private val repository: ImageStudioRepository

  private val _uiState = MutableStateFlow(StudioUiState())
  val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<StudioEffect>()
  val effects: SharedFlow<StudioEffect> = _effects.asSharedFlow()

  private var cooldownTickerJob: Job? = null

  init {
    val prefs = AppPreferences(application)
    val db = AppDatabase.getInstance(application)
    val fileHelper = ImageFileHelper(application)
    repository = ImageStudioRepository(prefs, db.imageHistoryDao(), fileHelper)

    _uiState.update { it.copy(hasPrototypeApiKey = repository.hasPrototypeApiKey()) }

    viewModelScope.launch {
      repository.settingsFlow.collect { settings ->
        _uiState.update { state ->
          state.copy(
            backendBaseUrl = settings.backendBaseUrl,
            imageModel = settings.imageModel,
            editModel = settings.editModel,
          )
        }
      }
    }

    viewModelScope.launch {
      repository.historyFlow.collect { history ->
        _uiState.update { it.copy(historyItems = history) }
      }
    }

    refreshQuota()
  }

  fun createCameraUri(): Uri = repository.createCameraUri()

  fun refreshQuota() {
    viewModelScope.launch {
      val quota = repository.refreshQuotaStatus()
      applyQuotaUpdate(quota)
    }
  }

  private fun applyQuotaUpdate(quota: QuotaStatus) {
    val computedSeconds =
      if (quota.isCooldownActive) {
        val until = quota.cooldownUntilEpochMs
        if (until != null) {
          ((until - System.currentTimeMillis() + 999L) / 1000L).toInt().coerceAtLeast(0)
        } else {
          quota.cooldownSeconds.coerceAtLeast(0)
        }
      } else {
        0
      }

    _uiState.update { state ->
      val cappedCount =
        if (quota.remaining > 0) state.imageCount.coerceIn(1, quota.remaining.coerceAtMost(4)) else 1
      state.copy(
        quotaStatus = quota,
        remainingCooldownSeconds = computedSeconds,
        imageCount = cappedCount,
      )
    }

    if (quota.isCooldownActive && computedSeconds > 0) {
      startCooldownTicker(quota.cooldownUntilEpochMs, computedSeconds)
    } else {
      cooldownTickerJob?.cancel()
      cooldownTickerJob = null
    }
  }

  private fun startCooldownTicker(cooldownUntilEpochMs: Long?, initialSeconds: Int) {
    cooldownTickerJob?.cancel()
    cooldownTickerJob =
      viewModelScope.launch {
        var remaining = initialSeconds
        while (remaining > 0) {
          delay(1000L)
          remaining =
            if (cooldownUntilEpochMs != null) {
              ((cooldownUntilEpochMs - System.currentTimeMillis() + 999L) / 1000L)
                .toInt()
                .coerceAtLeast(0)
            } else {
              (remaining - 1).coerceAtLeast(0)
            }
          _uiState.update { it.copy(remainingCooldownSeconds = remaining) }
        }
        refreshQuota()
      }
  }

  fun updatePrompt(value: String) {
    _uiState.update { it.copy(prompt = value, errorMessage = null, isModelError = false) }
  }

  fun clearPrompt() {
    _uiState.update { it.copy(prompt = "", errorMessage = null) }
  }

  fun selectStyle(style: ImageStyle) {
    _uiState.update { it.copy(selectedStyle = style) }
  }

  fun updateCustomStyleText(value: String) {
    _uiState.update { it.copy(customStyleText = value) }
  }

  fun selectAspectRatio(ratio: AspectRatioOption) {
    _uiState.update { it.copy(aspectRatio = ratio) }
  }

  fun selectQuality(quality: ImageQuality) {
    _uiState.update { it.copy(quality = quality) }
  }

  fun selectImageCount(count: Int) {
    val maxAllowed = _uiState.value.quotaStatus.remaining.coerceIn(1, 4)
    _uiState.update { it.copy(imageCount = count.coerceIn(1, maxAllowed)) }
  }

  fun setPreserveDetails(preserve: Boolean) {
    _uiState.update { it.copy(preserveDetails = preserve) }
  }

  fun dismissError() {
    _uiState.update { it.copy(errorMessage = null, uploadError = null, isModelError = false) }
  }

  fun addReferenceImageFromUri(uri: Uri, replaceAll: Boolean = false) {
    viewModelScope.launch {
      _uiState.update { it.copy(isUploadingImage = true, uploadError = null) }
      val res = repository.processPickedImage(uri)
      res.fold(
        onSuccess = { ref ->
          _uiState.update { state ->
            val updatedList =
              if (replaceAll) listOf(ref) else (state.referenceImages + ref).take(4)
            state.copy(
              referenceImages = updatedList,
              isUploadingImage = false,
              uploadError = null,
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              isUploadingImage = false,
              uploadError = err.message ?: "Failed to load selected image.",
            )
          }
        },
      )
    }
  }

  fun removeReferenceImage(id: String) {
    _uiState.update { state ->
      state.copy(referenceImages = state.referenceImages.filterNot { it.id == id })
    }
  }

  fun clearReferenceImages() {
    _uiState.update { it.copy(referenceImages = emptyList(), uploadError = null) }
  }

  fun loadEditorImageFromUri(uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(isUploadingImage = true, uploadError = null) }
      val res = repository.processPickedImage(uri)
      res.fold(
        onSuccess = { ref ->
          _uiState.update {
            it.copy(
              editorSourceImage = ref,
              editorOriginalPrompt = "",
              editChain = emptyList(),
              isUploadingImage = false,
              uploadError = null,
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              isUploadingImage = false,
              uploadError = err.message ?: "Failed to load image for editing.",
            )
          }
        },
      )
    }
  }

  fun openInEditor(item: GeneratedImageItem) {
    viewModelScope.launch {
      val res = repository.createReferenceFromGenerated(item)
      res.fold(
        onSuccess = { ref ->
          _uiState.update { state ->
            state.copy(
              editorSourceImage = ref,
              editorOriginalPrompt = item.prompt,
              editInstruction = "",
              editChain = listOf(item),
              errorMessage = null,
            )
          }
          _effects.emit(StudioEffect.NavigateTo(StudioDestination.EDITOR))
        },
        onFailure = { err ->
          _effects.emit(StudioEffect.ShowToast(err.message ?: "Unable to open image in editor."))
        },
      )
    }
  }

  fun openHistoryItemInResults(item: GeneratedImageItem) {
    _uiState.update {
      it.copy(activeResults = listOf(item), selectedResultIndex = 0, errorMessage = null)
    }
    viewModelScope.launch { _effects.emit(StudioEffect.NavigateTo(StudioDestination.RESULTS)) }
  }

  fun selectResultIndex(index: Int) {
    _uiState.update { state ->
      if (index in state.activeResults.indices) state.copy(selectedResultIndex = index) else state
    }
  }

  fun updateEditInstruction(value: String) {
    _uiState.update { it.copy(editInstruction = value, errorMessage = null, isModelError = false) }
  }

  fun generateImages(navigateToResultsOnSuccess: Boolean = true) {
    val current = _uiState.value
    if (current.isGenerating || current.isEditing) return
    if (current.isLockedByQuota) {
      _uiState.update {
        it.copy(
          errorMessage =
            "Image generation limit reached (7/7). Please wait for the 20-minute cooldown to finish."
        )
      }
      return
    }
    if (current.prompt.isBlank()) {
      _uiState.update { it.copy(errorMessage = "Please enter an image prompt first.") }
      return
    }
    if (current.imageCount > current.quotaStatus.remaining) {
      _uiState.update {
        it.copy(
          errorMessage =
            "You only have ${current.quotaStatus.remaining} image(s) remaining in your quota."
        )
      }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isGenerating = true, errorMessage = null, isModelError = false) }
      val result =
        repository.generateOrImageToImage(
          rawPrompt = current.prompt,
          style = current.selectedStyle,
          customStyleText = current.customStyleText,
          aspectRatio = current.aspectRatio,
          quality = current.quality,
          requestedCount = current.imageCount,
          referenceImages = current.referenceImages,
          preserveDetails = current.preserveDetails,
        )

      result.fold(
        onSuccess = { (generatedItems, updatedQuota) ->
          _uiState.update {
            it.copy(
              isGenerating = false,
              activeResults = generatedItems,
              selectedResultIndex = 0,
              errorMessage = null,
            )
          }
          applyQuotaUpdate(updatedQuota)
          if (navigateToResultsOnSuccess) {
            _effects.emit(StudioEffect.NavigateTo(StudioDestination.RESULTS))
          }
        },
        onFailure = { err ->
          handleGenerationError(err)
          refreshQuota()
        },
      )
    }
  }

  fun applyImageEdit() {
    val current = _uiState.value
    if (current.isGenerating || current.isEditing) return
    if (current.isLockedByQuota) {
      _uiState.update {
        it.copy(
          errorMessage =
            "Image limit reached (7/7). Please wait for the 20-minute cooldown to finish."
        )
      }
      return
    }
    val source = current.editorSourceImage
    if (source == null) {
      _uiState.update { it.copy(errorMessage = "Select or upload an image to edit first.") }
      return
    }
    if (current.editInstruction.isBlank()) {
      _uiState.update { it.copy(errorMessage = "Describe the edit you want to apply.") }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isEditing = true, errorMessage = null, isModelError = false) }
      val result =
        repository.editExistingImage(
          originalPrompt = current.editorOriginalPrompt,
          editInstruction = current.editInstruction,
          style = current.selectedStyle,
          customStyleText = current.customStyleText,
          aspectRatio = current.aspectRatio,
          quality = current.quality,
          preserveDetails = current.preserveDetails,
          sourceImage = source,
        )

      result.fold(
        onSuccess = { (editedItems, updatedQuota) ->
          val latest = editedItems.firstOrNull()
          val nextRef =
            if (latest != null) {
              repository.createReferenceFromGenerated(latest).getOrNull() ?: source
            } else {
              source
            }
          _uiState.update { state ->
            state.copy(
              isEditing = false,
              activeResults = editedItems,
              selectedResultIndex = 0,
              editorSourceImage = nextRef,
              editChain = if (latest != null) state.editChain + latest else state.editChain,
              editInstruction = "",
              errorMessage = null,
            )
          }
          applyQuotaUpdate(updatedQuota)
          _effects.emit(StudioEffect.NavigateTo(StudioDestination.RESULTS))
        },
        onFailure = { err ->
          handleGenerationError(err)
          refreshQuota()
        },
      )
    }
  }

  fun regenerateItem(item: GeneratedImageItem) {
    val current = _uiState.value
    if (current.isGenerating || current.isEditing) return
    if (current.isLockedByQuota) {
      _uiState.update {
        it.copy(
          errorMessage =
            "Image limit reached (7/7). Wait for the 20-minute cooldown before regenerating."
        )
      }
      return
    }

    val matchedStyle =
      ImageStyle.entries.firstOrNull { it.label == item.styleLabel } ?: ImageStyle.CINEMATIC
    val matchedRatio =
      AspectRatioOption.entries.firstOrNull { it.label == item.aspectRatio }
        ?: AspectRatioOption.SQUARE
    val matchedQuality =
      ImageQuality.entries.firstOrNull { it.label == item.quality } ?: ImageQuality.HIGH

    _uiState.update {
      it.copy(
        prompt = item.prompt,
        selectedStyle = matchedStyle,
        customStyleText = item.customStyleText,
        aspectRatio = matchedRatio,
        quality = matchedQuality,
        imageCount = 1,
      )
    }
    generateImages(navigateToResultsOnSuccess = true)
  }

  fun downloadImage(item: GeneratedImageItem) {
    viewModelScope.launch {
      val res = repository.downloadImageToGallery(item.localFilePath)
      res.fold(
        onSuccess = { msg -> _effects.emit(StudioEffect.ShowToast(msg)) },
        onFailure = { err ->
          _effects.emit(StudioEffect.ShowToast(err.message ?: "Failed to save image to gallery."))
        },
      )
    }
  }

  fun shareImage(item: GeneratedImageItem) {
    viewModelScope.launch {
      val res = repository.buildShareIntent(item.localFilePath, item.editPrompt ?: item.prompt)
      res.fold(
        onSuccess = { intent -> _effects.emit(StudioEffect.LaunchShare(intent)) },
        onFailure = { err ->
          _effects.emit(StudioEffect.ShowToast(err.message ?: "Failed to prepare share sheet."))
        },
      )
    }
  }

  fun deleteHistoryItem(item: GeneratedImageItem) {
    viewModelScope.launch {
      repository.deleteHistoryItem(item)
      _effects.emit(StudioEffect.ShowToast("Removed from history"))
    }
  }

  fun clearAllHistory() {
    viewModelScope.launch {
      repository.clearAllHistory()
      _uiState.update { it.copy(activeResults = emptyList(), editChain = emptyList()) }
      _effects.emit(StudioEffect.ShowToast("Local history cleared"))
    }
  }

  fun saveBackendUrl(url: String) {
    viewModelScope.launch {
      repository.updateBackendUrl(url)
      _uiState.update { it.copy(healthResult = null) }
      refreshQuota()
      _effects.emit(StudioEffect.ShowToast("Backend URL updated"))
    }
  }

  fun testBackendHealth(url: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isCheckingHealth = true) }
      val result = repository.checkBackendHealth(url)
      _uiState.update { it.copy(isCheckingHealth = false, healthResult = result) }
    }
  }

  fun updateImageModel(model: String) {
    viewModelScope.launch {
      repository.updateImageModel(model)
      _uiState.update { it.copy(errorMessage = null, isModelError = false) }
      _effects.emit(StudioEffect.ShowToast("Image generation model updated"))
    }
  }

  fun updateEditModel(model: String) {
    viewModelScope.launch {
      repository.updateEditModel(model)
      _uiState.update { it.copy(errorMessage = null, isModelError = false) }
      _effects.emit(StudioEffect.ShowToast("Image editing model updated"))
    }
  }

  private fun handleGenerationError(err: Throwable) {
    val apiErr = err as? StudioApiException
    _uiState.update { state ->
      state.copy(
        isGenerating = false,
        isEditing = false,
        errorMessage = err.message ?: "Image request failed. No quota was consumed.",
        isModelError = apiErr?.isModelUnavailable == true,
      )
    }
  }
}
