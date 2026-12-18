package com.pulse.app.data

import android.net.Uri
import com.pulse.app.model.MediaType
import com.pulse.app.model.SocialState
import com.pulse.app.model.UserSettings
import kotlinx.coroutines.flow.StateFlow

enum class ConnectionKind(val wire: String) {
    FOLLOWERS("followers"),
    FOLLOWING("following"),
}

object StateKeys {
    const val FEED = "feed"
    const val EXPLORE = "explore"
    const val REELS = "reels"
    const val SAVED = "saved"
    const val STORIES = "stories"
    const val ACTIVITY = "activity"
    const val CHATS = "chats"
    const val SEARCH = "search"
    const val UPLOAD = "upload"
    const val PROFILE_SAVE = "profileSave"
    const val SETTINGS = "settings"

    fun profile(userId: String) = "profile:$userId"
    fun post(postId: String) = "post:$postId"
    fun comments(postId: String) = "comments:$postId"
    fun messages(chatId: String) = "messages:$chatId"
    fun connections(userId: String, kind: ConnectionKind) = "${kind.wire}:$userId"
}

interface SocialRepository {
    val state: StateFlow<SocialState>

    suspend fun initialize()
    fun clearAuthError()
    fun dismissMessage()
    suspend fun signIn(email: String, password: String): Boolean
    suspend fun signUp(displayName: String, username: String, email: String, password: String): Boolean
    suspend fun signOut()

    suspend fun refreshFeed()
    suspend fun refreshExplore()
    suspend fun refreshReels()
    suspend fun refreshSaved()
    suspend fun refreshStories()
    suspend fun refreshActivity()
    suspend fun refreshChats()
    suspend fun loadProfile(userId: String)
    suspend fun loadPost(postId: String)
    suspend fun loadComments(postId: String)
    suspend fun loadMessages(chatId: String)
    suspend fun loadConnections(userId: String, kind: ConnectionKind)
    suspend fun searchUsers(query: String)

    suspend fun toggleLike(postId: String)
    suspend fun toggleSave(postId: String)
    suspend fun toggleFollow(userId: String)
    suspend fun respondFollowRequest(notificationId: String, actorId: String, accept: Boolean)
    suspend fun addComment(postId: String, text: String, parentId: String? = null)
    suspend fun deleteComment(postId: String, commentId: String)
    suspend fun markStorySeen(storyId: String)
    suspend fun deleteStory(storyId: String)

    suspend fun createPost(uri: Uri, mediaType: MediaType, caption: String, location: String): Boolean
    suspend fun updatePostCaption(postId: String, caption: String)
    suspend fun deletePost(postId: String)
    suspend fun createStory(uri: Uri, mediaType: MediaType, caption: String): Boolean

    suspend fun getOrCreateChat(peerId: String): String?
    suspend fun sendMessage(chatId: String, peerId: String, text: String)
    suspend fun markConversationRead(chatId: String)

    suspend fun markActivityRead(notificationId: String)
    suspend fun markAllActivityRead()

    suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarUri: Uri?,
    ): Boolean
    suspend fun updateSettings(settings: UserSettings): Boolean
}
