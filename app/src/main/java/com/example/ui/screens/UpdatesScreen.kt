package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.data.ContactEntry
import com.example.data.PublicUser
import com.example.data.StatusUpdate
import com.example.data.StatusView
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EmptyStateView
import com.example.ui.components.formatLastSeen
import com.example.ui.components.resolvePlayableMediaUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import android.graphics.BitmapFactory
import android.util.Base64

private val STATUS_BG_HEXES = listOf(
    "#006C4C",
    "#0F4C81",
    "#6A1B9A",
    "#AD1457",
    "#2E7D32",
    "#263238"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(
    currentUserId: String,
    currentProfile: PublicUser?,
    statuses: List<StatusUpdate>,
    contacts: List<ContactEntry>,
    isBusy: Boolean,
    onPostStatus: (
        type: String,
        text: String,
        caption: String?,
        mediaUri: Uri?,
        bgHex: String,
        privacyMode: String,
        selectedAudienceUids: List<String>
    ) -> Unit,
    onMarkViewed: (StatusUpdate) -> Unit,
    onObserveStatusViews: (String) -> Flow<List<StatusView>>,
    onDeleteStatus: (String) -> Unit,
    onToggleMuteContact: (String, Boolean) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var createInitialTab by remember { mutableIntStateOf(0) }
    var viewingGroup by remember { mutableStateOf<List<StatusUpdate>?>(null) }
    var showMutedSection by remember { mutableStateOf(false) }

    val mutedUids = remember(contacts) {
        contacts.filter { it.mutedStatus }.map { it.contactUid }.toSet()
    }

    val myStatuses = remember(statuses, currentUserId) {
        statuses.filter { it.ownerId == currentUserId }.sortedBy { it.createdAt?.seconds ?: 0L }
    }

    val otherGrouped = remember(statuses, currentUserId) {
        statuses.filter { it.ownerId != currentUserId }
            .groupBy { it.ownerId }
            .values
            .map { list -> list.sortedBy { it.createdAt?.seconds ?: 0L } }
    }

    val activeUpdates = remember(otherGrouped, mutedUids) {
        otherGrouped.filter { it.firstOrNull()?.ownerId !in mutedUids }
    }
    val mutedUpdates = remember(otherGrouped, mutedUids) {
        otherGrouped.filter { it.firstOrNull()?.ownerId in mutedUids }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Updates", style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = {
                        createInitialTab = 0
                        showCreateDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.testTag("new_text_status_fab")
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = "Create text status")
                }
                FloatingActionButton(
                    onClick = {
                        createInitialTab = 1
                        showCreateDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("new_media_status_fab")
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = "Create photo or video status")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 110.dp)
        ) {
            item {
                Text(
                    text = "Status (24h)",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (myStatuses.isNotEmpty()) {
                                viewingGroup = myStatuses
                            } else {
                                createInitialTab = 1
                                showCreateDialog = true
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(56.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (myStatuses.isNotEmpty()) {
                                        Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                    } else Modifier
                                )
                                .padding(3.dp)
                        ) {
                            AvatarCircle(
                                name = currentProfile?.displayName ?: "Me",
                                avatarUrl = currentProfile?.avatarUrl,
                                size = 50.dp
                            )
                        }
                        if (myStatuses.isEmpty()) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(22.dp)
                                    .align(Alignment.BottomEnd)
                                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                            ) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = "Add status",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(2.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("My Status", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (myStatuses.isEmpty()) {
                                "Tap to add a text, photo, or video update"
                            } else {
                                "${myStatuses.size} active update${if (myStatuses.size > 1) "s" else ""} • ${myStatuses.sumOf { it.viewerCount }} views"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (myStatuses.isNotEmpty()) {
                        TextButton(onClick = {
                            createInitialTab = 0
                            showCreateDialog = true
                        }) {
                            Text("Add")
                        }
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            item {
                Text(
                    text = "Recent Updates",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }

            if (activeUpdates.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "No recent status updates",
                        subtitle = "Updates shared by your contacts stay visible for 24 hours and disappear automatically.",
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            } else {
                items(activeUpdates, key = { it.first().ownerId }) { group ->
                    val latest = group.last()
                    StatusContactRow(
                        latest = latest,
                        count = group.size,
                        isMuted = false,
                        onClick = { viewingGroup = group },
                        onToggleMute = { onToggleMuteContact(latest.ownerId, true) }
                    )
                }
            }

            if (mutedUpdates.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showMutedSection = !showMutedSection }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Muted Updates (${mutedUpdates.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (showMutedSection) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = "Toggle muted updates"
                        )
                    }
                }
                if (showMutedSection) {
                    items(mutedUpdates, key = { "muted_${it.first().ownerId}" }) { group ->
                        val latest = group.last()
                        StatusContactRow(
                            latest = latest,
                            count = group.size,
                            isMuted = true,
                            onClick = { viewingGroup = group },
                            onToggleMute = { onToggleMuteContact(latest.ownerId, false) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateStatusDialog(
            initialTab = createInitialTab,
            contacts = contacts,
            isBusy = isBusy,
            onDismiss = { showCreateDialog = false },
            onPost = { type, text, caption, uri, bgHex, privacy, audience ->
                showCreateDialog = false
                onPostStatus(type, text, caption, uri, bgHex, privacy, audience)
            }
        )
    }

    if (viewingGroup != null) {
        StatusViewerDialog(
            statuses = viewingGroup!!,
            currentUserId = currentUserId,
            onDismiss = { viewingGroup = null },
            onViewed = onMarkViewed,
            onObserveViews = onObserveStatusViews,
            onDelete = { statusId ->
                onDeleteStatus(statusId)
                val remaining = viewingGroup?.filter { it.id != statusId }.orEmpty()
                viewingGroup = remaining.ifEmpty { null }
            }
        )
    }
}

@Composable
private fun StatusContactRow(
    latest: StatusUpdate,
    count: Int,
    isMuted: Boolean,
    onClick: () -> Unit,
    onToggleMute: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .border(
                    width = 2.5.dp,
                    color = if (isMuted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                    shape = CircleShape
                )
                .padding(3.dp)
        ) {
            AvatarCircle(
                name = latest.ownerName,
                avatarUrl = latest.ownerAvatarUrl,
                size = 50.dp
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(latest.ownerName, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "${formatLastSeen(latest.createdAt)} • $count update${if (count > 1) "s" else ""}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onToggleMute) {
            Icon(
                imageVector = if (isMuted) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff,
                contentDescription = if (isMuted) "Unmute status" else "Mute status",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateStatusDialog(
    initialTab: Int,
    contacts: List<ContactEntry>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onPost: (
        type: String,
        text: String,
        caption: String?,
        mediaUri: Uri?,
        bgHex: String,
        privacyMode: String,
        selectedAudienceUids: List<String>
    ) -> Unit
) {
    var tab by remember { mutableIntStateOf(initialTab) }
    var textStatus by remember { mutableStateOf("") }
    var selectedBg by remember { mutableStateOf(STATUS_BG_HEXES.first()) }
    var mediaUri by remember { mutableStateOf<Uri?>(null) }
    var mediaType by remember { mutableStateOf("image") }
    var caption by remember { mutableStateOf("") }
    var privacyMode by remember { mutableStateOf("contacts") }
    var selectedAudience by remember { mutableStateOf(setOf<String>()) }

    val context = LocalContext.current
    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            mediaUri = uri
            val mime = context.contentResolver.getType(uri).orEmpty()
            mediaType = if (mime.startsWith("video/")) "video" else "image"
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Create 24h Status") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        val canPost = if (tab == 0) textStatus.isNotBlank() else mediaUri != null
                        TextButton(
                            onClick = {
                                if (tab == 0) {
                                    onPost("text", textStatus.trim(), null, null, selectedBg, privacyMode, selectedAudience.toList())
                                } else {
                                    onPost(mediaType, "", caption.trim().ifBlank { null }, mediaUri, selectedBg, privacyMode, selectedAudience.toList())
                                }
                            },
                            enabled = canPost && !isBusy,
                            modifier = Modifier.testTag("post_status_button")
                        ) {
                            if (isBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Text("Post")
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                TabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Text Status") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Photo / Video") })
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (tab == 0) {
                        item {
                            val bgColor = remember(selectedBg) {
                                Color(android.graphics.Color.parseColor(selectedBg))
                            }
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = bgColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = textStatus.ifBlank { "Type your status update…" },
                                        color = Color.White.copy(alpha = if (textStatus.isBlank()) 0.6f else 1f),
                                        style = MaterialTheme.typography.headlineSmall,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                STATUS_BG_HEXES.forEach { hex ->
                                    val c = Color(android.graphics.Color.parseColor(hex))
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(c)
                                            .then(
                                                if (selectedBg == hex) {
                                                    Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                } else Modifier
                                            )
                                            .clickable { selectedBg = hex }
                                    )
                                }
                            }
                        }
                        item {
                            OutlinedTextField(
                                value = textStatus,
                                onValueChange = { textStatus = it.take(700) },
                                label = { Text("Status Message") },
                                minLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("status_text_input")
                            )
                        }
                    } else {
                        item {
                            OutlinedButton(
                                onClick = {
                                    mediaPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (mediaUri == null) "Pick Photo or Video" else "Change Selected Media ($mediaType)")
                            }
                        }
                        if (mediaUri != null) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    tonalElevation = 2.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                ) {
                                    if (mediaType == "video") {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("Video ready to upload", style = MaterialTheme.typography.titleMedium)
                                        }
                                    } else {
                                        AsyncImage(
                                            model = mediaUri,
                                            contentDescription = "Selected status image",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            OutlinedTextField(
                                value = caption,
                                onValueChange = { caption = it.take(300) },
                                label = { Text("Caption (optional)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    item {
                        Text("Status Privacy", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = privacyMode == "contacts",
                                onClick = { privacyMode = "contacts" },
                                label = { Text("My Contacts") }
                            )
                            FilterChip(
                                selected = privacyMode == "exclude",
                                onClick = { privacyMode = "exclude" },
                                label = { Text("Except…") }
                            )
                            FilterChip(
                                selected = privacyMode == "include",
                                onClick = { privacyMode = "include" },
                                label = { Text("Only Share With…") }
                            )
                        }
                    }

                    if (privacyMode != "contacts") {
                        if (contacts.isEmpty()) {
                            item {
                                Text(
                                    "Add contacts first to customize audience.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(contacts, key = { it.contactUid }) { contact ->
                                val checked = contact.contactUid in selectedAudience
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedAudience = if (checked) {
                                                selectedAudience - contact.contactUid
                                            } else {
                                                selectedAudience + contact.contactUid
                                            }
                                        }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarCircle(name = contact.displayName, avatarUrl = contact.avatarUrl, size = 38.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Text(contact.displayName, modifier = Modifier.weight(1f))
                                    Checkbox(checked = checked, onCheckedChange = null)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusViewerDialog(
    statuses: List<StatusUpdate>,
    currentUserId: String,
    onDismiss: () -> Unit,
    onViewed: (StatusUpdate) -> Unit,
    onObserveViews: (String) -> Flow<List<StatusView>>,
    onDelete: (String) -> Unit
) {
    var index by remember(statuses) { mutableIntStateOf(0) }
    val current = statuses.getOrNull(index) ?: return
    val isOwner = current.ownerId == currentUserId
    var progress by remember(current.id) { mutableFloatStateOf(0f) }
    var showViewsSheet by remember { mutableStateOf(false) }

    val viewsFlow = remember(current.id, isOwner) {
        if (isOwner) onObserveViews(current.id) else null
    }
    val viewers by (viewsFlow?.collectAsStateWithLifecycle(initialValue = emptyList())
        ?: remember { mutableStateOf(emptyList()) })

    LaunchedEffect(current.id) {
        if (!isOwner) {
            onViewed(current)
        }
        if (current.type != "video" && !showViewsSheet) {
            progress = 0f
            val steps = 50
            repeat(steps) {
                if (showViewsSheet) return@LaunchedEffect
                delay(100L)
                progress = (it + 1) / steps.toFloat()
            }
            if (index < statuses.lastIndex) {
                index++
            } else {
                onDismiss()
            }
        }
    }

    BackHandler(onBack = onDismiss)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val bgColor = remember(current.backgroundColorHex, current.type) {
            if (current.type == "text") {
                try {
                    Color(android.graphics.Color.parseColor(current.backgroundColorHex))
                } catch (_: Exception) {
                    Color(0xFF006C4C)
                }
            } else Color.Black
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Content
            when {
                current.type == "text" -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = current.text,
                            color = Color.White,
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                current.type == "video" && !current.mediaUrl.isNullOrBlank() -> {
                    val context = LocalContext.current
                    val rawMediaUrl = current.mediaUrl
                    val resolvedState by produceState<Pair<Boolean, Uri?>>(
                        initialValue = if (rawMediaUrl.startsWith("data:")) false to null else true to Uri.parse(rawMediaUrl),
                        rawMediaUrl
                    ) {
                        val uri = if (rawMediaUrl.startsWith("data:")) {
                            withContext(Dispatchers.IO) { resolvePlayableMediaUri(context, rawMediaUrl) }
                        } else {
                            Uri.parse(rawMediaUrl)
                        }
                        value = true to uri
                    }
                    var playerError by remember(rawMediaUrl) { mutableStateOf<String?>(null) }

                    val readyUri = resolvedState.second
                    if (!resolvedState.first) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color.White)
                        }
                    } else if (readyUri == null || playerError != null) {
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = playerError ?: "Unable to play this video status.",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        val player = remember(readyUri) {
                            ExoPlayer.Builder(context).build().apply {
                                addListener(object : Player.Listener {
                                    override fun onPlayerError(error: PlaybackException) {
                                        playerError = error.localizedMessage ?: "Video playback error"
                                    }
                                })
                                setMediaItem(MediaItem.fromUri(readyUri))
                                prepare()
                                playWhenReady = true
                            }
                        }
                        DisposableEffect(player) {
                            onDispose { player.release() }
                        }
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    this.player = player
                                    useController = true
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                !current.mediaUrl.isNullOrBlank() && current.mediaUrl.startsWith("data:image") -> {
                    val bmp = remember(current.mediaUrl) {
                        try {
                            val b64 = current.mediaUrl.substringAfter("base64,", "")
                            val bytes = Base64.decode(b64, Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        } catch (_: Exception) {
                            null
                        }
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "Status photo",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
                !current.mediaUrl.isNullOrBlank() -> {
                    AsyncImage(
                        model = current.mediaUrl,
                        contentDescription = "Status photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
            }

            // Tap zones for previous/next (for non-video)
            if (current.type != "video") {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 80.dp, bottom = 90.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable {
                                if (index > 0) index--
                            }
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable {
                                if (index < statuses.lastIndex) index++ else onDismiss()
                            }
                    )
                }
            }

            // Top progress & owner bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    statuses.forEachIndexed { i, _ ->
                        val p = when {
                            i < index -> 1f
                            i == index -> if (current.type == "video") 1f else progress
                            else -> 0f
                        }
                        LinearProgressIndicator(
                            progress = { p },
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.35f)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AvatarCircle(
                        name = current.ownerName,
                        avatarUrl = current.ownerAvatarUrl,
                        size = 40.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isOwner) "My Status" else current.ownerName,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = formatLastSeen(current.createdAt),
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (isOwner) {
                        IconButton(onClick = { onDelete(current.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete status", tint = Color.White)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close status viewer", tint = Color.White)
                    }
                }
            }

            // Caption + Owner View Counter bottom overlay
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!current.caption.isNullOrBlank()) {
                    Text(
                        text = current.caption,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (isOwner) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { showViewsSheet = true }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Visibility,
                            contentDescription = "Views",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${maxOf(current.viewerCount.toInt(), viewers.size)} views • Tap to inspect",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }

    if (showViewsSheet && isOwner) {
        ModalBottomSheet(onDismissRequest = { showViewsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Viewed by (${viewers.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(Modifier.height(12.dp))
                if (viewers.isEmpty()) {
                    Text(
                        "No views recorded yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 24.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.padding(bottom = 24.dp)) {
                        items(viewers, key = { it.viewerId }) { view ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarCircle(
                                    name = view.viewerName,
                                    avatarUrl = view.viewerAvatarUrl,
                                    size = 42.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(view.viewerName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        formatLastSeen(view.viewedAt),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
