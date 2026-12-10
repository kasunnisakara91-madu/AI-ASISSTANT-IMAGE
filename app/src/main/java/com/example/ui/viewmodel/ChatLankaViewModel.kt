package com.example.ui.viewmodel

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.LocalChatBackend
import com.example.data.model.ActiveCallState
import com.example.data.model.CallLogItem
import com.example.data.model.CallPhase
import com.example.data.model.ChatSummary
import com.example.data.model.ContactItem
import com.example.data.model.FullUser
import com.example.data.model.LastMessagePreview
import com.example.data.model.MessageItem
import com.example.data.model.StatusItem
import com.example.data.model.TypingIndicator
import com.example.data.model.UserSettings
import com.example.data.model.UserSummary
import com.example.data.remote.ChatLankaApiClient
import com.example.data.remote.JsonParsers
import com.example.data.remote.SocketEvent
import com.example.data.remote.SocketManager
import com.example.data.remote.StreamChatManager
import com.example.data.remote.UserProfileResponse
import com.example.data.repository.ChatLankaRepository
import com.example.media.DeviceContactsHelper
import com.example.media.DevicePhoneContact
import com.example.media.MediaHelper
import com.example.media.NotificationHelper
import com.example.media.WebRtcCallManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ChatLankaUiState(
  val isSplashReady: Boolean = false,
  val isLoggedIn: Boolean = false,
  val isAuthLoading: Boolean = false,
  val isLoadingChats: Boolean = false,
  val isUploading: Boolean = false,
  val apiUrl: String = "",
  val isStreamActive: Boolean = false,
  val serverStatusMessage: String? = null,
  val isTestingServer: Boolean = false,
  val currentUser: FullUser? = null,
  val chats: List<ChatSummary> = emptyList(),
  val contacts: List<ContactItem> = emptyList(),
  val deviceContacts: List<DevicePhoneContact> = emptyList(),
  val isLoadingDeviceContacts: Boolean = false,
  val hasContactsPermission: Boolean = false,
  val statuses: List<StatusItem> = emptyList(),
  val callLogs: List<CallLogItem> = emptyList(),
  val blockedUsers: List<UserSummary> = emptyList(),
  val activeChatId: String? = null,
  val messagesByChat: Map<String, List<MessageItem>> = emptyMap(),
  val typingByChat: Map<String, List<TypingIndicator>> = emptyMap(),
  val userSearchResults: List<UserSummary> = emptyList(),
  val isSearchingUsers: Boolean = false,
  val globalMessageResults: List<MessageItem> = emptyList(),
  val isSearchingGlobalMessages: Boolean = false,
  val inspectedProfile: UserProfileResponse? = null,
  val isLoadingProfile: Boolean = false,
  val activeCall: ActiveCallState = ActiveCallState(),
  val errorMessage: String? = null,
  val infoMessage: String? = null,
)

class ChatLankaViewModel(application: Application) : AndroidViewModel(application) {

  private val prefs = AppPreferences(application)
  private val db = AppDatabase.getInstance(application)
  private val api = ChatLankaApiClient()
  private val socket = SocketManager()
  private val streamChat = StreamChatManager(application)
  private val localBackend = LocalChatBackend(application, db.localModeDao())
  private val repo = ChatLankaRepository(prefs, db, api, socket, streamChat, localBackend)

  val mediaHelper = MediaHelper(application)
  val deviceContactsHelper = DeviceContactsHelper(application)
  private val notificationHelper = NotificationHelper(application)

  val darkMode: StateFlow<Boolean> =
    repo.darkModeFlow.stateIn(viewModelScope, SharingStarted.Eagerly, true)

  val socketConnected: StateFlow<Boolean> = repo.socketConnectedFlow
  val streamConnected: StateFlow<Boolean> = repo.streamConnectedFlow

  private val _uiState = MutableStateFlow(ChatLankaUiState())
  val uiState: StateFlow<ChatLankaUiState> = _uiState.asStateFlow()

  private var callTimerJob: Job? = null
  private var typingStopJob: Job? = null
  private var isTypingActive = false

  val webRtcManager =
    WebRtcCallManager(
      context = application,
      onLocalIceCandidate = { candidate, sdpMid, sdpMLineIndex ->
        val peerId = _uiState.value.activeCall.peerUser?.id.orEmpty()
        if (peerId.isNotBlank()) {
          socket.emitIceCandidate(peerId, candidate, sdpMid, sdpMLineIndex)
        }
      },
      onLocalOfferCreated = { sdp ->
        val call = _uiState.value.activeCall
        val peerId = call.peerUser?.id.orEmpty()
        if (peerId.isNotBlank()) {
          socket.emitCallOffer(peerId, sdp, call.callId)
        }
      },
      onLocalAnswerCreated = { sdp ->
        val call = _uiState.value.activeCall
        val peerId = call.peerUser?.id.orEmpty()
        if (peerId.isNotBlank()) {
          socket.emitCallAnswer(peerId, sdp, call.callId)
        }
      },
      onConnectionConnected = {
        viewModelScope.launch {
          _uiState.update { state ->
            if (state.activeCall.phase != CallPhase.IDLE) {
              state.copy(
                activeCall =
                  state.activeCall.copy(
                    phase = CallPhase.CONNECTED,
                    statusLabel = "Connected",
                  )
              )
            } else {
              state
            }
          }
          startCallDurationTimer()
        }
      },
      onConnectionClosed = {
        viewModelScope.launch {
          val phase = _uiState.value.activeCall.phase
          if (phase == CallPhase.CONNECTED) {
            endCurrentCall(sendSignal = false)
          }
        }
      },
    )

  init {
    observeSocketEvents()
    observeStreamEvents()
    initializeApp()
  }

