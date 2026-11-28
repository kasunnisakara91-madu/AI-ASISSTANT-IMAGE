package com.example.data.remote

import com.example.data.model.AspectRatioOption
import com.example.data.model.BackendHealthResult
import com.example.data.model.ImageQuality
import com.example.data.model.QuotaSource
import com.example.data.model.QuotaStatus
import com.example.data.model.ReferenceImageItem
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class BackendGenerationResponse(
  val images: List<OpenAiImagePayload>,
  val quota: QuotaStatus,
  val modelUsed: String,
  val updatedSessionToken: String?,
)

data class BackendLimitResponse(
  val quota: QuotaStatus,
  val updatedSessionToken: String?,
)

class BackendApiClient {

  private val client =
    OkHttpClient.Builder()
      .connectTimeout(25, TimeUnit.SECONDS)
      .readTimeout(120, TimeUnit.SECONDS)
      .writeTimeout(60, TimeUnit.SECONDS)
      .build()

  suspend fun checkHealth(baseUrl: String): BackendHealthResult =
    withContext(Dispatchers.IO) {
      val cleanUrl = baseUrl.trim().trimEnd('/')
      if (!isValidBackendUrl(cleanUrl)) {
        return@withContext BackendHealthResult(
          isConnected = false,
          message = "Enter a valid HTTPS backend URL (or http://localhost / 10.0.2.2 for local dev).",
        )
      }
      val request = Request.Builder().url("$cleanUrl/api/health").get().build()
      try {
        client.newCall(request).execute().use { res ->
          val body = res.body?.string().orEmpty()
          if (!res.isSuccessful) {
            return@withContext BackendHealthResult(
              isConnected = false,
              message = "Backend responded with HTTP ${res.code}",
            )
          }
          val json = JSONObject(body)
          val ok = json.optBoolean("ok", true)
          val model = json.optString("model").takeIf { it.isNotBlank() }
          BackendHealthResult(
            isConnected = ok,
            message = if (ok) "Connected to backend server" else "Backend reported unhealthy state",
            serverModel = model,
          )
        }
      } catch (e: Exception) {
        BackendHealthResult(
          isConnected = false,
          message = "Connection failed: ${e.message ?: "Unreachable"}",
        )
      }
    }

  suspend fun fetchLimit(
    baseUrl: String,
    installId: String,
    sessionToken: String,
  ): BackendLimitResponse =
    withContext(Dispatchers.IO) {
      val cleanUrl = validateAndNormalizeUrl(baseUrl)
      val reqBuilder =
        Request.Builder()
          .url("$cleanUrl/api/image/limit")
          .addHeader("X-Install-Id", installId)
          .get()
      if (sessionToken.isNotBlank()) {
        reqBuilder.addHeader("Authorization", "Bearer $sessionToken")
      }

      val res =
        try {
          client.newCall(reqBuilder.build()).execute()
        } catch (e: IOException) {
          throw StudioApiException("Cannot reach backend server: ${e.message}")
        }

      res.use { response ->
        val body = response.body?.string().orEmpty()
        val newToken = response.header("X-Session-Token")?.takeIf { it.isNotBlank() }
        if (!response.isSuccessful) {
          throw parseBackendError(response.code, body)
        }
        val json = JSONObject(body)
        val tokenFromBody = json.optString("sessionToken").takeIf { it.isNotBlank() }
        BackendLimitResponse(
          quota = parseQuotaJson(json),
          updatedSessionToken = tokenFromBody ?: newToken,
        )
      }
    }

