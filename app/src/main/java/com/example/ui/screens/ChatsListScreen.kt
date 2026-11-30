package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Chat
import com.example.data.PublicUser
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MessageDeliveryTicks
import com.example.ui.components.formatTimestamp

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
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (isSearching) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search chats or messages…") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text("MS Messenger", style = MaterialTheme.typography.titleLarge)
                    }
                },
                actions = {
                    IconButton(onClick = {
                        isSearching = !isSearching
                        if (!isSearching) searchQuery = ""
                    }) {
                        Icon(
                            imageVector = if (isSearching) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = "Search chats"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenNewChat,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChatFilter.entries.forEach { filter ->
                    val label = if (filter == ChatFilter.ARCHIVED && archivedCount > 0) {
                        "${filter.label} ($archivedCount)"
                    } else filter.label
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = { Text(label) }
                    )
                }
            }

            if (filteredChats.isEmpty()) {
                EmptyStateView(
                    title = if (activeFilter == ChatFilter.ARCHIVED) "No archived chats" else "Start a conversation",
                    subtitle = "Find registered MS Messenger users by @username or email, or create a group.",
                    modifier = Modifier.weight(1f)
                ) {
                    if (activeFilter != ChatFilter.ARCHIVED) {
                        Button(onClick = onOpenNewChat) {
                            Text("Find Contacts & Start Chat")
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
                        ChatListRow(
                            chat = chat,
                            currentUserId = currentUserId,
                            peer = peer,
                            isSelected = isSelected,
                            onClick = { onSelectChat(chat.id) },
                            onTogglePin = { onToggleChatFlag(chat, "pin") },
                            onToggleArchive = { onToggleChatFlag(chat, "archive") },
                            onToggleMute = { onToggleChatFlag(chat, "mute") }
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                            modifier = Modifier.padding(start = 80.dp, end = 16.dp)
                        )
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
    isSelected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onToggleMute: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val isGroup = chat.type == "group"
    val displayTitle = if (isGroup) chat.title.ifBlank { "Group" } else (peer?.displayName ?: "MS User")
    val avatarUrl = if (isGroup) chat.avatarUrl else {
        if (peer?.privacyPhoto == "nobody") null else peer?.avatarUrl
    }
    val isOnline = !isGroup && peer?.online == true && peer.privacyLastSeen != "nobody"
    val unreadCount = chat.unreadCounts[currentUserId] ?: 0L
    val isPinned = currentUserId in chat.pinnedByUids
    val isArchived = currentUserId in chat.archivedByUids
    val isMuted = currentUserId in chat.mutedByUids
    val someoneTyping = chat.typingUids.any { it != currentUserId }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                else MaterialTheme.colorScheme.surface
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
                        color = if (unreadCount > 0) MaterialTheme.colorScheme.primary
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
                        color = if (someoneTyping) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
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
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .size(16.dp)
                        )
                    }
                    if (unreadCount > 0L) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                color = MaterialTheme.colorScheme.onPrimary,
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
