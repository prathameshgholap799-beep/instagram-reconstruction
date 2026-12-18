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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pulse.app.model.MediaType
import com.pulse.app.model.UploadStatus
import com.pulse.app.model.User
import com.pulse.app.ui.components.Avatar
import com.pulse.app.ui.components.PulseTopBar
import com.pulse.app.ui.components.RemoteMedia
import com.pulse.app.ui.components.UploadProgressRow
import com.pulse.app.ui.components.VerifiedBadge
import kotlinx.coroutines.launch

@Composable
fun CreateScreen(
    currentUser: User,
    uploading: UploadStatus?,
    uploadError: String?,
    onPublish: suspend (Uri, MediaType, String, String) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickedUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var mediaType by rememberSaveable { mutableStateOf(MediaType.IMAGE) }
    var caption by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var publishing by rememberSaveable { mutableStateOf(false) }

    val busy = publishing || uploading != null

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            val mime = context.contentResolver.getType(uri).orEmpty()
            mediaType = if (mime.startsWith("video/")) MediaType.VIDEO else MediaType.IMAGE
        }
    }

    val launchPicker = {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }

    Column(modifier = modifier.fillMaxSize()) {
        PulseTopBar(title = "Create")
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "New post",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (pickedUri != null || caption.isNotBlank() || location.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            pickedUri = null
                            caption = ""
                            location = ""
                            mediaType = MediaType.IMAGE
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                        Text("Reset")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(user = currentUser, size = 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = currentUser.username,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            if (currentUser.isVerified) {
                                Spacer(Modifier.width(4.dp))
                                VerifiedBadge()
                            }
                        }
                    }

                    val uri = pickedUri
                    if (uri == null) {
                        Surface(
                            onClick = launchPicker,
                            enabled = !busy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.05f)
                                .padding(horizontal = 12.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(42.dp),
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "Choose a photo or video",
                                    style = MaterialTheme.typography.titleMedium,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Pick media from your device to upload to your Pulse profile and feed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.05f)
                                .padding(horizontal = 12.dp),
                        ) {
                            RemoteMedia(
                                model = uri,
                                contentDescription = if (mediaType == MediaType.VIDEO) "Selected video preview" else "Selected photo preview",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(18.dp)),
                                isVideo = mediaType == MediaType.VIDEO,
                                showPlayBadge = mediaType == MediaType.VIDEO,
                                contentScale = ContentScale.Crop,
                            )
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50)),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (mediaType == MediaType.VIDEO) Icons.Outlined.Videocam else Icons.Outlined.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier
                                        .padding(start = 8.dp)
                                        .size(14.dp),
                                )
                                Text(
                                    text = if (mediaType == MediaType.VIDEO) "Video" else "Photo",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                                if (!busy) {
                                    IconButton(
                                        onClick = { pickedUri = null },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Remove selected media",
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = launchPicker,
                                enabled = !busy,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(if (mediaType == MediaType.VIDEO) "Replace video" else "Replace photo", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { pickedUri = null },
                                enabled = !busy,
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Remove")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = caption,
                onValueChange = { if (it.length <= 2200) caption = it },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
                label = { Text("Caption") },
                placeholder = { Text("Write something about this moment…") },
                leadingIcon = { Icon(Icons.Outlined.Notes, contentDescription = null) },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(18.dp),
                supportingText = {
                    Text(
                        text = "${caption.length} / 2200",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.End,
                    )
                },
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = location,
                onValueChange = { if (it.length <= 80) location = it },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
                label = { Text("Location (optional)") },
                placeholder = { Text("Add a place") },
                leadingIcon = { Icon(Icons.Outlined.LocationOn, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
            )

            if (uploading != null) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    UploadProgressRow(
                        label = "${uploading.label} ${uploading.progress?.let { "${(it * 100).toInt()}%" } ?: ""}".trim(),
                        progress = uploading.progress,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            if (uploadError != null) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = uploadError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    val uri = pickedUri ?: return@Button
                    if (busy) return@Button
                    scope.launch {
                        publishing = true
                        val ok = onPublish(uri, mediaType, caption, location)
                        publishing = false
                        if (ok) {
                            pickedUri = null
                            caption = ""
                            location = ""
                            mediaType = MediaType.IMAGE
                        }
                    }
                },
                enabled = pickedUri != null && !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(horizontal = 24.dp),
            ) {
                Text(
                    text = if (busy) "Sharing…" else "Share post",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Your media uploads to Firebase Storage and the post is saved to Cloud Firestore.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(26.dp))
        }
    }
}
