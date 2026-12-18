package com.pulse.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pulse.app.PulseViewModel
import com.pulse.app.data.ConnectionKind
import com.pulse.app.data.StateKeys
import com.pulse.app.model.AuthStatus
import com.pulse.app.model.Conversation
import com.pulse.app.model.NotificationKind
import com.pulse.app.model.SocialState
import com.pulse.app.model.User
import com.pulse.app.ui.components.EmptyState
import com.pulse.app.ui.components.PulseTopBar
import com.pulse.app.ui.components.SectionError
import com.pulse.app.ui.components.SectionLoading
import com.pulse.app.ui.screens.ActivityScreen
import com.pulse.app.ui.screens.AuthScreen
import com.pulse.app.ui.screens.ChatScreen
import com.pulse.app.ui.screens.ConnectionsScreen
import com.pulse.app.ui.screens.CreateScreen
import com.pulse.app.ui.screens.DirectInboxScreen
import com.pulse.app.ui.screens.EditProfileScreen
import com.pulse.app.ui.screens.ExploreScreen
import com.pulse.app.ui.screens.HomeScreen
import com.pulse.app.ui.screens.PostDetailScreen
import com.pulse.app.ui.screens.ProfileScreen
import com.pulse.app.ui.screens.ReelsScreen
import com.pulse.app.ui.screens.SettingsScreen
import com.pulse.app.ui.screens.StoryViewerScreen
import com.pulse.app.ui.theme.PulseTheme
import kotlinx.coroutines.launch

enum class TopTab(val label: String) {
    Home("Home"),
    Search("Search"),
    Create("Create"),
    Reels("Reels"),
    Profile("Profile"),
}

sealed interface DetailRoute {
    data class Post(val postId: String) : DetailRoute
    data object Activity : DetailRoute
    data object Direct : DetailRoute
    data class Chat(val conversationId: String, val peerId: String) : DetailRoute
    data object Settings : DetailRoute
    data class Profile(val userId: String) : DetailRoute
    data object EditProfile : DetailRoute
    data class Story(val storyId: String) : DetailRoute
    data class Connections(val userId: String, val kind: ConnectionKind) : DetailRoute
}

@Composable
fun PulseApp(viewModel: PulseViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    PulseTheme(darkTheme = state.settings.darkTheme) {
        when {
            state.authStatus == AuthStatus.Loading && !state.signedIn -> AuthSplash()
            !state.signedIn -> AuthScreen(
                authError = state.authError,
                authBusy = state.authBusy,
                onSignIn = viewModel::signIn,
                onSignUp = viewModel::signUp,
                onClearError = viewModel::clearAuthError,
            )
            else -> SignedInApp(state = state, viewModel = viewModel)
        }
    }
}

@Composable
private fun AuthSplash() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Pulse",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            androidx.compose.foundation.layout.Spacer(Modifier.size(16.dp))
            CircularProgressIndicator(modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
        }
    }
}

