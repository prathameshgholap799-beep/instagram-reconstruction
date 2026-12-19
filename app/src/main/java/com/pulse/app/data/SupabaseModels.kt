package com.pulse.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProfileDto(
    val id: String,
    val username: String,
    @SerialName("full_name") val fullName: String? = null,
    val bio: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("is_private") val isPrivate: Boolean = false,
    @SerialName("is_verified") val isVerified: Boolean = false
)

@Serializable
data class PostDto(
    val id: String? = null,
    @SerialName("user_id") val userId: String,
    val caption: String? = null,
    @SerialName("location_name") val locationName: String? = null,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class LikeInsertDto(
    @SerialName("post_id") val postId: String,
    @SerialName("user_id") val userId: String
)

@Serializable
data class CommentInsertDto(
    @SerialName("post_id") val postId: String,
    @SerialName("user_id") val userId: String,
    val content: String
)

@Serializable
data class FollowInsertDto(
    @SerialName("follower_id") val followerId: String,
    @SerialName("following_id") val followingId: String
)
