package com.example.ui.components

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ChatWallpaperOption
import com.example.ui.theme.LocalMessengerColors
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AvatarCircle(
    name: String,
    avatarUrl: String?,
    size: Dp = 48.dp,
    isOnline: Boolean = false,
    isGroup: Boolean = false,
    modifier: Modifier = Modifier
) {
    val messengerColors = LocalMessengerColors.current
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "M"

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
                        )
                    )
                )
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            when {
                !avatarUrl.isNullOrBlank() && avatarUrl.startsWith("data:image") -> {
                    val bmp = remember(avatarUrl) {
                        try {
                            val b64 = avatarUrl.substringAfter("base64,", "")
                            val bytes = Base64.decode(b64, Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        } catch (_: Exception) {
                            null
                        }
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "$name avatar",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                !avatarUrl.isNullOrBlank() -> {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = "$name avatar",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                isGroup -> {
                    Icon(
                        imageVector = Icons.Filled.Group,
                        contentDescription = "$name group icon",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(size * 0.52f)
                    )
                }
                else -> {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (isOnline) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.28f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(messengerColors.onlinePulse)
                )
            }
        }
    }
}

@Composable
fun MessageDeliveryTicks(
    isRead: Boolean,
    isDelivered: Boolean,
    modifier: Modifier = Modifier
) {
    val messengerColors = LocalMessengerColors.current
    val icon = if (isRead || isDelivered) Icons.Filled.DoneAll else Icons.Filled.Done
    val tint = if (isRead) messengerColors.readTick else MaterialTheme.colorScheme.onSurfaceVariant
    Icon(
        imageVector = icon,
        contentDescription = if (isRead) "Read" else if (isDelivered) "Delivered" else "Sent",
        tint = tint,
        modifier = modifier.size(15.dp)
    )
}

@Composable
fun ChatWallpaperBackground(
    wallpaperId: String,
    modifier: Modifier = Modifier
) {
    val isDark = LocalMessengerColors.current.isDark
    val option = ChatWallpaperOption.fromId(wallpaperId)

    val (baseStart, baseEnd, dotColor) = when (option) {
        ChatWallpaperOption.EMERALD_DEFAULT -> if (isDark) {
            Triple(Color(0xFF07110E), Color(0xFF0B141A), Color(0xFF1A3A2E))
        } else {
            Triple(Color(0xFFEBECE7), Color(0xFFE3EFEA), Color(0xFFC5DDD3))
        }
        ChatWallpaperOption.OBSIDIAN_GRID -> if (isDark) {
            Triple(Color(0xFF000000), Color(0xFF0A0E12), Color(0xFF1B242B))
        } else {
            Triple(Color(0xFFF3F5F4), Color(0xFFE8ECEA), Color(0xFFD0D7D3))
        }
        ChatWallpaperOption.SAGE_BOTANICAL -> if (isDark) {
            Triple(Color(0xFF0B1914), Color(0xFF10251D), Color(0xFF234B3B))
        } else {
            Triple(Color(0xFFE5F2EB), Color(0xFFD6EBDF), Color(0xFFB3D9C4))
        }
        ChatWallpaperOption.MIDNIGHT_AURORA -> if (isDark) {
            Triple(Color(0xFF070D16), Color(0xFF0B1D26), Color(0xFF143C4A))
        } else {
            Triple(Color(0xFFE6EFF6), Color(0xFFDCEBF2), Color(0xFFBDD8E6))
        }
        ChatWallpaperOption.SAND_WARM -> if (isDark) {
            Triple(Color(0xFF14110C), Color(0xFF1C1710), Color(0xFF332A1C))
        } else {
            Triple(Color(0xFFF5EFE6), Color(0xFFEDE3D4), Color(0xFFD8CBB5))
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(listOf(baseStart, baseEnd))
        )
        val step = 52.dp.toPx()
        var x = step / 2f
        while (x < size.width) {
            var y = step / 2f
            while (y < size.height) {
                drawCircle(
                    color = dotColor.copy(alpha = 0.28f),
                    radius = 2.dp.toPx(),
                    center = Offset(x, y)
                )
                y += step
            }
            x += step
        }
    }
}

@Composable
fun EmptyStateView(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    action: @Composable (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AsyncImage(
            model = R.drawable.img_empty_chats,
            contentDescription = title,
            modifier = Modifier
                .size(180.dp)
                .clip(RoundedCornerShape(24.dp)),
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (action != null) {
            Spacer(Modifier.height(20.dp))
            action()
        }
    }
}

@Composable
fun MediaViewerDialog(
    mediaUrl: String,
    mimeType: String?,
    fileName: String?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isVideo = mimeType?.startsWith("video/") == true || mediaUrl.contains(".mp4", ignoreCase = true)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (isVideo) {
                    val exoPlayer = remember(mediaUrl) {
                        ExoPlayer.Builder(context).build().apply {
                            setMediaItem(MediaItem.fromUri(Uri.parse(mediaUrl)))
                            prepare()
                            playWhenReady = true
                        }
                    }
                    DisposableEffect(exoPlayer) {
                        onDispose { exoPlayer.release() }
                    }
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.Center)
                    )
                } else if (mediaUrl.startsWith("data:image")) {
                    val bmp = remember(mediaUrl) {
                        try {
                            val b64 = mediaUrl.substringAfter("base64,", "")
                            val bytes = Base64.decode(b64, Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        } catch (_: Exception) {
                            null
                        }
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = fileName ?: "Image preview",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                } else {
                    AsyncImage(
                        model = mediaUrl,
                        contentDescription = fileName ?: "Image preview",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentScale = ContentScale.Fit
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 16.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close preview", tint = Color.White)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = fileName ?: "Media Preview",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    if (mediaUrl.startsWith("http")) {
                        IconButton(onClick = {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(mediaUrl))
                                context.startActivity(intent)
                            } catch (_: Exception) {
                            }
                        }) {
                            Icon(Icons.Filled.Download, contentDescription = "Open / Download", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

fun formatTimestamp(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return ""
    val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    return fmt.format(date)
}

fun formatLastSeen(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return "Recently"
    val diff = System.currentTimeMillis() - date.time
    return when {
        diff < 60_000L -> "Just now"
        diff < 3_600_000L -> "${diff / 60_000L}m ago"
        diff < 86_400_000L -> SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(date.time))
    }
}

fun formatDuration(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return "%02d:%02d".format(mins, secs)
}
