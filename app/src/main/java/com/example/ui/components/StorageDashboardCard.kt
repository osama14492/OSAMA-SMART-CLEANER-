package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.StorageOverview
import com.example.ui.theme.StorageReclaimColor
import com.example.ui.theme.StorageTrashColor
import com.example.ui.util.FormatUtils

@Composable
fun StorageDashboardCard(
    overview: StorageOverview,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val total = overview.totalDeviceBytes.coerceAtLeast(1L).toFloat()

    val usedFractionRaw = (overview.usedDeviceBytes / total).coerceIn(0f, 1f)
    val reclaimFractionRaw = (overview.selectedReclaimableBytes / total).coerceIn(0f, usedFractionRaw)
    val trashFractionRaw = (overview.trashBytes / total).coerceIn(0f, (usedFractionRaw - reclaimFractionRaw).coerceAtLeast(0f))

    val usedFraction by animateFloatAsState(
        targetValue = usedFractionRaw,
        animationSpec = tween(450),
        label = "usedFraction"
    )
    val reclaimFraction by animateFloatAsState(
        targetValue = reclaimFractionRaw,
        animationSpec = tween(450),
        label = "reclaimFraction"
    )
    val trashFraction by animateFloatAsState(
        targetValue = trashFractionRaw,
        animationSpec = tween(450),
        label = "trashFraction"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("storage_dashboard_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.storage_overview_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (overview.scannedFileCount > 0) {
                            Text(
                                text = stringResource(
                                    R.string.storage_scanned_summary,
                                    overview.scannedFileCount,
                                    FormatUtils.formatSize(context, overview.scannedTotalBytes)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = FormatUtils.formatSize(context, overview.freeDeviceBytes),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.storage_free_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Segmented Storage Progress Bar
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
            ) {
                drawRoundRect(
                    color = trackColor,
                    size = size,
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )

                val steadyUsedWidth = ((usedFraction - reclaimFraction - trashFraction).coerceAtLeast(0f)) * size.width
                val reclaimWidth = reclaimFraction * size.width
                val trashWidth = trashFraction * size.width

                if (steadyUsedWidth > 0f) {
                    drawRect(
                        color = primaryColor,
                        topLeft = Offset.Zero,
                        size = Size(steadyUsedWidth, size.height)
                    )
                }
                if (reclaimWidth > 0f) {
                    drawRect(
                        color = StorageReclaimColor,
                        topLeft = Offset(steadyUsedWidth, 0f),
                        size = Size(reclaimWidth, size.height)
                    )
                }
                if (trashWidth > 0f) {
                    drawRect(
                        color = StorageTrashColor,
                        topLeft = Offset(steadyUsedWidth + reclaimWidth, 0f),
                        size = Size(trashWidth, size.height)
                    )
                }
            }

            // Metric breakdown row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StorageStatPill(
                    label = stringResource(R.string.storage_used_label),
                    value = FormatUtils.formatSize(context, overview.usedDeviceBytes),
                    dotColor = primaryColor,
                    modifier = Modifier.weight(1f)
                )
                StorageStatPill(
                    label = stringResource(R.string.storage_reclaimable_label),
                    value = FormatUtils.formatSize(context, overview.selectedReclaimableBytes),
                    dotColor = StorageReclaimColor,
                    icon = Icons.Rounded.AutoAwesome,
                    modifier = Modifier.weight(1f)
                )
                StorageStatPill(
                    label = stringResource(R.string.storage_trash_held_label),
                    value = FormatUtils.formatSize(context, overview.trashBytes),
                    dotColor = StorageTrashColor,
                    icon = Icons.Rounded.DeleteOutline,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StorageStatPill(
    label: String,
    value: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
