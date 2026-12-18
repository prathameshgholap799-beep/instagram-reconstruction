package com.pulse.app.model

enum class AuthStatus { Loading, SignedOut, SignedIn }

enum class MediaType(val wire: String) {
    IMAGE("image"),
    VIDEO("video");

    companion object {
        fun fromWire(value: String?): MediaType = if (value == "video") VIDEO else IMAGE
    }
}

enum class FollowStatus(val wire: String) {
    NONE("none"),
    PENDING("pending"),
    FOLLOWING("following");

    companion object {
        fun fromWire(value: String?): FollowStatus = when (value) {
            "pending" -> PENDING
            "accepted", "following" -> FOLLOWING
            else -> NONE
        }
    }
}

enum class NotificationKind(val wire: String) {
    LIKE("like"),
    COMMENT("comment"),
    FOLLOW("follow"),
    FOLLOW_REQUEST("follow_request"),
    MENTION("mention");

    companion object {
        fun fromWire(value: String?): NotificationKind? = entries.firstOrNull { it.wire == value }
    }
}

data class User(
    val id: String,
    val username: String,
    val displayName: String,
    val bio: String = "",
    val avatarUrl: String? = null,
    val followers: Int? = null,
    val following: Int? = null,
    val followStatus: FollowStatus = FollowStatus.NONE,
    val isVerified: Boolean = false,
    val privateAccount: Boolean = false,
) {
    val isFollowing: Boolean get() = followStatus == FollowStatus.FOLLOWING
    val isRequested: Boolean get() = followStatus == FollowStatus.PENDING
}

data class Post(
    val id: String,
    val authorId: String,
    val mediaUrl: String,
    val mediaType: MediaType = MediaType.IMAGE,
    val caption: String = "",
    val location: String? = null,
    val liked: Boolean = false,
    val likeCount: Int = 0,
    val saved: Boolean = false,
    val commentCount: Int = 0,
    val latestCommentText: String? = null,
    val latestCommentAuthorId: String? = null,
    val createdAt: Long = 0L,
) {
    val isVideo: Boolean get() = mediaType == MediaType.VIDEO
}

data class Comment(
    val id: String,
    val postId: String,
    val authorId: String,
    val text: String,
    val parentId: String? = null,
    val createdAt: Long = 0L,
)

data class Story(
    val id: String,
    val userId: String,
    val mediaUrl: String,
    val mediaType: MediaType = MediaType.IMAGE,
    val caption: String = "",
    val createdAt: Long = 0L,
    val seen: Boolean = false,
)

data class DirectMessage(
    val id: String,
    val senderId: String,
    val text: String,
    val createdAt: Long = 0L,
)

data class Conversation(
    val id: String,
    val participantId: String,
    val lastMessage: DirectMessage? = null,
    val unreadCount: Int = 0,
    val updatedAt: Long = 0L,
)

data class ActivityNotification(
    val id: String,
    val kind: NotificationKind,
    val actorId: String,
    val text: String,
    val targetPostId: String? = null,
    val targetCommentId: String? = null,
    val read: Boolean = false,
    val handled: Boolean = false,
    val createdAt: Long = 0L,
)

data class UserSettings(
    val privateAccount: Boolean = false,
    val activityNotifications: Boolean = true,
    val darkTheme: Boolean = false,
)

data class UploadStatus(
    val label: String,
    val progress: Float? = null,
)

data class SocialState(
    val authStatus: AuthStatus = AuthStatus.Loading,
    val signedIn: Boolean = false,
    val currentUserId: String = "",
    val users: Map<String, User> = emptyMap(),
    val feedPosts: List<Post> = emptyList(),
    val explorePosts: List<Post> = emptyList(),
    val profilePosts: Map<String, List<Post>> = emptyMap(),
    val savedPosts: List<Post> = emptyList(),
    val reels: List<Post> = emptyList(),
    val postCache: Map<String, Post> = emptyMap(),
    val stories: List<Story> = emptyList(),
    val conversations: List<Conversation> = emptyList(),
    val messages: Map<String, List<DirectMessage>> = emptyMap(),
    val comments: Map<String, List<Comment>> = emptyMap(),
    val activity: List<ActivityNotification> = emptyList(),
    val connections: Map<String, List<String>> = emptyMap(),
    val searchResults: List<User> = emptyList(),
    val searchLoading: Boolean = false,
    val settings: UserSettings = UserSettings(),
    val authError: String? = null,
    val authBusy: Boolean = false,
    val loading: Set<String> = emptySet(),
    val errors: Map<String, String> = emptyMap(),
    val uploading: UploadStatus? = null,
    val message: String? = null,
) {
    fun findPost(postId: String): Post? =
        postCache[postId]
            ?: feedPosts.firstOrNull { it.id == postId }
            ?: explorePosts.firstOrNull { it.id == postId }
            ?: reels.firstOrNull { it.id == postId }
            ?: savedPosts.firstOrNull { it.id == postId }
            ?: profilePosts.values.firstNotNullOfOrNull { list -> list.firstOrNull { it.id == postId } }
}
