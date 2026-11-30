package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.call.WebRtcCallManager
import com.example.data.CallSession
import com.example.data.Chat
import com.example.data.PreferencesManager
import com.example.data.PublicUser
import com.example.data.UiState
import com.example.notifications.NotificationHelper
import com.example.ui.components.EmptyStateView
import com.example.ui.viewmodel.ChatDetailViewModel
import com.example.ui.viewmodel.MainSessionViewModel
import kotlinx.serialization.Serializable

enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    CHATS("Chats", Icons.Filled.Chat, Icons.Outlined.Chat, "tab_chats"),
    UPDATES("Updates", Icons.Filled.RadioButtonChecked, Icons.Outlined.RadioButtonChecked, "tab_updates"),
    COMMUNITIES("Communities", Icons.Filled.Groups, Icons.Outlined.Groups, "tab_communities"),
    CALLS("Calls", Icons.Filled.Call, Icons.Outlined.Call, "tab_calls"),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "tab_settings")
}

@Serializable
data class RouteTab(val tabName: String)

@Composable
fun MainAdaptiveShell(
    windowWidthSizeClass: WindowWidthSizeClass,
    sessionVm: MainSessionViewModel,
    chatDetailVm: ChatDetailViewModel,
    callManager: WebRtcCallManager,
    prefs: PreferencesManager,
    initialInviteCode: String?,
    onInviteConsumed: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val publicProfileState by sessionVm.publicProfileState.collectAsStateWithLifecycle()
    val userPrivateState by sessionVm.userPrivateState.collectAsStateWithLifecycle()
    val discoverableState by sessionVm.discoverableUsersState.collectAsStateWithLifecycle()
    val contactsState by sessionVm.contactsState.collectAsStateWithLifecycle()
    val blockedState by sessionVm.blockedUsersState.collectAsStateWithLifecycle()
    val chatsState by sessionVm.chatsState.collectAsStateWithLifecycle()
    val communitiesState by sessionVm.communitiesState.collectAsStateWithLifecycle()
    val statusesState by sessionVm.statusesState.collectAsStateWithLifecycle()
    val callsState by sessionVm.callsState.collectAsStateWithLifecycle()

    val themeMode by sessionVm.themeMode.collectAsStateWithLifecycle()
    val wallpaperId by sessionVm.wallpaperId.collectAsStateWithLifecycle()
    val appLockEnabled by sessionVm.appLockEnabled.collectAsStateWithLifecycle()
    val selectedChatId by sessionVm.selectedChatId.collectAsStateWithLifecycle()
    val snackbarMessage by sessionVm.snackbarMessage.collectAsStateWithLifecycle()
    val isBusy by sessionVm.isBusy.collectAsStateWithLifecycle()
    val exportedBackupJson by sessionVm.exportedBackupJson.collectAsStateWithLifecycle()

    val activeCallState by callManager.uiState.collectAsStateWithLifecycle()
    val localVideoTrack by callManager.localTrackState.collectAsStateWithLifecycle()
    val remoteVideoTrack by callManager.remoteTrackState.collectAsStateWithLifecycle()

    val currentProfile = (publicProfileState as? UiState.Success)?.data
    val userPrivate = (userPrivateState as? UiState.Success)?.data
    val discoverableUsers = (discoverableState as? UiState.Success)?.data.orEmpty()
    val contacts = (contactsState as? UiState.Success)?.data.orEmpty()
    val blockedUsers = (blockedState as? UiState.Success)?.data.orEmpty()
    val chats = (chatsState as? UiState.Success)?.data.orEmpty()
    val communities = (communitiesState as? UiState.Success)?.data.orEmpty()
    val statuses = (statusesState as? UiState.Success)?.data.orEmpty()
    val calls = (callsState as? UiState.Success)?.data.orEmpty()

    val blockedUids = remember(blockedUsers) { blockedUsers.map { it.blockedUid }.toSet() }
    val nonBlockedUsers = remember(discoverableUsers, blockedUids) {
        discoverableUsers.filter { it.userId !in blockedUids }
    }
    val usersById = remember(discoverableUsers, currentProfile) {
        buildMap {
            discoverableUsers.forEach { put(it.userId, it) }
            currentProfile?.let { put(it.userId, it) }
        }
    }

    val latestStateError = remember(
        userPrivateState, discoverableState, contactsState, blockedState,
        chatsState, communitiesState, statusesState, callsState
    ) {
        listOf(
            userPrivateState, discoverableState, contactsState, blockedState,
            chatsState, communitiesState, statusesState, callsState
        ).firstNotNullOfOrNull { (it as? UiState.Error)?.message }
    }
    var lastShownStateError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(latestStateError) {
        if (!latestStateError.isNullOrBlank() && latestStateError != lastShownStateError) {
            lastShownStateError = latestStateError
            snackbarHostState.showSnackbar(latestStateError)
        } else if (latestStateError == null) {
            lastShownStateError = null
        }
    }

    var currentTab by remember { mutableStateOf(MainTab.CHATS) }
    var showNewChatDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var createGroupCommunityId by remember { mutableStateOf<String?>(null) }

    // Pending call action waiting for runtime permissions
    var pendingCallAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val callPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micOk) {
            pendingCallAction?.invoke()
        } else {
            sessionVm.showMessage("Microphone permission is required for calls")
        }
        pendingCallAction = null
    }

    fun launchWithCallPermissions(needsCamera: Boolean, action: () -> Unit) {
        val required = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (needsCamera) add(Manifest.permission.CAMERA)
        }
        val missing = required.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            action()
        } else {
            pendingCallAction = action
            callPermLauncher.launch(missing.toTypedArray())
        }
    }

    LaunchedEffect(snackbarMessage) {
        if (!snackbarMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(snackbarMessage!!)
            sessionVm.consumeSnackbar()
        }
    }

    LaunchedEffect(initialInviteCode) {
        if (!initialInviteCode.isNullOrBlank()) {
            sessionVm.joinGroupByInvite(initialInviteCode) { chatId ->
                currentTab = MainTab.CHATS
                sessionVm.selectChat(chatId)
            }
            onInviteConsumed()
        }
    }

    // Track last notified incoming call ID and unread message timestamps to emit local notifications cleanly
    var lastNotifiedCallId by remember { mutableStateOf<String?>(null) }
    val incomingRingingCall: CallSession? = remember(calls, sessionVm.currentUserId, activeCallState.callSession) {
        if (activeCallState.callSession != null) null
        else calls.firstOrNull {
            it.status == "ringing" && it.callerId != sessionVm.currentUserId
        }
    }

    LaunchedEffect(incomingRingingCall?.id) {
        val c = incomingRingingCall
        if (c != null && c.id != lastNotifiedCallId) {
            lastNotifiedCallId = c.id
            NotificationHelper.showNotification(
                context = context,
                channelId = NotificationHelper.CHANNEL_CALLS,
                notificationId = c.id.hashCode(),
                title = "Incoming ${if (c.callType == "video") "Video" else "Voice"} Call",
                body = "${c.callerName} is calling you on MS Messenger"
            )
        }
    }

    var knownUnreadMap by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    LaunchedEffect(chats, selectedChatId) {
        val nextMap = chats.associate { it.id to (it.unreadCounts[sessionVm.currentUserId] ?: 0L) }
        chats.forEach { chat ->
            val prev = knownUnreadMap[chat.id] ?: 0L
            val cur = nextMap[chat.id] ?: 0L
            val isMuted = sessionVm.currentUserId in chat.mutedByUids
            if (cur > prev && chat.id != selectedChatId && !isMuted && knownUnreadMap.isNotEmpty()) {
                val peer = chat.participantUids.firstOrNull { it != sessionVm.currentUserId }?.let { usersById[it] }
                val title = if (chat.type == "group") chat.title else (peer?.displayName ?: "New Message")
                NotificationHelper.showNotification(
                    context = context,
                    channelId = NotificationHelper.CHANNEL_MESSAGES,
                    notificationId = chat.id.hashCode(),
                    title = title,
                    body = chat.lastMessageText ?: "Sent a message"
                )
            }
        }
        knownUnreadMap = nextMap
    }

    val totalUnreadChats = remember(chats, sessionVm.currentUserId) {
        chats.count { (it.unreadCounts[sessionVm.currentUserId] ?: 0L) > 0L }
    }

    val isExpanded = windowWidthSizeClass != WindowWidthSizeClass.Compact
    val showCompactChatDetail = !isExpanded && currentTab == MainTab.CHATS && selectedChatId != null

    val startCallForChat: (Chat, String, String?, Boolean) -> Unit = { chat, peerTitle, peerAvatar, isVideo ->
        launchWithCallPermissions(needsCamera = isVideo) {
            callManager.startOutgoingCall(
                currentUserId = sessionVm.currentUserId,
                currentUserName = currentProfile?.displayName ?: "MS User",
                currentUserAvatar = currentProfile?.avatarUrl,
                userPrivate = userPrivate,
                chatId = chat.id,
                participantUids = chat.participantUids,
                peerDisplayName = peerTitle,
                peerAvatarUrl = peerAvatar,
                isVideo = isVideo,
                isGroupCall = chat.type == "group"
            )
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!isExpanded && !showCompactChatDetail) {
                NavigationBar {
                    MainTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                if (tab == MainTab.CHATS && totalUnreadChats > 0) {
                                    BadgedBox(badge = { Badge { Text(totalUnreadChats.toString()) } }) {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    }
                                } else {
                                    Icon(
                                        if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                }
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isExpanded) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                    MainTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                if (tab == MainTab.CHATS && totalUnreadChats > 0) {
                                    BadgedBox(badge = { Badge { Text(totalUnreadChats.toString()) } }) {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    }
                                } else {
                                    Icon(
                                        if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                }
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when (currentTab) {
                    MainTab.CHATS -> {
                        if (isExpanded) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.width(360.dp).fillMaxHeight()) {
                                    ChatsListScreen(
                                        currentUserId = sessionVm.currentUserId,
                                        chats = chats,
                                        usersById = usersById,
                                        selectedChatId = selectedChatId,
                                        onSelectChat = { sessionVm.selectChat(it) },
                                        onOpenNewChat = { showNewChatDialog = true },
                                        onToggleChatFlag = { chat, flag -> sessionVm.toggleChatFlag(chat, flag) }
                                    )
                                }
                                VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    if (selectedChatId != null) {
                                        ChatDetailScreen(
                                            chatId = selectedChatId!!,
                                            currentUserId = sessionVm.currentUserId,
                                            currentUserName = currentProfile?.displayName ?: "MS User",
                                            wallpaperId = wallpaperId,
                                            sendReadReceipts = userPrivate?.readReceiptsEnabled ?: true,
                                            allChats = chats,
                                            usersById = usersById,
                                            discoverableUsers = nonBlockedUsers,
                                            blockedUids = blockedUids,
                                            viewModel = chatDetailVm,
                                            showBackButton = false,
                                            onBack = { sessionVm.selectChat(null) },
                                            onStartVoiceCall = { c, title, avatar -> startCallForChat(c, title, avatar, false) },
                                            onStartVideoCall = { c, title, avatar -> startCallForChat(c, title, avatar, true) },
                                            onBlockToggle = { uid, name, shouldBlock, reason ->
                                                if (shouldBlock) sessionVm.blockUser(uid, name, reason)
                                                else sessionVm.unblockUser(uid)
                                            },
                                            onReportUser = { uid, reason, details ->
                                                sessionVm.reportUser(uid, reason, details)
                                            },
                                            onOpenContactChat = { pub ->
                                                sessionVm.startDirectChat(pub) { id -> sessionVm.selectChat(id) }
                                            },
                                            onNotifyToast = { sessionVm.showMessage(it) }
                                        )
                                    } else {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            EmptyStateView(
                                                title = "Select a Conversation",
                                                subtitle = "Pick a chat from the left panel or start a new conversation."
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            if (selectedChatId != null) {
                                ChatDetailScreen(
                                    chatId = selectedChatId!!,
                                    currentUserId = sessionVm.currentUserId,
                                    currentUserName = currentProfile?.displayName ?: "MS User",
                                    wallpaperId = wallpaperId,
                                    sendReadReceipts = userPrivate?.readReceiptsEnabled ?: true,
                                    allChats = chats,
                                    usersById = usersById,
                                    discoverableUsers = nonBlockedUsers,
                                    blockedUids = blockedUids,
                                    viewModel = chatDetailVm,
                                    showBackButton = true,
                                    onBack = { sessionVm.selectChat(null) },
                                    onStartVoiceCall = { c, title, avatar -> startCallForChat(c, title, avatar, false) },
                                    onStartVideoCall = { c, title, avatar -> startCallForChat(c, title, avatar, true) },
                                    onBlockToggle = { uid, name, shouldBlock, reason ->
                                        if (shouldBlock) sessionVm.blockUser(uid, name, reason)
                                        else sessionVm.unblockUser(uid)
                                    },
                                    onReportUser = { uid, reason, details ->
                                        sessionVm.reportUser(uid, reason, details)
                                    },
                                    onOpenContactChat = { pub ->
                                        sessionVm.startDirectChat(pub) { id -> sessionVm.selectChat(id) }
                                    },
                                    onNotifyToast = { sessionVm.showMessage(it) }
                                )
                            } else {
                                ChatsListScreen(
                                    currentUserId = sessionVm.currentUserId,
                                    chats = chats,
                                    usersById = usersById,
                                    selectedChatId = null,
                                    onSelectChat = { sessionVm.selectChat(it) },
                                    onOpenNewChat = { showNewChatDialog = true },
                                    onToggleChatFlag = { chat, flag -> sessionVm.toggleChatFlag(chat, flag) }
                                )
                            }
                        }
                    }

                    MainTab.UPDATES -> {
                        UpdatesScreen(
                            currentUserId = sessionVm.currentUserId,
                            currentProfile = currentProfile,
                            statuses = statuses,
                            contacts = contacts,
                            isBusy = isBusy,
                            onPostStatus = { type, text, caption, uri, bgHex, privacy, audience ->
                                sessionVm.postStatus(
                                    context = context,
                                    ownerName = currentProfile?.displayName ?: "MS User",
                                    ownerAvatarUrl = currentProfile?.avatarUrl,
                                    type = type,
                                    text = text,
                                    caption = caption,
                                    mediaUri = uri,
                                    bgHex = bgHex,
                                    privacyMode = privacy,
                                    selectedAudienceUids = audience
                                )
                            },
                            onMarkViewed = { status ->
                                sessionVm.markStatusViewed(
                                    status = status,
                                    viewerName = currentProfile?.displayName ?: "MS User",
                                    viewerAvatarUrl = currentProfile?.avatarUrl
                                )
                            },
                            onObserveStatusViews = { statusId -> sessionVm.observeStatusViews(statusId) },
                            onDeleteStatus = { statusId -> sessionVm.deleteStatus(statusId) },
                            onToggleMuteContact = { uid, muted -> sessionVm.toggleMuteStatusContact(uid, muted) }
                        )
                    }

                    MainTab.COMMUNITIES -> {
                        CommunitiesScreen(
                            currentUserId = sessionVm.currentUserId,
                            communities = communities,
                            allChats = chats,
                            discoverableUsers = nonBlockedUsers,
                            onCreateCommunity = { name, desc, members ->
                                sessionVm.createCommunity(name, desc, members)
                            },
                            onOpenChat = { chatId ->
                                sessionVm.selectChat(chatId)
                                currentTab = MainTab.CHATS
                            },
                            onLinkExistingGroup = { community, groupId ->
                                sessionVm.linkGroupToCommunity(community, groupId)
                            },
                            onCreateLinkedGroup = { communityId ->
                                createGroupCommunityId = communityId
                                showCreateGroupDialog = true
                            },
                            onLeaveCommunity = { community ->
                                sessionVm.leaveCommunity(community)
                            }
                        )
                    }

                    MainTab.CALLS -> {
                        CallsScreen(
                            currentUserId = sessionVm.currentUserId,
                            calls = calls,
                            usersById = usersById,
                            discoverableUsers = nonBlockedUsers,
                            chats = chats,
                            onStartUserCall = { peer, isVideo ->
                                launchWithCallPermissions(needsCamera = isVideo) {
                                    callManager.startOutgoingCall(
                                        currentUserId = sessionVm.currentUserId,
                                        currentUserName = currentProfile?.displayName ?: "MS User",
                                        currentUserAvatar = currentProfile?.avatarUrl,
                                        userPrivate = userPrivate,
                                        chatId = null,
                                        participantUids = listOf(peer.userId),
                                        peerDisplayName = peer.displayName,
                                        peerAvatarUrl = peer.avatarUrl,
                                        isVideo = isVideo,
                                        isGroupCall = false
                                    )
                                }
                            },
                            onStartGroupCall = { grp, isVideo ->
                                startCallForChat(grp, grp.title, grp.avatarUrl, isVideo)
                            },
                            onCallbackSession = { old ->
                                val isVideo = old.callType == "video"
                                val peerUid = old.participantUids.firstOrNull { it != sessionVm.currentUserId }
                                val peer = peerUid?.let { usersById[it] }
                                launchWithCallPermissions(needsCamera = isVideo) {
                                    callManager.startOutgoingCall(
                                        currentUserId = sessionVm.currentUserId,
                                        currentUserName = currentProfile?.displayName ?: "MS User",
                                        currentUserAvatar = currentProfile?.avatarUrl,
                                        userPrivate = userPrivate,
                                        chatId = old.chatId,
                                        participantUids = old.participantUids,
                                        peerDisplayName = if (old.groupCall) "Group Call" else (peer?.displayName ?: old.callerName),
                                        peerAvatarUrl = peer?.avatarUrl ?: old.callerAvatarUrl,
                                        isVideo = isVideo,
                                        isGroupCall = old.groupCall
                                    )
                                }
                            }
                        )
                    }

                    MainTab.SETTINGS -> {
                        SettingsScreen(
                            currentUserId = sessionVm.currentUserId,
                            currentProfile = currentProfile,
                            userPrivate = userPrivate,
                            blockedUsers = blockedUsers,
                            themeMode = themeMode,
                            wallpaperId = wallpaperId,
                            appLockEnabled = appLockEnabled,
                            exportedBackupJson = exportedBackupJson,
                            prefs = prefs,
                            onSaveProfile = { username, displayName, about, uri, existing ->
                                sessionVm.saveProfile(context, username, displayName, about, uri, existing)
                            },
                            onUpdateThemeAndWallpaper = { t, w -> sessionVm.updateThemeAndWallpaper(t, w) },
                            onUpdatePrivacy = { ls, ph, ab, disc, rr ->
                                sessionVm.updatePrivacy(ls, ph, ab, disc, rr)
                            },
                            onUpdateTwoStepPin = { enabled, pin -> sessionVm.updateTwoStepPin(enabled, pin) },
                            onUpdateNotificationsAndStorage = { s, ad, lang, tu, tuser, tpass ->
                                sessionVm.updateNotificationsAndStorage(s, ad, lang, tu, tuser, tpass)
                            },
                            onUnblockUser = { uid -> sessionVm.unblockUser(uid) },
                            onExportBackup = { sessionVm.exportChatBackup() },
                            onClearExportedBackup = { sessionVm.clearExportedBackup() },
                            onLogout = onLogout,
                            onDeleteAccount = {
                                sessionVm.deleteAccount(onDeleted = onLogout)
                            },
                            onNotifyToast = { sessionVm.showMessage(it) }
                        )
                    }
                }
            }
        }
    }

    if (showNewChatDialog) {
        NewChatDiscoveryDialog(
            discoverableUsers = discoverableUsers,
            contacts = contacts,
            blockedUids = blockedUids,
            onDismiss = { showNewChatDialog = false },
            onSelectUser = { user ->
                showNewChatDialog = false
                sessionVm.startDirectChat(user) { chatId ->
                    currentTab = MainTab.CHATS
                    sessionVm.selectChat(chatId)
                }
            },
            onOpenCreateGroup = {
                showNewChatDialog = false
                createGroupCommunityId = null
                showCreateGroupDialog = true
            },
            onJoinGroupByCode = { code ->
                showNewChatDialog = false
                sessionVm.joinGroupByInvite(code) { chatId ->
                    currentTab = MainTab.CHATS
                    sessionVm.selectChat(chatId)
                }
            },
            onSyncDeviceContacts = { deviceList ->
                sessionVm.syncDeviceContacts(deviceList)
            }
        )
    }

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            discoverableUsers = nonBlockedUsers,
            onDismiss = {
                showCreateGroupDialog = false
                createGroupCommunityId = null
            },
            onCreateGroup = { title, desc, memberUids, avatarUri ->
                val targetCommunity = createGroupCommunityId
                showCreateGroupDialog = false
                createGroupCommunityId = null
                sessionVm.createGroup(
                    context = context,
                    title = title,
                    description = desc,
                    memberUids = memberUids,
                    avatarUri = avatarUri,
                    communityId = targetCommunity
                ) { chatId ->
                    if (targetCommunity != null) {
                        communities.firstOrNull { it.id == targetCommunity }?.let { comm ->
                            sessionVm.linkGroupToCommunity(comm, chatId)
                        }
                    }
                    currentTab = MainTab.CHATS
                    sessionVm.selectChat(chatId)
                }
            }
        )
    }

    if (incomingRingingCall != null) {
        IncomingCallDialog(
            call = incomingRingingCall,
            onAccept = {
                launchWithCallPermissions(needsCamera = incomingRingingCall.callType == "video") {
                    callManager.answerIncomingCall(
                        session = incomingRingingCall,
                        currentUserId = sessionVm.currentUserId,
                        userPrivate = userPrivate
                    )
                }
            },
            onDecline = {
                callManager.declineCall(incomingRingingCall.id)
            }
        )
    }

    if (activeCallState.callSession != null) {
        ActiveCallScreen(
            state = activeCallState,
            eglBaseProvider = { callManager.getOrCreateEglBase() },
            localTrack = localVideoTrack,
            remoteTrack = remoteVideoTrack,
            onToggleMute = { callManager.toggleMute() },
            onToggleSpeaker = { callManager.toggleSpeaker() },
            onToggleCamera = { callManager.toggleCamera() },
            onSwitchCamera = { callManager.switchCamera() },
            onEndCall = { callManager.endCall() }
        )
    }
}
