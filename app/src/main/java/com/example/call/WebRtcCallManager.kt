package com.example.call

import android.content.Context
import android.media.AudioManager
import android.util.Log
import com.example.data.CallSession
import com.example.data.CallSignal
import com.example.data.SocialCallRepository
import com.example.data.UserPrivate
import com.example.notifications.CallRingtonePlayer
import com.example.notifications.IncomingAlertCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

data class ActiveCallUiState(
    val callSession: CallSession? = null,
    val peerDisplayName: String = "",
    val peerAvatarUrl: String? = null,
    val isCaller: Boolean = false,
    val isConnected: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isCameraEnabled: Boolean = false,
    val isFrontCamera: Boolean = true,
    val durationSeconds: Long = 0L,
    val connectionLabel: String = "Idle",
    val errorMessage: String? = null
)

class WebRtcCallManager(
    private val context: Context,
    private val socialCallRepository: SocialCallRepository,
    private val scope: CoroutineScope
) {
    private val tag = "WebRtcCallManager"
    private var _eglBase: EglBase? = null

    fun getOrCreateEglBase(): EglBase =
        _eglBase ?: EglBase.create(null, EglBase.CONFIG_PLAIN).also { _eglBase = it }

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null

    private var sessionJob: Job? = null
    private var signalsJob: Job? = null
    private var timerJob: Job? = null

    private val processedSignalIds = mutableSetOf<String>()
    private var answerApplied = false

    private val _uiState = MutableStateFlow(ActiveCallUiState())
    val uiState: StateFlow<ActiveCallUiState> = _uiState.asStateFlow()

    private val _localTrackState = MutableStateFlow<VideoTrack?>(null)
    val localTrackState: StateFlow<VideoTrack?> = _localTrackState.asStateFlow()

    private val _remoteTrackState = MutableStateFlow<VideoTrack?>(null)
    val remoteTrackState: StateFlow<VideoTrack?> = _remoteTrackState.asStateFlow()

    private fun ensureFactory() {
        if (factory != null) return
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )
        val audioModule = JavaAudioDeviceModule.builder(context.applicationContext).createAudioDeviceModule()
        try {
            val eglContext = getOrCreateEglBase().eglBaseContext
            factory = PeerConnectionFactory.builder()
                .setAudioDeviceModule(audioModule)
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglContext, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglContext))
                .createPeerConnectionFactory()
        } finally {
            try {
                audioModule.release()
            } catch (_: Exception) {
            }
        }
    }

    fun startOutgoingCall(
        currentUserId: String,
        currentUserName: String,
        currentUserAvatar: String?,
        userPrivate: UserPrivate?,
        chatId: String?,
        participantUids: List<String>,
        peerDisplayName: String,
        peerAvatarUrl: String?,
        isVideo: Boolean,
        isGroupCall: Boolean
    ) {
        scope.launch {
            resetInternalState()
            IncomingAlertCoordinator.setActiveCallInProgress(true)
            val createRes = socialCallRepository.createCallSession(
                chatId = chatId,
                callerName = currentUserName,
                callerAvatarUrl = currentUserAvatar,
                participantUids = participantUids,
                callType = if (isVideo) "video" else "voice",
                groupCall = isGroupCall
            )
            val session = createRes.getOrElse { err ->
                IncomingAlertCoordinator.setActiveCallInProgress(false)
                _uiState.value = ActiveCallUiState(errorMessage = err.localizedMessage ?: "Unable to start call")
                return@launch
            }

            _uiState.value = ActiveCallUiState(
                callSession = session,
                peerDisplayName = peerDisplayName,
                peerAvatarUrl = peerAvatarUrl,
                isCaller = true,
                isCameraEnabled = isVideo,
                isSpeakerOn = isVideo,
                connectionLabel = "Calling…"
            )
            configureAudioRouting(speaker = isVideo)
            CallRingtonePlayer.startOutgoingRingback(IncomingAlertCoordinator.isCallRingtoneEnabled())
            CallForegroundService.start(context, peerDisplayName, isVideo)

            try {
                setupPeerConnection(
                    callSession = session,
                    currentUserId = currentUserId,
                    userPrivate = userPrivate,
                    enableVideo = isVideo
                )
                createAndSendOffer(session)
                observeCallSessionAndSignals(session.id, currentUserId)
            } catch (t: Throwable) {
                Log.e(tag, "Failed to initialize WebRTC outgoing call", t)
                resetInternalState()
                IncomingAlertCoordinator.setActiveCallInProgress(false)
                CallForegroundService.stop(context)
                _uiState.value = ActiveCallUiState(
                    callSession = session,
                    peerDisplayName = peerDisplayName,
                    peerAvatarUrl = peerAvatarUrl,
                    isCaller = true,
                    connectionLabel = "Call failed",
                    errorMessage = t.localizedMessage ?: "Audio/video engine could not start on this device."
                )
            }
        }
    }

    fun answerIncomingCall(
        session: CallSession,
        currentUserId: String,
        userPrivate: UserPrivate?
    ) {
        scope.launch {
            resetInternalState()
            IncomingAlertCoordinator.setActiveCallInProgress(true)
            IncomingAlertCoordinator.clearCallAlerts(context, session.id)
            val isVideo = session.callType == "video"
            _uiState.value = ActiveCallUiState(
                callSession = session,
                peerDisplayName = session.callerName,
                peerAvatarUrl = session.callerAvatarUrl,
                isCaller = false,
                isCameraEnabled = isVideo,
                isSpeakerOn = isVideo,
                connectionLabel = "Connecting…"
            )
            configureAudioRouting(speaker = isVideo)
            CallForegroundService.start(context, session.callerName, isVideo)

            try {
                setupPeerConnection(
                    callSession = session,
                    currentUserId = currentUserId,
                    userPrivate = userPrivate,
                    enableVideo = isVideo
                )
                val offerSdp = session.offerSdp
                if (!offerSdp.isNullOrBlank()) {
                    applyRemoteOfferAndSendAnswer(session, offerSdp, currentUserId)
                }
                observeCallSessionAndSignals(session.id, currentUserId)
            } catch (t: Throwable) {
                Log.e(tag, "Failed to initialize WebRTC incoming call", t)
                resetInternalState()
                IncomingAlertCoordinator.setActiveCallInProgress(false)
                CallForegroundService.stop(context)
                _uiState.value = ActiveCallUiState(
                    callSession = session,
                    peerDisplayName = session.callerName,
                    peerAvatarUrl = session.callerAvatarUrl,
                    isCaller = false,
                    connectionLabel = "Call failed",
                    errorMessage = t.localizedMessage ?: "Audio/video engine could not start on this device."
                )
            }
        }
    }

    fun declineCall(callId: String) {
        IncomingAlertCoordinator.clearCallAlerts(context, callId)
        scope.launch {
            socialCallRepository.updateCallSession(callId = callId, status = "declined")
            endCallLocally()
        }
    }

    fun endCall() {
        val current = _uiState.value
        val session = current.callSession
        val duration = current.durationSeconds
        CallRingtonePlayer.stopOutgoingRingback()
        CallRingtonePlayer.stopIncomingRingtone()
        scope.launch {
            if (session != null && session.status !in listOf("ended", "missed", "declined")) {
                val finalStatus = if (current.isConnected || duration > 0L) "ended" else "missed"
                socialCallRepository.updateCallSession(
                    callId = session.id,
                    status = finalStatus,
                    durationSeconds = duration
                )
            }
            endCallLocally()
        }
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        localAudioTrack?.setEnabled(!next)
        _uiState.value = _uiState.value.copy(isMuted = next)
    }

    fun toggleSpeaker() {
        val next = !_uiState.value.isSpeakerOn
        configureAudioRouting(speaker = next)
        _uiState.value = _uiState.value.copy(isSpeakerOn = next)
    }

    fun toggleCamera() {
        val next = !_uiState.value.isCameraEnabled
        localVideoTrack?.setEnabled(next)
        _uiState.value = _uiState.value.copy(isCameraEnabled = next)
    }

    fun switchCamera() {
        videoCapturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFront: Boolean) {
                _uiState.value = _uiState.value.copy(isFrontCamera = isFront)
            }

            override fun onCameraSwitchError(error: String?) {
                Log.w(tag, "Camera switch error: $error")
            }
        })
    }

    private fun setupPeerConnection(
        callSession: CallSession,
        currentUserId: String,
        userPrivate: UserPrivate?,
        enableVideo: Boolean
    ) {
        ensureFactory()
        val pcf = factory ?: return

        val iceServers = mutableListOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val customTurn = userPrivate?.turnServerUrl?.trim()
        if (!customTurn.isNullOrBlank()) {
            val builder = PeerConnection.IceServer.builder(customTurn)
            if (!userPrivate.turnUsername.isNullOrBlank()) {
                builder.setUsername(userPrivate.turnUsername)
            }
            if (!userPrivate.turnCredential.isNullOrBlank()) {
                builder.setPassword(userPrivate.turnCredential)
            }
            iceServers.add(builder.createIceServer())
        }

        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        peerConnection = pcf.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                Log.d(tag, "ICE connection state: $state")
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        CallRingtonePlayer.stopOutgoingRingback()
                        _uiState.value = _uiState.value.copy(
                            isConnected = true,
                            connectionLabel = "Connected"
                        )
                        startTimerIfNeeded()
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        _uiState.value = _uiState.value.copy(connectionLabel = "Reconnecting…")
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        _uiState.value = _uiState.value.copy(
                            connectionLabel = "Connection failed",
                            errorMessage = "ICE connection failed. Configure a TURN server in Settings if behind strict NAT."
                        )
                    }
                    else -> {}
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null) return
                scope.launch {
                    socialCallRepository.sendCallSignal(
                        callId = callSession.id,
                        participantUids = callSession.participantUids,
                        type = "ice",
                        sdpOrCandidate = candidate.sdp,
                        sdpMid = candidate.sdpMid,
                        sdpMLineIndex = candidate.sdpMLineIndex.toLong()
                    )
                }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {
                val track = stream?.videoTracks?.firstOrNull()
                if (track != null) {
                    remoteVideoTrack = track
                    _remoteTrackState.value = track
                }
            }

            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(dc: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    remoteVideoTrack = track
                    _remoteTrackState.value = track
                }
            }
        })

        // Local Audio
        val audioConstraints = MediaConstraints()
        audioSource = pcf.createAudioSource(audioConstraints)
        localAudioTrack = pcf.createAudioTrack("MS_AUDIO_0", audioSource).apply {
            setEnabled(true)
        }
        peerConnection?.addTrack(localAudioTrack, listOf("MS_STREAM"))

        // Local Video if video call and CAMERA permission granted
        val hasCameraPerm = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.CAMERA
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (enableVideo && hasCameraPerm) {
            try {
                val enumerator = Camera2Enumerator(context)
                val frontDevice = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
                    ?: enumerator.deviceNames.firstOrNull()
                if (frontDevice != null) {
                    val capturer = enumerator.createCapturer(frontDevice, null)
                    videoCapturer = capturer
                    surfaceTextureHelper = SurfaceTextureHelper.create("CaptureThread", getOrCreateEglBase().eglBaseContext)
                    videoSource = pcf.createVideoSource(capturer.isScreencast)
                    capturer.initialize(surfaceTextureHelper, context, videoSource?.capturerObserver)
                    capturer.startCapture(640, 480, 24)
                    localVideoTrack = pcf.createVideoTrack("MS_VIDEO_0", videoSource).apply {
                        setEnabled(true)
                    }
                    _localTrackState.value = localVideoTrack
                    peerConnection?.addTrack(localVideoTrack, listOf("MS_STREAM"))
                }
            } catch (e: Exception) {
                Log.w(tag, "Camera capture unavailable: ${e.message}")
            }
        }
    }

    private fun createAndSendOffer(callSession: CallSession) {
        val pc = peerConnection ?: return
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (callSession.callType == "video") "true" else "false"))
        }
        pc.createOffer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc == null) return
                pc.setLocalDescription(simpleSdpObserver(), desc)
                scope.launch {
                    socialCallRepository.updateCallSession(
                        callId = callSession.id,
                        offerSdp = desc.description
                    )
                }
            }

            override fun onSetSuccess() {}
            override fun onCreateFailure(err: String?) {
                Log.e(tag, "createOffer failed: $err")
            }

            override fun onSetFailure(err: String?) {}
        }, constraints)
    }

    private fun applyRemoteOfferAndSendAnswer(
        callSession: CallSession,
        offerSdp: String,
        currentUserId: String
    ) {
        val pc = peerConnection ?: return
        val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onSetSuccess() {
                val constraints = MediaConstraints()
                pc.createAnswer(object : SdpObserver {
                    override fun onCreateSuccess(answerDesc: SessionDescription?) {
                        if (answerDesc == null) return
                        pc.setLocalDescription(simpleSdpObserver(), answerDesc)
                        scope.launch {
                            val active = (callSession.activeParticipantUids + currentUserId).distinct()
                            socialCallRepository.updateCallSession(
                                callId = callSession.id,
                                status = "active",
                                answerSdp = answerDesc.description,
                                activeParticipantUids = active
                            )
                            startTimerIfNeeded()
                        }
                    }

                    override fun onSetSuccess() {}
                    override fun onCreateFailure(err: String?) {}
                    override fun onSetFailure(err: String?) {}
                }, constraints)
            }

            override fun onCreateSuccess(p0: SessionDescription?) {}
            override fun onCreateFailure(p0: String?) {}
            override fun onSetFailure(err: String?) {
                Log.e(tag, "setRemoteDescription offer failed: $err")
            }
        }, remoteDesc)
    }

    private fun observeCallSessionAndSignals(callId: String, currentUserId: String) {
        sessionJob?.cancel()
        sessionJob = scope.launch {
            socialCallRepository.observeCallSession(callId).collect { updated ->
                if (updated == null) return@collect
                _uiState.value = _uiState.value.copy(callSession = updated)
                if (_uiState.value.isCaller && !answerApplied && !updated.answerSdp.isNullOrBlank()) {
                    answerApplied = true
                    CallRingtonePlayer.stopOutgoingRingback()
                    peerConnection?.setRemoteDescription(
                        simpleSdpObserver(),
                        SessionDescription(SessionDescription.Type.ANSWER, updated.answerSdp)
                    )
                    _uiState.value = _uiState.value.copy(
                        isConnected = true,
                        connectionLabel = "Connected"
                    )
                    startTimerIfNeeded()
                }
                if (updated.status in listOf("ended", "declined", "missed")) {
                    endCallLocally()
                }
            }
        }

        signalsJob?.cancel()
        signalsJob = scope.launch {
            socialCallRepository.observeCallSignals(callId, currentUserId).collect { signals ->
                signals.forEach { signal ->
                    if (signal.senderId != currentUserId && processedSignalIds.add(signal.id)) {
                        handleRemoteSignal(signal)
                    }
                }
            }
        }
    }

    private fun handleRemoteSignal(signal: CallSignal) {
        if (signal.type == "ice") {
            val candidate = IceCandidate(
                signal.sdpMid ?: "0",
                (signal.sdpMLineIndex ?: 0L).toInt(),
                signal.sdpOrCandidate
            )
            peerConnection?.addIceCandidate(candidate)
        }
    }

    private fun startTimerIfNeeded() {
        if (timerJob != null) return
        timerJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                delay(1000L)
                _uiState.value = _uiState.value.copy(durationSeconds = _uiState.value.durationSeconds + 1L)
            }
        }
    }

    private fun configureAudioRouting(speaker: Boolean) {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = speaker
        } catch (_: Exception) {
        }
    }

    fun endCallLocally() {
        CallRingtonePlayer.stopOutgoingRingback()
        CallRingtonePlayer.stopIncomingRingtone()
        IncomingAlertCoordinator.setActiveCallInProgress(false)
        resetInternalState()
        CallForegroundService.stop(context)
        _uiState.value = ActiveCallUiState()
    }

    fun release() {
        endCallLocally()
        try {
            _eglBase?.release()
        } catch (_: Exception) {
        }
        _eglBase = null
    }

    private fun resetInternalState() {
        CallRingtonePlayer.stopOutgoingRingback()
        sessionJob?.cancel()
        sessionJob = null
        signalsJob?.cancel()
        signalsJob = null
        timerJob?.cancel()
        timerJob = null
        processedSignalIds.clear()
        answerApplied = false

        _localTrackState.value = null
        _remoteTrackState.value = null

        try {
            localVideoTrack?.setEnabled(false)
        } catch (_: Exception) {
        }
        try {
            localAudioTrack?.setEnabled(false)
        } catch (_: Exception) {
        }
        try {
            videoCapturer?.stopCapture()
        } catch (_: Exception) {
        }
        try {
            videoCapturer?.dispose()
        } catch (_: Exception) {
        }
        videoCapturer = null
        try {
            surfaceTextureHelper?.dispose()
        } catch (_: Exception) {
        }
        surfaceTextureHelper = null
        try {
            localVideoTrack?.dispose()
        } catch (_: Exception) {
        }
        localVideoTrack = null
        try {
            videoSource?.dispose()
        } catch (_: Exception) {
        }
        videoSource = null
        try {
            localAudioTrack?.dispose()
        } catch (_: Exception) {
        }
        localAudioTrack = null
        try {
            audioSource?.dispose()
        } catch (_: Exception) {
        }
        audioSource = null
        try {
            peerConnection?.close()
        } catch (_: Exception) {
        }
        try {
            peerConnection?.dispose()
        } catch (_: Exception) {
        }
        peerConnection = null

        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_NORMAL
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = false
        } catch (_: Exception) {
        }
    }

    private fun simpleSdpObserver() = object : SdpObserver {
        override fun onCreateSuccess(p0: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(p0: String?) {}
        override fun onSetFailure(p0: String?) {}
    }
}
