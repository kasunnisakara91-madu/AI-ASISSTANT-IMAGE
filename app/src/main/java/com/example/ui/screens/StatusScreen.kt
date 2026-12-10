package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.StatusItem
import com.example.data.model.UserSummary
import com.example.data.remote.JsonParsers
import com.example.ui.components.UserAvatar
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.BlueSky
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.NavyElevated

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusScreen(
  currentUser: UserSummary?,
  apiUrl: String,
  statuses: List<StatusItem>,
  isUploading: Boolean,
  onPostTextStatus: (text: String, bgHex: String) -> Unit,
  onPostImageStatus: (uri: Uri, caption: String) -> Unit,
  onMarkViewed: (statusId: String) -> Unit,
  onDeleteStatus: (statusId: String) -> Unit,
) {
  var showTextComposer by remember { mutableStateOf(false) }
  var pendingImageUri by remember { mutableStateOf<Uri?>(null) }
  var viewingStatus by remember { mutableStateOf<StatusItem?>(null) }

  val imagePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) pendingImageUri = uri
    }

  val myStatuses = remember(statuses, currentUser) {
    statuses.filter { it.user.id == currentUser?.id }
  }
  val otherStatuses = remember(statuses, currentUser) {
    statuses.filter { it.user.id != currentUser?.id }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        title = {
          Column {
            Text("Status", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
              text = "24-hour text and photo updates",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
      )
    },
    floatingActionButton = {
      Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        SmallFloatingActionButton(
          onClick = { showTextComposer = true },
          containerColor = NavyElevated,
          contentColor = BlueSky,
          modifier = Modifier.testTag("new_text_status_fab"),
        ) {
          Icon(Icons.Filled.Edit, contentDescription = "Post text status")
        }
        FloatingActionButton(
          onClick = {
            imagePicker.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          containerColor = BluePrimary,
          contentColor = Color.White,
          modifier = Modifier.testTag("new_image_status_fab"),
        ) {
          Icon(Icons.Filled.Image, contentDescription = "Post image status")
        }
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      if (isUploading) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = BlueSky)
      }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 120.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            modifier =
              Modifier.fillMaxWidth()
                .clickable {
                  val latest = myStatuses.firstOrNull()
                  if (latest != null) viewingStatus = latest else showTextComposer = true
                }
                .testTag("my_status_card"),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier =
                  Modifier.size(56.dp)
                    .clip(CircleShape)
                    .border(
                      width = 2.dp,
                      color = if (myStatuses.isNotEmpty()) BlueSky else Color.Transparent,
                      shape = CircleShape,
                    )
                    .padding(3.dp)
              ) {
                UserAvatar(
                  name = currentUser?.profileName ?: "Me",
                  avatarUrl = currentUser?.avatarUrl.orEmpty(),
                  apiUrl = apiUrl,
                  size = 50.dp,
                  showOnlineDot = false,
                )
              }
              Spacer(modifier = Modifier.width(14.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "My Status",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text =
                    if (myStatuses.isEmpty()) "Tap to share a text or photo status"
                    else "${myStatuses.size} active update(s) • Tap to view",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        if (myStatuses.isNotEmpty()) {
          item {
            Text(
              text = "My Updates",
              style = MaterialTheme.typography.labelLarge,
              color = BlueSky,
              modifier = Modifier.padding(top = 6.dp),
            )
          }
          items(myStatuses, key = { it.id }) { status ->
            StatusRowCard(
              status = status,
              apiUrl = apiUrl,
              isMine = true,
              onClick = { viewingStatus = status },
            )
          }
        }

        item {
          Text(
            text = "Recent Updates",
            style = MaterialTheme.typography.labelLarge,
            color = BlueSky,
            modifier = Modifier.padding(top = 8.dp),
          )
        }

        if (otherStatuses.isEmpty()) {
          item {
            Text(
              text = "No recent status updates from your contacts.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(vertical = 8.dp),
            )
          }
        } else {
          items(otherStatuses, key = { it.id }) { status ->
            StatusRowCard(
              status = status,
              apiUrl = apiUrl,
              isMine = false,
              onClick = { viewingStatus = status },
            )
          }
        }
      }
    }
  }

  if (showTextComposer) {
    CreateTextStatusDialog(
      onPost = { text, hex ->
        onPostTextStatus(text, hex)
        showTextComposer = false
      },
      onDismiss = { showTextComposer = false },
    )
  }

  pendingImageUri?.let { uri ->
    CreateImageStatusDialog(
      imageUri = uri,
      onPost = { caption ->
        onPostImageStatus(uri, caption)
        pendingImageUri = null
      },
      onDismiss = { pendingImageUri = null },
    )
  }

  viewingStatus?.let { active ->
    StatusViewerDialog(
      status = active,
      apiUrl = apiUrl,
      isMine = active.user.id == currentUser?.id,
      onViewed = { onMarkViewed(active.id) },
      onDelete = {
        onDeleteStatus(active.id)
        viewingStatus = null
      },
      onDismiss = { viewingStatus = null },
    )
  }
}

