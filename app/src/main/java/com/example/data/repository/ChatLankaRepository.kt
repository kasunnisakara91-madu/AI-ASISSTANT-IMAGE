package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.CachedChatEntity
import com.example.data.local.CachedMessageEntity
import com.example.data.local.LocalChatBackend
import com.example.data.model.CallLogItem
import com.example.data.model.ChatSummary
import com.example.data.model.ContactItem
import com.example.data.model.FullUser
import com.example.data.model.MessageItem
import com.example.data.model.StatusItem
import com.example.data.model.TypingIndicator
import com.example.data.model.UploadedFileInfo
import com.example.data.model.UserSettings
import com.example.data.model.UserSummary
import com.example.data.remote.AuthResult
import com.example.data.remote.ChatLankaApiClient
import com.example.data.remote.JsonParsers
import com.example.data.remote.SocketEvent
import com.example.data.remote.SocketManager
import com.example.data.remote.StreamChatManager
import com.example.data.remote.UserProfileResponse
import com.example.media.DeviceContactsHelper
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

class ChatLankaRepository(
  val prefs: AppPreferences,
  private val db: AppDatabase,
  private val api: ChatLankaApiClient,
  val socket: SocketManager,
  val streamChat: StreamChatManager,
  private val localBackend: LocalChatBackend,
) {

  private val dao = db.chatCacheDao()

  val apiUrlFlow: Flow<String> = prefs.apiUrlFlow
  val darkModeFlow: Flow<Boolean> = prefs.darkModeFlow
  val socketConnectedFlow: StateFlow<Boolean> = socket.isConnected
  val socketEventsFlow: SharedFlow<SocketEvent> = socket.events

  val streamActiveFlow: StateFlow<Boolean> = streamChat.isStreamActive
  val streamConnectedFlow: StateFlow<Boolean> = streamChat.isConnected
  val streamChannelsFlow: StateFlow<List<ChatSummary>> = streamChat.channels
  val streamMessagesFlow: StateFlow<Map<String, List<MessageItem>>> =
    streamChat.activeChannelMessages
  val streamTypingFlow: StateFlow<Map<String, List<TypingIndicator>>> =
    streamChat.activeChannelTyping

  private suspend fun isLocalMode(): Boolean = prefs.getApiUrl().isBlank()

  private fun isStreamMode(): Boolean = streamChat.isStreamActive.value

  private suspend fun currentLocalUserId(): String = getStoredUser()?.summary?.id.orEmpty()

  suspend fun getStoredToken(): String = prefs.getJwtToken()

  suspend fun getStoredUser(): FullUser? =
    withContext(Dispatchers.IO) {
      val raw = prefs.getCurrentUserJson()
      if (raw.isBlank()) return@withContext null
      try {
        JsonParsers.parseFullUser(JSONObject(raw))
      } catch (_: Exception) {
        null
      }
    }

  suspend fun getApiUrl(): String = prefs.getApiUrl()

  suspend fun saveApiUrl(url: String): String {
    prefs.saveApiUrl(url)
    return prefs.getApiUrl()
  }

  suspend fun testServerHealth(url: String): Result<String> {
    val clean = AppPreferences.normalizeBaseUrl(url)
    if (clean.isBlank()) {
      return Result.success("On-Device Mode Ready (No server required)")
    }
    return api.checkHealth(clean)
  }

  private suspend fun connectStreamIfAvailable(
    user: FullUser,
    preIssuedToken: String = "",
    preIssuedApiKey: String = "",
  ) {
    val url = prefs.getApiUrl()
    val jwt = prefs.getJwtToken()
    if (url.isBlank() || jwt.isBlank()) return

    if (preIssuedToken.isNotBlank()) {
      val connected = streamChat.connectUser(user, preIssuedToken, preIssuedApiKey)
      if (connected.isSuccess) return
    }

    api.fetchStreamToken(url, jwt).onSuccess { tokenRes ->
      streamChat.connectUser(user, tokenRes.token, tokenRes.apiKey)
    }
  }

  suspend fun login(username: String, password: String): Result<AuthResult> {
    val url = prefs.getApiUrl()
    val res =
      if (url.isBlank()) {
        localBackend.login(username, password)
      } else {
        api.login(url, username, password)
      }
    res.onSuccess { auth ->
      prefs.saveSession(auth.token, JsonParsers.serializeFullUser(auth.user))
      prefs.saveDarkMode(auth.user.settings.darkMode)
      if (url.isNotBlank()) {
        socket.connect(url, auth.token)
        connectStreamIfAvailable(auth.user, auth.streamToken, auth.streamApiKey)
      }
    }
    return res
  }

  suspend fun register(
    username: String,
    password: String,
    confirmPassword: String,
    phoneNumber: String,
    profileName: String,
  ): Result<AuthResult> {
    val url = prefs.getApiUrl()
    val res =
      if (url.isBlank()) {
        localBackend.register(username, password, confirmPassword, phoneNumber, profileName)
      } else {
        api.register(url, username, password, confirmPassword, phoneNumber, profileName)
      }
    res.onSuccess { auth ->
      prefs.saveSession(auth.token, JsonParsers.serializeFullUser(auth.user))
      prefs.saveDarkMode(auth.user.settings.darkMode)
      if (url.isNotBlank()) {
        socket.connect(url, auth.token)
        connectStreamIfAvailable(auth.user, auth.streamToken, auth.streamApiKey)
      }
    }
    return res
  }

  suspend fun restoreSessionAndConnect(): Result<FullUser> {
    val token = prefs.getJwtToken()
    val url = prefs.getApiUrl()
    if (token.isBlank()) return Result.failure(IllegalStateException("Not logged in"))

    val res =
      if (url.isBlank()) {
        val uid = currentLocalUserId()
        if (uid.isBlank()) return Result.failure(IllegalStateException("Not logged in"))
        localBackend.getMe(uid)
      } else {
        socket.connect(url, token)
        api.getMe(url, token)
      }

    res.onSuccess { full ->
      prefs.saveUserJson(JsonParsers.serializeFullUser(full))
      prefs.saveDarkMode(full.settings.darkMode)
      prefs.saveNotificationPrefs(
        full.settings.notifications.messages,
        full.settings.notifications.groups,
        full.settings.notifications.calls,
        full.settings.notifications.sound,
      )
      if (url.isNotBlank()) {
        connectStreamIfAvailable(full)
      }
    }
    return res
  }

  suspend fun logout() {
    streamChat.disconnect()
    socket.disconnect()
    prefs.clearSession()
    withContext(Dispatchers.IO) {
      dao.clearChats()
      dao.clearMessages()
    }
  }

  suspend fun getCachedChats(): List<ChatSummary> =
    withContext(Dispatchers.IO) {
      dao.getAllChats().mapNotNull { entity ->
        try {
          JsonParsers.parseChatSummary(JSONObject(entity.jsonPayload))
        } catch (_: Exception) {
          null
        }
      }
    }

  suspend fun fetchChats(): Result<List<ChatSummary>> {
    if (isLocalMode()) {
      return localBackend.getChats(currentLocalUserId())
    }
    if (isStreamMode()) {
      return Result.success(streamChat.channels.value)
    }
    val url = prefs.getApiUrl()
    val token = prefs.getJwtToken()
    val res = api.getChats(url, token)
    res.onSuccess { list ->
      withContext(Dispatchers.IO) {
        dao.clearChats()
        dao.upsertChats(
          list.map { c ->
            CachedChatEntity(
              id = c.id,
              jsonPayload = JsonParsers.serializeChatSummary(c),
              updatedAtEpoch = JsonParsers.parseIsoToEpoch(c.updatedAt),
            )
          }
        )
      }
    }
    return res
  }

  fun watchChat(chatId: String) {
    if (isStreamMode()) {
      streamChat.watchChannel(chatId)
    }
  }

  fun stopWatchingChat() {
    if (isStreamMode()) {
      streamChat.stopWatchingChannel()
    }
  }

  suspend fun getCachedMessages(chatId: String): List<MessageItem> =
    withContext(Dispatchers.IO) {
      dao.getMessagesForChat(chatId).mapNotNull { entity ->
        try {
          JsonParsers.parseMessage(JSONObject(entity.jsonPayload))
        } catch (_: Exception) {
          null
        }
      }
    }

  suspend fun fetchMessages(chatId: String, query: String = ""): Result<List<MessageItem>> {
    if (isLocalMode()) {
      return localBackend.getMessages(currentLocalUserId(), chatId, query)
    }
    if (isStreamMode()) {
      streamChat.watchChannel(chatId)
      return Result.success(streamChat.activeChannelMessages.value[chatId].orEmpty())
    }
    val url = prefs.getApiUrl()
    val token = prefs.getJwtToken()
    val res = api.getMessages(url, token, chatId, query)
    if (query.isBlank()) {
      res.onSuccess { list -> cacheMessages(list) }
    }
    return res
  }

  suspend fun cacheMessages(messages: List<MessageItem>) {
    if (messages.isEmpty()) return
    withContext(Dispatchers.IO) {
      dao.upsertMessages(
        messages.map { m ->
          CachedMessageEntity(
            id = m.id,
            chatId = m.chatId,
            jsonPayload = JsonParsers.serializeMessage(m),
            createdAtEpoch = JsonParsers.parseIsoToEpoch(m.createdAt),
          )
        }
      )
    }
  }

  suspend fun removeCachedMessage(messageId: String) {
    withContext(Dispatchers.IO) { dao.deleteMessageById(messageId) }
  }

  suspend fun searchAllMessages(query: String): Result<List<MessageItem>> {
    if (isLocalMode()) return localBackend.searchAllMessages(currentLocalUserId(), query)
    if (isStreamMode()) return streamChat.searchMessages(query)
    return api.searchAllMessages(prefs.getApiUrl(), prefs.getJwtToken(), query)
  }

  suspend fun openPrivateChat(targetUserId: String): Result<ChatSummary> {
    if (isLocalMode()) return localBackend.openPrivateChat(currentLocalUserId(), targetUserId)
    val url = prefs.getApiUrl()
    val token = prefs.getJwtToken()
    if (isStreamMode()) {
      api.ensureStreamUsers(url, token, listOf(targetUserId))
      return streamChat.openPrivateChat(targetUserId)
    }
    return api.openPrivateChat(url, token, targetUserId)
  }

  suspend fun openChatByPhoneNumber(displayName: String, phoneNumber: String): Result<ChatSummary> {
    if (isLocalMode()) {
      return localBackend.openChatByPhoneNumber(currentLocalUserId(), displayName, phoneNumber)
    }
    val norm = DeviceContactsHelper.normalizePhoneNumber(phoneNumber).ifBlank { phoneNumber.trim() }
    val added = addContact(phoneNumber = norm, nickname = displayName)
    return added.fold(
      onSuccess = { contact -> openPrivateChat(contact.user.id) },
      onFailure = { err -> Result.failure(err) },
    )
  }

  suspend fun createGroup(
    name: String,
    description: String,
    avatarUrl: String,
    memberIds: List<String>,
  ): Result<ChatSummary> {
    if (isLocalMode()) {
      return localBackend.createGroup(currentLocalUserId(), name, description, avatarUrl, memberIds)
    }
    val url = prefs.getApiUrl()
    val token = prefs.getJwtToken()
    if (isStreamMode()) {
      api.ensureStreamUsers(url, token, memberIds)
      return streamChat.createGroup(name, description, avatarUrl, memberIds)
    }
    return api.createGroup(url, token, name, description, avatarUrl, memberIds)
  }

  suspend fun updateGroup(
    chatId: String,
    name: String? = null,
    description: String? = null,
    avatarUrl: String? = null,
  ): Result<ChatSummary> {
    if (isLocalMode()) {
      return localBackend.updateGroup(currentLocalUserId(), chatId, name, description, avatarUrl)
    }
    if (isStreamMode()) {
      return streamChat.updateGroup(chatId, name, description, avatarUrl)
    }
    return api.updateGroup(prefs.getApiUrl(), prefs.getJwtToken(), chatId, name, description, avatarUrl)
  }

  suspend fun addGroupMembers(chatId: String, memberIds: List<String>): Result<ChatSummary> {
    if (isLocalMode()) return localBackend.addGroupMembers(currentLocalUserId(), chatId, memberIds)
    val url = prefs.getApiUrl()
    val token = prefs.getJwtToken()
    if (isStreamMode()) {
      api.ensureStreamUsers(url, token, memberIds)
      return streamChat.addGroupMembers(chatId, memberIds)
    }
    return api.addGroupMembers(url, token, chatId, memberIds)
  }

  suspend fun removeGroupMember(chatId: String, memberId: String): Result<ChatSummary> {
    if (isLocalMode()) return localBackend.removeGroupMember(currentLocalUserId(), chatId, memberId)
    if (isStreamMode()) return streamChat.removeGroupMember(chatId, memberId)
    return api.removeGroupMember(prefs.getApiUrl(), prefs.getJwtToken(), chatId, memberId)
  }

  suspend fun setGroupAdmin(chatId: String, userId: String, makeAdmin: Boolean): Result<ChatSummary> {
    if (isLocalMode()) {
      return localBackend.setGroupAdmin(currentLocalUserId(), chatId, userId, makeAdmin)
    }
    if (isStreamMode()) {
      val existing = streamChat.channels.value.firstOrNull { it.id == chatId }
      return if (existing != null) Result.success(existing)
      else Result.failure(IllegalStateException("Group not found"))
    }
    return api.setGroupAdmin(prefs.getApiUrl(), prefs.getJwtToken(), chatId, userId, makeAdmin)
  }

  suspend fun sendMessage(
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
    if (isLocalMode()) {
      return localBackend.sendMessage(
        currentLocalUserId(),
        chatId,
        type,
        text,
        mediaUrl,
        fileName,
        fileSize,
        mimeType,
        durationSec,
        replyToId,
      )
    }
    if (isStreamMode() && type == "text") {
      return streamChat.sendTextMessage(chatId, text, replyToId)
    }
    val res =
      api.sendMessage(
        prefs.getApiUrl(),
        prefs.getJwtToken(),
        chatId,
        type,
        text,
        mediaUrl,
        fileName,
        fileSize,
        mimeType,
        durationSec,
        replyToId,
      )
    res.onSuccess { msg -> cacheMessages(listOf(msg)) }
    return res
  }

  suspend fun sendMediaFile(
    chatId: String,
    file: File,
    fileName: String,
    mimeType: String,
    messageType: String,
    caption: String = "",
    durationSec: Int = 0,
    replyToId: String? = null,
  ): Result<MessageItem> {
    val resolvedType =
      when {
        messageType != "auto" -> messageType
        mimeType.startsWith("image/") -> "image"
        mimeType.startsWith("video/") -> "video"
        mimeType.startsWith("audio/") -> "voice"
        else -> "document"
      }

    if (isStreamMode()) {
      return streamChat.uploadAndSendMedia(
        cid = chatId,
        file = file,
        fileName = fileName,
        mimeType = mimeType,
        messageType = resolvedType,
        caption = caption,
        durationSec = durationSec,
        replyToId = replyToId,
      )
    }

    val uploadRes = uploadFile(file, fileName, mimeType)
    return uploadRes.fold(
      onSuccess = { uploaded ->
        sendMessage(
          chatId = chatId,
          type = resolvedType,
          text = caption,
          mediaUrl = uploaded.url,
          fileName = uploaded.fileName,
          fileSize = uploaded.fileSize,
          mimeType = uploaded.mimeType,
          durationSec = durationSec,
          replyToId = replyToId,
        )
      },
      onFailure = { err -> Result.failure(err) },
    )
  }

  suspend fun editMessage(chatId: String, messageId: String, text: String): Result<MessageItem> {
    if (isLocalMode()) return localBackend.editMessage(currentLocalUserId(), messageId, text)
    if (isStreamMode()) return streamChat.editMessage(chatId, messageId, text)
    return api.editMessage(prefs.getApiUrl(), prefs.getJwtToken(), messageId, text)
  }

  suspend fun deleteMessage(messageId: String, forEveryone: Boolean): Result<MessageItem> {
    if (isLocalMode()) {
      return localBackend.deleteMessage(currentLocalUserId(), messageId, forEveryone)
    }
    if (isStreamMode()) {
      return streamChat.deleteMessage(messageId, forEveryone)
    }
    val res = api.deleteMessage(prefs.getApiUrl(), prefs.getJwtToken(), messageId, forEveryone)
    if (!forEveryone) {
      res.onSuccess { removeCachedMessage(messageId) }
    }
    return res
  }

  suspend fun reactToMessage(chatId: String, messageId: String, emoji: String): Result<MessageItem> {
    if (isLocalMode()) return localBackend.reactToMessage(currentLocalUserId(), messageId, emoji)
    if (isStreamMode()) return streamChat.reactToMessage(chatId, messageId, emoji)
    return api.reactToMessage(prefs.getApiUrl(), prefs.getJwtToken(), messageId, emoji)
  }

  suspend fun markChatRead(chatId: String): Result<Unit> {
    if (isLocalMode()) return localBackend.markChatRead(currentLocalUserId(), chatId)
    if (isStreamMode()) {
      streamChat.markChatRead(chatId)
      return Result.success(Unit)
    }
    return api.markChatRead(prefs.getApiUrl(), prefs.getJwtToken(), chatId)
  }

  suspend fun sendTyping(chatId: String, isTyping: Boolean) {
    if (isStreamMode()) {
      streamChat.sendTyping(chatId, isTyping)
    } else if (!isLocalMode()) {
      socket.emitTyping(chatId, isTyping)
    }
  }

  suspend fun searchUsers(query: String): Result<List<UserSummary>> {
    if (isLocalMode()) return localBackend.searchUsers(currentLocalUserId(), query)
    val apiRes = api.searchUsers(prefs.getApiUrl(), prefs.getJwtToken(), query)
    if (apiRes.isSuccess) return apiRes
    if (isStreamMode()) return streamChat.searchUsers(query)
    return apiRes
  }

  suspend fun getUserProfile(userId: String): Result<UserProfileResponse> {
    if (isLocalMode()) return localBackend.getUserProfile(currentLocalUserId(), userId)
    return api.getUserProfile(prefs.getApiUrl(), prefs.getJwtToken(), userId)
  }

  suspend fun updateProfile(
    profileName: String,
    bio: String,
    phoneNumber: String,
    avatarUrl: String?,
  ): Result<FullUser> {
    val res =
      if (isLocalMode()) {
        localBackend.updateProfile(currentLocalUserId(), profileName, bio, phoneNumber, avatarUrl)
      } else {
        api.updateProfile(prefs.getApiUrl(), prefs.getJwtToken(), profileName, bio, phoneNumber, avatarUrl)
      }
    res.onSuccess { prefs.saveUserJson(JsonParsers.serializeFullUser(it)) }
    return res
  }

  suspend fun updateSettings(settings: UserSettings): Result<UserSettings> {
    prefs.saveDarkMode(settings.darkMode)
    prefs.saveNotificationPrefs(
      settings.notifications.messages,
      settings.notifications.groups,
      settings.notifications.calls,
      settings.notifications.sound,
    )
    val res =
      if (isLocalMode()) {
        localBackend.updateSettings(currentLocalUserId(), settings)
      } else {
        api.updateSettings(prefs.getApiUrl(), prefs.getJwtToken(), settings)
      }
    res.onSuccess { synced ->
      val current = getStoredUser()
      if (current != null) {
        prefs.saveUserJson(JsonParsers.serializeFullUser(current.copy(settings = synced)))
      }
    }
    return res
  }

  suspend fun changePassword(currentPassword: String, newPassword: String): Result<String> {
    if (isLocalMode()) {
      return localBackend.changePassword(currentLocalUserId(), currentPassword, newPassword)
    }
    return api.changePassword(prefs.getApiUrl(), prefs.getJwtToken(), currentPassword, newPassword)
  }

  suspend fun getBlockedUsers(): Result<List<UserSummary>> {
    if (isLocalMode()) return localBackend.getBlockedUsers(currentLocalUserId())
    return api.getBlockedUsers(prefs.getApiUrl(), prefs.getJwtToken())
  }

  suspend fun blockUser(userId: String): Result<Unit> {
    if (isLocalMode()) return localBackend.blockUser(currentLocalUserId(), userId)
    return api.blockUser(prefs.getApiUrl(), prefs.getJwtToken(), userId)
  }

  suspend fun unblockUser(userId: String): Result<Unit> {
    if (isLocalMode()) return localBackend.unblockUser(currentLocalUserId(), userId)
    return api.unblockUser(prefs.getApiUrl(), prefs.getJwtToken(), userId)
  }

  suspend fun getContacts(): Result<List<ContactItem>> {
    if (isLocalMode()) return localBackend.getContacts(currentLocalUserId())
    return api.getContacts(prefs.getApiUrl(), prefs.getJwtToken())
  }

  suspend fun addContact(
    userId: String? = null,
    phoneNumber: String? = null,
    username: String? = null,
    nickname: String = "",
  ): Result<ContactItem> {
    if (isLocalMode()) {
      return localBackend.addContact(currentLocalUserId(), userId, phoneNumber, username, nickname)
    }
    return api.addContact(prefs.getApiUrl(), prefs.getJwtToken(), userId, phoneNumber, username, nickname)
  }

  suspend fun removeContact(contactIdOrUserId: String): Result<Unit> {
    if (isLocalMode()) return localBackend.removeContact(currentLocalUserId(), contactIdOrUserId)
    return api.removeContact(prefs.getApiUrl(), prefs.getJwtToken(), contactIdOrUserId)
  }

  suspend fun getStatuses(): Result<List<StatusItem>> {
    if (isLocalMode()) return localBackend.getStatuses(currentLocalUserId())
    return api.getStatuses(prefs.getApiUrl(), prefs.getJwtToken())
  }

  suspend fun createTextStatus(text: String, backgroundColor: String): Result<StatusItem> {
    if (isLocalMode()) return localBackend.createTextStatus(currentLocalUserId(), text, backgroundColor)
    return api.createTextStatus(prefs.getApiUrl(), prefs.getJwtToken(), text, backgroundColor)
  }

  suspend fun createImageStatus(mediaUrl: String, caption: String): Result<StatusItem> {
    if (isLocalMode()) return localBackend.createImageStatus(currentLocalUserId(), mediaUrl, caption)
    return api.createImageStatus(prefs.getApiUrl(), prefs.getJwtToken(), mediaUrl, caption)
  }

  suspend fun markStatusViewed(statusId: String): Result<Int> {
    if (isLocalMode()) return localBackend.markStatusViewed(currentLocalUserId(), statusId)
    return api.markStatusViewed(prefs.getApiUrl(), prefs.getJwtToken(), statusId)
  }

  suspend fun deleteStatus(statusId: String): Result<Unit> {
    if (isLocalMode()) return localBackend.deleteStatus(currentLocalUserId(), statusId)
    return api.deleteStatus(prefs.getApiUrl(), prefs.getJwtToken(), statusId)
  }

  suspend fun getCallLogs(): Result<List<CallLogItem>> {
    if (isLocalMode()) return localBackend.getCallLogs(currentLocalUserId())
    return api.getCallLogs(prefs.getApiUrl(), prefs.getJwtToken())
  }

  suspend fun uploadFile(file: File, fileName: String, mimeType: String): Result<UploadedFileInfo> {
    if (isLocalMode()) {
      return localBackend.saveUploadedMediaLocally(file, fileName, mimeType)
    }
    return api.uploadFile(prefs.getApiUrl(), prefs.getJwtToken(), file, fileName, mimeType)
  }
}
