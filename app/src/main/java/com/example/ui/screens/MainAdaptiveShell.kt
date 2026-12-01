package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.call.WebRtcCallManager
import com.example.data.CallSession
import com.example.data.Chat
import com.example.data.PreferencesManager
import com.example.data.PublicUser
import com.example.data.UiState
import com.example.notifications.BackgroundPermissionHelper
import com.example.notifications.IncomingAlertCoordinator
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OrbitalAnimatedLogo
import com.example.ui.theme.LocalMessengerColors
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
    val alwaysOnBackground by sessionVm.alwaysOnBackground.collectAsStateWithLifecycle()
    val callRingtoneEnabled by sessionVm.callRingtoneEnabled.collectAsStateWithLifecycle()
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

    var hasNotifPerm by remember {
        mutableStateOf(BackgroundPermissionHelper.hasNotificationPermission(context))
    }
    var ignoringBatteryOpt by remember {
        mutableStateOf(BackgroundPermissionHelper.isIgnoringBatteryOptimizations(context))
    }
    var setupBannerDismissed by rememberSaveable { mutableStateOf(false) }
    var autoAskedNotif by rememberSaveable { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted || BackgroundPermissionHelper.hasNotificationPermission(context)
        if (granted && alwaysOnBackground) {
            BackgroundPermissionHelper.syncBackgroundServiceState(context, enabled = true, isSignedIn = true)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, alwaysOnBackground) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = BackgroundPermissionHelper.hasNotificationPermission(context)
                ignoringBatteryOpt = BackgroundPermissionHelper.isIgnoringBatteryOptimizations(context)
                BackgroundPermissionHelper.syncBackgroundServiceState(
                    context = context,
                    enabled = alwaysOnBackground,
                    isSignedIn = true
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(alwaysOnBackground, hasNotifPerm) {
        BackgroundPermissionHelper.syncBackgroundServiceState(
            context = context,
            enabled = alwaysOnBackground,
            isSignedIn = true
        )
    }

    LaunchedEffect(callRingtoneEnabled) {
        IncomingAlertCoordinator.setCallRingtoneEnabled(callRingtoneEnabled)
    }

    LaunchedEffect(Unit) {
        if (!autoAskedNotif && !hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            autoAskedNotif = true
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(currentTab, selectedChatId) {
        IncomingAlertCoordinator.setActiveChat(
            if (currentTab == MainTab.CHATS) selectedChatId else null
        )
    }

    // Track incoming calls and unread messages through the shared IncomingAlertCoordinator
    val incomingRingingCall: CallSession? = remember(calls, sessionVm.currentUserId, activeCallState.callSession) {
        if (activeCallState.callSession != null) null
        else calls.firstOrNull {
            it.status == "ringing" && it.callerId != sessionVm.currentUserId
        }
    }

    LaunchedEffect(calls, activeCallState.callSession) {
        IncomingAlertCoordinator.processCallsSnapshot(
            context = context,
            currentUserId = sessionVm.currentUserId,
            calls = calls,
            hasActiveCall = activeCallState.callSession != null
        )
    }

    LaunchedEffect(chats, usersById) {
        IncomingAlertCoordinator.processChatsSnapshot(
            context = context,
            currentUserId = sessionVm.currentUserId,
            chats = chats,
            usersById = usersById
        )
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
            AnimatedVisibility(
                visible = !isExpanded && !showCompactChatDetail,
                enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(180))
            ) {
                NavigationBar(
                    containerColor = LocalMessengerColors.current.chatHeaderBg
                ) {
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

            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                val needsBgPermissions = alwaysOnBackground && (!hasNotifPerm || !ignoringBatteryOpt) && !setupBannerDismissed
                AnimatedVisibility(visible = needsBgPermissions && !showCompactChatDetail) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (!hasNotifPerm) Icons.Filled.NotificationsActive else Icons.Filled.BatteryChargingFull,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.bg_setup_banner_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { setupBannerDismissed = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("dismiss_background_banner_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.bg_setup_later),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.bg_setup_banner_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    Button(
                                        onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("allow_notifications_banner_button")
                                    ) {
                                        Text(stringResource(R.string.bg_setup_allow_notifications))
                                    }
                                }
                                if (!ignoringBatteryOpt) {
                                    Button(
                                        onClick = {
                                            if (!BackgroundPermissionHelper.launchIgnoreBatteryOptimizations(context)) {
                                                sessionVm.showMessage("Open phone Settings → Battery → MS Messenger → Unrestricted")
                                            }
                                        },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("allow_battery_banner_button")
                                    ) {
                                        Text(stringResource(R.string.bg_setup_allow_battery))
                                    }
                                }
                            }
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = currentTab,
                    transitionSpec = {
                        val forward = targetState.ordinal >= initialState.ordinal
                        val enterOffset = if (forward) 1 else -1
                        (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 14 * enterOffset })
                            .togetherWith(
                                fadeOut(tween(180)) +
                                    slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 14 * enterOffset }
                            )
                    },
                    label = "main_tab_transition"
                ) { tab ->
                when (tab) {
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
                                    AnimatedContent(
                                        targetState = selectedChatId,
                                        transitionSpec = {
                                            (fadeIn(tween(220)) + scaleIn(initialScale = 0.98f, animationSpec = tween(220)))
                                                .togetherWith(fadeOut(tween(160)))
                                        },
                                        label = "expanded_chat_detail_transition"
                                    ) { activeChatId ->
                                        if (activeChatId != null) {
                                            ChatDetailScreen(
                                                chatId = activeChatId,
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
                                            Column(
                                                modifier = Modifier.fillMaxSize(),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                OrbitalAnimatedLogo(size = 84.dp)
                                                Spacer(Modifier.height(12.dp))
                                                EmptyStateView(
                                                    title = "Select a Conversation",
                                                    subtitle = "Pick a chat from the left panel or start a new conversation."
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            AnimatedContent(
                                targetState = selectedChatId,
                                transitionSpec = {
                                    if (targetState != null) {
                                        // Opening a conversation: WhatsApp-style push from right
                                        (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it } +
                                            fadeIn(tween(220)))
                                            .togetherWith(
                                                slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 4 } +
                                                    fadeOut(tween(180))
                                            )
                                    } else {
                                        // Returning to chats list: pop to right
                                        (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 4 } +
                                            fadeIn(tween(200)))
                                            .togetherWith(
                                                slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { it } +
                                                    fadeOut(tween(200))
                                            )
                                    }
                                },
                                label = "compact_chat_navigation"
                            ) { activeChatId ->
                                if (activeChatId != null) {
                                    ChatDetailScreen(
                                        chatId = activeChatId,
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
                            alwaysOnBackground = alwaysOnBackground,
                            callRingtoneEnabled = callRingtoneEnabled,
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
                            onToggleAlwaysOnBackground = { enabled ->
                                sessionVm.setAlwaysOnBackground(context, enabled)
                            },
                            onToggleCallRingtone = { enabled ->
                                sessionVm.setCallRingtoneEnabled(enabled)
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
            },
            onSearchRemoteUsers = { query ->
                sessionVm.searchUsers(query)
            }
        )
    }

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            discoverableUsers = nonBlockedUsers,
            contacts = contacts,
            blockedUids = blockedUids,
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
