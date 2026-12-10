package com.example.ui.components

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.data.model.ActiveCallState
import com.example.data.model.CallPhase
import com.example.data.model.MessageItem
import com.example.data.remote.JsonParsers
import com.example.media.WebRtcCallManager
import com.example.ui.theme.BluePrimary
import com.example.ui.theme.BlueSky
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.LocalChatLankaColors
import com.example.ui.theme.NavyBg
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.OnlineGreen
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

@Composable
fun UserAvatar(
  name: String,
  avatarUrl: String,
  apiUrl: String,
  modifier: Modifier = Modifier,
  size: Dp = 48.dp,
  isOnline: Boolean = false,
  showOnlineDot: Boolean = true,
  isGroup: Boolean = false,
) {
  val resolvedUrl = remember(apiUrl, avatarUrl) { JsonParsers.resolveMediaUrl(apiUrl, avatarUrl) }
  val initials =
    remember(name) {
      name
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.take(1).uppercase() }
        .ifBlank { "CL" }
    }

  Box(modifier = modifier.size(size)) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .clip(CircleShape)
          .background(
            Brush.linearGradient(
              listOf(BluePrimary.copy(alpha = 0.85f), Color(0xFF0F3B82))
            )
          ),
      contentAlignment = Alignment.Center,
    ) {
      if (resolvedUrl.isNotBlank()) {
        AsyncImage(
          model = resolvedUrl,
          contentDescription = "$name avatar",
          modifier = Modifier.fillMaxSize().clip(CircleShape),
          contentScale = ContentScale.Crop,
        )
      } else if (isGroup) {
        Icon(
          imageVector = Icons.Filled.Groups,
          contentDescription = "$name group icon",
          tint = Color.White,
          modifier = Modifier.size(size * 0.52f),
        )
      } else {
        Text(
          text = initials,
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = (size.value * 0.36f).sp,
        )
      }
    }

    if (showOnlineDot && isOnline && !isGroup) {
      Box(
        modifier =
          Modifier.size((size.value * 0.28f).dp.coerceAtLeast(11.dp))
            .align(Alignment.BottomEnd)
            .clip(CircleShape)
            .background(OnlineGreen)
            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
      )
    }
  }
}

@Composable
fun MessageStatusTicks(
  message: MessageItem,
  currentUserId: String,
  otherParticipantIds: List<String>,
  tintOverride: Color? = null,
) {
  if (message.senderId != currentUserId || message.deletedForEveryone) return
  val colors = LocalChatLankaColors.current
  val isRead = otherParticipantIds.isNotEmpty() && otherParticipantIds.any { message.readBy.contains(it) }
  val isDelivered =
    isRead || (otherParticipantIds.isNotEmpty() && otherParticipantIds.any { message.deliveredTo.contains(it) })

  val icon = if (isDelivered) Icons.Filled.DoneAll else Icons.Filled.Check
  val tint =
    when {
      isRead -> colors.readTick
      tintOverride != null -> tintOverride
      else -> Color.White.copy(alpha = 0.72f)
    }

  Icon(
    imageVector = icon,
    contentDescription =
      when {
        isRead -> "Read"
        isDelivered -> "Delivered"
        else -> "Sent"
      },
    tint = tint,
    modifier = Modifier.size(15.dp),
  )
}

