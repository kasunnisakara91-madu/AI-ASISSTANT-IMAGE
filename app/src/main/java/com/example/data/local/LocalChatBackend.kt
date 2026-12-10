package com.example.data.local

import android.content.Context
import android.net.Uri
import com.example.data.model.CallLogItem
import com.example.data.model.ChatSummary
import com.example.data.model.ContactItem
import com.example.data.model.FullUser
import com.example.data.model.LastMessagePreview
import com.example.data.model.MessageItem
import com.example.data.model.ReactionItem
import com.example.data.model.ReplyPreview
import com.example.data.model.StatusItem
import com.example.data.model.UploadedFileInfo
import com.example.data.model.UserSettings
import com.example.data.model.UserSummary
import com.example.data.remote.AuthResult
import com.example.data.remote.JsonParsers
import com.example.data.remote.UserProfileResponse
import com.example.media.DeviceContactsHelper
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class LocalChatBackend(
  private val context: Context,
  private val dao: LocalModeDao,
) {

  private fun nowIso(offsetMs: Long = 0L): String {
    val sdf =
      SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
      }
    return sdf.format(Date(System.currentTimeMillis() + offsetMs))
  }

  private fun normalizeUsername(raw: String): String = raw.trim().lowercase(Locale.US)

  private fun normalizePhone(raw: String): String =
    DeviceContactsHelper.normalizePhoneNumber(raw)

  private fun hashPassword(password: String): String {
    val saltBytes = ByteArray(16)
    SecureRandom().nextBytes(saltBytes)
    val saltHex = saltBytes.joinToString("") { "%02x".format(it) }
    val digest = sha256("$saltHex:$password")
    return "$saltHex$$digest"
  }

  private fun verifyPassword(password: String, stored: String): Boolean {
    val parts = stored.split("$", limit = 2)
    if (parts.size != 2) return false
    val expected = sha256("${parts[0]}:$password")
    return MessageDigest.isEqual(expected.toByteArray(), parts[1].toByteArray())
  }

  private fun sha256(input: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
  }

  private fun parseStringList(json: String): List<String> {
    if (json.isBlank()) return emptyList()
    return try {
      val arr = JSONArray(json)
      buildList {
        for (i in 0 until arr.length()) {
          val v = arr.optString(i, "")
          if (v.isNotBlank()) add(v)
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun parseSettings(json: String): UserSettings {
    if (json.isBlank()) return UserSettings()
    return try {
      JsonParsers.parseUserSettings(JSONObject(json))
    } catch (_: Exception) {
      UserSettings()
    }
  }

  private fun serializeSettings(s: UserSettings): String =
    JSONObject()
      .apply {
        put("darkMode", s.darkMode)
        put(
          "notifications",
          JSONObject().apply {
            put("messages", s.notifications.messages)
            put("groups", s.notifications.groups)
            put("calls", s.notifications.calls)
            put("sound", s.notifications.sound)
          },
        )
        put(
          "privacy",
          JSONObject().apply {
            put("lastSeen", s.privacy.lastSeen)
            put("profilePhoto", s.privacy.profilePhoto)
            put("readReceipts", s.privacy.readReceipts)
          },
        )
      }
      .toString()

  private fun LocalUserEntity.toSummary(isOnline: Boolean = true): UserSummary {
    val isRegistered = passwordHash.isNotBlank()
    return UserSummary(
      id = id,
      username = username,
      phoneNumber = phoneNumber,
      profileName = profileName,
      bio = bio,
      avatarUrl = avatarUrl,
      isOnline = isOnline && isRegistered,
      lastSeen = if (isRegistered) lastSeenIso.ifBlank { null } else null,
    )
  }

  private fun LocalUserEntity.toFullUser(): FullUser =
    FullUser(
      summary = toSummary(isOnline = true),
      settings = parseSettings(settingsJson),
      blockedUsers = parseStringList(blockedUsersJson),
    )

  suspend fun register(
    username: String,
    password: String,
    confirmPassword: String,
    phoneNumber: String,
    profileName: String,
  ): Result<AuthResult> =
    withContext(Dispatchers.IO) {
      val cleanUser = normalizeUsername(username)
      val cleanPhone = normalizePhone(phoneNumber)
      val cleanName = profileName.trim()

      if (!Regex("^[a-z0-9_]{3,24}$").matches(cleanUser)) {
        return@withContext Result.failure(
          IllegalArgumentException("Username must be 3–24 characters using letters, numbers, or _.")
        )
      }
      if (password.length < 6) {
        return@withContext Result.failure(
          IllegalArgumentException("Password must be at least 6 characters.")
        )
      }
      if (confirmPassword.isNotBlank() && password != confirmPassword) {
        return@withContext Result.failure(
          IllegalArgumentException("Password and Confirm Password do not match.")
        )
      }
      if (cleanPhone.isBlank()) {
        return@withContext Result.failure(
          IllegalArgumentException("Please enter a valid WhatsApp phone number (e.g. +94771234567).")
        )
      }
      if (cleanName.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("Profile name is required."))
      }

      val existingByUsername = dao.findUserByUsername(cleanUser)
      if (existingByUsername != null && existingByUsername.passwordHash.isNotBlank()) {
        return@withContext Result.failure(IllegalStateException("Username is already registered on this device."))
      }
      val existingByPhone = dao.findUserByPhone(cleanPhone)
      if (existingByPhone != null && existingByPhone.passwordHash.isNotBlank()) {
        return@withContext Result.failure(IllegalStateException("WhatsApp phone number is already registered on this device."))
      }

      val now = nowIso()
      val upgradedId = existingByPhone?.takeIf { it.passwordHash.isBlank() }?.id
      val entity =
        LocalUserEntity(
          id = upgradedId ?: "local_${UUID.randomUUID()}",
          username = cleanUser,
          passwordHash = hashPassword(password),
          phoneNumber = cleanPhone,
          profileName = cleanName,
          bio = existingByPhone?.bio?.takeIf { it != "WhatsApp / Phone Contact" } ?: "",
          settingsJson = serializeSettings(UserSettings()),
          lastSeenIso = now,
          createdAtIso = existingByPhone?.createdAtIso ?: now,
        )
      dao.upsertUser(entity)
      Result.success(AuthResult(token = "local_token_${entity.id}", user = entity.toFullUser()))
    }

  suspend fun login(username: String, password: String): Result<AuthResult> =
    withContext(Dispatchers.IO) {
      val cleanUser = normalizeUsername(username)
      val user =
        dao.findUserByUsername(cleanUser)?.takeIf { it.passwordHash.isNotBlank() }
          ?: return@withContext Result.failure(
            IllegalStateException("Invalid username or password. Register first if you are new.")
          )
      if (!verifyPassword(password, user.passwordHash)) {
        return@withContext Result.failure(IllegalStateException("Invalid username or password."))
      }
      val updated = user.copy(lastSeenIso = nowIso())
      dao.upsertUser(updated)
      Result.success(AuthResult(token = "local_token_${updated.id}", user = updated.toFullUser()))
    }

  suspend fun getMe(userId: String): Result<FullUser> =
    withContext(Dispatchers.IO) {
      val user =
        dao.findUserById(userId)
          ?: return@withContext Result.failure(IllegalStateException("Local account not found."))
      Result.success(user.toFullUser())
    }

  suspend fun changePassword(
    userId: String,
    currentPassword: String,
    newPassword: String,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      val user =
        dao.findUserById(userId)
          ?: return@withContext Result.failure(IllegalStateException("User not found."))
      if (!verifyPassword(currentPassword, user.passwordHash)) {
        return@withContext Result.failure(IllegalStateException("Current password is incorrect."))
      }
      if (newPassword.length < 6) {
        return@withContext Result.failure(
          IllegalArgumentException("New password must be at least 6 characters.")
        )
      }
      dao.upsertUser(user.copy(passwordHash = hashPassword(newPassword)))
      Result.success("Password updated successfully.")
    }

  suspend fun searchUsers(currentUserId: String, query: String): Result<List<UserSummary>> =
    withContext(Dispatchers.IO) {
      val q = query.trim()
      if (q.isBlank()) return@withContext Result.success(emptyList())
      val normPhone = normalizePhone(q)
      val digits = q.replace(Regex("\\D"), "")
      val matches =
        dao.getAllOtherUsers(currentUserId).filter { u ->
          u.username.contains(q, ignoreCase = true) ||
            u.profileName.contains(q, ignoreCase = true) ||
            u.phoneNumber.contains(q, ignoreCase = true) ||
            (normPhone.isNotBlank() && u.phoneNumber == normPhone) ||
            (digits.length >= 4 && u.phoneNumber.contains(digits.takeLast(9)))
        }
      Result.success(matches.map { it.toSummary(isOnline = true) })
    }

  suspend fun getUserProfile(currentUserId: String, targetUserId: String): Result<UserProfileResponse> =
    withContext(Dispatchers.IO) {
      val me = dao.findUserById(currentUserId)
      val target =
        dao.findUserById(targetUserId)
          ?: return@withContext Result.failure(IllegalStateException("User not found."))
      val blockedByMe = parseStringList(me?.blockedUsersJson.orEmpty()).contains(targetUserId)
      Result.success(
        UserProfileResponse(user = target.toSummary(isOnline = true), isBlockedByMe = blockedByMe)
      )
    }

  suspend fun updateProfile(
    userId: String,
    profileName: String,
    bio: String,
    phoneNumber: String,
    avatarUrl: String?,
  ): Result<FullUser> =
    withContext(Dispatchers.IO) {
      val user =
        dao.findUserById(userId)
          ?: return@withContext Result.failure(IllegalStateException("User not found."))
      val cleanPhone =
        if (phoneNumber.isNotBlank()) {
          normalizePhone(phoneNumber).ifBlank {
            return@withContext Result.failure(IllegalArgumentException("Invalid WhatsApp phone number."))
          }
        } else {
          user.phoneNumber
        }
      val existingPhone = dao.findUserByPhone(cleanPhone)
      if (existingPhone != null && existingPhone.id != userId) {
        return@withContext Result.failure(IllegalStateException("Phone number is already used by another account."))
      }
      val updated =
        user.copy(
          profileName = profileName.trim().ifBlank { user.profileName },
          bio = bio.trim().take(180),
          phoneNumber = cleanPhone,
          avatarUrl = avatarUrl ?: user.avatarUrl,
        )
      dao.upsertUser(updated)
      Result.success(updated.toFullUser())
    }

  suspend fun updateSettings(userId: String, settings: UserSettings): Result<UserSettings> =
    withContext(Dispatchers.IO) {
      val user =
        dao.findUserById(userId)
          ?: return@withContext Result.failure(IllegalStateException("User not found."))
      dao.upsertUser(user.copy(settingsJson = serializeSettings(settings)))
      Result.success(settings)
    }

  suspend fun getBlockedUsers(userId: String): Result<List<UserSummary>> =
    withContext(Dispatchers.IO) {
      val user = dao.findUserById(userId) ?: return@withContext Result.success(emptyList())
      val ids = parseStringList(user.blockedUsersJson)
      if (ids.isEmpty()) return@withContext Result.success(emptyList())
      Result.success(dao.findUsersByIds(ids).map { it.toSummary(isOnline = false) })
    }

  suspend fun blockUser(userId: String, targetId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val user =
        dao.findUserById(userId)
          ?: return@withContext Result.failure(IllegalStateException("User not found."))
      val next = (parseStringList(user.blockedUsersJson) + targetId).distinct()
      dao.upsertUser(user.copy(blockedUsersJson = JSONArray(next).toString()))
      Result.success(Unit)
    }

  suspend fun unblockUser(userId: String, targetId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val user =
        dao.findUserById(userId)
          ?: return@withContext Result.failure(IllegalStateException("User not found."))
      val next = parseStringList(user.blockedUsersJson).filterNot { it == targetId }
      dao.upsertUser(user.copy(blockedUsersJson = JSONArray(next).toString()))
      Result.success(Unit)
    }

  suspend fun getContacts(ownerId: String): Result<List<ContactItem>> =
    withContext(Dispatchers.IO) {
      val list = dao.getContactsForOwner(ownerId)
      val items =
        list.mapNotNull { c ->
          val u = dao.findUserById(c.contactUserId) ?: return@mapNotNull null
          ContactItem(
            id = c.id,
            nickname = c.nickname,
            user = u.toSummary(isOnline = true),
            createdAt = c.createdAtIso,
          )
        }
      Result.success(items)
    }

  suspend fun addContact(
    ownerId: String,
    userId: String?,
    phoneNumber: String?,
    username: String?,
    nickname: String,
  ): Result<ContactItem> =
    withContext(Dispatchers.IO) {
      val normalizedPhone = phoneNumber?.let { normalizePhone(it) }.orEmpty()
      val cleanUsername = username?.trim().orEmpty()
      var target =
        when {
          !userId.isNullOrBlank() -> dao.findUserById(userId)
          normalizedPhone.isNotBlank() -> dao.findUserByPhone(normalizedPhone)
          cleanUsername.isNotBlank() -> dao.findUserByUsername(normalizeUsername(cleanUsername))
          else -> null
        }

      if (target == null && normalizedPhone.isNotBlank()) {
        val now = nowIso()
        val display = nickname.trim().ifBlank { normalizedPhone }
        val handle =
          "wa_${normalizedPhone.removePrefix("+")}".take(24)
        val created =
          LocalUserEntity(
            id = "ext_${UUID.randomUUID()}",
            username = handle,
            passwordHash = "",
            phoneNumber = normalizedPhone,
            profileName = display,
            bio = "WhatsApp / Phone Contact",
            settingsJson = serializeSettings(UserSettings()),
            lastSeenIso = now,
            createdAtIso = now,
          )
        dao.upsertUser(created)
        target = created
      }

      if (target == null) {
        return@withContext Result.failure(
          IllegalStateException("Enter a valid WhatsApp phone number (e.g. 0771234567 or +94771234567) or an existing username.")
        )
      }

      if (target.id == ownerId) {
        return@withContext Result.failure(IllegalArgumentException("You cannot add yourself as a contact."))
      }

      val existing = dao.findContact(ownerId, target.id)
      val entity =
        LocalContactEntity(
          id = existing?.id ?: "contact_${UUID.randomUUID()}",
          ownerId = ownerId,
          contactUserId = target.id,
          nickname = nickname.trim(),
          createdAtIso = existing?.createdAtIso ?: nowIso(),
        )
      dao.upsertContact(entity)
      Result.success(
        ContactItem(
          id = entity.id,
          nickname = entity.nickname,
          user = target.toSummary(isOnline = true),
          createdAt = entity.createdAtIso,
        )
      )
    }

  suspend fun openChatByPhoneNumber(
    ownerId: String,
    displayName: String,
    phoneNumber: String,
  ): Result<ChatSummary> =
    withContext(Dispatchers.IO) {
      val contactRes =
        addContact(
          ownerId = ownerId,
          userId = null,
          phoneNumber = phoneNumber,
          username = null,
          nickname = displayName,
        )
      val contact = contactRes.getOrElse { return@withContext Result.failure(it) }
      openPrivateChat(ownerId, contact.user.id)
    }

  suspend fun removeContact(ownerId: String, contactIdOrUserId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      dao.deleteContact(ownerId, contactIdOrUserId)
      Result.success(Unit)
    }

  private suspend fun serializeChat(chat: LocalChatEntity, currentUserId: String): ChatSummary {
    val participantIds = parseStringList(chat.participantIdsJson)
    val participants = dao.findUsersByIds(participantIds).map { it.toSummary(isOnline = true) }
    val lmEntity = dao.getLastMessageForChat(chat.id)
    val lmSender = lmEntity?.let { dao.findUserById(it.senderId) }
    val allMessages = dao.getMessagesForChat(chat.id)
    val unread =
      allMessages.count { m ->
        m.senderId != currentUserId &&
          !parseStringList(m.readByJson).contains(currentUserId) &&
          !parseStringList(m.deletedForJson).contains(currentUserId)
      }

    return ChatSummary(
      id = chat.id,
      type = chat.type,
      name = chat.name,
      description = chat.description,
      avatarUrl = chat.avatarUrl,
      participants = participants,
      admins = parseStringList(chat.adminIdsJson),
      createdBy = chat.createdBy,
      unreadCount = unread,
      updatedAt = chat.updatedAtIso,
      lastMessage =
        lmEntity?.let {
          LastMessagePreview(
            id = it.id,
            type = it.type,
            text = if (it.deletedForEveryone) "This message was deleted" else it.text,
            senderId = it.senderId,
            senderName = lmSender?.profileName.orEmpty(),
            createdAt = it.createdAtIso,
            deletedForEveryone = it.deletedForEveryone,
          )
        },
    )
  }

  suspend fun getChats(userId: String): Result<List<ChatSummary>> =
    withContext(Dispatchers.IO) {
      val chats =
        dao.getAllLocalChats().filter { parseStringList(it.participantIdsJson).contains(userId) }
      Result.success(chats.map { serializeChat(it, userId) })
    }

  suspend fun openPrivateChat(userId: String, targetUserId: String): Result<ChatSummary> =
    withContext(Dispatchers.IO) {
      val existing =
        dao.getAllLocalChats().firstOrNull { chat ->
          val ids = parseStringList(chat.participantIdsJson)
          chat.type == "private" && ids.size == 2 && ids.contains(userId) && ids.contains(targetUserId)
        }
      val chat =
        existing
          ?: LocalChatEntity(
            id = "chat_${UUID.randomUUID()}",
            type = "private",
            participantIdsJson = JSONArray(listOf(userId, targetUserId)).toString(),
            createdBy = userId,
            updatedAtIso = nowIso(),
          ).also { dao.upsertChat(it) }
      Result.success(serializeChat(chat, userId))
    }

  suspend fun createGroup(
    userId: String,
    name: String,
    description: String,
    avatarUrl: String,
    memberIds: List<String>,
  ): Result<ChatSummary> =
    withContext(Dispatchers.IO) {
      val members = (listOf(userId) + memberIds).distinct()
      val chat =
        LocalChatEntity(
          id = "group_${UUID.randomUUID()}",
          type = "group",
          name = name.trim(),
          description = description.trim(),
          avatarUrl = avatarUrl,
          participantIdsJson = JSONArray(members).toString(),
          adminIdsJson = JSONArray(listOf(userId)).toString(),
          createdBy = userId,
          updatedAtIso = nowIso(),
        )
      dao.upsertChat(chat)
      Result.success(serializeChat(chat, userId))
    }

  suspend fun updateGroup(
    userId: String,
    chatId: String,
    name: String?,
    description: String?,
    avatarUrl: String?,
  ): Result<ChatSummary> =
    withContext(Dispatchers.IO) {
      val chat =
        dao.getChatById(chatId)
          ?: return@withContext Result.failure(IllegalStateException("Group not found."))
      if (!parseStringList(chat.adminIdsJson).contains(userId)) {
        return@withContext Result.failure(IllegalStateException("Only group admins can edit group details."))
      }
      val updated =
        chat.copy(
          name = name?.trim()?.takeIf { it.isNotBlank() } ?: chat.name,
          description = description?.trim() ?: chat.description,
          avatarUrl = avatarUrl ?: chat.avatarUrl,
        )
      dao.upsertChat(updated)
      Result.success(serializeChat(updated, userId))
    }

  suspend fun addGroupMembers(
    userId: String,
    chatId: String,
    memberIds: List<String>,
  ): Result<ChatSummary> =
    withContext(Dispatchers.IO) {
      val chat =
        dao.getChatById(chatId)
          ?: return@withContext Result.failure(IllegalStateException("Group not found."))
      if (!parseStringList(chat.adminIdsJson).contains(userId)) {
        return@withContext Result.failure(IllegalStateException("Only group admins can add members."))
      }
      val nextMembers = (parseStringList(chat.participantIdsJson) + memberIds).distinct()
      val updated = chat.copy(participantIdsJson = JSONArray(nextMembers).toString())
      dao.upsertChat(updated)
      Result.success(serializeChat(updated, userId))
    }

  suspend fun removeGroupMember(
    userId: String,
    chatId: String,
    memberId: String,
  ): Result<ChatSummary> =
    withContext(Dispatchers.IO) {
      val chat =
        dao.getChatById(chatId)
          ?: return@withContext Result.failure(IllegalStateException("Group not found."))
      val admins = parseStringList(chat.adminIdsJson)
      if (memberId != userId && !admins.contains(userId)) {
        return@withContext Result.failure(IllegalStateException("Only group admins can remove members."))
      }
      val nextMembers = parseStringList(chat.participantIdsJson).filterNot { it == memberId }
      var nextAdmins = admins.filterNot { it == memberId }
      if (nextAdmins.isEmpty() && nextMembers.isNotEmpty()) nextAdmins = listOf(nextMembers.first())
      val updated =
        chat.copy(
          participantIdsJson = JSONArray(nextMembers).toString(),
          adminIdsJson = JSONArray(nextAdmins).toString(),
        )
      dao.upsertChat(updated)
      Result.success(serializeChat(updated, userId))
    }

  suspend fun setGroupAdmin(
    userId: String,
    chatId: String,
    targetId: String,
    makeAdmin: Boolean,
  ): Result<ChatSummary> =
    withContext(Dispatchers.IO) {
      val chat =
        dao.getChatById(chatId)
          ?: return@withContext Result.failure(IllegalStateException("Group not found."))
      val admins = parseStringList(chat.adminIdsJson)
      if (!admins.contains(userId)) {
        return@withContext Result.failure(IllegalStateException("Only group admins can manage admins."))
      }
      val nextAdmins =
        if (makeAdmin) (admins + targetId).distinct()
        else admins.filterNot { it == targetId }.ifEmpty { listOf(userId) }
      val updated = chat.copy(adminIdsJson = JSONArray(nextAdmins).toString())
      dao.upsertChat(updated)
      Result.success(serializeChat(updated, userId))
    }

  private suspend fun serializeMessage(msg: LocalMessageEntity): MessageItem {
    val sender = dao.findUserById(msg.senderId)
    val replyEntity = msg.replyToId?.let { dao.getMessageById(it) }
    val replySender = replyEntity?.let { dao.findUserById(it.senderId) }
    val reactions =
      try {
        val arr = JSONArray(msg.reactionsJson)
        buildList {
          for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            add(ReactionItem(r.optString("userId"), r.optString("emoji")))
          }
        }
      } catch (_: Exception) {
        emptyList()
      }

    return MessageItem(
      id = msg.id,
      chatId = msg.chatId,
      senderId = msg.senderId,
      senderName = sender?.profileName.orEmpty(),
      senderAvatar = sender?.avatarUrl.orEmpty(),
      type = msg.type,
      text = if (msg.deletedForEveryone) "This message was deleted" else msg.text,
      mediaUrl = if (msg.deletedForEveryone) "" else msg.mediaUrl,
      fileName = if (msg.deletedForEveryone) "" else msg.fileName,
      fileSize = msg.fileSize,
      mimeType = msg.mimeType,
      durationSec = msg.durationSec,
      replyTo =
        replyEntity?.let {
          ReplyPreview(
            id = it.id,
            text = if (it.deletedForEveryone) "This message was deleted" else it.text.ifBlank { it.type },
            senderName = replySender?.profileName.orEmpty(),
            type = it.type,
          )
        },
      reactions = reactions,
      edited = msg.edited,
      deletedForEveryone = msg.deletedForEveryone,
      deliveredTo = parseStringList(msg.deliveredToJson),
      readBy = parseStringList(msg.readByJson),
      createdAt = msg.createdAtIso,
    )
  }

  suspend fun getMessages(userId: String, chatId: String, query: String): Result<List<MessageItem>> =
    withContext(Dispatchers.IO) {
      val list =
        dao.getMessagesForChat(chatId).filter { msg ->
          !parseStringList(msg.deletedForJson).contains(userId) &&
            (query.isBlank() ||
              msg.text.contains(query, ignoreCase = true) ||
              msg.fileName.contains(query, ignoreCase = true))
        }
      Result.success(list.map { serializeMessage(it) })
    }

  suspend fun searchAllMessages(userId: String, query: String): Result<List<MessageItem>> =
    withContext(Dispatchers.IO) {
      if (query.isBlank()) return@withContext Result.success(emptyList())
      val myChatIds =
        dao.getAllLocalChats()
          .filter { parseStringList(it.participantIdsJson).contains(userId) }
          .map { it.id }
          .toSet()
      val matches =
        dao.getRecentMessages().filter { msg ->
          myChatIds.contains(msg.chatId) &&
            !msg.deletedForEveryone &&
            !parseStringList(msg.deletedForJson).contains(userId) &&
            (msg.text.contains(query, ignoreCase = true) ||
              msg.fileName.contains(query, ignoreCase = true))
        }
      Result.success(matches.map { serializeMessage(it) })
    }

  suspend fun sendMessage(
    userId: String,
    chatId: String,
    type: String,
    text: String,
    mediaUrl: String,
    fileName: String,
    fileSize: Long,
    mimeType: String,
    durationSec: Int,
    replyToId: String?,
  ): Result<MessageItem> =
    withContext(Dispatchers.IO) {
      val chat =
        dao.getChatById(chatId)
          ?: return@withContext Result.failure(IllegalStateException("Chat not found."))
      val now = nowIso()
      val participants = parseStringList(chat.participantIdsJson)
      val entity =
        LocalMessageEntity(
          id = "msg_${UUID.randomUUID()}",
          chatId = chatId,
          senderId = userId,
          type = type,
          text = text.trim(),
          mediaUrl = mediaUrl,
          fileName = fileName,
          fileSize = fileSize,
          mimeType = mimeType,
          durationSec = durationSec,
          replyToId = replyToId,
          deliveredToJson = JSONArray(participants).toString(),
          readByJson = JSONArray(listOf(userId)).toString(),
          createdAtIso = now,
          createdAtEpoch = System.currentTimeMillis(),
        )
      dao.upsertMessage(entity)
      dao.upsertChat(chat.copy(updatedAtIso = now))
      Result.success(serializeMessage(entity))
    }

  suspend fun editMessage(userId: String, messageId: String, text: String): Result<MessageItem> =
    withContext(Dispatchers.IO) {
      val msg =
        dao.getMessageById(messageId)
          ?: return@withContext Result.failure(IllegalStateException("Message not found."))
      if (msg.senderId != userId) {
        return@withContext Result.failure(IllegalStateException("You can only edit your own messages."))
      }
      val updated = msg.copy(text = text.trim(), edited = true)
      dao.upsertMessage(updated)
      Result.success(serializeMessage(updated))
    }

  suspend fun deleteMessage(
    userId: String,
    messageId: String,
    forEveryone: Boolean,
  ): Result<MessageItem> =
    withContext(Dispatchers.IO) {
      val msg =
        dao.getMessageById(messageId)
          ?: return@withContext Result.failure(IllegalStateException("Message not found."))
      val updated =
        if (forEveryone) {
          msg.copy(deletedForEveryone = true, text = "", mediaUrl = "")
        } else {
          val deletedFor = (parseStringList(msg.deletedForJson) + userId).distinct()
          msg.copy(deletedForJson = JSONArray(deletedFor).toString())
        }
      dao.upsertMessage(updated)
      Result.success(serializeMessage(updated))
    }

  suspend fun reactToMessage(
    userId: String,
    messageId: String,
    emoji: String,
  ): Result<MessageItem> =
    withContext(Dispatchers.IO) {
      val msg =
        dao.getMessageById(messageId)
          ?: return@withContext Result.failure(IllegalStateException("Message not found."))
      val current =
        try {
          val arr = JSONArray(msg.reactionsJson)
          buildList {
            for (i in 0 until arr.length()) {
              val obj = arr.optJSONObject(i) ?: continue
              add(obj.optString("userId") to obj.optString("emoji"))
            }
          }.toMutableList()
        } catch (_: Exception) {
          mutableListOf()
        }

      val idx = current.indexOfFirst { it.first == userId }
      if (idx >= 0) {
        if (emoji.isBlank() || current[idx].second == emoji) {
          current.removeAt(idx)
        } else {
          current[idx] = userId to emoji
        }
      } else if (emoji.isNotBlank()) {
        current.add(userId to emoji)
      }

      val nextArr =
        JSONArray().apply {
          current.forEach { (uid, em) ->
            put(JSONObject().apply {
              put("userId", uid)
              put("emoji", em)
            })
          }
        }
      val updated = msg.copy(reactionsJson = nextArr.toString())
      dao.upsertMessage(updated)
      Result.success(serializeMessage(updated))
    }

  suspend fun markChatRead(userId: String, chatId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      dao.getMessagesForChat(chatId).forEach { msg ->
        if (msg.senderId != userId) {
          val readBy = parseStringList(msg.readByJson)
          if (!readBy.contains(userId)) {
            dao.upsertMessage(msg.copy(readByJson = JSONArray(readBy + userId).toString()))
          }
        }
      }
      Result.success(Unit)
    }

  suspend fun getStatuses(userId: String): Result<List<StatusItem>> =
    withContext(Dispatchers.IO) {
      val contacts = dao.getContactsForOwner(userId).map { it.contactUserId }.toSet()
      val visibleOwners = contacts + userId
      val statuses =
        dao.getActiveStatuses(System.currentTimeMillis()).filter { visibleOwners.contains(it.userId) }
      val items =
        statuses.mapNotNull { s ->
          val owner = dao.findUserById(s.userId) ?: return@mapNotNull null
          val viewers = parseStringList(s.viewerIdsJson)
          StatusItem(
            id = s.id,
            user = owner.toSummary(isOnline = true),
            type = s.type,
            text = s.text,
            backgroundColor = s.backgroundColor,
            mediaUrl = s.mediaUrl,
            caption = s.caption,
            viewCount = viewers.size,
            hasViewed = viewers.contains(userId) || s.userId == userId,
            createdAt = s.createdAtIso,
            expiresAt = s.expiresAtIso,
          )
        }
      Result.success(items)
    }

  suspend fun createTextStatus(
    userId: String,
    text: String,
    backgroundColor: String,
  ): Result<StatusItem> =
    withContext(Dispatchers.IO) {
      val owner =
        dao.findUserById(userId)
          ?: return@withContext Result.failure(IllegalStateException("User not found."))
      val now = nowIso()
      val expiresMs = 24 * 60 * 60 * 1000L
      val entity =
        LocalStatusEntity(
          id = "status_${UUID.randomUUID()}",
          userId = userId,
          type = "text",
          text = text.trim(),
          backgroundColor = backgroundColor,
          createdAtIso = now,
          expiresAtIso = nowIso(expiresMs),
          expiresAtEpoch = System.currentTimeMillis() + expiresMs,
        )
      dao.upsertStatus(entity)
      Result.success(
        StatusItem(
          id = entity.id,
          user = owner.toSummary(isOnline = true),
          type = entity.type,
          text = entity.text,
          backgroundColor = entity.backgroundColor,
          viewCount = 0,
          hasViewed = true,
          createdAt = entity.createdAtIso,
          expiresAt = entity.expiresAtIso,
        )
      )
    }

  suspend fun createImageStatus(
    userId: String,
    mediaUrl: String,
    caption: String,
  ): Result<StatusItem> =
    withContext(Dispatchers.IO) {
      val owner =
        dao.findUserById(userId)
          ?: return@withContext Result.failure(IllegalStateException("User not found."))
      val now = nowIso()
      val expiresMs = 24 * 60 * 60 * 1000L
      val entity =
        LocalStatusEntity(
          id = "status_${UUID.randomUUID()}",
          userId = userId,
          type = "image",
          mediaUrl = mediaUrl,
          caption = caption.trim(),
          createdAtIso = now,
          expiresAtIso = nowIso(expiresMs),
          expiresAtEpoch = System.currentTimeMillis() + expiresMs,
        )
      dao.upsertStatus(entity)
      Result.success(
        StatusItem(
          id = entity.id,
          user = owner.toSummary(isOnline = true),
          type = entity.type,
          mediaUrl = entity.mediaUrl,
          caption = entity.caption,
          viewCount = 0,
          hasViewed = true,
          createdAt = entity.createdAtIso,
          expiresAt = entity.expiresAtIso,
        )
      )
    }

  suspend fun markStatusViewed(userId: String, statusId: String): Result<Int> =
    withContext(Dispatchers.IO) {
      val status = dao.getStatusById(statusId) ?: return@withContext Result.success(0)
      val viewers = parseStringList(status.viewerIdsJson)
      val next =
        if (status.userId != userId && !viewers.contains(userId)) viewers + userId else viewers
      if (next.size != viewers.size) {
        dao.upsertStatus(status.copy(viewerIdsJson = JSONArray(next).toString()))
      }
      Result.success(next.size)
    }

  suspend fun deleteStatus(userId: String, statusId: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      dao.deleteStatus(statusId, userId)
      Result.success(Unit)
    }

  suspend fun getCallLogs(userId: String): Result<List<CallLogItem>> =
    withContext(Dispatchers.IO) {
      val logs = dao.getCallLogsForUser(userId)
      val items =
        logs.mapNotNull { log ->
          val caller = dao.findUserById(log.callerId)?.toSummary(isOnline = false) ?: return@mapNotNull null
          val receiver = dao.findUserById(log.receiverId)?.toSummary(isOnline = false) ?: return@mapNotNull null
          CallLogItem(
            id = log.id,
            caller = caller,
            receiver = receiver,
            direction = if (log.callerId == userId) "outgoing" else "incoming",
            callType = log.callType,
            status = log.status,
            startedAt = log.startedAtIso,
            endedAt = log.endedAtIso,
            durationSec = log.durationSec,
          )
        }
      Result.success(items)
    }

  suspend fun saveUploadedMediaLocally(
    sourceFile: File,
    fileName: String,
    mimeType: String,
  ): Result<UploadedFileInfo> =
    withContext(Dispatchers.IO) {
      try {
        val mediaDir = File(context.filesDir, "local_media").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "media.bin" }
        val dest = File(mediaDir, "${System.currentTimeMillis()}_$safeName")
        sourceFile.copyTo(dest, overwrite = true)
        Result.success(
          UploadedFileInfo(
            url = Uri.fromFile(dest).toString(),
            fileName = fileName,
            fileSize = dest.length(),
            mimeType = mimeType,
          )
        )
      } catch (e: Exception) {
        Result.failure(e)
      }
    }
}
