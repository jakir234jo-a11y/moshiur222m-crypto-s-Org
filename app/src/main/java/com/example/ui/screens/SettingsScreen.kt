package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoSizeSelectActual
import androidx.compose.material.icons.filled.RingVolume
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.data.BlockedUser
import com.example.data.ChatWallpaperOption
import com.example.data.PreferencesManager
import com.example.data.PublicUser
import com.example.data.UserPrivate
import com.example.notifications.BackgroundPermissionHelper
import com.example.notifications.CallRingtonePlayer
import com.example.ui.components.AvatarCircle

private val VISIBILITY_OPTIONS = listOf(
    "everyone" to "Everyone",
    "contacts" to "My Contacts",
    "nobody" to "Nobody"
)

private val LANGUAGE_OPTIONS = listOf(
    "en" to "English",
    "es" to "Español",
    "fr" to "Français",
    "de" to "Deutsch",
    "hi" to "हिन्दी",
    "ar" to "العربية"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentUserId: String,
    currentProfile: PublicUser?,
    userPrivate: UserPrivate?,
    blockedUsers: List<BlockedUser>,
    themeMode: String,
    wallpaperId: String,
    appLockEnabled: Boolean,
    alwaysOnBackground: Boolean,
    callRingtoneEnabled: Boolean,
    exportedBackupJson: String?,
    prefs: PreferencesManager,
    onSaveProfile: (username: String, displayName: String, about: String, avatarUri: Uri?, existingAvatarUrl: String?) -> Unit,
    onUpdateThemeAndWallpaper: (theme: String?, wallpaper: String?) -> Unit,
    onUpdatePrivacy: (lastSeen: String?, photo: String?, about: String?, discoverable: Boolean?, readReceipts: Boolean?) -> Unit,
    onUpdateTwoStepPin: (enabled: Boolean, pin: String?) -> Unit,
    onUpdateNotificationsAndStorage: (
        sound: String?,
        autoDownload: String?,
        languageCode: String?,
        turnUrl: String?,
        turnUser: String?,
        turnPass: String?
    ) -> Unit,
    onToggleAlwaysOnBackground: (Boolean) -> Unit,
    onToggleCallRingtone: (Boolean) -> Unit,
    onUnblockUser: (String) -> Unit,
    onExportBackup: () -> Unit,
    onClearExportedBackup: () -> Unit,
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit,
    onNotifyToast: (String) -> Unit
) {
    val context = LocalContext.current
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showBlockedDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showTurnDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var visibilityDialogTitle by remember { mutableStateOf<String?>(null) }
    var visibilityCurrentValue by remember { mutableStateOf("everyone") }
    var visibilityField by remember { mutableStateOf("") }

    var cacheBytes by remember { mutableLongStateOf(prefs.calculateCacheSizeBytes()) }
    var notifGranted by remember { mutableStateOf(BackgroundPermissionHelper.hasNotificationPermission(context)) }
    var ignoringBatteryOpt by remember { mutableStateOf(BackgroundPermissionHelper.isIgnoringBatteryOptimizations(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = BackgroundPermissionHelper.hasNotificationPermission(context)
                ignoringBatteryOpt = BackgroundPermissionHelper.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted || BackgroundPermissionHelper.hasNotificationPermission(context)
        onNotifyToast(if (notifGranted) "Notifications enabled" else "Notification permission denied")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            // Profile Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .clickable { showEditProfileDialog = true }
                        .testTag("settings_edit_profile")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarCircle(
                            name = currentProfile?.displayName ?: "MS User",
                            avatarUrl = currentProfile?.avatarUrl,
                            size = 64.dp,
                            isOnline = true
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentProfile?.displayName ?: "MS User",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "@${currentProfile?.username.orEmpty()}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = currentProfile?.about.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Icon(Icons.Filled.Edit, contentDescription = "Edit profile", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // Account & Identity
            item { SettingsSectionHeader("Account & Identity") }
            item {
                SettingsRow(
                    icon = Icons.Filled.ContentCopy,
                    title = "Unique User ID",
                    subtitle = currentUserId,
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("MS User ID", currentUserId))
                        onNotifyToast("User ID copied")
                    }
                )
            }
            if (!userPrivate?.email.isNullOrBlank()) {
                item {
                    SettingsRow(
                        icon = Icons.Filled.AlternateEmail,
                        title = "Verified Google Account",
                        subtitle = userPrivate?.email.orEmpty(),
                        onClick = {}
                    )
                }
            }

            // Privacy & Security
            item { SettingsSectionHeader("Privacy & Security") }
            item {
                SettingsRow(
                    icon = Icons.Filled.Visibility,
                    title = "Last Seen & Online",
                    subtitle = VISIBILITY_OPTIONS.firstOrNull { it.first == (currentProfile?.privacyLastSeen ?: "everyone") }?.second ?: "Everyone",
                    onClick = {
                        visibilityDialogTitle = "Last Seen & Online Visibility"
                        visibilityField = "lastSeen"
                        visibilityCurrentValue = currentProfile?.privacyLastSeen ?: "everyone"
                    }
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Filled.PhotoSizeSelectActual,
                    title = "Profile Photo Visibility",
                    subtitle = VISIBILITY_OPTIONS.firstOrNull { it.first == (currentProfile?.privacyPhoto ?: "everyone") }?.second ?: "Everyone",
                    onClick = {
                        visibilityDialogTitle = "Profile Photo Visibility"
                        visibilityField = "photo"
                        visibilityCurrentValue = currentProfile?.privacyPhoto ?: "everyone"
                    }
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Filled.Visibility,
                    title = "About Info Visibility",
                    subtitle = VISIBILITY_OPTIONS.firstOrNull { it.first == (currentProfile?.privacyAbout ?: "everyone") }?.second ?: "Everyone",
                    onClick = {
                        visibilityDialogTitle = "About Visibility"
                        visibilityField = "about"
                        visibilityCurrentValue = currentProfile?.privacyAbout ?: "everyone"
                    }
                )
            }
            item {
                SettingsSwitchRow(
                    icon = Icons.Filled.AlternateEmail,
                    title = "Discoverable in Search",
                    subtitle = "Allow others to find you by @username or email",
                    checked = currentProfile?.discoverable ?: true,
                    onCheckedChange = { onUpdatePrivacy(null, null, null, it, null) }
                )
            }
            item {
                SettingsSwitchRow(
                    icon = Icons.Filled.DoneAll,
                    title = "Read Receipts",
                    subtitle = "Show blue read ticks when you read messages",
                    checked = userPrivate?.readReceiptsEnabled ?: true,
                    onCheckedChange = { onUpdatePrivacy(null, null, null, null, it) }
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Filled.Block,
                    title = "Blocked Contacts",
                    subtitle = "${blockedUsers.size} blocked",
                    onClick = { showBlockedDialog = true }
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Filled.Lock,
                    title = "Two-Step Verification & App Lock",
                    subtitle = if (appLockEnabled) "Enabled (4-digit PIN active)" else "Tap to set a 4-digit security PIN",
                    onClick = { showPinDialog = true },
                    testTag = "settings_two_step_pin"
                )
            }

            // Appearance & Chats
            item { SettingsSectionHeader("Chats & Appearance") }
            item {
                SettingsRow(
                    icon = Icons.Filled.DarkMode,
                    title = "Theme",
                    subtitle = when (themeMode) {
                        "dark" -> "OLED Dark"
                        "light" -> "Crisp Light"
                        else -> "Follow System"
                    },
                    onClick = { showThemeDialog = true },
                    testTag = "settings_theme_row"
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Filled.Wallpaper,
                    title = "Chat Wallpaper",
                    subtitle = ChatWallpaperOption.fromId(wallpaperId).label,
                    onClick = { showWallpaperDialog = true }
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Filled.Backup,
                    title = "Export Chat Backup (JSON)",
                    subtitle = "Download or share an archive of your chats",
                    onClick = onExportBackup
                )
            }

            // Notifications & Calling
            item { SettingsSectionHeader("Notifications, Background & Calling") }
            item {
                SettingsSwitchRow(
                    icon = Icons.Filled.Sync,
                    title = "Always-On Background Sync",
                    subtitle = "Keep listening for new messages and incoming calls even when the app is closed",
                    checked = alwaysOnBackground,
                    onCheckedChange = onToggleAlwaysOnBackground,
                    testTag = "settings_always_on_bg_switch"
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Filled.BatteryChargingFull,
                    title = "Unrestricted Battery Usage",
                    subtitle = if (ignoringBatteryOpt) {
                        "Allowed — Android will keep background alerts active"
                    } else {
                        "Restricted — Tap to disable battery optimization for reliable alerts"
                    },
                    onClick = {
                        if (!BackgroundPermissionHelper.launchIgnoreBatteryOptimizations(context)) {
                            onNotifyToast("Open phone Settings → Battery → MS Messenger → Unrestricted")
                        }
                    },
                    testTag = "settings_battery_optimization_row"
                )
            }
            item {
                SettingsSwitchRow(
                    icon = Icons.Filled.RingVolume,
                    title = "Call Ringtone & Dialing Sound",
                    subtitle = "Play your phone ringtone and vibration for incoming calls",
                    checked = callRingtoneEnabled,
                    onCheckedChange = onToggleCallRingtone,
                    testTag = "settings_call_ringtone_switch"
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Filled.Notifications,
                    title = "Test Call Ringtone",
                    subtitle = "Tap to preview your incoming call ringtone sound",
                    onClick = {
                        CallRingtonePlayer.playTestRingtone(context)
                        onNotifyToast("Playing call ringtone preview…")
                    },
                    testTag = "settings_test_ringtone_row"
                )
            }
            item {
                val currentSound = userPrivate?.notificationSound ?: "chime"
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notification Tone", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (notifGranted) "System notifications permitted (tap to manage)" else "Tap Allow to enable Android notifications",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable {
                                    BackgroundPermissionHelper.openAppNotificationSettings(context)
                                }
                            )
                        }
                        if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            TextButton(onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                Text("Allow")
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("chime" to "Chime", "emerald" to "Emerald", "pulse" to "Pulse", "silent" to "Silent").forEach { (id, label) ->
                            FilterChip(
                                selected = currentSound == id,
                                onClick = { onUpdateNotificationsAndStorage(id, null, null, null, null, null) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
            item {
                SettingsRow(
                    icon = Icons.Filled.Router,
                    title = "WebRTC TURN Server",
                    subtitle = userPrivate?.turnServerUrl?.takeIf { it.isNotBlank() } ?: "Using Public Google STUN (tap to add custom TURN)",
                    onClick = { showTurnDialog = true }
                )
            }

            // Storage & Language
            item { SettingsSectionHeader("Storage, Data & Language") }
            item {
                val autoDl = userPrivate?.autoDownloadMedia ?: "wifi"
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text("Auto-Download Media", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("wifi" to "Wi-Fi Only", "always" to "Always", "never" to "Never").forEach { (id, label) ->
                            FilterChip(
                                selected = autoDl == id,
                                onClick = { onUpdateNotificationsAndStorage(null, id, null, null, null, null) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
            item {
                SettingsRow(
                    icon = Icons.Filled.CleaningServices,
                    title = "Clear Local Cache",
                    subtitle = "Current cache: ${Formatter.formatShortFileSize(context, cacheBytes)}",
                    onClick = {
                        cacheBytes = prefs.clearLocalCache()
                        onNotifyToast("Local cache cleared")
                    }
                )
            }
            item {
                val lang = userPrivate?.languageCode ?: "en"
                SettingsRow(
                    icon = Icons.Filled.Language,
                    title = "App Language",
                    subtitle = LANGUAGE_OPTIONS.firstOrNull { it.first == lang }?.second ?: "English",
                    onClick = { showLanguageDialog = true }
                )
            }
            item {
                SettingsRow(
                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                    title = "Help & Backend Setup Info",
                    subtitle = "MS Messenger v1.0 • WebRTC + Firestore",
                    onClick = { showHelpDialog = true }
                )
            }

            // Session Actions
            item {
                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onLogout,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("logout_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Log Out")
                    }
                    Button(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("delete_account_button")
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Delete Account")
                    }
                }
            }
        }
    }

    // Edit Profile Dialog
    if (showEditProfileDialog) {
        var username by remember { mutableStateOf(currentProfile?.username.orEmpty()) }
        var displayName by remember { mutableStateOf(currentProfile?.displayName.orEmpty()) }
        var about by remember { mutableStateOf(currentProfile?.about.orEmpty()) }
        var pickedUri by remember { mutableStateOf<Uri?>(null) }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) pickedUri = uri
        }

        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (pickedUri != null) {
                            AsyncImage(
                                model = pickedUri,
                                contentDescription = "New avatar",
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            AvatarCircle(
                                name = displayName,
                                avatarUrl = currentProfile?.avatarUrl,
                                size = 64.dp
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        OutlinedButton(onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Change Photo")
                        }
                    }
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it.lowercase().replace(Regex("[^a-z0-9_]"), "").take(30) },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(60) },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = about,
                        onValueChange = { about = it.take(160) },
                        label = { Text("About") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEditProfileDialog = false
                        onSaveProfile(username, displayName, about, pickedUri, currentProfile?.avatarUrl)
                    },
                    enabled = username.length >= 3 && displayName.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfileDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Visibility Picker Dialog
    if (visibilityDialogTitle != null) {
        AlertDialog(
            onDismissRequest = { visibilityDialogTitle = null },
            title = { Text(visibilityDialogTitle!!) },
            text = {
                Column {
                    VISIBILITY_OPTIONS.forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    visibilityDialogTitle = null
                                    when (visibilityField) {
                                        "lastSeen" -> onUpdatePrivacy(value, null, null, null, null)
                                        "photo" -> onUpdatePrivacy(null, value, null, null, null)
                                        "about" -> onUpdatePrivacy(null, null, value, null, null)
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = visibilityCurrentValue == value, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { visibilityDialogTitle = null }) { Text("Close") }
            }
        )
    }

    // Blocked Users Dialog
    if (showBlockedDialog) {
        AlertDialog(
            onDismissRequest = { showBlockedDialog = false },
            title = { Text("Blocked Contacts") },
            text = {
                if (blockedUsers.isEmpty()) {
                    Text("You haven't blocked any users.")
                } else {
                    LazyColumn(modifier = Modifier.height(240.dp)) {
                        items(blockedUsers, key = { it.blockedUid }) { b ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarCircle(name = b.displayName, avatarUrl = null, size = 38.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(b.displayName, modifier = Modifier.weight(1f))
                                TextButton(onClick = { onUnblockUser(b.blockedUid) }) {
                                    Text("Unblock")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBlockedDialog = false }) { Text("Done") }
            }
        )
    }

    // Two-Step Verification PIN Dialog
    if (showPinDialog) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Two-Step Verification PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (appLockEnabled) "App Lock is active. Enter a new 4-digit PIN to update, or disable it below."
                        else "Protect MS Messenger with a 4-digit PIN required when opening the app."
                    )
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter(Char::isDigit).take(4) },
                        label = { Text("4-Digit PIN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPinDialog = false
                        onUpdateTwoStepPin(true, pin)
                    },
                    enabled = pin.length == 4
                ) { Text("Enable PIN") }
            },
            dismissButton = {
                Row {
                    if (appLockEnabled) {
                        TextButton(onClick = {
                            showPinDialog = false
                            onUpdateTwoStepPin(false, null)
                        }) { Text("Disable") }
                    }
                    TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
                }
            }
        )
    }

    // Theme Picker Dialog
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Choose Theme") },
            text = {
                Column {
                    listOf("system" to "Follow System", "light" to "Crisp Light Mode", "dark" to "True OLED Dark Mode").forEach { (id, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showThemeDialog = false
                                    onUpdateThemeAndWallpaper(id, null)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = themeMode == id, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text("Close") }
            }
        )
    }

    // Wallpaper Picker Dialog
    if (showWallpaperDialog) {
        AlertDialog(
            onDismissRequest = { showWallpaperDialog = false },
            title = { Text("Chat Wallpaper") },
            text = {
                Column {
                    ChatWallpaperOption.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showWallpaperDialog = false
                                    onUpdateThemeAndWallpaper(null, option.id)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = wallpaperId == option.id, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(option.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWallpaperDialog = false }) { Text("Close") }
            }
        )
    }

    // TURN Server Configuration Dialog
    if (showTurnDialog) {
        var turnUrl by remember { mutableStateOf(userPrivate?.turnServerUrl.orEmpty()) }
        var turnUser by remember { mutableStateOf(userPrivate?.turnUsername.orEmpty()) }
        var turnPass by remember { mutableStateOf(userPrivate?.turnCredential.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showTurnDialog = false },
            title = { Text("Custom WebRTC TURN Server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Public Google STUN is enabled by default. Add a TURN relay URL for calls across strict symmetric NATs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = turnUrl,
                        onValueChange = { turnUrl = it },
                        label = { Text("TURN URI (e.g. turn:host:3478)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = turnUser,
                        onValueChange = { turnUser = it },
                        label = { Text("TURN Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = turnPass,
                        onValueChange = { turnPass = it },
                        label = { Text("TURN Credential") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showTurnDialog = false
                    onUpdateNotificationsAndStorage(null, null, null, turnUrl.trim(), turnUser.trim(), turnPass.trim())
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showTurnDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Language Picker Dialog
    if (showLanguageDialog) {
        val currentLang = userPrivate?.languageCode ?: "en"
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text("Language") },
            text = {
                Column {
                    LANGUAGE_OPTIONS.forEach { (code, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showLanguageDialog = false
                                    onUpdateNotificationsAndStorage(null, null, code, null, null, null)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = currentLang == code, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) { Text("Close") }
            }
        )
    }

    // Exported Backup Dialog
    if (exportedBackupJson != null) {
        AlertDialog(
            onDismissRequest = onClearExportedBackup,
            title = { Text("Chat Backup Ready") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = exportedBackupJson.take(1500) + if (exportedBackupJson.length > 1500) "\n…" else "",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_SUBJECT, "MS Messenger Chat Backup")
                        putExtra(Intent.EXTRA_TEXT, exportedBackupJson)
                    }
                    try {
                        context.startActivity(Intent.createChooser(shareIntent, "Save or Share Chat Backup"))
                    } catch (_: Exception) {
                        onNotifyToast("No app available to share backup")
                    }
                    onClearExportedBackup()
                }) {
                    Icon(Icons.Filled.Share, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Share / Save")
                }
            },
            dismissButton = {
                TextButton(onClick = onClearExportedBackup) { Text("Close") }
            }
        )
    }

    // Help & About Dialog
    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = { Text("About MS Messenger") },
            text = {
                Text(
                    "MS Messenger uses Cloud Firestore for real-time chat sync, presence, 24h status updates, communities, and WebRTC signaling (Google STUN + optional TURN).\n\nFor large media files (>280 KB) and background FCM push alerts, enable Firebase Storage and deploy Cloud Functions as documented in FIREBASE_SETUP.md."
                )
            },
            confirmButton = {
                TextButton(onClick = { showHelpDialog = false }) { Text("OK") }
            }
        )
    }

    // Delete Account Confirmation
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Account Permanently?") },
            text = {
                Text("This permanently deletes your MS Messenger profile, contacts, private preferences, and signs out your account.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
        )
    }
}

@Composable
private fun SettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