  private fun initializeApp() {
    viewModelScope.launch {
      val url = repo.getApiUrl()
      val cachedUser = repo.getStoredUser()
      val token = repo.getStoredToken()

      val hasReadContacts =
        ContextCompat.checkSelfPermission(getApplication(), Manifest.permission.READ_CONTACTS) ==
          PackageManager.PERMISSION_GRANTED
      _uiState.update {
        it.copy(
          apiUrl = url,
          currentUser = cachedUser,
          isLoggedIn = token.isNotBlank() && cachedUser != null,
          hasContactsPermission = hasReadContacts,
        )
      }
      if (hasReadContacts) {
        refreshDeviceContacts()
      }

      if (token.isNotBlank()) {
        val cachedChats = repo.getCachedChats()
        if (cachedChats.isNotEmpty()) {
          _uiState.update { it.copy(chats = cachedChats) }
        }
      }

      delay(1100L)
      _uiState.update { it.copy(isSplashReady = true) }

      if (token.isNotBlank()) {
        repo.restoreSessionAndConnect().onSuccess { freshUser ->
          _uiState.update { it.copy(currentUser = freshUser, isLoggedIn = true) }
          refreshAllWorkspaceData()
        }
      }
    }
  }

  private fun observeSocketEvents() {
    viewModelScope.launch {
      repo.socketEventsFlow.collect { event ->
        when (event) {
          is SocketEvent.PresenceUpdate -> handlePresenceUpdate(event)
          is SocketEvent.TypingUpdate -> handleTypingUpdate(event)
          is SocketEvent.NewMessage -> handleNewMessage(event.message)
          is SocketEvent.MessageUpdated -> handleMessageUpdated(event.message)
          is SocketEvent.MessageDeleted -> handleMessageDeleted(event)
          is SocketEvent.MessagesRead -> handleMessagesRead(event)
          is SocketEvent.MessagesDelivered -> handleMessagesDelivered(event)
          is SocketEvent.ChatUpdated -> refreshChats()
          is SocketEvent.CallIncoming -> handleCallIncoming(event)
          is SocketEvent.CallCreated -> {
            _uiState.update {
              it.copy(activeCall = it.activeCall.copy(callId = event.callId))
            }
          }
          is SocketEvent.CallAccepted -> handleCallAccepted(event)
          is SocketEvent.CallRejected -> handleCallRejected(event)
          is SocketEvent.CallOffer -> webRtcManager.onRemoteOfferReceived(event.sdp)
          is SocketEvent.CallAnswer -> webRtcManager.onRemoteAnswerReceived(event.sdp)
          is SocketEvent.CallIceCandidate -> {
            webRtcManager.addRemoteIceCandidate(event.candidate, event.sdpMid, event.sdpMLineIndex)
          }
          is SocketEvent.CallEnded -> endCurrentCall(sendSignal = false, infoText = "Call ended")
        }
      }
    }
  }

  private fun observeStreamEvents() {
    viewModelScope.launch {
      repo.streamActiveFlow.collectLatest { active ->
        _uiState.update { it.copy(isStreamActive = active) }
      }
    }
    viewModelScope.launch {
      repo.streamChannelsFlow.collectLatest { channels ->
        if (repo.streamActiveFlow.value) {
          _uiState.update { it.copy(chats = channels, isLoadingChats = false) }
        }
      }
    }
    viewModelScope.launch {
      repo.streamMessagesFlow.collectLatest { streamMap ->
        if (repo.streamActiveFlow.value && streamMap.isNotEmpty()) {
          _uiState.update { state ->
            state.copy(messagesByChat = state.messagesByChat + streamMap)
          }
        }
      }
    }
    viewModelScope.launch {
      repo.streamTypingFlow.collectLatest { typingMap ->
        if (repo.streamActiveFlow.value) {
          _uiState.update { state ->
            state.copy(typingByChat = state.typingByChat + typingMap)
          }
        }
      }
    }
  }

  private fun handlePresenceUpdate(event: SocketEvent.PresenceUpdate) {
    _uiState.update { state ->
      val updatedChats =
        state.chats.map { chat ->
          val updatedParticipants =
            chat.participants.map { p ->
              if (p.id == event.userId) p.copy(isOnline = event.isOnline, lastSeen = event.lastSeen)
              else p
            }
          chat.copy(participants = updatedParticipants)
        }
      val updatedContacts =
        state.contacts.map { contact ->
          if (contact.user.id == event.userId) {
            contact.copy(user = contact.user.copy(isOnline = event.isOnline, lastSeen = event.lastSeen))
          } else {
            contact
          }
        }
      val updatedInspected =
        state.inspectedProfile?.let { prof ->
          if (prof.user.id == event.userId) {
            prof.copy(user = prof.user.copy(isOnline = event.isOnline, lastSeen = event.lastSeen))
          } else {
            prof
          }
        }
      state.copy(
        chats = updatedChats,
        contacts = updatedContacts,
        inspectedProfile = updatedInspected,
      )
    }
  }

  private fun handleTypingUpdate(event: SocketEvent.TypingUpdate) {
    val ind = event.indicator
    if (ind.userId == _uiState.value.currentUser?.summary?.id) return
    _uiState.update { state ->
      val currentList = state.typingByChat[ind.chatId].orEmpty().filter { it.userId != ind.userId }
      val nextList = if (ind.isTyping) currentList + ind else currentList
      state.copy(typingByChat = state.typingByChat + (ind.chatId to nextList))
    }
  }

