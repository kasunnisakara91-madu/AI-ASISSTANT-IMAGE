package com.example.data.remote

import com.example.data.model.CallLogItem
import com.example.data.model.ChatSummary
import com.example.data.model.ContactItem
import com.example.data.model.FullUser
import com.example.data.model.LastMessagePreview
import com.example.data.model.MessageItem
import com.example.data.model.NotificationSettings
import com.example.data.model.PrivacySettings
import com.example.data.model.ReactionItem
import com.example.data.model.ReplyPreview
import com.example.data.model.StatusItem
import com.example.data.model.UploadedFileInfo
import com.example.data.model.UserSettings
import com.example.data.model.UserSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray
import org.json.JSONObject

object JsonParsers {

  private val isoFormats =
    listOf(
      "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
      "yyyy-MM-dd'T'HH:mm:ss'Z'",
      "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
    )

  fun parseIsoToEpoch(iso: String?): Long {
    if (iso.isNullOrBlank() || iso == "null") return 0L
    for (pattern in isoFormats) {
      try {
        val sdf = SimpleDateFormat(pattern, Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = sdf.parse(iso)
        if (date != null) return date.time
      } catch (_: Exception) {
        // Try next format
      }
    }
    return 0L
  }

  fun formatShortTime(iso: String?): String {
    val epoch = parseIsoToEpoch(iso)
    if (epoch <= 0L) return ""
    val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
    return sdf.format(Date(epoch))
  }

  fun formatLastSeen(isOnline: Boolean, lastSeenIso: String?): String {
    if (isOnline) return "online"
    val epoch = parseIsoToEpoch(lastSeenIso)
    if (epoch <= 0L) return "last seen recently"
    val now = System.currentTimeMillis()
    val diffMin = (now - epoch) / 60_000L
    return when {
      diffMin < 1 -> "last seen just now"
      diffMin < 60 -> "last seen ${diffMin}m ago"
      diffMin < 1440 -> {
        val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
        "last seen today at ${sdf.format(Date(epoch))}"
      }
      else -> {
        val sdf = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
        "last seen ${sdf.format(Date(epoch))}"
      }
    }
  }

  fun formatChatListTime(iso: String?): String {
    val epoch = parseIsoToEpoch(iso)
    if (epoch <= 0L) return ""
    val now = System.currentTimeMillis()
    val diffHours = (now - epoch) / 3_600_000L
    val sdf =
      if (diffHours < 24) {
        SimpleDateFormat("h:mm a", Locale.getDefault())
      } else {
        SimpleDateFormat("MMM d", Locale.getDefault())
      }
    return sdf.format(Date(epoch))
  }

  fun formatDuration(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%d:%02d", mins, secs)
  }

  fun resolveMediaUrl(baseUrl: String, url: String): String {
    if (url.isBlank()) return ""
    if (url.startsWith("http://", ignoreCase = true) ||
      url.startsWith("https://", ignoreCase = true) ||
      url.startsWith("file://", ignoreCase = true) ||
      url.startsWith("content://", ignoreCase = true)
    ) {
      return url
    }
    val cleanBase = baseUrl.trimEnd('/')
    if (cleanBase.isBlank()) return url
    return if (url.startsWith("/")) "$cleanBase$url" else "$cleanBase/$url"
  }

  fun parseUserSummary(obj: JSONObject?): UserSummary {
    if (obj == null) {
      return UserSummary(id = "", username = "", phoneNumber = "", profileName = "Unknown")
    }
    return UserSummary(
      id = obj.optString("id", obj.optString("_id", "")),
      username = obj.optString("username", ""),
      phoneNumber = obj.optString("phoneNumber", ""),
      profileName = obj.optString("profileName", obj.optString("username", "User")),
      bio = obj.optString("bio", ""),
      avatarUrl = obj.optString("avatarUrl", ""),
      isOnline = obj.optBoolean("isOnline", false),
      lastSeen = if (obj.isNull("lastSeen")) null else obj.optString("lastSeen", null),
    )
  }

  fun parseUserSettings(obj: JSONObject?): UserSettings {
    if (obj == null) return UserSettings()
    val notif = obj.optJSONObject("notifications")
    val privacy = obj.optJSONObject("privacy")
    return UserSettings(
      darkMode = obj.optBoolean("darkMode", true),
      notifications =
        NotificationSettings(
          messages = notif?.optBoolean("messages", true) ?: true,
          groups = notif?.optBoolean("groups", true) ?: true,
          calls = notif?.optBoolean("calls", true) ?: true,
          sound = notif?.optBoolean("sound", true) ?: true,
        ),
      privacy =
        PrivacySettings(
          lastSeen = privacy?.optString("lastSeen", "everyone") ?: "everyone",
          profilePhoto = privacy?.optString("profilePhoto", "everyone") ?: "everyone",
          readReceipts = privacy?.optBoolean("readReceipts", true) ?: true,
        ),
    )
  }

  fun parseFullUser(obj: JSONObject): FullUser {
    val summary = parseUserSummary(obj)
    val settings = parseUserSettings(obj.optJSONObject("settings"))
    val blocked = parseStringList(obj.optJSONArray("blockedUsers"))
    return FullUser(summary = summary, settings = settings, blockedUsers = blocked)
  }

  fun serializeFullUser(fullUser: FullUser): String {
    val u = fullUser.summary
    val s = fullUser.settings
    return JSONObject()
      .apply {
        put("id", u.id)
        put("username", u.username)
        put("phoneNumber", u.phoneNumber)
        put("profileName", u.profileName)
        put("bio", u.bio)
        put("avatarUrl", u.avatarUrl)
        put("isOnline", u.isOnline)
        put("lastSeen", u.lastSeen)
        put(
          "settings",
          JSONObject().apply {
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
          },
        )
        put("blockedUsers", JSONArray(fullUser.blockedUsers))
      }
      .toString()
  }

  fun parseContact(obj: JSONObject): ContactItem =
    ContactItem(
      id = obj.optString("id", ""),
      nickname = obj.optString("nickname", ""),
      user = parseUserSummary(obj.optJSONObject("user")),
      createdAt = obj.optString("createdAt", ""),
    )

  fun parseChatSummary(obj: JSONObject): ChatSummary {
    val participantsArr = obj.optJSONArray("participants")
    val participants = buildList {
      if (participantsArr != null) {
        for (i in 0 until participantsArr.length()) {
          participantsArr.optJSONObject(i)?.let { add(parseUserSummary(it)) }
        }
      }
    }
    val lmObj = obj.optJSONObject("lastMessage")
    val lastMessage =
      if (lmObj != null) {
        LastMessagePreview(
          id = lmObj.optString("id", ""),
          type = lmObj.optString("type", "text"),
          text = lmObj.optString("text", ""),
          senderId = lmObj.optString("senderId", ""),
          senderName = lmObj.optString("senderName", ""),
          createdAt = lmObj.optString("createdAt", ""),
          deletedForEveryone = lmObj.optBoolean("deletedForEveryone", false),
        )
      } else {
        null
      }

    return ChatSummary(
      id = obj.optString("id", ""),
      type = obj.optString("type", "private"),
      name = obj.optString("name", ""),
      description = obj.optString("description", ""),
      avatarUrl = obj.optString("avatarUrl", ""),
      participants = participants,
      admins = parseStringList(obj.optJSONArray("admins")),
      createdBy = obj.optString("createdBy", ""),
      unreadCount = obj.optInt("unreadCount", 0),
      updatedAt = obj.optString("updatedAt", ""),
      lastMessage = lastMessage,
    )
  }

  fun serializeChatSummary(chat: ChatSummary): String =
    JSONObject()
      .apply {
        put("id", chat.id)
        put("type", chat.type)
        put("name", chat.name)
        put("description", chat.description)
        put("avatarUrl", chat.avatarUrl)
        put(
          "participants",
          JSONArray().apply {
            chat.participants.forEach { p ->
              put(
                JSONObject().apply {
                  put("id", p.id)
                  put("username", p.username)
                  put("phoneNumber", p.phoneNumber)
                  put("profileName", p.profileName)
                  put("bio", p.bio)
                  put("avatarUrl", p.avatarUrl)
                  put("isOnline", p.isOnline)
                  put("lastSeen", p.lastSeen)
                }
              )
            }
          },
        )
        put("admins", JSONArray(chat.admins))
        put("createdBy", chat.createdBy)
        put("unreadCount", chat.unreadCount)
        put("updatedAt", chat.updatedAt)
        chat.lastMessage?.let { lm ->
          put(
            "lastMessage",
            JSONObject().apply {
              put("id", lm.id)
              put("type", lm.type)
              put("text", lm.text)
              put("senderId", lm.senderId)
              put("senderName", lm.senderName)
              put("createdAt", lm.createdAt)
              put("deletedForEveryone", lm.deletedForEveryone)
            },
          )
        }
      }
      .toString()

  fun parseMessage(obj: JSONObject): MessageItem {
    val replyObj = obj.optJSONObject("replyTo")
    val reply =
      if (replyObj != null) {
        ReplyPreview(
          id = replyObj.optString("id", ""),
          text = replyObj.optString("text", ""),
          senderName = replyObj.optString("senderName", ""),
          type = replyObj.optString("type", "text"),
        )
      } else {
        null
      }

    val reactionsArr = obj.optJSONArray("reactions")
    val reactions = buildList {
      if (reactionsArr != null) {
        for (i in 0 until reactionsArr.length()) {
          val r = reactionsArr.optJSONObject(i) ?: continue
          add(ReactionItem(userId = r.optString("userId", ""), emoji = r.optString("emoji", "")))
        }
      }
    }

    return MessageItem(
      id = obj.optString("id", ""),
      chatId = obj.optString("chatId", ""),
      senderId = obj.optString("senderId", ""),
      senderName = obj.optString("senderName", ""),
      senderAvatar = obj.optString("senderAvatar", ""),
      type = obj.optString("type", "text"),
      text = obj.optString("text", ""),
      mediaUrl = obj.optString("mediaUrl", ""),
      fileName = obj.optString("fileName", ""),
      fileSize = obj.optLong("fileSize", 0L),
      mimeType = obj.optString("mimeType", ""),
      durationSec = obj.optInt("durationSec", 0),
      replyTo = reply,
      reactions = reactions,
      edited = obj.optBoolean("edited", false),
      deletedForEveryone = obj.optBoolean("deletedForEveryone", false),
      deliveredTo = parseStringList(obj.optJSONArray("deliveredTo")),
      readBy = parseStringList(obj.optJSONArray("readBy")),
      createdAt = obj.optString("createdAt", ""),
    )
  }

  fun serializeMessage(msg: MessageItem): String =
    JSONObject()
      .apply {
        put("id", msg.id)
        put("chatId", msg.chatId)
        put("senderId", msg.senderId)
        put("senderName", msg.senderName)
        put("senderAvatar", msg.senderAvatar)
        put("type", msg.type)
        put("text", msg.text)
        put("mediaUrl", msg.mediaUrl)
        put("fileName", msg.fileName)
        put("fileSize", msg.fileSize)
        put("mimeType", msg.mimeType)
        put("durationSec", msg.durationSec)
        msg.replyTo?.let { rp ->
          put(
            "replyTo",
            JSONObject().apply {
              put("id", rp.id)
              put("text", rp.text)
              put("senderName", rp.senderName)
              put("type", rp.type)
            },
          )
        }
        put(
          "reactions",
          JSONArray().apply {
            msg.reactions.forEach { r ->
              put(JSONObject().apply {
                put("userId", r.userId)
                put("emoji", r.emoji)
              })
            }
          },
        )
        put("edited", msg.edited)
        put("deletedForEveryone", msg.deletedForEveryone)
        put("deliveredTo", JSONArray(msg.deliveredTo))
        put("readBy", JSONArray(msg.readBy))
        put("createdAt", msg.createdAt)
      }
      .toString()

  fun parseStatus(obj: JSONObject): StatusItem =
    StatusItem(
      id = obj.optString("id", ""),
      user = parseUserSummary(obj.optJSONObject("user")),
      type = obj.optString("type", "text"),
      text = obj.optString("text", ""),
      backgroundColor = obj.optString("backgroundColor", "#1D4ED8"),
      mediaUrl = obj.optString("mediaUrl", ""),
      caption = obj.optString("caption", ""),
      viewCount = obj.optInt("viewCount", 0),
      hasViewed = obj.optBoolean("hasViewed", false),
      createdAt = obj.optString("createdAt", ""),
      expiresAt = obj.optString("expiresAt", ""),
    )

  fun parseCallLog(obj: JSONObject): CallLogItem =
    CallLogItem(
      id = obj.optString("id", ""),
      caller = parseUserSummary(obj.optJSONObject("caller")),
      receiver = parseUserSummary(obj.optJSONObject("receiver")),
      direction = obj.optString("direction", "outgoing"),
      callType = obj.optString("callType", "voice"),
      status = obj.optString("status", "ended"),
      startedAt = obj.optString("startedAt", ""),
      endedAt = if (obj.isNull("endedAt")) null else obj.optString("endedAt", null),
      durationSec = obj.optInt("durationSec", 0),
    )

  fun parseUploadedFile(obj: JSONObject): UploadedFileInfo =
    UploadedFileInfo(
      url = obj.optString("url", ""),
      fileName = obj.optString("fileName", ""),
      fileSize = obj.optLong("fileSize", 0L),
      mimeType = obj.optString("mimeType", ""),
    )

  private fun parseStringList(arr: JSONArray?): List<String> {
    if (arr == null) return emptyList()
    return buildList {
      for (i in 0 until arr.length()) {
        val v = arr.optString(i, "")
        if (v.isNotBlank()) add(v)
      }
    }
  }
}
