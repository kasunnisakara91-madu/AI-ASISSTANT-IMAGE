package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.example.data.model.ChatSummary
import com.example.data.model.ContactItem
import com.example.ui.components.UserAvatar
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.BlueSky
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.LocalChatLankaColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsScreen(
  currentUserId: String,
  apiUrl: String,
  chats: List<ChatSummary>,
  contacts: List<ContactItem>,
  onBack: () -> Unit,
  onOpenGroupChat: (String) -> Unit,
  onCreateGroup: (name: String, description: String, memberIds: List<String>, avatarUri: Uri?) -> Unit,
) {
  val groupChats = remember(chats) { chats.filter { it.isGroup } }
  var showCreateDialog by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("groups_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        title = {
          Column {
            Text("Groups", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
              text = "${groupChats.size} active groups",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          IconButton(
            onClick = { showCreateDialog = true },
            modifier = Modifier.testTag("top_create_group_button"),
          ) {
            Icon(Icons.Filled.GroupAdd, contentDescription = "Create group")
          }
        },
      )
    },
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showCreateDialog = true },
        containerColor = BluePrimary,
        contentColor = Color.White,
        modifier = Modifier.testTag("create_group_fab"),
      ) {
        Icon(Icons.Filled.GroupAdd, contentDescription = "New group")
      }
    },
  ) { innerPadding ->
    if (groupChats.isEmpty()) {
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.padding(32.dp),
        ) {
          Icon(Icons.Filled.Groups, contentDescription = null, tint = BlueSky, modifier = Modifier.size(56.dp))
          Text("No groups yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
          Text(
            text = "Create a group chat with your contacts, customize the group picture, and manage group admins.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Button(
            onClick = { showCreateDialog = true },
            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
          ) {
            Text("Create Group")
          }
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(groupChats, key = { it.id }) { group ->
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            modifier =
              Modifier.fillMaxWidth()
                .clickable { onOpenGroupChat(group.id) }
                .testTag("group_card_${group.id}"),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              UserAvatar(
                name = group.name,
                avatarUrl = group.avatarUrl,
                apiUrl = apiUrl,
                size = 52.dp,
                showOnlineDot = false,
                isGroup = true,
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = group.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  if (group.isAdmin(currentUserId)) {
                    Surface(
                      color = BluePrimary.copy(alpha = 0.2f),
                      shape = RoundedCornerShape(8.dp),
                    ) {
                      Text(
                        text = "Admin",
                        color = BlueSky,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                      )
                    }
                  }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text =
                    group.description.ifBlank { "${group.participants.size} members" },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }

  if (showCreateDialog) {
    CreateGroupDialog(
      contacts = contacts,
      onCreate = { name, desc, ids, avatarUri ->
        onCreateGroup(name, desc, ids, avatarUri)
        showCreateDialog = false
      },
      onDismiss = { showCreateDialog = false },
    )
  }
}

@Composable
private fun CreateGroupDialog(
  contacts: List<ContactItem>,
  onCreate: (name: String, desc: String, memberIds: List<String>, avatarUri: Uri?) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var pickedAvatarUri by remember { mutableStateOf<Uri?>(null) }
  val selectedMemberIds = remember { mutableStateListOf<String>() }

  val photoLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) pickedAvatarUri = uri
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("New Group", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Group Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("create_group_name_input"),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("Description (optional)") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth().testTag("create_group_desc_input"),
        )
        OutlinedButton(
          onClick = {
            photoLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          }
        ) {
          Icon(Icons.Filled.Image, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text(if (pickedAvatarUri != null) "Group Picture Selected" else "Choose Group Picture")
        }

        Text(
          text = "Select Members (${selectedMemberIds.size})",
          style = MaterialTheme.typography.labelLarge,
          color = BlueSky,
        )

        if (contacts.isEmpty()) {
          Text(
            text = "Add at least one contact first in the Contacts tab.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        } else {
          LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
            items(contacts, key = { it.id }) { contact ->
              val checked = selectedMemberIds.contains(contact.user.id)
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable {
                      if (checked) selectedMemberIds.remove(contact.user.id)
                      else selectedMemberIds.add(contact.user.id)
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Checkbox(
                  checked = checked,
                  onCheckedChange = { isChecked ->
                    if (isChecked) {
                      if (!selectedMemberIds.contains(contact.user.id)) {
                        selectedMemberIds.add(contact.user.id)
                      }
                    } else {
                      selectedMemberIds.remove(contact.user.id)
                    }
                  },
                )
                Column {
                  Text(contact.user.profileName, style = MaterialTheme.typography.bodyMedium)
                  Text(
                    contact.user.phoneNumber,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onCreate(name.trim(), description.trim(), selectedMemberIds.toList(), pickedAvatarUri) },
        enabled = name.isNotBlank() && selectedMemberIds.isNotEmpty(),
        modifier = Modifier.testTag("confirm_create_group_button"),
      ) {
        Text("Create")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
fun GroupInfoDialog(
  chat: ChatSummary,
  currentUserId: String,
  apiUrl: String,
  contacts: List<ContactItem>,
  onUpdateDetails: (name: String?, desc: String?) -> Unit,
  onAddMembers: (List<String>) -> Unit,
  onRemoveMember: (String) -> Unit,
  onToggleAdmin: (userId: String, makeAdmin: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val amIAdmin = chat.isAdmin(currentUserId)
  var name by remember(chat.name) { mutableStateOf(chat.name) }
  var description by remember(chat.description) { mutableStateOf(chat.description) }
  var showAddMemberPicker by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Group Info", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (amIAdmin) {
          OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Group Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Description") },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
          )
          Button(
            onClick = { onUpdateDetails(name.trim(), description.trim()) },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Save Group Details")
          }
        } else {
          Text(chat.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          if (chat.description.isNotBlank()) {
            Text(chat.description, style = MaterialTheme.typography.bodySmall)
          }
        }

        HorizontalDivider(color = LocalChatLankaColors.current.subtleBorder)

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Members (${chat.participants.size})",
            style = MaterialTheme.typography.labelLarge,
            color = BlueSky,
          )
          if (amIAdmin) {
            AssistChip(
              onClick = { showAddMemberPicker = !showAddMemberPicker },
              label = { Text(if (showAddMemberPicker) "Done" else "+ Add") },
            )
          }
        }

        if (showAddMemberPicker && amIAdmin) {
          val existingIds = chat.participants.map { it.id }.toSet()
          val candidates = contacts.filter { !existingIds.contains(it.user.id) }
          if (candidates.isEmpty()) {
            Text("All saved contacts are already in this group.", style = MaterialTheme.typography.bodySmall)
          } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 140.dp)) {
              items(candidates, key = { it.id }) { contact ->
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .clickable {
                        onAddMembers(listOf(contact.user.id))
                        showAddMemberPicker = false
                      }
                      .padding(vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = BlueSky)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(contact.user.profileName, style = MaterialTheme.typography.bodyMedium)
                }
              }
            }
          }
        }

        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
          items(chat.participants, key = { it.id }) { member ->
            val memberIsAdmin = chat.isAdmin(member.id)
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              UserAvatar(
                name = member.profileName,
                avatarUrl = member.avatarUrl,
                apiUrl = apiUrl,
                size = 36.dp,
                isOnline = member.isOnline,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text =
                    if (member.id == currentUserId) "${member.profileName} (You)"
                    else member.profileName,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium,
                )
                if (memberIsAdmin) {
                  Text("Group Admin", style = MaterialTheme.typography.labelSmall, color = BlueSky)
                }
              }
              if (amIAdmin && member.id != currentUserId) {
                IconButton(onClick = { onToggleAdmin(member.id, !memberIsAdmin) }) {
                  Icon(
                    Icons.Filled.AdminPanelSettings,
                    contentDescription = if (memberIsAdmin) "Remove admin" else "Make admin",
                    tint = if (memberIsAdmin) BlueSky else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(onClick = { onRemoveMember(member.id) }) {
                  Icon(
                    Icons.Filled.PersonRemove,
                    contentDescription = "Remove member",
                    tint = ErrorCoral,
                  )
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          onRemoveMember(currentUserId)
          onDismiss()
        }
      ) {
        Text("Leave Group", color = ErrorCoral)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    },
  )
}
