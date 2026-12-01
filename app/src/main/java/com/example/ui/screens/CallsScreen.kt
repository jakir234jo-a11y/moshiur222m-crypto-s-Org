package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.AddIcCall
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.OutlinedTextField
import com.example.call.ActiveCallUiState
import com.example.data.CallSession
import com.example.data.Chat
import com.example.data.PublicUser
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EmptyStateView
import com.example.ui.components.formatDuration
import com.example.ui.components.formatLastSeen
import com.example.ui.components.isUserTrulyOnline
import com.example.ui.components.rememberTickerMillis
import com.example.ui.theme.LocalMessengerColors
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallsScreen(
    currentUserId: String,
    calls: List<CallSession>,
    usersById: Map<String, PublicUser>,
    discoverableUsers: List<PublicUser>,
    chats: List<Chat>,
    onStartUserCall: (peer: PublicUser, isVideo: Boolean) -> Unit,
    onStartGroupCall: (chat: Chat, isVideo: Boolean) -> Unit,
    onCallbackSession: (session: CallSession) -> Unit
) {
    val nowMillis = rememberTickerMillis()
    var showNewCallDialog by remember { mutableStateOf(false) }
    var callSearchQuery by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Calls", style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LocalMessengerColors.current.chatHeaderBg)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewCallDialog = true },
                shape = RoundedCornerShape(16.dp),
                containerColor = LocalMessengerColors.current.accentGreen,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_call_fab")
            ) {
                Icon(Icons.Filled.AddIcCall, contentDescription = "Start new call")
            }
        }
    ) { innerPadding ->
        if (calls.isEmpty()) {
            EmptyStateView(
                title = "No Call History",
                subtitle = "Start encrypted WebRTC voice or video calls with any contact or group.",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Button(onClick = { showNewCallDialog = true }) {
                    Text("Start a Call")
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(bottom = 88.dp)
            ) {
                items(calls, key = { it.id }) { call ->
                    CallHistoryRow(
                        call = call,
                        currentUserId = currentUserId,
                        usersById = usersById,
                        nowMillis = nowMillis,
                        onCallback = { onCallbackSession(call) }
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                        modifier = Modifier.padding(start = 78.dp, end = 16.dp)
                    )
                }
            }
        }
    }

    if (showNewCallDialog) {
        val groupChats = remember(chats) { chats.filter { it.type == "group" } }
        val knownDirectUids = remember(chats, currentUserId) {
            chats.filter { it.type == "direct" }
                .flatMap { it.participantUids }
                .filter { it != currentUserId }
                .toSet()
        }
        val visibleCallUsers = remember(discoverableUsers, knownDirectUids, callSearchQuery) {
            if (callSearchQuery.isBlank()) {
                discoverableUsers.filter { it.userId in knownDirectUids }
            } else {
                filterUsersByUsernameOrGmail(discoverableUsers, callSearchQuery, emptySet())
            }
        }
        AlertDialog(
            onDismissRequest = {
                showNewCallDialog = false
                callSearchQuery = ""
            },
            title = { Text("Start Voice or Video Call") },
            text = {
                Column {
                    OutlinedTextField(
                        value = callSearchQuery,
                        onValueChange = { callSearchQuery = it },
                        placeholder = { Text("Search @username or Gmail…") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.height(300.dp)) {
                        if (groupChats.isNotEmpty() && callSearchQuery.isBlank()) {
                            item {
                                Text(
                                    "Group Calls",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                            items(groupChats, key = { "g_${it.id}" }) { grp ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarCircle(name = grp.title, avatarUrl = grp.avatarUrl, size = 40.dp, isGroup = true)
                                    Spacer(Modifier.width(10.dp))
                                    Text(grp.title, modifier = Modifier.weight(1f))
                                    IconButton(onClick = {
                                        showNewCallDialog = false
                                        callSearchQuery = ""
                                        onStartGroupCall(grp, false)
                                    }) {
                                        Icon(Icons.Filled.Call, contentDescription = "Group voice call", tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = {
                                        showNewCallDialog = false
                                        callSearchQuery = ""
                                        onStartGroupCall(grp, true)
                                    }) {
                                        Icon(Icons.Filled.Videocam, contentDescription = "Group video call", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                        item {
                            Text(
                                if (callSearchQuery.isBlank()) "Recent Contacts" else "Search Results",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                        if (visibleCallUsers.isEmpty()) {
                            item {
                                Text(
                                    text = if (callSearchQuery.isBlank()) "Search @username or Gmail above to call someone." else "No matching user found.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                        } else {
                            items(visibleCallUsers, key = { "u_${it.userId}" }) { user ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarCircle(
                                        name = user.displayName,
                                        avatarUrl = user.avatarUrl,
                                        size = 40.dp,
                                        isOnline = isUserTrulyOnline(user, nowMillis)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(user.displayName, style = MaterialTheme.typography.bodyLarge)
                                        Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = {
                                        showNewCallDialog = false
                                        callSearchQuery = ""
                                        onStartUserCall(user, false)
                                    }) {
                                        Icon(Icons.Filled.Call, contentDescription = "Voice call ${user.displayName}", tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = {
                                        showNewCallDialog = false
                                        callSearchQuery = ""
                                        onStartUserCall(user, true)
                                    }) {
                                        Icon(Icons.Filled.Videocam, contentDescription = "Video call ${user.displayName}", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showNewCallDialog = false
                    callSearchQuery = ""
                }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun CallHistoryRow(
    call: CallSession,
    currentUserId: String,
    usersById: Map<String, PublicUser>,
    nowMillis: Long,
    onCallback: () -> Unit
) {
    val messengerColors = LocalMessengerColors.current
    val isOutgoing = call.callerId == currentUserId
    val peerUid = call.participantUids.firstOrNull { it != currentUserId }
    val peer = peerUid?.let { usersById[it] }
    val title = when {
        call.groupCall -> "Group ${if (call.callType == "video") "Video" else "Voice"} Call (${call.participantUids.size})"
        isOutgoing -> peer?.displayName ?: "MS User"
        else -> call.callerName.ifBlank { peer?.displayName ?: "Caller" }
    }
    val avatar = if (isOutgoing) peer?.avatarUrl else call.callerAvatarUrl ?: peer?.avatarUrl
    val isMissed = !isOutgoing && call.status in listOf("missed", "declined")

    val dirIcon = when {
        isMissed -> Icons.AutoMirrored.Filled.CallMissed
        isOutgoing -> Icons.AutoMirrored.Filled.CallMade
        else -> Icons.AutoMirrored.Filled.CallReceived
    }
    val statusDetail = buildString {
        append(if (isMissed) "Missed" else if (isOutgoing) "Outgoing" else "Incoming")
        if (call.durationSeconds > 0L) {
            append(" • ${formatDuration(call.durationSeconds)}")
        }
        append(" • ${formatLastSeen(call.createdAt, nowMillis)}")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCallback)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AvatarCircle(name = title, avatarUrl = avatar, size = 48.dp, isGroup = call.groupCall)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isMissed) messengerColors.missedCall else MaterialTheme.colorScheme.onSurface
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = dirIcon,
                    contentDescription = null,
                    tint = if (isMissed) messengerColors.missedCall else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = statusDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        IconButton(onClick = onCallback) {
            Icon(
                imageVector = if (call.callType == "video") Icons.Filled.Videocam else Icons.Filled.Call,
                contentDescription = "Call back",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun IncomingCallDialog(
    call: CallSession,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val messengerColors = LocalMessengerColors.current
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AvatarCircle(
                    name = call.callerName,
                    avatarUrl = call.callerAvatarUrl,
                    size = 84.dp,
                    isGroup = call.groupCall
                )
                Spacer(Modifier.height(16.dp))
                Text(call.callerName, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        call.groupCall -> "Incoming Group ${if (call.callType == "video") "Video" else "Voice"} Call"
                        call.callType == "video" -> "Incoming Video Call…"
                        else -> "Incoming Voice Call…"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Button(
                        onClick = onDecline,
                        colors = ButtonDefaults.buttonColors(containerColor = messengerColors.missedCall),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("decline_call_button")
                    ) {
                        Icon(Icons.Filled.CallEnd, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Decline")
                    }
                    Button(
                        onClick = onAccept,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("accept_call_button")
                    ) {
                        Icon(
                            if (call.callType == "video") Icons.Filled.Videocam else Icons.Filled.Call,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Accept")
                    }
                }
            }
        }
    }
}

@Composable
fun ActiveCallScreen(
    state: ActiveCallUiState,
    eglBaseProvider: () -> EglBase,
    localTrack: VideoTrack?,
    remoteTrack: VideoTrack?,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onEndCall: () -> Unit
) {
    val messengerColors = LocalMessengerColors.current
    val isVideoCall = state.callSession?.callType == "video"

    BackHandler { /* Prevent accidental back-out; user ends call via End button */ }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF071410))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Remote video surface when connected on video call
            if (isVideoCall && remoteTrack != null) {
                WebRtcVideoView(
                    track = remoteTrack,
                    eglBase = remember { eglBaseProvider() },
                    mirror = false,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Centered audio/waiting state
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AvatarCircle(
                        name = state.peerDisplayName,
                        avatarUrl = state.peerAvatarUrl,
                        size = 112.dp,
                        isGroup = state.callSession?.groupCall == true
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = state.peerDisplayName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (state.isConnected) formatDuration(state.durationSeconds) else state.connectionLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFF4CD99B)
                    )
                    if (!state.errorMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = Color.Red.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = state.errorMessage,
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            // Local PiP camera preview
            if (isVideoCall && state.isCameraEnabled && localTrack != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .size(width = 112.dp, height = 160.dp)
                ) {
                    WebRtcVideoView(
                        track = localTrack,
                        eglBase = remember { eglBaseProvider() },
                        mirror = state.isFrontCamera,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Top status pill when remote video is shown
            if (isVideoCall && remoteTrack != null) {
                Surface(
                    color = Color.Black.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(state.peerDisplayName, color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (state.isConnected) formatDuration(state.durationSeconds) else state.connectionLabel,
                            color = Color(0xFF4CD99B),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            // Bottom Call Controls
            Surface(
                color = Color(0xFF0E1D18).copy(alpha = 0.92f),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(20.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallControlButton(
                        icon = if (state.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        label = if (state.isMuted) "Unmute" else "Mute",
                        active = state.isMuted,
                        onClick = onToggleMute
                    )
                    CallControlButton(
                        icon = if (state.isSpeakerOn) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                        label = "Speaker",
                        active = state.isSpeakerOn,
                        onClick = onToggleSpeaker
                    )
                    if (isVideoCall) {
                        CallControlButton(
                            icon = if (state.isCameraEnabled) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                            label = "Camera",
                            active = !state.isCameraEnabled,
                            onClick = onToggleCamera
                        )
                        CallControlButton(
                            icon = Icons.Filled.Cameraswitch,
                            label = "Flip",
                            active = false,
                            onClick = onSwitchCamera
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            shape = CircleShape,
                            color = messengerColors.missedCall,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onEndCall)
                                .testTag("end_call_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.CallEnd,
                                    contentDescription = "End call",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("End", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = if (active) Color.White else Color.White.copy(alpha = 0.14f),
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) Color.Black else Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun WebRtcVideoView(
    track: VideoTrack,
    eglBase: EglBase,
    mirror: Boolean,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(eglBase.eglBaseContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setMirror(mirror)
                setEnableHardwareScaler(true)
            }
        },
        update = { view ->
            view.setMirror(mirror)
            val prevTrack = view.tag as? VideoTrack
            if (prevTrack !== track) {
                if (prevTrack != null) {
                    try {
                        prevTrack.removeSink(view)
                    } catch (_: Exception) {
                    }
                }
                try {
                    track.addSink(view)
                    view.tag = track
                } catch (_: Exception) {
                    view.tag = null
                }
            }
        },
        onRelease = { view ->
            val boundTrack = view.tag as? VideoTrack
            view.tag = null
            if (boundTrack != null) {
                try {
                    boundTrack.removeSink(view)
                } catch (_: Exception) {
                }
            }
            try {
                view.clearImage()
            } catch (_: Exception) {
            }
            try {
                view.release()
            } catch (_: Exception) {
            }
        },
        modifier = modifier
    )
}
