package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.model.CallPhase
import com.example.data.model.UserSettings
import com.example.data.model.UserSummary
import com.example.ui.components.ServerConfigDialog
import com.example.ui.components.WebRtcCallOverlay
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.ChatConversationScreen
import com.example.ui.screens.ChatsHomeScreen
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.GroupsScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MyProfileScreen
import com.example.ui.screens.OtherUserProfileScreen
import com.example.ui.screens.RegisterScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StatusScreen
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.BlueSky
import com.example.ui.theme.ChatLankaTheme
import com.example.ui.viewmodel.ChatLankaViewModel

object Routes {
  const val SPLASH = "splash"
  const val LOGIN = "login"
  const val REGISTER = "register"
  const val CHATS = "chats"
  const val CONTACTS = "contacts"
  const val STATUS = "status"
  const val CALLS = "calls"
  const val PROFILE = "profile"
  const val GROUPS = "groups"
  const val SETTINGS = "settings"
  const val CHAT_DETAIL = "chat/{chatId}"
  const val USER_PROFILE = "user/{userId}"

  fun chatDetail(chatId: String) = "chat/${Uri.encode(chatId)}"

  fun userProfile(userId: String) = "user/${Uri.encode(userId)}"
}

private data class BottomTab(
  val route: String,
  val label: String,
  val icon: ImageVector,
  val tag: String,
)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent { ChatLankaRoot() }
  }
}

