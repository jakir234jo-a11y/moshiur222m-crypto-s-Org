package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.Chat
import com.example.data.ChatMessage
import com.example.data.ChatRepository
import com.example.data.MessengerMediaStorage
import com.example.data.UiState
import com.example.media.DeviceHelpers
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class ChatDetailViewModel(
    private val currentUserId: String,
    private val chatRepo: ChatRepository
) : ViewModel() {

    private val _chatId = MutableStateFlow("")
    private var typingDebounceJob: Job? = null

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val chatState: StateFlow<Chat?> = _chatId
        .flatMapLatest { id ->
            if (id.isBlank()) flowOf(null) else chatRepo.observeChat(id, currentUserId)
        }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w("ChatDetailVM", "Error observing chat", fsError ?: error)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val messagesState: StateFlow<UiState<List<ChatMessage>>> = _chatId
        .flatMapLatest { id ->
            if (id.isBlank()) flowOf(emptyList()) else chatRepo.observeMessages(id, currentUserId)
        }
        .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            emit(UiState.Error(root.message ?: "Failed to observe messages"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _replyingTo = MutableStateFlow<ChatMessage?>(null)
    val replyingTo: StateFlow<ChatMessage?> = _replyingTo.asStateFlow()

    private val _editingMessage = MutableStateFlow<ChatMessage?>(null)
    val editingMessage: StateFlow<ChatMessage?> = _editingMessage.asStateFlow()

    private val _uploadProgress = MutableStateFlow<Float?>(null)
    val uploadProgress: StateFlow<Float?> = _uploadProgress.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    fun openChat(chatId: String) {
        if (_chatId.value != chatId) {
            _chatId.value = chatId
            _replyingTo.value = null
            _editingMessage.value = null
        }
    }

    fun clearError() {
        _errorBanner.value = null
    }

    fun setReplyingTo(msg: ChatMessage?) {
        _replyingTo.value = msg
        _editingMessage.value = null
    }

    fun setEditingMessage(msg: ChatMessage?) {
        _editingMessage.value = msg
        _replyingTo.value = null
    }

    fun markMessagesRead(chat: Chat, messages: List<ChatMessage>, sendReadReceipts: Boolean) {
        viewModelScope.launch {
            chatRepo.markChatRead(chat, messages, sendReadReceipts)
        }
    }

    fun onComposerTextChanged(chat: Chat?, text: String) {
        val activeChat = chat ?: return
        typingDebounceJob?.cancel()
        if (text.isNotBlank()) {
            viewModelScope.launch { chatRepo.setTypingStatus(activeChat, true) }
            typingDebounceJob = viewModelScope.launch {
                delay(2500L)
                chatRepo.setTypingStatus(activeChat, false)
            }
        } else {
            viewModelScope.launch { chatRepo.setTypingStatus(activeChat, false) }
        }
    }

    fun sendTextOrEdit(chat: Chat, senderName: String, rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val editing = _editingMessage.value
        val reply = _replyingTo.value
        _editingMessage.value = null
        _replyingTo.value = null

        viewModelScope.launch {
            if (editing != null) {
                chatRepo.editMessage(chat.id, editing.id, text)
                    .onFailure { _errorBanner.value = it.localizedMessage ?: "Failed to edit message" }
            } else {
                chatRepo.sendMessage(
                    chat = chat,
                    senderName = senderName,
                    type = "text",
                    text = text,
                    replyTo = reply
                ).onFailure { _errorBanner.value = it.localizedMessage ?: "Failed to send message" }
            }
        }
    }

    fun sendStickerOrGif(chat: Chat, senderName: String, type: String, content: String, url: String? = null) {
        viewModelScope.launch {
            chatRepo.sendMessage(
                chat = chat,
                senderName = senderName,
                type = type,
                text = content,
                mediaUrl = url
            ).onFailure { _errorBanner.value = it.localizedMessage ?: "Failed to send $type" }
        }
    }

    fun sendMediaFromUri(
        context: Context,
        chat: Chat,
        senderName: String,
        uri: Uri,
        forcedType: String? = null
    ) {
        viewModelScope.launch {
            _uploadProgress.value = 0.05f
            val res = MessengerMediaStorage.uploadMediaWithFallback(
                context = context,
                storageFolder = "chats/${chat.id}/$currentUserId",
                uri = uri,
                onProgress = { _uploadProgress.value = it }
            )
            _uploadProgress.value = null
            res.onSuccess { uploaded ->
                val resolvedType = forcedType ?: when {
                    uploaded.mimeType.startsWith("image/") -> "image"
                    uploaded.mimeType.startsWith("video/") -> "video"
                    uploaded.mimeType.startsWith("audio/") -> "audio"
                    else -> "document"
                }
                chatRepo.sendMessage(
                    chat = chat,
                    senderName = senderName,
                    type = resolvedType,
                    text = uploaded.fileName,
                    mediaUrl = uploaded.url,
                    mediaName = uploaded.fileName,
                    mediaMime = uploaded.mimeType,
                    mediaSizeBytes = uploaded.sizeBytes,
                    replyTo = _replyingTo.value
                ).onFailure {
                    _errorBanner.value = it.localizedMessage ?: "Failed to send attachment"
                }
                _replyingTo.value = null
            }.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Failed to upload file"
            }
        }
    }

    fun sendVoiceClip(chat: Chat, senderName: String, file: File, durationMs: Long) {
        viewModelScope.launch {
            _uploadProgress.value = 0.1f
            val res = MessengerMediaStorage.uploadVoiceFileWithFallback(
                file = file,
                storageFolder = "chats/${chat.id}/$currentUserId",
                onProgress = { _uploadProgress.value = it }
            )
            _uploadProgress.value = null
            res.onSuccess { uploaded ->
                chatRepo.sendMessage(
                    chat = chat,
                    senderName = senderName,
                    type = "voice",
                    text = "Voice message",
                    mediaUrl = uploaded.url,
                    mediaName = uploaded.fileName,
                    mediaMime = uploaded.mimeType,
                    mediaSizeBytes = uploaded.sizeBytes,
                    mediaDurationMs = durationMs
                ).onFailure {
                    _errorBanner.value = it.localizedMessage ?: "Failed to send voice message"
                }
            }.onFailure {
                _errorBanner.value = it.localizedMessage ?: "Voice upload failed"
            }
            file.delete()
        }
    }

    fun sendCurrentLocation(context: Context, chat: Chat, senderName: String) {
        viewModelScope.launch {
            val loc = DeviceHelpers.getCurrentLocation(context)
            if (loc == null) {
                _errorBanner.value = "Unable to get current location. Ensure location services are enabled."
                return@launch
            }
            chatRepo.sendMessage(
                chat = chat,
                senderName = senderName,
                type = "location",
                text = "Shared location: ${loc.label}",
                locationLat = loc.latitude,
                locationLng = loc.longitude,
                locationLabel = loc.label
            ).onFailure {
                _errorBanner.value = it.localizedMessage ?: "Failed to share location"
            }
        }
    }

    fun sendContactCard(chat: Chat, senderName: String, contactName: String, contactUid: String?) {
        viewModelScope.launch {
            chatRepo.sendMessage(
                chat = chat,
                senderName = senderName,
                type = "contact",
                text = "Contact: $contactName",
                contactName = contactName,
                contactUid = contactUid
            )
        }
    }

    fun forwardMessage(targetChat: Chat, senderName: String, msg: ChatMessage) {
        viewModelScope.launch {
            chatRepo.sendMessage(
                chat = targetChat,
                senderName = senderName,
                type = msg.type,
                text = msg.text,
                mediaUrl = msg.mediaUrl,
                mediaName = msg.mediaName,
                mediaMime = msg.mediaMime,
                mediaSizeBytes = msg.mediaSizeBytes,
                mediaDurationMs = msg.mediaDurationMs,
                locationLat = msg.locationLat,
                locationLng = msg.locationLng,
                locationLabel = msg.locationLabel,
                contactName = msg.contactName,
                contactUid = msg.contactUid,
                forwarded = true
            ).onFailure {
                _errorBanner.value = it.localizedMessage ?: "Forward failed"
            }
        }
    }

    fun toggleReaction(chatId: String, msg: ChatMessage, emoji: String) {
        viewModelScope.launch { chatRepo.toggleReaction(chatId, msg, emoji) }
    }

    fun toggleStar(chatId: String, msg: ChatMessage) {
        viewModelScope.launch { chatRepo.toggleStarMessage(chatId, msg) }
    }

    fun deleteForEveryone(chatId: String, msg: ChatMessage) {
        viewModelScope.launch { chatRepo.deleteMessageForEveryone(chatId, msg.id) }
    }

    fun deleteForMe(chat: Chat, msg: ChatMessage) {
        viewModelScope.launch { chatRepo.deleteMessageForMe(chat, msg) }
    }

    fun updateGroupSettings(
        chatId: String,
        title: String? = null,
        description: String? = null,
        participantUids: List<String>? = null,
        adminUids: List<String>? = null,
        announcementsOnly: Boolean? = null,
        inviteEnabled: Boolean? = null,
        disappearingSeconds: Long? = null
    ) {
        viewModelScope.launch {
            chatRepo.updateGroupSettings(
                chatId = chatId,
                title = title,
                description = description,
                participantUids = participantUids,
                adminUids = adminUids,
                announcementsOnly = announcementsOnly,
                inviteEnabled = inviteEnabled,
                disappearingSeconds = disappearingSeconds
            ).onFailure { _errorBanner.value = it.localizedMessage ?: "Failed to update group" }
        }
    }

    fun leaveGroup(chat: Chat, onDone: () -> Unit) {
        viewModelScope.launch {
            chatRepo.leaveGroup(chat).onSuccess { onDone() }
        }
    }

    fun deleteGroup(chatId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            chatRepo.deleteGroup(chatId).onSuccess { onDone() }
        }
    }
}
