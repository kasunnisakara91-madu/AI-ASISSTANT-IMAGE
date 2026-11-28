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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.GeneratedImageItem
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FullscreenImageViewerDialog
import com.example.ui.components.QuotaStatusBanner
import com.example.ui.components.formatCooldownTimer
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SuccessContainer
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceGlass
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletContainer
import com.example.ui.theme.VioletSoft
import com.example.ui.viewmodel.StudioUiState
import java.io.File

@Composable
fun ResultsScreen(
  uiState: StudioUiState,
  onSelectIndex: (Int) -> Unit,
  onDownload: (GeneratedImageItem) -> Unit,
  onShare: (GeneratedImageItem) -> Unit,
  onEdit: (GeneratedImageItem) -> Unit,
  onRegenerate: (GeneratedImageItem) -> Unit,
  onCopyPromptToast: () -> Unit,
  onBack: () -> Unit,
  onOpenSettings: () -> Unit,
  onDismissError: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val clipboardManager = LocalClipboardManager.current
  val currentItem = uiState.activeResults.getOrNull(uiState.selectedResultIndex)
  var showFullscreen by remember { mutableStateOf(false) }

  if (showFullscreen && currentItem != null) {
    FullscreenImageViewerDialog(
      localFilePath = currentItem.localFilePath,
      prompt = currentItem.editPrompt ?: currentItem.prompt,
      onDismiss = { showFullscreen = false },
    )
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
      modifier =
        Modifier.widthIn(max = 680.dp)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onBack) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Back",
              tint = TextPrimary,
            )
          }
          Column {
            Text("Image Results", style = MaterialTheme.typography.headlineMedium)
            Text(
              text =
                if (currentItem?.isEdited == true) "Edited Result"
                else "Generated Creation",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(999.dp),
          color = SuccessContainer,
          border = BorderStroke(1.dp, SuccessEmerald.copy(alpha = 0.45f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = SuccessEmerald,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = "Saved to History",
              style = MaterialTheme.typography.labelSmall,
              color = SuccessEmerald,
            )
          }
        }
      }

      QuotaStatusBanner(
        quota = uiState.quotaStatus,
        remainingCooldownSeconds = uiState.remainingCooldownSeconds,
      )

      ErrorBanner(
        message = uiState.errorMessage,
        isModelError = uiState.isModelError,
        onDismiss = onDismissError,
        onOpenSettings = onOpenSettings,
      )

      if (currentItem == null) {
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
          border = BorderStroke(1.dp, BorderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              tint = NeonCyan,
              modifier = Modifier.size(40.dp),
            )
            Text("No generated image selected", style = MaterialTheme.typography.titleMedium)
            Text(
              "Generate a new image or select one from your History tab.",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }
        }
      } else {
        // Main Preview Card
        Card(
          shape = RoundedCornerShape(22.dp),
          colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
          border = BorderStroke(1.dp, BorderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(modifier = Modifier.fillMaxWidth()) {
            AsyncImage(
              model = File(currentItem.localFilePath),
              contentDescription = currentItem.editPrompt ?: currentItem.prompt,
              contentScale = ContentScale.Fit,
              modifier =
                Modifier.fillMaxWidth()
                  .height(340.dp)
                  .clip(RoundedCornerShape(22.dp))
                  .clickable { showFullscreen = true },
            )
            Surface(
              onClick = { showFullscreen = true },
              shape = CircleShape,
              color = ObsidianBg.copy(alpha = 0.78f),
              border = BorderStroke(1.dp, BorderSubtle),
              modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).size(42.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.Fullscreen,
                  contentDescription = "Fullscreen viewer",
                  tint = TextPrimary,
                )
              }
            }
          }
        }

        if (uiState.activeResults.size > 1) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(uiState.activeResults) { idx, item ->
              val selected = idx == uiState.selectedResultIndex
              Card(
                modifier = Modifier.width(86.dp).clickable { onSelectIndex(idx) },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(2.dp, if (selected) NeonCyan else BorderSubtle),
              ) {
                AsyncImage(
                  model = File(item.localFilePath),
                  contentDescription = "Result ${idx + 1}",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                )
              }
            }
          }
        }

        // Action Grid
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          FilledTonalButton(
            onClick = { onDownload(currentItem) },
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = VioletContainer,
                contentColor = TextPrimary,
              ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("result_download_button"),
          ) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Download")
          }

          FilledTonalButton(
            onClick = { onShare(currentItem) },
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = SurfaceGlass,
                contentColor = TextPrimary,
              ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("result_share_button"),
          ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Share")
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = { onEdit(currentItem) },
            border = BorderStroke(1.dp, ElectricViolet),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("result_edit_button"),
          ) {
            Icon(
              Icons.Rounded.AutoFixHigh,
              contentDescription = null,
              tint = VioletSoft,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Edit Image")
          }

          OutlinedButton(
            onClick = { onRegenerate(currentItem) },
            enabled = !uiState.isLockedByQuota && !uiState.isGenerating,
            border =
              BorderStroke(
                1.dp,
                if (uiState.isLockedByQuota) BorderSubtle else NeonCyan,
              ),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("result_regenerate_button"),
          ) {
            Icon(
              Icons.Rounded.Refresh,
              contentDescription = null,
              tint = if (uiState.isLockedByQuota) TextSecondary else NeonCyan,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              if (uiState.isLockedByQuota) formatCooldownTimer(uiState.remainingCooldownSeconds)
              else "Regenerate"
            )
          }
        }

        // Prompt & Metadata Card
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
          border = BorderStroke(1.dp, BorderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Prompt Details", style = MaterialTheme.typography.titleMedium)
              OutlinedButton(
                onClick = {
                  val textToCopy = currentItem.editPrompt ?: currentItem.prompt
                  clipboardManager.setText(AnnotatedString(textToCopy))
                  onCopyPromptToast()
                },
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(10.dp),
              ) {
                Icon(
                  Icons.Rounded.ContentCopy,
                  contentDescription = "Copy prompt",
                  tint = NeonCyan,
                  modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Copy Prompt", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
              }
            }

            if (!currentItem.editPrompt.isNullOrBlank()) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text("Editing Prompt", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                  Text(currentItem.editPrompt, style = MaterialTheme.typography.bodyMedium)
                }
              }
            }

            Surface(
              shape = RoundedCornerShape(12.dp),
              color = SurfaceDark,
              border = BorderStroke(1.dp, BorderSubtle),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Original Prompt", style = MaterialTheme.typography.labelSmall, color = VioletSoft)
                Text(currentItem.prompt, style = MaterialTheme.typography.bodyMedium)
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              MetaBadge(currentItem.styleLabel)
              MetaBadge(currentItem.aspectRatio)
              MetaBadge(currentItem.quality)
              MetaBadge(currentItem.modelUsed)
            }
          }
        }
      }

      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun MetaBadge(text: String) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = SurfaceGlass,
    border = BorderStroke(1.dp, BorderSubtle),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}