  private fun handleNewMessage(msg: MessageItem) {
    viewModelScope.launch { repo.cacheMessages(listOf(msg)) }
    val myId = _uiState.value.currentUser?.summary?.id.orEmpty()
    val isCurrentlyViewing = _uiState.value.activeChatId == msg.chatId

    _uiState.update { state ->
      val existingList = state.messagesByChat[msg.chatId].orEmpty()
      val updatedList =
        if (existingList.any { it.id == msg.id }) {
          existingList.map { if (it.id == msg.id) msg else it }
        } else {
          existingList + msg
        }

      val updatedChats =
        state.chats
          .map { chat ->
            if (chat.id == msg.chatId) {
              val nextUnread =
                if (msg.senderId != myId && !isCurrentlyViewing) chat.unreadCount + 1
                else if (isCurrentlyViewing) 0
                else chat.unreadCount
              chat.copy(
                unreadCount = nextUnread,
                updatedAt = msg.createdAt,
                lastMessage =
                  LastMessagePreview(
                    id = msg.id,
                    type = msg.type,
                    text =
                      when {
                        msg.deletedForEveryone -> "This message was deleted"
                        msg.text.isNotBlank() -> msg.text
                        msg.type == "image" -> "Photo"
                        msg.type == "video" -> "Video"
                        msg.type == "voice" -> "Voice message"
                        msg.type == "document" -> msg.fileName.ifBlank { "Document" }
                        else -> ""
                      },
                    senderId = msg.senderId,
                    senderName = msg.senderName,
                    createdAt = msg.createdAt,
                    deletedForEveryone = msg.deletedForEveryone,
                  ),
              )
            } else {
              chat
            }
          }
          .sortedByDescending { JsonParsers.parseIsoToEpoch(it.updatedAt) }

      state.copy(
        messagesByChat = state.messagesByChat + (msg.chatId to updatedList),
        chats = updatedChats,
      )
    }

    if (_uiState.value.chats.none { it.id == msg.chatId }) {
      refreshChats()
    }

    if (isCurrentlyViewing && msg.senderId != myId) {
      viewModelScope.launch { repo.markChatRead(msg.chatId) }
    } else if (msg.senderId != myId) {
      val settings = _uiState.value.currentUser?.settings
      val chat = _uiState.value.chats.firstOrNull { it.id == msg.chatId }
      val allowed =
        if (chat?.isGroup == true) settings?.notifications?.groups != false
        else settings?.notifications?.messages != false
      if (allowed) {
        val preview =
          when {
            msg.text.isNotBlank() -> msg.text
            msg.type == "image" -> "Sent a photo"
            msg.type == "video" -> "Sent a video"
            msg.type == "voice" -> "Sent a voice message"
            msg.type == "document" -> "Sent ${msg.fileName.ifBlank { "a document" }}"
            else -> "New message"
          }
        val title =
          if (chat?.isGroup == true) "${chat.name}: ${msg.senderName}"
          else msg.senderName.ifBlank { "CHAT LANKA" }
        notificationHelper.notifyNewMessage(
          senderName = title,
          previewText = preview,
          soundEnabled = settings?.notifications?.sound != false,
          notifId = msg.chatId.hashCode(),
        )
      }
    }
  }

  private fun handleMessageUpdated(msg: MessageItem) {
    viewModelScope.launch { repo.cacheMessages(listOf(msg)) }
    _uiState.update { state ->
      val current = state.messagesByChat[msg.chatId] ?: return@update state
      state.copy(
        messagesByChat =
          state.messagesByChat + (msg.chatId to current.map { if (it.id == msg.id) msg else it })
      )
    }
  }

  private fun handleMessageDeleted(event: SocketEvent.MessageDeleted) {
    if (event.scope == "everyone" && event.message != null) {
      handleMessageUpdated(event.message)
      refreshChats()
    } else {
      viewModelScope.launch { repo.removeCachedMessage(event.messageId) }
      _uiState.update { state ->
        val current = state.messagesByChat[event.chatId] ?: return@update state
        state.copy(
          messagesByChat =
            state.messagesByChat + (event.chatId to current.filterNot { it.id == event.messageId })
        )
      }
    }
  }

  private fun handleMessagesRead(event: SocketEvent.MessagesRead) {
    _uiState.update { state ->
      val current = state.messagesByChat[event.chatId] ?: return@update state
      val updated =
        current.map { msg ->
          val nextRead =
            if (msg.readBy.contains(event.readerId)) msg.readBy else msg.readBy + event.readerId
          val nextDelivered =
            if (msg.deliveredTo.contains(event.readerId)) msg.deliveredTo
            else msg.deliveredTo + event.readerId
          msg.copy(readBy = nextRead, deliveredTo = nextDelivered)
        }
      state.copy(messagesByChat = state.messagesByChat + (event.chatId to updated))
    }
  }

  private fun handleMessagesDelivered(event: SocketEvent.MessagesDelivered) {
    _uiState.update { state ->
      val current = state.messagesByChat[event.chatId] ?: return@update state
      val updated =
        current.map { msg ->
          val nextDelivered =
            if (msg.deliveredTo.contains(event.userId)) msg.deliveredTo
            else msg.deliveredTo + event.userId
          msg.copy(deliveredTo = nextDelivered)
        }
      state.copy(messagesByChat = state.messagesByChat + (event.chatId to updated))
    }
  }

  private fun handleCallIncoming(event: SocketEvent.CallIncoming) {
    if (_uiState.value.activeCall.phase != CallPhase.IDLE) {
      socket.emitCallReject(event.fromUser.id, event.callId, "busy")
      return
    }
    _uiState.update {
      it.copy(
        activeCall =
          ActiveCallState(
            phase = CallPhase.INCOMING_RINGING,
            callId = event.callId,
            peerUser = event.fromUser,
            callType = event.callType,
            isVideoEnabled = event.callType == "video",
            isSpeakerOn = event.callType == "video",
            statusLabel =
              if (event.callType == "video") "Incoming video call..." else "Incoming voice call...",
          )
      )
    }
    val settings = _uiState.value.currentUser?.settings
    if (settings?.notifications?.calls != false) {
      notificationHelper.notifyIncomingCall(
        callerName = event.fromUser.profileName,
        callType = event.callType,
        soundEnabled = settings?.notifications?.sound != false,
      )
    }
  }