@Composable
private fun SignedInApp(
    state: SocialState,
    viewModel: PulseViewModel,
) {
    var selectedTab by rememberSaveable(state.currentUserId) { mutableStateOf(TopTab.Home) }
    val detailStack = remember(state.currentUserId) { mutableStateListOf<DetailRoute>() }
    val snackbarHostState = remember { SnackbarHostState() }
    val currentUser = state.users[state.currentUserId]

    LaunchedEffect(state.message) {
        val message = state.message
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.dismissMessage()
        }
    }

    val push: (DetailRoute) -> Unit = { detailStack.add(it) }
    val pop: () -> Unit = {
        if (detailStack.isNotEmpty()) detailStack.removeAt(detailStack.lastIndex)
    }

    BackHandler(enabled = detailStack.isNotEmpty()) { pop() }
    BackHandler(enabled = detailStack.isEmpty() && selectedTab != TopTab.Home) {
        selectedTab = TopTab.Home
    }

    if (currentUser == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            PulseTopBar(title = "Pulse")
            EmptyState(
                icon = Icons.Outlined.Person,
                title = "Session unavailable",
                message = "We couldn't load your profile. Check your connection and try again.",
                modifier = Modifier.fillMaxSize(),
            )
            Button(
                onClick = viewModel::signOut,
                modifier = Modifier.padding(horizontal = 24.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Sign out")
            }
        }
        return
    }

    val detail = detailStack.lastOrNull()
    val scope = rememberCoroutineScope()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (detail == null) {
                PulseBottomBar(
                    selectedTab = selectedTab,
                    onSelect = { selectedTab = it },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            if (detail != null) {
                DetailContent(
                    detail = detail,
                    state = state,
                    currentUser = currentUser,
                    viewModel = viewModel,
                    detailStack = detailStack,
                    push = push,
                    pop = pop,
                )
            } else {
                when (selectedTab) {
                    TopTab.Home -> HomeScreen(
                        state = state,
                        onOpenActivity = { push(DetailRoute.Activity) },
                        onOpenDirect = { push(DetailRoute.Direct) },
                        onOpenStory = { push(DetailRoute.Story(it)) },
                        onOpenPost = { push(DetailRoute.Post(it)) },
                        onOpenProfile = { push(DetailRoute.Profile(it)) },
                        onOpenExplore = { selectedTab = TopTab.Search },
                        onOpenCreate = { selectedTab = TopTab.Create },
                        onToggleLike = viewModel::toggleLike,
                        onToggleSave = viewModel::toggleSave,
                        onEditPost = { postId, caption -> viewModel.updatePostCaption(postId, caption) },
                        onDeletePost = viewModel::deletePost,
                        onCreateStory = { uri, mediaType ->
                            scope.launch { viewModel.createStory(uri, mediaType, "") }
                        },
                        onRefresh = {
                            viewModel.refreshFeed()
                            viewModel.refreshStories()
                        },
                    )

                    TopTab.Search -> ExploreScreen(
                        state = state,
                        onSearch = viewModel::searchUsers,
                        onOpenPost = { push(DetailRoute.Post(it)) },
                        onOpenProfile = { push(DetailRoute.Profile(it)) },
                        onToggleFollow = viewModel::toggleFollow,
                        onRefresh = viewModel::refreshExplore,
                    )

                    TopTab.Create -> CreateScreen(
                        currentUser = currentUser,
                        uploading = state.uploading,
                        uploadError = state.errors[StateKeys.UPLOAD],
                        onPublish = { uri, mediaType, caption, location ->
                            val ok = viewModel.createPost(uri, mediaType, caption, location)
                            if (ok) selectedTab = TopTab.Home
                            ok
                        },
                    )

                    TopTab.Reels -> ReelsScreen(
                        state = state,
                        onRefresh = viewModel::refreshReels,
                        onToggleLike = viewModel::toggleLike,
                        onToggleFollow = viewModel::toggleFollow,
                        onOpenProfile = { push(DetailRoute.Profile(it)) },
                        onLoadComments = viewModel::loadComments,
                        onAddComment = { postId, text, parentId ->
                            viewModel.addComment(postId, text, parentId)
                        },
                        onDeleteComment = { postId, commentId ->
                            viewModel.deleteComment(postId, commentId)
                        },
                        onOpenPost = { push(DetailRoute.Post(it)) },
                    )

                    TopTab.Profile -> ProfileScreen(
                        state = state,
                        userId = state.currentUserId,
                        isRoot = true,
                        onBack = null,
                        onLoad = { viewModel.loadProfile(state.currentUserId) },
                        onLoadSaved = viewModel::refreshSaved,
                        onOpenSettings = { push(DetailRoute.Settings) },
                        onOpenEditProfile = { push(DetailRoute.EditProfile) },
                        onOpenPost = { push(DetailRoute.Post(it)) },
                        onOpenDirect = { push(DetailRoute.Direct) },
                        onMessageUser = {},
                        onToggleFollow = viewModel::toggleFollow,
                        onOpenConnections = { userId, kind ->
                            push(DetailRoute.Connections(userId, kind))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailContent(
    detail: DetailRoute,
    state: SocialState,
    currentUser: User,
    viewModel: PulseViewModel,
    detailStack: SnapshotStateList<DetailRoute>,
    push: (DetailRoute) -> Unit,
    pop: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    val openChatWith: (String) -> Unit = { peerId ->
        scope.launch {
            val chatId = viewModel.getOrCreateChat(peerId)
            if (chatId != null) {
                viewModel.loadMessages(chatId)
                push(DetailRoute.Chat(chatId, peerId))
            }
        }
    }

    when (detail) {
        is DetailRoute.Story -> {
            val story = state.stories.firstOrNull { it.id == detail.storyId }
            val author = story?.let { state.users[it.userId] }
            if (story != null && author != null) {
                StoryViewerScreen(
                    story = story,
                    author = author,
                    isOwnStory = story.userId == state.currentUserId,
                    onClose = pop,
                    onSeen = { viewModel.markStorySeen(story.id) },
                    onDelete = {
                        viewModel.deleteStory(story.id)
                        pop()
                    },
                    onOpenProfile = { push(DetailRoute.Profile(it)) },
                )
            } else {
                MissingDetail(title = "Story", onBack = pop)
            }
        }

        is DetailRoute.Post -> PostDetailRoute(
            postId = detail.postId,
            state = state,
            viewModel = viewModel,
            push = push,
            pop = pop,
        )

        DetailRoute.Activity -> {
            LaunchedEffect(Unit) { viewModel.refreshActivity() }
            ActivityScreen(
                activity = state.activity,
                users = state.users,
                loading = StateKeys.ACTIVITY in state.loading,
                error = state.errors[StateKeys.ACTIVITY],
                onBack = pop,
                onMarkAllRead = viewModel::markAllActivityRead,
                onOpenItem = { item ->
                    viewModel.markActivityRead(item.id)
                    val targetPost = item.targetPostId
                    val opensPostFirst = item.kind == NotificationKind.LIKE ||
                        item.kind == NotificationKind.COMMENT ||
                        item.kind == NotificationKind.MENTION
                    if (opensPostFirst && targetPost != null) {
                        push(DetailRoute.Post(targetPost))
                    } else if (state.users.containsKey(item.actorId)) {
                        push(DetailRoute.Profile(item.actorId))
                    } else if (targetPost != null) {
                        push(DetailRoute.Post(targetPost))
                    }
                },
                onRespondFollowRequest = { item, accept ->
                    viewModel.respondFollowRequest(item.id, item.actorId, accept)
                },
                onRefresh = viewModel::refreshActivity,
            )
        }

        DetailRoute.Direct -> {
            LaunchedEffect(Unit) { viewModel.refreshChats() }
            DirectInboxScreen(
                conversations = state.conversations,
                users = state.users,
                currentUserId = state.currentUserId,
                loading = StateKeys.CHATS in state.loading,
                error = state.errors[StateKeys.CHATS],
                onBack = pop,
                onOpenChat = { conversation ->
                    push(DetailRoute.Chat(conversation.id, conversation.participantId))
                },
                onRefresh = viewModel::refreshChats,
            )
        }

        is DetailRoute.Chat -> {
            val conversation = state.conversations.firstOrNull { it.id == detail.conversationId }
            val peerId = detail.peerId.ifBlank {
                conversation?.participantId ?: ""
            }
            val participant = state.users[peerId] ?: conversation?.let { state.users[it.participantId] }
            if (participant == null) {
                MissingDetail(title = "Conversation", onBack = pop)
            } else {
                val conversationForUi = conversation ?: Conversation(
                    id = detail.conversationId,
                    participantId = participant.id,
                )
                val messagesKey = StateKeys.messages(detail.conversationId)
                ChatScreen(
                    conversation = conversationForUi,
                    participant = participant,
                    currentUser = currentUser,
                    messages = state.messages[detail.conversationId],
                    loading = messagesKey in state.loading,
                    error = state.errors[messagesKey],
                    onBack = pop,
                    onSend = { text ->
                        viewModel.sendMessage(detail.conversationId, participant.id, text)
                    },
                    onMarkRead = { viewModel.markConversationRead(detail.conversationId) },
                    onLoadMessages = { viewModel.loadMessages(detail.conversationId) },
                    onOpenProfile = { push(DetailRoute.Profile(participant.id)) },
                )
            }
        }

        DetailRoute.Settings -> SettingsScreen(
            settings = state.settings,
            currentUser = currentUser,
            saving = StateKeys.SETTINGS in state.loading,
            error = state.errors[StateKeys.SETTINGS],
            onBack = pop,
            onEditProfile = { push(DetailRoute.EditProfile) },
            onUpdate = viewModel::updateSettings,
            onLogout = {
                detailStack.clear()
                viewModel.signOut()
            },
        )

        is DetailRoute.Profile -> ProfileScreen(
            state = state,
            userId = detail.userId,
            isRoot = false,
            onBack = pop,
            onLoad = { viewModel.loadProfile(detail.userId) },
            onLoadSaved = viewModel::refreshSaved,
            onOpenSettings = { push(DetailRoute.Settings) },
            onOpenEditProfile = { push(DetailRoute.EditProfile) },
            onOpenPost = { push(DetailRoute.Post(it)) },
            onOpenDirect = { push(DetailRoute.Direct) },
            onMessageUser = openChatWith,
            onToggleFollow = viewModel::toggleFollow,
            onOpenConnections = { userId, kind ->
                push(DetailRoute.Connections(userId, kind))
            },
        )

        DetailRoute.EditProfile -> EditProfileScreen(
            user = currentUser,
            saving = StateKeys.PROFILE_SAVE in state.loading,
            uploading = state.uploading,
            error = state.errors[StateKeys.PROFILE_SAVE],
            onBack = pop,
            onSave = { displayName, username, bio, avatarUri ->
                viewModel.updateProfile(displayName, username, bio, avatarUri)
            },
            onSaved = pop,
        )

        is DetailRoute.Connections -> ConnectionsScreen(
            state = state,
            userId = detail.userId,
            kind = detail.kind,
            isSelf = detail.userId == state.currentUserId,
            onBack = pop,
            onLoad = { viewModel.loadConnections(detail.userId, detail.kind) },
            onOpenProfile = { push(DetailRoute.Profile(it)) },
            onToggleFollow = viewModel::toggleFollow,
        )
    }
}

@Composable
private fun PostDetailRoute(
    postId: String,
    state: SocialState,
    viewModel: PulseViewModel,
    push: (DetailRoute) -> Unit,
    pop: () -> Unit,
) {
    val post = state.findPost(postId)
    val postKey = StateKeys.post(postId)
    val commentsKey = StateKeys.comments(postId)

    LaunchedEffect(postId) {
        viewModel.loadPost(postId)
        viewModel.loadComments(postId)
    }

    if (post == null) {
        val postError = state.errors[postKey]
        Column(modifier = Modifier.fillMaxSize()) {
            PulseTopBar(title = "Post", onBack = pop)
            if (postError != null) {
                SectionError(
                    message = postError,
                    onRetry = { viewModel.loadPost(postId) },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                SectionLoading(Modifier.fillMaxSize())
            }
        }
        return
    }

    val author = state.users[post.authorId]
    if (author == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            PulseTopBar(title = "Post", onBack = pop)
            SectionLoading(Modifier.fillMaxSize())
        }
        return
    }

    val comments = state.comments[postId]
    PostDetailScreen(
        post = post,
        author = author,
        users = state.users,
        comments = comments,
        commentsLoading = commentsKey in state.loading,
        commentsError = if (comments == null) state.errors[commentsKey] else null,
        currentUserId = state.currentUserId,
        onBack = pop,
        onLike = { viewModel.toggleLike(postId) },
        onSave = { viewModel.toggleSave(postId) },
        onAddComment = { text, parentId -> viewModel.addComment(postId, text, parentId) },
        onDeleteComment = { commentId -> viewModel.deleteComment(postId, commentId) },
        onEditCaption = { caption -> viewModel.updatePostCaption(postId, caption) },
        onDeletePost = {
            viewModel.deletePost(postId)
            pop()
        },
        onLoadComments = { viewModel.loadComments(postId) },
        onOpenProfile = { push(DetailRoute.Profile(it)) },
    )
}

@Composable
private fun MissingDetail(
    title: String,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        PulseTopBar(title = title, onBack = onBack)
        EmptyState(
            icon = Icons.Outlined.Search,
            title = "Not available",
            message = "This content is no longer available.",
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun PulseBottomBar(
    selectedTab: TopTab,
    onSelect: (TopTab) -> Unit,
) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
        ) {
            TopTab.entries.forEach { tab ->
                val selected = selectedTab == tab
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(tab) },
                    icon = {
                        Icon(
                            imageVector = tabIcon(tab, selected),
                            contentDescription = tab.label,
                            modifier = Modifier.size(25.dp),
                        )
                    },
                    label = {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

private fun tabIcon(tab: TopTab, selected: Boolean): ImageVector = when (tab) {
    TopTab.Home -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
    TopTab.Search -> if (selected) Icons.Filled.Search else Icons.Outlined.Search
    TopTab.Create -> if (selected) Icons.Filled.AddBox else Icons.Outlined.AddBox
    TopTab.Reels -> if (selected) Icons.Filled.VideoLibrary else Icons.Outlined.VideoLibrary
    TopTab.Profile -> if (selected) Icons.Filled.Person else Icons.Outlined.Person
}
