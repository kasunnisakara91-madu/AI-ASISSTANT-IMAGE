package com.example.data.remote

import com.example.data.model.MessageItem
import com.example.data.model.TypingIndicator
import com.example.data.model.UserSummary
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

sealed interface SocketEvent {
  data class PresenceUpdate(val userId: String, val isOnline: Boolean, val lastSeen: String?) :
    SocketEvent

  data class TypingUpdate(val indicator: TypingIndicator) : SocketEvent

  data class NewMessage(val message: MessageItem) : SocketEvent

  data class MessageUpdated(val message: MessageItem) : SocketEvent

  data class MessageDeleted(
    val messageId: String,
    val chatId: String,
    val scope: String,
    val message: MessageItem?,
  ) : SocketEvent

  data class MessagesRead(val chatId: String, val readerId: String) : SocketEvent

  data class MessagesDelivered(val chatId: String, val userId: String) : SocketEvent

  data class ChatUpdated(val chatId: String) : SocketEvent

  data class CallIncoming(val callId: String, val callType: String, val fromUser: UserSummary) :
    SocketEvent

  data class CallCreated(val callId: String, val toUserId: String) : SocketEvent

  data class CallAccepted(val fromUserId: String, val callId: String) : SocketEvent

  data class CallRejected(val fromUserId: String, val callId: String, val reason: String) :
    SocketEvent

  data class CallOffer(val fromUserId: String, val sdp: String, val callId: String) : SocketEvent

  data class CallAnswer(val fromUserId: String, val sdp: String, val callId: String) : SocketEvent

  data class CallIceCandidate(
    val fromUserId: String,
    val candidate: String,
    val sdpMid: String,
    val sdpMLineIndex: Int,
  ) : SocketEvent

  data class CallEnded(val fromUserId: String, val callId: String) : SocketEvent
}

class SocketManager {

  private var socket: Socket? = null
  private var connectedUrl: String = ""
  private var connectedToken: String = ""

  private val _isConnected = MutableStateFlow(false)
  val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

  private val _events = MutableSharedFlow<SocketEvent>(extraBufferCapacity = 128)
  val events: SharedFlow<SocketEvent> = _events.asSharedFlow()

  @Synchronized
  fun connect(baseUrl: String, token: String) {
    val cleanUrl = baseUrl.trim().trimEnd('/')
    if (cleanUrl.isBlank() || cleanUrl.equals("NONE", ignoreCase = true) || token.isBlank()) {
      disconnect()
      return
    }
    if (socket != null && connectedUrl == cleanUrl && connectedToken == token && socket?.connected() == true) {
      return
    }
    disconnect()

    try {
      val options =
        IO.Options().apply {
          reconnection = true
          reconnectionAttempts = Int.MAX_VALUE
          reconnectionDelay = 1500
          forceNew = true
          auth = mapOf("token" to token)
        }
      val instance = IO.socket(cleanUrl, options)
      connectedUrl = cleanUrl
      connectedToken = token

      instance.on(Socket.EVENT_CONNECT) { _isConnected.value = true }
      instance.on(Socket.EVENT_DISCONNECT) { _isConnected.value = false }
      instance.on(Socket.EVENT_CONNECT_ERROR) { _isConnected.value = false }

      instance.on("presence:update") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        _events.tryEmit(
          SocketEvent.PresenceUpdate(
            userId = obj.optString("userId", ""),
            isOnline = obj.optBoolean("isOnline", false),
            lastSeen = if (obj.isNull("lastSeen")) null else obj.optString("lastSeen", null),
          )
        )
      }

      instance.on("typing:update") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        _events.tryEmit(
          SocketEvent.TypingUpdate(
            TypingIndicator(
              chatId = obj.optString("chatId", ""),
              userId = obj.optString("userId", ""),
              profileName = obj.optString("profileName", ""),
              isTyping = obj.optBoolean("isTyping", false),
            )
          )
        )
      }

