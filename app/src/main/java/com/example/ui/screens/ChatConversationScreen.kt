package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.ChatSummary
import com.example.data.model.ContactItem
import com.example.data.model.MessageItem
import com.example.data.model.TypingIndicator
import com.example.data.model.UserSummary
import com.example.data.remote.JsonParsers
import com.example.ui.components.FullScreenImageDialog
import com.example.ui.components.MessageStatusTicks
import com.example.ui.components.UserAvatar
import com.example.ui.components.VideoPlayerDialog
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.BlueSky
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.LocalChatLankaColors
import com.example.ui.theme.NavyBg
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.OnlineGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatConversationScreen(
  chat: ChatSummary,
  currentUserId: String,
  apiUrl: String,
  messages: List<MessageItem>,
  typingUsers: List<TypingIndicator>,
  contacts: List<ContactItem>,
  isUploading: Boolean,
  isRecordingVoice: Boolean,
  recordingSeconds: Int,
  playingMessageId: String?,
  playbackProgressMs: Int,
  playbackDurationMs: Int,
  onEnterChat: () -> Unit,
  onLeaveChat: () -> Unit,
  onBack: () -> Unit,
  onComposerChanged: (String) -> Unit,
  onSendText: (text: String, replyToId: String?) -> Unit,
  onPickImage: () -> Unit,
  onPickVideo: () -> Unit,
  onPickDocument: () -> Unit,
  onOpenCamera: () -> Unit,
  onStartVoiceRecord: () -> Unit,
  onStopAndSendVoice: (replyToId: String?) -> Unit,
  onCancelVoiceRecord: () -> Unit,
  onTogglePlayVoice: (messageId: String, fullAudioUrl: String) -> Unit,
  onOpenDocument: (fullUrl: String, mimeType: String) -> Unit,
  onEditMessage: (messageId: String, newText: String) -> Unit,
  onDeleteMessage: (messageId: String, forEveryone: Boolean) -> Unit,
  onReactMessage: (messageId: String, emoji: String) -> Unit,
  onStartVoiceCall: (UserSummary) -> Unit,
  onStartVideoCall: (UserSummary) -> Unit,
  onOpenUserProfile: (UserSummary) -> Unit,
  onOpenWhatsApp: (phoneNumber: String, prefillText: String) -> Unit = { _, _ -> },
  onUpdateGroupDetails: (name: String?, desc: String?) -> Unit,
  onAddGroupMembers: (List<String>) -> Unit,
  onRemoveGroupMember: (String) -> Unit,
  onToggleGroupAdmin: (userId: String, makeAdmin: Boolean) -> Unit,
  formatFileSize: (Long) -> String,
) {
  val clipboard = LocalClipboardManager.current
  val listState = rememberLazyListState()

  var messageInput by remember { mutableStateOf("") }
  var replyTarget by remember { mutableStateOf<MessageItem?>(null) }
  var editingTarget by remember { mutableStateOf<MessageItem?>(null) }
  var actionTarget by remember { mutableStateOf<MessageItem?>(null) }
  var showAttachSheet by remember { mutableStateOf(false) }
  var showSearchBar by remember { mutableStateOf(false) }
  var inChatQuery by remember { mutableStateOf("") }
  var previewImage by remember { mutableStateOf<Pair<String, String>?>(null) }
  var previewVideo by remember { mutableStateOf<Pair<String, String>?>(null) }
  var showGroupInfoDialog by remember { mutableStateOf(false) }

  LaunchedEffect(chat.id) { onEnterChat() }
  DisposableEffect(chat.id) { onDispose { onLeaveChat() } }

  val filteredMessages =
    remember(messages, inChatQuery) {
      if (inChatQuery.isBlank()) messages
      else messages.filter {
        it.text.contains(inChatQuery, ignoreCase = true) ||
          it.fileName.contains(inChatQuery, ignoreCase = true)
      }
    }

  LaunchedEffect(filteredMessages.size) {
    if (filteredMessages.isNotEmpty() && inChatQuery.isBlank()) {
      listState.animateScrollToItem(filteredMessages.lastIndex)
    }
  }

  val otherUser = chat.otherParticipant(currentUserId)
  val otherParticipantIds =
    remember(chat.participants, currentUserId) {
      chat.participants.map { it.id }.filter { it != currentUserId }
    }
  val subtitle =
    when {
      typingUsers.isNotEmpty() ->
        if (chat.isGroup) "${typingUsers.first().profileName} is typing..." else "typing..."
      chat.isGroup -> "${chat.participants.size} members"
      otherUser != null -> JsonParsers.formatLastSeen(otherUser.isOnline, otherUser.lastSeen)
      else -> ""
    }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier.fillMaxWidth().clickable {
                if (chat.isGroup) showGroupInfoDialog = true
                else if (otherUser != null) onOpenUserProfile(otherUser)
              },
          ) {
            UserAvatar(
              name = chat.displayTitle(currentUserId),
              avatarUrl = chat.displayAvatar(currentUserId),
              apiUrl = apiUrl,
              size = 40.dp,
              isOnline = otherUser?.isOnline == true,
              showOnlineDot = !chat.isGroup,
              isGroup = chat.isGroup,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = chat.displayTitle(currentUserId),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (subtitle.isNotBlank()) {
                Text(
                  text = subtitle,
                  style = MaterialTheme.typography.labelSmall,
                  color =
                    if (typingUsers.isNotEmpty() || otherUser?.isOnline == true) BlueSky
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        },
        actions = {
          if (!chat.isGroup && otherUser != null) {
            if (otherUser.phoneNumber.isNotBlank()) {
              IconButton(
                onClick = { onOpenWhatsApp(otherUser.phoneNumber, messageInput) },
                modifier = Modifier.testTag("chat_whatsapp_button"),
              ) {
                Icon(
                  Icons.AutoMirrored.Filled.OpenInNew,
                  contentDescription = "Message on WhatsApp",
                  tint = OnlineGreen,
                )
              }
            }
            if (otherUser.bio != "WhatsApp / Phone Contact") {
              IconButton(
                onClick = { onStartVoiceCall(otherUser) },
                modifier = Modifier.testTag("chat_voice_call_button"),
              ) {
                Icon(Icons.Filled.Call, contentDescription = "Voice call", tint = OnlineGreen)
              }
              IconButton(
                onClick = { onStartVideoCall(otherUser) },
                modifier = Modifier.testTag("chat_video_call_button"),
              ) {
                Icon(Icons.Filled.Videocam, contentDescription = "Video call", tint = BlueSky)
              }
            }
          } else if (chat.isGroup) {
            IconButton(
              onClick = { showGroupInfoDialog = true },
              modifier = Modifier.testTag("chat_group_info_button"),
            ) {
              Icon(Icons.Filled.Group, contentDescription = "Group info")
            }
          }
          IconButton(
            onClick = {
              showSearchBar = !showSearchBar
              if (!showSearchBar) inChatQuery = ""
            },
            modifier = Modifier.testTag("chat_search_toggle"),
          ) {
            Icon(
              if (showSearchBar) Icons.Filled.Close else Icons.Filled.Search,
              contentDescription = "Search in chat",
            )
          }
        },
      )
    },
    bottomBar = {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .navigationBarsPadding()
            .imePadding()
      ) {
        if (isUploading) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = BlueSky)
        }

        if (replyTarget != null || editingTarget != null) {
          Surface(
            color = LocalChatLankaColors.current.cardSurface,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier =
                  Modifier.width(3.dp).height(32.dp).background(BlueSky, RoundedCornerShape(2.dp))
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text =
                    if (editingTarget != null) "Editing message"
                    else "Replying to ${replyTarget?.senderName.orEmpty()}",
                  style = MaterialTheme.typography.labelMedium,
                  color = BlueSky,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text =
                    editingTarget?.text
                      ?: replyTarget?.text?.ifBlank { replyTarget?.type.orEmpty() }.orEmpty(),
                  style = MaterialTheme.typography.bodySmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              IconButton(
                onClick = {
                  replyTarget = null
                  if (editingTarget != null) {
                    editingTarget = null
                    messageInput = ""
                  }
                }
              ) {
                Icon(Icons.Filled.Close, contentDescription = "Cancel reply or edit")
              }
            }
          }
        }

        if (isRecordingVoice) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            IconButton(onClick = onCancelVoiceRecord) {
              Icon(Icons.Filled.Delete, contentDescription = "Discard voice note", tint = ErrorCoral)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(ErrorCoral))
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Recording ${JsonParsers.formatDuration(recordingSeconds)}",
                style = MaterialTheme.typography.titleSmall,
                color = ErrorCoral,
              )
            }
            FilledIconButton(
              onClick = {
                onStopAndSendVoice(replyTarget?.id)
                replyTarget = null
              },
              colors = IconButtonDefaults.filledIconButtonColors(containerColor = BluePrimary),
              modifier = Modifier.testTag("send_voice_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send voice note", tint = Color.White)
            }
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
          ) {
            IconButton(
              onClick = { showAttachSheet = true },
              modifier = Modifier.size(48.dp).testTag("chat_attach_button"),
            ) {
              Icon(Icons.Filled.AttachFile, contentDescription = "Attach media or document", tint = BlueSky)
            }

            OutlinedTextField(
              value = messageInput,
              onValueChange = {
                messageInput = it
                onComposerChanged(it)
              },
              placeholder = { Text("Message...") },
              maxLines = 4,
              shape = RoundedCornerShape(24.dp),
              modifier = Modifier.weight(1f).testTag("chat_message_input"),
            )

            Spacer(modifier = Modifier.width(6.dp))

            if (messageInput.isNotBlank()) {
              FilledIconButton(
                onClick = {
                  val editing = editingTarget
                  if (editing != null) {
                    onEditMessage(editing.id, messageInput.trim())
                    editingTarget = null
                    messageInput = ""
                  } else {
                    onSendText(messageInput, replyTarget?.id)
                    messageInput = ""
                    replyTarget = null
                  }
                },
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = BluePrimary),
                modifier = Modifier.size(48.dp).testTag("chat_send_button"),
              ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message", tint = Color.White)
              }
            } else {
              FilledIconButton(
                onClick = onStartVoiceRecord,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = BluePrimary),
                modifier = Modifier.size(48.dp).testTag("chat_voice_record_button"),
              ) {
                Icon(Icons.Filled.Mic, contentDescription = "Record voice message", tint = Color.White)
              }
            }
          }
        }
      }
    },
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              listOf(
                MaterialTheme.colorScheme.background,
                MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
              )
            )
          )
          .padding(innerPadding)
    ) {
      if (showSearchBar) {
        OutlinedTextField(
          value = inChatQuery,
          onValueChange = { inChatQuery = it },
          placeholder = { Text("Search messages in this chat...") },
          singleLine = true,
          leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 8.dp)
              .testTag("in_chat_search_input"),
        )
      }

      if (!chat.isGroup && otherUser?.bio == "WhatsApp / Phone Contact" && otherUser.phoneNumber.isNotBlank()) {
        Surface(
          color = LocalChatLankaColors.current.cardSurface,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Phone / WhatsApp Contact (${otherUser.phoneNumber})",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onOpenWhatsApp(otherUser.phoneNumber, messageInput) }) {
              Text("Open WhatsApp", color = OnlineGreen, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }

      if (filteredMessages.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
            text =
              if (inChatQuery.isBlank()) "Send a message to start the conversation"
              else "No messages match \"$inChatQuery\"",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(filteredMessages, key = { it.id }) { msg ->
            MessageBubble(
              message = msg,
              isMine = msg.senderId == currentUserId,
              isGroup = chat.isGroup,
              currentUserId = currentUserId,
              otherParticipantIds = otherParticipantIds,
              apiUrl = apiUrl,
              isPlayingVoice = playingMessageId == msg.id,
              playbackProgressMs = if (playingMessageId == msg.id) playbackProgressMs else 0,
              playbackDurationMs = if (playingMessageId == msg.id) playbackDurationMs else 1,
              formatFileSize = formatFileSize,
              onLongPress = { actionTarget = msg },
              onImageClick = { fullUrl -> previewImage = fullUrl to msg.text },
              onVideoClick = { fullUrl -> previewVideo = fullUrl to msg.fileName },
              onDocumentClick = { fullUrl -> onOpenDocument(fullUrl, msg.mimeType) },
              onVoiceToggle = { fullUrl -> onTogglePlayVoice(msg.id, fullUrl) },
              onReactionClick = { emoji -> onReactMessage(msg.id, emoji) },
            )
          }
        }
      }
    }
  }

  if (showAttachSheet) {
    ModalBottomSheet(onDismissRequest = { showAttachSheet = false }) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          "Share in Chat",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(bottom = 6.dp),
        )
        AttachmentOptionRow(Icons.Filled.Image, "Photo from Gallery", "attach_photo") {
          showAttachSheet = false
          onPickImage()
        }
        AttachmentOptionRow(Icons.Filled.Videocam, "Video from Gallery", "attach_video") {
          showAttachSheet = false
          onPickVideo()
        }
        AttachmentOptionRow(Icons.Filled.CameraAlt, "Take a Photo", "attach_camera") {
          showAttachSheet = false
          onOpenCamera()
        }
        AttachmentOptionRow(Icons.Filled.Description, "Document or File", "attach_document") {
          showAttachSheet = false
          onPickDocument()
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  actionTarget?.let { target ->
    val isMine = target.senderId == currentUserId
    ModalBottomSheet(onDismissRequest = { actionTarget = null }) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (!target.deletedForEveryone) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            listOf("❤️", "👍", "😂", "😮", "😢", "🙏").forEach { emoji ->
              Surface(
                shape = CircleShape,
                color = LocalChatLankaColors.current.cardSurface,
                modifier =
                  Modifier.size(48.dp).clickable {
                    onReactMessage(target.id, emoji)
                    actionTarget = null
                  },
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(emoji, style = MaterialTheme.typography.titleLarge)
                }
              }
            }
          }
        }

        AttachmentOptionRow(Icons.AutoMirrored.Filled.Reply, "Reply", "msg_action_reply") {
          replyTarget = target
          actionTarget = null
        }

        if (target.text.isNotBlank() && !target.deletedForEveryone) {
          AttachmentOptionRow(Icons.Filled.ContentCopy, "Copy Text", "msg_action_copy") {
            clipboard.setText(AnnotatedString(target.text))
            actionTarget = null
          }
          if (!chat.isGroup && otherUser != null && otherUser.phoneNumber.isNotBlank()) {
            AttachmentOptionRow(
              Icons.AutoMirrored.Filled.OpenInNew,
              "Send via WhatsApp",
              "msg_action_whatsapp",
            ) {
              onOpenWhatsApp(otherUser.phoneNumber, target.text)
              actionTarget = null
            }
          }
        }

        if (isMine && target.type == "text" && !target.deletedForEveryone) {
          AttachmentOptionRow(Icons.Filled.Edit, "Edit Message", "msg_action_edit") {
            editingTarget = target
            messageInput = target.text
            actionTarget = null
          }
        }

        AttachmentOptionRow(Icons.Filled.Delete, "Delete for Me", "msg_action_delete_me") {
          onDeleteMessage(target.id, false)
          actionTarget = null
        }

        if (isMine && !target.deletedForEveryone) {
          AttachmentOptionRow(Icons.Filled.Delete, "Delete for Everyone", "msg_action_delete_all") {
            onDeleteMessage(target.id, true)
            actionTarget = null
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  previewImage?.let { (url, caption) ->
    FullScreenImageDialog(imageUrl = url, caption = caption, onDismiss = { previewImage = null })
  }

  previewVideo?.let { (url, title) ->
    VideoPlayerDialog(videoUrl = url, title = title, onDismiss = { previewVideo = null })
  }

  if (showGroupInfoDialog && chat.isGroup) {
    GroupInfoDialog(
      chat = chat,
      currentUserId = currentUserId,
      apiUrl = apiUrl,
      contacts = contacts,
      onUpdateDetails = onUpdateGroupDetails,
      onAddMembers = onAddGroupMembers,
      onRemoveMember = onRemoveGroupMember,
      onToggleAdmin = onToggleGroupAdmin,
      onDismiss = { showGroupInfoDialog = false },
    )
  }
}

@Composable
private fun AttachmentOptionRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  tag: String,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 13.dp)
        .testTag(tag),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = BlueSky)
    Spacer(modifier = Modifier.width(14.dp))
    Text(label, style = MaterialTheme.typography.bodyLarge)
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
  message: MessageItem,
  isMine: Boolean,
  isGroup: Boolean,
  currentUserId: String,
  otherParticipantIds: List<String>,
  apiUrl: String,
  isPlayingVoice: Boolean,
  playbackProgressMs: Int,
  playbackDurationMs: Int,
  formatFileSize: (Long) -> String,
  onLongPress: () -> Unit,
  onImageClick: (String) -> Unit,
  onVideoClick: (String) -> Unit,
  onDocumentClick: (String) -> Unit,
  onVoiceToggle: (String) -> Unit,
  onReactionClick: (String) -> Unit,
) {
  val extColors = LocalChatLankaColors.current
  val bubbleShape =
    RoundedCornerShape(
      topStart = 18.dp,
      topEnd = 18.dp,
      bottomStart = if (isMine) 18.dp else 4.dp,
      bottomEnd = if (isMine) 4.dp else 18.dp,
    )
  val fullMediaUrl = remember(apiUrl, message.mediaUrl) {
    JsonParsers.resolveMediaUrl(apiUrl, message.mediaUrl)
  }

  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
  ) {
    val bubbleBrush =
      if (isMine) {
        Brush.linearGradient(listOf(extColors.outgoingBubbleStart, extColors.outgoingBubbleEnd))
      } else {
        Brush.linearGradient(listOf(extColors.incomingBubble, extColors.incomingBubble))
      }
    val textColor =
      if (isMine) extColors.outgoingText else MaterialTheme.colorScheme.onSurface

    Box(
      modifier =
        Modifier.widthIn(max = 300.dp)
          .clip(bubbleShape)
          .background(bubbleBrush)
          .combinedClickable(onClick = {}, onLongClick = onLongPress)
          .padding(horizontal = 12.dp, vertical = 8.dp)
          .testTag("message_bubble_${message.id}")
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (isGroup && !isMine && message.senderName.isNotBlank()) {
          Text(
            text = message.senderName,
            style = MaterialTheme.typography.labelMedium,
            color = BlueSky,
            fontWeight = FontWeight.SemiBold,
          )
        }

        message.replyTo?.let { rp ->
          Surface(
            color = Color.Black.copy(alpha = 0.22f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(modifier = Modifier.padding(8.dp)) {
              Box(
                modifier =
                  Modifier.width(3.dp).height(28.dp).background(BlueSky, RoundedCornerShape(2.dp))
              )
              Spacer(modifier = Modifier.width(8.dp))
              Column {
                Text(
                  text = rp.senderName.ifBlank { "Reply" },
                  style = MaterialTheme.typography.labelSmall,
                  color = BlueSky,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = rp.text.ifBlank { rp.type },
                  style = MaterialTheme.typography.bodySmall,
                  color = textColor.copy(alpha = 0.85f),
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }

        if (message.deletedForEveryone) {
          Text(
            text = "This message was deleted",
            style = MaterialTheme.typography.bodyMedium,
            fontStyle = FontStyle.Italic,
            color = textColor.copy(alpha = 0.7f),
          )
        } else {
          when (message.type) {
            "image" -> {
              if (fullMediaUrl.isNotBlank()) {
                AsyncImage(
                  model = fullMediaUrl,
                  contentDescription = "Shared photo",
                  contentScale = ContentScale.Crop,
                  modifier =
                    Modifier.fillMaxWidth()
                      .height(190.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .clickable { onImageClick(fullMediaUrl) },
                )
              }
            }
            "video" -> {
              Surface(
                color = Color.Black.copy(alpha = 0.35f),
                shape = RoundedCornerShape(12.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .height(130.dp)
                    .clickable { onVideoClick(fullMediaUrl) },
              ) {
                Column(
                  modifier = Modifier.fillMaxSize(),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.Center,
                ) {
                  Surface(shape = CircleShape, color = BluePrimary.copy(alpha = 0.9f)) {
                    Icon(
                      Icons.Filled.PlayArrow,
                      contentDescription = "Play video",
                      tint = Color.White,
                      modifier = Modifier.padding(10.dp).size(30.dp),
                    )
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = message.fileName.ifBlank { "Tap to play video" },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp),
                  )
                }
              }
            }
            "document" -> {
              Surface(
                color = Color.Black.copy(alpha = 0.2f),
                shape = RoundedCornerShape(12.dp),
                modifier =
                  Modifier.fillMaxWidth().clickable { onDocumentClick(fullMediaUrl) },
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Surface(shape = CircleShape, color = BluePrimary.copy(alpha = 0.85f)) {
                    Icon(
                      Icons.Filled.Description,
                      contentDescription = "Document",
                      tint = Color.White,
                      modifier = Modifier.padding(8.dp).size(20.dp),
                    )
                  }
                  Spacer(modifier = Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = message.fileName.ifBlank { "Document" },
                      style = MaterialTheme.typography.bodyMedium,
                      color = textColor,
                      fontWeight = FontWeight.Medium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${formatFileSize(message.fileSize)} • Tap to open",
                      style = MaterialTheme.typography.labelSmall,
                      color = textColor.copy(alpha = 0.72f),
                    )
                  }
                }
              }
            }
            "voice" -> {
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                FilledIconButton(
                  onClick = { onVoiceToggle(fullMediaUrl) },
                  modifier = Modifier.size(40.dp),
                  colors = IconButtonDefaults.filledIconButtonColors(containerColor = BlueSky),
                ) {
                  Icon(
                    imageVector = if (isPlayingVoice) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlayingVoice) "Pause voice" else "Play voice",
                    tint = NavyBg,
                  )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  val progress =
                    if (isPlayingVoice && playbackDurationMs > 0) {
                      (playbackProgressMs.toFloat() / playbackDurationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                      0f
                    }
                  LinearProgressIndicator(
                    progress = { progress },
                    color = BlueSky,
                    trackColor = textColor.copy(alpha = 0.25f),
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = JsonParsers.formatDuration(message.durationSec),
                    style = MaterialTheme.typography.labelSmall,
                    color = textColor.copy(alpha = 0.8f),
                  )
                }
              }
            }
          }

          if (message.text.isNotBlank()) {
            Text(
              text = message.text,
              style = MaterialTheme.typography.bodyLarge,
              color = textColor,
            )
          }
        }

        Row(
          modifier = Modifier.align(Alignment.End),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (message.edited && !message.deletedForEveryone) {
            Text(
              text = "edited",
              style = MaterialTheme.typography.labelSmall,
              color = textColor.copy(alpha = 0.65f),
            )
          }
          Text(
            text = JsonParsers.formatShortTime(message.createdAt),
            style = MaterialTheme.typography.labelSmall,
            color = textColor.copy(alpha = 0.72f),
          )
          if (isMine) {
            MessageStatusTicks(
              message = message,
              currentUserId = currentUserId,
              otherParticipantIds = otherParticipantIds,
              tintOverride = textColor.copy(alpha = 0.75f),
            )
          }
        }
      }
    }

    if (message.reactions.isNotEmpty() && !message.deletedForEveryone) {
      val grouped = message.reactions.groupBy { it.emoji }
      Row(
        modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        grouped.forEach { (emoji, list) ->
          Surface(
            color = NavyElevated,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.clickable { onReactionClick(emoji) },
          ) {
            Text(
              text = if (list.size > 1) "$emoji ${list.size}" else emoji,
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
          }
        }
      }
    }
  }
}
