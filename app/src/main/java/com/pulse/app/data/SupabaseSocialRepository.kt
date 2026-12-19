package com.pulse.app.data

import android.content.Context
import android.net.Uri
import com.pulse.app.model.MediaType
import com.pulse.app.model.SocialState
import com.pulse.app.model.UserSettings
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SupabaseSocialRepository(
    private val context: Context,
    private val client: SupabaseClient = SupabaseClientProvider.client
) : SocialRepository {

    private val _state = MutableStateFlow(SocialState())
    override val state: StateFlow<SocialState> = _state.asStateFlow()

    override suspend fun initialize() {
        // TODO: restore session / initial state
    }

    override fun clearAuthError() {}
    override fun dismissMessage() {}

    override suspend fun signIn(email: String, password: String): Boolean = runCatching {
        client.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
        true
    }.getOrDefault(false)

    override suspend fun signUp(
        displayName: String,
        username: String,
        email: String,
        password: String
    ): Boolean = runCatching {
        client.auth.signUpWith(Email) {
            this.email = email
            this.password = password
        }
        true
    }.getOrDefault(false)

    override suspend fun signOut() {
        runCatching { client.auth.signOut() }
    }

    override suspend fun refreshFeed() {}
    override suspend fun refreshExplore() {}
    override suspend fun refreshReels() {}
    override suspend fun refreshSaved() {}
    override suspend fun refreshStories() {}
    override suspend fun refreshActivity() {}
    override suspend fun refreshChats() {}
    override suspend fun loadProfile(userId: String) {}
    override suspend fun loadPost(postId: String) {}
    override suspend fun loadComments(postId: String) {}
    override suspend fun loadMessages(chatId: String) {}
    override suspend fun loadConnections(userId: String, kind: ConnectionKind) {}
    override suspend fun searchUsers(query: String) {}
    override suspend fun toggleLike(postId: String) {}
    override suspend fun toggleSave(postId: String) {}
    override suspend fun toggleFollow(userId: String) {}
    override suspend fun respondFollowRequest(notificationId: String, actorId: String, accept: Boolean) {}
    override suspend fun addComment(postId: String, text: String, parentId: String?) {}
    override suspend fun deleteComment(postId: String, commentId: String) {}
    override suspend fun markStorySeen(storyId: String) {}
    override suspend fun deleteStory(storyId: String) {}
    override suspend fun createPost(uri: Uri, mediaType: MediaType, caption: String, location: String): Boolean = false
    override suspend fun updatePostCaption(postId: String, caption: String) {}
    override suspend fun deletePost(postId: String) {}
    override suspend fun createStory(uri: Uri, mediaType: MediaType, caption: String): Boolean = false
    override suspend fun getOrCreateChat(peerId: String): String? = null
    override suspend fun sendMessage(chatId: String, peerId: String, text: String) {}
    override suspend fun markConversationRead(chatId: String) {}
    override suspend fun markActivityRead(notificationId: String) {}
    override suspend fun markAllActivityRead() {}
    override suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarUri: Uri?
    ): Boolean = false
    override suspend fun updateSettings(settings: UserSettings): Boolean = false
}
