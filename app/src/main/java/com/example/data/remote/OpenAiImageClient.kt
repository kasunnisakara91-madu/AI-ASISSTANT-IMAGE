package com.example.data.remote

import com.example.data.model.AspectRatioOption
import com.example.data.model.ImageQuality
import com.example.data.model.ReferenceImageItem
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class OpenAiImagePayload(
  val base64Json: String?,
  val remoteUrl: String?,
  val revisedPrompt: String?,
)

class StudioApiException(
  message: String,
  val isModelUnavailable: Boolean = false,
  val isQuotaExceeded: Boolean = false,
  val cooldownSeconds: Int = 0,
  val cooldownUntilEpochMs: Long? = null,
) : Exception(message)

class OpenAiImageClient {

  private val client =
    OkHttpClient.Builder()
      .connectTimeout(30, TimeUnit.SECONDS)
      .readTimeout(120, TimeUnit.SECONDS)
      .writeTimeout(60, TimeUnit.SECONDS)
      .build()

  suspend fun generateImages(
    apiKey: String,
    model: String,
    prompt: String,
    count: Int,
    aspectRatio: AspectRatioOption,
    quality: ImageQuality,
  ): List<OpenAiImagePayload> =
    withContext(Dispatchers.IO) {
      if (apiKey.isBlank() || apiKey == "YOUR_OPENAI_API_KEY" || apiKey.equals("NONE", ignoreCase = true)) {
        throw StudioApiException(
          "OpenAI API key is not configured. Add OPENAI_API_KEY in the AI Studio Secrets panel or configure a Backend Server URL in Settings."
        )
      }

      val isDalle3 = model.contains("dall-e-3", ignoreCase = true)
      val isDalle2 = model.contains("dall-e-2", ignoreCase = true)

      val payload =
        JSONObject().apply {
          put("model", model)
          put("prompt", prompt)
          put("n", if (isDalle3) 1 else count)
          put("size", if (isDalle3 || isDalle2) aspectRatio.dalle3Size else aspectRatio.openAiGptSize)
          if (isDalle3) {
            put("quality", if (quality == ImageQuality.HIGH) "hd" else "standard")
            put("response_format", "b64_json")
          } else if (!isDalle2) {
            put("quality", quality.openAiValue)
          } else {
            put("response_format", "b64_json")
          }
        }

      val request =
        Request.Builder()
          .url("https://api.openai.com/v1/images/generations")
          .addHeader("Authorization", "Bearer $apiKey")
          .addHeader("Content-Type", "application/json")
          .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
          .build()

      executeAndParseImages(request, model)
    }

  suspend fun editImages(
    apiKey: String,
    model: String,
    prompt: String,
    referenceImages: List<ReferenceImageItem>,
    count: Int,
    aspectRatio: AspectRatioOption,
    quality: ImageQuality,
  ): List<OpenAiImagePayload> =
    withContext(Dispatchers.IO) {
      if (apiKey.isBlank() || apiKey == "YOUR_OPENAI_API_KEY" || apiKey.equals("NONE", ignoreCase = true)) {
        throw StudioApiException(
          "OpenAI API key is not configured. Add OPENAI_API_KEY in the AI Studio Secrets panel or configure a Backend Server URL in Settings."
        )
      }
      if (referenceImages.isEmpty()) {
        throw StudioApiException("Please select at least one reference image.")
      }

      val isDalle2 = model.contains("dall-e-2", ignoreCase = true)
      val multipart =
        MultipartBody.Builder()
          .setType(MultipartBody.FORM)
          .addFormDataPart("model", model)
          .addFormDataPart("prompt", prompt)
          .addFormDataPart("n", count.toString())
          .addFormDataPart("size", if (isDalle2) "1024x1024" else aspectRatio.openAiGptSize)

      if (!isDalle2) {
        multipart.addFormDataPart("quality", quality.openAiValue)
      } else {
        multipart.addFormDataPart("response_format", "b64_json")
      }

      val fieldName = if (referenceImages.size > 1 && !isDalle2) "image[]" else "image"
      val filesToUpload = if (isDalle2) referenceImages.take(1) else referenceImages

      filesToUpload.forEach { ref ->
        val file = File(ref.localCachePath)
        if (!file.exists()) {
          throw StudioApiException("Reference image file is unavailable. Please re-select it.")
        }
        multipart.addFormDataPart(
          fieldName,
          ref.fileName,
          file.asRequestBody(ref.mimeType.toMediaType()),
        )
      }

      val request =
        Request.Builder()
          .url("https://api.openai.com/v1/images/edits")
          .addHeader("Authorization", "Bearer $apiKey")
          .post(multipart.build())
          .build()

      executeAndParseImages(request, model)
    }

  suspend fun downloadImageBytes(url: String): ByteArray =
    withContext(Dispatchers.IO) {
      val request = Request.Builder().url(url).get().build()
      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          throw StudioApiException("Failed to download generated image (HTTP ${response.code}).")
        }
        response.body?.bytes() ?: throw StudioApiException("Empty image response from OpenAI.")
      }
    }

  private fun executeAndParseImages(request: Request, model: String): List<OpenAiImagePayload> {
    val response =
      try {
        client.newCall(request).execute()
      } catch (e: IOException) {
        throw StudioApiException(
          "Network error reaching OpenAI API: ${e.message ?: "Connection failed"}"
        )
      }

    response.use { res ->
      val bodyStr = res.body?.string().orEmpty()
      if (!res.isSuccessful) {
        val errorObj = runCatching { JSONObject(bodyStr).optJSONObject("error") }.getOrNull()
        val apiMessage = errorObj?.optString("message")?.takeIf { it.isNotBlank() }
          ?: "OpenAI API returned HTTP ${res.code}"
        val apiCode = errorObj?.optString("code").orEmpty()
        val isModelError =
          apiCode.contains("model", ignoreCase = true) ||
            apiMessage.contains("model", ignoreCase = true) &&
              (apiMessage.contains("exist", ignoreCase = true) ||
                apiMessage.contains("not found", ignoreCase = true) ||
                apiMessage.contains("unavailable", ignoreCase = true) ||
                apiMessage.contains("supported", ignoreCase = true) ||
                res.code == 404)

        val friendlyMessage =
          if (isModelError) {
            "Model '$model' is currently unavailable on your OpenAI account ($apiMessage). Open Settings to configure a supported OpenAI model such as gpt-image-1 or dall-e-3."
          } else {
            apiMessage
          }
        throw StudioApiException(message = friendlyMessage, isModelUnavailable = isModelError)
      }

      val json = JSONObject(bodyStr)
      val dataArray: JSONArray =
        json.optJSONArray("data")
          ?: throw StudioApiException("OpenAI response did not contain generated image data.")

      val results = mutableListOf<OpenAiImagePayload>()
      for (i in 0 until dataArray.length()) {
        val item = dataArray.getJSONObject(i)
        val b64 = item.optString("b64_json").takeIf { it.isNotBlank() }
        val url = item.optString("url").takeIf { it.isNotBlank() }
        val revised = item.optString("revised_prompt").takeIf { it.isNotBlank() }
        if (b64 != null || url != null) {
          results.add(OpenAiImagePayload(base64Json = b64, remoteUrl = url, revisedPrompt = revised))
        }
      }
      if (results.isEmpty()) {
        throw StudioApiException("OpenAI returned 0 images.")
      }
      return results
    }
  }
}
