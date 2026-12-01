package com.example.ui.screens

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.ContactEntry
import com.example.data.PublicUser
import com.example.data.sha256Hex
import com.example.media.DeviceContactItem
import com.example.media.DeviceHelpers
import com.example.ui.components.AvatarCircle
import com.example.ui.components.formatActiveStatusText
import com.example.ui.components.isUserTrulyOnline
import com.example.ui.components.rememberTickerMillis
import com.example.ui.theme.LocalMessengerColors
import kotlinx.coroutines.delay

internal fun filterUsersByUsernameOrGmail(
    candidates: List<PublicUser>,
    rawQuery: String,
    blockedUids: Set<String>
): List<PublicUser> {
    val trimmed = rawQuery.trim()
    if (trimmed.isBlank()) return emptyList()
    val looksLikeEmail = trimmed.contains("@") && !trimmed.startsWith("@") &&
        trimmed.substringAfter("@").contains(".")
    val emailHashQuery = if (looksLikeEmail) sha256Hex(trimmed) else null
    val usernameToken = trimmed.removePrefix("@").trim().lowercase()
    if (!looksLikeEmail && usernameToken.length < 2) return emptyList()

    return candidates.filter { user ->
        user.userId !in blockedUids && (
            (emailHashQuery != null && user.emailHash == emailHashQuery) ||
                (!looksLikeEmail && user.username.contains(usernameToken, ignoreCase = true))
            )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatDiscoveryDialog(
    discoverableUsers: List<PublicUser>,
    contacts: List<ContactEntry>,
    blockedUids: Set<String>,
    onDismiss: () -> Unit,
    onSelectUser: (PublicUser) -> Unit,
    onOpenCreateGroup: () -> Unit,
    onJoinGroupByCode: (String) -> Unit,
    onSyncDeviceContacts: (List<DeviceContactItem>) -> Unit,
    onSearchRemoteUsers: suspend (String) -> List<PublicUser> = { emptyList() }
) {
    val context = LocalContext.current
    val nowMillis = rememberTickerMillis()
    var query by remember { mutableStateOf("") }
    var showInviteDialog by remember { mutableStateOf(false) }
    var remoteMatches by remember { mutableStateOf<List<PublicUser>>(emptyList()) }
    var isSearchingRemote by remember { mutableStateOf(false) }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val deviceList = DeviceHelpers.readDeviceContacts(context)
            onSyncDeviceContacts(deviceList)
        }
    }

    LaunchedEffect(query) {
        val trimmed = query.trim()
        val looksLikeEmail = trimmed.contains("@") && !trimmed.startsWith("@") &&
            trimmed.substringAfter("@").contains(".")
        val usernameToken = trimmed.removePrefix("@").trim()
        if (trimmed.isBlank() || (!looksLikeEmail && usernameToken.length < 2)) {
            remoteMatches = emptyList()
            isSearchingRemote = false
            return@LaunchedEffect
        }
        isSearchingRemote = true
        delay(280L)
        remoteMatches = try {
            onSearchRemoteUsers(trimmed)
        } catch (_: Exception) {
            emptyList()
        }
        isSearchingRemote = false
    }

    val matchingUsers = remember(discoverableUsers, remoteMatches, query, blockedUids) {
        val localMatches = filterUsersByUsernameOrGmail(discoverableUsers, query, blockedUids)
        val combined = linkedMapOf<String, PublicUser>()
        localMatches.forEach { combined[it.userId] = it }
        remoteMatches.filter { it.userId !in blockedUids }.forEach { combined[it.userId] = it }
        combined.values.toList()
    }

    val trimmedQuery = query.trim()
    val hasActiveSearch = trimmedQuery.isNotEmpty()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("New Chat") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = LocalMessengerColors.current.chatHeaderBg
                    )
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Enter @username or Gmail address…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("user_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenCreateGroup,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New Group", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showInviteDialog = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Invite Code", maxLines = 1)
                    }
                }

                TextButton(
                    onClick = { contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS) },
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Icon(Icons.Filled.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sync Device Contacts (Matches Registered Emails)")
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                if (!hasActiveSearch) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.size(68.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.PersonSearch,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = "Search to Find People",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Type a user's @username or exact Gmail address above. Accounts only appear after you search.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Search Results",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (isSearchingRemote) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }
                        }

                        if (matchingUsers.isEmpty() && !isSearchingRemote) {
                            item {
                                Text(
                                    text = if (trimmedQuery.removePrefix("@").length < 2 && !trimmedQuery.contains(".")) {
                                        "Type at least 2 characters of a @username or enter a full Gmail address."
                                    } else {
                                        "No user found matching \"$trimmedQuery\"."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }
                        } else {
                            items(matchingUsers, key = { "u_${it.userId}" }) { user ->
                                UserDiscoveryRow(user = user, nowMillis = nowMillis) {
                                    onSelectUser(user)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInviteDialog) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = { Text("Join Group via Invite") },
            text = {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text("Invite Code") },
                    placeholder = { Text("e.g. A1B2C3D4E5") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showInviteDialog = false
                        onJoinGroupByCode(code)
                    },
                    enabled = code.isNotBlank()
                ) { Text("Join") }
            },
            dismissButton = {
                TextButton(onClick = { showInviteDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun UserDiscoveryRow(
    user: PublicUser,
    nowMillis: Long,
    onClick: () -> Unit
) {
    val messengerColors = LocalMessengerColors.current
    val isOnline = isUserTrulyOnline(user, nowMillis)
    val statusText = formatActiveStatusText(user, nowMillis)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AvatarCircle(
            name = user.displayName,
            avatarUrl = if (user.privacyPhoto == "nobody") null else user.avatarUrl,
            size = 48.dp,
            isOnline = isOnline
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = user.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (statusText.isNotBlank()) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOnline) messengerColors.accentGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = "@${user.username} • ${if (user.privacyAbout == "nobody") "MS Messenger" else user.about}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateGroupDialog(
    discoverableUsers: List<PublicUser>,
    contacts: List<ContactEntry> = emptyList(),
    blockedUids: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onCreateGroup: (title: String, description: String, memberUids: List<String>, avatarUri: Uri?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var memberQuery by remember { mutableStateOf("") }
    var selectedUids by remember { mutableStateOf(setOf<String>()) }
    var avatarUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) avatarUri = uri }

    val contactUids = remember(contacts) { contacts.map { it.contactUid }.toSet() }
    val visibleCandidates = remember(discoverableUsers, contactUids, memberQuery, blockedUids, selectedUids) {
        if (memberQuery.isBlank()) {
            discoverableUsers.filter { it.userId !in blockedUids && (it.userId in contactUids || it.userId in selectedUids) }
        } else {
            val searched = filterUsersByUsernameOrGmail(discoverableUsers, memberQuery, blockedUids)
            val selected = discoverableUsers.filter { it.userId in selectedUids && it.userId !in blockedUids }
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
                    title = { Text("Create New Group") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = { onCreateGroup(title, description, selectedUids.toList(), avatarUri) },
                            enabled = title.isNotBlank()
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .size(64.dp)
                            .clickable {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                    ) {
                        if (avatarUri != null) {
                            AsyncImage(
                                model = avatarUri,
                                contentDescription = "Group avatar",
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(
                                Icons.Filled.CameraAlt,
                                contentDescription = "Pick group photo",
                                modifier = Modifier.padding(18.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(100) },
                        label = { Text("Group Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(500) },
                    label = { Text("Description (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = memberQuery,
                    onValueChange = { memberQuery = it },
                    placeholder = { Text("Search @username or Gmail to add members…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Select Members (${selectedUids.size} selected)",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))

                if (visibleCandidates.isEmpty()) {
                    Text(
                        text = if (memberQuery.isBlank()) "Search by @username or Gmail above to add members." else "No matching user found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(visibleCandidates, key = { it.userId }) { user ->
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
