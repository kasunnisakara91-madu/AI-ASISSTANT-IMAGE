package com.example.data.remote

import android.content.Context
import com.example.BuildConfig
import com.example.data.model.ChatSummary
import com.example.data.model.FullUser
import com.example.data.model.LastMessagePreview
import com.example.data.model.MessageItem
import com.example.data.model.ReactionItem
import com.example.data.model.ReplyPreview
import com.example.data.model.TypingIndicator
import com.example.data.model.UserSummary
import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.client.api.models.QueryChannelsRequest
import io.getstream.chat.android.client.api.models.QueryUsersRequest
import io.getstream.chat.android.models.Attachment
import io.getstream.chat.android.models.Channel
import io.getstream.chat.android.models.ChannelUserRead
import io.getstream.chat.android.models.ConnectionState
import io.getstream.chat.android.models.Filters
import io.getstream.chat.android.models.Message
import io.getstream.chat.android.models.Reaction
import io.getstream.chat.android.models.SyncStatus
import io.getstream.chat.android.models.User
import io.getstream.chat.android.models.querysort.QuerySortByField
import io.getstream.chat.android.offline.plugin.factory.StreamOfflinePluginFactory
import io.getstream.chat.android.state.extensions.queryChannelsAsState
import io.getstream.chat.android.state.extensions.watchChannelAsState
import io.getstream.chat.android.state.plugin.config.StatePluginConfig
import io.getstream.chat.android.state.plugin.factory.StreamStatePluginFactory
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class StreamChatManager(context: Context) {

  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _isConnected = MutableStateFlow(false)
  val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

  private val _isStreamActive = MutableStateFlow(false)
  val isStreamActive: StateFlow<Boolean> = _isStreamActive.asStateFlow()

  private val _channels = MutableStateFlow<List<ChatSummary>>(emptyList())
  val channels: StateFlow<List<ChatSummary>> = _channels.asStateFlow()

  private val _activeChannelMessages = MutableStateFlow<Map<String, List<MessageItem>>>(emptyMap())
  val activeChannelMessages: StateFlow<Map<String, List<MessageItem>>> =
    _activeChannelMessages.asStateFlow()

  private val _activeChannelTyping =
    MutableStateFlow<Map<String, List<TypingIndicator>>>(emptyMap())
  val activeChannelTyping: StateFlow<Map<String, List<TypingIndicator>>> =
    _activeChannelTyping.asStateFlow()

  private var connectionJob: Job? = null
  private var channelsJob: Job? = null
  private var activeWatchJob: Job? = null
  private var currentUserId: String = ""

  fun resolvePublicApiKey(runtimeApiKey: String = ""): String {
    val fromEnv = BuildConfig.STREAM_API_KEY.trim()
    if (fromEnv.isNotBlank() && !fromEnv.equals("NONE", ignoreCase = true)) {
      return fromEnv
    }
    val fromServer = runtimeApiKey.trim()
    if (fromServer.isNotBlank() && !fromServer.equals("NONE", ignoreCase = true)) {
      return fromServer
    }
    return ""
  }

  private fun ensureInitialized(apiKey: String): ChatClient? {
    if (ChatClient.isInitialized) return ChatClient.instance()
    if (apiKey.isBlank()) return null

    val offlinePlugin = StreamOfflinePluginFactory(appContext = appContext)
    val statePlugin =
      StreamStatePluginFactory(
        config = StatePluginConfig(backgroundSyncEnabled = true, userPresence = true),
        appContext = appContext,
      )

    return ChatClient.Builder(apiKey, appContext)
      .withPlugins(offlinePlugin, statePlugin)
      .build()
  }

  suspend fun connectUser(
    user: FullUser,
    streamToken: String,
    runtimeApiKey: String = "",
  ): Result<Unit> {
    if (streamToken.isBlank()) {
      return Result.failure(IllegalStateException("Missing Stream user token."))
    }
    val apiKey = resolvePublicApiKey(runtimeApiKey)
    if (apiKey.isBlank()) {
      return Result.failure(IllegalStateException("Missing STREAM_API_KEY."))
    }

    val client =
      ensureInitialized(apiKey)
        ?: return Result.failure(IllegalStateException("Unable to initialize Stream ChatClient."))

    val existingUser = client.getCurrentUser()
    if (existingUser != null && existingUser.id != user.summary.id) {
      client.disconnect(flushPersistence = false).await()
    }

    val extra = buildMap<String, Any> {
      put("username", user.summary.username)
      put("phoneNumber", user.summary.phoneNumber)
    }

    val streamUser =
      User(
        id = user.summary.id,
        name = user.summary.profileName.ifBlank { user.summary.username },
        image = user.summary.avatarUrl.takeIf { it.startsWith("http") }.orEmpty(),
        extraData = extra,
      )

    val result = client.connectUser(streamUser, streamToken).await()
    return if (result.isSuccess) {
      currentUserId = user.summary.id
      _isStreamActive.value = true
      startObservingConnectionAndChannels(client, user.summary.id)
      Result.success(Unit)
    } else {
      val msg = result.errorOrNull()?.message ?: "Stream Chat connection failed"
      Result.failure(IllegalStateException(msg))
    }
  }

  private fun startObservingConnectionAndChannels(client: ChatClient, userId: String) {
    connectionJob?.cancel()
    connectionJob =
      scope.launch {
        client.clientState.connectionState.collectLatest { conn ->
          _isConnected.value = conn is ConnectionState.Connected
        }
      }

    channelsJob?.cancel()
    channelsJob =
      scope.launch {
        val filter =
          Filters.and(
            Filters.eq("type", "messaging"),
            Filters.`in`("members", listOf(userId)),
          )
        val request =
          QueryChannelsRequest(
            filter = filter,
            offset = 0,
            limit = 30,
            querySort = QuerySortByField.descByName<Channel>("last_message_at"),
          ).apply {
            watch = true
            state = true
            presence = true
          }

        client.queryChannelsAsState(request = request, coroutineScope = scope).collectLatest { queryState ->
          val channelsFlow = queryState?.channels ?: return@collectLatest
          channelsFlow.collectLatest { list ->
            _channels.value = list.orEmpty().map { ch -> ch.toChatSummary(userId) }
          }
        }
      }
  }

  fun watchChannel(cid: String) {
    if (!ChatClient.isInitialized || !_isStreamActive.value) return
    val client = ChatClient.instance()
    val myId = currentUserId

    activeWatchJob?.cancel()
    activeWatchJob =
      scope.launch {
        client.watchChannelAsState(cid = cid, messageLimit = 60, coroutineScope = scope)
          .collectLatest { channelState ->
            if (channelState == null) return@collectLatest
            launch {
              combine(
                channelState.messages,
                channelState.reads,
                channelState.members,
              ) { messages, reads, members ->
                val memberIds = members.map { it.user.id }
                messages.map { msg -> msg.toMessageItem(cid, reads, memberIds) }
              }.collectLatest { mapped ->
                _activeChannelMessages.value =
                  _activeChannelMessages.value + (cid to mapped)
              }
            }
            launch {
              channelState.typing.collectLatest { typingEvent ->
                val activeTypers =
                  typingEvent.users
                    .filter { it.id != myId }
                    .map { u ->
                      TypingIndicator(
                        chatId = cid,
                        userId = u.id,
                        profileName = u.name.ifBlank { u.id },
                        isTyping = true,
                      )
                    }
                _activeChannelTyping.value =
                  _activeChannelTyping.value + (cid to activeTypers)
              }
            }
          }
      }
  }

  fun stopWatchingChannel() {
    activeWatchJob?.cancel()
    activeWatchJob = null
  }

  suspend fun searchUsers(query: String): Result<List<UserSummary>> {
    if (!ChatClient.isInitialized || !_isStreamActive.value) {
      return Result.failure(IllegalStateException("Stream Chat is not connected."))
    }
    val client = ChatClient.instance()
    val clean = query.trim()
    val filter =
      Filters.and(
        Filters.ne("id", currentUserId),
        Filters.or(
          Filters.autocomplete("name", clean),
          Filters.autocomplete("username", clean),
          Filters.autocomplete("phoneNumber", clean),
        ),
      )
    val req = QueryUsersRequest(filter = filter, offset = 0, limit = 25, presence = true)
    val res = client.queryUsers(req).await()
    return if (res.isSuccess) {
      Result.success(res.getOrThrow().map { it.toUserSummary() })
    } else {
      Result.failure(IllegalStateException(res.errorOrNull()?.message ?: "User search failed"))
    }
  }

  suspend fun openPrivateChat(targetUserId: String): Result<ChatSummary> {
    if (!ChatClient.isInitialized || !_isStreamActive.value) {
      return Result.failure(IllegalStateException("Stream Chat is not connected."))
    }
    val client = ChatClient.instance()
    val res =
      client
        .createChannel(
          channelType = "messaging",
          channelId = "",
          memberIds = listOf(currentUserId, targetUserId),
          extraData = mapOf("isGroup" to false),
        )
        .await()

    return if (res.isSuccess) {
      Result.success(res.getOrThrow().toChatSummary(currentUserId))
    } else {
      Result.failure(
        IllegalStateException(res.errorOrNull()?.message ?: "Unable to open private chat")
      )
    }
  }

  suspend fun createGroup(
    name: String,
    description: String,
    avatarUrl: String,
    memberIds: List<String>,
  ): Result<ChatSummary> {
    if (!ChatClient.isInitialized || !_isStreamActive.value) {
      return Result.failure(IllegalStateException("Stream Chat is not connected."))
    }
    val client = ChatClient.instance()
    val channelId = "group_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    val members = (memberIds + currentUserId).distinct()
    val extra = buildMap<String, Any> {
      put("name", name.trim())
      put("description", description.trim())
      put("isGroup", true)
      if (avatarUrl.isNotBlank()) put("image", avatarUrl)
    }

    val res =
      client
        .createChannel(
          channelType = "messaging",
          channelId = channelId,
          memberIds = members,
          extraData = extra,
        )
        .await()

    return if (res.isSuccess) {
      Result.success(res.getOrThrow().toChatSummary(currentUserId))
    } else {
      Result.failure(
        IllegalStateException(res.errorOrNull()?.message ?: "Unable to create group")
      )
    }
  }

  suspend fun updateGroup(
    cid: String,
    name: String?,
    description: String?,
    avatarUrl: String?,
  ): Result<ChatSummary> {
    if (!ChatClient.isInitialized || !_isStreamActive.value) {
      return Result.failure(IllegalStateException("Stream Chat is not connected."))
    }
    val client = ChatClient.instance()
    val channelClient = client.channel(cid)
    val extra = buildMap<String, Any> {
      if (name != null) put("name", name)
      if (description != null) put("description", description)
      if (avatarUrl != null) put("image", avatarUrl)
      put("isGroup", true)
    }
    val res = channelClient.update(extraData = extra).await()
    return if (res.isSuccess) {
      Result.success(res.getOrThrow().toChatSummary(currentUserId))
    } else {
      Result.failure(IllegalStateException(res.errorOrNull()?.message ?: "Group update failed"))
    }
  }

  suspend fun addGroupMembers(cid: String, memberIds: List<String>): Result<ChatSummary> {
    if (!ChatClient.isInitialized || !_isStreamActive.value) {
      return Result.failure(IllegalStateException("Stream Chat is not connected."))
    }
    val res = ChatClient.instance().channel(cid).addMembers(memberIds).await()
    return if (res.isSuccess) {
      Result.success(res.getOrThrow().toChatSummary(currentUserId))
    } else {
      Result.failure(IllegalStateException(res.errorOrNull()?.message ?: "Failed to add members"))
    }
  }

  suspend fun removeGroupMember(cid: String, memberId: String): Result<ChatSummary> {
    if (!ChatClient.isInitialized || !_isStreamActive.value) {
      return Result.failure(IllegalStateException("Stream Chat is not connected."))
    }
    val res = ChatClient.instance().channel(cid).removeMembers(listOf(memberId)).await()
    return if (res.isSuccess) {
      Result.success(res.getOrThrow().toChatSummary(currentUserId))
    } else {
      Result.failure(
        IllegalStateException(res.errorOrNull()?.message ?: "Failed to remove member")
      )
    }
  }

  suspend fun sendTextMessage(
    cid: String,
    text: String,
    replyToId: String? = null,
  ): Result<MessageItem> {
    if (!ChatClient.isInitialized || !_isStreamActive.value) {
      return Result.failure(IllegalStateException("Stream Chat is not connected."))
    }
    val channelClient = ChatClient.instance().channel(cid)
    val msg =
      Message(
        text = text,
        replyMessageId = replyToId,
      )
    val res = channelClient.sendMessage(msg).await()
    return if (res.isSuccess) {
      Result.success(res.getOrThrow().toMessageItem(cid, emptyList()))
    } else {
      Result.failure(
        IllegalStateException(res.errorOrNull()?.message ?: "Failed to send message")
      )
    }
  }

  suspend fun uploadAndSendMedia(
    cid: String,
    file: File,
    fileName: String,
    mimeType: String,
    messageType: String,
    caption: String = "",
    durationSec: Int = 0,
    replyToId: String? = null,
  ): Result<MessageItem> {
    if (!ChatClient.isInitialized || !_isStreamActive.value) {
      return Result.failure(IllegalStateException("Stream Chat is not connected."))
    }
    val channelClient = ChatClient.instance().channel(cid)

    val uploadedUrl =
      if (messageType == "image") {
        val upload = channelClient.sendImage(file).await()
        if (!upload.isSuccess) {
          return Result.failure(
            IllegalStateException(upload.errorOrNull()?.message ?: "Image upload failed")
          )
        }
        upload.getOrThrow().file
      } else {
        val upload = channelClient.sendFile(file).await()
        if (!upload.isSuccess) {
          return Result.failure(
            IllegalStateException(upload.errorOrNull()?.message ?: "File upload failed")
          )
        }
        upload.getOrThrow().file
      }

    val attachmentType =
      when (messageType) {
        "image" -> "image"
        "video" -> "video"
        "voice" -> "audio"
        else -> "file"
      }

    val attachment =
      Attachment(
        type = attachmentType,
        name = fileName.ifBlank { file.name },
        title = fileName.ifBlank { file.name },
        fileSize = file.length().toInt(),
        mimeType = mimeType,
        assetUrl = uploadedUrl,
        imageUrl = if (messageType == "image") uploadedUrl else null,
        extraData =
          if (durationSec > 0) mutableMapOf("durationSec" to durationSec) else mutableMapOf(),
      )

    val message =
      Message(
        text = caption,
        attachments = mutableListOf(attachment),
        replyMessageId = replyToId,
      )

    val sendRes = channelClient.sendMessage(message).await()
    return if (sendRes.isSuccess) {
      Result.success(sendRes.getOrThrow().toMessageItem(cid, emptyList()))
    } else {
      Result.failure(
        IllegalStateException(sendRes.errorOrNull()?.message ?: "Failed to send attachment")
      )
    }
  }

  suspend fun editMessage(
    cid: String,
    messageId: String,
    newText: String,
  ): Result<MessageItem> {
    if (!ChatClient.isInitialized || !_isStreamActive.value) {
      return Result.failure(IllegalStateException("Stream Chat is not connected."))
    }
    val client = ChatClient.instance()
    val existing = _activeChannelMessages.value[cid]?.firstOrNull { it.id == messageId }
    val msg =
      Message(
        id = messageId,
        cid = cid,
        text = newText,
        user = client.getCurrentUser() ?: User(id = currentUserId),
        type = "regular",
        attachments =
          if (!existing?.mediaUrl.isNullOrBlank()) {
            mutableListOf(
              Attachment(
                type = existing?.type ?: "file",
                assetUrl = existing?.mediaUrl,
                imageUrl = if (existing?.type == "image") existing.mediaUrl else null,
                name = existing?.fileName,
              )
            )
          } else {
            mutableListOf()
          },
      )
    val res = client.updateMessage(msg).await()
    return if (res.isSuccess) {
      Result.success(res.getOrThrow().toMessageItem(cid, emptyList()))
    } else {
      Result.failure(IllegalStateException(res.errorOrNull()?.message ?: "Failed to edit message"))
    }
  }

  suspend fun deleteMessage(messageId: String, forEveryone: Boolean): Result<MessageItem> {
    if (!ChatClient.isInitialized || !_isStreamActive.value) {
      return Result.failure(IllegalStateException("Stream Chat is not connected."))
    }
    val client = ChatClient.instance()
    val res = client.deleteMessage(messageId, hard = forEveryone).await()
    return if (res.isSuccess) {
      Result.success(res.getOrThrow().toMessageItem("", emptyList()))
    } else {
      Result.failure(
        IllegalStateException(res.errorOrNull()?.message ?: "Failed to delete message")
      )
    }
  }

  suspend fun reactToMessage(cid: String, messageId: String, emoji: String): Result<MessageItem> {
    if (!ChatClient.isInitialized || !_isStreamActive.value) {
      return Result.failure(IllegalStateException("Stream Chat is not connected."))
    }
    val client = ChatClient.instance()
    val currentMessages = _activeChannelMessages.value[cid].orEmpty()
    val target = currentMessages.firstOrNull { it.id == messageId }
    val alreadyReacted =
      target?.reactions?.any { it.userId == currentUserId && it.emoji == emoji } == true

    val res =
      if (alreadyReacted) {
        client.deleteReaction(messageId = messageId, reactionType = emoji, cid = cid).await()
      } else {
        client.sendReaction(
          reaction = Reaction(messageId = messageId, type = emoji),
          enforceUnique = false,
          cid = cid,
        ).await()
      }

    return if (res.isSuccess) {
      val nextReactions =
        if (alreadyReacted) {
          target?.reactions.orEmpty().filterNot { it.userId == currentUserId && it.emoji == emoji }
        } else {
          target?.reactions.orEmpty() + ReactionItem(userId = currentUserId, emoji = emoji)
        }
      val updatedItem =
        (target ?: MessageItem(id = messageId, chatId = cid, senderId = currentUserId, senderName = ""))
          .copy(reactions = nextReactions)
      Result.success(updatedItem)
    } else {
      Result.failure(IllegalStateException(res.errorOrNull()?.message ?: "Reaction failed"))
    }
  }

  suspend fun markChatRead(cid: String) {
    if (!ChatClient.isInitialized || !_isStreamActive.value) return
    ChatClient.instance().channel(cid).markRead().await()
  }

  suspend fun sendTyping(cid: String, isTyping: Boolean) {
    if (!ChatClient.isInitialized || !_isStreamActive.value) return
    val channelClient = ChatClient.instance().channel(cid)
    if (isTyping) {
      channelClient.keystroke().await()
    } else {
      channelClient.stopTyping().await()
    }
  }

  suspend fun searchMessages(query: String): Result<List<MessageItem>> {
    if (!ChatClient.isInitialized || !_isStreamActive.value) {
      return Result.failure(IllegalStateException("Stream Chat is not connected."))
    }
    val res =
      ChatClient.instance()
        .searchMessages(
          channelFilter = Filters.`in`("members", listOf(currentUserId)),
          messageFilter = Filters.autocomplete("text", query.trim()),
          offset = 0,
          limit = 30,
        )
        .await()
    return if (res.isSuccess) {
      val mapped =
        res.getOrThrow().messages.map { msg -> msg.toMessageItem(msg.cid, emptyList()) }
      Result.success(mapped)
    } else {
      Result.failure(IllegalStateException(res.errorOrNull()?.message ?: "Message search failed"))
    }
  }

  suspend fun disconnect() {
    connectionJob?.cancel()
    channelsJob?.cancel()
    activeWatchJob?.cancel()
    _isConnected.value = false
    _isStreamActive.value = false
    _channels.value = emptyList()
    _activeChannelMessages.value = emptyMap()
    _activeChannelTyping.value = emptyMap()
    currentUserId = ""
    if (ChatClient.isInitialized) {
      ChatClient.instance().disconnect(flushPersistence = false).await()
    }
  }

  private fun Channel.toChatSummary(myUserId: String): ChatSummary {
    val participantsList = members.map { it.user.toUserSummary() }
    val explicitGroup = (extraData["isGroup"] as? Boolean) == true
    val isGroupChannel = explicitGroup || name.isNotBlank() || participantsList.size > 2
    val adminsList =
      members
        .filter {
          it.channelRole == "channel_moderator" ||
            it.channelRole == "owner" ||
            it.channelRole == "admin" ||
            it.user.role == "admin"
        }
        .map { it.user.id }
        .ifEmpty { listOfNotNull(createdBy?.id) }
        .distinct()

    val lastMsg = messages.lastOrNull()
    val preview =
      lastMsg?.let { lm ->
        val att = lm.attachments.firstOrNull()
        val msgType = resolveAttachmentMessageType(att)
        LastMessagePreview(
          id = lm.id,
          type = msgType,
          text =
            when {
              lm.deletedAt != null || lm.type == "deleted" -> "This message was deleted"
              lm.text.isNotBlank() -> lm.text
              msgType == "image" -> "Photo"
              msgType == "video" -> "Video"
              msgType == "voice" -> "Voice message"
              msgType == "document" -> att?.name ?: "Document"
              else -> ""
            },
          senderId = lm.user.id,
          senderName = lm.user.name.ifBlank { lm.user.id },
          createdAt = formatDateIso(lm.createdAt),
          deletedForEveryone = lm.deletedAt != null || lm.type == "deleted",
        )
      }

    return ChatSummary(
      id = cid,
      type = if (isGroupChannel) "group" else "private",
      name = name,
      description = (extraData["description"] as? String).orEmpty(),
      avatarUrl = image,
      participants = participantsList,
      admins = adminsList,
      createdBy = createdBy?.id.orEmpty(),
      unreadCount = unreadCount ?: 0,
      updatedAt = formatDateIso(lastMessageAt ?: updatedAt ?: createdAt),
      lastMessage = preview,
    )
  }

  private fun Message.toMessageItem(
    cidOverride: String,
    reads: List<ChannelUserRead>,
    memberIds: List<String> = emptyList(),
  ): MessageItem {
    val att = attachments.firstOrNull()
    val msgType = resolveAttachmentMessageType(att)
    val media = att?.imageUrl ?: att?.assetUrl ?: att?.titleLink ?: att?.thumbUrl ?: ""
    val isDeleted = deletedAt != null || type == "deleted"
    val isEdited =
      !isDeleted &&
        updatedAt != null &&
        createdAt != null &&
        (updatedAt!!.time - createdAt!!.time) > 1500L

    val mergedReactions =
      (ownReactions + latestReactions)
        .distinctBy { "${it.userId}:${it.type}" }
        .map { ReactionItem(userId = it.userId, emoji = it.type) }

    val readUserIds =
      if (createdAt == null) {
        emptyList()
      } else {
        reads
          .filter { r ->
            r.user.id != user.id &&
              r.lastRead != null &&
              !r.lastRead!!.before(createdAt!!)
          }
          .map { it.user.id }
      }

    val deliveredIds =
      if (syncStatus == SyncStatus.COMPLETED || id.isNotBlank()) {
        memberIds.filter { it != user.id }
      } else {
        emptyList()
      }

    val replyPreview =
      replyTo?.let { rp ->
        val rpAtt = rp.attachments.firstOrNull()
        ReplyPreview(
          id = rp.id,
          text = rp.text,
          senderName = rp.user.name.ifBlank { rp.user.id },
          type = resolveAttachmentMessageType(rpAtt),
        )
      }

    return MessageItem(
      id = id,
      chatId = cidOverride.ifBlank { cid },
      senderId = user.id,
      senderName = user.name.ifBlank { user.id },
      senderAvatar = user.image,
      type = msgType,
      text = if (isDeleted) "" else text,
      mediaUrl = if (isDeleted) "" else media,
      fileName = if (isDeleted) "" else (att?.name ?: att?.title ?: ""),
      fileSize = att?.fileSize?.toLong() ?: 0L,
      mimeType = att?.mimeType.orEmpty(),
      durationSec = (att?.extraData?.get("durationSec") as? Number)?.toInt() ?: 0,
      replyTo = replyPreview,
      reactions = mergedReactions,
      edited = isEdited,
      deletedForEveryone = isDeleted,
      deliveredTo = deliveredIds,
      readBy = readUserIds,
      createdAt = formatDateIso(createdAt),
    )
  }

  private fun resolveAttachmentMessageType(att: Attachment?): String {
    if (att == null) return "text"
    val mime = att.mimeType.orEmpty().lowercase(Locale.US)
    val t = att.type.orEmpty().lowercase(Locale.US)
    return when {
      t == "image" || mime.startsWith("image/") -> "image"
      t == "video" || mime.startsWith("video/") -> "video"
      t == "audio" || t == "voicerecording" || mime.startsWith("audio/") -> "voice"
      else -> "document"
    }
  }

  private fun User.toUserSummary(): UserSummary {
    val usernameVal = (extraData["username"] as? String).orEmpty().ifBlank { id }
    val phoneVal = (extraData["phoneNumber"] as? String).orEmpty()
    return UserSummary(
      id = id,
      username = usernameVal,
      phoneNumber = phoneVal,
      profileName = name.ifBlank { usernameVal },
      avatarUrl = image,
      isOnline = online,
      lastSeen = formatDateIso(lastActive),
    )
  }

  private fun formatDateIso(date: Date?): String {
    if (date == null) return ""
    val sdf =
      SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
      }
    return sdf.format(date)
  }
}
