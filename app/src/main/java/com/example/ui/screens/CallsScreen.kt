package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.AddIcCall
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CallLogItem
import com.example.data.model.ContactItem
import com.example.data.model.UserSummary
import com.example.data.remote.JsonParsers
import com.example.ui.components.UserAvatar
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.BlueSky
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.LocalChatLankaColors
import com.example.ui.theme.OnlineGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallsScreen(
  currentUserId: String,
  apiUrl: String,
  callLogs: List<CallLogItem>,
  contacts: List<ContactItem>,
  onStartVoiceCall: (UserSummary) -> Unit,
  onStartVideoCall: (UserSummary) -> Unit,
  onOpenUserProfile: (UserSummary) -> Unit,
) {
  var showPickerDialog by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        title = {
          Column {
            Text("Calls", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
              text = "WebRTC encrypted voice & video calls",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
      )
    },
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showPickerDialog = true },
        containerColor = BluePrimary,
        contentColor = Color.White,
        modifier = Modifier.testTag("new_call_fab"),
      ) {
        Icon(Icons.Filled.AddIcCall, contentDescription = "Start new call")
      }
    },
  ) { innerPadding ->
    if (callLogs.isEmpty()) {
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.padding(32.dp),
        ) {
          Icon(Icons.Filled.Call, contentDescription = null, tint = BlueSky, modifier = Modifier.size(54.dp))
          Text("No recent calls", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
          Text(
            text = "Tap the call button below or inside any chat to start a WebRTC voice or video call.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentPadding = PaddingValues(bottom = 88.dp),
      ) {
        items(callLogs, key = { it.id }) { log ->
          val peer = log.peer(currentUserId)
          val isMissedOrRejected = log.status == "missed" || log.status == "rejected"
          val statusColor = if (isMissedOrRejected) ErrorCoral else OnlineGreen

          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable { onOpenUserProfile(peer) }
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("call_log_${log.id}"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            UserAvatar(
              name = peer.profileName,
              avatarUrl = peer.avatarUrl,
              apiUrl = apiUrl,
              size = 48.dp,
              isOnline = peer.isOnline,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = peer.profileName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isMissedOrRejected) ErrorCoral else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector =
                    when {
                      isMissedOrRejected && log.direction == "incoming" -> Icons.Filled.CallMissed
                      log.direction == "outgoing" -> Icons.AutoMirrored.Filled.CallMade
                      else -> Icons.AutoMirrored.Filled.CallReceived
                    },
                  contentDescription = null,
                  tint = statusColor,
                  modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                val durationLabel =
                  if (log.durationSec > 0) " (${JsonParsers.formatDuration(log.durationSec)})" else ""
                Text(
                  text = "${JsonParsers.formatChatListTime(log.startedAt)} • ${log.status}$durationLabel",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            IconButton(onClick = { onStartVoiceCall(peer) }) {
              Icon(Icons.Filled.Call, contentDescription = "Voice call ${peer.profileName}", tint = OnlineGreen)
            }
            IconButton(onClick = { onStartVideoCall(peer) }) {
              Icon(Icons.Filled.Videocam, contentDescription = "Video call ${peer.profileName}", tint = BlueSky)
            }
          }
          HorizontalDivider(
            color = LocalChatLankaColors.current.subtleBorder.copy(alpha = 0.5f),
            modifier = Modifier.padding(start = 76.dp),
          )
        }
      }
    }
  }

  if (showPickerDialog) {
    AlertDialog(
      onDismissRequest = { showPickerDialog = false },
      title = { Text("Start WebRTC Call", fontWeight = FontWeight.Bold) },
      text = {
        if (contacts.isEmpty()) {
          Text("Add contacts in the Contacts tab first to call them.")
        } else {
          LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
            items(contacts, key = { it.id }) { contact ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                UserAvatar(
                  name = contact.user.profileName,
                  avatarUrl = contact.user.avatarUrl,
                  apiUrl = apiUrl,
                  size = 40.dp,
                  isOnline = contact.user.isOnline,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                  text = contact.user.profileName,
                  style = MaterialTheme.typography.bodyLarge,
                  modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                  showPickerDialog = false
                  onStartVoiceCall(contact.user)
                }) {
                  Icon(Icons.Filled.Call, contentDescription = "Voice call", tint = OnlineGreen)
                }
                IconButton(onClick = {
                  showPickerDialog = false
                  onStartVideoCall(contact.user)
                }) {
                  Icon(Icons.Filled.Videocam, contentDescription = "Video call", tint = BlueSky)
                }
              }
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { showPickerDialog = false }) { Text("Close") }
      },
    )
  }
}
