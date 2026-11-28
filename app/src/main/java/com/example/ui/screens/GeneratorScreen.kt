package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AspectRatioOption
import com.example.data.model.ImageQuality
import com.example.data.model.ImageStyle
import com.example.data.model.PromptExamples
import com.example.ui.components.ErrorBanner
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.QuotaStatusBanner
import com.example.ui.components.ReferenceThumbnailCard
import com.example.ui.components.formatCooldownTimer
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceGlass
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletContainer
import com.example.ui.theme.VioletSoft
import com.example.ui.viewmodel.StudioUiState

@Composable
fun GeneratorScreen(
  uiState: StudioUiState,
  onPromptChange: (String) -> Unit,
  onClearPrompt: () -> Unit,
  onSelectStyle: (ImageStyle) -> Unit,
  onCustomStyleChange: (String) -> Unit,
  onSelectAspectRatio: (AspectRatioOption) -> Unit,
  onSelectQuality: (ImageQuality) -> Unit,
  onSelectCount: (Int) -> Unit,
  onTogglePreserveDetails: (Boolean) -> Unit,
  onOpenImagePicker: () -> Unit,
  onRemoveReference: (String) -> Unit,
  onClearReferences: () -> Unit,
  onGenerateClick: () -> Unit,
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
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Image Generator", style = MaterialTheme.typography.headlineMedium)
        Text(
          "Text-to-Image & Reference-Based Creation • Model: ${uiState.imageModel}",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }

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

      // Reference Images Section
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, BorderSubtle),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Reference Images", style = MaterialTheme.typography.titleMedium)
              Text(
                "Upload 1 or more images for image-to-image generation",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
              )
            }
            if (uiState.referenceImages.isNotEmpty()) {
              TextButton(onClick = onClearReferences) {
                Icon(
                  imageVector = Icons.Rounded.DeleteSweep,
                  contentDescription = "Clear references",
                  tint = TextSecondary,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text("Clear", color = TextSecondary)
              }
            }
          }

          if (uiState.referenceImages.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              items(uiState.referenceImages, key = { it.id }) { ref ->
                ReferenceThumbnailCard(item = ref, onRemove = { onRemoveReference(ref.id) })
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  "Preserve reference details",
                  style = MaterialTheme.typography.titleSmall,
                  color = TextPrimary,
                )
                Text(
                  "Guides OpenAI to retain key composition & subject features",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                )
              }
              Switch(
                checked = uiState.preserveDetails,
                onCheckedChange = onTogglePreserveDetails,
                colors =
                  SwitchDefaults.colors(
                    checkedThumbColor = TextPrimary,
                    checkedTrackColor = ElectricViolet,
                  ),
              )
            }
          }

          Surface(
            onClick = onOpenImagePicker,
            shape = RoundedCornerShape(14.dp),
            color = SurfaceDark,
            border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth().testTag("generator_upload_button"),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
            ) {
              if (uiState.isUploadingImage) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                  color = NeonCyan,
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.AddPhotoAlternate,
                  contentDescription = null,
                  tint = NeonCyan,
                )
              }
              Spacer(Modifier.width(8.dp))
              Text(
                text =
                  if (uiState.referenceImages.isEmpty()) "Add Reference Image (Gallery / File / Camera)"
                  else "Add Another Reference Image (${uiState.referenceImages.size}/4)",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
              )
            }
          }
        }
      }

      // Prompt Section
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, BorderSubtle),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Prompt", style = MaterialTheme.typography.titleMedium)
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
                "Describe the scene, lighting, subject, and details...",
                color = TextMuted,
              )
            },
            minLines = 3,
            maxLines = 6,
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
            modifier = Modifier.fillMaxWidth().testTag("generator_prompt_input"),
          )

          val examples =
            if (uiState.referenceImages.isNotEmpty()) PromptExamples.imageToImage
            else PromptExamples.textToImage
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(examples) { example ->
              Surface(
                onClick = { onPromptChange(example) },
                shape = RoundedCornerShape(999.dp),
                color = SurfaceGlass,
                border = BorderStroke(1.dp, BorderSubtle),
              ) {
                Text(
                  text = example,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.widthIn(max = 220.dp).padding(horizontal = 12.dp, vertical = 7.dp),
                )
              }
            }
          }
        }
      }

      // Style Selector
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, BorderSubtle),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Image Style", style = MaterialTheme.typography.titleMedium)
          Text(
            "Appends curated style guidance while keeping your original prompt intact.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ImageStyle.entries) { style ->
              val selected = style == uiState.selectedStyle
              FilterChip(
                selected = selected,
                onClick = { onSelectStyle(style) },
                label = { Text(style.label) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    containerColor = SurfaceDark,
                    selectedContainerColor = VioletContainer,
                    labelColor = TextSecondary,
                    selectedLabelColor = TextPrimary,
                  ),
                border =
                  FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = BorderSubtle,
                    selectedBorderColor = ElectricViolet,
                  ),
              )
            }
          }
          if (uiState.selectedStyle == ImageStyle.CUSTOM) {
            OutlinedTextField(
              value = uiState.customStyleText,
              onValueChange = onCustomStyleChange,
              placeholder = { Text("Enter custom style (e.g. Cyberpunk watercolor)", color = TextMuted) },
              singleLine = true,
              shape = RoundedCornerShape(12.dp),
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = NeonCyan,
                  unfocusedBorderColor = BorderSubtle,
                  focusedContainerColor = SurfaceDark,
                  unfocusedContainerColor = SurfaceDark,
                  focusedTextColor = TextPrimary,
                  unfocusedTextColor = TextPrimary,
                ),
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }

      // Settings: Aspect Ratio, Quality, Count
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, BorderSubtle),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
          Text("Generation Settings", style = MaterialTheme.typography.titleMedium)

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Aspect Ratio", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              AspectRatioOption.entries.forEach { ratio ->
                val selected = ratio == uiState.aspectRatio
                Surface(
                  onClick = { onSelectAspectRatio(ratio) },
                  shape = RoundedCornerShape(10.dp),
                  color = if (selected) VioletContainer else SurfaceDark,
                  border = BorderStroke(1.dp, if (selected) ElectricViolet else BorderSubtle),
                  modifier = Modifier.weight(1f),
                ) {
                  Box(
                    modifier = Modifier.padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = ratio.label,
                      style = MaterialTheme.typography.labelMedium,
                      color = if (selected) TextPrimary else TextSecondary,
                    )
                  }
                }
              }
            }
          }

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Quality", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ImageQuality.entries.forEach { quality ->
                val selected = quality == uiState.quality
                Surface(
                  onClick = { onSelectQuality(quality) },
                  shape = RoundedCornerShape(10.dp),
                  color = if (selected) VioletContainer else SurfaceDark,
                  border = BorderStroke(1.dp, if (selected) ElectricViolet else BorderSubtle),
                  modifier = Modifier.weight(1f),
                ) {
                  Box(
                    modifier = Modifier.padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = quality.label,
                      style = MaterialTheme.typography.labelMedium,
                      color = if (selected) TextPrimary else TextSecondary,
                    )
                  }
                }
              }
            }
          }

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("Number of Images", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
              Text(
                text = "Max allowed: ${uiState.maxAllowedCount}",
                style = MaterialTheme.typography.labelSmall,
                color = VioletSoft,
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              (1..4).forEach { count ->
                val allowed = count <= uiState.quotaStatus.remaining
                val selected = uiState.imageCount == count && allowed
                Surface(
                  onClick = { if (allowed) onSelectCount(count) },
                  shape = RoundedCornerShape(10.dp),
                  color =
                    when {
                      selected -> VioletContainer
                      allowed -> SurfaceDark
                      else -> SurfaceDark.copy(alpha = 0.4f)
                    },
                  border =
                    BorderStroke(
                      1.dp,
                      when {
                        selected -> ElectricViolet
                        allowed -> BorderSubtle
                        else -> BorderSubtle.copy(alpha = 0.35f)
                      },
                    ),
                  modifier = Modifier.weight(1f),
                ) {
                  Box(
                    modifier = Modifier.padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = "$count",
                      style = MaterialTheme.typography.labelLarge,
                      color =
                        when {
                          selected -> TextPrimary
                          allowed -> TextSecondary
                          else -> TextMuted.copy(alpha = 0.45f)
                        },
                    )
                  }
                }
              }
            }
          }
        }
      }

      val generateLabel =
        when {
          uiState.isGenerating -> "Generating ${uiState.imageCount} image(s)..."
          uiState.isLockedByQuota ->
            "Limit Reached • ${formatCooldownTimer(uiState.remainingCooldownSeconds)}"
          uiState.referenceImages.isNotEmpty() ->
            "Generate ${uiState.imageCount} from Reference"
          else -> "Generate ${uiState.imageCount} Image${if (uiState.imageCount > 1) "s" else ""}"
        }

      GradientPrimaryButton(
        text = generateLabel,
        onClick = onGenerateClick,
        enabled = !uiState.isLockedByQuota && uiState.prompt.isNotBlank(),
        isLoading = uiState.isGenerating,
        testTag = "generator_submit_button",
      )

      Spacer(Modifier.height(16.dp))
    }
  }
}
