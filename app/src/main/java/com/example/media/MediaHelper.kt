package com.example.media

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class TempPickedFile(
  val file: File,
  val displayName: String,
  val mimeType: String,
)

data class RecordedVoiceResult(
  val file: File,
  val durationSec: Int,
)

class MediaHelper(private val context: Context) {

  private val scope = CoroutineScope(Dispatchers.Main)

  private var recorder: MediaRecorder? = null
  private var recordingFile: File? = null
  private var recordingStartMs: Long = 0L
  private var recordingTimerJob: Job? = null

  private val _isRecordingVoice = MutableStateFlow(false)
  val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

  private val _recordingSeconds = MutableStateFlow(0)
  val recordingSeconds: StateFlow<Int> = _recordingSeconds.asStateFlow()

  private var mediaPlayer: MediaPlayer? = null
  private var playbackTimerJob: Job? = null

  private val _playingMessageId = MutableStateFlow<String?>(null)
  val playingMessageId: StateFlow<String?> = _playingMessageId.asStateFlow()

  private val _playbackProgressMs = MutableStateFlow(0)
  val playbackProgressMs: StateFlow<Int> = _playbackProgressMs.asStateFlow()

  private val _playbackDurationMs = MutableStateFlow(0)
  val playbackDurationMs: StateFlow<Int> = _playbackDurationMs.asStateFlow()

