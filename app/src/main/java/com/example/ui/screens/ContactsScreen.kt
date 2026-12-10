package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ContactItem
import com.example.data.model.UserSummary
import com.example.data.remote.JsonParsers
import com.example.media.DeviceContactsHelper
import com.example.media.DevicePhoneContact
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
  deviceContacts: List<DevicePhoneContact>,
  isLoadingDeviceContacts: Boolean,
  hasContactsPermission: Boolean,
  searchResults: List<UserSummary>,
  isSearching: Boolean,
  onSearchUsers: (String) -> Unit,
  onAddContactByUser: (UserSummary) -> Unit,
  onAddContactByIdentifier: (String) -> Unit,
  onRemoveContact: (String) -> Unit,
  onStartPrivateChat: (UserSummary) -> Unit,
  onStartChatWithPhone: (displayName: String, phoneNumber: String) -> Unit,
  onMessageOnWhatsApp: (phoneNumber: String, message: String) -> Unit,
  onRequestContactsSync: () -> Unit,
  onPickPhoneContact: () -> Unit,
  onStartVoiceCall: (UserSummary) -> Unit,
  onStartVideoCall: (UserSummary) -> Unit,
  onOpenUserProfile: (UserSummary) -> Unit,
) {
  var query by remember { mutableStateOf("") }
  var showAddDialog by remember { mutableStateOf(false) }
  var phoneFilter by remember { mutableStateOf("all") } // all | whatsapp

  LaunchedEffect(query) {
    onSearchUsers(query)
  }

  val savedUserIds = remember(contacts) { contacts.map { it.user.id }.toSet() }
  val normalizedQueryPhone = remember(query) { DeviceContactsHelper.normalizePhoneNumber(query) }
  val filteredDeviceContacts =
    remember(deviceContacts, query, phoneFilter) {
      deviceContacts.filter { c ->
        val matchesTab = phoneFilter != "whatsapp" || c.hasWhatsApp
        val matchesQuery =
          query.isBlank() ||
            c.displayName.contains(query, ignoreCase = true) ||
            c.phoneNumber.contains(query, ignoreCase = true) ||
            c.normalizedPhone.contains(query, ignoreCase = true) ||
            (normalizedQueryPhone.isNotBlank() && c.normalizedPhone == normalizedQueryPhone)
        matchesTab && matchesQuery
      }
    }
  val whatsAppContactCount = remember(deviceContacts) { deviceContacts.count { it.hasWhatsApp } }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        title = {
          Column {
            Text("Contacts", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
              text = "${contacts.size} saved • ${deviceContacts.size} phone contacts",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          IconButton(
            onClick = onRequestContactsSync,
            modifier = Modifier.testTag("sync_phone_contacts_button"),
          ) {
            Icon(Icons.Filled.Sync, contentDescription = "Sync phone and WhatsApp contacts", tint = BlueSky)
          }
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
        placeholder = { Text("Search name, WhatsApp phone, or @username...") },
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
        if (normalizedQueryPhone.isNotBlank()) {
          item {
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = "Quick Message: $normalizedQueryPhone",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = BlueSky,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Button(
                    onClick = { onStartChatWithPhone(normalizedQueryPhone, normalizedQueryPhone) },
                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                    modifier = Modifier.weight(1f).testTag("quick_chat_number_button"),
                  ) {
                    Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("CHAT LANKA", maxLines = 1)
                  }
                  Button(
                    onClick = { onMessageOnWhatsApp(normalizedQueryPhone, "") },
                    colors = ButtonDefaults.buttonColors(containerColor = OnlineGreen),
                    modifier = Modifier.weight(1f).testTag("quick_whatsapp_number_button"),
                  ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("WhatsApp", color = Color.White, maxLines = 1)
                  }
                }
              }
            }
          }
        }

        if (query.isNotBlank()) {
          item {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "CHAT LANKA Directory",
                style = MaterialTheme.typography.labelLarge,
                color = BlueSky,
              )
              if (isSearching) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              }
            }
          }

          if (searchResults.isNotEmpty()) {
            items(searchResults, key = { "search_${it.id}" }) { user ->
              val isSaved = savedUserIds.contains(user.id)
              ContactUserRow(
                user = user,
                apiUrl = apiUrl,
                isSavedContact = isSaved,
                onOpenProfile = { onOpenUserProfile(user) },
                onChat = { onStartPrivateChat(user) },
                onWhatsApp = { onMessageOnWhatsApp(user.phoneNumber, "") },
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
          } else if (!isSearching && normalizedQueryPhone.isBlank()) {
            item {
              Text(
                text = "No CHAT LANKA user matched \"$query\".",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
              )
            }
          }
        }

        if (contacts.isNotEmpty()) {
          item {
            Text(
              text = "Saved CHAT LANKA Contacts (${contacts.size})",
              style = MaterialTheme.typography.labelLarge,
              color = BlueSky,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
          }
          items(contacts, key = { it.id }) { contact ->
            ContactUserRow(
              user = contact.user,
              apiUrl = apiUrl,
              isSavedContact = true,
              onOpenProfile = { onOpenUserProfile(contact.user) },
              onChat = { onStartPrivateChat(contact.user) },
              onWhatsApp = { onMessageOnWhatsApp(contact.user.phoneNumber, "") },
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

        item {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Phone & WhatsApp Contacts",
              style = MaterialTheme.typography.labelLarge,
              color = OnlineGreen,
            )
            if (isLoadingDeviceContacts) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            }
          }
        }

        if (!hasContactsPermission && deviceContacts.isEmpty()) {
          item {
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              shape = RoundedCornerShape(18.dp),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
              Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = "Message Your Phone & WhatsApp Contacts",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text =
                    "Load contacts from your phone to start CHAT LANKA conversations or message anyone directly on WhatsApp.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Button(
                    onClick = onRequestContactsSync,
                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                    modifier = Modifier.weight(1f).testTag("load_phone_contacts_button"),
                  ) {
                    Icon(Icons.Filled.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Load Contacts", maxLines = 1)
                  }
                  OutlinedButton(
                    onClick = onPickPhoneContact,
                    modifier = Modifier.testTag("pick_single_contact_button"),
                  ) {
                    Text("Pick One")
                  }
                }
              }
            }
          }
        } else {
          item {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              FilterChip(
                selected = phoneFilter == "all",
                onClick = { phoneFilter = "all" },
                label = { Text("All (${deviceContacts.size})") },
              )
              FilterChip(
                selected = phoneFilter == "whatsapp",
                onClick = { phoneFilter = "whatsapp" },
                label = { Text("WhatsApp ($whatsAppContactCount)") },
              )
              Spacer(modifier = Modifier.weight(1f))
              TextButton(onClick = onPickPhoneContact) {
                Text("Pick")
              }
            }
          }

          if (filteredDeviceContacts.isEmpty() && !isLoadingDeviceContacts) {
            item {
              Text(
                text =
                  if (deviceContacts.isEmpty()) "No phone contacts found on this device. Tap + to enter any number."
                  else "No phone contacts match \"$query\".",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
              )
            }
          } else {
            items(filteredDeviceContacts, key = { it.id }) { phoneContact ->
              DevicePhoneContactRow(
                contact = phoneContact,
                onChatInApp = {
                  onStartChatWithPhone(phoneContact.displayName, phoneContact.normalizedPhone)
                },
                onMessageOnWhatsApp = {
                  onMessageOnWhatsApp(phoneContact.normalizedPhone, "")
                },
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
  }

  if (showAddDialog) {
    AddContactDialog(
      onAddChatLanka = { identifier ->
        onAddContactByIdentifier(identifier)
        showAddDialog = false
      },
      onMessageWhatsApp = { identifier ->
        onMessageOnWhatsApp(identifier, "")
        showAddDialog = false
      },
      onDismiss = { showAddDialog = false },
    )
  }
}

@Composable
private fun DevicePhoneContactRow(
  contact: DevicePhoneContact,
  onChatInApp: () -> Unit,
  onMessageOnWhatsApp: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onChatInApp)
        .padding(horizontal = 16.dp, vertical = 10.dp)
        .testTag("device_contact_${contact.normalizedPhone}"),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    UserAvatar(
      name = contact.displayName,
      avatarUrl = "",
      apiUrl = "",
      size = 46.dp,
      showOnlineDot = false,
    )
    Spacer(modifier = Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = contact.displayName,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        if (contact.hasWhatsApp) {
          Surface(
            color = OnlineGreen.copy(alpha = 0.18f),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = "WhatsApp",
              color = OnlineGreen,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }
      Text(
        text = contact.normalizedPhone,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
    }

    IconButton(
      onClick = onChatInApp,
      modifier = Modifier.testTag("device_chat_${contact.normalizedPhone}"),
    ) {
      Icon(
        Icons.Filled.Chat,
        contentDescription = "Message ${contact.displayName} in CHAT LANKA",
        tint = BlueSky,
      )
    }
    OutlinedButton(
      onClick = onMessageOnWhatsApp,
      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
      modifier = Modifier.testTag("device_whatsapp_${contact.normalizedPhone}"),
    ) {
      Text("WhatsApp", color = OnlineGreen, style = MaterialTheme.typography.labelMedium)
    }
  }
}

@Composable
private fun ContactUserRow(
  user: UserSummary,
  apiUrl: String,
  isSavedContact: Boolean,
  onOpenProfile: () -> Unit,
  onChat: () -> Unit,
  onWhatsApp: () -> Unit,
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
        text = if (user.phoneNumber.isNotBlank()) user.phoneNumber else "@${user.username}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text =
          if (user.bio == "WhatsApp / Phone Contact") "Phone & WhatsApp Contact"
          else JsonParsers.formatLastSeen(user.isOnline, user.lastSeen),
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
    if (user.phoneNumber.isNotBlank()) {
      IconButton(onClick = onWhatsApp, modifier = Modifier.testTag("contact_whatsapp_${user.id}")) {
        Icon(
          Icons.AutoMirrored.Filled.OpenInNew,
          contentDescription = "Message ${user.profileName} on WhatsApp",
          tint = OnlineGreen,
        )
      }
    }
    if (user.bio != "WhatsApp / Phone Contact") {
      IconButton(onClick = onVoiceCall, modifier = Modifier.testTag("contact_call_${user.id}")) {
        Icon(Icons.Filled.Call, contentDescription = "Voice call ${user.profileName}", tint = OnlineGreen)
      }
      IconButton(onClick = onVideoCall, modifier = Modifier.testTag("contact_video_${user.id}")) {
        Icon(Icons.Filled.Videocam, contentDescription = "Video call ${user.profileName}", tint = BlueSky)
      }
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
private fun AddContactDialog(
  onAddChatLanka: (String) -> Unit,
  onMessageWhatsApp: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var identifier by remember { mutableStateOf("") }
  val normalizedPhone = remember(identifier) { DeviceContactsHelper.normalizePhoneNumber(identifier) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Contact or Message", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Enter a WhatsApp phone number (e.g. 0771234567 or +94771234567) or a CHAT LANKA username.",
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
        if (normalizedPhone.isNotBlank()) {
          OutlinedButton(
            onClick = { onMessageWhatsApp(normalizedPhone) },
            modifier = Modifier.fillMaxWidth().testTag("dialog_open_whatsapp_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = OnlineGreen)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Message $normalizedPhone on WhatsApp", color = OnlineGreen)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onAddChatLanka(identifier) },
        enabled = identifier.trim().length >= 3,
        modifier = Modifier.testTag("confirm_add_contact_button"),
      ) {
        Text("Add & Chat")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
