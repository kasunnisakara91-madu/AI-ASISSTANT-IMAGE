package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities =
    [
      CachedChatEntity::class,
      CachedMessageEntity::class,
      LocalUserEntity::class,
      LocalContactEntity::class,
      LocalChatEntity::class,
      LocalMessageEntity::class,
      LocalStatusEntity::class,
      LocalCallLogEntity::class,
    ],
  version = 3,
  exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun chatCacheDao(): ChatCacheDao

  abstract fun localModeDao(): LocalModeDao

  companion object {
    @Volatile
    private var INSTANCE: AppDatabase? = null

    fun getInstance(context: Context): AppDatabase =
      INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "chat_lanka_db",
              )
              .fallbackToDestructiveMigration()
              .build()
              .also { INSTANCE = it }
        }
  }
}
