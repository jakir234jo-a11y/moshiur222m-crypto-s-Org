package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Chat
import com.example.data.ChatMessage
import com.example.data.PublicUser
import com.example.data.UiState
import com.example.media.AudioPlayerHelper
import com.example.media.VoiceRecorderHelper
import com.example.ui.components.AvatarCircle
import com.example.ui.components.ChatWallpaperBackground
import com.example.ui.components.MediaViewerDialog
import com.example.ui.components.formatActiveStatusText
import com.example.ui.components.formatDuration
import com.example.ui.components.formatMessageDateSeparator
import com.example.ui.components.isUserTrulyOnline
import com.example.ui.components.rememberTickerMillis
import com.example.ui.theme.LocalMessengerColors
import com.example.ui.viewmodel.ChatDetailViewModel

private val EMOJI_GRID = listOf("😀", "😂", "❤️", "😍", "🔥", "👍", "🎉", "🙏", "😎", "🥳", "🤔", "😢", "✨", "🚀", "💯", "🤝")
private val STICKER_GRID = listOf("🧸", "🦊", "🐼", "🚀", "🌈", "💎", "🏆", "🎧")
private val GIF_CARDS = listOf("🎉 Celebration!", "🔥 On Fire!", "👏 Well Done!", "😂 Haha!", "💚 Love It!", "🚀 Shipped!")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    chatId: String,
    currentUserId: String,
    currentUserName: String,
    wallpaperId: String,
    sendReadReceipts: Boolean,
    allChats: List<Chat>,
    usersById: Map<String, PublicUser>,
    discoverableUsers: List<PublicUser>,
    blockedUids: Set<String>,
    viewModel: ChatDetailViewModel,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onStartVoiceCall: (Chat, String, String?) -> Unit,
    onStartVideoCall: (Chat, String, String?) -> Unit,
    onBlockToggle: (String, String, Boolean, String?) -> Unit,
    onReportUser: (String, String, String?) -> Unit,
    onOpenContactChat: (PublicUser) -> Unit,
    onNotifyToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(chatId) {
        viewModel.openChat(chatId)
    }

    if (showBackButton) {
        BackHandler(onBack = onBack)
    }

    val chat by viewModel.chatState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val replyingTo by viewModel.replyingTo.collectAsStateWithLifecycle()
    val editingMessage by viewModel.editingMessage.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()

    val voiceRecorder = remember { VoiceRecorderHelper(context) }
    val audioPlayer = remember { AudioPlayerHelper(context) }
    val recState by voiceRecorder.state.collectAsStateWithLifecycle()
    val playState by audioPlayer.state.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.discardRecording()
            audioPlayer.stop()
        }
    }

    var composerText by remember { mutableStateOf("") }
    var showEmojiDrawer by remember { mutableStateOf(false) }
    var emojiTab by remember { mutableStateOf("Emoji") }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showContactPickDialog by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var starredOnly by remember { mutableStateOf(false) }
    var forwardingMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var previewMedia by remember { mutableStateOf<Triple<String, String?, String?>?>(null) }

    LaunchedEffect(editingMessage) {
        if (editingMessage != null) {
            composerText = editingMessage!!.text
        }
    }

    LaunchedEffect(errorBanner) {
        if (!errorBanner.isNullOrBlank()) {
            onNotifyToast(errorBanner!!)
            viewModel.clearError()
        }
    }

    val visualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val c = chat
        if (uri != null && c != null) {
            viewModel.sendMediaFromUri(context, c, currentUserName, uri)
        }
    }

    val documentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val c = chat
        if (uri != null && c != null) {
            viewModel.sendMediaFromUri(context, c, currentUserName, uri, forcedType = "document")
        }
    }

    val audioFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val c = chat
        if (uri != null && c != null) {
            viewModel.sendMediaFromUri(context, c, currentUserName, uri, forcedType = "audio")
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceRecorder.startRecording(scope)
        } else {
            onNotifyToast("Microphone permission is required for voice messages")
        }
    }

    val locPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val c = chat
        if (granted && c != null) {
            viewModel.sendCurrentLocation(context, c, currentUserName)
        } else {
            onNotifyToast("Location permission is required to share location")
        }
    }

    val messengerColors = LocalMessengerColors.current
    val nowMillis = rememberTickerMillis()
    val activeChat = chat
    val isGroup = activeChat?.type == "group"
    val peerUid = activeChat?.participantUids?.firstOrNull { it != currentUserId }
    val peer = peerUid?.let { usersById[it] }
    val isPeerOnline = !isGroup && isUserTrulyOnline(peer, nowMillis)
    val headerTitle = if (isGroup) activeChat?.title.orEmpty().ifBlank { "Group" } else (peer?.displayName ?: "MS Chat")
    val headerAvatar = if (isGroup) activeChat?.avatarUrl else {
        if (peer?.privacyPhoto == "nobody") null else peer?.avatarUrl
    }
    val typingUsers = activeChat?.typingUids?.filter { it != currentUserId }.orEmpty()
    val headerSubtitle = when {
        typingUsers.isNotEmpty() -> "typing…"
        isGroup -> "${activeChat?.participantUids?.size ?: 0} members"
        else -> formatActiveStatusText(peer, nowMillis)
    }
    val isPeerBlocked = peerUid != null && peerUid in blockedUids

    val allMessages = (messagesState as? UiState.Success)?.data.orEmpty()
    val visibleMessages = remember(allMessages, searchQuery, starredOnly, currentUserId) {
        allMessages.filter { msg ->
            (!starredOnly || currentUserId in msg.starredByUids) &&
                (searchQuery.isBlank() || msg.text.contains(searchQuery, ignoreCase = true))
        }
    }

    LaunchedEffect(activeChat?.id, allMessages.size) {
        if (activeChat != null && allMessages.isNotEmpty()) {
            viewModel.markMessagesRead(activeChat, allMessages, sendReadReceipts)
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(visibleMessages.size) {
        if (visibleMessages.isNotEmpty()) {
            listState.animateScrollToItem(visibleMessages.lastIndex)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ChatWallpaperBackground(wallpaperId = wallpaperId)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
        ) {
            TopAppBar(
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to chats")
                        }
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = activeChat != null) { showInfoSheet = true }
                    ) {
                        AvatarCircle(
                            name = headerTitle,
                            avatarUrl = headerAvatar,
                            size = 40.dp,
                            isOnline = isPeerOnline,
                            isGroup = isGroup
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (headerSubtitle.isNotBlank()) {
                                Text(
                                    text = headerSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (typingUsers.isNotEmpty() || isPeerOnline) messengerColors.accentGreen
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (activeChat != null && !isPeerBlocked) {
                        IconButton(onClick = { onStartVideoCall(activeChat, headerTitle, headerAvatar) }) {
                            Icon(Icons.Filled.Videocam, contentDescription = "Video call")
                        }
                        IconButton(onClick = { onStartVoiceCall(activeChat, headerTitle, headerAvatar) }) {
                            Icon(Icons.Filled.Call, contentDescription = "Voice call")
                        }
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Chat options")
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (isGroup) "Group info" else "View contact") },
                                leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    if (activeChat != null) showInfoSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Search messages") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showSearchBar = !showSearchBar
                                    if (!showSearchBar) searchQuery = ""
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (starredOnly) "Show all messages" else "Starred messages") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Star,
                                        contentDescription = null,
                                        tint = if (starredOnly) messengerColors.starGold else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    starredOnly = !starredOnly
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = messengerColors.chatHeaderBg
                )
            )

            AnimatedVisibility(
                visible = starredOnly,
                enter = expandVertically(tween(200)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(160))
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Showing starred messages only",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        TextButton(onClick = { starredOnly = false }) {
                            Text("Show all")
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showSearchBar,
                enter = expandVertically(tween(200)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(160))
            ) {
                Surface(color = messengerColors.chatHeaderBg) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search messages in this chat…") },
                        trailingIcon = {
                            IconButton(onClick = { showSearchBar = false; searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Close search")
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            if (uploadProgress != null) {
                LinearProgressIndicator(
                    progress = { uploadProgress!! },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    itemsIndexed(visibleMessages, key = { _, m -> m.id }) { index, msg ->
                        val prevMsg = visibleMessages.getOrNull(index - 1)
                        val nextMsg = visibleMessages.getOrNull(index + 1)
                        val dateLabel = formatMessageDateSeparator(msg.createdAt, nowMillis)
                        val prevDateLabel = prevMsg?.let { formatMessageDateSeparator(it.createdAt, nowMillis) }
                        val nextDateLabel = nextMsg?.let { formatMessageDateSeparator(it.createdAt, nowMillis) }

                        val isFirstInCluster = prevMsg == null ||
                            prevMsg.senderId != msg.senderId ||
                            dateLabel != prevDateLabel
                        val isLastInCluster = nextMsg == null ||
                            nextMsg.senderId != msg.senderId ||
                            dateLabel != nextDateLabel

                        Column(modifier = Modifier.fillMaxWidth().animateItem()) {
                            if (dateLabel != prevDateLabel) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = messengerColors.dateChipBg.copy(alpha = 0.94f),
                                        shadowElevation = 0.5.dp
                                    ) {
                                        Text(
                                            text = dateLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            ChatMessageBubble(
                                message = msg,
                                currentUserId = currentUserId,
                                isGroup = isGroup,
                                isFirstInCluster = isFirstInCluster,
                                isLastInCluster = isLastInCluster,
                                audioPlaybackState = playState,
                                onToggleAudio = { id, url -> audioPlayer.togglePlay(id, url, scope) },
                                onCycleAudioSpeed = { audioPlayer.cycleSpeed() },
                                onOpenMedia = { url, mime, name -> previewMedia = Triple(url, mime, name) },
                                onReply = { viewModel.setReplyingTo(it) },
                                onForward = { forwardingMsg = it },
                                onCopy = { txt ->
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Message", txt))
                                    onNotifyToast("Copied to clipboard")
                                },
                                onEdit = { viewModel.setEditingMessage(it) },
                                onToggleStar = { viewModel.toggleStar(chatId, it) },
                                onToggleReaction = { m, emoji -> viewModel.toggleReaction(chatId, m, emoji) },
                                onDeleteForMe = { m -> activeChat?.let { viewModel.deleteForMe(it, m) } },
                                onDeleteForEveryone = { m -> viewModel.deleteForEveryone(chatId, m) },
                                onOpenContactChat = { uid ->
                                    usersById[uid]?.let { onOpenContactChat(it) }
                                }
                            )
                        }
                    }
                }
            }

            // @mention suggestions for group chats
            if (isGroup && activeChat != null && composerText.contains("@")) {
                val mentionToken = composerText.substringAfterLast("@").lowercase()
                val candidates = activeChat.participantUids
                    .filter { it != currentUserId }
                    .mapNotNull { usersById[it] }
                    .filter { mentionToken.isBlank() || it.username.contains(mentionToken) || it.displayName.contains(mentionToken, true) }
                if (candidates.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        candidates.forEach { member ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.clickable {
                                    val prefix = composerText.substringBeforeLast("@")
                                    composerText = "$prefix@${member.username} "
                                }
                            ) {
                                Text(
                                    text = "@${member.username}",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Reply / Edit banner
            val bannerMsg = editingMessage ?: replyingTo
            AnimatedVisibility(
                visible = bannerMsg != null,
                enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
            ) {
                if (bannerMsg != null) {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (editingMessage != null) "Editing message" else "Replying to ${bannerMsg.senderName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = bannerMsg.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = {
                                viewModel.setReplyingTo(null)
                                viewModel.setEditingMessage(null)
                                if (editingMessage != null) composerText = ""
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = "Cancel reply/edit")
                            }
                        }
                    }
                }
            }

            // Emoji / Sticker / GIF tray
            AnimatedVisibility(
                visible = showEmojiDrawer && activeChat != null,
                enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(160))
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            listOf("Emoji", "Stickers", "GIFs").forEach { tab ->
                                Text(
                                    text = tab,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (emojiTab == tab) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clickable { emojiTab = tab }
                                        .padding(vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            when (emojiTab) {
                                "Emoji" -> EMOJI_GRID.forEach { emoji ->
                                    Text(
                                        text = emoji,
                                        fontSize = 26.sp,
                                        modifier = Modifier.clickable { composerText += emoji }
                                    )
                                }
                                "Stickers" -> STICKER_GRID.forEach { sticker ->
                                    Text(
                                        text = sticker,
                                        fontSize = 36.sp,
                                        modifier = Modifier.clickable {
                                            activeChat?.let {
                                                viewModel.sendStickerOrGif(it, currentUserName, "sticker", sticker)
                                            }
                                            showEmojiDrawer = false
                                        }
                                    )
                                }
                                "GIFs" -> GIF_CARDS.forEach { gif ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.clickable {
                                            activeChat?.let {
                                                viewModel.sendStickerOrGif(it, currentUserName, "gif", gif)
                                            }
                                            showEmojiDrawer = false
                                        }
                                    ) {
                                        Text(
                                            text = gif,
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Composer / Blocked / Announcements-Only guard
            val canPost = activeChat != null && !isPeerBlocked &&
                (!activeChat.announcementsOnly || currentUserId in activeChat.adminUids)

            if (activeChat != null && !canPost) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isPeerBlocked) "You blocked this contact. Unblock in Chat Info to message."
                        else "Only group admins can send messages here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else if (recState.isRecording) {
                // Live Voice Recorder Bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { voiceRecorder.discardRecording() }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Discard voice note", tint = MaterialTheme.colorScheme.error)
                        }
                        Text(
                            text = formatDuration(recState.durationMs / 1000L),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(10.dp))
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            recState.amplitudes.takeLast(24).forEach { amp ->
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height((8 + amp * 22).dp)
                                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(44.dp)
                                .clickable {
                                    val result = voiceRecorder.stopRecording()
                                    if (result != null && activeChat != null) {
                                        viewModel.sendVoiceClip(activeChat, currentUserName, result.first, result.second)
                                    }
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send voice message", tint = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
            } else {
                // WhatsApp-style Floating Pill Composer over chat wallpaper
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = messengerColors.composerPillBg,
                        shadowElevation = 2.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            IconButton(
                                onClick = { showEmojiDrawer = !showEmojiDrawer },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    Icons.Filled.EmojiEmotions,
                                    contentDescription = "Emoji, stickers & GIFs",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (composerText.isEmpty()) {
                                    Text(
                                        text = "Message",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BasicTextField(
                                    value = composerText,
                                    onValueChange = {
                                        composerText = it
                                        viewModel.onComposerTextChanged(activeChat, it)
                                    },
                                    maxLines = 5,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("message_input")
                                )
                            }
                            IconButton(
                                onClick = { showAttachmentSheet = true },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    Icons.Filled.AttachFile,
                                    contentDescription = "Attach media",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (composerText.isEmpty()) {
                                IconButton(
                                    onClick = {
                                        visualMediaLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                        )
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.CameraAlt,
                                        contentDescription = "Send photo or video",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.width(6.dp))

                    AnimatedContent(
                        targetState = composerText.isNotBlank(),
                        transitionSpec = {
                            (scaleIn(tween(160)) + fadeIn(tween(160)))
                                .togetherWith(scaleOut(tween(140)) + fadeOut(tween(140)))
                        },
                        label = "send_mic_toggle"
                    ) { hasText ->
                        if (hasText) {
                            Surface(
                                shape = CircleShape,
                                color = messengerColors.accentGreen,
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = activeChat != null) {
                                        activeChat?.let {
                                            viewModel.sendTextOrEdit(it, currentUserName, composerText)
                                            composerText = ""
                                            showEmojiDrawer = false
                                        }
                                    }
                                    .testTag("send_message_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send message",
                                        tint = Color.White
                                    )
                                }
                            }
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = messengerColors.accentGreen,
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            voiceRecorder.startRecording(scope)
                                        } else {
                                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                    .testTag("record_voice_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.Mic,
                                        contentDescription = "Record voice message",
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAttachmentSheet && activeChat != null) {
        ModalBottomSheet(onDismissRequest = { showAttachmentSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Share Content", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Maximum file size: 100 MB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AttachmentTile(Icons.Filled.PhotoLibrary, "Photo / Video") {
                        showAttachmentSheet = false
                        visualMediaLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    }
                    AttachmentTile(Icons.Filled.Description, "Document / PDF") {
                        showAttachmentSheet = false
                        documentLauncher.launch(arrayOf("application/pdf", "*/*"))
                    }
                    AttachmentTile(Icons.Filled.AudioFile, "Audio File") {
                        showAttachmentSheet = false
                        audioFileLauncher.launch(arrayOf("audio/*"))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AttachmentTile(Icons.Filled.LocationOn, "Location") {
                        showAttachmentSheet = false
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            viewModel.sendCurrentLocation(context, activeChat, currentUserName)
                        } else {
                            locPermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        }
                    }
                    AttachmentTile(Icons.Filled.Contacts, "Contact Card") {
                        showAttachmentSheet = false
                        showContactPickDialog = true
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showContactPickDialog && activeChat != null) {
        var contactQuery by remember { mutableStateOf("") }
        val filteredContacts = remember(discoverableUsers, contactQuery) {
            filterUsersByUsernameOrGmail(discoverableUsers, contactQuery, emptySet())
        }
        AlertDialog(
            onDismissRequest = { showContactPickDialog = false },
            title = { Text("Share Contact Card") },
            text = {
                Column {
                    OutlinedTextField(
                        value = contactQuery,
                        onValueChange = { contactQuery = it },
                        placeholder = { Text("Search @username or Gmail…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    if (filteredContacts.isEmpty()) {
                        Text(
                            text = if (contactQuery.isBlank()) "Enter @username or Gmail to share a contact." else "No matching user found.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(modifier = Modifier.height(220.dp)) {
                            items(filteredContacts, key = { it.userId }) { user ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showContactPickDialog = false
                                            viewModel.sendContactCard(activeChat, currentUserName, user.displayName, user.userId)
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarCircle(name = user.displayName, avatarUrl = user.avatarUrl, size = 36.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Text("${user.displayName} (@${user.username})")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showContactPickDialog = false }) { Text("Close") }
            }
        )
    }

    if (forwardingMsg != null) {
        AlertDialog(
            onDismissRequest = { forwardingMsg = null },
            title = { Text("Forward Message To…") },
            text = {
                LazyColumn {
                    items(allChats, key = { it.id }) { targetChat ->
                        val tPeerUid = targetChat.participantUids.firstOrNull { it != currentUserId }
                        val tName = if (targetChat.type == "group") targetChat.title
                        else usersById[tPeerUid]?.displayName ?: "Direct Chat"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.forwardMessage(targetChat, currentUserName, forwardingMsg!!)
                                    forwardingMsg = null
                                    onNotifyToast("Forwarded to $tName")
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tName, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardingMsg = null }) { Text("Cancel") }
            }
        )
    }

    if (showInfoSheet && activeChat != null) {
        ChatInfoSheet(
            chat = activeChat,
            currentUserId = currentUserId,
            peer = peer,
            messages = allMessages,
            usersById = usersById,
            discoverableUsers = discoverableUsers,
            isBlocked = isPeerBlocked,
            onDismiss = { showInfoSheet = false },
            onBlockToggle = { block, reason ->
                if (peer != null) onBlockToggle(peer.userId, peer.displayName, block, reason)
            },
            onReportUser = { reason, details ->
                if (peer != null) onReportUser(peer.userId, reason, details)
            },
            onUpdateDisappearing = { secs ->
                viewModel.updateGroupSettings(activeChat.id, disappearingSeconds = secs)
            },
            onUpdateGroup = { title, desc, participants, admins, ann, inv ->
                viewModel.updateGroupSettings(
                    chatId = activeChat.id,
                    title = title,
                    description = desc,
                    participantUids = participants,
                    adminUids = admins,
                    announcementsOnly = ann,
                    inviteEnabled = inv
                )
            },
            onLeaveGroup = {
                showInfoSheet = false
                viewModel.leaveGroup(activeChat) { onBack() }
            },
            onDeleteGroup = {
                showInfoSheet = false
                viewModel.deleteGroup(activeChat.id) { onBack() }
            },
            onOpenMedia = { url, mime, name -> previewMedia = Triple(url, mime, name) }
        )
    }

    previewMedia?.let { (url, mime, name) ->
        MediaViewerDialog(
            mediaUrl = url,
            mimeType = mime,
            fileName = name,
            onDismiss = { previewMedia = null }
        )
    }
}

@Composable
private fun AttachmentTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
