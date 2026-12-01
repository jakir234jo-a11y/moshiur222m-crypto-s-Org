package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ChatWallpaperOption
import com.example.data.PublicUser
import com.example.ui.theme.LocalMessengerColors
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun OrbitalAnimatedLogo(
    size: Dp = 56.dp,
    modifier: Modifier = Modifier,
    contentDescription: String = "MS Messenger Logo"
) {
    val scope = rememberCoroutineScope()
    val infiniteTransition = rememberInfiniteTransition(label = "orbital_logo_flip")

    // Smooth back-and-forth 3D flip ("এপিট ওপিট") with brief front/back pauses
    val autoFlipAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 4200
                0f at 0 using FastOutSlowInEasing
                0f at 700 using FastOutSlowInEasing
                180f at 1700 using FastOutSlowInEasing
                180f at 2500 using FastOutSlowInEasing
                0f at 3500 using FastOutSlowInEasing
                0f at 4200
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "auto_flip_y"
    )

    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val tapSpin = remember { Animatable(0f) }
    val totalRotationY = autoFlipAngle + tapSpin.value
    val normalizedAngle = ((totalRotationY % 360f) + 360f) % 360f
    val isBackFace = normalizedAngle in 90f..270f

    val ringBrush = remember {
        Brush.sweepGradient(
            listOf(
                Color(0xFF00E5FF),
                Color(0xFF7C4DFF),
                Color(0xFFFF2EC4),
                Color(0xFF00E5FF)
            )
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                scope.launch {
                    tapSpin.animateTo(
                        targetValue = tapSpin.value + 360f,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 260f)
                    )
                }
            }
            .graphicsLayer {
                rotationY = totalRotationY
                scaleX = pulseScale
                scaleY = pulseScale
                cameraDistance = 12f * density
            }
            .clip(CircleShape)
            .background(Color(0xFF010101))
            .border(
                width = if (size >= 52.dp) 2.dp else 1.5.dp,
                brush = ringBrush,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ms_messenger_logo),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (size >= 52.dp) 2.dp else 1.dp)
                .clip(CircleShape)
                .graphicsLayer {
                    // Keep the back face crisp with a subtle luminous tint shift when flipped
                    alpha = if (isBackFace) 0.95f else 1f
                }
        )
    }
}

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
            Triple(Color(0xFF0B141A), Color(0xFF0A1319), Color(0xFF1A2A32))
        } else {
            Triple(Color(0xFFEFEAE2), Color(0xFFEAE4DA), Color(0xFFD5CCC0))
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
        val step = 36.dp.toPx()
        val motifColor = dotColor.copy(alpha = if (isDark) 0.25f else 0.42f)
        var row = 0
        var y = step / 2f
        while (y < size.height) {
            var x = if (row % 2 == 0) step / 2f else step
            while (x < size.width) {
                drawCircle(
                    color = motifColor,
                    radius = 1.6.dp.toPx(),
                    center = Offset(x, y)
                )
                drawCircle(
                    color = motifColor.copy(alpha = motifColor.alpha * 0.45f),
                    radius = 5.5.dp.toPx(),
                    center = Offset(x + step * 0.45f, y + step * 0.4f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                )
                x += step * 1.4f
            }
            y += step * 1.15f
            row++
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

fun resolvePlayableMediaUri(context: Context, mediaUrl: String): Uri? {
    if (!mediaUrl.startsWith("data:")) {
        return Uri.parse(mediaUrl)
    }
    return try {
        val header = mediaUrl.substringBefore(";base64,", "")
        val ext = when {
            header.contains("webm", ignoreCase = true) -> "webm"
            header.contains("3gp", ignoreCase = true) -> "3gp"
            header.contains("mkv", ignoreCase = true) -> "mkv"
            else -> "mp4"
        }
        val b64 = mediaUrl.substringAfter("base64,", "")
        if (b64.isBlank()) return null
        val bytes = Base64.decode(b64, Base64.DEFAULT)
        val outFile = File(context.cacheDir, "media_preview_${mediaUrl.hashCode()}.$ext")
        if (!outFile.exists() || outFile.length() != bytes.size.toLong()) {
            outFile.writeBytes(bytes)
        }
        Uri.fromFile(outFile)
    } catch (_: Exception) {
        null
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
    val isVideo = mimeType?.startsWith("video/") == true ||
        mediaUrl.contains(".mp4", ignoreCase = true) ||
        mediaUrl.startsWith("data:video", ignoreCase = true)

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
                    val resolvedState by produceState<Pair<Boolean, Uri?>>(
                        initialValue = if (mediaUrl.startsWith("data:")) false to null else true to Uri.parse(mediaUrl),
                        mediaUrl
                    ) {
                        val uri = if (mediaUrl.startsWith("data:")) {
                            withContext(Dispatchers.IO) { resolvePlayableMediaUri(context, mediaUrl) }
                        } else {
                            Uri.parse(mediaUrl)
                        }
                        value = true to uri
                    }
                    var playerError by remember(mediaUrl) { mutableStateOf<String?>(null) }

                    val readyUri = resolvedState.second
                    if (!resolvedState.first) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else if (readyUri == null || playerError != null) {
                        Text(
                            text = playerError ?: "Unable to play this video clip.",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                        )
                    } else {
                        val exoPlayer = remember(readyUri) {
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
                    }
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

private const val ONLINE_FRESHNESS_WINDOW_MS = 105_000L

@Composable
fun rememberTickerMillis(intervalMs: Long = 15_000L): Long {
    val millis by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(intervalMs)
            value = System.currentTimeMillis()
        }
    }
    return millis
}

fun isUserTrulyOnline(user: PublicUser?, nowMillis: Long = System.currentTimeMillis()): Boolean {
    if (user == null || !user.online || user.privacyLastSeen == "nobody") return false
    val seenTs = user.lastSeenAt ?: user.updatedAt ?: return false
    val elapsed = nowMillis - seenTs.toDate().time
    return elapsed <= ONLINE_FRESHNESS_WINDOW_MS
}

fun formatActiveStatusText(user: PublicUser?, nowMillis: Long = System.currentTimeMillis()): String {
    if (user == null) return ""
    if (user.privacyLastSeen == "nobody") return "MS Messenger"
    if (isUserTrulyOnline(user, nowMillis)) return "Online"
    val seenTs = user.lastSeenAt ?: user.updatedAt ?: return "Offline"
    return "Last seen ${formatLastSeen(seenTs, nowMillis)}"
}

fun formatTimestamp(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return ""
    val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    return fmt.format(date)
}

fun formatLastSeen(ts: Timestamp?, nowMillis: Long = System.currentTimeMillis()): String {
    val date = ts?.toDate() ?: return "recently"
    val diff = (nowMillis - date.time).coerceAtLeast(0L)
    if (diff < 60_000L) return "just now"
    if (diff < 3_600_000L) {
        val mins = diff / 60_000L
        return if (mins == 1L) "1 min ago" else "$mins mins ago"
    }

    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val seenCal = Calendar.getInstance().apply { time = date }
    val timeText = SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)

    val sameYear = nowCal.get(Calendar.YEAR) == seenCal.get(Calendar.YEAR)
    val dayDiff = nowCal.get(Calendar.DAY_OF_YEAR) - seenCal.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> "today at $timeText"
        sameYear && dayDiff == 1 -> "yesterday at $timeText"
        else -> SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(date.time))
    }
}

fun formatMessageDateSeparator(ts: Timestamp?, nowMillis: Long = System.currentTimeMillis()): String {
    val date = ts?.toDate() ?: return "Today"
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val msgCal = Calendar.getInstance().apply { time = date }
    val sameYear = nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR)
    val dayDiff = nowCal.get(Calendar.DAY_OF_YEAR) - msgCal.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> "Today"
        sameYear && dayDiff == 1 -> "Yesterday"
        sameYear -> SimpleDateFormat("MMMM d", Locale.getDefault()).format(date)
        else -> SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()).format(date)
    }
}

fun formatDuration(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return "%02d:%02d".format(mins, secs)
}
