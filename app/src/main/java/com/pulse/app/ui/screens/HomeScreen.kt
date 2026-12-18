package com.pulse.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.pulse.app.data.StateKeys
import com.pulse.app.model.MediaType
import com.pulse.app.model.Post
import com.pulse.app.model.SocialState
import com.pulse.app.model.Story
import com.pulse.app.model.User
import com.pulse.app.ui.components.Avatar
import com.pulse.app.ui.components.EmptyState
import com.pulse.app.ui.components.MediaThumb
import com.pulse.app.ui.components.PulseTopBar
import com.pulse.app.ui.components.SectionError
import com.pulse.app.ui.components.SectionLoading
import com.pulse.app.ui.components.TopBarIcon
import com.pulse.app.ui.components.VerifiedBadge
import com.pulse.app.ui.components.formatCount
import com.pulse.app.ui.components.mutedRingBrush
import com.pulse.app.ui.components.shareText
import com.pulse.app.ui.theme.PulseColors
import com.pulse.app.util.TimeFormat

@Composable
fun HomeScreen(
    state: SocialState,
    onOpenActivity: () -> Unit,
    onOpenDirect: () -> Unit,
    onOpenStory: (String) -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenExplore: () -> Unit,
    onOpenCreate: () -> Unit,
    onToggleLike: (String) -> Unit,
    onToggleSave: (String) -> Unit,
    onEditPost: (String, String) -> Unit,
    onDeletePost: (String) -> Unit,
    onCreateStory: (Uri, MediaType) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val unreadActivity = state.activity.count { !it.read }
    val unreadMessages = state.conversations.sumOf { it.unreadCount }
    val currentUser = state.users[state.currentUserId]
    val feedLoading = StateKeys.FEED in state.loading
    val feedError = state.errors[StateKeys.FEED]
    var editPostId by rememberSaveable { mutableStateOf<String?>(null) }
    var editDraft by rememberSaveable { mutableStateOf("") }
    var deletePostId by rememberSaveable { mutableStateOf<String?>(null) }

    val storyPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: "image/*"
            val mediaType = if (mime.startsWith("video/")) MediaType.VIDEO else MediaType.IMAGE
            onCreateStory(uri, mediaType)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        PulseTopBar(
            title = "Pulse",
            actions = {
                TopBarIcon(
                    icon = Icons.Outlined.NotificationsNone,
                    contentDescription = "Activity",
                    onClick = onOpenActivity,
                    badgeCount = unreadActivity,
                )
                TopBarIcon(
                    icon = Icons.Outlined.MailOutline,
                    contentDescription = "Messages",
                    onClick = onOpenDirect,
                    badgeCount = unreadMessages,
                )
            },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

        val uploading = state.uploading
        if (uploading != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = uploading.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(5.dp))
                val progress = uploading.progress
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        when {
            feedLoading && state.feedPosts.isEmpty() -> SectionLoading(Modifier.fillMaxSize())
            feedError != null && state.feedPosts.isEmpty() -> SectionError(
                message = feedError,
                onRetry = onRefresh,
                modifier = Modifier.fillMaxSize(),
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
            ) {
                item(key = "stories") {
                    StoryTray(
                        currentUser = currentUser,
                        stories = state.stories,
                        users = state.users,
                        onAddStory = {
                            storyPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                            )
                        },
                        onStoryClick = onOpenStory,
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                    )
                }
                if (state.feedPosts.isEmpty()) {
                    item(key = "empty-feed") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            EmptyState(
                                icon = Icons.Outlined.Home,
                                title = "Your feed is empty",
                                message = "Find people to follow, or share your first post. New posts from people you follow will show up here.",
                            )
                            Row(
                                modifier = Modifier.padding(bottom = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(onClick = onOpenExplore) {
                                    Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Find people")
                                }
                                Button(onClick = onOpenCreate) {
                                    Text("Create post")
                                }
                            }
                        }
                    }
                } else {
                    items(items = state.feedPosts, key = { it.id }) { post ->
                        val author = state.users[post.authorId] ?: return@items
                        PostCard(
                            post = post,
                            author = author,
                            users = state.users,
                            isOwnPost = post.authorId == state.currentUserId,
                            onLike = { onToggleLike(post.id) },
                            onSave = { onToggleSave(post.id) },
                            onOpenPost = { onOpenPost(post.id) },
                            onOpenProfile = { onOpenProfile(author.id) },
                            onEdit = {
                                editPostId = post.id
                                editDraft = post.caption
                            },
                            onDelete = { deletePostId = post.id },
                            onShare = {
                                shareText(
                                    context,
                                    "Check out @${author.username} on Pulse: ${post.caption.ifBlank { "a new post" }}",
                                )
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }

    val editingPost = editPostId
    if (editingPost != null) {
        AlertDialog(
            onDismissRequest = { editPostId = null },
            title = { Text("Edit caption") },
            text = {
                OutlinedTextField(
                    value = editDraft,
                    onValueChange = { if (it.length <= 2200) editDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Write a caption…") },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    supportingText = { Text("${editDraft.length} / 2200") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onEditPost(editingPost, editDraft)
                        editPostId = null
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editPostId = null }) { Text("Cancel") }
            },
        )
    }

    val deletingPostId = deletePostId
    if (deletingPostId != null) {
        AlertDialog(
            onDismissRequest = { deletePostId = null },
            title = { Text("Delete post?") },
            text = { Text("This permanently removes the post, its media, and its comments.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePost(deletingPostId)
                        deletePostId = null
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletePostId = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
fun StoryTray(
    currentUser: User?,
    stories: List<Story>,
    users: Map<String, User>,
    onAddStory: () -> Unit,
    onStoryClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "add-story") {
            Column(
                modifier = Modifier
                    .width(72.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onAddStory)
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    if (currentUser != null) {
                        Avatar(user = currentUser, size = 58.dp)
                    } else {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add to your story",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Your story",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        items(items = stories, key = { it.id }) { story ->
            val user = users[story.userId] ?: return@items
            Column(
                modifier = Modifier
                    .width(72.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onStoryClick(story.id) }
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Avatar(
                        user = user,
                        size = 58.dp,
                        ring = true,
                        ringBrush = if (story.seen) mutedRingBrush() else null,
                    )
                    if (story.mediaType == MediaType.VIDEO) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .background(Color.Black.copy(alpha = 0.65f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Video story",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (story.userId == currentUser?.id) "Your story" else user.username,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun PostCard(
    post: Post,
    author: User,
    users: Map<String, User>,
    isOwnPost: Boolean,
    onLike: () -> Unit,
    onSave: () -> Unit,
    onOpenPost: () -> Unit,
    onOpenProfile: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenProfile)
                    .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(user = author, size = 38.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = author.username,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (author.isVerified) {
                            Spacer(Modifier.width(4.dp))
                            VerifiedBadge()
                        }
                    }
                    if (post.location != null) {
                        Text(
                            text = post.location,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(
                            imageVector = Icons.Outlined.MoreHoriz,
                            contentDescription = "Post options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (isOwnPost) {
                            DropdownMenuItem(
                                text = { Text("Edit caption") },
                                onClick = {
                                    menuOpen = false
                                    onEdit()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Delete post", color = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    menuOpen = false
                                    onDelete()
                                },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("View profile") },
                                onClick = {
                                    menuOpen = false
                                    onOpenProfile()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Open post") },
                                onClick = {
                                    menuOpen = false
                                    onOpenPost()
                                },
                            )
                        }
                    }
                }
            }

            MediaThumb(
                post = post,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.08f)
                    .clickable(onClick = onOpenPost),
                contentDescription = "Post by ${author.username}: ${post.caption}",
                showPlayBadge = true,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onLike) {
                    Icon(
                        imageVector = if (post.liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (post.liked) "Unlike post" else "Like post",
                        tint = if (post.liked) PulseColors.Coral else MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(onClick = onOpenPost) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = "Open comments",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Outlined.Send,
                        contentDescription = "Share post",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onSave) {
                    Icon(
                        imageVector = if (post.saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (post.saved) "Remove from saved" else "Save post",
                        tint = if (post.saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
            ) {
                Text(
                    text = "${formatCount(post.likeCount)} like${if (post.likeCount == 1) "" else "s"}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (post.caption.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                append(author.username)
                            }
                            append("  ")
                            append(post.caption)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (post.commentCount > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (post.commentCount == 1) {
                            "View 1 comment"
                        } else {
                            "View all ${post.commentCount} comments"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable(onClick = onOpenPost),
                    )
                    val latestText = post.latestCommentText
                    val latestAuthorId = post.latestCommentAuthorId
                    if (!latestText.isNullOrBlank() && latestAuthorId != null) {
                        val latestAuthor = users[latestAuthorId]?.username ?: "user"
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                    append(latestAuthor)
                                }
                                append("  ")
                                append(latestText)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = TimeFormat.relativeTime(post.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