  private fun handleCallAccepted(event: SocketEvent.CallAccepted) {
    val call = _uiState.value.activeCall
    if (call.phase != CallPhase.OUTGOING_RINGING) return
    val isVideo = call.callType == "video"
    _uiState.update {
      it.copy(
        activeCall =
          it.activeCall.copy(
            phase = CallPhase.CONNECTING,
            callId = event.callId.ifBlank { it.activeCall.callId },
            statusLabel = "Connecting...",
          )
      )
    }
    webRtcManager.startSession(isVideo = isVideo)
    webRtcManager.createOffer()
  }

  private fun handleCallRejected(event: SocketEvent.CallRejected) {
    val msg = if (event.reason == "busy") "User is busy" else "Call declined"
    endCurrentCall(sendSignal = false, infoText = msg)
  }

  fun clearMessages() {
    _uiState.update { it.copy(errorMessage = null, infoMessage = null, serverStatusMessage = null) }
  }

  fun resolveMediaUrl(path: String): String =
    JsonParsers.resolveMediaUrl(_uiState.value.apiUrl, path)

  fun saveApiUrl(url: String) {
    viewModelScope.launch {
      val wasLocal = _uiState.value.apiUrl.isBlank()
      val saved = repo.saveApiUrl(url)
      val isNowLocal = saved.isBlank()
      if (isNowLocal) {
        streamChat.disconnect()
        socket.disconnect()
      }
      if (wasLocal != isNowLocal && _uiState.value.isLoggedIn) {
        mediaHelper.release()
        endCurrentCall(sendSignal = !wasLocal)
        repo.logout()
        _uiState.update {
          ChatLankaUiState(
            isSplashReady = true,
            isLoggedIn = false,
            apiUrl = saved,
            infoMessage =
              if (isNowLocal) "Switched to On-Device Mode. Please sign in or create an account."
              else "Server URL saved. Please sign in to your server account.",
          )
        }
        return@launch
      }

      _uiState.update {
        it.copy(
          apiUrl = saved,
          infoMessage =
            if (isNowLocal) "On-Device Mode active (No server needed)"
            else "Server URL saved",
        )
      }
      val token = repo.getStoredToken()
      if (token.isNotBlank() && saved.isNotBlank()) {
        repo.restoreSessionAndConnect()
        refreshAllWorkspaceData()
      }
    }
  }

