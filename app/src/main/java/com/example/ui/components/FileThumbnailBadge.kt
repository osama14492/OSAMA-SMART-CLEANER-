package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.FileCategory
import java.io.File

@Composable
fun FileThumbnailBadge(
    category: FileCategory,
    uriString: String? = null,
    localFilePath: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val (bgColor, iconTint, iconVector) = when (category) {
        FileCategory.IMAGES -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.Image
        )
        FileCategory.VIDEOS -> Triple(
            Color(0xFFE0E7FF),
            Color(0xFF3730A3),
            Icons.Rounded.VideoFile
        )
        FileCategory.AUDIO -> Triple(
            Color(0xFFFCE7F3),
            Color(0xFF9D174D),
            Icons.Rounded.AudioFile
        )
        FileCategory.DOCUMENTS -> Triple(
            Color(0xFFFEF3C7),
            Color(0xFF92400E),
            Icons.Rounded.Description
        )
        FileCategory.ARCHIVES_APK -> Triple(
            Color(0xFFEDE9FE),
            Color(0xFF5B21B6),
            Icons.Rounded.Archive
        )
        else -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Rounded.InsertDriveFile
        )
    }

    Box(
        modifier = modifier
            .size(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = iconVector,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(24.dp)
        )

        if (category == FileCategory.IMAGES) {
            val modelData: Any? = when {
                localFilePath != null -> File(localFilePath)
                uriString != null -> Uri.parse(uriString)
                else -> null
            }
            if (modelData != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(modelData)
                        .crossfade(true)
                        .size(128)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
