package com.example.data.remote

import com.example.data.model.CallLogItem
import com.example.data.model.ChatSummary
import com.example.data.model.ContactItem
import com.example.data.model.FullUser
import com.example.data.model.MessageItem
import com.example.data.model.StatusItem
import com.example.data.model.UploadedFileInfo
import com.example.data.model.UserSettings
import com.example.data.model.UserSummary
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class AuthResult(
  val token: String,
  val user: FullUser,
  val streamToken: String = "",
  val streamApiKey: String = "",
)

data class StreamTokenResult(
  val token: String,
  val apiKey: String,
  val userId: String,
)

data class UserProfileResponse(val user: UserSummary, val isBlockedByMe: Boolean)

class ChatLankaApiClient {

  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(35, TimeUnit.SECONDS)
      .writeTimeout(45, TimeUnit.SECONDS)
      .build()

  private val jsonMediaType = "application/json; charset=utf-8".toMediaTypeOrNull()

  private fun requireBaseUrl(baseUrl: String): String {
    val clean = baseUrl.trim().trimEnd('/')
    require(clean.isNotBlank() && !clean.equals("NONE", ignoreCase = true)) {
      "Server URL is not configured. Open Server Settings to set CHAT_LANKA_API_URL."
    }
    return clean
  }

  private suspend fun executeJson(
    baseUrl: String,
    path: String,
    method: String = "GET",
    token: String? = null,
    body: JSONObject? = null,
  ): Result<JSONObject> =
    withContext(Dispatchers.IO) {
      try {
        val root = requireBaseUrl(baseUrl)
        val url = "$root$path"
        val reqBody =
          if (method == "GET" || method == "DELETE") {
            if (body != null) body.toString().toRequestBody(jsonMediaType) else null
          } else {
            (body ?: JSONObject()).toString().toRequestBody(jsonMediaType)
          }

        val builder = Request.Builder().url(url).method(method, reqBody)
        if (!token.isNullOrBlank()) {
          builder.addHeader("Authorization", "Bearer $token")
        }

        client.newCall(builder.build()).execute().use { response ->
          val raw = response.body?.string().orEmpty()
          val json =
            try {
              if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
            } catch (_: Exception) {
              JSONObject()
            }

          if (!response.isSuccessful) {
            val message =
              json.optString("message").ifBlank {
                "Request failed (${response.code})"
              }
            return@withContext Result.failure(IllegalStateException(message))
          }
          Result.success(json)
        }
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  suspend fun checkHealth(baseUrl: String): Result<String> {
    val res = executeJson(baseUrl, "/api/health", method = "GET")
    return res.map { json ->
      val dbState = json.optString("database", "connected")
      "Connected ($dbState)"
    }
  }

  suspend fun register(
    baseUrl: String,
    username: String,
    password: String,
    confirmPassword: String,
    phoneNumber: String,
    profileName: String,
  ): Result<AuthResult> {
    val body =
      JSONObject().apply {
        put("username", username)
        put("password", password)
        put("confirmPassword", confirmPassword)
        put("phoneNumber", phoneNumber)
        put("profileName", profileName)
      }
    return executeJson(baseUrl, "/api/auth/register", method = "POST", body = body).map { json ->
      AuthResult(
        token = json.getString("token"),
        user = JsonParsers.parseFullUser(json.getJSONObject("user")),
        streamToken = json.optString("streamToken", ""),
        streamApiKey = json.optString("streamApiKey", ""),
      )
    }
  }

  suspend fun login(baseUrl: String, username: String, password: String): Result<AuthResult> {
    val body =
      JSONObject().apply {
        put("username", username)
        put("password", password)
      }
    return executeJson(baseUrl, "/api/auth/login", method = "POST", body = body).map { json ->
      AuthResult(
        token = json.getString("token"),
        user = JsonParsers.parseFullUser(json.getJSONObject("user")),
        streamToken = json.optString("streamToken", ""),
        streamApiKey = json.optString("streamApiKey", ""),
      )
    }
  }

  suspend fun getMe(baseUrl: String, token: String): Result<FullUser> =
    executeJson(baseUrl, "/api/auth/me", method = "GET", token = token).map { json ->
      JsonParsers.parseFullUser(json.getJSONObject("user"))
    }

  suspend fun fetchStreamToken(baseUrl: String, token: String): Result<StreamTokenResult> =
    executeJson(baseUrl, "/api/stream/token", method = "POST", token = token).map { json ->
      StreamTokenResult(
        token = json.getString("token"),
        apiKey = json.optString("apiKey", ""),
        userId = json.optString("userId", ""),
      )
    }

  suspend fun ensureStreamUsers(
    baseUrl: String,
    token: String,
    userIds: List<String>,
  ): Result<Unit> =
    executeJson(
      baseUrl,
      "/api/stream/ensure-users",
      method = "POST",
      token = token,
      body = JSONObject().apply { put("userIds", JSONArray(userIds)) },
    ).map { }

  suspend fun changePassword(
    baseUrl: String,
    token: String,
    currentPassword: String,
    newPassword: String,
  ): Result<String> {
    val body =
      JSONObject().apply {
        put("currentPassword", currentPassword)
        put("newPassword", newPassword)
      }
    return executeJson(baseUrl, "/api/auth/change-password", method = "POST", token = token, body = body)
      .map { it.optString("message", "Password updated") }
  }

  suspend fun searchUsers(baseUrl: String, token: String, query: String): Result<List<UserSummary>> {
    val encoded = withContext(Dispatchers.IO) { URLEncoder.encode(query, "UTF-8") }
    return executeJson(baseUrl, "/api/users/search?q=$encoded", method = "GET", token = token).map { json ->
      val arr = json.optJSONArray("users") ?: JSONArray()
      buildList {
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { add(JsonParsers.parseUserSummary(it)) }
        }
      }
    }
  }

  suspend fun getUserProfile(baseUrl: String, token: String, userId: String): Result<UserProfileResponse> =
    executeJson(baseUrl, "/api/users/$userId", method = "GET", token = token).map { json ->
      UserProfileResponse(
        user = JsonParsers.parseUserSummary(json.getJSONObject("user")),
        isBlockedByMe = json.optBoolean("isBlockedByMe", false),
      )
    }

  suspend fun updateProfile(
    baseUrl: String,
    token: String,
    profileName: String,
    bio: String,
    phoneNumber: String,
    avatarUrl: String?,
  ): Result<FullUser> {
    val body =
      JSONObject().apply {
        put("profileName", profileName)
        put("bio", bio)
        put("phoneNumber", phoneNumber)
        if (avatarUrl != null) put("avatarUrl", avatarUrl)
      }
    return executeJson(baseUrl, "/api/users/profile", method = "PATCH", token = token, body = body)
      .map { JsonParsers.parseFullUser(it.getJSONObject("user")) }
  }

  suspend fun updateSettings(
    baseUrl: String,
    token: String,
    settings: UserSettings,
  ): Result<UserSettings> {
    val body =
      JSONObject().apply {
        put("darkMode", settings.darkMode)
        put(
          "notifications",
          JSONObject().apply {
            put("messages", settings.notifications.messages)
            put("groups", settings.notifications.groups)
            put("calls", settings.notifications.calls)
            put("sound", settings.notifications.sound)
          },
        )
        put(
          "privacy",
          JSONObject().apply {
            put("lastSeen", settings.privacy.lastSeen)
            put("profilePhoto", settings.privacy.profilePhoto)
            put("readReceipts", settings.privacy.readReceipts)
          },
        )
      }
    return executeJson(baseUrl, "/api/users/settings", method = "PATCH", token = token, body = body)
      .map { JsonParsers.parseUserSettings(it.optJSONObject("settings")) }
  }

  suspend fun getBlockedUsers(baseUrl: String, token: String): Result<List<UserSummary>> =
    executeJson(baseUrl, "/api/users/blocked", method = "GET", token = token).map { json ->
      val arr = json.optJSONArray("blockedUsers") ?: JSONArray()
      buildList {
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { add(JsonParsers.parseUserSummary(it)) }
        }
      }
    }

