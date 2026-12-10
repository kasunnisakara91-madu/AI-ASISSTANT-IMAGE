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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ContactItem
import com.example.data.model.UserSummary
import com.example.data.remote.JsonParsers
import com.example.ui.components.UserAvatar
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.BlueSky
import com.example.ui.theme.LocalChatLankaColors
import com.example.ui.theme.OnlineGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
  apiUrl: String,
  contacts: List<ContactItem>,
  searchResults: List<UserSummary>,
  isSearching: Boolean,
  onSearchUsers: (String) -> Unit,
  onAddContactByUser: (UserSummary) -> Unit,
  onAddContactByIdentifier: (String) -> Unit,
  onRemoveContact: (String) -> Unit,
  onStartPrivateChat: (UserSummary) -> Unit,
  onStartVoiceCall: (UserSummary) -> Unit,
  onStartVideoCall: (UserSummary) -> Unit,
  onOpenUserProfile: (UserSummary) -> Unit,
) {
  var query by remember { mutableStateOf("") }
  var showAddDialog by remember { mutableStateOf(false) }

  LaunchedEffect(query) {
    onSearchUsers(query)
  }

  val savedUserIds = remember(contacts) { contacts.map { it.user.id }.toSet() }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        title = {
          Column {
            Text("Contacts", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
              text = "${contacts.size} saved on CHAT LANKA",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          IconButton(
            onClick = { showAddDialog = true },
            modifier = Modifier.testTag("open_add_contact_dialog"),
          ) {
            Icon(Icons.Filled.PersonAdd, contentDescription = "Add contact by number or username")
          }
        },
      )
    },
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showAddDialog = true },
        containerColor = BluePrimary,
        contentColor = Color.White,
        modifier = Modifier.testTag("add_contact_fab"),
      ) {
        Icon(Icons.Filled.PersonAdd, contentDescription = "Add contact")
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Search by WhatsApp phone or @username...") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
          if (query.isNotBlank()) {
            IconButton(onClick = { query = "" }) {
              Icon(Icons.Filled.Close, contentDescription = "Clear")
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("contacts_search_input"),
      )

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 88.dp),
      ) {
        if (query.isNotBlank()) {
          item {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Directory Results",
                style = MaterialTheme.typography.labelLarge,
                color = BlueSky,
              )
              if (isSearching) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              }
            }
          }

          if (!isSearching && searchResults.isEmpty()) {
            item {
              Text(
                text = "No CHAT LANKA user matched \"$query\".",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
              )
            }
          } else {
            items(searchResults, key = { "search_${it.id}" }) { user ->
              val isSaved = savedUserIds.contains(user.id)
              ContactUserRow(
                user = user,
                apiUrl = apiUrl,
                isSavedContact = isSaved,
                onOpenProfile = { onOpenUserProfile(user) },
                onChat = { onStartPrivateChat(user) },
                onVoiceCall = { onStartVoiceCall(user) },
                onVideoCall = { onStartVideoCall(user) },
                onAddContact = if (!isSaved) ({ onAddContactByUser(user) }) else null,
                onRemoveContact = null,
              )
              HorizontalDivider(
                color = LocalChatLankaColors.current.subtleBorder.copy(alpha = 0.5f),
                modifier = Modifier.padding(start = 76.dp),
              )
            }
          }
        }

        item {
          Text(
            text = "Saved Contacts",
            style = MaterialTheme.typography.labelLarge,
            color = BlueSky,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
          )
        }

        if (contacts.isEmpty()) {
          item {
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              shape = RoundedCornerShape(18.dp),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
              Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = "Find Friends via WhatsApp Number",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text =
                    "Search any registered CHAT LANKA member by their WhatsApp phone number (e.g. +94771234567) or username to start private chats and WebRTC calls.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                  onClick = { showAddDialog = true },
                  colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                ) {
                  Icon(Icons.Filled.PersonAdd, contentDescription = null)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text("Add First Contact")
                }
              }
            }
          }
        } else {
          items(contacts, key = { it.id }) { contact ->
            ContactUserRow(
              user = contact.user,
              apiUrl = apiUrl,
              isSavedContact = true,
              onOpenProfile = { onOpenUserProfile(contact.user) },
              onChat = { onStartPrivateChat(contact.user) },
              onVoiceCall = { onStartVoiceCall(contact.user) },
              onVideoCall = { onStartVideoCall(contact.user) },
              onAddContact = null,
              onRemoveContact = { onRemoveContact(contact.id) },
            )
            HorizontalDivider(
              color = LocalChatLankaColors.current.subtleBorder.copy(alpha = 0.5f),
              modifier = Modifier.padding(start = 76.dp),
            )
          }
        }
      }
    }
  }

  if (showAddDialog) {
    AddContactDialog(
      onAdd = { identifier ->
        onAddContactByIdentifier(identifier)
        showAddDialog = false
      },
      onDismiss = { showAddDialog = false },
    )
  }
}

@Composable
private fun ContactUserRow(
  user: UserSummary,
  apiUrl: String,
  isSavedContact: Boolean,
  onOpenProfile: () -> Unit,
  onChat: () -> Unit,
  onVoiceCall: () -> Unit,
  onVideoCall: () -> Unit,
  onAddContact: (() -> Unit)?,
  onRemoveContact: (() -> Unit)?,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onOpenProfile)
        .padding(horizontal = 16.dp, vertical = 10.dp)
        .testTag("contact_row_${user.id}"),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    UserAvatar(
      name = user.profileName,
      avatarUrl = user.avatarUrl,
      apiUrl = apiUrl,
      size = 48.dp,
      isOnline = user.isOnline,
    )

    Spacer(modifier = Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = user.profileName,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = "@${user.username} • ${user.phoneNumber}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = JsonParsers.formatLastSeen(user.isOnline, user.lastSeen),
        style = MaterialTheme.typography.labelSmall,
        color = if (user.isOnline) OnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    if (onAddContact != null && !isSavedContact) {
      OutlinedButton(
        onClick = onAddContact,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        modifier = Modifier.testTag("add_contact_${user.id}"),
      ) {
        Text("Add", style = MaterialTheme.typography.labelMedium)
      }
      Spacer(modifier = Modifier.width(4.dp))
    }

    IconButton(onClick = onChat, modifier = Modifier.testTag("contact_chat_${user.id}")) {
      Icon(Icons.Filled.Chat, contentDescription = "Message ${user.profileName}", tint = BlueSky)
    }
    IconButton(onClick = onVoiceCall, modifier = Modifier.testTag("contact_call_${user.id}")) {
      Icon(Icons.Filled.Call, contentDescription = "Voice call ${user.profileName}", tint = OnlineGreen)
    }
    IconButton(onClick = onVideoCall, modifier = Modifier.testTag("contact_video_${user.id}")) {
      Icon(Icons.Filled.Videocam, contentDescription = "Video call ${user.profileName}", tint = BlueSky)
    }
    if (onRemoveContact != null) {
      IconButton(onClick = onRemoveContact) {
        Icon(
          Icons.Filled.DeleteOutline,
          contentDescription = "Remove contact",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun AddContactDialog(onAdd: (String) -> Unit, onDismiss: () -> Unit) {
  var identifier by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add CHAT LANKA Contact", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Enter their WhatsApp phone number (e.g. +94771234567) or username.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = identifier,
          onValueChange = { identifier = it },
          label = { Text("WhatsApp Phone or Username") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("add_contact_identifier_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onAdd(identifier) },
        enabled = identifier.trim().length >= 3,
        modifier = Modifier.testTag("confirm_add_contact_button"),
      ) {
        Text("Add Contact")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
