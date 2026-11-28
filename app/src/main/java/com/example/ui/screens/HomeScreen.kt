package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.GeneratedImageItem
import com.example.data.model.PromptExamples
import com.example.ui.components.ErrorBanner
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.QuotaStatusBanner
import com.example.ui.components.ReferenceThumbnailCard
import com.example.ui.components.formatCooldownTimer
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceGlass
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletSoft
import com.example.ui.viewmodel.StudioUiState
import java.io.File

@Composable
fun HomeScreen(
  uiState: StudioUiState,
  onPromptChange: (String) -> Unit,
  onClearPrompt: () -> Unit,
  onOpenImagePicker: () -> Unit,
  onRemoveReference: (String) -> Unit,
  onGenerateClick: () -> Unit,
  onOpenGenerator: () -> Unit,
  onOpenEditor: () -> Unit,
  onOpenHistory: () -> Unit,
  onOpenHistoryItem: (GeneratedImageItem) -> Unit,
  onOpenSettings: () -> Unit,
  onDismissError: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
      modifier =
        Modifier.widthIn(max = 680.dp)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Hero Welcome Banner
      Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth().height(176.dp),
      ) {
        Box(modifier = Modifier.fillMaxSize()) {
          Image(
            painter = painterResource(id = R.drawable.img_hero_studio),
            contentDescription = "AI Assistant studio backdrop",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
          Box(
            modifier =
              Modifier.fillMaxSize()
                .background(
                  Brush.horizontalGradient(
                    colors =
                      listOf(
                        ObsidianBg.copy(alpha = 0.94f),
                        ObsidianBg.copy(alpha = 0.72f),
                        Color.Transparent,
                      )
                  )
                )
          )
          Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
          ) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = ElectricViolet.copy(alpha = 0.22f),
              border = BorderStroke(1.dp, VioletSoft.copy(alpha = 0.45f)),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.AutoAwesome,
                  contentDescription = null,
                  tint = NeonCyan,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = "AI ASSISTANT STUDIO",
                  style = MaterialTheme.typography.labelSmall,
                  color = TextPrimary,
                )
              }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = "Image Generator",
                style = MaterialTheme.typography.displaySmall,
                color = TextPrimary,
              )
              Text(
                text = "Create, transform & edit images with ${uiState.imageModel}",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      // Quota & Cooldown Card
      QuotaStatusBanner(
        quota = uiState.quotaStatus,
        remainingCooldownSeconds = uiState.remainingCooldownSeconds,
      )

      ErrorBanner(
        message = uiState.errorMessage ?: uiState.uploadError,
        isModelError = uiState.isModelError,
        onDismiss = onDismissError,
        onOpenSettings = onOpenSettings,
      )

      // Upload Reference Image Card
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Reference Image (Optional)", style = MaterialTheme.typography.titleMedium)
              Text(
                "Upload a photo for image-to-image generation or style transfer.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
              )
            }
            Surface(
              onClick = onOpenImagePicker,
              shape = RoundedCornerShape(12.dp),
              color = ElectricViolet.copy(alpha = 0.16f),
              border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.45f)),
              modifier = Modifier.testTag("home_upload_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                if (uiState.isUploadingImage) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = NeonCyan,
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.AddPhotoAlternate,
                    contentDescription = "Upload reference image",
                    tint = VioletSoft,
                    modifier = Modifier.size(18.dp),
                  )
                }
                Text(
                  text = if (uiState.referenceImages.isEmpty()) "Upload" else "Add",
                  style = MaterialTheme.typography.labelLarge,
                  color = TextPrimary,
                )
              }
            }
          }

          if (uiState.referenceImages.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              items(uiState.referenceImages, key = { it.id }) { ref ->
                ReferenceThumbnailCard(item = ref, onRemove = { onRemoveReference(ref.id) })
              }
            }
          } else {
            Surface(
              onClick = onOpenImagePicker,
              shape = RoundedCornerShape(14.dp),
              color = SurfaceDark,
              border = BorderStroke(1.dp, BorderSubtle),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(40.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .background(SurfaceGlass),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    tint = NeonCyan,
                  )
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    "Tap to select from Gallery, Files, or Camera",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                  )
                  Text(
                    "JPG, JPEG, PNG, WEBP • No URL needed",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                  )
                }
              }
            }
          }
        }
      }

      // Quick Prompt & Generate Card
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Quick Prompt", style = MaterialTheme.typography.titleMedium)
            if (uiState.prompt.isNotBlank()) {
              IconButton(onClick = onClearPrompt, modifier = Modifier.size(32.dp)) {
                Icon(
                  imageVector = Icons.Rounded.Clear,
                  contentDescription = "Clear prompt",
                  tint = TextSecondary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }

          OutlinedTextField(
            value = uiState.prompt,
            onValueChange = onPromptChange,
            placeholder = {
              Text(
                if (uiState.referenceImages.isNotEmpty()) {
                  "Describe how to transform or reimagine your reference image..."
                } else {
                  "Describe the image you want to create..."
                },
                color = TextMuted,
              )
            },
            minLines = 3,
            maxLines = 5,
            shape = RoundedCornerShape(14.dp),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricViolet,
                unfocusedBorderColor = BorderSubtle,
                focusedContainerColor = SurfaceDark,
                unfocusedContainerColor = SurfaceDark,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
              ),
            modifier = Modifier.fillMaxWidth().testTag("home_prompt_input"),
          )

          val examples =
            if (uiState.referenceImages.isNotEmpty()) PromptExamples.imageToImage
            else PromptExamples.textToImage
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(examples) { sample ->
              Surface(
                onClick = { onPromptChange(sample) },
                shape = RoundedCornerShape(999.dp),
                color = SurfaceGlass,
                border = BorderStroke(1.dp, BorderSubtle),
              ) {
                Text(
                  text = sample,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.widthIn(max = 220.dp).padding(horizontal = 12.dp, vertical = 7.dp),
                )
              }
            }
          }

          val btnLabel =
            when {
              uiState.isGenerating -> "Generating Image..."
              uiState.isLockedByQuota ->
                "Cooldown ${formatCooldownTimer(uiState.remainingCooldownSeconds)}"
              uiState.referenceImages.isNotEmpty() -> "Generate from Reference"
              else -> "Generate Image"
            }

          GradientPrimaryButton(
            text = btnLabel,
            onClick = onGenerateClick,
            enabled = !uiState.isLockedByQuota && uiState.prompt.isNotBlank(),
            isLoading = uiState.isGenerating,
            testTag = "home_generate_button",
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            QuickModeChip(
              icon = Icons.Rounded.AutoAwesome,
              title = "Full Studio",
              subtitle = "Styles & Ratio",
              onClick = onOpenGenerator,
              modifier = Modifier.weight(1f),
            )
            QuickModeChip(
              icon = Icons.Rounded.AutoFixHigh,
              title = "Image Editor",
              subtitle = "Edit Photos",
              onClick = onOpenEditor,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // Recent Creations Preview
      if (uiState.historyItems.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Recent Creations", style = MaterialTheme.typography.titleMedium)
          TextButton(onClick = onOpenHistory) {
            Text("View All", color = NeonCyan)
            Spacer(Modifier.width(4.dp))
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
              contentDescription = null,
              tint = NeonCyan,
              modifier = Modifier.size(16.dp),
            )
          }
        }

        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          contentPadding = PaddingValues(bottom = 16.dp),
        ) {
          items(uiState.historyItems.take(6), key = { it.id }) { item ->
            Card(
              modifier =
                Modifier.width(142.dp).clickable { onOpenHistoryItem(item) },
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
              border = BorderStroke(1.dp, BorderSubtle),
            ) {
              Column {
                AsyncImage(
                  model = File(item.localFilePath),
                  contentDescription = item.prompt,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                )
                Text(
                  text = item.editPrompt ?: item.prompt,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextPrimary,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.padding(10.dp),
                )
              }
            }
          }
        }
      } else {
        Spacer(Modifier.height(12.dp))
      }
    }
  }
}

@Composable
private fun QuickModeChip(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = SurfaceDark,
    border = BorderStroke(1.dp, BorderSubtle),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(34.dp)
            .clip(CircleShape)
            .background(ElectricViolet.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(imageVector = icon, contentDescription = null, tint = VioletSoft, modifier = Modifier.size(18.dp))
      }
      Column {
        Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
      }
    }
  }
}
