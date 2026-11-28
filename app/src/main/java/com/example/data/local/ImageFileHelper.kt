package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.model.ReferenceImageItem
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ImageFileHelper(private val context: Context) {

  companion object {
    const val MAX_UPLOAD_BYTES = 20L * 1024L * 1024L // 20 MB
    private val ALLOWED_MIME_TYPES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")
  }

  private val generatedDir: File
    get() = File(context.filesDir, "generated_images").apply { mkdirs() }

  private val refCacheDir: File
    get() = File(context.cacheDir, "ref_uploads").apply { mkdirs() }

  private val cameraDir: File
    get() = File(context.cacheDir, "camera_images").apply { mkdirs() }

  private val shareDir: File
    get() = File(context.cacheDir, "shared_images").apply { mkdirs() }

  fun createCameraCaptureUri(): Uri {
    val file = File(cameraDir, "capture_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
  }

  suspend fun processSelectedUri(uri: Uri): Result<ReferenceImageItem> =
    withContext(Dispatchers.IO) {
      runCatching {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri)?.lowercase() ?: guessMimeFromName(uri.toString())
        val fileName = queryFileName(uri) ?: "reference_${System.currentTimeMillis()}.png"
        val resolvedMime =
          when {
            rawMime in ALLOWED_MIME_TYPES -> if (rawMime == "image/jpg") "image/jpeg" else rawMime
            fileName.endsWith(".png", ignoreCase = true) -> "image/png"
            fileName.endsWith(".webp", ignoreCase = true) -> "image/webp"
            fileName.endsWith(".jpg", ignoreCase = true) ||
              fileName.endsWith(".jpeg", ignoreCase = true) -> "image/jpeg"
            else -> throw IllegalArgumentException("Unsupported image format. Use JPG, PNG, or WEBP.")
          }

        val rawBytes =
          resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Unable to read selected image file.")

        if (rawBytes.isEmpty()) {
          throw IllegalArgumentException("The selected image file is empty.")
        }
        if (rawBytes.size.toLong() > MAX_UPLOAD_BYTES) {
          throw IllegalArgumentException("Image exceeds 20 MB upload limit.")
        }

        val normalizedBytes = normalizeOrientationAndCompress(rawBytes, resolvedMime)
        val ext =
          when (resolvedMime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
          }
        val outFile = File(refCacheDir, "ref_${UUID.randomUUID()}.$ext")
        FileOutputStream(outFile).use { it.write(normalizedBytes) }

        ReferenceImageItem(
          id = UUID.randomUUID().toString(),
          uriString = uri.toString(),
          localCachePath = outFile.absolutePath,
          fileName = fileName,
          mimeType = if (ext == "png") "image/png" else resolvedMime,
          sizeBytes = outFile.length(),
        )
      }
    }

  suspend fun createReferenceFromLocalFile(filePath: String, label: String): Result<ReferenceImageItem> =
    withContext(Dispatchers.IO) {
      runCatching {
        val source = File(filePath)
        if (!source.exists()) {
          throw IllegalStateException("Image file no longer exists on device.")
        }
        val copyFile = File(refCacheDir, "ref_edit_${UUID.randomUUID()}.png")
        source.copyTo(copyFile, overwrite = true)
        ReferenceImageItem(
          id = UUID.randomUUID().toString(),
          uriString = Uri.fromFile(copyFile).toString(),
          localCachePath = copyFile.absolutePath,
          fileName = label.ifBlank { copyFile.name },
          mimeType = "image/png",
          sizeBytes = copyFile.length(),
        )
      }
    }

  suspend fun saveGeneratedBase64(base64Payload: String): File =
    withContext(Dispatchers.IO) {
      val cleanBase64 = base64Payload.substringAfter("base64,", base64Payload)
      val bytes = Base64.decode(cleanBase64, Base64.DEFAULT)
      val outFile = File(generatedDir, "ai_gen_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.png")
      FileOutputStream(outFile).use { it.write(bytes) }
      outFile
    }

  suspend fun saveGeneratedBytes(bytes: ByteArray): File =
    withContext(Dispatchers.IO) {
      val outFile = File(generatedDir, "ai_gen_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.png")
      FileOutputStream(outFile).use { it.write(bytes) }
      outFile
    }

  suspend fun downloadToDeviceGallery(localPath: String, displayNamePrefix: String = "AI_Assistant"): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val sourceFile = File(localPath)
        if (!sourceFile.exists()) {
          throw IllegalStateException("Generated image file not found.")
        }
        val filename = "${displayNamePrefix}_${System.currentTimeMillis()}.png"
        val resolver = context.contentResolver

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val values =
            ContentValues().apply {
              put(MediaStore.Images.Media.DISPLAY_NAME, filename)
              put(MediaStore.Images.Media.MIME_TYPE, "image/png")
              put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/AI Assistant",
              )
              put(MediaStore.Images.Media.IS_PENDING, 1)
            }
          val itemUri =
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
              ?: throw IllegalStateException("Could not create MediaStore entry.")
          resolver.openOutputStream(itemUri)?.use { out ->
            sourceFile.inputStream().use { input -> input.copyTo(out) }
          } ?: throw IllegalStateException("Could not write to gallery output stream.")
          values.clear()
          values.put(MediaStore.Images.Media.IS_PENDING, 0)
          resolver.update(itemUri, values, null, null)
          "Saved to Pictures/AI Assistant/$filename"
        } else {
          val appPicturesDir =
            context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: generatedDir
          val dest = File(appPicturesDir, filename)
          sourceFile.copyTo(dest, overwrite = true)
          "Saved to ${dest.absolutePath}"
        }
      }
    }

  suspend fun buildShareIntent(localPath: String, prompt: String): Result<Intent> =
    withContext(Dispatchers.IO) {
      runCatching {
        val source = File(localPath)
        if (!source.exists()) throw IllegalStateException("Image file not found.")
        val shareCopy = File(shareDir, "share_${System.currentTimeMillis()}.png")
        source.copyTo(shareCopy, overwrite = true)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareCopy)
        Intent(Intent.ACTION_SEND).apply {
          type = "image/png"
          putExtra(Intent.EXTRA_STREAM, uri)
          putExtra(Intent.EXTRA_TEXT, "Created with AI Assistant – Image Generator\nPrompt: $prompt")
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      }
    }

  fun deleteLocalFile(path: String) {
    runCatching {
      val f = File(path)
      if (f.exists()) f.delete()
    }
  }

  fun clearAllGeneratedFiles() {
    runCatching {
      generatedDir.listFiles()?.forEach { it.delete() }
    }
  }

  private fun normalizeOrientationAndCompress(bytes: ByteArray, mimeType: String): ByteArray {
    val exifOrientation =
      runCatching {
          bytes.inputStream().use { stream ->
            ExifInterface(stream).getAttributeInt(
              ExifInterface.TAG_ORIENTATION,
              ExifInterface.ORIENTATION_NORMAL,
            )
          }
        }
        .getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes
    val matrix = Matrix()
    when (exifOrientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
      else -> {
        if (bytes.size <= 4 * 1024 * 1024) {
          bitmap.recycle()
          return bytes
        }
      }
    }

    val maxDim = 2048
    val scale =
      if (bitmap.width > maxDim || bitmap.height > maxDim) {
        minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
      } else {
        1f
      }
    if (scale < 1f) {
      matrix.postScale(scale, scale)
    }

    val transformed =
      Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (transformed != bitmap) {
      bitmap.recycle()
    }

    val format =
      when (mimeType) {
        "image/png" -> Bitmap.CompressFormat.PNG
        else -> Bitmap.CompressFormat.JPEG
      }
    val out = ByteArrayOutputStream()
    transformed.compress(format, 92, out)
    transformed.recycle()
    return out.toByteArray()
  }

  private fun queryFileName(uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
          ?.use { cursor ->
            if (cursor.moveToFirst()) {
              val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
              if (idx >= 0) cursor.getString(idx) else null
            } else {
              null
            }
          }
      }
      .getOrNull()
  }

  private fun guessMimeFromName(path: String): String {
    val lower = path.lowercase()
    return when {
      lower.endsWith(".png") -> "image/png"
      lower.endsWith(".webp") -> "image/webp"
      else -> "image/jpeg"
    }
  }
}
