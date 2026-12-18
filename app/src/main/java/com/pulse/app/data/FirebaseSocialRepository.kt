package com.pulse.app.data

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.UploadTask
import com.pulse.app.model.ActivityNotification
import com.pulse.app.model.AuthStatus
import com.pulse.app.model.Comment
import com.pulse.app.model.Conversation
import com.pulse.app.model.DirectMessage
import com.pulse.app.model.FollowStatus
import com.pulse.app.model.MediaType
import com.pulse.app.model.NotificationKind
import com.pulse.app.model.Post
import com.pulse.app.model.SocialState
import com.pulse.app.model.Story
import com.pulse.app.model.UploadStatus
import com.pulse.app.model.User
import com.pulse.app.model.UserSettings
import com.pulse.app.util.Validators
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private data class UploadedFile(val url: String, val path: String)

class FirebaseSocialRepository(context: Context) : SocialRepository {

    private val appContext = context.applicationContext
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val storage = FirebaseStorage.getInstance()
    private val functions = FirebaseFunctions.getInstance()

    private val usersCol get() = firestore.collection("users")
    private val postsCol get() = firestore.collection("posts")
    private val followsCol get() = firestore.collection("follows")
    private val storiesCol get() = firestore.collection("stories")
    private val chatsCol get() = firestore.collection("chats")

    private val _state = MutableStateFlow(SocialState())
    override val state: StateFlow<SocialState> = _state.asStateFlow()

    private var initialized = false
    private var currentUid: String? = null
    private var followStatuses: Map<String, FollowStatus> = emptyMap()
    private var likedIds: Set<String> = emptySet()
    private var savedIds: Set<String> = emptySet()
    private var fcmToken: String? = null
    private var searchSeq = 0

    private suspend fun callFunction(
        name: String,
        payload: Map<String, Any?> = emptyMap(),
    ): Map<String, Any?> {
        val result = functions.getHttpsCallable(name).call(payload).await()
        @Suppress("UNCHECKED_CAST")
        return (result.data as? Map<String, Any?>) ?: emptyMap()
    }

    private fun isFunctionCode(t: Throwable, code: FirebaseFunctionsException.Code): Boolean =
        t is FirebaseFunctionsException && t.code == code

    private fun isAlreadyExists(t: Throwable): Boolean =
        isFunctionCode(t, FirebaseFunctionsException.Code.ALREADY_EXISTS)

    private fun isPermissionDenied(t: Throwable): Boolean =
        t is FirebaseFunctionsException &&
            t.code == FirebaseFunctionsException.Code.PERMISSION_DENIED ||
            t.message.orEmpty().contains("permission", ignoreCase = true) ||
            t.message.orEmpty().contains("private account", ignoreCase = true)

    // ---------------------------------------------------------------------
    // Session and auth
    // ---------------------------------------------------------------------

    override suspend fun initialize() {
        if (initialized) return
        initialized = true
        val user = auth.currentUser
        if (user == null) {
            _state.value = SocialState(authStatus = AuthStatus.SignedOut, signedIn = false)
            return
        }
        try {
            loadSession(user.uid)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            runCatching { auth.signOut() }
            currentUid = null
            _state.value = SocialState(
                authStatus = AuthStatus.SignedOut,
                signedIn = false,
                authError = "Couldn't restore your session. Please sign in again.",
            )
        }
    }

    override fun clearAuthError() {
        _state.update { it.copy(authError = null) }
    }

    override fun dismissMessage() {
        _state.update { it.copy(message = null) }
    }

    private suspend fun loadSession(uid: String) {
        currentUid = uid
        val meDoc = usersCol.document(uid).get().await()
        if (!meDoc.exists()) throw IllegalStateException("Profile document is missing")

        val settings = meDoc.toSettings()
        val me = meDoc.toUser(FollowStatus.NONE)
        followStatuses = fetchFollowStatuses(uid)
        likedIds = fetchIdSet(usersCol.document(uid).collection("likes"))
        savedIds = fetchIdSet(usersCol.document(uid).collection("saved"))

        _state.value = SocialState(
            authStatus = AuthStatus.SignedIn,
            signedIn = true,
            currentUserId = uid,
            users = mapOf(uid to me),
            settings = settings,
            authBusy = false,
            authError = null,
        )

        coroutineScope {
            launch { registerFcmToken(uid) }
            launch { refreshFeed() }
            launch { refreshExplore() }
            launch { refreshReels() }
            launch { refreshStories() }
            launch { refreshActivity() }
            launch { refreshChats() }
            launch { loadProfile(uid) }
            if (savedIds.isNotEmpty()) launch { refreshSaved() }
        }
    }

    private suspend fun fetchIdSet(collection: com.google.firebase.firestore.CollectionReference): Set<String> =
        collection.limit(500).get().await().documents.map { it.id }.toSet()

    private suspend fun fetchFollowStatuses(uid: String): Map<String, FollowStatus> {
        val snap = followsCol.whereEqualTo("followerId", uid).limit(500).get().await()
        return snap.documents.mapNotNull { doc ->
            val target = doc.getString("followingId") ?: return@mapNotNull null
            target to FollowStatus.fromWire(doc.getString("status"))
        }.toMap()
    }

    override suspend fun signIn(email: String, password: String): Boolean {
        val cleanEmail = email.trim()
        val error = Validators.emailError(cleanEmail) ?: Validators.passwordError(password)
        if (error != null) {
            _state.update { it.copy(authError = error) }
            return false
        }
        _state.update { it.copy(authBusy = true, authError = null) }
        return try {
            val result = auth.signInWithEmailAndPassword(cleanEmail, password).await()
            val uid = result.user?.uid ?: throw IllegalStateException("No user returned")
            loadSession(uid)
            true
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            runCatching { auth.signOut() }
            currentUid = null
            _state.update { it.copy(authBusy = false, authError = authErrorMessage(t)) }
            false
        }
    }

    override suspend fun signUp(
        displayName: String,
        username: String,
        email: String,
        password: String,
    ): Boolean {
        val name = displayName.trim()
        val uname = Validators.normalizeUsername(username)
        val cleanEmail = email.trim()
        val error = Validators.displayNameError(name)
            ?: Validators.usernameError(uname)
            ?: Validators.emailError(cleanEmail)
            ?: Validators.passwordError(password)
        if (error != null) {
            _state.update { it.copy(authError = error) }
            return false
        }
        _state.update { it.copy(authBusy = true, authError = null) }
        var createdUid: String? = null
        var profileCreated = false
        return try {
            val result = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val uid = result.user?.uid ?: throw IllegalStateException("No user returned")
            createdUid = uid
            // Cloud Function atomically checks/creates the username reservation
            // and profile using request.auth.uid; no client-side username writes.
            callFunction(
                "registerProfile",
                mapOf("displayName" to name, "username" to uname),
            )
            profileCreated = true
            loadSession(uid)
            true
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            if (!profileCreated) {
                createdUid?.let { uid ->
                    if (auth.currentUser?.uid == uid) {
                        runCatching { auth.currentUser?.delete()?.await() }
                        runCatching { auth.signOut() }
                    }
                }
                currentUid = null
                val taken = isAlreadyExists(t)
                _state.update {
                    it.copy(
                        authBusy = false,
                        authError = when {
                            taken -> "That username is already taken. Try another."
                            t is FirebaseFunctionsException &&
                                t.code == FirebaseFunctionsException.Code.INVALID_ARGUMENT ->
                                t.message ?: "Check your profile details and try again."
                            else -> "Couldn't create your profile. Check your connection and try again."
                        },
                    )
                }
            } else {
                // Profile creation already succeeded; do not delete the Auth
                // account (which would orphan the profile/username reservation).
                runCatching { auth.signOut() }
                currentUid = null
                _state.update {
                    it.copy(
                        authStatus = AuthStatus.SignedOut,
                        signedIn = false,
                        authBusy = false,
                        authError = "Your account was created, but your profile couldn't load. Please sign in again.",
                    )
                }
            }
            false
        }
    }

