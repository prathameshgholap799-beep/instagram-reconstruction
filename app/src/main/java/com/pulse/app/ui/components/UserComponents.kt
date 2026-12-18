package com.pulse.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulse.app.model.FollowStatus
import com.pulse.app.model.User

@Composable
fun FollowButton(
    user: User,
    onToggleFollow: () -> Unit,
    modifier: Modifier = Modifier,
    height: Int = 36,
) {
    val shape = RoundedCornerShape(12.dp)
    val padding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
    when (user.followStatus) {
        FollowStatus.FOLLOWING -> OutlinedButton(
            onClick = onToggleFollow,
            modifier = modifier.height(height.dp),
            shape = shape,
            contentPadding = padding,
        ) {
            Text("Following", style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }

        FollowStatus.PENDING -> OutlinedButton(
            onClick = onToggleFollow,
            modifier = modifier.height(height.dp),
            shape = shape,
            contentPadding = padding,
        ) {
            Text("Requested", style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }

        FollowStatus.NONE -> Button(
            onClick = onToggleFollow,
            modifier = modifier.height(height.dp),
            shape = shape,
            contentPadding = padding,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        ) {
            Text("Follow", style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
fun UserListRow(
    user: User,
    onClick: () -> Unit,
    showFollow: Boolean,
    onToggleFollow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(user = user, size = 46.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = user.username,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (user.isVerified) {
                        Spacer(Modifier.width(4.dp))
                        VerifiedBadge()
                    }
                }
                Text(
                    text = user.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (user.bio.isNotBlank()) {
                    Text(
                        text = user.bio,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (showFollow) {
                Spacer(Modifier.width(8.dp))
                FollowButton(user = user, onToggleFollow = onToggleFollow)
            }
        }
    }
}

@Composable
fun UploadProgressRow(
    label: String,
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(5.dp))
        if (progress != null) {
            androidx.compose.material3.LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}
