package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.UserSettings
import com.example.data.model.UserSummary
import com.example.ui.components.UserAvatar
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.BlueSky
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.LocalChatLankaColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  settings: UserSettings,
  apiUrl: String,
  blockedUsers: List<UserSummary>,
  onBack: () -> Unit,
  onUpdateSettings: (UserSettings) -> Unit,
  onChangePassword: (current: String, next: String, onDone: () -> Unit) -> Unit,
  onLoadBlockedUsers: () -> Unit,
  onUnblockUser: (String) -> Unit,
  onOpenServerConfig: () -> Unit,
  onLogout: () -> Unit,
) {
  var showBlockedDialog by remember { mutableStateOf(false) }
  var showPasswordDialog by remember { mutableStateOf(false) }
  var showAboutDialog by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        title = { Text("Settings", fontWeight = FontWeight.Bold) },
      )
    }
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.widthIn(max = 600.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Appearance
        SettingsSectionCard(title = "Appearance", icon = Icons.Filled.DarkMode) {
          SettingsToggleRow(
            title = "Modern Dark Blue Mode",
            subtitle = "Use dark navy background and blue chat bubbles",
            checked = settings.darkMode,
            tag = "settings_dark_mode_switch",
            onCheckedChange = { checked -> onUpdateSettings(settings.copy(darkMode = checked)) },
          )
        }

        // Notifications
        SettingsSectionCard(title = "Notifications", icon = Icons.Filled.Notifications) {
          SettingsToggleRow(
            title = "Message Notifications",
            subtitle = "Notify for incoming private messages",
            checked = settings.notifications.messages,
            tag = "settings_notif_messages",
            onCheckedChange = { v ->
              onUpdateSettings(
                settings.copy(notifications = settings.notifications.copy(messages = v))
              )
            },
          )
          HorizontalDivider(color = LocalChatLankaColors.current.subtleBorder.copy(alpha = 0.5f))
          SettingsToggleRow(
            title = "Group Notifications",
            subtitle = "Notify for incoming group chat messages",
            checked = settings.notifications.groups,
            tag = "settings_notif_groups",
            onCheckedChange = { v ->
              onUpdateSettings(
                settings.copy(notifications = settings.notifications.copy(groups = v))
              )
            },
          )
          HorizontalDivider(color = LocalChatLankaColors.current.subtleBorder.copy(alpha = 0.5f))
          SettingsToggleRow(
            title = "Call Notifications",
            subtitle = "Show alerts for incoming WebRTC calls",
            checked = settings.notifications.calls,
            tag = "settings_notif_calls",
            onCheckedChange = { v ->
              onUpdateSettings(
                settings.copy(notifications = settings.notifications.copy(calls = v))
              )
            },
          )
          HorizontalDivider(color = LocalChatLankaColors.current.subtleBorder.copy(alpha = 0.5f))
          SettingsToggleRow(
            title = "Notification Sound",
            subtitle = "Play sound with new message alerts",
            checked = settings.notifications.sound,
            tag = "settings_notif_sound",
            onCheckedChange = { v ->
              onUpdateSettings(
                settings.copy(notifications = settings.notifications.copy(sound = v))
              )
            },
          )
        }

        // Privacy
        SettingsSectionCard(title = "Privacy", icon = Icons.Filled.Security) {
          val visOptions = listOf("everyone", "contacts", "nobody")
          SettingsActionRow(
            title = "Last Seen & Online",
            subtitle = "Currently visible to: ${settings.privacy.lastSeen}",
            tag = "settings_privacy_last_seen",
            onClick = {
              val nextIdx = (visOptions.indexOf(settings.privacy.lastSeen) + 1) % visOptions.size
              onUpdateSettings(
                settings.copy(privacy = settings.privacy.copy(lastSeen = visOptions[nextIdx]))
              )
            },
          )
          HorizontalDivider(color = LocalChatLankaColors.current.subtleBorder.copy(alpha = 0.5f))
          SettingsActionRow(
            title = "Profile Photo Visibility",
            subtitle = "Currently visible to: ${settings.privacy.profilePhoto}",
            tag = "settings_privacy_photo",
            onClick = {
              val nextIdx = (visOptions.indexOf(settings.privacy.profilePhoto) + 1) % visOptions.size
              onUpdateSettings(
                settings.copy(privacy = settings.privacy.copy(profilePhoto = visOptions[nextIdx]))
              )
            },
          )
          HorizontalDivider(color = LocalChatLankaColors.current.subtleBorder.copy(alpha = 0.5f))
          SettingsToggleRow(
            title = "Read Receipts",
            subtitle = "Show blue ticks when you read messages",
            checked = settings.privacy.readReceipts,
            tag = "settings_privacy_read_receipts",
            onCheckedChange = { v ->
              onUpdateSettings(settings.copy(privacy = settings.privacy.copy(readReceipts = v)))
            },
          )
        }

        // Account & Server
        SettingsSectionCard(title = "Account & Backend", icon = Icons.Filled.Key) {
          SettingsActionRow(
            title = "Blocked Users",
            subtitle = "Manage users you have blocked",
            tag = "settings_blocked_users",
            onClick = {
              onLoadBlockedUsers()
              showBlockedDialog = true
            },
          )
          HorizontalDivider(color = LocalChatLankaColors.current.subtleBorder.copy(alpha = 0.5f))
          SettingsActionRow(
            title = "Change Password",
            subtitle = "Update your CHAT LANKA account password",
            tag = "settings_change_password",
            onClick = { showPasswordDialog = true },
          )
          HorizontalDivider(color = LocalChatLankaColors.current.subtleBorder.copy(alpha = 0.5f))
          SettingsActionRow(
            title = "Backend Server (CHAT_LANKA_API_URL)",
            subtitle = apiUrl.ifBlank { "On-Device Mode (Tap to connect a server)" },
            tag = "settings_server_url",
            onClick = onOpenServerConfig,
          )
          HorizontalDivider(color = LocalChatLankaColors.current.subtleBorder.copy(alpha = 0.5f))
          SettingsActionRow(
            title = "About CHAT LANKA",
            subtitle = "Version 1.0 • Real-time messaging & WebRTC",
            tag = "settings_about",
            onClick = { showAboutDialog = true },
          )
        }

        Button(
          onClick = onLogout,
          colors = ButtonDefaults.buttonColors(containerColor = ErrorCoral),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("settings_logout_button"),
        ) {
          Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Log Out", fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }

  if (showBlockedDialog) {
    AlertDialog(
      onDismissRequest = { showBlockedDialog = false },
      title = { Text("Blocked Users", fontWeight = FontWeight.Bold) },
      text = {
        if (blockedUsers.isEmpty()) {
          Text("You haven't blocked any users.")
        } else {
          LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
            items(blockedUsers, key = { it.id }) { u ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                UserAvatar(
                  name = u.profileName,
                  avatarUrl = "",
                  apiUrl = apiUrl,
                  size = 38.dp,
                  showOnlineDot = false,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(u.profileName, style = MaterialTheme.typography.bodyMedium)
                  Text("@${u.username}", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = { onUnblockUser(u.id) }) {
                  Text("Unblock")
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showBlockedDialog = false }) { Text("Close") }
      },
    )
  }

  if (showPasswordDialog) {
    ChangePasswordDialog(
      onSubmit = { current, next ->
        onChangePassword(current, next) { showPasswordDialog = false }
      },
      onDismiss = { showPasswordDialog = false },
    )
  }

  if (showAboutDialog) {
    AlertDialog(
      onDismissRequest = { showAboutDialog = false },
      icon = { Icon(Icons.Filled.Info, contentDescription = null, tint = BlueSky) },
      title = { Text("About CHAT LANKA", fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "CHAT LANKA is a Modern Dark Blue messaging, group chat, and 24h status app that works standalone in On-Device Mode or connects to a Node.js, Socket.IO, and MongoDB server for cross-device real-time messaging and WebRTC calls.",
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        TextButton(onClick = { showAboutDialog = false }) { Text("OK") }
      },
    )
  }
}

@Composable
private fun SettingsSectionCard(
  title: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  content: @Composable () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = RoundedCornerShape(18.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
      Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(icon, contentDescription = null, tint = BlueSky)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          color = BlueSky,
          fontWeight = FontWeight.SemiBold,
        )
      }
      content()
    }
  }
}

@Composable
private fun SettingsToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  tag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable { onCheckedChange(!checked) }
        .padding(horizontal = 16.dp, vertical = 10.dp)
        .testTag(tag),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
      Text(
        subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(modifier = Modifier.width(12.dp))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun SettingsActionRow(
  title: String,
  subtitle: String,
  tag: String,
  onClick: () -> Unit,
) {
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .testTag(tag),
  ) {
    Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    Text(
      subtitle,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun ChangePasswordDialog(
  onSubmit: (current: String, next: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var currentPass by remember { mutableStateOf("") }
  var newPass by remember { mutableStateOf("") }
  var confirmPass by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Change Password", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = currentPass,
          onValueChange = { currentPass = it },
          label = { Text("Current Password") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("current_password_input"),
        )
        OutlinedTextField(
          value = newPass,
          onValueChange = { newPass = it },
          label = { Text("New Password (min 6 chars)") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("new_password_input"),
        )
        OutlinedTextField(
          value = confirmPass,
          onValueChange = { confirmPass = it },
          label = { Text("Confirm New Password") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          isError = confirmPass.isNotBlank() && confirmPass != newPass,
          modifier = Modifier.fillMaxWidth().testTag("confirm_new_password_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSubmit(currentPass, newPass) },
        enabled =
          currentPass.isNotBlank() && newPass.length >= 6 && newPass == confirmPass,
        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
        modifier = Modifier.testTag("confirm_change_password_button"),
      ) {
        Text("Update")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