    override suspend fun signOut() {
        val uid = currentUid
        if (uid != null) {
            val currentToken = runCatching {
                FirebaseMessaging.getInstance().token.await()
            }.getOrNull()
            val tokens = listOfNotNull(currentToken, fcmToken).distinct()
            tokens.forEach { token ->
                runCatching {
                    callFunction("unregisterPushToken", mapOf("token" to token))
                }
            }
        }
        // Invalidate the local FCM token even when unregister could not reach
        // the backend (for example while offline). A new token is issued on the
        // next sign-in and registered to the new account.
        runCatching { FirebaseMessaging.getInstance().deleteToken().await() }
        runCatching { auth.signOut() }
        currentUid = null
        followStatuses = emptyMap()
        likedIds = emptySet()
        savedIds = emptySet()
        fcmToken = null
        searchSeq++
        _state.value = SocialState(authStatus = AuthStatus.SignedOut, signedIn = false)
    }

    private suspend fun registerFcmToken(uid: String) {
        try {
            val token = FirebaseMessaging.getInstance().token.await()
            callFunction("registerPushToken", mapOf("token" to token))
            fcmToken = token
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            // Push is optional; in-app activity still works if FCM is not configured.
        }
    }

    private fun authErrorMessage(t: Throwable): String = when (t) {
        is FirebaseAuthInvalidUserException -> "No account exists for that email."
        is FirebaseAuthInvalidCredentialsException -> "Incorrect email or password."
        is FirebaseAuthWeakPasswordException -> "Password is too weak. Use at least 6 characters."
        is FirebaseAuthUserCollisionException -> "An account already exists with that email."
        else -> "Authentication failed. Check your connection and try again."
    }

    // ---------------------------------------------------------------------
    // Mapping helpers
    // ---------------------------------------------------------------------

    private fun DocumentSnapshot.toUser(followStatus: FollowStatus = FollowStatus.NONE): User {
        val uname = getString("username")?.takeIf { it.isNotBlank() } ?: "user"
        return User(
            id = id,
            username = uname,
            displayName = getString("displayName")?.takeIf { it.isNotBlank() } ?: uname,
            bio = getString("bio") ?: "",
            avatarUrl = getString("avatarUrl")?.takeIf { it.isNotBlank() },
            followStatus = followStatus,
            isVerified = getBoolean("isVerified") ?: false,
            privateAccount = getBoolean("privateAccount") ?: false,
        )
    }

    private fun DocumentSnapshot.toSettings(): UserSettings = UserSettings(
        privateAccount = getBoolean("privateAccount") ?: false,
        activityNotifications = getBoolean("activityNotifications") ?: true,
        darkTheme = getBoolean("darkTheme") ?: false,
    )

    private fun DocumentSnapshot.toPostRaw(): Post? {
        if (!exists()) return null
        val authorId = getString("authorId") ?: return null
        val mediaUrl = getString("mediaUrl") ?: return null
        return Post(
            id = id,
            authorId = authorId,
            mediaUrl = mediaUrl,
            mediaType = MediaType.fromWire(getString("mediaType")),
            caption = getString("caption") ?: "",
            location = getString("location")?.takeIf { it.isNotBlank() },
            likeCount = (getLong("likeCount") ?: 0L).toInt().coerceAtLeast(0),
            commentCount = (getLong("commentCount") ?: 0L).toInt().coerceAtLeast(0),
            latestCommentText = getString("latestCommentText")?.takeIf { it.isNotBlank() },
            latestCommentAuthorId = getString("latestCommentAuthorId")?.takeIf { it.isNotBlank() },
            createdAt = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
        )
    }

    private fun DocumentSnapshot.toComment(postId: String): Comment? {
        val authorId = getString("authorId") ?: return null
        return Comment(
            id = id,
            postId = postId,
            authorId = authorId,
            text = getString("text") ?: "",
            parentId = getString("parentId")?.takeIf { it.isNotBlank() },
            createdAt = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
        )
    }

