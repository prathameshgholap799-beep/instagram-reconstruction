package com.pulse.app.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulse.app.data.ConnectionKind
import com.pulse.app.data.StateKeys
import com.pulse.app.model.Post
import com.pulse.app.model.SocialState
import com.pulse.app.model.User
import com.pulse.app.ui.components.Avatar
import com.pulse.app.ui.components.EmptyState
import com.pulse.app.ui.components.FollowButton
import com.pulse.app.ui.components.MediaThumb
import com.pulse.app.ui.components.PulseTopBar
import com.pulse.app.ui.components.SectionError
import com.pulse.app.ui.components.SectionLoading
import com.pulse.app.ui.components.TopBarIcon
import com.pulse.app.ui.components.VerifiedBadge
import com.pulse.app.ui.components.formatCount

private enum class ProfileTab(val label: String, val icon: ImageVector) {
    Posts("Posts", Icons.Outlined.GridView),
    Reels("Reels", Icons.Outlined.VideoLibrary),
    Saved("Saved", Icons.Outlined.BookmarkBorder),
}

@Composable
fun ProfileScreen(
    state: SocialState,
    userId: String,
    isRoot: Boolean,
    onBack: (() -> Unit)?,
    onLoad: () -> Unit,
    onLoadSaved: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEditProfile: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenDirect: () -> Unit,
    onMessageUser: (String) -> Unit,
    onToggleFollow: (String) -> Unit,
    onOpenConnections: (String, ConnectionKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(userId) { onLoad() }

    val user = state.users[userId]
    val profileKey = StateKeys.profile(userId)
    val profileLoading = profileKey in state.loading
    val profileError = state.errors[profileKey]

    if (user == null) {
        Column(modifier = modifier.fillMaxSize()) {
            PulseTopBar(title = "Profile", onBack = onBack)
            when {
                profileError != null -> SectionError(
                    message = profileError,
                    onRetry = onLoad,
                    modifier = Modifier.fillMaxSize(),
                )

                !profileLoading -> {
                    LaunchedEffect(profileError, profileLoading, user) {
                        if (profileError == null && !profileLoading) onLoad()
                    }
                    SectionLoading(Modifier.fillMaxSize())
                }

                else -> SectionLoading(Modifier.fillMaxSize())
            }
        }
        return
    }

    val isSelf = user.id == state.currentUserId
    val postsLoaded = state.profilePosts[user.id]
    val allPosts = postsLoaded.orEmpty()
    val reels = allPosts.filter { it.isVideo }
    val savedPosts = state.savedPosts
    val savedLoading = StateKeys.SAVED in state.loading
    val savedError = state.errors[StateKeys.SAVED]

    val tabs = if (isSelf) ProfileTab.entries.toList() else listOf(ProfileTab.Posts, ProfileTab.Reels)
    var selectedTabIndex by rememberSaveable(userId) { mutableIntStateOf(0) }
    val selectedTab = tabs[selectedTabIndex.coerceIn(0, tabs.lastIndex)]

    LaunchedEffect(selectedTab, isSelf) {
        if (isSelf && selectedTab == ProfileTab.Saved) onLoadSaved()
    }

    Column(modifier = modifier.fillMaxSize()) {
        PulseTopBar(
            title = if (isRoot) "Profile" else "@${user.username}",
            onBack = onBack,
            actions = {
                TopBarIcon(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = "Refresh profile",
                    onClick = onLoad,
                )
                if (isSelf) {
                    TopBarIcon(
                        icon = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        onClick = onOpenSettings,
                    )
                }
            },
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxSize()
                .then(if (isRoot) Modifier else Modifier.navigationBarsPadding()),
            contentPadding = PaddingValues(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(user = user, size = 82.dp, ring = true)
                            Spacer(Modifier.width(12.dp))
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ProfileStat(
                                    value = postsLoaded?.size?.toString() ?: "—",
                                    label = "Posts",
                                    onClick = {
                                        val idx = tabs.indexOf(ProfileTab.Posts)
                                        if (idx >= 0) selectedTabIndex = idx
                                    },
                                )
                                ProfileStat(
                                    value = user.followers?.let { formatCount(it) } ?: "—",
                                    label = "Followers",
                                    onClick = { onOpenConnections(user.id, ConnectionKind.FOLLOWERS) },
                                )
                                ProfileStat(
                                    value = user.following?.let { formatCount(it) } ?: "—",
                                    label = "Following",
                                    onClick = { onOpenConnections(user.id, ConnectionKind.FOLLOWING) },
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = user.displayName,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (user.isVerified) {
                                Spacer(Modifier.width(5.dp))
                                VerifiedBadge()
                            }
                        }
                        Text(
                            text = "@${user.username}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (user.bio.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = user.bio,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (user.privateAccount) {
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (isSelf) "Private account" else "Private account · Approved followers only",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (isSelf) {
                                Button(
                                    onClick = onOpenEditProfile,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                ) {
                                    Text("Edit profile", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onOpenDirect,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                ) {
                                    Text("Messages", maxLines = 1)
                                }
                            } else {
                                FollowButton(
                                    user = user,
                                    onToggleFollow = { onToggleFollow(user.id) },
                                    modifier = Modifier.weight(1f),
                                    height = 42,
                                )
                                OutlinedButton(
                                    onClick = { onMessageUser(user.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                ) {
                                    Text("Message", maxLines = 1)
                                }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        tabs.forEachIndexed { index, tab ->
                            val selected = selectedTabIndex == index
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedTabIndex = index },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.dp)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        ),
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
            }

            when {
                profileLoading && postsLoaded == null -> item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                    ) {
                        SectionLoading(Modifier.fillMaxSize())
                    }
                }

                profileError != null && postsLoaded == null -> item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                    ) {
                        SectionError(
                            message = profileError,
                            onRetry = onLoad,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                !isSelf && user.privateAccount && !user.isFollowing -> item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        icon = Icons.Outlined.Lock,
                        title = "This account is private",
                        message = if (user.followStatus == com.pulse.app.model.FollowStatus.PENDING) {
                            "Your follow request is pending. Once @${user.username} accepts, you can see their posts and reels."
                        } else {
                            "Follow @${user.username} to see their photos and videos."
                        },
                    )
                }

                selectedTab == ProfileTab.Posts -> {
                    if (allPosts.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyState(
                                icon = Icons.Outlined.GridView,
                                title = "No posts yet",
                                message = if (isSelf) {
                                    "Share your first post from the Create tab."
                                } else {
                                    "@${user.username} hasn't shared any posts yet."
                                },
                            )
                        }
                    } else {
                        items(allPosts, key = { it.id }) { post ->
                            ProfilePostTile(post = post, onClick = { onOpenPost(post.id) })
                        }
                    }
                }

                selectedTab == ProfileTab.Reels -> {
                    if (reels.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyState(
                                icon = Icons.Outlined.VideoLibrary,
                                title = "No reels yet",
                                message = if (isSelf) {
                                    "Share a video from the Create tab to add a reel."
                                } else {
                                    "@${user.username} hasn't shared any reels yet."
                                },
                            )
                        }
                    } else {
                        items(reels, key = { it.id }) { post ->
                            ProfileReelTile(post = post, onClick = { onOpenPost(post.id) })
                        }
                    }
                }

                selectedTab == ProfileTab.Saved -> {
                    when {
                        savedError != null && savedPosts.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(280.dp),
                            ) {
                                SectionError(
                                    message = savedError,
                                    onRetry = onLoadSaved,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        savedLoading && savedPosts.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp),
                            ) {
                                SectionLoading(Modifier.fillMaxSize())
                            }
                        }

                        savedPosts.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyState(
                                icon = Icons.Outlined.BookmarkBorder,
                                title = "Nothing saved yet",
                                message = "Tap the bookmark icon on a post to keep it here.",
                            )
                        }

                        else -> items(savedPosts, key = { it.id }) { post ->
                            ProfilePostTile(post = post, onClick = { onOpenPost(post.id) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileStat(
    value: String,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProfilePostTile(
    post: Post,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
    ) {
        MediaThumb(
            post = post,
            modifier = Modifier.fillMaxSize(),
            contentDescription = post.caption.ifBlank { "Post thumbnail" },
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.40f)),
                    ),
                ),
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = formatCount(post.likeCount),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun ProfileReelTile(
    post: Post,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
    ) {
        MediaThumb(
            post = post,
            modifier = Modifier.fillMaxSize(),
            contentDescription = post.caption.ifBlank { "Reel thumbnail" },
            showPlayBadge = false,
        )
        Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = "Open reel",
            tint = Color.White,
            modifier = Modifier
                .align(Alignment.Center)
                .size(38.dp),
        )
        Text(
            text = formatCount(post.likeCount),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
        )
    }
}