@Composable
fun ChatLankaRoot(vm: ChatLankaViewModel = viewModel()) {
  val state by vm.uiState.collectAsStateWithLifecycle()
  val darkMode by vm.darkMode.collectAsStateWithLifecycle()
  val socketConnected by vm.socketConnected.collectAsStateWithLifecycle()
  val streamConnected by vm.streamConnected.collectAsStateWithLifecycle()
  val isRecordingVoice by vm.mediaHelper.isRecordingVoice.collectAsStateWithLifecycle()
  val recordingSeconds by vm.mediaHelper.recordingSeconds.collectAsStateWithLifecycle()
  val playingMsgId by vm.mediaHelper.playingMessageId.collectAsStateWithLifecycle()
  val playbackProgressMs by vm.mediaHelper.playbackProgressMs.collectAsStateWithLifecycle()
  val playbackDurationMs by vm.mediaHelper.playbackDurationMs.collectAsStateWithLifecycle()

  val context = LocalContext.current
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }

  var showServerDialog by remember { mutableStateOf(false) }
  var pendingMediaChatId by remember { mutableStateOf<String?>(null) }
  var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
  var pendingPermissionAction by remember { mutableStateOf<(() -> Unit)?>(null) }
  var inspectedFallbackUser by remember { mutableStateOf<UserSummary?>(null) }

  val notifPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

  val contactsPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      vm.onContactsPermissionResult(granted)
    }

  val pickPhoneContactLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      if (result.resultCode == Activity.RESULT_OK) {
        result.data?.data?.let { contactUri ->
          vm.onPickedSystemContact(contactUri)
        }
      }
    }

  val singlePermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        pendingPermissionAction?.invoke()
      }
      pendingPermissionAction = null
    }

  val multiPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
      if (result.values.all { it }) {
        pendingPermissionAction?.invoke()
      }
      pendingPermissionAction = null
    }

  val chatImagePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      val targetChat = pendingMediaChatId
      if (uri != null && !targetChat.isNullOrBlank()) {
        vm.sendMediaUri(targetChat, uri, "image")
      }
    }

  val chatVideoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      val targetChat = pendingMediaChatId
      if (uri != null && !targetChat.isNullOrBlank()) {
        vm.sendMediaUri(targetChat, uri, "video")
      }
    }

  val chatDocumentPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      val targetChat = pendingMediaChatId
      if (uri != null && !targetChat.isNullOrBlank()) {
        vm.sendMediaUri(targetChat, uri, "document")
      }
    }

  val chatCameraLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
      val targetChat = pendingMediaChatId
      val uri = pendingCameraUri
      if (saved && uri != null && !targetChat.isNullOrBlank()) {
        vm.sendMediaUri(targetChat, uri, "image")
      }
      pendingCameraUri = null
    }

  fun withPermission(permission: String, action: () -> Unit) {
    val granted =
      ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    if (granted) {
      action()
    } else {
      pendingPermissionAction = action
      singlePermLauncher.launch(permission)
    }
  }

  fun withCallPermissions(isVideo: Boolean, action: () -> Unit) {
    val needed =
      if (isVideo) {
        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
      } else {
        arrayOf(Manifest.permission.RECORD_AUDIO)
      }
    val allGranted =
      needed.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
      }
    if (allGranted) {
      action()
    } else {
      pendingPermissionAction = action
      multiPermLauncher.launch(needed)
    }
  }

  LaunchedEffect(state.isSplashReady, state.isLoggedIn) {
    if (state.isSplashReady) {
      val currentRoute = navController.currentBackStackEntry?.destination?.route
      if (state.isLoggedIn &&
        (currentRoute == Routes.SPLASH || currentRoute == Routes.LOGIN || currentRoute == Routes.REGISTER)
      ) {
        navController.navigate(Routes.CHATS) {
          popUpTo(0) { inclusive = true }
        }
      } else if (!state.isLoggedIn &&
        currentRoute != Routes.LOGIN &&
        currentRoute != Routes.REGISTER
      ) {
        navController.navigate(Routes.LOGIN) {
          popUpTo(0) { inclusive = true }
        }
      }
    }
  }

  LaunchedEffect(state.isLoggedIn) {
    if (state.isLoggedIn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) {
        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  LaunchedEffect(state.errorMessage, state.infoMessage) {
    val msg = state.errorMessage ?: state.infoMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      vm.clearMessages()
    }
  }

  val tabs = remember {
    listOf(
      BottomTab(Routes.CHATS, "Chats", Icons.Filled.Chat, "tab_chats"),
      BottomTab(Routes.CONTACTS, "Contacts", Icons.Filled.Contacts, "tab_contacts"),
      BottomTab(Routes.STATUS, "Status", Icons.Filled.DonutLarge, "tab_status"),
      BottomTab(Routes.CALLS, "Calls", Icons.Filled.Call, "tab_calls"),
      BottomTab(Routes.PROFILE, "Profile", Icons.Filled.Person, "tab_profile"),
    )
  }

  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = navBackStackEntry?.destination?.route
  val showMainNav =
    state.isLoggedIn &&
      currentRoute in setOf(Routes.CHATS, Routes.CONTACTS, Routes.STATUS, Routes.CALLS, Routes.PROFILE)
  val totalUnread = remember(state.chats) { state.chats.sumOf { it.unreadCount } }

  fun navigateTab(route: String) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  ChatLankaTheme(darkTheme = darkMode) {
    Box(modifier = Modifier.fillMaxSize()) {
      BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = showMainNav && maxWidth >= 700.dp

        Scaffold(
          snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
          bottomBar = {
            if (showMainNav && !useRail) {
              NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                tabs.forEach { tab ->
                  val selected = currentRoute == tab.route
                  NavigationBarItem(
                    selected = selected,
                    onClick = { navigateTab(tab.route) },
                    modifier = Modifier.testTag(tab.tag),
                    colors =
                      NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.White,
                        selectedTextColor = BlueSky,
                        indicatorColor = BluePrimary,
                      ),
                    icon = {
                      if (tab.route == Routes.CHATS && totalUnread > 0) {
                        BadgedBox(
                          badge = {
                            Badge(containerColor = BluePrimary, contentColor = Color.White) {
                              Text(if (totalUnread > 99) "99+" else totalUnread.toString())
                            }
                          }
                        ) {
                          Icon(tab.icon, contentDescription = tab.label)
                        }
                      } else {
                        Icon(tab.icon, contentDescription = tab.label)
                      }
                    },
                    label = { Text(tab.label, maxLines = 1) },
                  )
                }
              }
            }
          },
        ) { innerPadding ->
          Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (useRail) {
              NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                tabs.forEach { tab ->
                  NavigationRailItem(
                    selected = currentRoute == tab.route,
                    onClick = { navigateTab(tab.route) },
                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                    label = { Text(tab.label) },
                  )
                }
              }
            }

            NavHost(
              navController = navController,
              startDestination = Routes.SPLASH,
              modifier = Modifier.weight(1f).fillMaxSize(),
            ) {
              composable(Routes.SPLASH) { SplashScreen() }

              composable(Routes.LOGIN) {
                LoginScreen(
                  apiUrl = state.apiUrl,
                  isLoading = state.isAuthLoading,
                  errorMessage = state.errorMessage,
                  onLogin = { u, p -> vm.login(u, p) },
                  onNavigateToRegister = { navController.navigate(Routes.REGISTER) },
                  onOpenServerConfig = { showServerDialog = true },
                )
              }

              composable(Routes.REGISTER) {
                RegisterScreen(
                  apiUrl = state.apiUrl,
                  isLoading = state.isAuthLoading,
                  errorMessage = state.errorMessage,
                  onRegister = { u, p, cp, phone, name -> vm.register(u, p, cp, phone, name) },
                  onNavigateToLogin = { navController.popBackStack() },
                  onOpenServerConfig = { showServerDialog = true },
                )
              }

              composable(Routes.CHATS) {
                ChatsHomeScreen(
                  currentUserId = state.currentUser?.summary?.id.orEmpty(),
                  apiUrl = state.apiUrl,
                  socketConnected = if (state.isStreamActive) streamConnected else socketConnected,
                  isStreamActive = state.isStreamActive,
                  chats = state.chats,
                  typingByChat = state.typingByChat,
                  globalMessageResults = state.globalMessageResults,
                  onSearchMessages = { q -> vm.searchGlobalMessages(q) },
                  onOpenChat = { chatId -> navController.navigate(Routes.chatDetail(chatId)) },
                  onOpenContacts = { navigateTab(Routes.CONTACTS) },
                  onOpenGroups = { navController.navigate(Routes.GROUPS) },
                  onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                )
              }

              composable(Routes.CONTACTS) {
                ContactsScreen(
                  apiUrl = state.apiUrl,
                  contacts = state.contacts,
                  deviceContacts = state.deviceContacts,
                  isLoadingDeviceContacts = state.isLoadingDeviceContacts,
                  hasContactsPermission = state.hasContactsPermission,
                  searchResults = state.userSearchResults,
                  isSearching = state.isSearchingUsers,
                  onSearchUsers = { q -> vm.searchUsers(q) },
                  onAddContactByUser = { user -> vm.addContactByUser(user) },
                  onAddContactByIdentifier = { id -> vm.addContactByIdentifier(id) },
                  onRemoveContact = { id -> vm.removeContact(id) },
                  onStartPrivateChat = { user ->
                    vm.openPrivateChatWithUser(user.id) { chatId ->
                      navController.navigate(Routes.chatDetail(chatId))
                    }
                  },
                  onStartChatWithPhone = { name, phone ->
                    vm.openChatWithPhoneNumber(name, phone) { chatId ->
                      navController.navigate(Routes.chatDetail(chatId))
                    }
                  },
                  onMessageOnWhatsApp = { phone, msg -> vm.openWhatsAppChat(phone, msg) },
                  onRequestContactsSync = {
                    val granted =
                      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                        PackageManager.PERMISSION_GRANTED
                    if (granted) {
                      vm.refreshDeviceContacts()
                    } else {
                      contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    }
                  },
                  onPickPhoneContact = {
                    val intent =
                      Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
                    pickPhoneContactLauncher.launch(intent)
                  },
                  onStartVoiceCall = { user ->
                    withCallPermissions(isVideo = false) { vm.startOutgoingCall(user, "voice") }
                  },
                  onStartVideoCall = { user ->
                    withCallPermissions(isVideo = true) { vm.startOutgoingCall(user, "video") }
                  },
                  onOpenUserProfile = { user ->
                    inspectedFallbackUser = user
                    vm.loadOtherUserProfile(user.id)
                    navController.navigate(Routes.userProfile(user.id))
                  },
                )
              }

              composable(Routes.STATUS) {
                StatusScreen(
                  currentUser = state.currentUser?.summary,
                  apiUrl = state.apiUrl,
                  statuses = state.statuses,
                  isUploading = state.isUploading,
                  onPostTextStatus = { text, hex -> vm.postTextStatus(text, hex) },
                  onPostImageStatus = { uri, caption -> vm.postImageStatus(uri, caption) },
                  onMarkViewed = { statusId -> vm.markStatusViewed(statusId) },
                  onDeleteStatus = { statusId -> vm.deleteStatus(statusId) },
                )
              }

              composable(Routes.CALLS) {
                CallsScreen(
                  currentUserId = state.currentUser?.summary?.id.orEmpty(),
                  apiUrl = state.apiUrl,
                  callLogs = state.callLogs,
                  contacts = state.contacts,
                  onStartVoiceCall = { user ->
                    withCallPermissions(isVideo = false) { vm.startOutgoingCall(user, "voice") }
                  },
                  onStartVideoCall = { user ->
                    withCallPermissions(isVideo = true) { vm.startOutgoingCall(user, "video") }
                  },
                  onOpenUserProfile = { user ->
                    inspectedFallbackUser = user
                    vm.loadOtherUserProfile(user.id)
                    navController.navigate(Routes.userProfile(user.id))
                  },
                )
              }

              composable(Routes.PROFILE) {
                MyProfileScreen(
                  user = state.currentUser,
                  apiUrl = state.apiUrl,
                  isUploading = state.isUploading,
                  onSaveProfile = { name, bio, phone, uri ->
                    vm.updateMyProfile(name, bio, phone, uri)
                  },
                  onOpenGroups = { navController.navigate(Routes.GROUPS) },
                  onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                  onLogout = { vm.logout() },
                )
              }

              composable(Routes.GROUPS) {
                GroupsScreen(
                  currentUserId = state.currentUser?.summary?.id.orEmpty(),
                  apiUrl = state.apiUrl,
                  chats = state.chats,
                  contacts = state.contacts,
                  onBack = { navController.popBackStack() },
                  onOpenGroupChat = { chatId -> navController.navigate(Routes.chatDetail(chatId)) },
                  onCreateGroup = { name, desc, memberIds, avatarUri ->
                    vm.createGroup(name, desc, memberIds, avatarUri) { chatId ->
                      navController.navigate(Routes.chatDetail(chatId))
                    }
                  },
                )
              }

              composable(Routes.SETTINGS) {
                SettingsScreen(
                  settings = state.currentUser?.settings ?: UserSettings(darkMode = darkMode),
                  apiUrl = state.apiUrl,
                  blockedUsers = state.blockedUsers,
                  onBack = { navController.popBackStack() },
                  onUpdateSettings = { updated -> vm.updateUserSettings(updated) },
                  onChangePassword = { current, next, onDone ->
                    vm.changePassword(current, next, onDone)
                  },
                  onLoadBlockedUsers = { vm.refreshBlockedUsers() },
                  onUnblockUser = { uid -> vm.toggleBlockUser(uid, block = false) },
                  onOpenServerConfig = { showServerDialog = true },
                  onLogout = { vm.logout() },
                )
              }

              composable(
                route = Routes.CHAT_DETAIL,
                arguments = listOf(navArgument("chatId") { type = NavType.StringType }),
              ) { backStackEntry ->
                val chatId = backStackEntry.arguments?.getString("chatId").orEmpty()
                val chat = state.chats.firstOrNull { it.id == chatId }
                if (chat != null) {
                  ChatConversationScreen(
                    chat = chat,
                    currentUserId = state.currentUser?.summary?.id.orEmpty(),
                    apiUrl = state.apiUrl,
                    messages = state.messagesByChat[chatId].orEmpty(),
                    typingUsers = state.typingByChat[chatId].orEmpty(),
                    contacts = state.contacts,
                    isUploading = state.isUploading,
                    isRecordingVoice = isRecordingVoice,
                    recordingSeconds = recordingSeconds,
                    playingMessageId = playingMsgId,
                    playbackProgressMs = playbackProgressMs,
                    playbackDurationMs = playbackDurationMs,
                    onEnterChat = { vm.enterChat(chatId) },
                    onLeaveChat = { vm.leaveChatScreen(chatId) },
                    onBack = { navController.popBackStack() },
                    onComposerChanged = { text -> vm.onComposerTextChanged(chatId, text) },
                    onSendText = { text, replyToId -> vm.sendTextMessage(chatId, text, replyToId) },
                    onPickImage = {
                      pendingMediaChatId = chatId
                      chatImagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                      )
                    },
                    onPickVideo = {
                      pendingMediaChatId = chatId
                      chatVideoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                      )
                    },
                    onPickDocument = {
                      pendingMediaChatId = chatId
                      chatDocumentPicker.launch(arrayOf("*/*"))
                    },
                    onOpenCamera = {
                      withPermission(Manifest.permission.CAMERA) {
                        pendingMediaChatId = chatId
                        val camUri = vm.mediaHelper.createCameraImageUri()
                        pendingCameraUri = camUri
                        chatCameraLauncher.launch(camUri)
                      }
                    },
                    onStartVoiceRecord = {
                      withPermission(Manifest.permission.RECORD_AUDIO) {
                        vm.mediaHelper.startVoiceRecording()
                      }
                    },
                    onStopAndSendVoice = { replyToId ->
                      vm.stopAndSendVoiceMessage(chatId, replyToId)
                    },
                    onCancelVoiceRecord = { vm.mediaHelper.cancelVoiceRecording() },
                    onTogglePlayVoice = { msgId, url -> vm.mediaHelper.togglePlayVoice(msgId, url) },
                    onOpenDocument = { url, mime -> vm.mediaHelper.openExternalUrl(url, mime) },
                    onEditMessage = { msgId, text -> vm.editMessage(chatId, msgId, text) },
                    onDeleteMessage = { msgId, forEveryone ->
                      vm.deleteMessage(msgId, chatId, forEveryone)
                    },
                    onReactMessage = { msgId, emoji -> vm.reactToMessage(chatId, msgId, emoji) },
                    onStartVoiceCall = { peer ->
                      withCallPermissions(isVideo = false) { vm.startOutgoingCall(peer, "voice") }
                    },
                    onStartVideoCall = { peer ->
                      withCallPermissions(isVideo = true) { vm.startOutgoingCall(peer, "video") }
                    },
                    onOpenUserProfile = { peer ->
                      inspectedFallbackUser = peer
                      vm.loadOtherUserProfile(peer.id)
                      navController.navigate(Routes.userProfile(peer.id))
                    },
                    onOpenWhatsApp = { phone, msg -> vm.openWhatsAppChat(phone, msg) },
                    onUpdateGroupDetails = { name, desc ->
                      vm.updateGroupDetails(chatId, name, desc, null)
                    },
                    onAddGroupMembers = { ids -> vm.addGroupMembers(chatId, ids) },
                    onRemoveGroupMember = { memberId -> vm.removeGroupMember(chatId, memberId) },
                    onToggleGroupAdmin = { uid, makeAdmin ->
                      vm.toggleGroupAdmin(chatId, uid, makeAdmin)
                    },
                    formatFileSize = { bytes -> vm.mediaHelper.formatFileSize(bytes) },
                  )
                }
              }

              composable(
                route = Routes.USER_PROFILE,
                arguments = listOf(navArgument("userId") { type = NavType.StringType }),
              ) { backStackEntry ->
                val targetUserId = backStackEntry.arguments?.getString("userId").orEmpty()
                val isSavedContact =
                  remember(state.contacts, targetUserId) {
                    state.contacts.any { it.user.id == targetUserId }
                  }
                OtherUserProfileScreen(
                  profileResponse = state.inspectedProfile,
                  fallbackUser = inspectedFallbackUser,
                  apiUrl = state.apiUrl,
                  isSavedContact = isSavedContact,
                  isLoading = state.isLoadingProfile,
                  onBack = { navController.popBackStack() },
                  onMessage = { user ->
                    vm.openPrivateChatWithUser(user.id) { chatId ->
                      navController.navigate(Routes.chatDetail(chatId))
                    }
                  },
                  onMessageOnWhatsApp = { user -> vm.openWhatsAppChat(user.phoneNumber) },
                  onVoiceCall = { user ->
                    withCallPermissions(isVideo = false) { vm.startOutgoingCall(user, "voice") }
                  },
                  onVideoCall = { user ->
                    withCallPermissions(isVideo = true) { vm.startOutgoingCall(user, "video") }
                  },
                  onToggleContact = { user, add ->
                    if (add) vm.addContactByUser(user) else vm.removeContact(user.id)
                  },
                  onToggleBlock = { user, block -> vm.toggleBlockUser(user.id, block) },
                )
              }
            }
          }
        }
      }

      if (state.activeCall.phase != CallPhase.IDLE) {
        WebRtcCallOverlay(
          callState = state.activeCall,
          apiUrl = state.apiUrl,
          webRtcManager = vm.webRtcManager,
          onAccept = {
            val isVideo = state.activeCall.callType == "video"
            withCallPermissions(isVideo = isVideo) { vm.acceptIncomingCall() }
          },
          onReject = { vm.rejectIncomingCall() },
          onEnd = { vm.endCurrentCall(sendSignal = true) },
          onToggleMute = { vm.toggleMute() },
          onToggleSpeaker = { vm.toggleSpeaker() },
          onToggleVideo = { vm.toggleVideoTrack() },
          onSwitchCamera = { vm.switchCamera() },
        )
      }

      if (showServerDialog) {
        ServerConfigDialog(
          currentUrl = state.apiUrl,
          statusMessage = state.serverStatusMessage,
          isTesting = state.isTestingServer,
          onTest = { url -> vm.testServerConnection(url) },
          onSave = { url -> vm.saveApiUrl(url) },
          onDismiss = { showServerDialog = false },
        )
      }
    }
  }
}
