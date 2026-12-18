package com.pulse.app.ui.screens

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.media3.ui.AspectRatioFrameLayout
import com.pulse.app.model.Comment
import com.pulse.app.model.Post
import com.pulse.app.model.User
import com.pulse.app.ui.components.Avatar
import com.pulse.app.ui.components.PulseTopBar
import com.pulse.app.ui.components.RemoteMedia
import com.pulse.app.ui.components.VideoPlayer
import com.pulse.app.ui.components.VerifiedBadge
import com.pulse.app.ui.components.formatCount
import com.pulse.app.ui.components.shareText
import com.pulse.app.ui.theme.PulseColors
import com.pulse.app.util.TimeFormat

private data class CommentRowItem(
    val comment: Comment,
    val isReply: Boolean,
)

@Composable
fun PostDetailScreen(
    post: Post,
    author: User,
    users: Map<String, User>,
    comments: List<Comment>?,
    commentsLoading: Boolean,
    commentsError: String?,
    currentUserId: String,
    onBack: () -> Unit,
    onLike: () -> Unit,
    onSave: () -> Unit,
    onAddComment: (String, String?) -> Unit,
    onDeleteComment: (String) -> Unit,
    onEditCaption: (String) -> Unit,
    onDeletePost: () -> Unit,
    onLoadComments: () -> Unit,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isOwnPost = post.authorId == currentUserId
    var draft by rememberSaveable(post.id) { mutableStateOf("") }
    var replyToId by rememberSaveable(post.id) { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var editOpen by rememberSaveable { mutableStateOf(false) }
    var editDraft by rememberSaveable { mutableStateOf(post.caption) }
    var deleteOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(post.id) { onLoadComments() }

    val orderedComments = remember(comments) {
        val all = comments.orEmpty()
        val topLevel = all.filter { it.parentId == null }.sortedBy { it.createdAt }
        val repliesByParent = all.filter { it.parentId != null }.groupBy { it.parentId }
        topLevel.flatMap { parent ->
            listOf(CommentRowItem(parent, isReply = false)) +
                repliesByParent[parent.id].orEmpty()
                    .sortedBy { it.createdAt }
                    .map { CommentRowItem(it, isReply = true) }
        }
    }
    val replyTarget = replyToId?.let { id -> comments?.firstOrNull { it.id == id } }
    val replyAuthor = replyTarget?.let { users[it.authorId] }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        PulseTopBar(
            title = "Post",
            onBack = onBack,
            actions = {
                if (isOwnPost) {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "Post options",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Edit caption") },
                                onClick = {
                                    menuOpen = false
                                    editDraft = post.caption
                                    editOpen = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Delete post", color = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    menuOpen = false
                                    deleteOpen = true
                                },
                            )
                        }
                    }
                }
            },
        )
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenProfile(author.id) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(user = author, size = 42.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = author.username,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            if (author.isVerified) {
                                Spacer(Modifier.width(4.dp))
                                VerifiedBadge()
                            }
                        }
                        val subtitle = post.location?.takeIf { it.isNotBlank() } ?: author.displayName
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = TimeFormat.relativeTime(post.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item(key = "media") {
                if (post.isVideo) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .background(Color.Black),
                    ) {
                        VideoPlayer(
                            url = post.mediaUrl,
                            active = true,
                            autoPlay = true,
                            showControls = true,
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    RemoteMedia(
                        model = post.mediaUrl,
                        contentDescription = "Post by ${author.username}: ${post.caption}",
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.05f),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                }
            }
            item(key = "actions") {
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
                    IconButton(
                        onClick = {
                            shareText(
                                context,
                                "Check out @${author.username} on Pulse: ${post.caption.ifBlank { "a new post" }}",
                            )
                        },
                    ) {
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
            }
            item(key = "caption") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "${formatCount(post.likeCount)} like${if (post.likeCount == 1) "" else "s"}",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (post.caption.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                    append(author.username)
                                }
                                append("  ")
                                append(post.caption)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Comments (${post.commentCount})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            when {
                comments == null && commentsLoading -> item(key = "comments-loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }

                comments == null && commentsError != null -> item(key = "comments-error") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = commentsError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = onLoadComments) { Text("Try again") }
                    }
                }

                orderedComments.isEmpty() -> item(key = "empty-comments") {
                    Text(
                        text = if (comments == null) "Loading comments…" else "No comments yet. Start the conversation below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }

                else -> items(orderedComments, key = { it.comment.id }) { row ->
                    CommentListItem(
                        row = row,
                        users = users,
                        canDelete = row.comment.authorId == currentUserId || isOwnPost,
                        onReply = { replyToId = row.comment.parentId ?: row.comment.id },
                        onDelete = { onDeleteComment(row.comment.id) },
                        onOpenProfile = onOpenProfile,
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            if (replyToId != null) {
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
                    TextButton(onClick = { replyToId = null }) { Text("Cancel") }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 1000) draft = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(if (replyToId == null) "Add a comment…" else "Write a reply…") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onAddComment(draft.trim(), replyToId)
                            draft = ""
                            replyToId = null
                        }
                    },
                    enabled = draft.isNotBlank(),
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

    if (editOpen) {
        AlertDialog(
            onDismissRequest = { editOpen = false },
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
                        onEditCaption(editDraft)
                        editOpen = false
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editOpen = false }) { Text("Cancel") }
            },
        )
    }

    if (deleteOpen) {
        AlertDialog(
            onDismissRequest = { deleteOpen = false },
            title = { Text("Delete post?") },
            text = { Text("This permanently removes the post, its media, and its comments.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteOpen = false
                        onDeletePost()
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteOpen = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun CommentListItem(
    row: CommentRowItem,
    users: Map<String, User>,
    canDelete: Boolean,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    val comment = row.comment
    val author = users[comment.authorId] ?: return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (row.isReply) 46.dp else 16.dp,
                end = 12.dp,
                top = 6.dp,
                bottom = 6.dp,
            ),
        verticalAlignment = Alignment.Top,
    ) {
        Avatar(
            user = author,
            size = if (row.isReply) 28.dp else 36.dp,
            modifier = Modifier.clickable { onOpenProfile(author.id) },
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = author.username,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1,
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
            Text(
                text = comment.text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 2.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onReply,
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp),
                ) {
                    Text("Reply", style = MaterialTheme.typography.labelMedium)
                }
                if (canDelete) {
                    Spacer(Modifier.width(12.dp))
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete comment",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