      instance.on("message:new") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        _events.tryEmit(SocketEvent.NewMessage(JsonParsers.parseMessage(obj)))
      }

      instance.on("message:updated") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        _events.tryEmit(SocketEvent.MessageUpdated(JsonParsers.parseMessage(obj)))
      }

      instance.on("message:deleted") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        val msgObj = obj.optJSONObject("message")
        _events.tryEmit(
          SocketEvent.MessageDeleted(
            messageId = obj.optString("messageId", ""),
            chatId = obj.optString("chatId", ""),
            scope = obj.optString("scope", "me"),
            message = msgObj?.let { JsonParsers.parseMessage(it) },
          )
        )
      }

      instance.on("messages:read") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        _events.tryEmit(
          SocketEvent.MessagesRead(
            chatId = obj.optString("chatId", ""),
            readerId = obj.optString("readerId", ""),
          )
        )
      }

      instance.on("messages:delivered") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        _events.tryEmit(
          SocketEvent.MessagesDelivered(
            chatId = obj.optString("chatId", ""),
            userId = obj.optString("userId", ""),
          )
        )
      }

      instance.on("chat:updated") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        _events.tryEmit(SocketEvent.ChatUpdated(obj.optString("chatId", "")))
      }

      instance.on("call:incoming") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        val fromObj = obj.optJSONObject("fromUser") ?: return@on
        _events.tryEmit(
          SocketEvent.CallIncoming(
            callId = obj.optString("callId", ""),
            callType = obj.optString("callType", "voice"),
            fromUser = JsonParsers.parseUserSummary(fromObj),
          )
        )
      }

      instance.on("call:created") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        _events.tryEmit(
          SocketEvent.CallCreated(
            callId = obj.optString("callId", ""),
            toUserId = obj.optString("toUserId", ""),
          )
        )
      }

      instance.on("call:accepted") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        _events.tryEmit(
          SocketEvent.CallAccepted(
            fromUserId = obj.optString("fromUserId", ""),
            callId = obj.optString("callId", ""),
          )
        )
      }

      instance.on("call:rejected") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        _events.tryEmit(
          SocketEvent.CallRejected(
            fromUserId = obj.optString("fromUserId", ""),
            callId = obj.optString("callId", ""),
            reason = obj.optString("reason", "declined"),
          )
        )
      }

      instance.on("call:offer") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        _events.tryEmit(
          SocketEvent.CallOffer(
            fromUserId = obj.optString("fromUserId", ""),
            sdp = obj.optString("sdp", ""),
            callId = obj.optString("callId", ""),
          )
        )
      }

      instance.on("call:answer") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        _events.tryEmit(
          SocketEvent.CallAnswer(
            fromUserId = obj.optString("fromUserId", ""),
            sdp = obj.optString("sdp", ""),
            callId = obj.optString("callId", ""),
          )
        )
      }

      instance.on("call:ice-candidate") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        _events.tryEmit(
          SocketEvent.CallIceCandidate(
            fromUserId = obj.optString("fromUserId", ""),
            candidate = obj.optString("candidate", ""),
            sdpMid = obj.optString("sdpMid", ""),
            sdpMLineIndex = obj.optInt("sdpMLineIndex", 0),
          )
        )
      }

      instance.on("call:ended") { args ->
        val obj = args.firstOrNull() as? JSONObject ?: return@on
        _events.tryEmit(
          SocketEvent.CallEnded(
            fromUserId = obj.optString("fromUserId", ""),
            callId = obj.optString("callId", ""),
          )
        )
      }

      socket = instance
      instance.connect()
    } catch (_: Exception) {
      _isConnected.value = false
    }
  }

  @Synchronized
  fun disconnect() {
    socket?.off()
    socket?.disconnect()
    socket = null
    connectedUrl = ""
    connectedToken = ""
    _isConnected.value = false
  }

  fun emitTyping(chatId: String, isTyping: Boolean) {
    val event = if (isTyping) "typing:start" else "typing:stop"
    socket?.emit(event, JSONObject().apply { put("chatId", chatId) })
  }

  fun emitCallInitiate(toUserId: String, callType: String) {
    socket?.emit(
      "call:initiate",
      JSONObject().apply {
        put("toUserId", toUserId)
        put("callType", callType)
      },
    )
  }

  fun emitCallAccept(toUserId: String, callId: String) {
    socket?.emit(
      "call:accept",
      JSONObject().apply {
        put("toUserId", toUserId)
        put("callId", callId)
      },
    )
  }

  fun emitCallReject(toUserId: String, callId: String, reason: String = "declined") {
    socket?.emit(
      "call:reject",
      JSONObject().apply {
        put("toUserId", toUserId)
        put("callId", callId)
        put("reason", reason)
      },
    )
  }

  fun emitCallOffer(toUserId: String, sdp: String, callId: String) {
    socket?.emit(
      "call:offer",
      JSONObject().apply {
        put("toUserId", toUserId)
        put("sdp", sdp)
        put("callId", callId)
      },
    )
  }

  fun emitCallAnswer(toUserId: String, sdp: String, callId: String) {
    socket?.emit(
      "call:answer",
      JSONObject().apply {
        put("toUserId", toUserId)
        put("sdp", sdp)
        put("callId", callId)
      },
    )
  }

  fun emitIceCandidate(toUserId: String, candidate: String, sdpMid: String, sdpMLineIndex: Int) {
    socket?.emit(
      "call:ice-candidate",
      JSONObject().apply {
        put("toUserId", toUserId)
        put("candidate", candidate)
        put("sdpMid", sdpMid)
        put("sdpMLineIndex", sdpMLineIndex)
      },
    )
  }

  fun emitCallEnd(toUserId: String, callId: String, durationSec: Int, missed: Boolean) {
    socket?.emit(
      "call:end",
      JSONObject().apply {
        put("toUserId", toUserId)
        put("callId", callId)
        put("durationSec", durationSec)
        put("missed", missed)
      },
    )
  }
}
