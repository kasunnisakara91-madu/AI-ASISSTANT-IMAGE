package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface LocalModeDao {
  // Users
  @Query("SELECT * FROM local_users WHERE username = :username LIMIT 1")
  suspend fun findUserByUsername(username: String): LocalUserEntity?

  @Query("SELECT * FROM local_users WHERE phoneNumber = :phone LIMIT 1")
  suspend fun findUserByPhone(phone: String): LocalUserEntity?

  @Query("SELECT * FROM local_users WHERE id = :id LIMIT 1")
  suspend fun findUserById(id: String): LocalUserEntity?

  @Query("SELECT * FROM local_users WHERE id IN (:ids)")
  suspend fun findUsersByIds(ids: List<String>): List<LocalUserEntity>

  @Query("SELECT * FROM local_users WHERE id != :excludeId")
  suspend fun getAllOtherUsers(excludeId: String): List<LocalUserEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertUser(user: LocalUserEntity)

  // Contacts
  @Query("SELECT * FROM local_contacts WHERE ownerId = :ownerId ORDER BY createdAtIso DESC")
  suspend fun getContactsForOwner(ownerId: String): List<LocalContactEntity>

  @Query("SELECT * FROM local_contacts WHERE ownerId = :ownerId AND contactUserId = :targetId LIMIT 1")
  suspend fun findContact(ownerId: String, targetId: String): LocalContactEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertContact(contact: LocalContactEntity)

  @Query("DELETE FROM local_contacts WHERE ownerId = :ownerId AND (id = :idOrUserId OR contactUserId = :idOrUserId)")
  suspend fun deleteContact(ownerId: String, idOrUserId: String)

  // Chats
  @Query("SELECT * FROM local_chats ORDER BY updatedAtIso DESC")
  suspend fun getAllLocalChats(): List<LocalChatEntity>

  @Query("SELECT * FROM local_chats WHERE id = :chatId LIMIT 1")
  suspend fun getChatById(chatId: String): LocalChatEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertChat(chat: LocalChatEntity)

  // Messages
  @Query("SELECT * FROM local_messages WHERE chatId = :chatId ORDER BY createdAtEpoch ASC")
  suspend fun getMessagesForChat(chatId: String): List<LocalMessageEntity>

  @Query("SELECT * FROM local_messages WHERE chatId = :chatId ORDER BY createdAtEpoch DESC LIMIT 1")
  suspend fun getLastMessageForChat(chatId: String): LocalMessageEntity?

  @Query("SELECT * FROM local_messages WHERE id = :messageId LIMIT 1")
  suspend fun getMessageById(messageId: String): LocalMessageEntity?

  @Query("SELECT * FROM local_messages ORDER BY createdAtEpoch DESC LIMIT 200")
  suspend fun getRecentMessages(): List<LocalMessageEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMessage(msg: LocalMessageEntity)

  // Statuses
  @Query("SELECT * FROM local_statuses WHERE expiresAtEpoch > :nowEpoch ORDER BY createdAtIso DESC")
  suspend fun getActiveStatuses(nowEpoch: Long): List<LocalStatusEntity>

  @Query("SELECT * FROM local_statuses WHERE id = :statusId LIMIT 1")
  suspend fun getStatusById(statusId: String): LocalStatusEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertStatus(status: LocalStatusEntity)

  @Query("DELETE FROM local_statuses WHERE id = :statusId AND userId = :userId")
  suspend fun deleteStatus(statusId: String, userId: String)

  // Call logs
  @Query("SELECT * FROM local_call_logs WHERE callerId = :userId OR receiverId = :userId ORDER BY createdAtEpoch DESC")
  suspend fun getCallLogsForUser(userId: String): List<LocalCallLogEntity>
}
