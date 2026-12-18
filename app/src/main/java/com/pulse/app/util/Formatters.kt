package com.pulse.app.util

import com.pulse.app.model.FollowStatus

object Validators {
    const val MAX_CAPTION = 2200
    const val MAX_COMMENT = 1000
    const val MAX_MESSAGE = 2000
    const val MAX_BIO = 160
    const val MAX_DISPLAY_NAME = 60

    private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    private val USERNAME_REGEX = Regex("^[a-z0-9._]{3,24}$")

    fun normalizeUsername(raw: String): String = raw.trim().lowercase()

    fun emailError(email: String): String? =
        if (!EMAIL_REGEX.matches(email.trim())) "Enter a valid email address." else null

    fun passwordError(password: String): String? =
        if (password.length < 6) "Password must be at least 6 characters." else null

    fun displayNameError(displayName: String): String? {
        val trimmed = displayName.trim()
        return when {
            trimmed.length < 2 -> "Display name must be at least 2 characters."
            trimmed.length > MAX_DISPLAY_NAME -> "Display name must be $MAX_DISPLAY_NAME characters or fewer."
            else -> null
        }
    }

    fun usernameError(raw: String): String? {
        val normalized = normalizeUsername(raw)
        if (!USERNAME_REGEX.matches(normalized)) {
            return "Username must be 3–24 characters using letters, numbers, dots, or underscores."
        }
        if (normalized.startsWith(".") || normalized.endsWith(".") || normalized.contains("..")) {
            return "Username cannot start or end with a dot, or contain two dots in a row."
        }
        return null
    }

    fun captionError(caption: String): String? =
        if (caption.length > MAX_CAPTION) "Caption must be $MAX_CAPTION characters or fewer." else null

    fun commentError(text: String): String? {
        val trimmed = text.trim()
        return when {
            trimmed.isEmpty() -> "Comment cannot be empty."
            trimmed.length > MAX_COMMENT -> "Comment must be $MAX_COMMENT characters or fewer."
            else -> null
        }
    }

    fun messageError(text: String): String? {
        val trimmed = text.trim()
        return when {
            trimmed.isEmpty() -> "Message cannot be empty."
            trimmed.length > MAX_MESSAGE -> "Message must be $MAX_MESSAGE characters or fewer."
            else -> null
        }
    }

    fun bioError(bio: String): String? =
        if (bio.length > MAX_BIO) "Bio must be $MAX_BIO characters or fewer." else null

    /** Deterministic Firestore document id for a one-to-one chat. */
    fun chatId(uidA: String, uidB: String): String = listOf(uidA, uidB).sorted().joinToString("_")

    /** Follow document id: follower_following. */
    fun followId(followerId: String, followingId: String): String = "${followerId}_$followingId"

    fun nextFollowStatus(targetPrivate: Boolean): FollowStatus =
        if (targetPrivate) FollowStatus.PENDING else FollowStatus.FOLLOWING

    fun canViewProfilePosts(targetPrivate: Boolean, isSelf: Boolean, status: FollowStatus): Boolean =
        isSelf || !targetPrivate || status == FollowStatus.FOLLOWING
}

object TimeFormat {
    fun relativeTime(timestamp: Long, now: Long = System.currentTimeMillis()): String {
        if (timestamp <= 0L) return "now"
        val diff = (now - timestamp).coerceAtLeast(0L)
        val minutes = diff / 60_000L
        val hours = diff / 3_600_000L
        val days = diff / 86_400_000L
        return when {
            minutes < 1 -> "now"
            minutes < 60 -> "${minutes}m"
            hours < 24 -> "${hours}h"
            days < 7 -> "${days}d"
            days < 35 -> "${days / 7}w"
            days < 365 -> "${days / 30}mo"
            else -> "${days / 365}y"
        }
    }
}
