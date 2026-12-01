package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Chat
import com.example.data.PublicUser
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MessageDeliveryTicks
import com.example.ui.components.OrbitalAnimatedLogo
import com.example.ui.components.formatTimestamp
import com.example.ui.components.isUserTrulyOnline
import com.example.ui.components.rememberTickerMillis
import com.example.ui.theme.LocalMessengerColors

enum class ChatFilter(val label: String) {
    ALL("All"),
    UNREAD("Unread"),
    GROUPS("Groups"),
    ARCHIVED("Archived")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsListScreen(
    currentUserId: String,
    chats: List<Chat>,
    usersById: Map<String, PublicUser>,
    selectedChatId: String?,
    onSelectChat: (String) -> Unit,
    onOpenNewChat: () -> Unit,
    onToggleChatFlag: (Chat, String) -> Unit
) {
    val messengerColors = LocalMessengerColors.current
    val nowMillis = rememberTickerMillis()
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(ChatFilter.ALL) }

    val filteredChats = remember(chats, searchQuery, activeFilter, currentUserId, usersById) {
        chats.filter { chat ->
            val isArchived = currentUserId in chat.archivedByUids
            val matchesFilter = when (activeFilter) {
                ChatFilter.ALL -> !isArchived
                ChatFilter.UNREAD -> !isArchived && (chat.unreadCounts[currentUserId] ?: 0L) > 0L
                ChatFilter.GROUPS -> !isArchived && chat.type == "group"
                ChatFilter.ARCHIVED -> isArchived
            }
            if (!matchesFilter) return@filter false
            if (searchQuery.isBlank()) return@filter true

            val peerUid = chat.participantUids.firstOrNull { it != currentUserId }
            val peer = peerUid?.let { usersById[it] }
            val title = if (chat.type == "group") chat.title else (peer?.displayName ?: "Direct Chat")
            title.contains(searchQuery, ignoreCase = true) ||
                (chat.lastMessageText?.contains(searchQuery, ignoreCase = true) == true)
        }
    }

