package com.example.data.model

enum class ImageStyle(val label: String, val promptInstruction: String) {
  REALISTIC("Realistic", "photorealistic, ultra-detailed natural lighting, crisp 8k photography"),
  CINEMATIC("Cinematic", "cinematic film still, dramatic atmospheric lighting, anamorphic lens depth"),
  ANIME("Anime", "high-detail anime illustration, expressive linework, vibrant cel shading"),
  ART_3D("3D Art", "stylized 3D octane render, volumetric studio lighting, smooth sculptural surfaces"),
  DIGITAL_ART("Digital Art", "polished digital concept art, rich brushwork, dynamic composition"),
  FANTASY("Fantasy", "epic fantasy artwork, ethereal glow, intricate mythical atmosphere"),
  PORTRAIT("Portrait", "studio portrait photography, shallow depth of field, flattering key light"),
  PRO_PHOTO("Pro Photo", "editorial commercial photography, calibrated studio lighting, sharp focus"),
  VINTAGE("Vintage", "classic 35mm analog film aesthetic, subtle grain, warm nostalgic tones"),
  CARTOON("Cartoon", "modern stylized cartoon illustration, bold clean shapes, expressive colors"),
  CUSTOM("Custom Style", ""),
}

enum class AspectRatioOption(
  val label: String,
  val openAiGptSize: String,
  val dalle3Size: String,
  val previewRatio: Float,
) {
  SQUARE("1:1", "1024x1024", "1024x1024", 1f),
  PORTRAIT_3_4("3:4", "1024x1536", "1024x1792", 3f / 4f),
  LANDSCAPE_4_3("4:3", "1536x1024", "1792x1024", 4f / 3f),
  STORY_9_16("9:16", "1024x1536", "1024x1792", 9f / 16f),
  WIDE_16_9("16:9", "1536x1024", "1792x1024", 16f / 9f),
}

enum class ImageQuality(val label: String, val openAiValue: String) {
  LOW("Low", "low"),
  MEDIUM("Medium", "medium"),
  HIGH("High", "high"),
}

data class ReferenceImageItem(
  val id: String,
  val uriString: String,
  val localCachePath: String,
  val fileName: String,
  val mimeType: String,
  val sizeBytes: Long,
)

enum class QuotaSource {
  SERVER_BACKEND,
  LOCAL_GUARD,
}

data class QuotaStatus(
  val limit: Int = 7,
  val remaining: Int = 7,
  val used: Int = 0,
  val isCooldownActive: Boolean = false,
  val cooldownSeconds: Int = 0,
  val cooldownUntilEpochMs: Long? = null,
  val source: QuotaSource = QuotaSource.LOCAL_GUARD,
)

data class GeneratedImageItem(
  val id: String,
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
)

data class BackendHealthResult(
  val isConnected: Boolean,
  val message: String,
  val serverModel: String? = null,
  val checkedAtMs: Long = System.currentTimeMillis(),
)

object PromptExamples {
  val textToImage =
    listOf(
      "A beautiful cinematic landscape at sunset, realistic photography, high detail.",
      "Futuristic neon Kyoto alley after rain, reflective wet pavement, moody volumetric fog.",
      "Minimalist luxury product shot of matte obsidian headphones floating in soft studio light.",
      "Cozy sunlit botanical studio filled with rare monstera plants and warm oak shelves.",
    )

  val imageToImage =
    listOf(
      "Make this photo cinematic with dramatic golden hour lighting.",
      "Transform this image into a polished 3D artistic portrait.",
      "Change the background to a breathtaking sunset over calm ocean cliffs.",
      "Make this image anime style while preserving the core composition.",
    )

  val editing =
    listOf(
      "Change the background to a rainy neon city at night.",
      "Make the lighting warmer with soft golden rim highlights.",
      "Enhance sharpness, dynamic range, and studio clarity.",
      "Add dramatic atmospheric depth and subtle bokeh.",
    )
}
