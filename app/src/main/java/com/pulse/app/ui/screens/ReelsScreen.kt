package com.pulse.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.ui.AspectRatioFrameLayout
import com.pulse.app.data.StateKeys
import com.pulse.app.model.Comment
import com.pulse.app.model.FollowStatus
import com.pulse.app.model.Post
import com.pulse.app.model.SocialState
import com.pulse.app.model.User
import com.pulse.app.ui.components.Avatar
import com.pulse.app.ui.components.EmptyState
import com.pulse.app.ui.components.PulseTopBar
import com.pulse.app.ui.components.SectionError
import com.pulse.app.ui.components.SectionLoading
import com.pulse.app.ui.components.TopBarIcon
import com.pulse.app.ui.components.VerifiedBadge
import com.pulse.app.ui.components.VideoPlayer
import com.pulse.app.ui.components.formatCount
import com.pulse.app.ui.components.shareText
import com.pulse.app.ui.theme.PulseColors
import com.pulse.app.util.TimeFormat

@Composable
fun ReelsScreen(
    state: SocialState,
    onRefresh: () -> Unit,
    onToggleLike: (String) -> Unit,
    onToggleFollow: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onLoadComments: (String) -> Unit,
    onAddComment: (String, String, String?) -> Unit,
    onDeleteComment: (String, String) -> Unit,
    onOpenPost: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reels = state.reels
    val context = LocalContext.current
    val loading = StateKeys.REELS in state.loading
    val error = state.errors[StateKeys.REELS]
    var commentsReelId by rememberSaveable { mutableStateOf<String?>(null) }

    when {
        reels.isEmpty() && loading -> Column(modifier = modifier.fillMaxSize()) {
            PulseTopBar(title = "Reels")
            SectionLoading(Modifier.fillMaxSize())
        }

        reels.isEmpty() && error != null -> Column(modifier = modifier.fillMaxSize()) {
            PulseTopBar(title = "Reels")
            SectionError(
                message = error,
                onRetry = onRefresh,
                modifier = Modifier.fillMaxSize(),
            )
        }

        reels.isEmpty() -> Column(modifier = modifier.fillMaxSize()) {
            PulseTopBar(
                title = "Reels",
                actions = {
                    TopBarIcon(
                        icon = Icons.Outlined.Refresh,
                        contentDescription = "Refresh reels",
                        onClick = onRefresh,
                    )
                },
            )
            EmptyState(
                icon = Icons.Outlined.VideoLibrary,
                title = "No reels yet",
                message = "Share a video post from the Create tab and it will appear here for everyone to watch.",
                modifier = Modifier.fillMaxSize(),
            )
        }

        else -> {
            val pagerState = rememberPagerState(pageCount = { reels.size })
            LaunchedEffect(reels.size) {
                if (pagerState.currentPage >= reels.size) pagerState.scrollToPage(0)
            }
            val commentsOpen = commentsReelId != null
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                VerticalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                ) { page ->
                    val reel = reels[page] ?: return@VerticalPager
                    val author = state.users[reel.authorId] ?: return@VerticalPager
                    ReelPage(
                        reel = reel,
                        author = author,
                        isSelf = author.id == state.currentUserId,
                        isActive = pagerState.currentPage == page && !commentsOpen,
                        onLike = { onToggleLike(reel.id) },
                        onComments = {
                            commentsReelId = reel.id
                            onLoadComments(reel.id)
                        },
                        onShare = {
                            shareText(
                                context,
                                "Watch @${author.username}'s reel on Pulse: ${reel.caption}",
                            )
                        },
                        onOpenProfile = { onOpenProfile(author.id) },
                        onToggleFollow = { onToggleFollow(author.id) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Reels",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh reels",
                            tint = Color.White,
                        )
                    }
                }
            }

            val activeReel = commentsReelId?.let { id -> reels.firstOrNull { it.id == id } }
            if (activeReel != null) {
                val comments = state.comments[activeReel.id]
                val commentsKey = StateKeys.comments(activeReel.id)
                ReelCommentsSheet(
                    reel = activeReel,
                    comments = comments,
                    users = state.users,
                    currentUserId = state.currentUserId,
                    loading = commentsKey in state.loading,
                    error = state.errors[commentsKey],
                    onDismiss = { commentsReelId = null },
                    onRetry = { onLoadComments(activeReel.id) },
                    onAddComment = { text, parentId -> onAddComment(activeReel.id, text, parentId) },
                    onDeleteComment = { commentId -> onDeleteComment(activeReel.id, commentId) },
                    onOpenProfile = onOpenProfile,
                )
            }
        }
    }
}

