package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "local_users")
data class LocalUserEntity(
  @PrimaryKey val id: String,
  val username: String,
  val passwordHash: String,
  val phoneNumber: String,
  val profileName: String,
  val bio: String = "",
  val avatarUrl: String = "",
  val settingsJson: String = "",
  val blockedUsersJson: String = "[]",
  val lastSeenIso: String = "",
  val createdAtIso: String = "",
)

@Entity(tableName = "local_contacts")
data class LocalContactEntity(
  @PrimaryKey val id: String,
  val ownerId: String,
  val contactUserId: String,
  val nickname: String = "",
  val createdAtIso: String = "",
)

@Entity(tableName = "local_chats")
data class LocalChatEntity(
  @PrimaryKey val id: String,
  val type: String, // "private" | "group"
  val name: String = "",
  val description: String = "",
  val avatarUrl: String = "",
  val participantIdsJson: String = "[]",
  val adminIdsJson: String = "[]",
  val createdBy: String = "",
  val updatedAtIso: String = "",
)

@Entity(tableName = "local_messages")
data class LocalMessageEntity(
  @PrimaryKey val id: String,
  val chatId: String,
  val senderId: String,
  val type: String = "text",
  val text: String = "",
  val mediaUrl: String = "",
  val fileName: String = "",
  val fileSize: Long = 0L,
  val mimeType: String = "",
  val durationSec: Int = 0,
  val replyToId: String? = null,
  val reactionsJson: String = "[]",
  val edited: Boolean = false,
  val deletedForEveryone: Boolean = false,
  val deletedForJson: String = "[]",
  val deliveredToJson: String = "[]",
  val readByJson: String = "[]",
  val createdAtIso: String = "",
  val createdAtEpoch: Long = 0L,
)

@Entity(tableName = "local_statuses")
data class LocalStatusEntity(
  @PrimaryKey val id: String,
  val userId: String,
  val type: String = "text",
  val text: String = "",
  val backgroundColor: String = "#1D4ED8",
  val mediaUrl: String = "",
  val caption: String = "",
  val viewerIdsJson: String = "[]",
  val createdAtIso: String = "",
  val expiresAtIso: String = "",
  val expiresAtEpoch: Long = 0L,
)

@Entity(tableName = "local_call_logs")
data class LocalCallLogEntity(
  @PrimaryKey val id: String,
  val callerId: String,
  val receiverId: String,
  val callType: String = "voice",
  val status: String = "ended",
  val startedAtIso: String = "",
  val endedAtIso: String? = null,
  val durationSec: Int = 0,
  val createdAtEpoch: Long = 0L,
)
