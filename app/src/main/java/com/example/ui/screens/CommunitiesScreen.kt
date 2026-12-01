package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Chat
import com.example.data.Community
import com.example.data.PublicUser
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EmptyStateView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunitiesScreen(
    currentUserId: String,
    communities: List<Community>,
    allChats: List<Chat>,
    discoverableUsers: List<PublicUser>,
    onCreateCommunity: (name: String, description: String, memberUids: List<String>) -> Unit,
    onOpenChat: (String) -> Unit,
    onLinkExistingGroup: (Community, String) -> Unit,
    onCreateLinkedGroup: (communityId: String) -> Unit,
    onLeaveCommunity: (Community) -> Unit
) {
    var selectedCommunityId by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val selectedCommunity = remember(communities, selectedCommunityId) {
        communities.firstOrNull { it.id == selectedCommunityId }
    }

    if (selectedCommunity != null) {
        BackHandler { selectedCommunityId = null }
        CommunityDetailPane(
            currentUserId = currentUserId,
            community = selectedCommunity,
            allChats = allChats,
            onBack = { selectedCommunityId = null },
            onOpenChat = onOpenChat,
            onLinkExistingGroup = { groupId -> onLinkExistingGroup(selectedCommunity, groupId) },
            onCreateLinkedGroup = { onCreateLinkedGroup(selectedCommunity.id) },
            onLeaveCommunity = {
                onLeaveCommunity(selectedCommunity)
                selectedCommunityId = null
            }
        )
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Communities", style = MaterialTheme.typography.titleLarge) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("create_community_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Create community")
                }
            }
        ) { innerPadding ->
            if (communities.isEmpty()) {
                EmptyStateView(
                    title = "Bring Related Groups Together",
                    subtitle = "Create a Community with a dedicated announcement channel and linked topic groups.",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    Button(onClick = { showCreateDialog = true }) {
                        Text("Create Community")
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(communities, key = { it.id }) { community ->
                        val linkedCount = allChats.count {
                            it.id in community.linkedGroupIds || it.communityId == community.id
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedCommunityId = community.id }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.Groups,
                                        contentDescription = community.name,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(community.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${community.memberUids.size} members • $linkedCount channels & groups",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                            modifier = Modifier.padding(start = 82.dp, end = 16.dp)
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateCommunityDialog(
            discoverableUsers = discoverableUsers,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, desc, members ->
                showCreateDialog = false
                onCreateCommunity(name, desc, members)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommunityDetailPane(
    currentUserId: String,
    community: Community,
    allChats: List<Chat>,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    onLinkExistingGroup: (String) -> Unit,
    onCreateLinkedGroup: () -> Unit,
    onLeaveCommunity: () -> Unit
) {
    var showLinkDialog by remember { mutableStateOf(false) }
    var showLeaveConfirm by remember { mutableStateOf(false) }

    val announcementChat = remember(allChats, community) {
        allChats.firstOrNull { it.id == community.announcementChatId }
    }
    val linkedGroups = remember(allChats, community) {
        allChats.filter {
            it.type == "group" &&
                it.id != community.announcementChatId &&
                (it.id in community.linkedGroupIds || it.communityId == community.id)
        }
    }
    val linkableGroups = remember(allChats, community, linkedGroups) {
        val existingIds = linkedGroups.map { it.id }.toSet() + setOfNotNull(community.announcementChatId)
        allChats.filter { it.type == "group" && it.id !in existingIds }
    }
    val isAdmin = currentUserId in community.adminUids

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(community.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(community.name, style = MaterialTheme.typography.headlineSmall)
                        if (community.description.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                community.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "${community.memberUids.size} members • ${community.adminUids.size} admins",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (announcementChat != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenChat(announcementChat.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Campaign,
                                contentDescription = "Announcements",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Announcements", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    announcementChat.lastMessageText ?: "Admin broadcast channel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text("Groups in this Community", style = MaterialTheme.typography.titleMedium)
            }

            if (linkedGroups.isEmpty()) {
                item {
                    Text(
                        text = "No topic groups linked yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(linkedGroups, key = { it.id }) { group ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenChat(group.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarCircle(
                                name = group.title,
                                avatarUrl = group.avatarUrl,
                                size = 44.dp,
                                isGroup = true
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(group.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = group.lastMessageText ?: "${group.participantUids.size} members",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (isAdmin) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCreateLinkedGroup,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.GroupAdd, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("New Group")
                        }
                        OutlinedButton(
                            onClick = { showLinkDialog = true },
                            enabled = linkableGroups.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Link, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Link Existing")
                        }
                    }
                }
            }

            item {
                TextButton(
                    onClick = { showLeaveConfirm = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ExitToApp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Leave Community", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (showLinkDialog) {
        AlertDialog(
            onDismissRequest = { showLinkDialog = false },
            title = { Text("Link Existing Group") },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    items(linkableGroups, key = { it.id }) { grp ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showLinkDialog = false
                                    onLinkExistingGroup(grp.id)
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarCircle(name = grp.title, avatarUrl = grp.avatarUrl, size = 38.dp, isGroup = true)
                            Spacer(Modifier.width(10.dp))
                            Text(grp.title, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLinkDialog = false }) { Text("Close") }
            }
        )
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text("Leave ${community.name}?") },
            text = { Text("You will be removed from this community's member list.") },
            confirmButton = {
                Button(onClick = {
                    showLeaveConfirm = false
                    onLeaveCommunity()
                }) { Text("Leave") }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateCommunityDialog(
    discoverableUsers: List<PublicUser>,
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String, memberUids: List<String>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var memberQuery by remember { mutableStateOf("") }
    var selectedUids by remember { mutableStateOf(setOf<String>()) }

    val candidates = remember(discoverableUsers, memberQuery, selectedUids) {
        if (memberQuery.isBlank()) {
            discoverableUsers.filter { it.userId in selectedUids }
        } else {
            val searched = filterUsersByUsernameOrGmail(discoverableUsers, memberQuery, emptySet())
            val selected = discoverableUsers.filter { it.userId in selectedUids }
            (searched + selected).distinctBy { it.userId }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("New Community") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = { onCreate(name, description, selectedUids.toList()) },
                            enabled = name.isNotBlank()
                        ) { Text("Create") }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("Community Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(500) },
                    label = { Text("Description") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = memberQuery,
                    onValueChange = { memberQuery = it },
                    placeholder = { Text("Search @username or Gmail to add members…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text("Initial Members (${selectedUids.size})", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                if (candidates.isEmpty()) {
                    Text(
                        text = if (memberQuery.isBlank()) "Search @username or Gmail above to add members." else "No matching user found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(candidates, key = { it.userId }) { user ->
                            val checked = user.userId in selectedUids
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedUids = if (checked) selectedUids - user.userId else selectedUids + user.userId
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarCircle(name = user.displayName, avatarUrl = user.avatarUrl, size = 40.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(user.displayName, style = MaterialTheme.typography.bodyLarge)
                                    Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Checkbox(checked = checked, onCheckedChange = null)
                            }
                        }
                    }
                }
            }
        }
    }
}
