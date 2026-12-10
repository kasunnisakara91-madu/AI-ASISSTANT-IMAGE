package com.example.media

import android.content.Context
import android.media.AudioManager
import java.util.concurrent.CopyOnWriteArrayList
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

class WebRtcCallManager(
  private val context: Context,
  private val onLocalIceCandidate: (candidate: String, sdpMid: String, sdpMLineIndex: Int) -> Unit,
  private val onLocalOfferCreated: (sdp: String) -> Unit,
  private val onLocalAnswerCreated: (sdp: String) -> Unit,
  private val onConnectionConnected: () -> Unit,
  private val onConnectionClosed: () -> Unit,
) {

  private var eglBase: EglBase? = null
  private var factory: PeerConnectionFactory? = null
  private var peerConnection: PeerConnection? = null

  private var audioSource: AudioSource? = null
  private var localAudioTrack: AudioTrack? = null
  private var videoSource: VideoSource? = null
  private var localVideoTrack: VideoTrack? = null
  private var remoteVideoTrack: VideoTrack? = null
  private var videoCapturer: CameraVideoCapturer? = null
  private var surfaceTextureHelper: SurfaceTextureHelper? = null

  private var localRenderer: SurfaceViewRenderer? = null
  private var remoteRenderer: SurfaceViewRenderer? = null
  private var isRemoteDescriptionSet = false
  private val pendingIceCandidates = CopyOnWriteArrayList<IceCandidate>()

  private val audioManager: AudioManager by lazy {
    context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  }

  private fun ensureInitialized() {
    if (factory != null) return
    val egl = EglBase.create()
    eglBase = egl

    PeerConnectionFactory.initialize(
      PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
        .setEnableInternalTracer(false)
        .createInitializationOptions()
    )

    val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
    val decoderFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)

    factory =
      PeerConnectionFactory.builder()
        .setVideoEncoderFactory(encoderFactory)
        .setVideoDecoderFactory(decoderFactory)
        .createPeerConnectionFactory()
  }

  @Synchronized
  fun startSession(isVideo: Boolean) {
    closeSession()
    ensureInitialized()

    val pcf = factory ?: return
    val egl = eglBase ?: return

    isRemoteDescriptionSet = false
    pendingIceCandidates.clear()

    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
    audioManager.isMicrophoneMute = false
    audioManager.isSpeakerphoneOn = isVideo

    val audioConstraints = MediaConstraints()
    audioSource = pcf.createAudioSource(audioConstraints)
    localAudioTrack = pcf.createAudioTrack("ARDAMSa0", audioSource).apply { setEnabled(true) }

    if (isVideo) {
      val enumerator = Camera2Enumerator(context)
      val deviceName =
        enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
          ?: enumerator.deviceNames.firstOrNull()
      if (deviceName != null) {
        val capturer = enumerator.createCapturer(deviceName, null)
        if (capturer != null) {
          videoCapturer = capturer
          val texHelper = SurfaceTextureHelper.create("ChatLankaCaptureThread", egl.eglBaseContext)
          surfaceTextureHelper = texHelper
          val vSource = pcf.createVideoSource(capturer.isScreencast)
          videoSource = vSource
          capturer.initialize(texHelper, context, vSource.capturerObserver)
          try {
            capturer.startCapture(720, 1280, 24)
          } catch (_: Exception) {
          }
          localVideoTrack =
            pcf.createVideoTrack("ARDAMSv0", vSource).apply {
              setEnabled(true)
              localRenderer?.let { addSink(it) }
            }
        }
      }
    }

    val iceServers =
      listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
      )
    val rtcConfig =
      PeerConnection.RTCConfiguration(iceServers).apply {
        sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
      }

    val pc =
      pcf.createPeerConnection(
        rtcConfig,
        object : PeerConnection.Observer {
          override fun onSignalingChange(state: PeerConnection.SignalingState?) {}

          override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
            when (state) {
              PeerConnection.IceConnectionState.CONNECTED,
              PeerConnection.IceConnectionState.COMPLETED -> onConnectionConnected()
              PeerConnection.IceConnectionState.DISCONNECTED,
              PeerConnection.IceConnectionState.FAILED,
              PeerConnection.IceConnectionState.CLOSED -> onConnectionClosed()
              else -> Unit
            }
          }

          override fun onIceConnectionReceivingChange(receiving: Boolean) {}

          override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}

          override fun onIceCandidate(candidate: IceCandidate?) {
            if (candidate != null) {
              onLocalIceCandidate(candidate.sdp, candidate.sdpMid ?: "", candidate.sdpMLineIndex)
            }
          }

          override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

          override fun onAddStream(stream: MediaStream?) {
            val video = stream?.videoTracks?.firstOrNull()
            if (video != null) {
              remoteVideoTrack = video
              remoteRenderer?.let { video.addSink(it) }
            }
          }

          override fun onRemoveStream(stream: MediaStream?) {}

          override fun onDataChannel(channel: DataChannel?) {}

          override fun onRenegotiationNeeded() {}

          override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            val track = receiver?.track()
            if (track is VideoTrack) {
              remoteVideoTrack = track
              remoteRenderer?.let { track.addSink(it) }
            }
          }

          override fun onTrack(transceiver: RtpTransceiver?) {
            val track = transceiver?.receiver?.track()
            if (track is VideoTrack) {
              remoteVideoTrack = track
              remoteRenderer?.let { track.addSink(it) }
            }
          }
        },
      )

    peerConnection = pc
    val streamIds = listOf("chat_lanka_stream")
    localAudioTrack?.let { pc?.addTrack(it, streamIds) }
    localVideoTrack?.let { pc?.addTrack(it, streamIds) }
  }

  fun createOffer() {
    val pc = peerConnection ?: return
    val constraints =
      MediaConstraints().apply {
        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (localVideoTrack != null) "true" else "false"))
      }
    pc.createOffer(
      object : SimpleSdpObserver() {
        override fun onCreateSuccess(sdp: SessionDescription?) {
          if (sdp == null) return
          pc.setLocalDescription(
            object : SimpleSdpObserver() {
              override fun onSetSuccess() {
                onLocalOfferCreated(sdp.description)
              }
            },
            sdp,
          )
        }
      },
      constraints,
    )
  }

  fun onRemoteOfferReceived(sdpDescription: String) {
    val pc = peerConnection ?: return
    val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, sdpDescription)
    pc.setRemoteDescription(
      object : SimpleSdpObserver() {
        override fun onSetSuccess() {
          isRemoteDescriptionSet = true
          flushPendingIce()
          val constraints =
            MediaConstraints().apply {
              mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
              mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
            }
          pc.createAnswer(
            object : SimpleSdpObserver() {
              override fun onCreateSuccess(answerSdp: SessionDescription?) {
                if (answerSdp == null) return
                pc.setLocalDescription(
                  object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                      onLocalAnswerCreated(answerSdp.description)
                    }
                  },
                  answerSdp,
                )
              }
            },
            constraints,
          )
        }
      },
      remoteDesc,
    )
  }

  fun onRemoteAnswerReceived(sdpDescription: String) {
    val pc = peerConnection ?: return
    val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, sdpDescription)
    pc.setRemoteDescription(
      object : SimpleSdpObserver() {
        override fun onSetSuccess() {
          isRemoteDescriptionSet = true
          flushPendingIce()
        }
      },
      remoteDesc,
    )
  }

  fun addRemoteIceCandidate(candidate: String, sdpMid: String, sdpMLineIndex: Int) {
    val ice = IceCandidate(sdpMid, sdpMLineIndex, candidate)
    if (isRemoteDescriptionSet) {
      peerConnection?.addIceCandidate(ice)
    } else {
      pendingIceCandidates.add(ice)
    }
  }

  private fun flushPendingIce() {
    val pc = peerConnection ?: return
    pendingIceCandidates.forEach { pc.addIceCandidate(it) }
    pendingIceCandidates.clear()
  }

  fun setMuted(muted: Boolean) {
    localAudioTrack?.setEnabled(!muted)
    audioManager.isMicrophoneMute = muted
  }

  fun setSpeakerEnabled(enabled: Boolean) {
    audioManager.isSpeakerphoneOn = enabled
  }

  fun setVideoEnabled(enabled: Boolean) {
    localVideoTrack?.setEnabled(enabled)
  }

  fun switchCamera() {
    videoCapturer?.switchCamera(null)
  }

  fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
    ensureInitialized()
    val ctx = eglBase?.eglBaseContext ?: return
    if (localRenderer !== renderer) {
      try {
        renderer.init(ctx, null)
        renderer.setMirror(true)
        renderer.setEnableHardwareScaler(true)
      } catch (_: Exception) {
      }
      localRenderer = renderer
    }
    localVideoTrack?.addSink(renderer)
  }

  fun detachLocalRenderer(renderer: SurfaceViewRenderer) {
    localVideoTrack?.removeSink(renderer)
    if (localRenderer === renderer) localRenderer = null
    try {
      renderer.release()
    } catch (_: Exception) {
    }
  }

  fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
    ensureInitialized()
    val ctx = eglBase?.eglBaseContext ?: return
    if (remoteRenderer !== renderer) {
      try {
        renderer.init(ctx, null)
        renderer.setEnableHardwareScaler(true)
      } catch (_: Exception) {
      }
      remoteRenderer = renderer
    }
    remoteVideoTrack?.addSink(renderer)
  }

  fun detachRemoteRenderer(renderer: SurfaceViewRenderer) {
    remoteVideoTrack?.removeSink(renderer)
    if (remoteRenderer === renderer) remoteRenderer = null
    try {
      renderer.release()
    } catch (_: Exception) {
    }
  }

  @Synchronized
  fun closeSession() {
    isRemoteDescriptionSet = false
    pendingIceCandidates.clear()

    try {
      videoCapturer?.stopCapture()
    } catch (_: Exception) {
    }
    videoCapturer?.dispose()
    videoCapturer = null

    surfaceTextureHelper?.dispose()
    surfaceTextureHelper = null

    localVideoTrack?.setEnabled(false)
    localVideoTrack?.dispose()
    localVideoTrack = null

    remoteVideoTrack = null

    videoSource?.dispose()
    videoSource = null

    localAudioTrack?.setEnabled(false)
    localAudioTrack?.dispose()
    localAudioTrack = null

    audioSource?.dispose()
    audioSource = null

    peerConnection?.close()
    peerConnection?.dispose()
    peerConnection = null

    audioManager.isMicrophoneMute = false
    audioManager.isSpeakerphoneOn = false
    audioManager.mode = AudioManager.MODE_NORMAL
  }

  fun releaseAll() {
    closeSession()
    factory?.dispose()
    factory = null
    eglBase?.release()
    eglBase = null
  }

  private open class SimpleSdpObserver : SdpObserver {
    override fun onCreateSuccess(p0: SessionDescription?) {}

    override fun onSetSuccess() {}

    override fun onCreateFailure(p0: String?) {}

    override fun onSetFailure(p0: String?) {}
  }
}