  suspend fun generateImages(
    baseUrl: String,
    installId: String,
    sessionToken: String,
    prompt: String,
    style: String,
    aspectRatio: AspectRatioOption,
    quality: ImageQuality,
    count: Int,
    model: String,
  ): BackendGenerationResponse =
    withContext(Dispatchers.IO) {
      val cleanUrl = validateAndNormalizeUrl(baseUrl)
      val jsonBody =
        JSONObject().apply {
          put("prompt", prompt)
          put("style", style)
          put("aspectRatio", aspectRatio.label)
          put("quality", quality.openAiValue)
          put("count", count)
          put("model", model)
        }

      val reqBuilder =
        Request.Builder()
          .url("$cleanUrl/api/image/generate")
          .addHeader("X-Install-Id", installId)
          .addHeader("Content-Type", "application/json")
          .post(jsonBody.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
      if (sessionToken.isNotBlank()) {
        reqBuilder.addHeader("Authorization", "Bearer $sessionToken")
      }

      executeGenerationCall(reqBuilder.build(), model)
    }

  suspend fun editImages(
    baseUrl: String,
    installId: String,
    sessionToken: String,
    prompt: String,
    style: String,
    aspectRatio: AspectRatioOption,
    quality: ImageQuality,
    count: Int,
    model: String,
    preserveDetails: Boolean,
    referenceImages: List<ReferenceImageItem>,
  ): BackendGenerationResponse =
    withContext(Dispatchers.IO) {
      val cleanUrl = validateAndNormalizeUrl(baseUrl)
      val multipart =
        MultipartBody.Builder()
          .setType(MultipartBody.FORM)
          .addFormDataPart("prompt", prompt)
          .addFormDataPart("style", style)
          .addFormDataPart("aspectRatio", aspectRatio.label)
          .addFormDataPart("quality", quality.openAiValue)
          .addFormDataPart("count", count.toString())
          .addFormDataPart("model", model)
          .addFormDataPart("preserveDetails", preserveDetails.toString())

      referenceImages.forEach { ref ->
        val file = File(ref.localCachePath)
        if (!file.exists()) {
          throw StudioApiException("Reference image not found on device. Please re-select it.")
        }
        multipart.addFormDataPart(
          "images",
          ref.fileName,
          file.asRequestBody(ref.mimeType.toMediaType()),
        )
      }

      val reqBuilder =
        Request.Builder()
          .url("$cleanUrl/api/image/edit")
          .addHeader("X-Install-Id", installId)
          .post(multipart.build())
      if (sessionToken.isNotBlank()) {
        reqBuilder.addHeader("Authorization", "Bearer $sessionToken")
      }

      executeGenerationCall(reqBuilder.build(), model)
    }

  private fun executeGenerationCall(request: Request, requestedModel: String): BackendGenerationResponse {
    val res =
      try {
        client.newCall(request).execute()
      } catch (e: IOException) {
        throw StudioApiException("Cannot reach backend server: ${e.message}")
      }

    res.use { response ->
      val body = response.body?.string().orEmpty()
      val headerToken = response.header("X-Session-Token")?.takeIf { it.isNotBlank() }
      if (!response.isSuccessful) {
        throw parseBackendError(response.code, body)
      }
      val json = JSONObject(body)
      val imagesArr = json.optJSONArray("images") ?: throw StudioApiException("Invalid backend response.")
      val payloads = mutableListOf<OpenAiImagePayload>()
      for (i in 0 until imagesArr.length()) {
        val obj = imagesArr.getJSONObject(i)
        payloads.add(
          OpenAiImagePayload(
            base64Json = obj.optString("b64_json").takeIf { it.isNotBlank() },
            remoteUrl = obj.optString("url").takeIf { it.isNotBlank() },
            revisedPrompt = obj.optString("revisedPrompt").takeIf { it.isNotBlank() },
          )
        )
      }
      val quotaJson = json.optJSONObject("quota") ?: json
      val bodyToken = json.optString("sessionToken").takeIf { it.isNotBlank() }
      return BackendGenerationResponse(
        images = payloads,
        quota = parseQuotaJson(quotaJson),
        modelUsed = json.optString("model", requestedModel),
        updatedSessionToken = bodyToken ?: headerToken,
      )
    }
  }

  private fun parseQuotaJson(json: JSONObject): QuotaStatus {
    val limit = json.optInt("limit", 7)
    val remaining = json.optInt("remaining", limit)
    val used = json.optInt("used", (limit - remaining).coerceAtLeast(0))
    val cooldownSeconds = json.optInt("cooldownSeconds", 0)
    val cooldownUntilStr = json.optString("cooldownUntil").takeIf { it.isNotBlank() && it != "null" }
    val cooldownUntilMs =
      cooldownUntilStr?.let { parseIsoUtcMillis(it) }
        ?: if (cooldownSeconds > 0) System.currentTimeMillis() + cooldownSeconds * 1000L else null
    val isCooldown = json.optBoolean("isCooldownActive", remaining <= 0 && cooldownSeconds > 0)
    return QuotaStatus(
      limit = limit,
      remaining = remaining.coerceIn(0, limit),
      used = used.coerceIn(0, limit),
      isCooldownActive = isCooldown,
      cooldownSeconds = cooldownSeconds.coerceAtLeast(0),
      cooldownUntilEpochMs = cooldownUntilMs,
      source = QuotaSource.SERVER_BACKEND,
    )
  }

  private fun parseBackendError(code: Int, body: String): StudioApiException {
    val json = runCatching { JSONObject(body) }.getOrNull()
    val errorCode = json?.optString("error").orEmpty()
    val msg = json?.optString("message")?.takeIf { it.isNotBlank() } ?: "Server error (HTTP $code)"
    val cooldownSec = json?.optInt("cooldownSeconds", 0) ?: 0
    val cooldownUntil =
      json?.optString("cooldownUntil")?.takeIf { it.isNotBlank() && it != "null" }?.let {
        parseIsoUtcMillis(it)
      }
    val isLimit = errorCode == "IMAGE_LIMIT_REACHED" || code == 429
    val isModelError = errorCode == "MODEL_UNAVAILABLE"
    return StudioApiException(
      message = msg,
      isModelUnavailable = isModelError,
      isQuotaExceeded = isLimit,
      cooldownSeconds = cooldownSec,
      cooldownUntilEpochMs = cooldownUntil,
    )
  }

  private fun parseIsoUtcMillis(iso: String): Long? {
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'")
    for (pattern in patterns) {
      val parsed =
        runCatching {
            SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
              .parse(iso)
              ?.time
          }
          .getOrNull()
      if (parsed != null) return parsed
    }
    return null
  }

  private fun validateAndNormalizeUrl(url: String): String {
    val clean = url.trim().trimEnd('/')
    if (!isValidBackendUrl(clean)) {
      throw StudioApiException("Invalid backend URL. Use HTTPS in production.")
    }
    return clean
  }

  private fun isValidBackendUrl(url: String): Boolean {
    if (url.isBlank()) return false
    if (url.startsWith("https://", ignoreCase = true)) return true
    return url.startsWith("http://localhost", ignoreCase = true) ||
      url.startsWith("http://10.0.2.2", ignoreCase = true) ||
      url.startsWith("http://127.0.0.1", ignoreCase = true)
  }
}
