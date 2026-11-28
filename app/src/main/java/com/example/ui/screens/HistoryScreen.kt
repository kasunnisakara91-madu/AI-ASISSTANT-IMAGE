package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.GeneratedImageItem
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceGlass
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletSoft
import com.example.ui.viewmodel.StudioUiState
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
  uiState: StudioUiState,
  onOpenInResults: (GeneratedImageItem) -> Unit,
  onEditItem: (GeneratedImageItem) -> Unit,
  onRegenerateItem: (GeneratedImageItem) -> Unit,
  onDownloadItem: (GeneratedImageItem) -> Unit,
  onDeleteItem: (GeneratedImageItem) -> Unit,
  modifier: Modifier = Modifier,
) {
  var inspectingItem by remember { mutableStateOf<GeneratedImageItem?>(null) }

  if (inspectingItem != null) {
    val item = inspectingItem!!
    ModalBottomSheet(
      onDismissRequest = { inspectingItem = null },
      containerColor = SurfaceElevated,
      contentColor = TextPrimary,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = if (item.isEdited) "Edited Image Details" else "Generation Details",
          style = MaterialTheme.typography.headlineSmall,
        )
        Text(
          text = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(item.createdAtMs)),
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = SurfaceDark,
          border = BorderStroke(1.dp, BorderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!item.editPrompt.isNullOrBlank()) {
              Text("Edit: ${item.editPrompt}", style = MaterialTheme.typography.bodyMedium, color = NeonCyan)
            }
            Text("Prompt: ${item.prompt}", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(
              "${item.styleLabel} • ${item.aspectRatio} • ${item.quality} • ${item.modelUsed}",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = {
              inspectingItem = null
              onEditItem(item)
            },
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Edit")
          }
          OutlinedButton(
            onClick = {
              inspectingItem = null
              onRegenerateItem(item)
            },
            enabled = !uiState.isLockedByQuota,
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Regenerate")
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = {
              inspectingItem = null
              onDownloadItem(item)
            },
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Download")
          }
          OutlinedButton(
            onClick = {
              inspectingItem = null
              onDeleteItem(item)
            },
            border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.6f)),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              Icons.Rounded.DeleteOutline,
              contentDescription = null,
              tint = ErrorCoral,
              modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Delete", color = ErrorCoral)
          }
        }
        Spacer(Modifier.height(14.dp))
      }
    }
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
      modifier =
        Modifier.widthIn(max = 900.dp)
          .fillMaxSize()
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text("Image History", style = MaterialTheme.typography.headlineMedium)
          Text(
            "${uiState.historyItems.size} locally stored image(s)",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
      }

      if (uiState.historyItems.isEmpty()) {
        Card(
          shape = RoundedCornerShape(22.dp),
          colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
          border = BorderStroke(1.dp, BorderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Collections,
              contentDescription = null,
              tint = VioletSoft,
              modifier = Modifier.size(44.dp),
            )
            Text("No creations yet", style = MaterialTheme.typography.titleMedium)
            Text(
              "Images you generate or edit are stored privately on your device so you can revisit, download, or continue editing anytime.",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }
        }
      } else {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 156.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          contentPadding = PaddingValues(bottom = 20.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          items(uiState.historyItems, key = { it.id }) { item ->
            Card(
              shape = RoundedCornerShape(18.dp),
              colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
              border = BorderStroke(1.dp, BorderSubtle),
              modifier = Modifier.fillMaxWidth().clickable { onOpenInResults(item) },
            ) {
              Column {
                Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
                  AsyncImage(
                    model = File(item.localFilePath),
                    contentDescription = item.editPrompt ?: item.prompt,
                    contentScale = ContentScale.Crop,
                    modifier =
                      Modifier.fillMaxSize()
                        .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)),
                  )
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ObsidianBg.copy(alpha = 0.78f),
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                  ) {
                    Text(
                      text = if (item.isEdited) "Edited" else item.styleLabel,
                      style = MaterialTheme.typography.labelSmall,
                      color = if (item.isEdited) NeonCyan else VioletSoft,
                      modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                  }
                  Surface(
                    onClick = { onDeleteItem(item) },
                    shape = CircleShape,
                    color = ObsidianBg.copy(alpha = 0.78f),
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(30.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete history item",
                        tint = ErrorCoral,
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                }
                Column(
                  modifier =
                    Modifier.fillMaxWidth()
                      .clickable { inspectingItem = item }
                      .padding(12.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = item.editPrompt ?: item.prompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "${item.aspectRatio} • ${item.quality}",
                      style = MaterialTheme.typography.labelSmall,
                      color = TextSecondary,
                    )
                    Text(
                      text = "Details",
                      style = MaterialTheme.typography.labelSmall,
                      color = ElectricViolet,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
