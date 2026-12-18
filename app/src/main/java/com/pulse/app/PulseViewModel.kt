package com.pulse.app

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulse.app.data.ConnectionKind
import com.pulse.app.data.SocialRepository
import com.pulse.app.model.MediaType
import com.pulse.app.model.SocialState
import com.pulse.app.model.UserSettings
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class PulseViewModel(
    private val repository: SocialRepository,
) : ViewModel() {

    val state: StateFlow<SocialState> = repository.state

    init {
        viewModelScope.launch { repository.initialize() }
    }

    private fun launchAction(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    // Auth
    fun clearAuthError() = repository.clearAuthError()
    fun dismissMessage() = repository.dismissMessage()
    fun signIn(email: String, password: String) = launchAction { repository.signIn(email, password) }
    fun signUp(displayName: String, username: String, email: String, password: String) =
        launchAction { repository.signUp(displayName, username, email, password) }
    fun signOut() = launchAction { repository.signOut() }

    // Loading data
    fun refreshFeed() = launchAction { repository.refreshFeed() }
    fun refreshExplore() = launchAction { repository.refreshExplore() }
    fun refreshReels() = launchAction { repository.refreshReels() }
    fun refreshSaved() = launchAction { repository.refreshSaved() }
    fun refreshStories() = launchAction { repository.refreshStories() }
    fun refreshActivity() = launchAction { repository.refreshActivity() }
    fun refreshChats() = launchAction { repository.refreshChats() }
    fun loadProfile(userId: String) = launchAction { repository.loadProfile(userId) }
    fun loadPost(postId: String) = launchAction { repository.loadPost(postId) }
    fun loadComments(postId: String) = launchAction { repository.loadComments(postId) }
    fun loadMessages(chatId: String) = launchAction { repository.loadMessages(chatId) }
    fun loadConnections(userId: String, kind: ConnectionKind) =
        launchAction { repository.loadConnections(userId, kind) }
    fun searchUsers(query: String) = launchAction { repository.searchUsers(query) }

    // Posts and social actions
    fun toggleLike(postId: String) = launchAction { repository.toggleLike(postId) }
    fun toggleSave(postId: String) = launchAction { repository.toggleSave(postId) }
    fun toggleFollow(userId: String) = launchAction { repository.toggleFollow(userId) }
    fun respondFollowRequest(notificationId: String, actorId: String, accept: Boolean) =
        launchAction { repository.respondFollowRequest(notificationId, actorId, accept) }
    fun addComment(postId: String, text: String, parentId: String? = null) =
        launchAction { repository.addComment(postId, text, parentId) }
    fun deleteComment(postId: String, commentId: String) =
        launchAction { repository.deleteComment(postId, commentId) }
    fun markStorySeen(storyId: String) = launchAction { repository.markStorySeen(storyId) }
    fun deleteStory(storyId: String) = launchAction { repository.deleteStory(storyId) }
    fun updatePostCaption(postId: String, caption: String) =
        launchAction { repository.updatePostCaption(postId, caption) }
    fun deletePost(postId: String) = launchAction { repository.deletePost(postId) }

    suspend fun createPost(uri: Uri, mediaType: MediaType, caption: String, location: String): Boolean =
        repository.createPost(uri, mediaType, caption, location)

    suspend fun createStory(uri: Uri, mediaType: MediaType, caption: String): Boolean =
        repository.createStory(uri, mediaType, caption)

    // Messaging
    suspend fun getOrCreateChat(peerId: String): String? = repository.getOrCreateChat(peerId)
    fun sendMessage(chatId: String, peerId: String, text: String) =
        launchAction { repository.sendMessage(chatId, peerId, text) }
    fun markConversationRead(chatId: String) = launchAction { repository.markConversationRead(chatId) }

    // Notifications
    fun markActivityRead(notificationId: String) = launchAction { repository.markActivityRead(notificationId) }
    fun markAllActivityRead() = launchAction { repository.markAllActivityRead() }

    // Profile and settings
    suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarUri: Uri?,
    ): Boolean = repository.updateProfile(displayName, username, bio, avatarUri)

    fun updateSettings(settings: UserSettings) = launchAction { repository.updateSettings(settings) }
}