  suspend fun blockUser(baseUrl: String, token: String, userId: String): Result<Unit> =
    executeJson(
      baseUrl,
      "/api/users/block",
      method = "POST",
      token = token,
      body = JSONObject().apply { put("userId", userId) },
    ).map { }

  suspend fun unblockUser(baseUrl: String, token: String, userId: String): Result<Unit> =
    executeJson(baseUrl, "/api/users/block/$userId", method = "DELETE", token = token).map { }

  suspend fun getContacts(baseUrl: String, token: String): Result<List<ContactItem>> =
    executeJson(baseUrl, "/api/contacts", method = "GET", token = token).map { json ->
      val arr = json.optJSONArray("contacts") ?: JSONArray()
      buildList {
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { add(JsonParsers.parseContact(it)) }
        }
      }
    }

  suspend fun addContact(
    baseUrl: String,
    token: String,
    userId: String? = null,
    phoneNumber: String? = null,
    username: String? = null,
    nickname: String = "",
  ): Result<ContactItem> {
    val body =
      JSONObject().apply {
        if (!userId.isNullOrBlank()) put("userId", userId)
        if (!phoneNumber.isNullOrBlank()) put("phoneNumber", phoneNumber)
        if (!username.isNullOrBlank()) put("username", username)
        if (nickname.isNotBlank()) put("nickname", nickname)
      }
    return executeJson(baseUrl, "/api/contacts", method = "POST", token = token, body = body)
      .map { JsonParsers.parseContact(it.getJSONObject("contact")) }
  }

  suspend fun removeContact(baseUrl: String, token: String, contactIdOrUserId: String): Result<Unit> =
    executeJson(baseUrl, "/api/contacts/$contactIdOrUserId", method = "DELETE", token = token).map { }

  suspend fun getChats(baseUrl: String, token: String): Result<List<ChatSummary>> =
    executeJson(baseUrl, "/api/chats", method = "GET", token = token).map { json ->
      val arr = json.optJSONArray("chats") ?: JSONArray()
      buildList {
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { add(JsonParsers.parseChatSummary(it)) }
        }
      }
    }

  suspend fun openPrivateChat(baseUrl: String, token: String, targetUserId: String): Result<ChatSummary> =
    executeJson(
      baseUrl,
      "/api/chats/private",
      method = "POST",
      token = token,
      body = JSONObject().apply { put("targetUserId", targetUserId) },
    ).map { JsonParsers.parseChatSummary(it.getJSONObject("chat")) }

  suspend fun createGroup(
    baseUrl: String,
    token: String,
    name: String,
    description: String,
    avatarUrl: String,
    memberIds: List<String>,
  ): Result<ChatSummary> =
    executeJson(
      baseUrl,
      "/api/chats/group",
      method = "POST",
      token = token,
      body =
        JSONObject().apply {
          put("name", name)
          put("description", description)
          put("avatarUrl", avatarUrl)
          put("memberIds", JSONArray(memberIds))
        },
    ).map { JsonParsers.parseChatSummary(it.getJSONObject("chat")) }

  suspend fun updateGroup(
    baseUrl: String,
    token: String,
    chatId: String,
    name: String? = null,
    description: String? = null,
    avatarUrl: String? = null,
  ): Result<ChatSummary> =
    executeJson(
      baseUrl,
      "/api/chats/group/$chatId",
      method = "PATCH",
      token = token,
      body =
        JSONObject().apply {
          if (name != null) put("name", name)
          if (description != null) put("description", description)
          if (avatarUrl != null) put("avatarUrl", avatarUrl)
        },
    ).map { JsonParsers.parseChatSummary(it.getJSONObject("chat")) }

  suspend fun addGroupMembers(
    baseUrl: String,
    token: String,
    chatId: String,
    memberIds: List<String>,
  ): Result<ChatSummary> =
    executeJson(
      baseUrl,
      "/api/chats/group/$chatId/members",
      method = "POST",
      token = token,
      body = JSONObject().apply { put("memberIds", JSONArray(memberIds)) },
    ).map { JsonParsers.parseChatSummary(it.getJSONObject("chat")) }

  suspend fun removeGroupMember(
    baseUrl: String,
    token: String,
    chatId: String,
    memberId: String,
  ): Result<ChatSummary> =
    executeJson(
      baseUrl,
      "/api/chats/group/$chatId/members/$memberId",
      method = "DELETE",
      token = token,
    ).map { JsonParsers.parseChatSummary(it.getJSONObject("chat")) }

  suspend fun setGroupAdmin(
    baseUrl: String,
    token: String,
    chatId: String,
    userId: String,
    makeAdmin: Boolean,
  ): Result<ChatSummary> =
    executeJson(
      baseUrl,
      "/api/chats/group/$chatId/admins",
      method = "POST",
      token = token,
      body =
        JSONObject().apply {
          put("userId", userId)
          put("makeAdmin", makeAdmin)
        },
    ).map { JsonParsers.parseChatSummary(it.getJSONObject("chat")) }

  suspend fun getMessages(
    baseUrl: String,
    token: String,
    chatId: String,
    query: String = "",
  ): Result<List<MessageItem>> {
    val suffix =
      if (query.isNotBlank()) {
        val enc = withContext(Dispatchers.IO) { URLEncoder.encode(query, "UTF-8") }
        "?q=$enc"
      } else {
        ""
      }
    return executeJson(baseUrl, "/api/messages/$chatId$suffix", method = "GET", token = token).map { json ->
      val arr = json.optJSONArray("messages") ?: JSONArray()
      buildList {
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { add(JsonParsers.parseMessage(it)) }
        }
      }
    }
  }

  suspend fun searchAllMessages(
    baseUrl: String,
    token: String,
    query: String,
  ): Result<List<MessageItem>> {
    val enc = withContext(Dispatchers.IO) { URLEncoder.encode(query, "UTF-8") }
    return executeJson(baseUrl, "/api/messages/search/all?q=$enc", method = "GET", token = token)
      .map { json ->
        val arr = json.optJSONArray("messages") ?: JSONArray()
        buildList {
          for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { add(JsonParsers.parseMessage(it)) }
          }
        }
      }
  }

  suspend fun sendMessage(
    baseUrl: String,
    token: String,
    chatId: String,
    type: String,
    text: String = "",
    mediaUrl: String = "",
    fileName: String = "",
    fileSize: Long = 0L,
    mimeType: String = "",
    durationSec: Int = 0,
    replyToId: String? = null,
  ): Result<MessageItem> {
    val body =
      JSONObject().apply {
        put("chatId", chatId)
        put("type", type)
        put("text", text)
        put("mediaUrl", mediaUrl)
        put("fileName", fileName)
        put("fileSize", fileSize)
        put("mimeType", mimeType)
        put("durationSec", durationSec)
        if (!replyToId.isNullOrBlank()) put("replyTo", replyToId)
      }
    return executeJson(baseUrl, "/api/messages", method = "POST", token = token, body = body)
      .map { JsonParsers.parseMessage(it.getJSONObject("message")) }
  }

  suspend fun editMessage(
    baseUrl: String,
    token: String,
    messageId: String,
    text: String,
  ): Result<MessageItem> =
    executeJson(
      baseUrl,
      "/api/messages/$messageId",
      method = "PATCH",
      token = token,
      body = JSONObject().apply { put("text", text) },
    ).map { JsonParsers.parseMessage(it.getJSONObject("message")) }

  suspend fun deleteMessage(
    baseUrl: String,
    token: String,
    messageId: String,
    forEveryone: Boolean,
  ): Result<MessageItem> {
    val scope = if (forEveryone) "everyone" else "me"
    return executeJson(
      baseUrl,
      "/api/messages/$messageId?scope=$scope",
      method = "DELETE",
      token = token,
    ).map { JsonParsers.parseMessage(it.getJSONObject("message")) }
  }

  suspend fun reactToMessage(
    baseUrl: String,
    token: String,
    messageId: String,
    emoji: String,
  ): Result<MessageItem> =
    executeJson(
      baseUrl,
      "/api/messages/$messageId/react",
      method = "POST",
      token = token,
      body = JSONObject().apply { put("emoji", emoji) },
    ).map { JsonParsers.parseMessage(it.getJSONObject("message")) }

  suspend fun markChatRead(baseUrl: String, token: String, chatId: String): Result<Unit> =
    executeJson(baseUrl, "/api/messages/read/$chatId", method = "POST", token = token).map { }

  suspend fun getStatuses(baseUrl: String, token: String): Result<List<StatusItem>> =
    executeJson(baseUrl, "/api/status", method = "GET", token = token).map { json ->
      val arr = json.optJSONArray("statuses") ?: JSONArray()
      buildList {
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { add(JsonParsers.parseStatus(it)) }
        }
      }
    }

  suspend fun createTextStatus(
    baseUrl: String,
    token: String,
    text: String,
    backgroundColor: String,
  ): Result<StatusItem> =
    executeJson(
      baseUrl,
      "/api/status",
      method = "POST",
      token = token,
      body =
        JSONObject().apply {
          put("type", "text")
          put("text", text)
          put("backgroundColor", backgroundColor)
        },
    ).map { JsonParsers.parseStatus(it.getJSONObject("status")) }

  suspend fun createImageStatus(
    baseUrl: String,
    token: String,
    mediaUrl: String,
    caption: String,
  ): Result<StatusItem> =
    executeJson(
      baseUrl,
      "/api/status",
      method = "POST",
      token = token,
      body =
        JSONObject().apply {
          put("type", "image")
          put("mediaUrl", mediaUrl)
          put("caption", caption)
        },
    ).map { JsonParsers.parseStatus(it.getJSONObject("status")) }

  suspend fun markStatusViewed(baseUrl: String, token: String, statusId: String): Result<Int> =
    executeJson(baseUrl, "/api/status/$statusId/view", method = "POST", token = token)
      .map { it.optInt("viewCount", 0) }

  suspend fun deleteStatus(baseUrl: String, token: String, statusId: String): Result<Unit> =
    executeJson(baseUrl, "/api/status/$statusId", method = "DELETE", token = token).map { }

  suspend fun getCallLogs(baseUrl: String, token: String): Result<List<CallLogItem>> =
    executeJson(baseUrl, "/api/calls", method = "GET", token = token).map { json ->
      val arr = json.optJSONArray("calls") ?: JSONArray()
      buildList {
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { add(JsonParsers.parseCallLog(it)) }
        }
      }
    }

  suspend fun uploadFile(
    baseUrl: String,
    token: String,
    file: File,
    fileName: String,
    mimeType: String,
  ): Result<UploadedFileInfo> =
    withContext(Dispatchers.IO) {
      try {
        val root = requireBaseUrl(baseUrl)
        val mediaType = mimeType.ifBlank { "application/octet-stream" }.toMediaTypeOrNull()
        val body =
          MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", fileName.ifBlank { file.name }, file.asRequestBody(mediaType))
            .build()

        val request =
          Request.Builder()
            .url("$root/api/upload")
            .addHeader("Authorization", "Bearer $token")
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
          val raw = response.body?.string().orEmpty()
          val json =
            try {
              if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
            } catch (_: Exception) {
              JSONObject()
            }
          if (!response.isSuccessful) {
            val msg = json.optString("message").ifBlank { "Upload failed (${response.code})" }
            return@withContext Result.failure(IllegalStateException(msg))
          }
          Result.success(JsonParsers.parseUploadedFile(json.getJSONObject("file")))
        }
      } catch (e: Exception) {
        Result.failure(e)
      }
    }
}
