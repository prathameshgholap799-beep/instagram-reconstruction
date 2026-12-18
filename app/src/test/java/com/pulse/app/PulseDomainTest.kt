package com.pulse.app

import com.pulse.app.data.ConnectionKind
import com.pulse.app.data.StateKeys
import com.pulse.app.model.FollowStatus
import com.pulse.app.model.MediaType
import com.pulse.app.model.NotificationKind
import com.pulse.app.model.Post
import com.pulse.app.model.SocialState
import com.pulse.app.model.User
import com.pulse.app.util.TimeFormat
import com.pulse.app.util.Validators
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidatorsTest {

    @Test
    fun emailValidation() {
        assertNull(Validators.emailError("person@example.com"))
        assertNotNull(Validators.emailError("not-an-email"))
        assertNotNull(Validators.emailError("missing@domain"))
        assertNotNull(Validators.emailError(""))
    }

    @Test
    fun passwordValidation() {
        assertNull(Validators.passwordError("secret1"))
        assertNotNull(Validators.passwordError("12345"))
    }

    @Test
    fun displayNameValidation() {
        assertNull(Validators.displayNameError("Pulse User"))
        assertNotNull(Validators.displayNameError("A"))
        assertNotNull(Validators.displayNameError("x".repeat(61)))
    }

    @Test
    fun usernameValidation() {
        assertNull(Validators.usernameError("pulse.user_01"))
        assertNotNull(Validators.usernameError("ab"))
        assertNotNull(Validators.usernameError(".pulse"))
        assertNotNull(Validators.usernameError("pulse."))
        assertNotNull(Validators.usernameError("pulse..user"))
        assertNotNull(Validators.usernameError("has space"))
    }

    @Test
    fun usernameNormalization() {
        assertEquals("pulse_user", Validators.normalizeUsername("  Pulse_User "))
    }

    @Test
    fun captionCommentMessageAndBioValidation() {
        assertNull(Validators.captionError("x".repeat(Validators.MAX_CAPTION)))
        assertNotNull(Validators.captionError("x".repeat(Validators.MAX_CAPTION + 1)))
        assertNull(Validators.commentError("Nice shot"))
        assertNotNull(Validators.commentError("   "))
        assertNotNull(Validators.commentError("x".repeat(Validators.MAX_COMMENT + 1)))
        assertNull(Validators.messageError("Hello"))
        assertNotNull(Validators.messageError(""))
        assertNull(Validators.bioError("x".repeat(Validators.MAX_BIO)))
        assertNotNull(Validators.bioError("x".repeat(Validators.MAX_BIO + 1)))
    }

    @Test
    fun deterministicIdentifiers() {
        assertEquals(Validators.chatId("bbb", "aaa"), Validators.chatId("aaa", "bbb"))
        assertEquals("aaa_bbb", Validators.chatId("bbb", "aaa"))
        assertEquals("follower_following", Validators.followId("follower", "following"))
    }

    @Test
    fun followRulesRespectPrivateAccounts() {
        assertEquals(FollowStatus.PENDING, Validators.nextFollowStatus(targetPrivate = true))
        assertEquals(FollowStatus.FOLLOWING, Validators.nextFollowStatus(targetPrivate = false))
        assertTrue(Validators.canViewProfilePosts(targetPrivate = true, isSelf = true, status = FollowStatus.NONE))
        assertFalse(Validators.canViewProfilePosts(targetPrivate = true, isSelf = false, status = FollowStatus.PENDING))
        assertTrue(Validators.canViewProfilePosts(targetPrivate = true, isSelf = false, status = FollowStatus.FOLLOWING))
        assertTrue(Validators.canViewProfilePosts(targetPrivate = false, isSelf = false, status = FollowStatus.NONE))
    }
}

class TimeFormatTest {

    @Test
    fun relativeTimeBuckets() {
        val now = 1_000_000_000_000L
        assertEquals("now", TimeFormat.relativeTime(0L, now))
        assertEquals("now", TimeFormat.relativeTime(now - 20_000L, now))
        assertEquals("5m", TimeFormat.relativeTime(now - 5 * 60_000L, now))
        assertEquals("3h", TimeFormat.relativeTime(now - 3 * 3_600_000L, now))
        assertEquals("2d", TimeFormat.relativeTime(now - 2 * 86_400_000L, now))
        assertEquals("2w", TimeFormat.relativeTime(now - 14 * 86_400_000L, now))
        assertEquals("2mo", TimeFormat.relativeTime(now - 60 * 86_400_000L, now))
        assertEquals("1y", TimeFormat.relativeTime(now - 400 * 86_400_000L, now))
    }
}

class ModelsAndStateTest {

    @Test
    fun mediaAndFollowWireParsing() {
        assertEquals(MediaType.VIDEO, MediaType.fromWire("video"))
        assertEquals(MediaType.IMAGE, MediaType.fromWire("image"))
        assertEquals(MediaType.IMAGE, MediaType.fromWire(null))
        assertEquals(FollowStatus.PENDING, FollowStatus.fromWire("pending"))
        assertEquals(FollowStatus.FOLLOWING, FollowStatus.fromWire("accepted"))
        assertEquals(FollowStatus.NONE, FollowStatus.fromWire("unknown"))
        assertEquals(NotificationKind.FOLLOW_REQUEST, NotificationKind.fromWire("follow_request"))
        assertNull(NotificationKind.fromWire("bogus"))
    }

    @Test
    fun postAndUserHelpers() {
        val video = Post(id = "p1", authorId = "u1", mediaUrl = "https://example.com/a.mp4", mediaType = MediaType.VIDEO)
        assertTrue(video.isVideo)
        val user = User(id = "u1", username = "pulse", displayName = "Pulse", followStatus = FollowStatus.PENDING)
        assertTrue(user.isRequested)
        assertFalse(user.isFollowing)
    }

    @Test
    fun findPostSearchesAllCaches() {
        val post = Post(id = "post-9", authorId = "u1", mediaUrl = "https://example.com/img.jpg")
        val profilePost = Post(id = "post-10", authorId = "u2", mediaUrl = "https://example.com/img2.jpg")
        val state = SocialState(
            postCache = mapOf("post-1" to Post(id = "post-1", authorId = "u1", mediaUrl = "x")),
            feedPosts = listOf(Post(id = "post-2", authorId = "u1", mediaUrl = "x")),
            explorePosts = listOf(Post(id = "post-3", authorId = "u1", mediaUrl = "x")),
            reels = listOf(Post(id = "post-4", authorId = "u1", mediaUrl = "x")),
            savedPosts = listOf(post),
            profilePosts = mapOf("u2" to listOf(profilePost)),
        )
        assertEquals("post-1", state.findPost("post-1")?.id)
        assertEquals("post-2", state.findPost("post-2")?.id)
        assertEquals("post-3", state.findPost("post-3")?.id)
        assertEquals("post-4", state.findPost("post-4")?.id)
        assertEquals("post-9", state.findPost("post-9")?.id)
        assertEquals("post-10", state.findPost("post-10")?.id)
        assertNull(state.findPost("missing"))
    }

    @Test
    fun stateKeysAreScopedByEntity() {
        assertEquals("profile:u1", StateKeys.profile("u1"))
        assertEquals("post:p1", StateKeys.post("p1"))
        assertEquals("comments:p1", StateKeys.comments("p1"))
        assertEquals("messages:c1", StateKeys.messages("c1"))
        assertEquals("followers:u1", StateKeys.connections("u1", ConnectionKind.FOLLOWERS))
        assertEquals("following:u1", StateKeys.connections("u1", ConnectionKind.FOLLOWING))
    }
}