@Composable
fun ServerConfigDialog(
  currentUrl: String,
  statusMessage: String?,
  isTesting: Boolean,
  onTest: (String) -> Unit,
  onSave: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var urlInput by remember(currentUrl) { mutableStateOf(currentUrl) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Connection Mode & Server", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text =
            "Leave empty for On-Device Mode (works offline with no server), or enter your backend URL for real-time cross-device chats & calls (e.g. http://10.0.2.2:3000 or https://...).",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = urlInput,
          onValueChange = { urlInput = it },
          label = { Text("CHAT_LANKA_API_URL (Optional)") },
          placeholder = { Text("Empty = On-Device Mode") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("server_url_input"),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AssistChip(
            onClick = { urlInput = "" },
            label = { Text("On-Device") },
            modifier = Modifier.testTag("preset_on_device_url"),
          )
          AssistChip(
            onClick = { urlInput = "http://10.0.2.2:3000" },
            label = { Text("Emulator") },
            modifier = Modifier.testTag("preset_emulator_url"),
          )
          AssistChip(
            onClick = { urlInput = "http://localhost:3000" },
            label = { Text("USB ADB") },
            modifier = Modifier.testTag("preset_usb_url"),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = { onTest(urlInput) },
            enabled = !isTesting,
            modifier = Modifier.testTag("test_server_button"),
          ) {
            if (isTesting) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              Spacer(modifier = Modifier.width(6.dp))
            }
            Text("Test Connection")
          }
        }
        if (!statusMessage.isNullOrBlank()) {
          Text(
            text = statusMessage,
            style = MaterialTheme.typography.bodySmall,
            color =
              if (statusMessage.startsWith("OK")) OnlineGreen else MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(urlInput)
          onDismiss()
        },
        modifier = Modifier.testTag("save_server_button"),
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
fun FullScreenImageDialog(imageUrl: String, caption: String = "", onDismiss: () -> Unit) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
      AsyncImage(
        model = imageUrl,
        contentDescription = caption.ifBlank { "Full screen photo" },
        modifier = Modifier.fillMaxSize().clickable { onDismiss() },
        contentScale = ContentScale.Fit,
      )
      IconButton(
        onClick = onDismiss,
        modifier =
          Modifier.align(Alignment.TopEnd)
            .padding(16.dp)
            .size(48.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.6f)),
      ) {
        Icon(Icons.Filled.Close, contentDescription = "Close image", tint = Color.White)
      }
      if (caption.isNotBlank()) {
        Surface(
          color = Color.Black.copy(alpha = 0.68f),
          modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        ) {
          Text(
            text = caption,
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp),
          )
        }
      }
    }
  }
}

