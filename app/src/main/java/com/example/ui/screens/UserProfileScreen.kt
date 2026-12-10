package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.FullUser
import com.example.data.model.UserSummary
import com.example.data.remote.JsonParsers
import com.example.data.remote.UserProfileResponse
import com.example.ui.components.UserAvatar
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.BlueSky
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.OnlineGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyProfileScreen(
  user: FullUser?,
  apiUrl: String,
  isUploading: Boolean,
  onSaveProfile: (profileName: String, bio: String, phoneNumber: String, avatarUri: Uri?) -> Unit,
  onOpenGroups: () -> Unit,
  onOpenSettings: () -> Unit,
  onLogout: () -> Unit,
) {
  val summary = user?.summary
  var profileName by remember(summary?.profileName) { mutableStateOf(summary?.profileName.orEmpty()) }
  var bio by remember(summary?.bio) { mutableStateOf(summary?.bio.orEmpty()) }
  var phoneNumber by remember(summary?.phoneNumber) { mutableStateOf(summary?.phoneNumber.orEmpty()) }
  var pickedAvatarUri by remember { mutableStateOf<Uri?>(null) }

  val avatarPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        pickedAvatarUri = uri
        onSaveProfile(profileName, bio, phoneNumber, uri)
      }
    }

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        title = { Text("Profile", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
        actions = {
          IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("profile_settings_button")) {
            Icon(Icons.Filled.Settings, contentDescription = "Settings")
          }
        },
      )
    }
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.widthIn(max = 560.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Box(
          modifier =
            Modifier.size(108.dp)
              .clickable {
                avatarPicker.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              }
              .testTag("edit_avatar_button")
        ) {
          UserAvatar(
            name = summary?.profileName ?: "User",
            avatarUrl = pickedAvatarUri?.toString() ?: summary?.avatarUrl.orEmpty(),
            apiUrl = if (pickedAvatarUri != null) "" else apiUrl,
            size = 104.dp,
            showOnlineDot = false,
          )
          Surface(
            color = BluePrimary,
            shape = CircleShape,
            modifier = Modifier.size(34.dp).align(Alignment.BottomEnd),
          ) {
            Box(contentAlignment = Alignment.Center) {
              if (isUploading) {
                CircularProgressIndicator(
                  color = Color.White,
                  modifier = Modifier.size(18.dp),
                  strokeWidth = 2.dp,
                )
              } else {
                Icon(
                  Icons.Filled.CameraAlt,
                  contentDescription = "Change profile photo",
                  tint = Color.White,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = summary?.profileName.orEmpty(),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "@${summary?.username.orEmpty()}",
            style = MaterialTheme.typography.bodyMedium,
            color = BlueSky,
          )
        }

        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = RoundedCornerShape(20.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              "Edit Profile",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            OutlinedTextField(
              value = profileName,
              onValueChange = { profileName = it },
              label = { Text("Profile Name") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("profile_name_input"),
            )
            OutlinedTextField(
              value = bio,
              onValueChange = { bio = it },
              label = { Text("About / Bio") },
              maxLines = 3,
              modifier = Modifier.fillMaxWidth().testTag("profile_bio_input"),
            )
            OutlinedTextField(
              value = phoneNumber,
              onValueChange = { phoneNumber = it },
              label = { Text("WhatsApp Phone Number") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("profile_phone_input"),
            )
            Button(
              onClick = { onSaveProfile(profileName, bio, phoneNumber, null) },
              enabled = profileName.isNotBlank() && !isUploading,
              colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_profile_button"),
            ) {
              Icon(Icons.Filled.Save, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Save Profile")
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedButton(
            onClick = onOpenGroups,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("profile_open_groups"),
          ) {
            Icon(Icons.Filled.Groups, contentDescription = null, tint = BlueSky)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Groups")
          }
          OutlinedButton(
            onClick = onOpenSettings,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("profile_open_settings"),
          ) {
            Icon(Icons.Filled.Settings, contentDescription = null, tint = BlueSky)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Settings")
          }
        }

        OutlinedButton(
          onClick = onLogout,
          colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorCoral),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("profile_logout_button"),
        ) {
          Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Log Out")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OtherUserProfileScreen(
  profileResponse: UserProfileResponse?,
  fallbackUser: UserSummary?,
  apiUrl: String,
  isSavedContact: Boolean,
  isLoading: Boolean,
  onBack: () -> Unit,
  onMessage: (UserSummary) -> Unit,
  onMessageOnWhatsApp: (UserSummary) -> Unit = {},
  onVoiceCall: (UserSummary) -> Unit,
  onVideoCall: (UserSummary) -> Unit,
  onToggleContact: (UserSummary, Boolean) -> Unit,
  onToggleBlock: (UserSummary, Boolean) -> Unit,
) {
  val user = profileResponse?.user ?: fallbackUser
  val isBlocked = profileResponse?.isBlockedByMe == true

  Scaffold(
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("other_profile_back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        title = { Text(user?.profileName ?: "User Profile", fontWeight = FontWeight.Bold) },
      )
    }
  ) { innerPadding ->
    if (isLoading && user == null) {
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator(color = BlueSky)
      }
    } else if (user != null) {
      Column(
        modifier =
          Modifier.fillMaxSize()
            .padding(innerPadding)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        UserAvatar(
          name = user.profileName,
          avatarUrl = user.avatarUrl,
          apiUrl = apiUrl,
          size = 104.dp,
          isOnline = user.isOnline,
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = user.profileName,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "@${user.username} • ${user.phoneNumber}",
            style = MaterialTheme.typography.bodyMedium,
            color = BlueSky,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = JsonParsers.formatLastSeen(user.isOnline, user.lastSeen),
            style = MaterialTheme.typography.labelMedium,
            color = if (user.isOnline) OnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = { onMessage(user) },
            colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
            modifier = Modifier.weight(1f).height(48.dp).testTag("other_profile_message"),
          ) {
            Icon(Icons.Filled.Chat, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Message")
          }
          OutlinedButton(
            onClick = { onVoiceCall(user) },
            modifier = Modifier.height(48.dp).testTag("other_profile_voice_call"),
          ) {
            Icon(Icons.Filled.Call, contentDescription = "Voice call", tint = OnlineGreen)
          }
          OutlinedButton(
            onClick = { onVideoCall(user) },
            modifier = Modifier.height(48.dp).testTag("other_profile_video_call"),
          ) {
            Icon(Icons.Filled.Videocam, contentDescription = "Video call", tint = BlueSky)
          }
        }

        if (user.phoneNumber.isNotBlank()) {
          Button(
            onClick = { onMessageOnWhatsApp(user) },
            colors = ButtonDefaults.buttonColors(containerColor = OnlineGreen),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("other_profile_whatsapp"),
          ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Message on WhatsApp (${user.phoneNumber})", color = Color.White)
          }
        }

        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text("About", style = MaterialTheme.typography.labelLarge, color = BlueSky)
            Text(
              text = user.bio.ifBlank { "Available on CHAT LANKA" },
              style = MaterialTheme.typography.bodyLarge,
            )
            Text(
              text = "WhatsApp Number: ${user.phoneNumber}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        OutlinedButton(
          onClick = { onToggleContact(user, !isSavedContact) },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Icon(
            if (isSavedContact) Icons.Filled.PersonRemove else Icons.Filled.PersonAdd,
            contentDescription = null,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(if (isSavedContact) "Remove from Contacts" else "Add to Contacts")
        }

        OutlinedButton(
          onClick = { onToggleBlock(user, !isBlocked) },
          colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorCoral),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("other_profile_block_button"),
        ) {
          Icon(Icons.Filled.Block, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text(if (isBlocked) "Unblock User" else "Block User")
        }
      }
    }
  }
}
