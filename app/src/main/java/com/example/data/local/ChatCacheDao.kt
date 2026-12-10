package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ChatCacheDao {
  @Query("SELECT * FROM cached_chats ORDER BY updatedAtEpoch DESC")
  suspend fun getAllChats(): List<CachedChatEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertChats(chats: List<CachedChatEntity>)

  @Query("DELETE FROM cached_chats")
  suspend fun clearChats()

  @Query("SELECT * FROM cached_messages WHERE chatId = :chatId ORDER BY createdAtEpoch ASC")
  suspend fun getMessagesForChat(chatId: String): List<CachedMessageEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMessages(messages: List<CachedMessageEntity>)

  @Query("DELETE FROM cached_messages WHERE id = :messageId")
  suspend fun deleteMessageById(messageId: String)

  @Query("DELETE FROM cached_messages")
  suspend fun clearMessages()
}