@Composable
fun VideoPlayerDialog(videoUrl: String, title: String, onDismiss: () -> Unit) {
  val context = LocalContext.current
  val exoPlayer = remember(videoUrl) {
    ExoPlayer.Builder(context).build().apply {
      setMediaItem(MediaItem.fromUri(videoUrl))
      prepare()
      playWhenReady = true
    }
  }

  DisposableEffect(exoPlayer) {
    onDispose { exoPlayer.release() }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
      AndroidView(
        factory = { ctx ->
          PlayerView(ctx).apply {
            player = exoPlayer
            layoutParams =
              ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              )
          }
        },
        modifier = Modifier.fillMaxSize(),
      )

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .align(Alignment.TopStart)
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Filled.Close, contentDescription = "Close video", tint = Color.White)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = title.ifBlank { "Video" },
          color = Color.White,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun WebRtcCallOverlay(
  callState: ActiveCallState,
  apiUrl: String,
  webRtcManager: WebRtcCallManager,
  onAccept: () -> Unit,
  onReject: () -> Unit,
  onEnd: () -> Unit,
  onToggleMute: () -> Unit,
  onToggleSpeaker: () -> Unit,
  onToggleVideo: () -> Unit,
  onSwitchCamera: () -> Unit,
) {
  if (callState.phase == CallPhase.IDLE) return
  val peer = callState.peerUser
  val isVideoCall = callState.callType == "video"

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = NavyBg,
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      if (isVideoCall && (callState.phase == CallPhase.CONNECTED || callState.phase == CallPhase.CONNECTING)) {
        AndroidView(
          factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
              setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
              webRtcManager.attachRemoteRenderer(this)
            }
          },
          onRelease = { renderer -> webRtcManager.detachRemoteRenderer(renderer) },
          modifier = Modifier.fillMaxSize(),
        )

        if (callState.isVideoEnabled) {
          Box(
            modifier =
              Modifier.align(Alignment.TopEnd)
                .padding(top = 56.dp, end = 16.dp)
                .size(width = 112.dp, height = 164.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, BlueSky.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
          ) {
            AndroidView(
              factory = { ctx ->
                SurfaceViewRenderer(ctx).apply {
                  setZOrderMediaOverlay(true)
                  setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                  webRtcManager.attachLocalRenderer(this)
                }
              },
              onRelease = { renderer -> webRtcManager.detachLocalRenderer(renderer) },
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
      } else {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.verticalGradient(
                  listOf(Color(0xFF0A1B38), NavyBg, Color(0xFF040A14))
                )
              )
        )
      }

      Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Spacer(modifier = Modifier.height(16.dp))
          Text(
            text = if (isVideoCall) "CHAT LANKA VIDEO CALL" else "CHAT LANKA VOICE CALL",
            style = MaterialTheme.typography.labelMedium,
            color = BlueSky,
          )
          Spacer(modifier = Modifier.height(20.dp))
          if (!isVideoCall || callState.phase != CallPhase.CONNECTED) {
            UserAvatar(
              name = peer?.profileName ?: "Caller",
              avatarUrl = peer?.avatarUrl.orEmpty(),
              apiUrl = apiUrl,
              size = 112.dp,
              showOnlineDot = false,
            )
            Spacer(modifier = Modifier.height(18.dp))
          }
          Text(
            text = peer?.profileName ?: "CHAT LANKA User",
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text =
              if (callState.phase == CallPhase.CONNECTED) {
                JsonParsers.formatDuration(callState.durationSec)
              } else {
                callState.statusLabel
              },
            style = MaterialTheme.typography.titleMedium,
            color = Color.White.copy(alpha = 0.8f),
          )
        }

        if (callState.phase == CallPhase.INCOMING_RINGING) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              FilledIconButton(
                onClick = onReject,
                modifier = Modifier.size(68.dp).testTag("reject_call_button"),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = ErrorCoral),
              ) {
                Icon(
                  Icons.Filled.CallEnd,
                  contentDescription = "Decline call",
                  tint = Color.White,
                  modifier = Modifier.size(30.dp),
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              Text("Decline", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              FilledIconButton(
                onClick = onAccept,
                modifier = Modifier.size(68.dp).testTag("accept_call_button"),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = OnlineGreen),
              ) {
                Icon(
                  if (isVideoCall) Icons.Filled.Videocam else Icons.Filled.Check,
                  contentDescription = "Accept call",
                  tint = Color.White,
                  modifier = Modifier.size(30.dp),
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              Text("Accept", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
          }
        } else {
          Surface(
            color = NavyElevated.copy(alpha = 0.88f),
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 12.dp),
              horizontalArrangement = Arrangement.SpaceEvenly,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = onToggleMute,
                modifier =
                  Modifier.size(52.dp)
                    .clip(CircleShape)
                    .background(if (callState.isMuted) Color.White else Color.White.copy(alpha = 0.12f))
                    .testTag("call_mute_button"),
              ) {
                Icon(
                  imageVector = if (callState.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                  contentDescription = if (callState.isMuted) "Unmute" else "Mute",
                  tint = if (callState.isMuted) NavyBg else Color.White,
                )
              }

              IconButton(
                onClick = onToggleSpeaker,
                modifier =
                  Modifier.size(52.dp)
                    .clip(CircleShape)
                    .background(if (callState.isSpeakerOn) Color.White else Color.White.copy(alpha = 0.12f))
                    .testTag("call_speaker_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.VolumeUp,
                  contentDescription = "Speaker",
                  tint = if (callState.isSpeakerOn) NavyBg else Color.White,
                )
              }

              if (isVideoCall) {
                IconButton(
                  onClick = onToggleVideo,
                  modifier =
                    Modifier.size(52.dp)
                      .clip(CircleShape)
                      .background(if (!callState.isVideoEnabled) Color.White else Color.White.copy(alpha = 0.12f))
                      .testTag("call_video_toggle_button"),
                ) {
                  Icon(
                    imageVector =
                      if (callState.isVideoEnabled) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                    contentDescription = "Toggle camera",
                    tint = if (!callState.isVideoEnabled) NavyBg else Color.White,
                  )
                }

                IconButton(
                  onClick = onSwitchCamera,
                  modifier =
                    Modifier.size(52.dp)
                      .clip(CircleShape)
                      .background(Color.White.copy(alpha = 0.12f))
                      .testTag("call_switch_camera_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Cameraswitch,
                    contentDescription = "Switch camera",
                    tint = Color.White,
                  )
                }
              }

              FilledIconButton(
                onClick = onEnd,
                modifier = Modifier.size(56.dp).testTag("end_call_button"),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = ErrorCoral),
              ) {
                Icon(Icons.Filled.CallEnd, contentDescription = "End call", tint = Color.White)
              }
            }
          }
        }
      }
    }
  }
}
