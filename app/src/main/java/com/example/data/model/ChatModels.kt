package com.example.data.model

data class UserSummary(
  val id: String,
  val username: String,
  val phoneNumber: String,
  val profileName: String,
  val bio: String = "",
  val avatarUrl: String = "",
  val isOnline: Boolean = false,
  val lastSeen: String? = null,
)

data class NotificationSettings(
  val messages: Boolean = true,
  val groups: Boolean = true,
  val calls: Boolean = true,
  val sound: Boolean = true,
)

data class PrivacySettings(
  val lastSeen: String = "everyone",
  val profilePhoto: String = "everyone",
  val readReceipts: Boolean = true,
)

data class UserSettings(
  val darkMode: Boolean = true,
  val notifications: NotificationSettings = NotificationSettings(),
  val privacy: PrivacySettings = PrivacySettings(),
)

data class FullUser(
  val summary: UserSummary,
  val settings: UserSettings = UserSettings(),
  val blockedUsers: List<String> = emptyList(),
)

data class ContactItem(
  val id: String,
  val nickname: String = "",
  val user: UserSummary,
  val createdAt: String = "",
)

data class LastMessagePreview(
  val id: String,
  val type: String,
  val text: String,
  val senderId: String,
  val senderName: String,
  val createdAt: String,
  val deletedForEveryone: Boolean = false,
)

data class ChatSummary(
  val id: String,
  val type: String, // "private" | "group"
  val name: String = "",
  val description: String = "",
  val avatarUrl: String = "",
  val participants: List<UserSummary> = emptyList(),
  val admins: List<String> = emptyList(),
  val createdBy: String = "",
  val unreadCount: Int = 0,
  val updatedAt: String = "",
  val lastMessage: LastMessagePreview? = null,
) {
  val isGroup: Boolean
    get() = type == "group"

  fun otherParticipant(currentUserId: String): UserSummary? {
    if (isGroup) return null
    return participants.firstOrNull { it.id != currentUserId } ?: participants.firstOrNull()
  }

  fun displayTitle(currentUserId: String): String {
    if (isGroup) return name.ifBlank { "Group Chat" }
    val other = otherParticipant(currentUserId)
    return other?.profileName?.ifBlank { other.username } ?: "Private Chat"
  }

  fun displayAvatar(currentUserId: String): String {
    if (isGroup) return avatarUrl
    return otherParticipant(currentUserId)?.avatarUrl.orEmpty()
  }

  fun isAdmin(userId: String): Boolean = admins.contains(userId)
}

data class ReplyPreview(
  val id: String,
  val text: String,
  val senderName: String,
  val type: String = "text",
)

data class ReactionItem(
  val userId: String,
  val emoji: String,
)

data class MessageItem(
  val id: String,
  val chatId: String,
  val senderId: String,
  val senderName: String,
  val senderAvatar: String = "",
  val type: String = "text", // text | image | video | document | voice
  val text: String = "",
  val mediaUrl: String = "",
  val fileName: String = "",
  val fileSize: Long = 0L,
  val mimeType: String = "",
  val durationSec: Int = 0,
  val replyTo: ReplyPreview? = null,
  val reactions: List<ReactionItem> = emptyList(),
  val edited: Boolean = false,
  val deletedForEveryone: Boolean = false,
  val deliveredTo: List<String> = emptyList(),
  val readBy: List<String> = emptyList(),
  val createdAt: String = "",
)

data class StatusItem(
  val id: String,
  val user: UserSummary,
  val type: String = "text", // text | image
  val text: String = "",
  val backgroundColor: String = "#1D4ED8",
  val mediaUrl: String = "",
  val caption: String = "",
  val viewCount: Int = 0,
  val hasViewed: Boolean = false,
  val createdAt: String = "",
  val expiresAt: String = "",
)

data class CallLogItem(
  val id: String,
  val caller: UserSummary,
  val receiver: UserSummary,
  val direction: String, // "incoming" | "outgoing"
  val callType: String, // "voice" | "video"
  val status: String, // "ringing" | "answered" | "missed" | "rejected" | "ended"
  val startedAt: String = "",
  val endedAt: String? = null,
  val durationSec: Int = 0,
) {
  fun peer(currentUserId: String): UserSummary =
    if (caller.id == currentUserId) receiver else caller
}

data class UploadedFileInfo(
  val url: String,
  val fileName: String,
  val fileSize: Long,
  val mimeType: String,
)

data class TypingIndicator(
  val chatId: String,
  val userId: String,
  val profileName: String,
  val isTyping: Boolean,
)

enum class CallPhase {
  IDLE,
  OUTGOING_RINGING,
  INCOMING_RINGING,
  CONNECTING,
  CONNECTED,
  ENDED,
}

data class ActiveCallState(
  val phase: CallPhase = CallPhase.IDLE,
  val callId: String = "",
  val peerUser: UserSummary? = null,
  val callType: String = "voice", // "voice" | "video"
  val isMuted: Boolean = false,
  val isSpeakerOn: Boolean = false,
  val isVideoEnabled: Boolean = false,
  val durationSec: Int = 0,
  val statusLabel: String = "",
)
