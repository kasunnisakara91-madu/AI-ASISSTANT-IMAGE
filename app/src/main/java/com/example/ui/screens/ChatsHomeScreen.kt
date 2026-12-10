package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChatSummary
import com.example.data.model.MessageItem
import com.example.data.model.TypingIndicator
import com.example.data.remote.JsonParsers
import com.example.ui.components.UserAvatar
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.BlueSky
import com.example.ui.theme.LocalChatLankaColors
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.WarningAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsHomeScreen(
  currentUserId: String,
  apiUrl: String,
  socketConnected: Boolean,
  isStreamActive: Boolean = false,
  chats: List<ChatSummary>,
  typingByChat: Map<String, List<TypingIndicator>>,
  globalMessageResults: List<MessageItem>,
  onSearchMessages: (String) -> Unit,
  onOpenChat: (String) -> Unit,
  onOpenContacts: () -> Unit,
  onOpenGroups: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  var searchVisible by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var filterMode by remember { mutableStateOf("all") } // all | unread | groups

  LaunchedEffect(searchQuery) {
    onSearchMessages(searchQuery)
  }

  val filteredChats =
    remember(chats, searchQuery, filterMode, currentUserId) {
      chats.filter { chat ->
        val matchesFilter =
          when (filterMode) {
            "unread" -> chat.unreadCount > 0
            "groups" -> chat.isGroup
            else -> true
          }
        val title = chat.displayTitle(currentUserId)
        val matchesQuery =
          searchQuery.isBlank() ||
            title.contains(searchQuery, ignoreCase = true) ||
            (chat.lastMessage?.text?.contains(searchQuery, ignoreCase = true) == true)
        matchesFilter && matchesQuery
      }
    }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Image(
              painter = painterResource(id = R.drawable.img_chat_lanka_brand),
              contentDescription = "CHAT LANKA",
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)),
            )
            Column {
              Text(
                text = "CHAT LANKA",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              val isLocalMode = apiUrl.isBlank()
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(7.dp)
                      .clip(CircleShape)
                      .background(
                        when {
                          isLocalMode -> BlueSky
                          socketConnected -> OnlineGreen
                          else -> WarningAmber
                        }
                      )
                )
                Text(
                  text =
                    when {
                      isLocalMode -> "On-Device"
                      isStreamActive && socketConnected -> "Stream Live"
                      socketConnected -> "Live"
                      else -> "Syncing..."
                    },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        },
        actions = {
          IconButton(
            onClick = {
              searchVisible = !searchVisible
              if (!searchVisible) searchQuery = ""
            },
            modifier = Modifier.testTag("chats_search_toggle"),
          ) {
            Icon(
              imageVector = if (searchVisible) Icons.Filled.Close else Icons.Filled.Search,
              contentDescription = "Search chats and messages",
            )
          }
          IconButton(
            onClick = onOpenGroups,
            modifier = Modifier.testTag("chats_groups_button"),
          ) {
            Icon(Icons.Filled.Groups, contentDescription = "Groups")
          }
          IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("chats_settings_button"),
          ) {
            Icon(Icons.Filled.Settings, contentDescription = "Settings")
          }
        },
      )
    },
    floatingActionButton = {
      FloatingActionButton(
        onClick = onOpenContacts,
        containerColor = BluePrimary,
        contentColor = Color.White,
        modifier = Modifier.testTag("new_chat_fab"),
      ) {
        Icon(Icons.Filled.AddComment, contentDescription = "Start new chat")
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      if (searchVisible) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search chats or messages...") },
          leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
          trailingIcon = {
            if (searchQuery.isNotBlank()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(Icons.Filled.Close, contentDescription = "Clear search")
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 8.dp)
              .testTag("chats_search_input"),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = filterMode == "all",
          onClick = { filterMode = "all" },
          label = { Text("All (${chats.size})") },
          modifier = Modifier.testTag("filter_all_chats"),
        )
        FilterChip(
          selected = filterMode == "unread",
          onClick = { filterMode = "unread" },
          label = { Text("Unread") },
          modifier = Modifier.testTag("filter_unread_chats"),
        )
        FilterChip(
          selected = filterMode == "groups",
          onClick = { filterMode = "groups" },
          label = { Text("Groups") },
          modifier = Modifier.testTag("filter_group_chats"),
        )
      }

      if (filteredChats.isEmpty() && globalMessageResults.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(32.dp),
          ) {
            Icon(
              Icons.Filled.AddComment,
              contentDescription = null,
              tint = BlueSky,
              modifier = Modifier.size(54.dp),
            )
            Text(
              text = if (searchQuery.isBlank()) "No conversations yet" else "No matching chats",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "Search users by WhatsApp number or username in Contacts to start messaging.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(bottom = 88.dp),
        ) {
          items(filteredChats, key = { it.id }) { chat ->
            ChatListRow(
              chat = chat,
              currentUserId = currentUserId,
              apiUrl = apiUrl,
              typingUsers = typingByChat[chat.id].orEmpty(),
              onClick = { onOpenChat(chat.id) },
            )
            HorizontalDivider(
              color = LocalChatLankaColors.current.subtleBorder.copy(alpha = 0.55f),
              modifier = Modifier.padding(start = 78.dp),
            )
          }

          if (searchQuery.isNotBlank() && globalMessageResults.isNotEmpty()) {
            item {
              Text(
                text = "Matching Messages",
                style = MaterialTheme.typography.labelLarge,
                color = BlueSky,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
              )
            }
            items(globalMessageResults, key = { "search_${it.id}" }) { msg ->
              val chatName =
                chats.firstOrNull { it.id == msg.chatId }?.displayTitle(currentUserId)
                  ?: msg.senderName
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable { onOpenChat(msg.chatId) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = BlueSky)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = chatName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = "${msg.senderName}: ${msg.text.ifBlank { msg.fileName }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Text(
                  text = JsonParsers.formatChatListTime(msg.createdAt),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ChatListRow(
  chat: ChatSummary,
  currentUserId: String,
  apiUrl: String,
  typingUsers: List<TypingIndicator>,
  onClick: () -> Unit,
) {
  val other = chat.otherParticipant(currentUserId)
  val title = chat.displayTitle(currentUserId)
  val avatarUrl = chat.displayAvatar(currentUserId)
  val isOnline = other?.isOnline == true

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .testTag("chat_row_${chat.id}"),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    UserAvatar(
      name = title,
      avatarUrl = avatarUrl,
      apiUrl = apiUrl,
      size = 52.dp,
      isOnline = isOnline,
      showOnlineDot = !chat.isGroup,
      isGroup = chat.isGroup,
    )

    Spacer(modifier = Modifier.width(14.dp))

    Column(modifier = Modifier.weight(1f)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = JsonParsers.formatChatListTime(chat.lastMessage?.createdAt ?: chat.updatedAt),
          style = MaterialTheme.typography.labelSmall,
          color =
            if (chat.unreadCount > 0) BlueSky else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Spacer(modifier = Modifier.height(4.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (typingUsers.isNotEmpty()) {
          val label =
            if (chat.isGroup) "${typingUsers.first().profileName} is typing..."
            else "typing..."
          Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = BlueSky,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
        } else {
          val lm = chat.lastMessage
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
          ) {
            when (lm?.type) {
              "image" -> {
                Icon(
                  Icons.Filled.Image,
                  contentDescription = null,
                  tint = BlueSky,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
              }
              "video" -> {
                Icon(
                  Icons.Filled.Videocam,
                  contentDescription = null,
                  tint = BlueSky,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
              }
              "voice" -> {
                Icon(
                  Icons.Filled.Mic,
                  contentDescription = null,
                  tint = BlueSky,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
              }
              "document" -> {
                Icon(
                  Icons.Filled.Description,
                  contentDescription = null,
                  tint = BlueSky,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
              }
            }
            val prefix =
              if (chat.isGroup && lm != null && lm.senderName.isNotBlank() && !lm.deletedForEveryone) {
                if (lm.senderId == currentUserId) "You: " else "${lm.senderName}: "
              } else if (lm?.senderId == currentUserId && !lm.deletedForEveryone) {
                "You: "
              } else {
                ""
              }
            val body =
              when {
                lm == null -> if (chat.isGroup) "${chat.participants.size} members" else "Tap to start chatting"
                lm.text.isNotBlank() -> lm.text
                lm.type == "image" -> "Photo"
                lm.type == "video" -> "Video"
                lm.type == "voice" -> "Voice message"
                lm.type == "document" -> "Document"
                else -> ""
              }
            Text(
              text = "$prefix$body",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        if (chat.unreadCount > 0) {
          Spacer(modifier = Modifier.width(8.dp))
          Surface(
            color = BluePrimary,
            shape = CircleShape,
          ) {
            Text(
              text = if (chat.unreadCount > 99) "99+" else chat.unreadCount.toString(),
              color = Color.White,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
          }
        }
      }
    }
  }
}
