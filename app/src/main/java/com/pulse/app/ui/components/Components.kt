package com.pulse.app.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import com.pulse.app.model.User
import com.pulse.app.ui.theme.PulseColors
import kotlin.math.absoluteValue

data class VisualPalette(
    val colors: List<Color>,
    val label: String,
)

private val palettes: Map<String, VisualPalette> = mapOf(
    "sunset" to VisualPalette(listOf(Color(0xFFFF7E5F), Color(0xFFFEB47B), Color(0xFF8E4A9E)), "GOLDEN HOUR"),
    "forest" to VisualPalette(listOf(Color(0xFF0E4D3A), Color(0xFF2E8B68), Color(0xFFB5E8C8)), "IN THE GREEN"),
    "ocean" to VisualPalette(listOf(Color(0xFF0B4F6C), Color(0xFF1799C6), Color(0xFFB8E1FF)), "BLUE HOUR"),
    "violet" to VisualPalette(listOf(Color(0xFF3D2A84), Color(0xFF8A64E8), Color(0xFFFFB3D9)), "STUDIO LIGHT"),
    "citrus" to VisualPalette(listOf(Color(0xFFE58A0C), Color(0xFFF7D154), Color(0xFF2C9C74)), "FRESH POUR"),
    "indigo" to VisualPalette(listOf(Color(0xFF1E2270), Color(0xFF5B5BFF), Color(0xFFB9B9FF)), "AFTER HOURS"),
    "mint" to VisualPalette(listOf(Color(0xFF0E6B63), Color(0xFF3DC9A1), Color(0xFFD8F8E8)), "SLOW MORNING"),
    "coral" to VisualPalette(listOf(Color(0xFFB9384A), Color(0xFFFF6B6B), Color(0xFFFFD0B8)), "SOFT FOCUS"),
    "sand" to VisualPalette(listOf(Color(0xFF7A5233), Color(0xFFD1A373), Color(0xFFF6E3C8)), "WARM NEUTRAL"),
    "night" to VisualPalette(listOf(Color(0xFF111827), Color(0xFF3B2F8F), Color(0xFF8B5CF6)), "NIGHT WALK"),
)

val createVisualIds: List<String> = listOf(
    "indigo", "sunset", "forest", "ocean", "violet", "citrus", "mint", "coral", "night",
)

fun visualIdFor(seed: String): String =
    createVisualIds[seed.hashCode().absoluteValue % createVisualIds.size]

fun visualPalette(visualId: String): VisualPalette =
    palettes[visualId] ?: palettes.getValue("indigo")

@Composable
fun GradientArtwork(
    visualId: String,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    contentDescription: String? = null,
    label: String? = null,
    labelBackground: Color = Color.Black.copy(alpha = 0.34f),
) {
    val palette = visualPalette(visualId)
    val seed = remember(visualId) { visualId.hashCode().absoluteValue }
    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(palette.colors))
            .then(semanticsModifier),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                color = Color.White.copy(alpha = 0.15f),
                radius = h * 0.32f,
                center = Offset(w * (0.72f + (seed % 5) * 0.025f), h * 0.25f),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.10f),
                radius = h * 0.36f,
                center = Offset(w * 0.12f, h * 0.92f),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.10f),
                topLeft = Offset(w * 0.08f, h * 0.14f),
                size = Size(w * 0.27f, h * 0.40f),
                cornerRadius = CornerRadius(32f, 32f),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.28f),
                start = Offset(0f, h * 0.68f),
                end = Offset(w, h * 0.40f),
                strokeWidth = 4f,
            )
            drawCircle(
                color = palette.colors.last().copy(alpha = 0.55f),
                radius = h * 0.11f,
                center = Offset(w * (0.22f + (seed % 3) * 0.06f), h * (0.72f + (seed % 4) * 0.025f)),
            )
        }
        if (label != null) {
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
                    .background(labelBackground, RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun InitialsAvatar(
    user: User,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val initials = remember(user.displayName, user.username) {
        val source = user.displayName.ifBlank { user.username }
        source
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.take(1).uppercase() }
            .ifEmpty { "?" }
    }
    val palette = visualPalette(visualIdFor(user.id))
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(palette.colors)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.34f).sp,
            maxLines = 1,
        )
    }
}

@Composable
fun Avatar(
    user: User,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    ring: Boolean = false,
    ringBrush: Brush? = null,
) {
    val activeBrush = ringBrush ?: Brush.sweepGradient(
        listOf(PulseColors.Coral, PulseColors.Amber, PulseColors.Indigo, PulseColors.Coral),
    )
    val frameModifier = if (ring) {
        Modifier
            .border(2.dp, activeBrush, CircleShape)
            .padding(3.dp)
    } else {
        Modifier
    }
    Box(modifier = modifier.then(frameModifier)) {
        val avatarUrl = user.avatarUrl
        if (avatarUrl.isNullOrBlank()) {
            InitialsAvatar(user = user, size = size)
        } else {
            val context = LocalContext.current
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(avatarUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = "${user.username} profile photo",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape),
                loading = { InitialsAvatar(user = user, size = size) },
                error = { InitialsAvatar(user = user, size = size) },
            )
        }
    }
}

@Composable
fun VerifiedBadge(modifier: Modifier = Modifier) {
    Icon(
        imageVector = Icons.Filled.Verified,
        contentDescription = "Verified account",
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier.size(16.dp),
    )
}

@Composable
fun PulseTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    background: Color = MaterialTheme.colorScheme.surface,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(background)
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@Composable
fun TopBarIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    badgeCount: Int = 0,
) {
    Box {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 5.dp)
                    .size(17.dp)
                    .background(PulseColors.Coral, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

fun formatCount(count: Int): String = when {
    count >= 1_000_000 -> String.format("%.1fm", count / 1_000_000f).replace(".0m", "m")
    count >= 10_000 -> "${count / 1_000}k"
    count >= 1_000 -> String.format("%.1fk", count / 1_000f).replace(".0k", "k")
    else -> count.toString()
}

fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share with"))
}

fun mutedRingBrush(): Brush = SolidColor(Color(0xFFBFC2D0))