    val archivedCount = remember(chats, currentUserId) {
        chats.count { currentUserId in it.archivedByUids }
    }
    val unreadChatsCount = remember(chats, currentUserId) {
        chats.count { currentUserId !in it.archivedByUids && (it.unreadCounts[currentUserId] ?: 0L) > 0L }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OrbitalAnimatedLogo(size = 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "MS Messenger",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (messengerColors.isDark) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = messengerColors.chatHeaderBg
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenNewChat,
                shape = RoundedCornerShape(16.dp),
                containerColor = messengerColors.accentGreen,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_chat_fab")
            ) {
                Icon(Icons.Filled.AddComment, contentDescription = "New chat")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // WhatsApp-style integrated rounded pill search bar
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Search chats",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search chats or messages…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    AnimatedVisibility(
                        visible = searchQuery.isNotEmpty(),
                        enter = fadeIn(tween(150)) + scaleIn(tween(150)),
                        exit = fadeOut(tween(150)) + scaleOut(tween(150))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { searchQuery = "" }
                        )
                    }
                }
            }

            // WhatsApp-style rounded filter pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChatFilter.entries.forEach { filter ->
                    val label = when {
                        filter == ChatFilter.UNREAD && unreadChatsCount > 0 -> "${filter.label} $unreadChatsCount"
                        filter == ChatFilter.ARCHIVED && archivedCount > 0 -> "${filter.label} ($archivedCount)"
                        else -> filter.label
                    }
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        shape = RoundedCornerShape(20.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            AnimatedContent(
                targetState = filteredChats.isEmpty(),
                transitionSpec = {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                },
                modifier = Modifier.weight(1f),
                label = "chats_list_content"
            ) { isEmpty ->
                if (isEmpty) {
                    EmptyStateView(
                        title = if (activeFilter == ChatFilter.ARCHIVED) "No archived chats" else "Start a conversation",
                        subtitle = "Tap the green button below and search by @username or Gmail to message someone.",
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (activeFilter != ChatFilter.ARCHIVED) {
                            Button(onClick = onOpenNewChat) {
                                Text("Search by @username or Gmail")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 88.dp)
                    ) {
                        items(filteredChats, key = { it.id }) { chat ->
                            val peerUid = chat.participantUids.firstOrNull { it != currentUserId }
                            val peer = peerUid?.let { usersById[it] }
                            val isSelected = chat.id == selectedChatId
                            Column(modifier = Modifier.animateItem()) {
                                ChatListRow(
                                    chat = chat,
                                    currentUserId = currentUserId,
                                    peer = peer,
                                    nowMillis = nowMillis,
                                    isSelected = isSelected,
                                    onClick = { onSelectChat(chat.id) },
                                    onTogglePin = { onToggleChatFlag(chat, "pin") },
                                    onToggleArchive = { onToggleChatFlag(chat, "archive") },
                                    onToggleMute = { onToggleChatFlag(chat, "mute") }
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f),
                                    modifier = Modifier.padding(start = 82.dp, end = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatListRow(
    chat: Chat,
    currentUserId: String,
    peer: PublicUser?,
    nowMillis: Long,
    isSelected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onToggleMute: () -> Unit
) {
    val messengerColors = LocalMessengerColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    val isGroup = chat.type == "group"
    val displayTitle = if (isGroup) chat.title.ifBlank { "Group" } else (peer?.displayName ?: "MS User")
    val avatarUrl = if (isGroup) chat.avatarUrl else {
        if (peer?.privacyPhoto == "nobody") null else peer?.avatarUrl
    }
    val isOnline = !isGroup && isUserTrulyOnline(peer, nowMillis)
    val unreadCount = chat.unreadCounts[currentUserId] ?: 0L
    val isPinned = currentUserId in chat.pinnedByUids
    val isArchived = currentUserId in chat.archivedByUids
    val isMuted = currentUserId in chat.mutedByUids
    val someoneTyping = chat.typingUids.any { it != currentUserId }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                else MaterialTheme.colorScheme.background
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = { menuExpanded = true }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarCircle(
                name = displayTitle,
                avatarUrl = avatarUrl,
                size = 52.dp,
                isOnline = isOnline,
                isGroup = isGroup
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (unreadCount > 0) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatTimestamp(chat.lastMessageAt ?: chat.updatedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (unreadCount > 0) messengerColors.accentGreen
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (chat.lastMessageSenderId == currentUserId && !someoneTyping) {
                        MessageDeliveryTicks(
                            isRead = unreadCount == 0L,
                            isDelivered = true,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                    Text(
                        text = if (someoneTyping) "typing…" else (chat.lastMessageText ?: "Tap to send a message"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (someoneTyping) messengerColors.accentGreen
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (someoneTyping) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isMuted) {
                        Icon(
                            Icons.Filled.NotificationsOff,
                            contentDescription = "Muted",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .size(16.dp)
                        )
                    }
                    if (isPinned) {
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .size(16.dp)
                        )
                    }
                    if (unreadCount > 0L) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = CircleShape,
                            color = messengerColors.accentGreen
                        ) {
                            Text(
                                text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            DropdownMenuItem(
                text = { Text(if (isPinned) "Unpin chat" else "Pin chat") },
                leadingIcon = { Icon(Icons.Filled.PushPin, contentDescription = null) },
                onClick = {
                    menuExpanded = false
                    onTogglePin()
                }
            )
            DropdownMenuItem(
                text = { Text(if (isMuted) "Unmute notifications" else "Mute notifications") },
                leadingIcon = { Icon(Icons.Filled.NotificationsOff, contentDescription = null) },
                onClick = {
                    menuExpanded = false
                    onToggleMute()
                }
            )
            DropdownMenuItem(
                text = { Text(if (isArchived) "Unarchive chat" else "Archive chat") },
                leadingIcon = { Icon(Icons.Filled.Archive, contentDescription = null) },
                onClick = {
                    menuExpanded = false
                    onToggleArchive()
                }
            )
        }
    }
}
