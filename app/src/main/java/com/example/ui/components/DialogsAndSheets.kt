package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GrantedFolderUi
import com.example.ui.util.FormatUtils
import com.example.ui.viewmodel.ConfirmationRequest
import com.example.ui.viewmodel.RestorePermissionPrompt

@Composable
fun ExplicitConfirmationDialog(
    request: ConfirmationRequest,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    when (request) {
        is ConfirmationRequest.MoveToTrash -> {
            val sizeText = FormatUtils.formatSize(context, request.totalBytes)
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = {
                    Text(text = stringResource(R.string.dialog_confirm_move_title))
                },
                text = {
                    Text(
                        text = stringResource(
                            R.string.dialog_confirm_move_body,
                            request.files.size,
                            sizeText
                        )
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier.testTag("confirm_move_to_trash_button")
                    ) {
                        Text(text = stringResource(R.string.dialog_confirm_move_action))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("cancel_confirmation_button")
                    ) {
                        Text(text = stringResource(R.string.cancel))
                    }
                }
            )
        }

        is ConfirmationRequest.PermanentDelete -> {
            val sizeText = FormatUtils.formatSize(context, request.totalBytes)
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.DeleteForever,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = {
                    Text(text = stringResource(R.string.dialog_confirm_perm_delete_title))
                },
                text = {
                    Text(
                        text = stringResource(
                            R.string.dialog_confirm_perm_delete_body,
                            request.items.size,
                            sizeText
                        )
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.testTag("confirm_permanent_delete_button")
                    ) {
                        Text(text = stringResource(R.string.dialog_confirm_perm_delete_action))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("cancel_confirmation_button")
                    ) {
                        Text(text = stringResource(R.string.cancel))
                    }
                }
            )
        }
    }
}

@Composable
fun RestorePermissionDialog(
    prompt: RestorePermissionPrompt,
    onGrantFolderAccess: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary
            )
        },
        title = {
            Text(text = stringResource(R.string.dialog_restore_permission_title))
        },
        text = {
            Text(
                text = stringResource(
                    R.string.dialog_restore_permission_body,
                    prompt.missingFolderName,
                    prompt.pendingItems.size
                )
            )
        },
        confirmButton = {
            Button(
                onClick = onGrantFolderAccess,
                modifier = Modifier.testTag("regrant_restore_permission_button")
            ) {
                Text(text = stringResource(R.string.dialog_restore_permission_action))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_restore_permission_button")
            ) {
                Text(text = stringResource(R.string.cancel))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderManagerBottomSheet(
    folders: List<GrantedFolderUi>,
    onAddFolder: () -> Unit,
    onRegrantFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.manage_folders_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Button(
                    onClick = onAddFolder,
                    modifier = Modifier.testTag("sheet_add_folder_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.add_folder))
                }
            }

            Text(
                text = stringResource(R.string.manage_folders_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.saf_folder_tip),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }

            HorizontalDivider()

            if (folders.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.onboarding_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(folders, key = { it.treeUri }) { folder ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (folder.hasWritePermission) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (folder.hasWritePermission) {
                                        Icons.Rounded.Folder
                                    } else {
                                        Icons.Rounded.FolderOff
                                    },
                                    contentDescription = null,
                                    tint = if (folder.hasWritePermission) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                )

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (!folder.hasWritePermission) {
                                            stringResource(R.string.folder_permission_missing)
                                        } else if (folder.lastScannedAtMillis != null) {
                                            stringResource(
                                                R.string.folder_file_stats,
                                                folder.lastFileCount,
                                                FormatUtils.formatSize(context, folder.lastTotalBytes)
                                            )
                                        } else {
                                            stringResource(R.string.folder_not_scanned_yet)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (folder.hasWritePermission) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        }
                                    )
                                }

                                if (!folder.hasWritePermission) {
                                    OutlinedButton(onClick = onRegrantFolder) {
                                        Text(text = stringResource(R.string.regrant_permission))
                                    }
                                }

                                IconButton(
                                    onClick = { onRemoveFolder(folder.treeUri) },
                                    modifier = Modifier.testTag("remove_folder_${folder.displayName}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.remove_folder),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