@Composable
private fun ReelPage(
    reel: Post,
    author: User,
    isSelf: Boolean,
    isActive: Boolean,
    onLike: () -> Unit,
    onComments: () -> Unit,
    onShare: () -> Unit,
    onOpenProfile: () -> Unit,
    onToggleFollow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var paused by rememberSaveable(reel.id) { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }

    Box(modifier = modifier.background(Color.Black)) {
        VideoPlayer(
            url = reel.mediaUrl,
            active = isActive && !paused,
            autoPlay = true,
            showControls = false,
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = { paused = !paused },
                ),
        )
        if (paused) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(66.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Resume reel",
                    tint = Color.White,
                    modifier = Modifier.size(40.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.35f),
                            Color.Transparent,
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.78f),
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, end = 86.dp, bottom = 20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable(onClick = onOpenProfile),
            ) {
                Avatar(user = author, size = 40.dp, ring = true)
                Spacer(Modifier.width(9.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = author.username,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (author.isVerified) {
                        Spacer(Modifier.width(4.dp))
                        VerifiedBadge()
                    }
                }
            }
            if (!isSelf) {
                Spacer(Modifier.height(10.dp))
                val (label, filled) = when (author.followStatus) {
                    FollowStatus.FOLLOWING -> "Following" to false
                    FollowStatus.PENDING -> "Requested" to false
                    FollowStatus.NONE -> "Follow" to true
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(50))
                        .background(if (filled) Color.White else Color.White.copy(alpha = 0.16f))
                        .clickable(onClick = onToggleFollow)
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = label,
                        color = if (filled) Color.Black else Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (reel.caption.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = reel.caption,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            reel.location?.let { place ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = place,
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = TimeFormat.relativeTime(reel.createdAt),
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 6.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ReelRailAction(
                icon = if (reel.liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = if (reel.liked) "Unlike reel" else "Like reel",
                tint = if (reel.liked) PulseColors.Coral else Color.White,
                count = formatCount(reel.likeCount),
                onClick = onLike,
            )
            ReelRailAction(
                icon = Icons.Outlined.ChatBubbleOutline,
                contentDescription = "Open comments",
                tint = Color.White,
                count = formatCount(reel.commentCount),
                onClick = onComments,
            )
            ReelRailAction(
                icon = Icons.Outlined.Send,
                contentDescription = "Share reel",
                tint = Color.White,
                count = "Share",
                onClick = onShare,
            )
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .border(2.dp, Color.White.copy(alpha = 0.65f), CircleShape)
                    .clickable(onClick = onOpenProfile),
                contentAlignment = Alignment.Center,
            ) {
                Avatar(user = author, size = 30.dp)
            }
        }
    }
}

@Composable
private fun ReelRailAction(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    count: String,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(30.dp),
            )
        }
        Text(
            text = count,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReelCommentsSheet(
    reel: Post,
    comments: List<Comment>?,
    users: Map<String, User>,
    currentUserId: String,
    loading: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onAddComment: (String, String?) -> Unit,
    onDeleteComment: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    var draft by rememberSaveable(reel.id) { mutableStateOf("") }
    var replyTo by rememberSaveable(reel.id) { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val replyAuthor = replyTo?.let { id -> comments?.firstOrNull { it.id == id }?.let { users[it.authorId] } }
    val topLevel = comments.orEmpty().filter { it.parentId == null }
    val repliesByParent = comments.orEmpty().filter { it.parentId != null }.groupBy { it.parentId }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (reel.commentCount == 1) "1 comment" else "${reel.commentCount} comments",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close comments")
                }
            }

            when {
                comments == null && loading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                }

                comments == null && error != null -> Column(
                    modifier = Modifier.padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = onRetry) { Text("Try again") }
                }

                topLevel.isEmpty() -> Text(
                    text = "No comments yet. Start the conversation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )

                else -> LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    items(topLevel, key = { it.id }) { comment ->
                        val canDelete = comment.authorId == currentUserId || reel.authorId == currentUserId
                        CommentThreadItem(
                            comment = comment,
                            author = users[comment.authorId],
                            canDelete = canDelete,
                            isReply = false,
                            onReply = { replyTo = comment.id },
                            onDelete = { onDeleteComment(comment.id) },
                            onOpenProfile = onOpenProfile,
                        )
                        val replies = repliesByParent[comment.id].orEmpty()
                        replies.forEach { reply ->
                            val replyCanDelete = reply.authorId == currentUserId || reel.authorId == currentUserId
                            CommentThreadItem(
                                comment = reply,
                                author = users[reply.authorId],
                                canDelete = replyCanDelete,
                                isReply = true,
                                onReply = { replyTo = comment.id },
                                onDelete = { onDeleteComment(reply.id) },
                                onOpenProfile = onOpenProfile,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            if (replyTo != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Replying to @${replyAuthor?.username ?: "user"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { replyTo = null },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Cancel reply",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 1000) draft = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(if (replyTo == null) "Add a comment…" else "Write a reply…") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onAddComment(draft, replyTo)
                            draft = ""
                            replyTo = null
                        }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Send,
                        contentDescription = "Send comment",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentThreadItem(
    comment: Comment,
    author: User?,
    canDelete: Boolean,
    isReply: Boolean,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    if (author == null) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isReply) 44.dp else 0.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Avatar(
            user = author,
            size = if (isReply) 28.dp else 34.dp,
            modifier = Modifier.clickable { onOpenProfile(author.id) },
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = author.username,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (author.isVerified) {
                    Spacer(Modifier.width(4.dp))
                    VerifiedBadge()
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = TimeFormat.relativeTime(comment.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = comment.text,
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onReply,
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp),
                ) {
                    Text("Reply", style = MaterialTheme.typography.labelMedium)
                }
                if (canDelete) {
                    Spacer(Modifier.width(12.dp))
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete comment",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }
    }
}