@Composable
private fun StatusRowCard(
  status: StatusItem,
  apiUrl: String,
  isMine: Boolean,
  onClick: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(54.dp)
            .clip(CircleShape)
            .border(
              width = 2.5.dp,
              color = if (!status.hasViewed && !isMine) BlueSky else Color.Gray.copy(alpha = 0.5f),
              shape = CircleShape,
            )
            .padding(3.dp)
      ) {
        if (status.type == "image" && status.mediaUrl.isNotBlank()) {
          AsyncImage(
            model = JsonParsers.resolveMediaUrl(apiUrl, status.mediaUrl),
            contentDescription = "Status thumbnail",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(CircleShape),
          )
        } else {
          Box(
            modifier =
              Modifier.fillMaxSize()
                .clip(CircleShape)
                .background(parseHexColor(status.backgroundColor)),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = status.text.take(2).uppercase(),
              color = Color.White,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = if (isMine) "My ${status.type} status" else status.user.profileName,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            when {
              status.type == "text" -> status.text
              status.caption.isNotBlank() -> status.caption
              else -> "Photo update"
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = JsonParsers.formatShortTime(status.createdAt),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (isMine) {
          Spacer(modifier = Modifier.height(2.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              Icons.Filled.Visibility,
              contentDescription = null,
              tint = BlueSky,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = status.viewCount.toString(),
              style = MaterialTheme.typography.labelSmall,
              color = BlueSky,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CreateTextStatusDialog(
  onPost: (text: String, bgHex: String) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = listOf("#1D4ED8", "#0F3B82", "#0284C7", "#0F766E", "#6D28D9", "#BE123C")
  var text by remember { mutableStateOf("") }
  var selectedHex by remember { mutableStateOf(palette.first()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("New Text Status", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(140.dp)
              .clip(RoundedCornerShape(16.dp))
              .background(parseHexColor(selectedHex))
              .padding(16.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = text.ifBlank { "Your status preview..." },
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
          palette.forEach { hex ->
            Box(
              modifier =
                Modifier.size(34.dp)
                  .clip(CircleShape)
                  .background(parseHexColor(hex))
                  .border(
                    width = if (selectedHex == hex) 3.dp else 0.dp,
                    color = Color.White,
                    shape = CircleShape,
                  )
                  .clickable { selectedHex = hex }
            )
          }
        }

        OutlinedTextField(
          value = text,
          onValueChange = { text = it },
          label = { Text("Type a status...") },
          maxLines = 4,
          modifier = Modifier.fillMaxWidth().testTag("text_status_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onPost(text.trim(), selectedHex) },
        enabled = text.isNotBlank(),
        modifier = Modifier.testTag("post_text_status_button"),
      ) {
        Text("Share")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
private fun CreateImageStatusDialog(
  imageUri: Uri,
  onPost: (caption: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var caption by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Share Photo Status", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AsyncImage(
          model = imageUri,
          contentDescription = "Selected status photo",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(14.dp)),
        )
        OutlinedTextField(
          value = caption,
          onValueChange = { caption = it },
          label = { Text("Caption (optional)") },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth().testTag("image_status_caption_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onPost(caption.trim()) },
        modifier = Modifier.testTag("post_image_status_button"),
      ) {
        Text("Share Status")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
private fun StatusViewerDialog(
  status: StatusItem,
  apiUrl: String,
  isMine: Boolean,
  onViewed: () -> Unit,
  onDelete: () -> Unit,
  onDismiss: () -> Unit,
) {
  LaunchedEffect(status.id) { onViewed() }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            if (status.type == "text") parseHexColor(status.backgroundColor) else Color.Black
          )
    ) {
      if (status.type == "image" && status.mediaUrl.isNotBlank()) {
        AsyncImage(
          model = JsonParsers.resolveMediaUrl(apiUrl, status.mediaUrl),
          contentDescription = status.caption,
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        Box(
          modifier = Modifier.fillMaxSize().padding(32.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = status.text,
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
            textAlign = TextAlign.Center,
          )
        }
      }

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .align(Alignment.TopStart)
            .background(Color.Black.copy(alpha = 0.45f))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        UserAvatar(
          name = status.user.profileName,
          avatarUrl = status.user.avatarUrl,
          apiUrl = apiUrl,
          size = 40.dp,
          showOnlineDot = false,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (isMine) "My Status" else status.user.profileName,
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = JsonParsers.formatShortTime(status.createdAt),
            color = Color.White.copy(alpha = 0.78f),
            style = MaterialTheme.typography.labelSmall,
          )
        }
        if (isMine) {
          IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = "Delete status", tint = ErrorCoral)
          }
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Filled.Close, contentDescription = "Close status", tint = Color.White)
        }
      }

      Column(
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        if (status.type == "image" && status.caption.isNotBlank()) {
          Text(
            text = status.caption,
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(6.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            Icons.Filled.Visibility,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "${status.viewCount} views",
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    }
  }
}

private fun parseHexColor(hex: String): Color {
  return try {
    Color(android.graphics.Color.parseColor(hex))
  } catch (_: Exception) {
    BluePrimary
  }
}
