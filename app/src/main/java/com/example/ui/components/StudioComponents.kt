package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.QuotaSource
import com.example.data.model.QuotaStatus
import com.example.data.model.ReferenceImageItem
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceGlass
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer
import java.io.File
import java.util.Locale

fun formatCooldownTimer(seconds: Int): String {
  val safe = seconds.coerceAtLeast(0)
  val mins = safe / 60
  val secs = safe % 60
  return String.format(Locale.US, "%02d:%02d", mins, secs)
}

fun formatFileSize(bytes: Long): String {
  if (bytes < 1024) return "$bytes B"
  val kb = bytes / 1024.0
  if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
  return String.format(Locale.US, "%.1f MB", kb / 1024.0)
}

@Composable
fun QuotaStatusBanner(
  quota: QuotaStatus,
  remainingCooldownSeconds: Int,
  modifier: Modifier = Modifier,
) {
  val isLocked = quota.isCooldownActive || quota.remaining <= 0
  val accentColor =
    when {
      isLocked -> WarningAmber
      quota.remaining <= 2 -> WarningAmber
      else -> NeonCyan
    }

  Card(
    modifier = modifier.fillMaxWidth().testTag("quota_status_banner"),
    shape = RoundedCornerShape(18.dp),
    colors =
      CardDefaults.cardColors(
        containerColor = if (isLocked) WarningContainer.copy(alpha = 0.65f) else SurfaceElevated
      ),
    border =
      BorderStroke(
        width = 1.dp,
        color = if (isLocked) WarningAmber.copy(alpha = 0.55f) else BorderSubtle,
      ),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier =
              Modifier.size(34.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = if (isLocked) Icons.Rounded.LockClock else Icons.Rounded.AutoAwesome,
              contentDescription = if (isLocked) "Cooldown active" else "Remaining generation quota",
              tint = accentColor,
              modifier = Modifier.size(18.dp),
            )
          }
          Column {
            Text(
              text = if (isLocked) "IMAGE LIMIT REACHED" else "Images remaining",
              style = MaterialTheme.typography.titleSmall,
              color = if (isLocked) WarningAmber else TextPrimary,
            )
            Text(
              text =
                if (quota.source == QuotaSource.SERVER_BACKEND) {
                  "Server-enforced • 7 per 20 min"
                } else {
                  "Quota guard • 7 per 20 min"
                },
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = accentColor.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        ) {
          Text(
            text =
              if (isLocked) formatCooldownTimer(remainingCooldownSeconds)
              else "${quota.remaining}/${quota.limit}",
            style =
              MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
              ),
            color = accentColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
      }

      LinearProgressIndicator(
        progress = { (quota.remaining.toFloat() / quota.limit.coerceAtLeast(1).toFloat()) },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
        color = accentColor,
        trackColor = SurfaceGlass,
      )

      if (isLocked) {
        Text(
          text =
            "You have generated 7 images. Generation, editing, and regeneration will unlock automatically when the 20-minute cooldown finishes.",
          style = MaterialTheme.typography.bodySmall,
          color = TextPrimary.copy(alpha = 0.88f),
        )
      }
    }
  }
}

@Composable
fun GradientPrimaryButton(
  text: String,
  onClick: () -> Unit,
  enabled: Boolean,
  isLoading: Boolean,
  modifier: Modifier = Modifier,
  testTag: String = "primary_action_button",
) {
  val brush =
    if (enabled && !isLoading) {
      Brush.horizontalGradient(listOf(ElectricViolet, NeonCyan))
    } else {
      Brush.horizontalGradient(listOf(SurfaceGlass, SurfaceGlass))
    }

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .height(54.dp)
        .clip(RoundedCornerShape(16.dp))
        .background(brush)
        .clickable(enabled = enabled && !isLoading, onClick = onClick)
        .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      color = if (enabled && !isLoading) TextPrimary else TextMuted,
    )
  }
}

@Composable
fun ErrorBanner(
  message: String?,
  isModelError: Boolean,
  onDismiss: () -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(visible = !message.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
    if (!message.isNullOrBlank()) {
      Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ErrorContainer),
        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.55f)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = "Error",
              tint = ErrorCoral,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = message,
              style = MaterialTheme.typography.bodyMedium,
              color = TextPrimary,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Dismiss error",
                tint = TextSecondary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
          if (isModelError) {
            OutlinedButton(
              onClick = onOpenSettings,
              border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.6f)),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text("Configure Model in Settings", style = MaterialTheme.typography.labelMedium)
            }
          }
        }
      }
    }
  }
}