  fun testServerConnection(url: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isTestingServer = true, serverStatusMessage = null) }
      val res = repo.testServerHealth(url)
      _uiState.update { state ->
        state.copy(
          isTestingServer = false,
          serverStatusMessage =
            res.fold(
              onSuccess = { msg -> "OK: $msg" },
              onFailure = { err -> "Error: ${err.message ?: "Unable to reach server"}" },
            ),
        )
      }
    }
  }

  fun login(username: String, password: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isAuthLoading = true, errorMessage = null) }
      val res = repo.login(username, password)
      res.fold(
        onSuccess = { auth ->
          _uiState.update {
            it.copy(
              isAuthLoading = false,
              isLoggedIn = true,
              currentUser = auth.user,
              errorMessage = null,
            )
          }
          refreshAllWorkspaceData()
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              isAuthLoading = false,
              errorMessage = err.message ?: "Login failed.",
            )
          }
        },
      )
    }
  }

  fun register(
    username: String,
    password: String,
    confirmPassword: String,
    phoneNumber: String,
    profileName: String,
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(isAuthLoading = true, errorMessage = null) }
      val res = repo.register(username, password, confirmPassword, phoneNumber, profileName)
      res.fold(
        onSuccess = { auth ->
          _uiState.update {
            it.copy(
              isAuthLoading = false,
              isLoggedIn = true,
              currentUser = auth.user,
              errorMessage = null,
            )
          }
          refreshAllWorkspaceData()
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              isAuthLoading = false,
              errorMessage = err.message ?: "Registration failed.",
            )
          }
        },
      )
    }
  }

  fun logout() {
    viewModelScope.launch {
      mediaHelper.release()
      endCurrentCall(sendSignal = true)
      repo.logout()
      _uiState.update {
        ChatLankaUiState(
          isSplashReady = true,
          isLoggedIn = false,
          apiUrl = it.apiUrl,
        )
      }
    }
  }

  fun refreshAllWorkspaceData() {
    refreshChats()
    refreshContacts()
    refreshStatuses()
    refreshCallLogs()
  }

  fun refreshChats() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingChats = true) }
      repo.fetchChats().fold(
        onSuccess = { chats -> _uiState.update { it.copy(chats = chats, isLoadingChats = false) } },
        onFailure = { _uiState.update { it.copy(isLoadingChats = false) } },
      )
    }
  }

  fun refreshContacts() {
    viewModelScope.launch {
      repo.getContacts().onSuccess { list -> _uiState.update { it.copy(contacts = list) } }
    }
  }

  fun refreshStatuses() {
    viewModelScope.launch {
      repo.getStatuses().onSuccess { list -> _uiState.update { it.copy(statuses = list) } }
    }
  }

  fun refreshCallLogs() {
    viewModelScope.launch {
      repo.getCallLogs().onSuccess { list -> _uiState.update { it.copy(callLogs = list) } }
    }
  }

  fun refreshBlockedUsers() {
    viewModelScope.launch {
      repo.getBlockedUsers().onSuccess { list -> _uiState.update { it.copy(blockedUsers = list) } }
    }
  }

  fun searchUsers(query: String) {
    viewModelScope.launch {
      if (query.isBlank()) {
        _uiState.update { it.copy(userSearchResults = emptyList(), isSearchingUsers = false) }
        return@launch
      }
      _uiState.update { it.copy(isSearchingUsers = true) }
      repo.searchUsers(query).fold(
        onSuccess = { users ->
          _uiState.update { it.copy(userSearchResults = users, isSearchingUsers = false) }
        },
        onFailure = { err ->
          _uiState.update { it.copy(isSearchingUsers = false, errorMessage = err.message) }
        },
      )
    }
  }

  fun searchGlobalMessages(query: String) {
    viewModelScope.launch {
      if (query.isBlank()) {
        _uiState.update {
          it.copy(globalMessageResults = emptyList(), isSearchingGlobalMessages = false)
        }
        return@launch
      }
      _uiState.update { it.copy(isSearchingGlobalMessages = true) }
      repo.searchAllMessages(query).fold(
        onSuccess = { msgs ->
          _uiState.update {
            it.copy(globalMessageResults = msgs, isSearchingGlobalMessages = false)
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(isSearchingGlobalMessages = false, errorMessage = err.message)
          }
        },
      )
    }
  }

  fun addContactByUser(user: UserSummary) {
    viewModelScope.launch {
      repo.addContact(userId = user.id).fold(
        onSuccess = {
          refreshContacts()
          _uiState.update { it.copy(infoMessage = "${user.profileName} added to contacts") }
        },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  fun addContactByIdentifier(identifier: String) {
    viewModelScope.launch {
      val trimmed = identifier.trim()
      if (trimmed.isBlank()) return@launch
      val normalizedPhone =
        if (trimmed.any { it.isLetter() }) "" else DeviceContactsHelper.normalizePhoneNumber(trimmed)
      val matchedPhoneName =
        if (normalizedPhone.isNotBlank()) {
          _uiState.value.deviceContacts
            .firstOrNull { it.normalizedPhone == normalizedPhone }
            ?.displayName
            .orEmpty()
        } else {
          ""
        }
      val res =
        if (normalizedPhone.isNotBlank()) {
          repo.addContact(phoneNumber = normalizedPhone, nickname = matchedPhoneName)
        } else {
          repo.addContact(username = trimmed.removePrefix("@"))
        }

      res.fold(
        onSuccess = { c ->
          refreshContacts()
          _uiState.update { it.copy(infoMessage = "${c.user.profileName} added to contacts") }
        },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  fun removeContact(contactIdOrUserId: String) {
    viewModelScope.launch {
      repo.removeContact(contactIdOrUserId).onSuccess {
        refreshContacts()
        _uiState.update { it.copy(infoMessage = "Contact removed") }
      }
    }
  }

  fun openPrivateChatWithUser(userId: String, onChatReady: (String) -> Unit) {
    viewModelScope.launch {
      repo.openPrivateChat(userId).fold(
        onSuccess = { chat ->
          _uiState.update { state ->
            val exists = state.chats.any { it.id == chat.id }
            val nextChats =
              if (exists) state.chats.map { if (it.id == chat.id) chat else it }
              else listOf(chat) + state.chats
            state.copy(chats = nextChats)
          }
          onChatReady(chat.id)
        },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  fun onContactsPermissionResult(granted: Boolean) {
    _uiState.update { it.copy(hasContactsPermission = granted) }
    if (granted) {
      refreshDeviceContacts()
    } else {
      _uiState.update {
        it.copy(infoMessage = "You can still use 'Pick Contact' or enter any WhatsApp phone number.")
      }
    }
  }

  fun refreshDeviceContacts() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingDeviceContacts = true) }
      val list = deviceContactsHelper.loadDeviceContacts()
      _uiState.update {
        it.copy(
          deviceContacts = list,
          isLoadingDeviceContacts = false,
          hasContactsPermission = true,
        )
      }
    }
  }

  fun onPickedSystemContact(uri: Uri, openChatImmediately: Boolean = false, onChatReady: (String) -> Unit = {}) {
    val picked = deviceContactsHelper.readPickedPhoneContact(uri)
    if (picked == null) {
      _uiState.update { it.copy(errorMessage = "Selected contact has no valid phone number.") }
      return
    }
    _uiState.update { state ->
      val merged =
        (listOf(picked) + state.deviceContacts).distinctBy { it.normalizedPhone }
      state.copy(deviceContacts = merged)
    }
    if (openChatImmediately) {
      openChatWithPhoneNumber(picked.displayName, picked.normalizedPhone, onChatReady)
    } else {
      viewModelScope.launch {
        repo.addContact(
          phoneNumber = picked.normalizedPhone,
          nickname = picked.displayName,
        ).fold(
          onSuccess = { c ->
            refreshContacts()
            _uiState.update { it.copy(infoMessage = "${c.user.profileName} saved to CHAT LANKA contacts") }
          },
          onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
        )
      }
    }
  }

  fun openChatWithPhoneNumber(
    displayName: String,
    phoneNumber: String,
    onChatReady: (String) -> Unit,
  ) {
    viewModelScope.launch {
      repo.openChatByPhoneNumber(displayName, phoneNumber).fold(
        onSuccess = { chat ->
          refreshContacts()
          _uiState.update { state ->
            val exists = state.chats.any { it.id == chat.id }
            val nextChats =
              if (exists) state.chats.map { if (it.id == chat.id) chat else it }
              else listOf(chat) + state.chats
            state.copy(chats = nextChats)
          }
          onChatReady(chat.id)
        },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  fun openWhatsAppChat(phoneNumber: String, message: String = "") {
    deviceContactsHelper.openWhatsAppChat(phoneNumber, message).onFailure { err ->
      _uiState.update { it.copy(errorMessage = err.message ?: "Unable to open WhatsApp.") }
    }
  }

  fun enterChat(chatId: String) {
    _uiState.update { state ->
      state.copy(
        activeChatId = chatId,
        chats = state.chats.map { if (it.id == chatId) it.copy(unreadCount = 0) else it },
      )
    }
    repo.watchChat(chatId)
    viewModelScope.launch {
      if (!repo.streamActiveFlow.value) {
        val cached = repo.getCachedMessages(chatId)
        if (cached.isNotEmpty() && _uiState.value.messagesByChat[chatId].isNullOrEmpty()) {
          _uiState.update { it.copy(messagesByChat = it.messagesByChat + (chatId to cached)) }
        }
        repo.fetchMessages(chatId).onSuccess { fresh ->
          _uiState.update { it.copy(messagesByChat = it.messagesByChat + (chatId to fresh)) }
        }
      }
      repo.markChatRead(chatId)
    }
  }

  fun leaveChatScreen(chatId: String) {
    repo.stopWatchingChat()
    if (isTypingActive) {
      viewModelScope.launch { repo.sendTyping(chatId, false) }
      isTypingActive = false
    }
    typingStopJob?.cancel()
    mediaHelper.stopVoicePlayback()
    _uiState.update {
      if (it.activeChatId == chatId) it.copy(activeChatId = null) else it
    }
  }

  fun onComposerTextChanged(chatId: String, text: String) {
    if (text.isNotBlank()) {
      if (!isTypingActive) {
        isTypingActive = true
        viewModelScope.launch { repo.sendTyping(chatId, true) }
      }
      typingStopJob?.cancel()
      typingStopJob =
        viewModelScope.launch {
          delay(2200L)
          isTypingActive = false
          repo.sendTyping(chatId, false)
        }
    } else if (isTypingActive) {
      isTypingActive = false
      typingStopJob?.cancel()
      viewModelScope.launch { repo.sendTyping(chatId, false) }
    }
  }

  fun sendTextMessage(chatId: String, text: String, replyToId: String?) {
    val clean = text.trim()
    if (clean.isBlank()) return
    if (isTypingActive) {
      isTypingActive = false
      typingStopJob?.cancel()
      viewModelScope.launch { repo.sendTyping(chatId, false) }
    }
    viewModelScope.launch {
      repo.sendMessage(chatId = chatId, type = "text", text = clean, replyToId = replyToId)
        .fold(
          onSuccess = { msg -> handleNewMessage(msg) },
          onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
        )
    }
  }

  fun sendMediaUri(
    chatId: String,
    uri: Uri,
    messageType: String,
    caption: String = "",
    replyToId: String? = null,
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(isUploading = true) }
      val picked = mediaHelper.copyUriToTempFile(uri, fallbackPrefix = messageType)
      if (picked == null) {
        _uiState.update {
          it.copy(isUploading = false, errorMessage = "Unable to read selected file.")
        }
        return@launch
      }
      val sendRes =
        repo.sendMediaFile(
          chatId = chatId,
          file = picked.file,
          fileName = picked.displayName,
          mimeType = picked.mimeType,
          messageType = messageType,
          caption = caption,
          replyToId = replyToId,
        )
      picked.file.delete()

      sendRes.fold(
        onSuccess = { msg ->
          handleNewMessage(msg)
          _uiState.update { it.copy(isUploading = false) }
        },
        onFailure = { err ->
          _uiState.update { it.copy(isUploading = false, errorMessage = err.message) }
        },
      )
    }
  }

  fun stopAndSendVoiceMessage(chatId: String, replyToId: String?) {
    val recorded = mediaHelper.stopAndGetVoiceRecording() ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isUploading = true) }
      val sendRes =
        repo.sendMediaFile(
          chatId = chatId,
          file = recorded.file,
          fileName = recorded.file.name,
          mimeType = "audio/mp4",
          messageType = "voice",
          durationSec = recorded.durationSec,
          replyToId = replyToId,
        )
      recorded.file.delete()
      sendRes.fold(
        onSuccess = { msg ->
          handleNewMessage(msg)
          _uiState.update { it.copy(isUploading = false) }
        },
        onFailure = { err ->
          _uiState.update { it.copy(isUploading = false, errorMessage = err.message) }
        },
      )
    }
  }

  fun editMessage(chatId: String, messageId: String, newText: String) {
    viewModelScope.launch {
      repo.editMessage(chatId, messageId, newText).fold(
        onSuccess = { updated ->
          handleMessageUpdated(updated)
          refreshChats()
        },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  fun deleteMessage(messageId: String, chatId: String, forEveryone: Boolean) {
    viewModelScope.launch {
      repo.deleteMessage(messageId, forEveryone).fold(
        onSuccess = { updated ->
          if (forEveryone) {
            handleMessageUpdated(updated)
          } else {
            _uiState.update { state ->
              val current = state.messagesByChat[chatId].orEmpty()
              state.copy(
                messagesByChat =
                  state.messagesByChat + (chatId to current.filterNot { it.id == messageId })
              )
            }
          }
          refreshChats()
        },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  fun reactToMessage(chatId: String, messageId: String, emoji: String) {
    viewModelScope.launch {
      repo.reactToMessage(chatId, messageId, emoji).fold(
        onSuccess = { updated -> handleMessageUpdated(updated) },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  fun createGroup(
    name: String,
    description: String,
    memberIds: List<String>,
    avatarUri: Uri? = null,
    onCreated: (String) -> Unit = {},
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(isUploading = avatarUri != null) }
      var avatarUrl = ""
      if (avatarUri != null) {
        val picked = mediaHelper.copyUriToTempFile(avatarUri, "group")
        if (picked != null) {
          repo.uploadFile(picked.file, picked.displayName, picked.mimeType).onSuccess {
            avatarUrl = it.url
          }
          picked.file.delete()
        }
      }
      repo.createGroup(name, description, avatarUrl, memberIds).fold(
        onSuccess = { chat ->
          _uiState.update { state ->
            state.copy(
              isUploading = false,
              chats = listOf(chat) + state.chats,
              infoMessage = "Group '${chat.name}' created",
            )
          }
          onCreated(chat.id)
        },
        onFailure = { err ->
          _uiState.update { it.copy(isUploading = false, errorMessage = err.message) }
        },
      )
    }
  }

  fun updateGroupDetails(
    chatId: String,
    name: String? = null,
    description: String? = null,
    avatarUri: Uri? = null,
  ) {
    viewModelScope.launch {
      var avatarUrl: String? = null
      if (avatarUri != null) {
        _uiState.update { it.copy(isUploading = true) }
        val picked = mediaHelper.copyUriToTempFile(avatarUri, "group_avatar")
        if (picked != null) {
          repo.uploadFile(picked.file, picked.displayName, picked.mimeType).onSuccess {
            avatarUrl = it.url
          }
          picked.file.delete()
        }
        _uiState.update { it.copy(isUploading = false) }
      }
      repo.updateGroup(chatId, name, description, avatarUrl).fold(
        onSuccess = { updated -> updateSingleChatInState(updated) },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  fun addGroupMembers(chatId: String, memberIds: List<String>) {
    viewModelScope.launch {
      repo.addGroupMembers(chatId, memberIds).fold(
        onSuccess = { updated -> updateSingleChatInState(updated) },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  fun removeGroupMember(chatId: String, memberId: String) {
    viewModelScope.launch {
      repo.removeGroupMember(chatId, memberId).fold(
        onSuccess = { updated ->
          if (memberId == _uiState.value.currentUser?.summary?.id) {
            _uiState.update { state ->
              state.copy(
                chats = state.chats.filterNot { it.id == chatId },
                infoMessage = "Left group",
              )
            }
          } else {
            updateSingleChatInState(updated)
          }
        },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  fun toggleGroupAdmin(chatId: String, userId: String, makeAdmin: Boolean) {
    viewModelScope.launch {
      repo.setGroupAdmin(chatId, userId, makeAdmin).fold(
        onSuccess = { updated -> updateSingleChatInState(updated) },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  private fun updateSingleChatInState(updated: ChatSummary) {
    _uiState.update { state ->
      state.copy(chats = state.chats.map { if (it.id == updated.id) updated else it })
    }
  }

  fun postTextStatus(text: String, bgColor: String) {
    viewModelScope.launch {
      repo.createTextStatus(text, bgColor).fold(
        onSuccess = { status ->
          _uiState.update {
            it.copy(statuses = listOf(status) + it.statuses, infoMessage = "Status posted")
          }
        },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  fun postImageStatus(uri: Uri, caption: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isUploading = true) }
      val picked = mediaHelper.copyUriToTempFile(uri, "status")
      if (picked == null) {
        _uiState.update { it.copy(isUploading = false, errorMessage = "Unable to read image") }
        return@launch
      }
      val uploadRes = repo.uploadFile(picked.file, picked.displayName, picked.mimeType)
      picked.file.delete()

      uploadRes.fold(
        onSuccess = { uploaded ->
          repo.createImageStatus(uploaded.url, caption).fold(
            onSuccess = { status ->
              _uiState.update {
                it.copy(
                  isUploading = false,
                  statuses = listOf(status) + it.statuses,
                  infoMessage = "Image status posted",
                )
              }
            },
            onFailure = { err ->
              _uiState.update { it.copy(isUploading = false, errorMessage = err.message) }
            },
          )
        },
        onFailure = { err ->
          _uiState.update { it.copy(isUploading = false, errorMessage = err.message) }
        },
      )
    }
  }

  fun markStatusViewed(statusId: String) {
    viewModelScope.launch {
      repo.markStatusViewed(statusId).onSuccess { count ->
        _uiState.update { state ->
          state.copy(
            statuses =
              state.statuses.map { s ->
                if (s.id == statusId) s.copy(hasViewed = true, viewCount = count) else s
              }
          )
        }
      }
    }
  }

  fun deleteStatus(statusId: String) {
    viewModelScope.launch {
      repo.deleteStatus(statusId).onSuccess {
        _uiState.update { state ->
          state.copy(
            statuses = state.statuses.filterNot { it.id == statusId },
            infoMessage = "Status deleted",
          )
        }
      }
    }
  }

  fun loadOtherUserProfile(userId: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingProfile = true, inspectedProfile = null) }
      repo.getUserProfile(userId).fold(
        onSuccess = { profile ->
          _uiState.update { it.copy(isLoadingProfile = false, inspectedProfile = profile) }
        },
        onFailure = { err ->
          _uiState.update { it.copy(isLoadingProfile = false, errorMessage = err.message) }
        },
      )
    }
  }

  fun updateMyProfile(
    profileName: String,
    bio: String,
    phoneNumber: String,
    newAvatarUri: Uri? = null,
  ) {
    viewModelScope.launch {
      var uploadedAvatarUrl: String? = null
      if (newAvatarUri != null) {
        _uiState.update { it.copy(isUploading = true) }
        val picked = mediaHelper.copyUriToTempFile(newAvatarUri, "avatar")
        if (picked != null) {
          repo.uploadFile(picked.file, picked.displayName, picked.mimeType).onSuccess {
            uploadedAvatarUrl = it.url
          }
          picked.file.delete()
        }
        _uiState.update { it.copy(isUploading = false) }
      }
      repo.updateProfile(profileName, bio, phoneNumber, uploadedAvatarUrl).fold(
        onSuccess = { updatedUser ->
          _uiState.update {
            it.copy(currentUser = updatedUser, infoMessage = "Profile updated")
          }
        },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  fun updateUserSettings(settings: UserSettings) {
    viewModelScope.launch {
      _uiState.update { state ->
        state.copy(currentUser = state.currentUser?.copy(settings = settings))
      }
      repo.updateSettings(settings).fold(
        onSuccess = { synced ->
          _uiState.update { state ->
            state.copy(currentUser = state.currentUser?.copy(settings = synced))
          }
        },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  fun changePassword(currentPassword: String, newPassword: String, onSuccess: () -> Unit) {
    viewModelScope.launch {
      repo.changePassword(currentPassword, newPassword).fold(
        onSuccess = { msg ->
          _uiState.update { it.copy(infoMessage = msg) }
          onSuccess()
        },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  fun toggleBlockUser(userId: String, block: Boolean) {
    viewModelScope.launch {
      val res = if (block) repo.blockUser(userId) else repo.unblockUser(userId)
      res.fold(
        onSuccess = {
          _uiState.update { state ->
            val currentBlocked = state.currentUser?.blockedUsers.orEmpty()
            val nextBlocked =
              if (block) (currentBlocked + userId).distinct()
              else currentBlocked.filterNot { it == userId }
            state.copy(
              currentUser = state.currentUser?.copy(blockedUsers = nextBlocked),
              inspectedProfile = state.inspectedProfile?.let {
                if (it.user.id == userId) it.copy(isBlockedByMe = block) else it
              },
              blockedUsers =
                if (!block) state.blockedUsers.filterNot { it.id == userId }
                else state.blockedUsers,
              infoMessage = if (block) "User blocked" else "User unblocked",
            )
          }
          refreshBlockedUsers()
        },
        onFailure = { err -> _uiState.update { it.copy(errorMessage = err.message) } },
      )
    }
  }

  // WebRTC Calling Controls
  fun startOutgoingCall(peer: UserSummary, callType: String) {
    if (_uiState.value.activeCall.phase != CallPhase.IDLE) return
    if (_uiState.value.apiUrl.isBlank()) {
      _uiState.update {
        it.copy(
          infoMessage =
            "Voice & video calls between separate phones require connecting a Backend Server URL in Settings."
        )
      }
      return
    }
    val isVideo = callType == "video"
    _uiState.update {
      it.copy(
        activeCall =
          ActiveCallState(
            phase = CallPhase.OUTGOING_RINGING,
            peerUser = peer,
            callType = callType,
            isVideoEnabled = isVideo,
            isSpeakerOn = isVideo,
            statusLabel = "Calling ${peer.profileName}...",
          )
      )
    }
    socket.emitCallInitiate(peer.id, callType)
  }

  fun acceptIncomingCall() {
    val call = _uiState.value.activeCall
    val peer = call.peerUser ?: return
    if (call.phase != CallPhase.INCOMING_RINGING) return

    val isVideo = call.callType == "video"
    _uiState.update {
      it.copy(
        activeCall =
          it.activeCall.copy(
            phase = CallPhase.CONNECTING,
            statusLabel = "Connecting...",
          )
      )
    }
    webRtcManager.startSession(isVideo = isVideo)
    socket.emitCallAccept(peer.id, call.callId)
  }

  fun rejectIncomingCall() {
    val call = _uiState.value.activeCall
    val peer = call.peerUser ?: return
    socket.emitCallReject(peer.id, call.callId, "declined")
    resetCallState()
    refreshCallLogs()
  }

  fun endCurrentCall(sendSignal: Boolean = true, infoText: String? = null) {
    val call = _uiState.value.activeCall
    if (call.phase == CallPhase.IDLE) return

    if (sendSignal) {
      val peerId = call.peerUser?.id.orEmpty()
      val missed = call.phase == CallPhase.OUTGOING_RINGING
      socket.emitCallEnd(peerId, call.callId, call.durationSec, missed)
    }
    resetCallState(infoText)
    refreshCallLogs()
  }

  private fun resetCallState(infoText: String? = null) {
    callTimerJob?.cancel()
    callTimerJob = null
    webRtcManager.closeSession()
    _uiState.update {
      it.copy(
        activeCall = ActiveCallState(),
        infoMessage = infoText ?: it.infoMessage,
      )
    }
  }

  fun toggleMute() {
    val next = !_uiState.value.activeCall.isMuted
    webRtcManager.setMuted(next)
    _uiState.update { it.copy(activeCall = it.activeCall.copy(isMuted = next)) }
  }

  fun toggleSpeaker() {
    val next = !_uiState.value.activeCall.isSpeakerOn
    webRtcManager.setSpeakerEnabled(next)
    _uiState.update { it.copy(activeCall = it.activeCall.copy(isSpeakerOn = next)) }
  }

  fun toggleVideoTrack() {
    val next = !_uiState.value.activeCall.isVideoEnabled
    webRtcManager.setVideoEnabled(next)
    _uiState.update { it.copy(activeCall = it.activeCall.copy(isVideoEnabled = next)) }
  }

  fun switchCamera() {
    webRtcManager.switchCamera()
  }

  private fun startCallDurationTimer() {
    if (callTimerJob?.isActive == true) return
    callTimerJob =
      viewModelScope.launch {
        while (isActive && _uiState.value.activeCall.phase == CallPhase.CONNECTED) {
          delay(1000L)
          _uiState.update { state ->
            state.copy(
              activeCall =
                state.activeCall.copy(durationSec = state.activeCall.durationSec + 1)
            )
          }
        }
      }
  }

  override fun onCleared() {
    super.onCleared()
    callTimerJob?.cancel()
    mediaHelper.release()
    webRtcManager.releaseAll()
    socket.disconnect()
  }
}
