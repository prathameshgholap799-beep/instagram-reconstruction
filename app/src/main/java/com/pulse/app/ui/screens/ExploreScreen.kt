package com.pulse.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.pulse.app.ui.components.UserListRow
import com.pulse.app.ui.components.VerifiedBadge
import com.pulse.app.ui.components.formatCount
import kotlinx.coroutines.delay

private enum class ExploreFilter(val label: String) {
    All("For you"),
    People("People"),
    Posts("Posts"),
}

@Composable
fun ExploreScreen(
    state: SocialState,
    onSearch: (String) -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onToggleFollow: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(ExploreFilter.All) }
    val cleaned = query.trim()

    LaunchedEffect(cleaned) {
        if (cleaned.isNotEmpty()) delay(280)
        onSearch(cleaned)
    }

    val exploreLoading = StateKeys.EXPLORE in state.loading
    val exploreError = state.errors[StateKeys.EXPLORE]
    val searchError = state.errors[StateKeys.SEARCH]

    val suggestedCreators = state.explorePosts
        .map { it.authorId }
        .distinct()
        .filter { it != state.currentUserId }
        .mapNotNull { state.users[it] }
        .take(8)

    val matchingPosts = if (cleaned.isBlank()) {
        state.explorePosts
    } else {
        state.explorePosts.filter { post ->
            post.caption.contains(cleaned, ignoreCase = true) ||
                post.location?.contains(cleaned, ignoreCase = true) == true ||
                state.users[post.authorId]?.username?.contains(cleaned, ignoreCase = true) == true ||
                state.users[post.authorId]?.displayName?.contains(cleaned, ignoreCase = true) == true
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        PulseTopBar(
            title = "Search",
            actions = {
                TopBarIcon(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = "Refresh discover",
                    onClick = onRefresh,
                )
            },
        )
        OutlinedTextField(
            value = query,
            onValueChange = { if (it.length <= 80) query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            placeholder = { Text("Search people") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExploreFilter.entries.forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = { filter = option },
                    label = { Text(option.label) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = filter == option,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        selectedBorderColor = MaterialTheme.colorScheme.primary,
                    ),
                )
            }
        }

        when {
            cleaned.isEmpty() && filter != ExploreFilter.People && exploreLoading && state.explorePosts.isEmpty() -> {
                SectionLoading(Modifier.fillMaxSize())
            }

            cleaned.isEmpty() && filter != ExploreFilter.People && exploreError != null && state.explorePosts.isEmpty() -> {
                SectionError(
                    message = exploreError,
                    onRetry = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            filter == ExploreFilter.People -> PeopleResults(
                query = cleaned,
                users = if (cleaned.isEmpty()) suggestedCreators else state.searchResults,
                loading = cleaned.isNotEmpty() && state.searchLoading,
                error = if (cleaned.isNotEmpty()) searchError else null,
                currentUserId = state.currentUserId,
                onOpenProfile = onOpenProfile,
                onToggleFollow = onToggleFollow,
                onRetry = { onSearch(cleaned) },
                modifier = Modifier.fillMaxSize(),
            )

            else -> DiscoveryGrid(
                state = state,
                query = cleaned,
                posts = matchingPosts,
                people = if (cleaned.isEmpty()) suggestedCreators else state.searchResults,
                showPeople = when (filter) {
                    ExploreFilter.All -> if (cleaned.isEmpty()) suggestedCreators.isNotEmpty() else state.searchResults.isNotEmpty() || state.searchLoading
                    else -> false
                },
                showSuggestedRow = filter == ExploreFilter.All && cleaned.isEmpty(),
                showPostsHeading = cleaned.isNotEmpty() || filter == ExploreFilter.Posts,
                searchLoading = cleaned.isNotEmpty() && state.searchLoading,
                searchError = if (cleaned.isNotEmpty()) searchError else null,
                onRetry = {
                    if (cleaned.isEmpty()) onRefresh() else onSearch(cleaned)
                },
                onOpenPost = onOpenPost,
                onOpenProfile = onOpenProfile,
                onToggleFollow = onToggleFollow,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun PeopleResults(
    query: String,
    users: List<User>,
    loading: Boolean,
    error: String?,
    currentUserId: String,
    onOpenProfile: (String) -> Unit,
    onToggleFollow: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        loading && users.isEmpty() -> SectionLoading(modifier)
        error != null && users.isEmpty() -> SectionError(message = error, onRetry = onRetry, modifier = modifier)
        users.isEmpty() -> EmptyState(
            icon = Icons.Outlined.Person,
            title = if (query.isEmpty()) "No creators to suggest yet" else "No people found",
            message = if (query.isEmpty()) {
                "Public posts from other creators will surface suggestions here."
            } else {
                "Try a different name or username."
            },
            modifier = modifier,
        )

        else -> LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listItems(users, key = { it.id }) { user ->
                UserListRow(
                    user = user,
                    onClick = { onOpenProfile(user.id) },
                    showFollow = user.id != currentUserId,
                    onToggleFollow = { onToggleFollow(user.id) },
                )
            }
        }
    }
}

@Composable
private fun DiscoveryGrid(
    state: SocialState,
    query: String,
    posts: List<Post>,
    people: List<User>,
    showPeople: Boolean,
    showSuggestedRow: Boolean,
    showPostsHeading: Boolean,
    searchLoading: Boolean,
    searchError: String?,
    onRetry: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onToggleFollow: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (showPeople && query.isNotEmpty() && searchError != null && people.isEmpty()) {
        SectionError(message = searchError, onRetry = onRetry, modifier = modifier)
        return
    }
    if (showPeople && searchLoading && people.isEmpty() && posts.isEmpty()) {
        SectionLoading(modifier)
        return
    }
    if (posts.isEmpty() && people.isEmpty() && !searchLoading) {
        EmptyState(
            icon = Icons.Outlined.Search,
            title = if (query.isEmpty()) "Nothing to explore yet" else "No matching posts or people",
            message = if (query.isEmpty()) {
                "When people share public posts, they'll show up here. Try searching for a creator by name or username."
            } else {
                "Try a different caption, place, or username."
            },
            modifier = modifier,
        )
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = modifier,
        contentPadding = PaddingValues(start = 6.dp, end = 6.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (showPeople) {
            item(key = "people-header", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = if (query.isEmpty()) "Suggested creators" else "People",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp, top = 6.dp, bottom = 8.dp),
                )
            }
            if (showSuggestedRow) {
                item(key = "people-row", span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        people.forEach { user ->
                            SuggestedCreatorCard(
                                user = user,
                                onOpenProfile = { onOpenProfile(user.id) },
                                onToggleFollow = { onToggleFollow(user.id) },
                            )
                        }
                    }
                }
            } else {
                item(key = "people-list", span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        people.forEach { user ->
                            UserListRow(
                                user = user,
                                onClick = { onOpenProfile(user.id) },
                                showFollow = user.id != state.currentUserId,
                                onToggleFollow = { onToggleFollow(user.id) },
                            )
                        }
                        if (searchLoading) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (showPostsHeading) {
            item(key = "posts-heading", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = "Posts",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 6.dp),
                )
            }
        }
        if (posts.isEmpty() && showPostsHeading && !searchLoading) {
            item(key = "no-posts", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = if (query.isNotEmpty()) "No public posts match “$query”." else "No public posts yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                )
            }
        }
        gridItems(posts, key = { it.id }) { post ->
            ExplorePostTile(post = post, onClick = { onOpenPost(post.id) })
        }
    }
}

@Composable
private fun SuggestedCreatorCard(
    user: User,
    onOpenProfile: () -> Unit,
    onToggleFollow: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.width(142.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Avatar(
                user = user,
                size = 58.dp,
                ring = true,
                modifier = Modifier.clickable(onClick = onOpenProfile),
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = user.username,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (user.isVerified) {
                    Spacer(Modifier.width(3.dp))
                    VerifiedBadge()
                }
            }
            Text(
                text = user.displayName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            FollowButton(
                user = user,
                onToggleFollow = onToggleFollow,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ExplorePostTile(
    post: Post,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        MediaThumb(
            post = post,
            modifier = Modifier.fillMaxSize(),
            contentDescription = post.caption.ifBlank { "Post by ${post.authorId}" },
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .background(Color.Black.copy(alpha = 0.42f), RoundedCornerShape(50))
                .padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (post.liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = formatCount(post.likeCount),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