@Composable
fun ReferenceThumbnailCard(
  item: ReferenceImageItem,
  onRemove: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.width(128.dp),
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = SurfaceGlass),
    border = BorderStroke(1.dp, BorderSubtle),
  ) {
    Column {
      Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
        AsyncImage(
          model = File(item.localCachePath),
          contentDescription = "Reference preview ${item.fileName}",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)),
        )
        Surface(
          onClick = onRemove,
          shape = CircleShape,
          color = ObsidianBg.copy(alpha = 0.78f),
          modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Remove reference image",
              tint = TextPrimary,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
      Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
        Text(
          text = item.fileName,
          style = MaterialTheme.typography.bodySmall,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${item.mimeType.substringAfter('/').uppercase()} • ${formatFileSize(item.sizeBytes)}",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
          maxLines = 1,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageSourcePickerSheet(
  onDismiss: () -> Unit,
  onPickGallery: () -> Unit,
  onPickFile: () -> Unit,
  onOpenCamera: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = SurfaceElevated,
    contentColor = TextPrimary,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("Select Reference Image", style = MaterialTheme.typography.headlineSmall)
      Text(
        "Supports JPG, JPEG, PNG, and WEBP up to 20 MB.",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
      )
      Spacer(Modifier.height(4.dp))

      PickerOptionRow(
        icon = Icons.Rounded.PhotoLibrary,
        title = "Photo Gallery",
        subtitle = "Zero-permission Android Photo Picker",
        accent = ElectricViolet,
        onClick = {
          onDismiss()
          onPickGallery()
        },
        testTag = "pick_gallery_option",
      )

      PickerOptionRow(
        icon = Icons.Rounded.FolderOpen,
        title = "Files & Documents",
        subtitle = "Browse phone storage and downloads",
        accent = NeonCyan,
        onClick = {
          onDismiss()
          onPickFile()
        },
        testTag = "pick_file_option",
      )

      PickerOptionRow(
        icon = Icons.Rounded.CameraAlt,
        title = "Camera Capture",
        subtitle = "Take a fresh photo to edit or transform",
        accent = SuccessEmerald,
        onClick = {
          onDismiss()
          onOpenCamera()
        },
        testTag = "pick_camera_option",
      )
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun PickerOptionRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  accent: Color,
  onClick: () -> Unit,
  testTag: String,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color = SurfaceGlass,
    border = BorderStroke(1.dp, BorderSubtle),
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Box(
        modifier =
          Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(imageVector = icon, contentDescription = title, tint = accent)
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
      }
    }
  }
}

@Composable
fun FullscreenImageViewerDialog(
  localFilePath: String,
  prompt: String,
  onDismiss: () -> Unit,
) {
  var scale by remember { mutableFloatStateOf(1f) }
  var offset by remember { mutableStateOf(Offset.Zero) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.96f)).pointerInput(Unit) {
          detectTransformGestures { _, pan, zoom, _ ->
            scale = (scale * zoom).coerceIn(1f, 4f)
            offset = if (scale > 1f) offset + pan else Offset.Zero
          }
        }
    ) {
      AsyncImage(
        model = File(localFilePath),
        contentDescription = "Fullscreen preview",
        contentScale = ContentScale.Fit,
        modifier =
          Modifier.fillMaxSize().graphicsLayer(
            scaleX = scale,
            scaleY = scale,
            translationX = offset.x,
            translationY = offset.y,
          ),
      )

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .align(Alignment.TopCenter)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = ObsidianBg.copy(alpha = 0.72f),
        ) {
          Text(
            text = if (scale > 1.05f) "Pinch to zoom (${String.format(Locale.US, "%.1fx", scale)})" else "Pinch to zoom",
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
        Surface(
          onClick = onDismiss,
          shape = CircleShape,
          color = ObsidianBg.copy(alpha = 0.8f),
          modifier = Modifier.size(44.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Close fullscreen preview",
              tint = TextPrimary,
            )
          }
        }
      }

      if (prompt.isNotBlank()) {
        Surface(
          modifier =
            Modifier.align(Alignment.BottomCenter)
              .fillMaxWidth()
              .padding(16.dp),
          shape = RoundedCornerShape(16.dp),
          color = ObsidianBg.copy(alpha = 0.82f),
          border = BorderStroke(1.dp, BorderSubtle),
        ) {
          Text(
            text = prompt,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(14.dp),
          )
        }
      }
    }
  }
}