    private fun DocumentSnapshot.toStory(uid: String): Story? {
        val userId = getString("userId") ?: return null
        val mediaUrl = getString("mediaUrl") ?: return null
        val viewers = (get("viewers") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
        return Story(
            id = id,
            userId = userId,
            mediaUrl = mediaUrl,
            mediaType = MediaType.fromWire(getString("mediaType")),
            caption = getString("caption") ?: "",
            createdAt = getTimestamp("createdAt")?.toDate()?.time ?: 0L,
            seen = viewers.contains(uid),
        )
    }

    private fun applyFollowStatus(user: User): User {
        val uid = currentUid
        return if (user.id == uid) user.copy(followStatus = FollowStatus.NONE)
        else user.copy(followStatus = followStatuses[user.id] ?: FollowStatus.NONE)
    }

    private fun withViewerFlags(post: Post): Post = post.copy(
        liked = post.id in likedIds,
        saved = post.id in savedIds,
    )

    private suspend fun ensureUsers(ids: Collection<String>) {
        val existing = _state.value.users.keys
        val missing = ids.filter { it.isNotBlank() && it !in existing }.distinct()
        if (missing.isEmpty()) return
        val fetched = mutableMapOf<String, User>()
        missing.chunked(30).forEach { chunk ->
            val snap = usersCol.whereIn(FieldPath.documentId(), chunk).get().await()
            snap.documents.forEach { doc ->
                if (doc.exists()) fetched[doc.id] = applyFollowStatus(doc.toUser())
            }
        }
        if (fetched.isNotEmpty()) {
            _state.update { s -> s.copy(users = s.users + fetched) }
        }
    }

    private fun syncFollowStatusesToState() {
        val uid = currentUid
        _state.update { s ->
            s.copy(
                users = s.users.mapValues { (id, user) ->
                    if (id == uid) user.copy(followStatus = FollowStatus.NONE)
                    else user.copy(followStatus = followStatuses[id] ?: FollowStatus.NONE)
                },
                searchResults = s.searchResults.map { user ->
                    if (user.id == uid) user.copy(followStatus = FollowStatus.NONE)
                    else user.copy(followStatus = followStatuses[user.id] ?: FollowStatus.NONE)
                },
            )
        }
    }

    private fun markLoading(key: String) {
        _state.update { it.copy(loading = it.loading + key, errors = it.errors - key) }
    }

    private fun markLoaded(key: String) {
        _state.update { it.copy(loading = it.loading - key) }
    }

    private fun setError(key: String, message: String) {
        _state.update { it.copy(loading = it.loading - key, errors = it.errors + (key to message)) }
    }

    private fun clearError(key: String) {
        _state.update { it.copy(errors = it.errors - key) }
    }

    private fun showMessage(message: String) {
        _state.update { it.copy(message = message) }
    }

    private fun handleSectionError(key: String, t: Throwable) {
        if (t is CancellationException) throw t
        _state.update {
            it.copy(
                loading = it.loading - key,
                errors = it.errors + (key to sectionErrorMessage(t)),
            )
        }
    }

    private fun handleActionError(message: String, t: Throwable) {
        if (t is CancellationException) throw t
        _state.update { it.copy(message = message, uploading = null) }
    }

    private fun sectionErrorMessage(t: Throwable): String {
        val raw = t.message.orEmpty()
        return when {
            isPermissionDenied(t) -> "You don't have permission to view this."
            raw.contains("network", ignoreCase = true) ||
                raw.contains("offline", ignoreCase = true) -> "You're offline. Check your connection and try again."
            raw.contains("FAILED_PRECONDITION", ignoreCase = true) ||
                raw.contains("index", ignoreCase = true) -> "This view needs a Firestore index. Check the setup guide."
            else -> "Something went wrong. Please try again."
        }
    }

    private fun updateLocalPost(postId: String, transform: (Post) -> Post) {
        _state.update { s ->
            val existing = s.findPost(postId) ?: return@update s
            val updated = transform(existing)
            s.copy(
                postCache = s.postCache + (postId to updated),
                feedPosts = s.feedPosts.map { if (it.id == postId) updated else it },
                explorePosts = s.explorePosts.map { if (it.id == postId) updated else it },
                reels = s.reels.map { if (it.id == postId) updated else it },
                savedPosts = s.savedPosts.map { if (it.id == postId) updated else it },
                profilePosts = s.profilePosts.mapValues { (_, list) ->
                    list.map { if (it.id == postId) updated else it }
                },
            )
        }
    }

    private fun removeLocalPost(postId: String) {
        _state.update { s ->
            s.copy(
                postCache = s.postCache - postId,
                feedPosts = s.feedPosts.filterNot { it.id == postId },
                explorePosts = s.explorePosts.filterNot { it.id == postId },
                reels = s.reels.filterNot { it.id == postId },
                savedPosts = s.savedPosts.filterNot { it.id == postId },
                profilePosts = s.profilePosts.mapValues { (_, list) -> list.filterNot { it.id == postId } },
                comments = s.comments - postId,
            )
        }
    }

    private suspend fun fetchPost(postId: String): Post? {
        val doc = postsCol.document(postId).get().await()
        return doc.toPostRaw()?.let { withViewerFlags(it) }
    }

    // ---------------------------------------------------------------------
    // Feed, explore, reels, profiles, search
    // ---------------------------------------------------------------------

    override suspend fun refreshFeed() {
        val uid = currentUid ?: return
        markLoading(StateKeys.FEED)
        try {
            followStatuses = fetchFollowStatuses(uid)
            val accepted = followStatuses.filterValues { it == FollowStatus.FOLLOWING }.keys
            val authorIds = (accepted + uid).distinct()
            val collected = mutableMapOf<String, Post>()
            authorIds.forEach { authorId ->
                val snap = postsCol.whereEqualTo("authorId", authorId).limit(10).get().await()
                snap.documents.forEach { doc -> doc.toPostRaw()?.let { collected[it.id] = it } }
            }
            val posts = collected.values.sortedByDescending { it.createdAt }.take(40).map { withViewerFlags(it) }
            ensureUsers(posts.map { it.authorId })
            syncFollowStatusesToState()
            _state.update { s ->
                s.copy(
                    feedPosts = posts,
                    postCache = s.postCache + posts.associateBy { it.id },
                    loading = s.loading - StateKeys.FEED,
                    errors = s.errors - StateKeys.FEED,
                )
            }
        } catch (t: Throwable) {
            handleSectionError(StateKeys.FEED, t)
        }
    }

    override suspend fun refreshExplore() {
        markLoading(StateKeys.EXPLORE)
        try {
            val result = callFunction("getExplorePostIds", mapOf("kind" to "explore"))
            val ids = (result["ids"] as? List<*>)?.filterIsInstance<String>().orEmpty()
            val posts = ids.mapNotNull { id -> fetchPost(id) }
                .sortedByDescending { it.createdAt }
                .take(36)
            ensureUsers(posts.map { it.authorId })
            _state.update { s ->
                s.copy(
                    explorePosts = posts,
                    postCache = s.postCache + posts.associateBy { it.id },
                    loading = s.loading - StateKeys.EXPLORE,
                    errors = s.errors - StateKeys.EXPLORE,
                )
            }
        } catch (t: Throwable) {
            handleSectionError(StateKeys.EXPLORE, t)
        }
    }

    override suspend fun refreshReels() {
        markLoading(StateKeys.REELS)
        try {
            val result = callFunction("getExplorePostIds", mapOf("kind" to "reels"))
            val ids = (result["ids"] as? List<*>)?.filterIsInstance<String>().orEmpty()
            val posts = ids.mapNotNull { id -> fetchPost(id) }
                .filter { it.isVideo }
                .sortedByDescending { it.createdAt }
                .take(24)
            ensureUsers(posts.map { it.authorId })
            _state.update { s ->
                s.copy(
                    reels = posts,
                    postCache = s.postCache + posts.associateBy { it.id },
                    loading = s.loading - StateKeys.REELS,
                    errors = s.errors - StateKeys.REELS,
                )
            }
        } catch (t: Throwable) {
            handleSectionError(StateKeys.REELS, t)
        }
    }

    override suspend fun refreshSaved() {
        val uid = currentUid ?: return
        markLoading(StateKeys.SAVED)
        try {
            val savedSnap = usersCol.document(uid).collection("saved").limit(200).get().await()
            val savedAtById = savedSnap.documents.associate { doc ->
                doc.id to (doc.getTimestamp("savedAt")?.toDate()?.time ?: 0L)
            }
            savedIds = savedAtById.keys
            if (savedAtById.isEmpty()) {
                _state.update {
                    it.copy(
                        savedPosts = emptyList(),
                        loading = it.loading - StateKeys.SAVED,
                        errors = it.errors - StateKeys.SAVED,
                    )
                }
                return
            }
            val fetched = mutableMapOf<String, Post>()
            savedAtById.keys.forEach { postId ->
                val snap = postsCol.document(postId).get().await()
                snap.toPostRaw()?.let { fetched[it.id] = it }
            }
            val posts = fetched.values
                .sortedByDescending { savedAtById[it.id] ?: it.createdAt }
                .map { withViewerFlags(it).copy(saved = true) }
            ensureUsers(posts.map { it.authorId })
            _state.update { s ->
                s.copy(
                    savedPosts = posts,
                    postCache = s.postCache + posts.associateBy { it.id },
                    loading = s.loading - StateKeys.SAVED,
                    errors = s.errors - StateKeys.SAVED,
                )
            }
        } catch (t: Throwable) {
            handleSectionError(StateKeys.SAVED, t)
        }
    }

    override suspend fun loadProfile(userId: String) {
        val key = StateKeys.profile(userId)
        val me = currentUid ?: return
        markLoading(key)
        try {
            val doc = usersCol.document(userId).get().await()
            if (!doc.exists()) {
                setError(key, "This profile is no longer available.")
                return
            }
            var user = doc.toUser()
            if (userId != me) {
                val followDoc = followsCol.document(Validators.followId(me, userId)).get().await()
                val status = if (followDoc.exists()) FollowStatus.fromWire(followDoc.getString("status")) else FollowStatus.NONE
                followStatuses = followStatuses + (userId to status)
                user = user.copy(followStatus = status)
            }
            val counts = runCatching {
                callFunction(
                    "getConnections",
                    mapOf("userId" to userId, "kind" to "counts"),
                )
            }.getOrNull()
            val followersCount = (counts?.get("followers") as? Number)?.toInt()
            val followingCount = (counts?.get("following") as? Number)?.toInt()
            user = user.copy(followers = followersCount, following = followingCount)

            val canView = Validators.canViewProfilePosts(
                targetPrivate = user.privateAccount,
                isSelf = userId == me,
                status = user.followStatus,
            )
            val posts = if (canView) {
                postsCol.whereEqualTo("authorId", userId).limit(60).get().await().documents
                    .mapNotNull { it.toPostRaw() }
                    .sortedByDescending { it.createdAt }
                    .take(40)
                    .map { withViewerFlags(it) }
            } else {
                emptyList()
            }
            ensureUsers(posts.map { it.authorId })
            _state.update { s ->
                s.copy(
                    users = s.users + (userId to user),
                    profilePosts = s.profilePosts + (userId to posts),
                    postCache = s.postCache + posts.associateBy { it.id },
                    loading = s.loading - key,
                    errors = s.errors - key,
                )
            }
        } catch (t: Throwable) {
            handleSectionError(key, t)
        }
    }

    override suspend fun loadPost(postId: String) {
        val key = StateKeys.post(postId)
        if (_state.value.findPost(postId) == null) markLoading(key)
        try {
            val raw = firestore.collection("posts").document(postId).get().await().toPostRaw()
            if (raw == null) {
                removeLocalPost(postId)
                _state.update {
                    it.copy(
                        loading = it.loading - key,
                        errors = it.errors + (key to "This post is no longer available."),
                    )
                }
                return
            }
            ensureUsers(listOf(raw.authorId))
            val post = withViewerFlags(raw)
            _state.update { s ->
                s.copy(
                    postCache = s.postCache + (postId to post),
                    loading = s.loading - key,
                    errors = s.errors - key,
                )
            }
        } catch (t: Throwable) {
            handleSectionError(key, t)
        }
    }

    override suspend fun searchUsers(query: String) {
        val uid = currentUid ?: return
        val cleaned = query.trim().lowercase()
        val seq = ++searchSeq
        if (cleaned.isEmpty()) {
            _state.update { it.copy(searchResults = emptyList(), searchLoading = false, errors = it.errors - StateKeys.SEARCH) }
            return
        }
        _state.update { it.copy(searchLoading = true, errors = it.errors - StateKeys.SEARCH) }
        try {
            val byUsername = usersCol
                .whereGreaterThanOrEqualTo("usernameLower", cleaned)
                .whereLessThan("usernameLower", cleaned + "\uf8ff")
                .limit(15)
                .get().await()
            val byName = usersCol
                .whereGreaterThanOrEqualTo("displayNameLower", cleaned)
                .whereLessThan("displayNameLower", cleaned + "\uf8ff")
                .limit(15)
                .get().await()
            if (seq != searchSeq) return
            val docs = (byUsername.documents + byName.documents)
                .distinctBy { it.id }
                .filter { it.id != uid && it.exists() }
            val users = docs.map { applyFollowStatus(it.toUser()) }
            _state.update { s ->
                s.copy(
                    searchResults = users,
                    searchLoading = false,
                    errors = s.errors - StateKeys.SEARCH,
                    users = s.users + users.associateBy { it.id },
                )
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            if (seq == searchSeq) {
                _state.update {
                    it.copy(
                        searchLoading = false,
                        errors = it.errors + (StateKeys.SEARCH to sectionErrorMessage(t)),
                    )
                }
            }
        }
    }

    override suspend fun loadConnections(userId: String, kind: ConnectionKind) {
        val key = StateKeys.connections(userId, kind)
        markLoading(key)
        try {
            val result = callFunction(
                "getConnections",
                mapOf("userId" to userId, "kind" to kind.wire),
            )
            val ids = (result["ids"] as? List<*>)
                ?.filterIsInstance<String>()
                ?.distinct()
                .orEmpty()
            ensureUsers(ids)
            _state.update { s ->
                s.copy(
                    connections = s.connections + (key to ids),
                    loading = s.loading - key,
                    errors = s.errors - key,
                )
            }
        } catch (t: Throwable) {
            handleSectionError(key, t)
        }
    }

    // ---------------------------------------------------------------------
    // Posts, likes, saves, comments
    // ---------------------------------------------------------------------

    override suspend fun toggleLike(postId: String) {
        val uid = currentUid ?: return
        try {
            val result = callFunction("toggleLike", mapOf("postId" to postId))
            val liked = result["liked"] as? Boolean ?: throw IllegalStateException("Missing like state")
            val likeCount = (result["likeCount"] as? Number)?.toInt() ?: 0
            likedIds = if (liked) likedIds + postId else likedIds - postId
            updateLocalPost(postId) {
                it.copy(
                    liked = liked,
                    likeCount = likeCount.coerceAtLeast(0),
                )
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            handleActionError("Couldn't update like. Please try again.", t)
        }
    }

    override suspend fun toggleSave(postId: String) {
        val uid = currentUid ?: return
        try {
            val post = _state.value.findPost(postId) ?: fetchPost(postId) ?: return
            val wasSaved = postId in savedIds
            val savedRef = usersCol.document(uid).collection("saved").document(postId)
            if (wasSaved) {
                savedRef.delete().await()
                savedIds = savedIds - postId
                updateLocalPost(postId) { it.copy(saved = false) }
                _state.update { s -> s.copy(savedPosts = s.savedPosts.filterNot { it.id == postId }) }
            } else {
                savedRef.set(
                    mapOf("postId" to postId, "savedAt" to FieldValue.serverTimestamp()),
                ).await()
                savedIds = savedIds + postId
                updateLocalPost(postId) { it.copy(saved = true) }
                val savedPost = _state.value.findPost(postId) ?: post.copy(saved = true)
                _state.update { s ->
                    s.copy(savedPosts = listOf(savedPost) + s.savedPosts.filterNot { it.id == postId })
                }
            }
        } catch (t: Throwable) {
            handleActionError("Couldn't update saved posts. Please try again.", t)
        }
    }

    override suspend fun addComment(postId: String, text: String, parentId: String?) {
        val uid = currentUid ?: return
        val error = Validators.commentError(text)
        if (error != null) {
            showMessage(error)
            return
        }
        val commentText = text.trim()
        try {
            val payload = mutableMapOf<String, Any?>(
                "postId" to postId,
                "text" to commentText,
            )
            if (!parentId.isNullOrBlank()) payload["parentId"] = parentId
            val result = callFunction("createComment", payload)
            val commentId = result["commentId"] as? String
                ?: throw IllegalStateException("Missing comment id")
            val commentCount = (result["commentCount"] as? Number)?.toInt() ?: 0
            val latestText = result["latestCommentText"] as? String ?: commentText
            val latestAuthor = result["latestCommentAuthorId"] as? String ?: uid
            val newComment = Comment(
                id = commentId,
                postId = postId,
                authorId = uid,
                text = commentText,
                parentId = parentId?.takeIf { it.isNotBlank() },
                createdAt = System.currentTimeMillis(),
            )
            _state.update { s ->
                s.copy(comments = s.comments + (postId to ((s.comments[postId] ?: emptyList()) + newComment)))
            }
            updateLocalPost(postId) {
                it.copy(
                    commentCount = commentCount.coerceAtLeast(0),
                    latestCommentText = latestText,
                    latestCommentAuthorId = latestAuthor,
                )
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            handleActionError("Comment not posted. Please try again.", t)
        }
    }

    override suspend fun deleteComment(postId: String, commentId: String) {
        val uid = currentUid ?: return
        try {
            val post = _state.value.findPost(postId) ?: fetchPost(postId) ?: return
            if (_state.value.comments[postId] == null) loadComments(postId)
            val comments = _state.value.comments[postId].orEmpty()
            val target = comments.firstOrNull { it.id == commentId } ?: return
            if (target.authorId != uid && post.authorId != uid) {
                showMessage("You can only delete your own comments.")
                return
            }
            val result = callFunction(
                "deleteComment",
                mapOf("postId" to postId, "commentId" to commentId),
            )
            val removedIds = (result["removedIds"] as? List<*>)
                ?.filterIsInstance<String>()
                ?.toSet()
                ?: setOf(commentId)
            val commentCount = (result["commentCount"] as? Number)?.toInt() ?: 0
            val latestText = (result["latestCommentText"] as? String)?.takeIf { it.isNotBlank() }
            val latestAuthor = (result["latestCommentAuthorId"] as? String)?.takeIf { it.isNotBlank() }
            val remaining = comments.filterNot { it.id in removedIds }
            _state.update { s ->
                s.copy(comments = s.comments + (postId to remaining))
            }
            updateLocalPost(postId) {
                it.copy(
                    commentCount = commentCount.coerceAtLeast(0),
                    latestCommentText = latestText,
                    latestCommentAuthorId = latestAuthor,
                )
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            handleActionError("Couldn't delete the comment. Please try again.", t)
        }
    }

    override suspend fun loadComments(postId: String) {
        val key = StateKeys.comments(postId)
        markLoading(key)
        try {
            val snap = postsCol.document(postId).collection("comments")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(200)
                .get().await()
            val comments = snap.documents.mapNotNull { it.toComment(postId) }
            ensureUsers(comments.map { it.authorId })
            _state.update { s ->
                s.copy(
                    comments = s.comments + (postId to comments),
                    loading = s.loading - key,
                    errors = s.errors - key,
                )
            }
        } catch (t: Throwable) {
            handleSectionError(key, t)
        }
    }

    // ---------------------------------------------------------------------
    // Follows and notifications
    // ---------------------------------------------------------------------

    override suspend fun toggleFollow(userId: String) {
        val uid = currentUid ?: return
        if (userId == uid) return
        try {
            val targetDoc = usersCol.document(userId).get().await()
            if (!targetDoc.exists()) {
                showMessage("This account is no longer available.")
                return
            }
            val freshTarget = targetDoc.toUser()
            val existing = _state.value.users[userId]
            val targetBase = existing?.copy(
                username = freshTarget.username,
                displayName = freshTarget.displayName,
                bio = freshTarget.bio,
                avatarUrl = freshTarget.avatarUrl,
                isVerified = freshTarget.isVerified,
                privateAccount = freshTarget.privateAccount,
            ) ?: freshTarget

            val followRef = followsCol.document(Validators.followId(uid, userId))
            val oldStatus = followStatuses[userId] ?: run {
                val snap = followRef.get().await()
                if (snap.exists()) FollowStatus.fromWire(snap.getString("status")) else FollowStatus.NONE
            }
            val result = callFunction("toggleFollow", mapOf("userId" to userId))
            val newStatus = FollowStatus.fromWire(result["status"] as? String)
            followStatuses = if (newStatus == FollowStatus.NONE) {
                followStatuses - userId
            } else {
                followStatuses + (userId to newStatus)
            }
            if (oldStatus != FollowStatus.FOLLOWING && newStatus == FollowStatus.FOLLOWING) {
                adjustFollowerCount(userId, +1)
            } else if (oldStatus == FollowStatus.FOLLOWING && newStatus != FollowStatus.FOLLOWING) {
                adjustFollowerCount(userId, -1)
            }
            _state.update { s ->
                val updatedTarget = targetBase.copy(followStatus = newStatus)
                val updatedUsers = s.users + (userId to updatedTarget)
                val updatedSearch = s.searchResults.map {
                    if (it.id == userId) it.copy(followStatus = newStatus) else it
                }
                s.copy(users = updatedUsers, searchResults = updatedSearch)
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            handleActionError("Couldn't update follow. Please try again.", t)
        }
    }

    private fun adjustFollowerCount(userId: String, delta: Int) {
        _state.update { s ->
            s.copy(
                users = s.users.mapValues { (id, user) ->
                    if (id == userId) {
                        user.copy(followers = user.followers?.let { (it + delta).coerceAtLeast(0) })
                    } else {
                        user
                    }
                },
            )
        }
    }

    override suspend fun respondFollowRequest(notificationId: String, actorId: String, accept: Boolean) {
        val uid = currentUid ?: return
        try {
            val result = callFunction(
                "respondFollowRequest",
                mapOf(
                    "actorId" to actorId,
                    "accept" to accept,
                    "notificationId" to notificationId,
                ),
            )
            val status = result["status"] as? String
            if (status == "accepted") {
                adjustFollowerCount(uid, +1)
                _state.update { s ->
                    s.copy(connections = s.connections - StateKeys.connections(uid, ConnectionKind.FOLLOWERS))
                }
            } else if (status == "stale") {
                showMessage("This request is no longer available.")
            }
            markNotificationHandled(notificationId)
            if (status != "stale") {
                showMessage(if (accept) "Follow request accepted." else "Follow request declined.")
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            handleActionError("Couldn't respond to the request. Please try again.", t)
        }
    }

    private suspend fun markNotificationHandled(notificationId: String) {
        val uid = currentUid ?: return
        runCatching {
            usersCol.document(uid).collection("notifications").document(notificationId)
                .update(mapOf("handled" to true, "read" to true)).await()
        }
        _state.update { s ->
            s.copy(activity = s.activity.map {
                if (it.id == notificationId) it.copy(handled = true, read = true) else it
            })
        }
    }

    override suspend fun refreshActivity() {
        val uid = currentUid ?: return
        markLoading(StateKeys.ACTIVITY)
        try {
            val snap = usersCol.document(uid).collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .get().await()
            val items = snap.documents.mapNotNull { doc ->
                val kind = NotificationKind.fromWire(doc.getString("type")) ?: return@mapNotNull null
                val actorId = doc.getString("actorId") ?: return@mapNotNull null
                ActivityNotification(
                    id = doc.id,
                    kind = kind,
                    actorId = actorId,
                    text = doc.getString("text") ?: "",
                    targetPostId = doc.getString("postId"),
                    targetCommentId = doc.getString("commentId"),
                    read = doc.getBoolean("read") ?: false,
                    handled = doc.getBoolean("handled") ?: false,
                    createdAt = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                )
            }
            ensureUsers(items.map { it.actorId })
            _state.update { s ->
                s.copy(
                    activity = items,
                    loading = s.loading - StateKeys.ACTIVITY,
                    errors = s.errors - StateKeys.ACTIVITY,
                )
            }
        } catch (t: Throwable) {
            handleSectionError(StateKeys.ACTIVITY, t)
        }
    }

    override suspend fun markActivityRead(notificationId: String) {
        val uid = currentUid ?: return
        try {
            usersCol.document(uid).collection("notifications").document(notificationId)
                .update("read", true).await()
            _state.update { s ->
                s.copy(activity = s.activity.map {
                    if (it.id == notificationId) it.copy(read = true) else it
                })
            }
        } catch (_: Throwable) {
            // Read receipts are not critical; keep the UI responsive.
        }
    }

    override suspend fun markAllActivityRead() {
        val uid = currentUid ?: return
        val unread = _state.value.activity.filter { !it.read }
        if (unread.isEmpty()) return
        try {
            val batch = firestore.batch()
            unread.forEach { item ->
                batch.update(
                    usersCol.document(uid).collection("notifications").document(item.id),
                    "read",
                    true,
                )
            }
            batch.commit().await()
            _state.update { s ->
                s.copy(activity = s.activity.map { if (it.read) it else it.copy(read = true) })
            }
        } catch (t: Throwable) {
            handleActionError("Couldn't mark notifications as read.", t)
        }
    }

    // ---------------------------------------------------------------------
    // Media uploads, posts, stories
    // ---------------------------------------------------------------------

    private fun resolveContentType(uri: Uri, mediaType: MediaType): String {
        val fromResolver = appContext.contentResolver.getType(uri)
        return fromResolver ?: if (mediaType == MediaType.VIDEO) "video/mp4" else "image/jpeg"
    }

    private fun extensionFor(contentType: String, mediaType: MediaType): String {
        val fromMap = MimeTypeMap.getSingleton().getExtensionFromMimeType(contentType)
        return fromMap ?: when {
            mediaType == MediaType.VIDEO -> "mp4"
            contentType.contains("png") -> "png"
            contentType.contains("webp") -> "webp"
            else -> "jpg"
        }
    }

    private suspend fun uploadFile(
        path: String,
        uri: Uri,
        contentType: String,
        label: String,
    ): UploadedFile {
        val ref = storage.reference.child(path)
        _state.update {
            it.copy(
                uploading = UploadStatus(label, 0f),
                errors = it.errors - StateKeys.UPLOAD,
            )
        }
        try {
            suspendCancellableCoroutine<UploadTask.TaskSnapshot> { continuation ->
                val task = ref.putFile(
                    uri,
                    StorageMetadata.Builder().setContentType(contentType).build(),
                )
                task.addOnProgressListener { snapshot ->
                    if (snapshot.totalByteCount > 0) {
                        val progress = (snapshot.bytesTransferred.toFloat() / snapshot.totalByteCount.toFloat())
                            .coerceIn(0f, 1f)
                        _state.update { it.copy(uploading = UploadStatus(label, progress)) }
                    }
                }
                task.addOnSuccessListener { snapshot ->
                    if (continuation.isActive) continuation.resume(snapshot)
                }
                task.addOnFailureListener { error ->
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
                task.addOnCanceledListener {
                    if (continuation.isActive) continuation.cancel()
                }
                continuation.invokeOnCancellation { task.cancel() }
            }
            val downloadUrl = ref.downloadUrl.await().toString()
            return UploadedFile(downloadUrl, path)
        } catch (t: Throwable) {
            runCatching { ref.delete().await() }
            throw t
        }
    }

    private fun uploadErrorMessage(t: Throwable): String {
        val raw = t.message.orEmpty()
        return when {
            raw.contains("permission", ignoreCase = true) -> "Upload blocked by Storage rules. Check your file type/size and that Storage rules are deployed."
            raw.contains("canceled", ignoreCase = true) -> "Upload canceled."
            raw.contains("network", ignoreCase = true) || raw.contains("offline", ignoreCase = true) -> "Upload failed. Check your connection and try again."
            else -> "Upload failed. Please try again."
        }
    }

    override suspend fun createPost(
        uri: Uri,
        mediaType: MediaType,
        caption: String,
        location: String,
    ): Boolean {
        val uid = currentUid ?: return false
        val captionError = Validators.captionError(caption)
        if (captionError != null) {
            setError(StateKeys.UPLOAD, captionError)
            return false
        }
        val contentType = resolveContentType(uri, mediaType)
        val path = "posts/$uid/${UUID.randomUUID()}.${extensionFor(contentType, mediaType)}"
        var uploaded: UploadedFile? = null
        return try {
            uploaded = uploadFile(path, uri, contentType, "Uploading post…")
            val docRef = postsCol.document()
            val isPrivate = _state.value.settings.privateAccount
            val cleanLocation = location.trim().takeIf { it.isNotBlank() }
            val data = mutableMapOf<String, Any>(
                "authorId" to uid,
                "mediaUrl" to uploaded.url,
                "mediaType" to mediaType.wire,
                "caption" to caption.trim(),
                "visibility" to if (isPrivate) "private" else "public",
                "likeCount" to 0L,
                "commentCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            if (cleanLocation != null) data["location"] = cleanLocation
            docRef.set(data).await()

            val created = Post(
                id = docRef.id,
                authorId = uid,
                mediaUrl = uploaded.url,
                mediaType = mediaType,
                caption = caption.trim(),
                location = cleanLocation,
                createdAt = System.currentTimeMillis(),
            )
            _state.update { s ->
                val updated = s.copy(
                    feedPosts = listOf(created) + s.feedPosts.filterNot { it.id == created.id },
                    profilePosts = s.profilePosts + (
                        uid to (listOf(created) + (s.profilePosts[uid] ?: emptyList()).filterNot { it.id == created.id })
                    ),
                    postCache = s.postCache + (created.id to created),
                    explorePosts = if (!isPrivate) listOf(created) + s.explorePosts.filterNot { it.id == created.id } else s.explorePosts,
                    reels = if (!isPrivate && mediaType == MediaType.VIDEO) {
                        listOf(created) + s.reels.filterNot { it.id == created.id }
                    } else {
                        s.reels
                    },
                    uploading = null,
                    errors = s.errors - StateKeys.UPLOAD,
                    message = "Post shared.",
                )
                updated
            }
            true
        } catch (t: Throwable) {
            if (t is CancellationException) {
                _state.update { it.copy(uploading = null) }
                throw t
            }
            uploaded?.path?.let { uploadedPath ->
                runCatching { storage.reference.child(uploadedPath).delete().await() }
            }
            _state.update {
                it.copy(
                    uploading = null,
                    errors = it.errors + (StateKeys.UPLOAD to uploadErrorMessage(t)),
                )
            }
            false
        }
    }

    override suspend fun updatePostCaption(postId: String, caption: String) {
        val uid = currentUid ?: return
        val error = Validators.captionError(caption)
        if (error != null) {
            showMessage(error)
            return
        }
        val cleanCaption = caption.trim()
        try {
            val post = _state.value.findPost(postId) ?: fetchPost(postId) ?: return
            if (post.authorId != uid) {
                showMessage("You can only edit your own posts.")
                return
            }
            postsCol.document(postId).update(
                mapOf(
                    "caption" to cleanCaption,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            updateLocalPost(postId) { it.copy(caption = cleanCaption) }
            showMessage("Caption updated.")
        } catch (t: Throwable) {
            handleActionError("Couldn't update the caption. Please try again.", t)
        }
    }

    override suspend fun deletePost(postId: String) {
        val uid = currentUid ?: return
        try {
            val post = _state.value.findPost(postId) ?: fetchPost(postId) ?: return
            if (post.authorId != uid) {
                showMessage("You can only delete your own posts.")
                return
            }
            callFunction("deletePost", mapOf("postId" to postId))
            savedIds = savedIds - postId
            likedIds = likedIds - postId
            removeLocalPost(postId)
            runCatching { storage.getReferenceFromUrl(post.mediaUrl).delete().await() }
            showMessage("Post deleted.")
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            handleActionError("Couldn't delete the post. Please try again.", t)
        }
    }

    override suspend fun createStory(uri: Uri, mediaType: MediaType, caption: String): Boolean {
        val uid = currentUid ?: return false
        val captionError = Validators.captionError(caption)
        if (captionError != null) {
            setError(StateKeys.UPLOAD, captionError)
            return false
        }
        val contentType = resolveContentType(uri, mediaType)
        val path = "stories/$uid/${UUID.randomUUID()}.${extensionFor(contentType, mediaType)}"
        var uploaded: UploadedFile? = null
        return try {
            uploaded = uploadFile(path, uri, contentType, "Uploading story…")
            val docRef = storiesCol.document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "mediaUrl" to uploaded.url,
                    "mediaType" to mediaType.wire,
                    "caption" to caption.trim(),
                    "viewers" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            val story = Story(
                id = docRef.id,
                userId = uid,
                mediaUrl = uploaded.url,
                mediaType = mediaType,
                caption = caption.trim(),
                createdAt = System.currentTimeMillis(),
                seen = false,
            )
            _state.update { s ->
                s.copy(
                    stories = listOf(story) + s.stories.filterNot { it.id == story.id },
                    uploading = null,
                    errors = s.errors - StateKeys.UPLOAD,
                    message = "Story shared.",
                )
            }
            true
        } catch (t: Throwable) {
            if (t is CancellationException) {
                _state.update { it.copy(uploading = null) }
                throw t
            }
            uploaded?.path?.let { uploadedPath ->
                runCatching { storage.reference.child(uploadedPath).delete().await() }
            }
            _state.update {
                it.copy(
                    uploading = null,
                    errors = it.errors + (StateKeys.UPLOAD to uploadErrorMessage(t)),
                )
            }
            false
        }
    }

    override suspend fun refreshStories() {
        val uid = currentUid ?: return
        markLoading(StateKeys.STORIES)
        try {
            followStatuses = fetchFollowStatuses(uid)
            val accepted = followStatuses.filterValues { it == FollowStatus.FOLLOWING }.keys
            val userIds = (accepted + uid).distinct()
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            val collected = mutableMapOf<String, Story>()
            userIds.forEach { targetId ->
                val snap = storiesCol.whereEqualTo("userId", targetId).limit(60).get().await()
                snap.documents.forEach { doc ->
                    doc.toStory(uid)?.let { story ->
                        if (story.createdAt >= cutoff) collected[story.id] = story
                    }
                }
            }
            val stories = collected.values.sortedByDescending { it.createdAt }
            ensureUsers(stories.map { it.userId })
            syncFollowStatusesToState()
            _state.update { s ->
                s.copy(
                    stories = stories,
                    loading = s.loading - StateKeys.STORIES,
                    errors = s.errors - StateKeys.STORIES,
                )
            }
        } catch (t: Throwable) {
            handleSectionError(StateKeys.STORIES, t)
        }
    }

    override suspend fun markStorySeen(storyId: String) {
        val uid = currentUid ?: return
        try {
            storiesCol.document(storyId).update("viewers", FieldValue.arrayUnion(uid)).await()
            _state.update { s ->
                s.copy(stories = s.stories.map { if (it.id == storyId) it.copy(seen = true) else it })
            }
        } catch (_: Throwable) {
            // View receipts are best-effort; opening the story still works.
        }
    }

    override suspend fun deleteStory(storyId: String) {
        val uid = currentUid ?: return
        val story = _state.value.stories.firstOrNull { it.id == storyId } ?: return
        if (story.userId != uid) {
            showMessage("You can only delete your own story.")
            return
        }
        try {
            storiesCol.document(storyId).delete().await()
            runCatching { storage.getReferenceFromUrl(story.mediaUrl).delete().await() }
            _state.update { s -> s.copy(stories = s.stories.filterNot { it.id == storyId }) }
            showMessage("Story deleted.")
        } catch (t: Throwable) {
            handleActionError("Couldn't delete the story. Please try again.", t)
        }
    }

    // ---------------------------------------------------------------------
    // Direct messages
    // ---------------------------------------------------------------------

    override suspend fun getOrCreateChat(peerId: String): String? {
        val uid = currentUid ?: return null
        if (peerId == uid) return null
        return try {
            val result = callFunction("getOrCreateChat", mapOf("peerId" to peerId))
            (result["chatId"] as? String)?.takeIf { it.isNotBlank() }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            handleActionError("Couldn't open the conversation. Please try again.", t)
            null
        }
    }

    override suspend fun loadMessages(chatId: String) {
        val key = StateKeys.messages(chatId)
        markLoading(key)
        try {
            val snap = chatsCol.document(chatId).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(300)
                .get().await()
            val messages = snap.documents.mapNotNull { doc ->
                val senderId = doc.getString("senderId") ?: return@mapNotNull null
                DirectMessage(
                    id = doc.id,
                    senderId = senderId,
                    text = doc.getString("text") ?: "",
                    createdAt = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                )
            }
            _state.update { s ->
                s.copy(
                    messages = s.messages + (chatId to messages),
                    loading = s.loading - key,
                    errors = s.errors - key,
                )
            }
        } catch (t: Throwable) {
            handleSectionError(key, t)
        }
    }

    override suspend fun refreshChats() {
        val uid = currentUid ?: return
        markLoading(StateKeys.CHATS)
        try {
            val snap = chatsCol.whereArrayContains("participants", uid).limit(50).get().await()
            val conversations = mutableListOf<Conversation>()
            snap.documents.forEach { doc ->
                val participants = (doc.get("participants") as? List<*>)?.filterIsInstance<String>() ?: return@forEach
                val peerId = participants.firstOrNull { it != uid } ?: return@forEach
                val lastText = doc.getString("lastMessage")
                if (lastText.isNullOrBlank()) return@forEach
                val lastSender = doc.getString("lastSenderId") ?: peerId
                val updatedAt = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                val unread = ((doc.get("unread") as? Map<*, *>)?.get(uid) as? Number)?.toInt() ?: 0
                conversations += Conversation(
                    id = doc.id,
                    participantId = peerId,
                    lastMessage = DirectMessage(
                        id = "last",
                        senderId = lastSender,
                        text = lastText,
                        createdAt = updatedAt,
                    ),
                    unreadCount = unread,
                    updatedAt = updatedAt,
                )
            }
            ensureUsers(conversations.map { it.participantId })
            _state.update { s ->
                s.copy(
                    conversations = conversations.sortedByDescending { it.updatedAt },
                    loading = s.loading - StateKeys.CHATS,
                    errors = s.errors - StateKeys.CHATS,
                )
            }
        } catch (t: Throwable) {
            handleSectionError(StateKeys.CHATS, t)
        }
    }

    override suspend fun sendMessage(chatId: String, peerId: String, text: String) {
        val uid = currentUid ?: return
        val error = Validators.messageError(text)
        if (error != null) {
            showMessage(error)
            return
        }
        val messageText = text.trim()
        try {
            val ensuredChat = getOrCreateChat(peerId) ?: return
            val actualChatId = ensuredChat
            val result = callFunction(
                "sendMessage",
                mapOf(
                    "peerId" to peerId,
                    "chatId" to actualChatId,
                    "text" to messageText,
                ),
            )
            val messageId = result["messageId"] as? String
                ?: throw IllegalStateException("Missing message id")
            val now = (result["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
            val message = DirectMessage(messageId, uid, messageText, now)
            _state.update { s ->
                val existingMessages = s.messages[chatId] ?: s.messages[actualChatId] ?: emptyList()
                val updatedMessages = existingMessages + message
                val convo = Conversation(
                    id = actualChatId,
                    participantId = peerId,
                    lastMessage = message,
                    unreadCount = 0,
                    updatedAt = now,
                )
                val conversations = (listOf(convo) + s.conversations.filterNot { it.id == actualChatId })
                    .sortedByDescending { it.updatedAt }
                s.copy(
                    messages = s.messages + (chatId to updatedMessages) + (actualChatId to updatedMessages),
                    conversations = conversations,
                )
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            handleActionError("Message not sent. Check your connection and try again.", t)
        }
    }

    override suspend fun markConversationRead(chatId: String) {
        val uid = currentUid ?: return
        try {
            callFunction("markChatRead", mapOf("chatId" to chatId))
            _state.update { s ->
                s.copy(
                    conversations = s.conversations.map {
                        if (it.id == chatId) it.copy(unreadCount = 0) else it
                    },
                )
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            // Read receipts are best-effort; keep the UI responsive.
        }
    }

    // ---------------------------------------------------------------------
    // Profile and settings
    // ---------------------------------------------------------------------

    override suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        avatarUri: Uri?,
    ): Boolean {
        val uid = currentUid ?: return false
        val name = displayName.trim()
        val newUsername = Validators.normalizeUsername(username)
        val cleanBio = bio.trim()
        val validationError = Validators.displayNameError(name)
            ?: Validators.usernameError(newUsername)
            ?: Validators.bioError(cleanBio)
        if (validationError != null) {
            setError(StateKeys.PROFILE_SAVE, validationError)
            return false
        }
        val currentUser = _state.value.users[uid]
        if (currentUser == null) {
            setError(StateKeys.PROFILE_SAVE, "Profile is not loaded yet.")
            return false
        }
        _state.update {
            it.copy(
                loading = it.loading + StateKeys.PROFILE_SAVE,
                errors = it.errors - StateKeys.PROFILE_SAVE,
            )
        }
        var uploadedAvatar: UploadedFile? = null
        return try {
            var newAvatarUrl = currentUser.avatarUrl
            if (avatarUri != null) {
                val contentType = appContext.contentResolver.getType(avatarUri) ?: "image/jpeg"
                if (!contentType.startsWith("image/")) {
                    throw IllegalArgumentException("Profile photo must be an image.")
                }
                val path = "avatars/$uid/${UUID.randomUUID()}.${extensionFor(contentType, MediaType.IMAGE)}"
                val uploaded = uploadFile(path, avatarUri, contentType, "Uploading photo…")
                uploadedAvatar = uploaded
                newAvatarUrl = uploaded.url
            }

            val oldAvatarUrl = currentUser.avatarUrl
            callFunction(
                "updateProfile",
                mapOf(
                    "displayName" to name,
                    "username" to newUsername,
                    "bio" to cleanBio,
                    "avatarUrl" to newAvatarUrl,
                ),
            )

            if (uploadedAvatar != null && oldAvatarUrl != null && oldAvatarUrl != newAvatarUrl) {
                runCatching { storage.getReferenceFromUrl(oldAvatarUrl).delete().await() }
            }
            val updatedUser = currentUser.copy(
                username = newUsername,
                displayName = name,
                bio = cleanBio,
                avatarUrl = newAvatarUrl,
            )
            _state.update { s ->
                s.copy(
                    users = s.users + (uid to updatedUser),
                    loading = s.loading - StateKeys.PROFILE_SAVE,
                    errors = s.errors - StateKeys.PROFILE_SAVE,
                    uploading = null,
                    message = "Profile updated.",
                )
            }
            true
        } catch (t: Throwable) {
            if (t is CancellationException) {
                _state.update { it.copy(uploading = null, loading = it.loading - StateKeys.PROFILE_SAVE) }
                throw t
            }
            uploadedAvatar?.path?.let { path ->
                runCatching { storage.reference.child(path).delete().await() }
            }
            val taken = isAlreadyExists(t)
            val message = when {
                taken -> "That username is already taken. Try another."
                t is IllegalArgumentException -> t.message ?: "Invalid profile details."
                t is FirebaseFunctionsException &&
                    t.code == FirebaseFunctionsException.Code.INVALID_ARGUMENT ->
                    t.message ?: "Invalid profile details."
                isPermissionDenied(t) -> "Profile update was blocked by Security Rules."
                else -> "Couldn't save your profile. Check your connection and try again."
            }
            _state.update {
                it.copy(
                    loading = it.loading - StateKeys.PROFILE_SAVE,
                    uploading = null,
                    errors = it.errors + (StateKeys.PROFILE_SAVE to message),
                )
            }
            false
        }
    }

    override suspend fun updateSettings(settings: UserSettings): Boolean {
        val uid = currentUid ?: return false
        markLoading(StateKeys.SETTINGS)
        return try {
            val oldPrivate = _state.value.settings.privateAccount
            callFunction(
                "updateSettings",
                mapOf(
                    "privateAccount" to settings.privateAccount,
                    "activityNotifications" to settings.activityNotifications,
                    "darkTheme" to settings.darkTheme,
                ),
            )

            _state.update { s ->
                val updatedMe = s.users[uid]?.copy(privateAccount = settings.privateAccount)
                val updatedExplore = if (settings.privateAccount) {
                    s.explorePosts.filterNot { it.authorId == uid }
                } else {
                    s.explorePosts
                }
                val updatedReels = if (settings.privateAccount) {
                    s.reels.filterNot { it.authorId == uid }
                } else {
                    s.reels
                }
                s.copy(
                    settings = settings,
                    users = if (updatedMe != null) s.users + (uid to updatedMe) else s.users,
                    explorePosts = updatedExplore,
                    reels = updatedReels,
                    loading = s.loading - StateKeys.SETTINGS,
                    errors = s.errors - StateKeys.SETTINGS,
                    message = "Settings saved.",
                )
            }
            if (oldPrivate && !settings.privateAccount) {
                refreshExplore()
                refreshReels()
            }
            true
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            _state.update {
                it.copy(
                    loading = it.loading - StateKeys.SETTINGS,
                    errors = it.errors + (StateKeys.SETTINGS to "Couldn't save settings. Please try again."),
                )
            }
            false
        }
    }
}