  fun startVoiceRecording(): Boolean {
    stopVoiceRecordingInternal(deleteFile = true)
    return try {
      val outDir = File(context.cacheDir, "voice_notes").apply { mkdirs() }
      val file = File(outDir, "voice_${System.currentTimeMillis()}.m4a")
      val mr =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          MediaRecorder(context)
        } else {
          @Suppress("DEPRECATION")
          MediaRecorder()
        }
      mr.apply {
        setAudioSource(MediaRecorder.AudioSource.MIC)
        setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        setAudioEncodingBitRate(96000)
        setAudioSamplingRate(44100)
        setOutputFile(file.absolutePath)
        prepare()
        start()
      }
      recorder = mr
      recordingFile = file
      recordingStartMs = System.currentTimeMillis()
      _recordingSeconds.value = 0
      _isRecordingVoice.value = true
      recordingTimerJob?.cancel()
      recordingTimerJob =
        scope.launch {
          while (isActive && _isRecordingVoice.value) {
            delay(500L)
            _recordingSeconds.value = ((System.currentTimeMillis() - recordingStartMs) / 1000L).toInt()
          }
        }
      true
    } catch (_: Exception) {
      stopVoiceRecordingInternal(deleteFile = true)
      false
    }
  }

  fun stopAndGetVoiceRecording(): RecordedVoiceResult? {
    val file = recordingFile
    val duration = ((System.currentTimeMillis() - recordingStartMs) / 1000L).toInt().coerceAtLeast(1)
    stopVoiceRecordingInternal(deleteFile = false)
    if (file == null || !file.exists() || file.length() == 0L) {
      file?.delete()
      return null
    }
    return RecordedVoiceResult(file = file, durationSec = duration)
  }

  fun cancelVoiceRecording() {
    stopVoiceRecordingInternal(deleteFile = true)
  }

  private fun stopVoiceRecordingInternal(deleteFile: Boolean) {
    recordingTimerJob?.cancel()
    recordingTimerJob = null
    _isRecordingVoice.value = false
    _recordingSeconds.value = 0
    try {
      recorder?.stop()
    } catch (_: Exception) {
    }
    try {
      recorder?.release()
    } catch (_: Exception) {
    }
    recorder = null
    if (deleteFile) {
      recordingFile?.delete()
    }
    recordingFile = null
  }

  fun togglePlayVoice(messageId: String, fullAudioUrl: String) {
    if (_playingMessageId.value == messageId) {
      stopVoicePlayback()
      return
    }
    stopVoicePlayback()
    if (fullAudioUrl.isBlank()) return

    try {
      val mp = MediaPlayer()
      mp.setDataSource(fullAudioUrl)
      mp.setOnPreparedListener { player ->
        _playingMessageId.value = messageId
        _playbackDurationMs.value = player.duration.coerceAtLeast(1000)
        _playbackProgressMs.value = 0
        player.start()
        playbackTimerJob?.cancel()
        playbackTimerJob =
          scope.launch {
            while (isActive && mediaPlayer != null && _playingMessageId.value == messageId) {
              try {
                _playbackProgressMs.value = mediaPlayer?.currentPosition ?: 0
              } catch (_: Exception) {
              }
              delay(200L)
            }
          }
      }
      mp.setOnCompletionListener { stopVoicePlayback() }
      mp.setOnErrorListener { _, _, _ ->
        stopVoicePlayback()
        true
      }
      mediaPlayer = mp
      mp.prepareAsync()
    } catch (_: Exception) {
      stopVoicePlayback()
    }
  }

  fun stopVoicePlayback() {
    playbackTimerJob?.cancel()
    playbackTimerJob = null
    _playingMessageId.value = null
    _playbackProgressMs.value = 0
    _playbackDurationMs.value = 0
    try {
      mediaPlayer?.stop()
    } catch (_: Exception) {
    }
    try {
      mediaPlayer?.release()
    } catch (_: Exception) {
    }
    mediaPlayer = null
  }

  fun copyUriToTempFile(uri: Uri, fallbackPrefix: String = "media"): TempPickedFile? {
    return try {
      val cr = context.contentResolver
      val mimeType = cr.getType(uri) ?: "application/octet-stream"
      var displayName = ""
      cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) displayName = cursor.getString(idx).orEmpty()
        }
      }
      if (displayName.isBlank()) {
        val ext =
          when {
            mimeType.contains("png") -> "png"
            mimeType.contains("jpeg") || mimeType.contains("jpg") -> "jpg"
            mimeType.contains("webp") -> "webp"
            mimeType.contains("mp4") -> "mp4"
            mimeType.contains("pdf") -> "pdf"
            mimeType.contains("audio") -> "m4a"
            else -> "bin"
          }
        displayName = "${fallbackPrefix}_${System.currentTimeMillis()}.$ext"
      }

      val uploadDir = File(context.cacheDir, "uploads").apply { mkdirs() }
      val destFile = File(uploadDir, "${System.currentTimeMillis()}_${displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}")
      cr.openInputStream(uri)?.use { input ->
        FileOutputStream(destFile).use { output -> input.copyTo(output) }
      } ?: return null

      TempPickedFile(file = destFile, displayName = displayName, mimeType = mimeType)
    } catch (_: Exception) {
      null
    }
  }

  fun createCameraImageUri(): Uri {
    val camDir = File(context.cacheDir, "camera").apply { mkdirs() }
    val photoFile = File(camDir, "photo_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
  }

  fun openExternalUrl(url: String, mimeType: String = "") {
    if (url.isBlank()) return
    try {
      val parsed = Uri.parse(url)
      val viewUri =
        if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
          FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            File(parsed.path!!),
          )
        } else {
          parsed
        }

      val intent =
        Intent(Intent.ACTION_VIEW).apply {
          if (mimeType.isNotBlank()) {
            setDataAndType(viewUri, mimeType)
          } else {
            data = viewUri
          }
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      context.startActivity(intent)
    } catch (_: Exception) {
      try {
        val fallback =
          Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
          }
        context.startActivity(fallback)
      } catch (_: Exception) {
      }
    }
  }

  fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${kb.toInt().coerceAtLeast(1)} KB"
    val mb = kb / 1024.0
    return String.format(java.util.Locale.US, "%.1f MB", mb)
  }

  fun release() {
    stopVoiceRecordingInternal(deleteFile = true)
    stopVoicePlayback()
  }
}
