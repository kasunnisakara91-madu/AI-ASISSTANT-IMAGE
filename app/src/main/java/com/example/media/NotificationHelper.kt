package com.example.media

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class NotificationHelper(private val context: Context) {

  companion object {
    private const val CHANNEL_MESSAGES = "chat_lanka_messages"
    private const val CHANNEL_CALLS = "chat_lanka_calls"
  }

  init {
    ensureChannels()
  }

  private fun ensureChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val msgChannel =
        NotificationChannel(
          CHANNEL_MESSAGES,
          "CHAT LANKA Messages",
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = "Incoming private and group messages"
        }
      val callChannel =
        NotificationChannel(
          CHANNEL_CALLS,
          "CHAT LANKA Calls",
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = "Incoming voice and video calls"
        }
      manager.createNotificationChannel(msgChannel)
      manager.createNotificationChannel(callChannel)
    }
  }

  private fun canPostNotifications(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun notifyNewMessage(
    senderName: String,
    previewText: String,
    soundEnabled: Boolean,
    notifId: Int = senderName.hashCode(),
  ) {
    if (!canPostNotifications()) return
    val openIntent =
      PendingIntent.getActivity(
        context,
        notifId,
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val builder =
      NotificationCompat.Builder(context, CHANNEL_MESSAGES)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(senderName.ifBlank { "CHAT LANKA" })
        .setContentText(previewText)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(openIntent)

    if (!soundEnabled) {
      builder.setSilent(true)
    }

    try {
      NotificationManagerCompat.from(context).notify(notifId, builder.build())
    } catch (_: SecurityException) {
    }
  }

  fun notifyIncomingCall(callerName: String, callType: String, soundEnabled: Boolean) {
    if (!canPostNotifications()) return
    val openIntent =
      PendingIntent.getActivity(
        context,
        9901,
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val label = if (callType == "video") "Incoming video call" else "Incoming voice call"
    val builder =
      NotificationCompat.Builder(context, CHANNEL_CALLS)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(callerName.ifBlank { "CHAT LANKA Call" })
        .setContentText(label)
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setCategory(NotificationCompat.CATEGORY_CALL)
        .setAutoCancel(true)
        .setContentIntent(openIntent)

    if (!soundEnabled) {
      builder.setSilent(true)
    }

    try {
      NotificationManagerCompat.from(context).notify(9901, builder.build())
    } catch (_: SecurityException) {
    }
  }
}
