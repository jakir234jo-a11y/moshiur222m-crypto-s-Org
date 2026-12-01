package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.Chat
import com.example.data.ChatMessage
import com.example.data.PublicUser
import com.example.ui.components.AvatarCircle
import com.example.ui.components.formatActiveStatusText
import com.example.ui.components.isUserTrulyOnline
import com.example.ui.components.rememberTickerMillis
import com.example.ui.theme.LocalMessengerColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatInfoSheet(
    chat: Chat,
    currentUserId: String,
    peer: PublicUser?,
    messages: List<ChatMessage>,
    usersById: Map<String, PublicUser>,
    discoverableUsers: List<PublicUser>,
    isBlocked: Boolean,
    onDismiss: () -> Unit,
    onBlockToggle: (Boolean, String?) -> Unit,
    onReportUser: (String, String?) -> Unit,
    onUpdateDisappearing: (Long) -> Unit,
    onUpdateGroup: (title: String?, desc: String?, participants: List<String>?, admins: List<String>?, announcementsOnly: Boolean?, inviteEnabled: Boolean?) -> Unit,
    onLeaveGroup: () -> Unit,
    onDeleteGroup: () -> Unit,
    onOpenMedia: (String, String?, String?) -> Unit
) {
    val context = LocalContext.current
    val nowMillis = rememberTickerMillis()
    val messengerColors = LocalMessengerColors.current
    val isGroup = chat.type == "group"
    val isAdmin = currentUserId in chat.adminUids
    val mediaMessages = remember(messages) {
        messages.filter { !it.deletedForEveryone && !it.mediaUrl.isNullOrBlank() && (it.type == "image" || it.type == "video") }
    }

    var showReportDialog by remember { mutableStateOf(false) }
    var showAddMemberDialog by remember { mutableStateOf(false) }
    var editGroupTitle by remember(chat.title) { mutableStateOf(chat.title) }
    var editGroupDesc by remember(chat.description) { mutableStateOf(chat.description ?: "") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (isGroup) "Group Info" else "Contact Info") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val title = if (isGroup) chat.title else (peer?.displayName ?: "Contact")
                        val avatar = if (isGroup) chat.avatarUrl else peer?.avatarUrl
                        val peerOnline = !isGroup && isUserTrulyOnline(peer, nowMillis)
                        AvatarCircle(
                            name = title,
                            avatarUrl = avatar,
                            size = 88.dp,
                            isOnline = peerOnline,
                            isGroup = isGroup
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(title, style = MaterialTheme.typography.headlineMedium)
                        if (isGroup) {
                            Text(
                                "${chat.participantUids.size} participants",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!chat.description.isNullOrBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(chat.description, style = MaterialTheme.typography.bodyMedium)
                            }
                        } else if (peer != null) {
                            Text(
                                "@${peer.username}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val activeStatus = formatActiveStatusText(peer, nowMillis)
                            if (activeStatus.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = activeStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (peerOnline) messengerColors.accentGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (peer.privacyAbout != "nobody") {
                                Spacer(Modifier.height(6.dp))
                                Text(peer.about, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }

                if (mediaMessages.isNotEmpty()) {
                    item {
                        Text("Shared Media (${mediaMessages.size})", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(mediaMessages, key = { it.id }) { msg ->
                                AsyncImage(
                                    model = msg.mediaUrl,
                                    contentDescription = msg.mediaName ?: "Shared photo",
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            msg.mediaUrl?.let { onOpenMedia(it, msg.mediaMime, msg.mediaName) }
                                        },
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                }

                item {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text("Disappearing Messages", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0L to "Off", 86400L to "24h", 604800L to "7d", 7776000L to "90d").forEach { (secs, label) ->
                            FilterChip(
                                selected = chat.disappearingSeconds == secs,
                                onClick = { if (!isGroup || isAdmin) onUpdateDisappearing(secs) },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                if (isGroup) {
                    if (isAdmin) {
                        item {
                            HorizontalDivider()
                            Text("Group Settings", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = editGroupTitle,
                                onValueChange = { editGroupTitle = it },
                                label = { Text("Group Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = editGroupDesc,
                                onValueChange = { editGroupDesc = it },
                                label = { Text("Description") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { onUpdateGroup(editGroupTitle, editGroupDesc, null, null, null, null) }) {
                                Text("Save Group Details")
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Only Admins Can Message")
                                Switch(
                                    checked = chat.announcementsOnly,
                                    onCheckedChange = { onUpdateGroup(null, null, null, null, it, null) }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Invite Link Enabled")
                                Switch(
                                    checked = chat.inviteEnabled,
                                    onCheckedChange = { onUpdateGroup(null, null, null, null, null, it) }
                                )
                            }
                        }
                    }

                    if (chat.inviteEnabled && !chat.inviteCode.isNullOrBlank()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Group Invite Code", style = MaterialTheme.typography.labelMedium)
                                        Text(
                                            text = "${chat.inviteCode} (msmessenger://join/${chat.inviteCode})",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    IconButton(onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Invite", chat.inviteCode))
                                    }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy invite code")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Members (${chat.participantUids.size})", style = MaterialTheme.typography.titleMedium)
                            if (isAdmin) {
                                TextButton(onClick = { showAddMemberDialog = true }) {
                                    Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add")
                                }
                            }
                        }
                    }

                    items(chat.participantUids, key = { it }) { memberUid ->
                        val member = usersById[memberUid]
                        val memberIsAdmin = memberUid in chat.adminUids
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarCircle(
                                name = member?.displayName ?: memberUid.take(4),
                                avatarUrl = member?.avatarUrl,
                                size = 40.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (memberUid == currentUserId) "You" else (member?.displayName ?: memberUid.take(8)),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                if (memberIsAdmin) {
                                    Text("Admin", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            if (isAdmin && memberUid != currentUserId) {
                                TextButton(onClick = {
                                    val nextAdmins = if (memberIsAdmin) chat.adminUids - memberUid else chat.adminUids + memberUid
                                    onUpdateGroup(null, null, null, nextAdmins, null, null)
                                }) {
                                    Text(if (memberIsAdmin) "Demote" else "Make Admin")
                                }
                                TextButton(onClick = {
                                    onUpdateGroup(
                                        null, null,
                                        chat.participantUids - memberUid,
                                        chat.adminUids - memberUid,
                                        null, null
                                    )
                                }) {
                                    Text("Remove", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onLeaveGroup,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.ExitToApp, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Leave Group")
                        }
                        if (isAdmin) {
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = onDeleteGroup,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Delete Group")
                            }
                        }
                    }
                } else if (peer != null) {
                    item {
                        HorizontalDivider()
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onBlockToggle(!isBlocked, "Blocked from chat") },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Block, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (isBlocked) "Unblock ${peer.displayName}" else "Block ${peer.displayName}")
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showReportDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Flag, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Report ${peer.displayName}")
                        }
                    }
                }
            }
        }
    }

    if (showReportDialog) {
        var reason by remember { mutableStateOf("Spam") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report User") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") })
                    OutlinedTextField(value = details, onValueChange = { details = it }, label = { Text("Details (optional)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    showReportDialog = false
                    onReportUser(reason, details.ifBlank { null })
                }) { Text("Submit Report") }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddMemberDialog) {
        var memberQuery by remember { mutableStateOf("") }
        val nonMembers = remember(discoverableUsers, chat.participantUids) {
            discoverableUsers.filter { it.userId !in chat.participantUids }
        }
        val candidates = remember(nonMembers, memberQuery) {
            filterUsersByUsernameOrGmail(nonMembers, memberQuery, emptySet())
        }
        AlertDialog(
            onDismissRequest = { showAddMemberDialog = false },
            title = { Text("Add Member") },
            text = {
                Column {
                    OutlinedTextField(
                        value = memberQuery,
                        onValueChange = { memberQuery = it },
                        placeholder = { Text("Search @username or Gmail…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    if (candidates.isEmpty()) {
                        Text(
                            text = if (memberQuery.isBlank()) "Enter @username or Gmail to find someone to add." else "No matching user found.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(modifier = Modifier.height(220.dp)) {
                            items(candidates, key = { it.userId }) { user ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showAddMemberDialog = false
                                            onUpdateGroup(null, null, chat.participantUids + user.userId, null, null, null)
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
                TextButton(onClick = { showAddMemberDialog = false }) { Text("Close") }
            }
        )
    }
}
