package com.pulse.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pulse.app.data.ConnectionKind
import com.pulse.app.data.StateKeys
import com.pulse.app.model.SocialState
import com.pulse.app.ui.components.EmptyState
import com.pulse.app.ui.components.PulseTopBar
import com.pulse.app.ui.components.SectionError
import com.pulse.app.ui.components.SectionLoading
import com.pulse.app.ui.components.TopBarIcon
import com.pulse.app.ui.components.UserListRow

@Composable
fun ConnectionsScreen(
    state: SocialState,
    userId: String,
    kind: ConnectionKind,
    isSelf: Boolean,
    onBack: () -> Unit,
    onLoad: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onToggleFollow: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(userId, kind) { onLoad() }

    val key = StateKeys.connections(userId, kind)
    val ids = state.connections[key]
    val loading = key in state.loading
    val error = state.errors[key]
    val username = state.users[userId]?.username ?: "user"
    val label = if (kind == ConnectionKind.FOLLOWERS) "Followers" else "Following"

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding(),
    ) {
        PulseTopBar(
            title = if (isSelf) label else "@$username · $label",
            onBack = onBack,
            actions = {
                TopBarIcon(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = "Refresh $label",
                    onClick = onLoad,
                )
            },
        )
        when {
            ids == null && error != null -> SectionError(
                message = error,
                onRetry = onLoad,
                modifier = Modifier.fillMaxSize(),
            )

            ids == null -> SectionLoading(Modifier.fillMaxSize())

            loading && ids.isEmpty() -> SectionLoading(Modifier.fillMaxSize())

            ids.isEmpty() -> EmptyState(
                icon = Icons.Outlined.Person,
                title = if (kind == ConnectionKind.FOLLOWERS) "No followers yet" else "Not following anyone yet",
                message = when {
                    kind == ConnectionKind.FOLLOWERS && isSelf ->
                        "When people follow you, they'll show up here."
                    kind == ConnectionKind.FOLLOWERS ->
                        "@$username doesn't have any followers yet."
                    isSelf ->
                        "Find people in Search and follow them to fill your feed."
                    else ->
                        "@$username isn't following anyone yet."
                },
                modifier = Modifier.fillMaxSize(),
            )

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(ids, key = { it }) { id ->
                    val user = state.users[id] ?: return@items
                    UserListRow(
                        user = user,
                        onClick = { onOpenProfile(user.id) },
                        showFollow = user.id != state.currentUserId,
                        onToggleFollow = { onToggleFollow(user.id) },
                    )
                }
            }
        }
    }
}

@Composable
@Suppress("unused")
private fun ConnectionsHint(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall)
}
