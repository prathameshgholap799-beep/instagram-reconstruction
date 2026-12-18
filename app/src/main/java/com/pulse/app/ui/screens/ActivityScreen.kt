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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.pulse.app.model.ActivityNotification
import com.pulse.app.model.NotificationKind
import com.pulse.app.model.User
import com.pulse.app.ui.components.Avatar
import com.pulse.app.ui.components.EmptyState
import com.pulse.app.ui.components.PulseTopBar
import com.pulse.app.ui.components.SectionError
import com.pulse.app.ui.components.SectionLoading
import com.pulse.app.ui.components.TopBarIcon
import com.pulse.app.ui.theme.PulseColors
import com.pulse.app.util.TimeFormat

@Composable
fun ActivityScreen(
    activity: List<ActivityNotification>,
    users: Map<String, User>,
    loading: Boolean,
    error: String?,
    onBack: () -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenItem: (ActivityNotification) -> Unit,
    onRespondFollowRequest: (ActivityNotification, Boolean) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unreadCount = activity.count { !it.read }

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding(),
    ) {
        PulseTopBar(
            title = "Activity",
            onBack = onBack,
            actions = {
                if (unreadCount > 0) {
                    TextButton(onClick = onMarkAllRead) {
                        Text("Mark all read")
                    }
                }
                TopBarIcon(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = "Refresh activity",
                    onClick = onRefresh,
                )
            },
        )
        when {
            activity.isEmpty() && loading -> SectionLoading(Modifier.fillMaxSize())

            activity.isEmpty() && error != null -> SectionError(
                message = error,
                onRetry = onRefresh,
                modifier = Modifier.fillMaxSize(),
            )

            activity.isEmpty() -> EmptyState(
                icon = Icons.Outlined.NotificationsNone,
                title = "No activity yet",
                message = "Likes, comments, follow requests, and new followers will show up here.",
                modifier = Modifier.fillMaxSize(),
            )

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "summary") {
                    Text(
                        text = if (unreadCount > 0) {
                            "$unreadCount new update${if (unreadCount == 1) "" else "s"}"
                        } else {
                            "You're all caught up"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
                items(activity, key = { it.id }) { item ->
                    val actor = users[item.actorId] ?: return@items
                    ActivityRow(
                        item = item,
                        actor = actor,
                        onClick = { onOpenItem(item) },
                        onAccept = { onRespondFollowRequest(item, true) },
                        onDecline = { onRespondFollowRequest(item, false) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityRow(
    item: ActivityNotification,
    actor: User,
    onClick: () -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val background = if (item.read) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    }
    val pendingRequest = item.kind == NotificationKind.FOLLOW_REQUEST && !item.handled
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = background),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    Avatar(user = actor, size = 46.dp)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(22.dp)
                            .background(MaterialTheme.colorScheme.surface, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = item.kind.icon(),
                            contentDescription = item.kind.label(),
                            tint = item.kind.tint(),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                append(actor.username)
                            }
                            append(" ")
                            append(item.text)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = TimeFormat.relativeTime(item.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
                if (!item.read) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(PulseColors.Coral, CircleShape),
                    )
                }
            }
            if (pendingRequest) {
                Spacer(Modifier.width(58.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 58.dp, top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onAccept,
                        modifier = Modifier
                            .weight(1f)
                            .padding(0.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        Text("Accept", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onDecline,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Text("Decline", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

private fun NotificationKind.icon(): ImageVector = when (this) {
    NotificationKind.LIKE -> Icons.Filled.Favorite
    NotificationKind.COMMENT -> Icons.Outlined.ChatBubbleOutline
    NotificationKind.FOLLOW -> Icons.Outlined.Person
    NotificationKind.FOLLOW_REQUEST -> Icons.Outlined.PersonAdd
    NotificationKind.MENTION -> Icons.Outlined.AlternateEmail
}

private fun NotificationKind.label(): String = when (this) {
    NotificationKind.LIKE -> "Like"
    NotificationKind.COMMENT -> "Comment"
    NotificationKind.FOLLOW -> "Follow"
    NotificationKind.FOLLOW_REQUEST -> "Follow request"
    NotificationKind.MENTION -> "Mention"
}

@Composable
private fun NotificationKind.tint(): Color = when (this) {
    NotificationKind.LIKE -> PulseColors.Coral
    NotificationKind.COMMENT -> MaterialTheme.colorScheme.primary
    NotificationKind.FOLLOW -> Color(0xFF0F8A72)
    NotificationKind.FOLLOW_REQUEST -> Color(0xFF7A4DFF)
    NotificationKind.MENTION -> Color(0xFFE38B1A)
}
