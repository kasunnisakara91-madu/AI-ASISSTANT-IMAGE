package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.GeneratedImageItem

@Entity(tableName = "image_history")
data class ImageHistoryEntity(
  @PrimaryKey val id: String,
  val localFilePath: String,
  val prompt: String,
  val editPrompt: String?,
  val styleLabel: String,
  val customStyleText: String,
  val aspectRatio: String,
  val quality: String,
  val modelUsed: String,
  val isEdited: Boolean,
  val createdAtMs: Long,
) {
  fun toDomain(): GeneratedImageItem =
    GeneratedImageItem(
      id = id,
      localFilePath = localFilePath,
      prompt = prompt,
      editPrompt = editPrompt,
      styleLabel = styleLabel,
      customStyleText = customStyleText,
      aspectRatio = aspectRatio,
      quality = quality,
      modelUsed = modelUsed,
      isEdited = isEdited,
      createdAtMs = createdAtMs,
    )
}

fun GeneratedImageItem.toEntity(): ImageHistoryEntity =
  ImageHistoryEntity(
    id = id,
    localFilePath = localFilePath,
    prompt = prompt,
    editPrompt = editPrompt,
    styleLabel = styleLabel,
    customStyleText = customStyleText,
    aspectRatio = aspectRatio,
    quality = quality,
    modelUsed = modelUsed,
    isEdited = isEdited,
    createdAtMs = createdAtMs,
  )
