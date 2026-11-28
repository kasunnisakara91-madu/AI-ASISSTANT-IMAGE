package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.GeneratedImageItem
import com.example.data.model.PromptExamples
import com.example.ui.components.ErrorBanner
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.QuotaStatusBanner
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
import com.example.ui.theme.VioletSoft
import com.example.ui.viewmodel.StudioUiState
import java.io.File

@Composable
fun EditorScreen(
  uiState: StudioUiState,
  onSelectEditorImage: () -> Unit,
  onEditInstructionChange: (String) -> Unit,
  onTogglePreserveDetails: (Boolean) -> Unit,
  onSelectChainItem: (GeneratedImageItem) -> Unit,
  onApplyEdit: () -> Unit,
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
        Text("Image Editor", style = MaterialTheme.typography.headlineMedium)
        Text(
          "Multi-step image editing • Model: ${uiState.editModel}",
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

      // Selected Image Canvas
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
            Text("Target Image", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(
              onClick = onSelectEditorImage,
              border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.5f)),
            ) {
              Icon(
                imageVector =
                  if (uiState.editorSourceImage == null) Icons.Rounded.AddPhotoAlternate
                  else Icons.Rounded.SwapHoriz,
                contentDescription = null,
                tint = VioletSoft,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = if (uiState.editorSourceImage == null) "Select Photo" else "Replace",
                color = TextPrimary,
              )
            }
          }

          if (uiState.isUploadingImage) {
            Box(
              modifier = Modifier.fillMaxWidth().height(220.dp),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator(color = NeonCyan)
            }
          } else if (uiState.editorSourceImage != null) {
            AsyncImage(
              model = File(uiState.editorSourceImage.localCachePath),
              contentDescription = "Selected image for editing",
              contentScale = ContentScale.Fit,
              modifier =
                Modifier.fillMaxWidth()
                  .height(260.dp)
                  .clip(RoundedCornerShape(14.dp)),
            )
          } else {
            Surface(
              onClick = onSelectEditorImage,
              shape = RoundedCornerShape(16.dp),
              color = SurfaceDark,
              border = BorderStroke(1.dp, BorderSubtle),
              modifier = Modifier.fillMaxWidth().height(200.dp),
            ) {
              Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Icon(
                  imageVector = Icons.Rounded.AutoFixHigh,
                  contentDescription = null,
                  tint = NeonCyan,
                  modifier = Modifier.size(40.dp),
                )
                Spacer(Modifier.height(10.dp))
                Text("Upload or pick an image to edit", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                  "Or tap Edit on any generated result or history item",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                )
              }
            }
          }

          if (uiState.editChain.isNotEmpty()) {
            Text(
              "Edit History Chain (tap any step to revert source)",
              style = MaterialTheme.typography.labelMedium,
              color = TextSecondary,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(uiState.editChain, key = { it.id }) { step ->
                Card(
                  modifier = Modifier.width(84.dp).clickable { onSelectChainItem(step) },
                  shape = RoundedCornerShape(10.dp),
                  border = BorderStroke(1.dp, BorderSubtle),
                ) {
                  AsyncImage(
                    model = File(step.localFilePath),
                    contentDescription = step.editPrompt ?: step.prompt,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                  )
                }
              }
            }
          }
        }
      }

      // Edit Prompt Card
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, BorderSubtle),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Editing Instruction", style = MaterialTheme.typography.titleMedium)

          OutlinedTextField(
            value = uiState.editInstruction,
            onValueChange = onEditInstructionChange,
            placeholder = {
              Text(
                "e.g. Change the background to a rainy neon city and warm up the lighting...",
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
            modifier = Modifier.fillMaxWidth().testTag("editor_prompt_input"),
          )

          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PromptExamples.editing) { chip ->
              Surface(
                onClick = { onEditInstructionChange(chip) },
                shape = RoundedCornerShape(999.dp),
                color = SurfaceGlass,
                border = BorderStroke(1.dp, BorderSubtle),
              ) {
                Text(
                  text = chip,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.widthIn(max = 220.dp).padding(horizontal = 12.dp, vertical = 7.dp),
                )
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Preserve core subject details", style = MaterialTheme.typography.titleSmall)
              Text(
                "Maintains framing & subject identity where possible",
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
      }

      val applyLabel =
        when {
          uiState.isEditing -> "Applying Changes..."
          uiState.isLockedByQuota ->
            "Limit Reached • ${formatCooldownTimer(uiState.remainingCooldownSeconds)}"
          else -> "Apply Changes"
        }

      GradientPrimaryButton(
        text = applyLabel,
        onClick = onApplyEdit,
        enabled =
          !uiState.isLockedByQuota &&
            uiState.editorSourceImage != null &&
            uiState.editInstruction.isNotBlank(),
        isLoading = uiState.isEditing,
        testTag = "editor_apply_button",
      )

      Spacer(Modifier.height(16.dp))
    }
  }
}
