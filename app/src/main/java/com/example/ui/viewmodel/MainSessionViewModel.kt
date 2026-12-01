package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BlockedUser
import com.example.data.CallSession
import com.example.data.Chat
import com.example.data.ChatRepository
import com.example.data.Community
import com.example.data.ContactEntry
import com.example.data.MessengerMediaStorage
import com.example.data.PreferencesManager
import com.example.data.PublicUser
import com.example.data.SocialCallRepository
import com.example.data.StatusUpdate
import com.example.data.StatusView
import com.example.data.UiState
import com.example.data.UserPrivate
import com.example.data.UserRepository
import com.example.data.sha256Hex
import com.example.media.DeviceContactItem
import com.example.notifications.BackgroundPermissionHelper
import com.example.notifications.IncomingAlertCoordinator
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainSessionViewModel(
    val currentUserId: String,
    val currentUserEmail: String,
    private val userRepo: UserRepository,
    private val chatRepo: ChatRepository,
    private val socialCallRepo: SocialCallRepository,
    private val prefs: PreferencesManager
) : ViewModel() {

    val publicProfileState: StateFlow<UiState<PublicUser?>> =
        userRepo.observePublicUser(currentUserId).asUiState("profile")

    val userPrivateState: StateFlow<UiState<UserPrivate?>> =
        userRepo.observeUserPrivate(currentUserId).asUiState("account settings")

    val discoverableUsersState: StateFlow<UiState<List<PublicUser>>> =
        userRepo.observeDiscoverableUsers().asUiState("users")

    val contactsState: StateFlow<UiState<List<ContactEntry>>> =
        userRepo.observeContacts(currentUserId).asUiState("contacts")

    val blockedUsersState: StateFlow<UiState<List<BlockedUser>>> =
        userRepo.observeBlockedUsers(currentUserId).asUiState("blocked users")

    val chatsState: StateFlow<UiState<List<Chat>>> =
        chatRepo.observeChats(currentUserId).asUiState("chats")

    val communitiesState: StateFlow<UiState<List<Community>>> =
        socialCallRepo.observeCommunities(currentUserId).asUiState("communities")

    val statusesState: StateFlow<UiState<List<StatusUpdate>>> =
        socialCallRepo.observeStatuses(currentUserId).asUiState("statuses")

    val callsState: StateFlow<UiState<List<CallSession>>> =
        socialCallRepo.observeCalls(currentUserId).asUiState("calls")

    val themeMode: StateFlow<String> = prefs.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "system")

    val wallpaperId: StateFlow<String> = prefs.wallpaperIdFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "emerald_default")

    val appLockEnabled: StateFlow<Boolean> = prefs.appLockEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val twoStepPinHash: StateFlow<String?> = prefs.twoStepPinHashFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val alwaysOnBackground: StateFlow<Boolean> = prefs.alwaysOnBackgroundFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val callRingtoneEnabled: StateFlow<Boolean> = prefs.callRingtoneEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    private val _appUnlocked = MutableStateFlow(false)
    val appUnlocked: StateFlow<Boolean> = _appUnlocked.asStateFlow()

    private val _selectedChatId = MutableStateFlow<String?>(null)
    val selectedChatId: StateFlow<String?> = _selectedChatId.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _exportedBackupJson = MutableStateFlow<String?>(null)
    val exportedBackupJson: StateFlow<String?> = _exportedBackupJson.asStateFlow()

    fun selectChat(chatId: String?) {
        _selectedChatId.value = chatId
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun unlockWithPin(pin: String): Boolean {
        val savedHash = twoStepPinHash.value
        val ok = savedHash == null || sha256Hex(pin) == savedHash
        if (ok) _appUnlocked.value = true
        return ok
    }

    fun markAppUnlockedIfNotRequired(required: Boolean) {
        if (!required) _appUnlocked.value = true
    }

    private val presenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var presenceHeartbeatJob: Job? = null
    @Volatile
    private var isForegroundPresence = false

    fun setOnlinePresence(online: Boolean) {
        if (online) {
            isForegroundPresence = true
            presenceHeartbeatJob?.cancel()
            presenceHeartbeatJob = viewModelScope.launch {
                while (isForegroundPresence) {
                    userRepo.setOnlineStatus(true)
                    delay(40_000L)
                }
            }
        } else {
            isForegroundPresence = false
            presenceHeartbeatJob?.cancel()
            presenceHeartbeatJob = null
            presenceScope.launch {
                withContext(NonCancellable) {
                    userRepo.setOnlineStatus(false)
                }
            }
        }
    }

    suspend fun searchUsers(query: String): List<PublicUser> =
        userRepo.searchUsersByUsernameOrEmail(query).getOrDefault(emptyList())

    override fun onCleared() {
        presenceHeartbeatJob?.cancel()
        if (isForegroundPresence) {
            isForegroundPresence = false
            presenceScope.launch {
                withContext(NonCancellable) {
                    userRepo.setOnlineStatus(false)
                }
            }.invokeOnCompletion {
                presenceScope.cancel()
            }
        } else {
            presenceScope.cancel()
        }
        super.onCleared()
    }

    fun syncFcmToken(token: String) {
        viewModelScope.launch {
            userRepo.updatePrivatePreferences(fcmToken = token)
        }
    }

    fun saveProfile(
        context: Context,
        username: String,
        displayName: String,
        about: String,
        avatarUri: Uri?,
        existingAvatarUrl: String?,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val avail = userRepo.isUsernameAvailable(username, currentUserId).getOrElse { true }
            if (!avail) {
                _isBusy.value = false
                _snackbarMessage.value = "Username @$username is already taken."
                return@launch
            }
            var finalAvatar = existingAvatarUrl
            if (avatarUri != null) {
                val uploadRes = MessengerMediaStorage.uploadMediaWithFallback(
                    context = context,
                    storageFolder = "avatars/$currentUserId",
                    uri = avatarUri
                )
                uploadRes.onSuccess { finalAvatar = it.url }
                    .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Avatar upload failed" }
            }
            userRepo.createOrUpdateProfile(
                username = username,
                displayName = displayName,
                about = about,
                avatarUrl = finalAvatar,
                email = currentUserEmail
            ).onSuccess {
                _snackbarMessage.value = "Profile saved"
                onDone()
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to save profile"
            }
            _isBusy.value = false
        }
    }

    fun startDirectChat(peer: PublicUser, onOpenChat: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            userRepo.addOrUpdateContact(peer)
            chatRepo.getOrCreateDirectChat(peer.userId)
                .onSuccess { chatId ->
                    _selectedChatId.value = chatId
                    onOpenChat(chatId)
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Could not open chat"
                }
            _isBusy.value = false
        }
    }

    fun createGroup(
        context: Context,
        title: String,
        description: String,
        memberUids: List<String>,
        avatarUri: Uri?,
        communityId: String? = null,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            var avatarUrl: String? = null
            if (avatarUri != null) {
                MessengerMediaStorage.uploadMediaWithFallback(
                    context = context,
                    storageFolder = "avatars/$currentUserId",
                    uri = avatarUri
                ).onSuccess { avatarUrl = it.url }
            }
            chatRepo.createGroupChat(
                title = title,
                description = description.ifBlank { null },
                avatarUrl = avatarUrl,
                memberUids = memberUids,
                communityId = communityId
            ).onSuccess { chatId ->
                _selectedChatId.value = chatId
                _snackbarMessage.value = "Group \"$title\" created"
                onCreated(chatId)
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to create group"
            }
            _isBusy.value = false
        }
    }

    fun joinGroupByInvite(code: String, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            chatRepo.joinGroupByInviteCode(code)
                .onSuccess { chatId ->
                    _selectedChatId.value = chatId
                    _snackbarMessage.value = "Joined group!"
                    onJoined(chatId)
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Invalid or expired invite code"
                }
            _isBusy.value = false
        }
    }

    fun createCommunity(name: String, description: String, memberUids: List<String>) {
        viewModelScope.launch {
            _isBusy.value = true
            socialCallRepo.createCommunity(name, description, memberUids, chatRepo)
                .onSuccess { _snackbarMessage.value = "Community \"$name\" created" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to create community" }
            _isBusy.value = false
        }
    }

    fun linkGroupToCommunity(community: Community, groupId: String) {
        viewModelScope.launch {
            socialCallRepo.linkGroupToCommunity(community, groupId)
                .onSuccess { _snackbarMessage.value = "Group linked to ${community.name}" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to link group" }
        }
    }

    fun leaveCommunity(community: Community) {
        viewModelScope.launch {
            socialCallRepo.leaveCommunity(community)
                .onSuccess { _snackbarMessage.value = "Left ${community.name}" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to leave community" }
        }
    }

    fun postStatus(
        context: Context,
        ownerName: String,
        ownerAvatarUrl: String?,
        type: String,
        text: String,
        caption: String?,
        mediaUri: Uri?,
        bgHex: String,
        privacyMode: String,
        selectedAudienceUids: List<String>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            var mediaUrl: String? = null
            if (mediaUri != null) {
                val res = MessengerMediaStorage.uploadMediaWithFallback(
                    context = context,
                    storageFolder = "statuses/$currentUserId",
                    uri = mediaUri
                )
                if (res.isFailure) {
                    _isBusy.value = false
                    _snackbarMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Media upload failed"
                    return@launch
                }
                mediaUrl = res.getOrNull()?.url
            }

            val allContacts = (contactsState.value as? UiState.Success)?.data.orEmpty().map { it.contactUid }
            val allowedViewers = when (privacyMode) {
                "include" -> selectedAudienceUids
                "exclude" -> allContacts.filter { it !in selectedAudienceUids }
                else -> allContacts
            }

            socialCallRepo.postStatus(
                ownerName = ownerName,
                ownerAvatarUrl = ownerAvatarUrl,
                type = type,
                text = text,
                caption = caption,
                mediaUrl = mediaUrl,
                backgroundColorHex = bgHex,
                privacyMode = privacyMode,
                allowedViewerUids = allowedViewers
            ).onSuccess {
                _snackbarMessage.value = "Status posted for 24 hours"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to post status"
            }
            _isBusy.value = false
        }
    }

    fun markStatusViewed(status: StatusUpdate, viewerName: String, viewerAvatarUrl: String?) {
        viewModelScope.launch {
            socialCallRepo.recordStatusView(status, viewerName, viewerAvatarUrl)
        }
    }

    fun observeStatusViews(statusId: String): Flow<List<StatusView>> =
        socialCallRepo.observeStatusViews(statusId, currentUserId)

    fun deleteStatus(statusId: String) {
        viewModelScope.launch {
            socialCallRepo.deleteStatus(statusId)
                .onSuccess { _snackbarMessage.value = "Status deleted" }
        }
    }

    fun toggleMuteStatusContact(contactUid: String, muted: Boolean) {
        viewModelScope.launch {
            userRepo.toggleMuteContactStatus(contactUid, muted)
        }
    }

    fun syncDeviceContacts(deviceContacts: List<DeviceContactItem>) {
        viewModelScope.launch {
            val users = (discoverableUsersState.value as? UiState.Success)?.data.orEmpty()
            var matched = 0
            deviceContacts.forEach { dc ->
                val hash = sha256Hex(dc.phoneOrEmail)
                val match = users.firstOrNull { it.emailHash == hash }
                if (match != null) {
                    userRepo.addOrUpdateContact(match)
                    matched++
                }
            }
            _snackbarMessage.value = "Synced contacts: $matched registered MS Messenger users found"
        }
    }

    fun blockUser(targetUid: String, displayName: String, reason: String?) {
        viewModelScope.launch {
            userRepo.blockUser(targetUid, displayName, reason)
                .onSuccess { _snackbarMessage.value = "$displayName blocked" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to block user" }
        }
    }

    fun unblockUser(targetUid: String) {
        viewModelScope.launch {
            userRepo.unblockUser(targetUid)
                .onSuccess { _snackbarMessage.value = "User unblocked" }
        }
    }

    fun reportUser(targetUid: String, reason: String, details: String?) {
        viewModelScope.launch {
            userRepo.reportUser(targetUid, reason, details)
                .onSuccess { _snackbarMessage.value = "Report submitted" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to submit report" }
        }
    }

    fun updateThemeAndWallpaper(theme: String? = null, wallpaper: String? = null) {
        viewModelScope.launch {
            if (theme != null) prefs.setThemeMode(theme)
            if (wallpaper != null) prefs.setWallpaperId(wallpaper)
            userRepo.updatePrivatePreferences(themeMode = theme, wallpaperId = wallpaper)
        }
    }

    fun updatePrivacy(
        lastSeen: String? = null,
        photo: String? = null,
        about: String? = null,
        discoverable: Boolean? = null,
        readReceipts: Boolean? = null
    ) {
        viewModelScope.launch {
            userRepo.updatePrivacyControls(
                privacyLastSeen = lastSeen,
                privacyPhoto = photo,
                privacyAbout = about,
                discoverable = discoverable,
                readReceiptsEnabled = readReceipts
            ).onSuccess { _snackbarMessage.value = "Privacy updated" }
        }
    }

    fun updateTwoStepPin(enabled: Boolean, pin: String?) {
        viewModelScope.launch {
            val hash = if (enabled && !pin.isNullOrBlank()) sha256Hex(pin) else null
            prefs.setAppLock(enabled, hash)
            if (enabled) _appUnlocked.value = true
            userRepo.updatePrivacyControls(appLockEnabled = enabled, twoStepPinHash = hash)
                .onSuccess {
                    _snackbarMessage.value = if (enabled) "App Lock & Two-Step PIN enabled" else "App Lock disabled"
                }
        }
    }

    fun updateNotificationsAndStorage(
        sound: String? = null,
        autoDownload: String? = null,
        languageCode: String? = null,
        turnUrl: String? = null,
        turnUser: String? = null,
        turnPass: String? = null
    ) {
        viewModelScope.launch {
            if (sound != null) prefs.setNotificationSound(sound)
            if (autoDownload != null) prefs.setAutoDownload(autoDownload)
            if (languageCode != null) prefs.setLanguageCode(languageCode)
            userRepo.updatePrivatePreferences(
                notificationSound = sound,
                autoDownloadMedia = autoDownload,
                languageCode = languageCode,
                turnServerUrl = turnUrl,
                turnUsername = turnUser,
                turnCredential = turnPass
            ).onSuccess { _snackbarMessage.value = "Settings saved" }
        }
    }

    fun setAlwaysOnBackground(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAlwaysOnBackground(enabled)
            BackgroundPermissionHelper.syncBackgroundServiceState(
                context = context,
                enabled = enabled,
                isSignedIn = true
            )
            _snackbarMessage.value = if (enabled) {
                "Always-on background sync enabled"
            } else {
                "Always-on background sync paused"
            }
        }
    }

    fun setCallRingtoneEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setCallRingtoneEnabled(enabled)
            IncomingAlertCoordinator.setCallRingtoneEnabled(enabled)
            _snackbarMessage.value = if (enabled) {
                "Call ringtone enabled"
            } else {
                "Call ringtone muted"
            }
        }
    }

    fun exportChatBackup() {
        viewModelScope.launch {
            _isBusy.value = true
            chatRepo.exportChatBackupJson(currentUserId)
                .onSuccess { json -> _exportedBackupJson.value = json }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Export failed" }
            _isBusy.value = false
        }
    }

    fun clearExportedBackup() {
        _exportedBackupJson.value = null
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            userRepo.deleteAccountData()
                .onSuccess { onDeleted() }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Re-authentication may be required to delete account"
                }
            _isBusy.value = false
        }
    }

    fun toggleChatFlag(chat: Chat, flag: String) {
        viewModelScope.launch {
            chatRepo.toggleChatFlag(chat, flag)
        }
    }

    private fun <T> Flow<T>.asUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w("MainSessionVM", "Error observing $label", root)
                emit(UiState.Error(root.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )
}
