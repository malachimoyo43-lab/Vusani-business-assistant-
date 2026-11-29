package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.NotificationHelper
import com.example.data.model.ChatConversation
import com.example.data.model.ChatMessage
import com.example.data.model.UiState
import com.example.data.repository.VusaniRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "ConnectVM"

class ConnectViewModel(
    private val repository: VusaniRepository,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var hasInitializedConversations = false
    private val lastSeenTimestamps = mutableMapOf<String, Long>()

    var notificationsAllowed: Boolean = true

    val conversationsState: StateFlow<UiState<List<ChatConversation>>> =
        repository.observeConversations(currentUserId)
            .onEach { list ->
                if (!hasInitializedConversations) {
                    list.forEach { conv ->
                        lastSeenTimestamps[conv.id] = conv.lastMessageAt?.seconds ?: 0L
                    }
                    hasInitializedConversations = true
                } else if (notificationsAllowed) {
                    list.forEach { conv ->
                        val ts = conv.lastMessageAt?.seconds ?: 0L
                        val prevTs = lastSeenTimestamps[conv.id] ?: 0L
                        if (ts > prevTs && conv.id != _activeConversationId.value) {
                            val otherId = conv.participantIds.firstOrNull { it != currentUserId } ?: ""
                            val otherName = conv.participantNames[otherId] ?: "Entrepreneur"
                            NotificationHelper.notifyNewMessage(
                                context = appContext,
                                senderName = otherName,
                                preview = conv.lastMessage,
                                conversationId = conv.id
                            )
                        }
                        lastSeenTimestamps[conv.id] = ts
                    }
                }
            }
            .map<List<ChatConversation>, UiState<List<ChatConversation>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing conversations", root)
                emit(UiState.Error(root.localizedMessage ?: "Failed to load conversations."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        _activeConversationId.flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(convId, currentUserId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Error observing messages", root)
                        emit(UiState.Error(root.localizedMessage ?: "Failed to load messages."))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    fun openConversation(conversationId: String?) {
        _activeConversationId.value = conversationId
        _errorMessage.value = null
    }

    fun startConversationWithSeller(
        otherUserId: String,
        otherUserName: String,
        currentUserName: String,
        listingId: String? = null,
        listingTitle: String? = null,
        onOpened: (String) -> Unit
    ) {
        viewModelScope.launch {
            _errorMessage.value = null
            val res = repository.getOrCreateConversation(
                otherUserId = otherUserId,
                otherUserName = otherUserName,
                currentUserName = currentUserName,
                listingId = listingId,
                listingTitle = listingTitle
            )
            res.fold(
                onSuccess = { convId ->
                    _activeConversationId.value = convId
                    onOpened(convId)
                },
                onFailure = { e ->
                    _errorMessage.value = e.localizedMessage ?: "Could not open chat."
                }
            )
        }
    }

    fun sendMessage(
        conversation: ChatConversation,
        senderName: String,
        text: String,
        imagePayload: String?,
        onSent: () -> Unit
    ) {
        if (text.trim().isEmpty() && imagePayload.isNullOrBlank()) {
            _errorMessage.value = "Type a message or attach an image (max 5 MB)."
            return
        }
        viewModelScope.launch {
            _isSending.value = true
            _errorMessage.value = null
            val res = repository.sendMessage(
                conversationId = conversation.id,
                participantIds = conversation.participantIds,
                senderName = senderName,
                text = text,
                imagePayload = imagePayload
            )
            _isSending.value = false
            res.fold(
                onSuccess = { onSent() },
                onFailure = { e ->
                    _errorMessage.value = e.localizedMessage ?: "Message failed to send."
                }
            )
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }
}
