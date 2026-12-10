package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_chats")
data class CachedChatEntity(
  @PrimaryKey val id: String,
  val jsonPayload: String,
  val updatedAtEpoch: Long,
)

@Entity(tableName = "cached_messages")
data class CachedMessageEntity(
  @PrimaryKey val id: String,
  val chatId: String,
  val jsonPayload: String,
  val createdAtEpoch: Long,
)
