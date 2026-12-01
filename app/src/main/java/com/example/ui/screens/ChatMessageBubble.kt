package com.example.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.ChatMessage
import com.example.media.AudioPlaybackState
import com.example.ui.components.MessageDeliveryTicks
import com.example.ui.components.formatDuration
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalMessengerColors

private val QUICK_REACTIONS = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun ChatMessageBubble(
    message: ChatMessage,
    currentUserId: String,
    isGroup: Boolean,
    isFirstInCluster: Boolean = true,
    isLastInCluster: Boolean = true,
    audioPlaybackState: AudioPlaybackState,
    onToggleAudio: (String, String) -> Unit,
    onCycleAudioSpeed: () -> Unit,
    onOpenMedia: (String, String?, String?) -> Unit,
    onReply: (ChatMessage) -> Unit,
    onForward: (ChatMessage) -> Unit,
    onCopy: (String) -> Unit,
    onEdit: (ChatMessage) -> Unit,
    onToggleStar: (ChatMessage) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onDeleteForMe: (ChatMessage) -> Unit,
    onDeleteForEveryone: (ChatMessage) -> Unit,
    onOpenContactChat: (String) -> Unit
) {
    val context = LocalContext.current
    val messengerColors = LocalMessengerColors.current
    val isMine = message.senderId == currentUserId
    var menuOpen by remember { mutableStateOf(false) }

    val bubbleColor = if (isMine) messengerColors.sentBubble else messengerColors.receivedBubble
    val bubbleShape = RoundedCornerShape(
        topStart = if (!isMine && isFirstInCluster) 3.dp else 14.dp,
        topEnd = if (isMine && isFirstInCluster) 3.dp else 14.dp,
        bottomStart = 14.dp,
        bottomEnd = 14.dp
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (isMine) 48.dp else 10.dp,
                end = if (isMine) 10.dp else 48.dp,
                top = if (isFirstInCluster) 5.dp else 1.5.dp,
                bottom = if (isLastInCluster) 3.dp else 1.5.dp
            ),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Box {
            Surface(
                shape = bubbleShape,
                color = if (message.type == "sticker" && !message.deletedForEveryone) {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                } else bubbleColor,
                tonalElevation = if (message.type == "sticker") 0.dp else 1.dp,
                shadowElevation = if (message.type == "sticker") 0.dp else 0.5.dp,
                modifier = Modifier
                    .widthIn(min = 90.dp, max = 310.dp)
                    .combinedClickable(
                        onClick = {
                            when {
                                message.deletedForEveryone -> {}
                                (message.type == "image" || message.type == "video") && !message.mediaUrl.isNullOrBlank() ->
                                    onOpenMedia(message.mediaUrl, message.mediaMime, message.mediaName)
                                message.type == "document" && !message.mediaUrl.isNullOrBlank() && message.mediaUrl.startsWith("http") -> {
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(message.mediaUrl)))
                                    } catch (_: Exception) {
                                    }
                                }
                                message.type == "location" && message.locationLat != null && message.locationLng != null -> {
                                    try {
                                        val uri = Uri.parse("geo:${message.locationLat},${message.locationLng}?q=${message.locationLat},${message.locationLng}")
                                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                    } catch (_: Exception) {
                                    }
                                }
                                message.type == "contact" && !message.contactUid.isNullOrBlank() ->
                                    onOpenContactChat(message.contactUid)
                            }
                        },
                        onLongClick = { menuOpen = true }
                    )
            ) {
                Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)) {
                    if (isGroup && !isMine && isFirstInCluster) {
                        Text(
                            text = message.senderName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                    }

                    if (message.forwarded && !message.deletedForEveryone) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.AutoMirrored.Filled.Forward,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Forwarded",
                                style = MaterialTheme.typography.labelSmall,
                                fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                    }

                    if (!message.replyToId.isNullOrBlank() && !message.deletedForEveryone) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                        ) {
                            Row(modifier = Modifier.padding(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(32.dp)
                                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = message.replyToSender ?: "Reply",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = message.replyToText ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }

                    if (message.deletedForEveryone) {
                        Text(
                            text = "This message was deleted",
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        MessageContentBody(
                            message = message,
                            audioPlaybackState = audioPlaybackState,
                            onToggleAudio = onToggleAudio,
                            onCycleAudioSpeed = onCycleAudioSpeed
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (currentUserId in message.starredByUids) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = "Starred",
                                tint = messengerColors.starGold,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        if (message.edited && !message.deletedForEveryone) {
                            Text(
                                text = "edited",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = formatTimestamp(message.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isMine && !message.deletedForEveryone) {
                            val isRead = message.readByUids.any { it != currentUserId }
                            val isDelivered = message.deliveredToUids.any { it != currentUserId }
                            MessageDeliveryTicks(isRead = isRead, isDelivered = isDelivered)
                        }
                    }
                }
            }

            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_REACTIONS.forEach { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 22.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    menuOpen = false
                                    onToggleReaction(message, emoji)
                                }
                                .padding(4.dp)
                        )
                    }
                }
                DropdownMenuItem(
                    text = { Text("Reply") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Reply, null) },
                    onClick = { menuOpen = false; onReply(message) }
                )
                DropdownMenuItem(
                    text = { Text("Forward") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Forward, null) },
                    onClick = { menuOpen = false; onForward(message) }
                )
                DropdownMenuItem(
                    text = { Text("Copy") },
                    leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                    onClick = { menuOpen = false; onCopy(message.text) }
                )
                DropdownMenuItem(
                    text = { Text(if (currentUserId in message.starredByUids) "Unstar" else "Star") },
                    leadingIcon = { Icon(Icons.Filled.Star, null) },
                    onClick = { menuOpen = false; onToggleStar(message) }
                )
                if (isMine && message.type == "text" && !message.deletedForEveryone) {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(Icons.Filled.Edit, null) },
                        onClick = { menuOpen = false; onEdit(message) }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Delete for me") },
                    leadingIcon = { Icon(Icons.Filled.Delete, null) },
                    onClick = { menuOpen = false; onDeleteForMe(message) }
                )
                if (isMine && !message.deletedForEveryone) {
                    DropdownMenuItem(
                        text = { Text("Delete for everyone") },
                        leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; onDeleteForEveryone(message) }
                    )
                }
            }
        }

        if (message.reactions.isNotEmpty() && !message.deletedForEveryone) {
            val grouped = message.reactions.values.groupingBy { it }.eachCount()
            FlowRow(
                modifier = Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                grouped.forEach { (emoji, count) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.clickable { onToggleReaction(message, emoji) }
                    ) {
                        Text(
                            text = if (count > 1) "$emoji $count" else emoji,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageContentBody(
    message: ChatMessage,
    audioPlaybackState: AudioPlaybackState,
    onToggleAudio: (String, String) -> Unit,
    onCycleAudioSpeed: () -> Unit
) {
    when (message.type) {
        "sticker" -> {
            Text(text = message.text, fontSize = 54.sp)
        }
        "gif" -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("GIF", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(4.dp))
                    Text(message.text, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        "image" -> {
            val url = message.mediaUrl
            if (!url.isNullOrBlank()) {
                if (url.startsWith("data:image")) {
                    val bmp = remember(url) {
                        try {
                            val b64 = url.substringAfter("base64,", "")
                            val bytes = Base64.decode(b64, Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        } catch (_: Exception) { null }
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = message.mediaName ?: "Photo",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                } else {
                    AsyncImage(
                        model = url,
                        contentDescription = message.mediaName ?: "Photo",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
            }
            if (message.text.isNotBlank() && message.text != message.mediaName) {
                Spacer(Modifier.height(6.dp))
                Text(message.text, style = MaterialTheme.typography.bodyLarge)
            }
        }
        "video" -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Videocam, contentDescription = "Video", modifier = Modifier.size(36.dp))
                        Spacer(Modifier.height(4.dp))
                        Text(message.mediaName ?: "Tap to play video", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        "voice", "audio" -> {
            val isThisActive = audioPlaybackState.activeMessageId == message.id
            val isPlaying = isThisActive && audioPlaybackState.isPlaying
            val totalMs = if (isThisActive && audioPlaybackState.durationMs > 0) {
                audioPlaybackState.durationMs
            } else {
                (message.mediaDurationMs ?: 1000L).coerceAtLeast(1000L)
            }
            val progress = if (isThisActive && totalMs > 0) {
                (audioPlaybackState.positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
            } else 0f

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.widthIn(min = 210.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(38.dp)
                        .clickable(enabled = !message.mediaUrl.isNullOrBlank()) {
                            message.mediaUrl?.let { onToggleAudio(message.id, it) }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause voice note" else "Play voice note",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDuration((if (isThisActive) audioPlaybackState.positionMs else totalMs) / 1000L),
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            text = "${audioPlaybackState.speed}x",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { onCycleAudioSpeed() }
                        )
                    }
                }
            }
        }
        "document" -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Description, contentDescription = "Document", tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(message.mediaName ?: "Document", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        val bytes = message.mediaSizeBytes ?: 0L
                        val sizeLabel = if (bytes >= 1024L * 1024L) {
                            String.format(java.util.Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
                        } else {
                            "${(bytes / 1024L).coerceAtLeast(1L)} KB"
                        }
                        Text("$sizeLabel • Tap to open", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        "location" -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.LocationOn, contentDescription = "Location", tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Shared Location", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text(message.locationLabel ?: "Tap to open map", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        "contact" -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Person, contentDescription = "Contact", tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(message.contactName ?: "Contact", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Tap to message", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        else -> {
            Text(text = message.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
