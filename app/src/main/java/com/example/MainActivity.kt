package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.ExplicitConfirmationDialog
import com.example.ui.components.FolderManagerBottomSheet
import com.example.ui.components.RestorePermissionDialog
import com.example.ui.screens.CleanerScreen
import com.example.ui.screens.TrashScreen
import com.example.ui.theme.SmartCleanerTheme
import com.example.ui.util.FormatUtils
import com.example.ui.viewmodel.CleanerTab
import com.example.ui.viewmodel.SmartCleanerViewModel
import com.example.ui.viewmodel.UiFeedbackEvent
import java.util.Locale

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SmartCleanerTheme {
                SmartCleanerApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartCleanerApp(
    viewModel: SmartCleanerViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onFolderAuthorized(uri)
        }
    }

    val restorePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onRestoreFolderRegranted(uri)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.onDocumentsPicked(uris)
        }
    }

    val allFilesAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshAllFilesPermissionAndScan()
    }

    val launchAllFilesSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            runCatching {
                allFilesAccessLauncher.launch(appIntent)
            }.onFailure {
                runCatching {
                    allFilesAccessLauncher.launch(
                        Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    )
                }
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshAllFilesPermissionAndScan()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            val message = when (event) {
                is UiFeedbackEvent.MovedToTrash -> {
                    val base = context.getString(
                        R.string.msg_moved_to_trash,
                        event.count,
                        FormatUtils.formatSize(context, event.bytes)
                    )
                    if (event.failedCount > 0) {
                        "$base • ${context.getString(R.string.msg_partial_failure, event.failedCount)}"
                    } else {
                        base
                    }
                }

                is UiFeedbackEvent.Restored -> {
                    val base = context.getString(R.string.msg_restored_success, event.count)
                    if (event.failedCount > 0) {
                        "$base • ${context.getString(R.string.msg_partial_failure, event.failedCount)}"
                    } else {
                        base
                    }
                }

                is UiFeedbackEvent.PermanentlyDeleted -> {
                    context.getString(
                        R.string.msg_deleted_permanently,
                        event.count,
                        FormatUtils.formatSize(context, event.bytes)
                    )
                }

                is UiFeedbackEvent.FolderAdded -> {
                    context.getString(R.string.msg_folder_added, event.folderName)
                }
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    // Back button behavior for sub-tabs and active selection
    BackHandler(
        enabled = uiState.activeTab == CleanerTab.TRASH || uiState.selectedFileUris.isNotEmpty()
    ) {
        when {
            uiState.activeTab == CleanerTab.TRASH -> viewModel.selectTab(CleanerTab.CLEANER)
            uiState.selectedFileUris.isNotEmpty() -> viewModel.clearFileSelection()
        }
    }

    val toggleLanguage = {
        val currentAppLocales = AppCompatDelegate.getApplicationLocales()
        val currentLang = if (!currentAppLocales.isEmpty) {
            currentAppLocales[0]?.language ?: Locale.getDefault().language
        } else {
            Locale.getDefault().language
        }
        val nextLang = if (currentLang == "ar") "en" else "ar"
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(nextLang))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CleaningServices,
                                    contentDescription = stringResource(R.string.cd_app_logo),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .size(20.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        if (uiState.activeTab == CleanerTab.CLEANER &&
                            (uiState.grantedFolders.isNotEmpty() || uiState.hasAllFilesAccess)
                        ) {
                            IconButton(
                                onClick = { viewModel.rescanFolders() },
                                enabled = !uiState.isScanning,
                                modifier = Modifier.testTag("rescan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.cd_rescan_folders)
                                )
                            }
                        }
                        IconButton(
                            onClick = { viewModel.openFolderManager() },
                            modifier = Modifier.testTag("manage_folders_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = stringResource(R.string.cd_manage_folders)
                            )
                        }
                        FilledTonalButton(
                            onClick = toggleLanguage,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .testTag("language_toggle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = stringResource(R.string.cd_switch_language),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = stringResource(R.string.action_switch_language))
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = uiState.activeTab == CleanerTab.CLEANER,
                            onClick = { viewModel.selectTab(CleanerTab.CLEANER) },
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.CleaningServices,
                                    contentDescription = stringResource(R.string.nav_scan)
                                )
                            },
                            label = { Text(text = stringResource(R.string.nav_scan)) },
                            modifier = Modifier.testTag("nav_tab_cleaner")
                        )
                        NavigationBarItem(
                            selected = uiState.activeTab == CleanerTab.TRASH,
                            onClick = { viewModel.selectTab(CleanerTab.TRASH) },
                            icon = {
                                TrashTabBadgeIcon(
                                    trashCount = uiState.storageOverview.trashCount,
                                    hasExpired = uiState.storageOverview.expiredTrashCount > 0
                                )
                            },
                            label = { Text(text = stringResource(R.string.nav_trash)) },
                            modifier = Modifier.testTag("nav_tab_trash")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        NavigationRailItem(
                            selected = uiState.activeTab == CleanerTab.CLEANER,
                            onClick = { viewModel.selectTab(CleanerTab.CLEANER) },
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.CleaningServices,
                                    contentDescription = stringResource(R.string.nav_scan)
                                )
                            },
                            label = { Text(text = stringResource(R.string.nav_scan)) },
                            modifier = Modifier.testTag("rail_tab_cleaner")
                        )
                        NavigationRailItem(
                            selected = uiState.activeTab == CleanerTab.TRASH,
                            onClick = { viewModel.selectTab(CleanerTab.TRASH) },
                            icon = {
                                TrashTabBadgeIcon(
                                    trashCount = uiState.storageOverview.trashCount,
                                    hasExpired = uiState.storageOverview.expiredTrashCount > 0
                                )
                            },
                            label = { Text(text = stringResource(R.string.nav_trash)) },
                            modifier = Modifier.testTag("rail_tab_trash")
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (uiState.activeTab) {
                        CleanerTab.CLEANER -> {
                            CleanerScreen(
                                uiState = uiState,
                                onRequestAllFilesAccess = launchAllFilesSettings,
                                onSelectStorageScope = { viewModel.selectStorageScope(it) },
                                onAddFolder = { folderPickerLauncher.launch(null) },
                                onPickFiles = { filePickerLauncher.launch(arrayOf("*/*")) },
                                onManageFolders = { viewModel.openFolderManager() },
                                onToggleSortOrder = { viewModel.toggleSortOrder() },
                                onSelectCategory = { viewModel.selectCategory(it) },
                                onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                                onToggleDayExpanded = { viewModel.toggleDayExpanded(it) },
                                onToggleDaySelection = { viewModel.toggleDaySelection(it) },
                                onToggleFileSelection = { viewModel.toggleFileSelection(it) },
                                onClearSelection = { viewModel.clearFileSelection() },
                                onRequestMoveToTrash = { viewModel.requestMoveSelectedToTrash() }
                            )
                        }

                        CleanerTab.TRASH -> {
                            TrashScreen(
                                uiState = uiState,
                                onToggleSelectTrash = { viewModel.toggleTrashSelection(it) },
                                onToggleSelectAllTrash = { viewModel.toggleSelectAllTrash() },
                                onRestoreItem = { viewModel.restoreTrashItems(listOf(it)) },
                                onRestoreSelected = { viewModel.restoreSelectedTrash() },
                                onRequestDeleteItem = { viewModel.requestPermanentDelete(listOf(it)) },
                                onRequestDeleteSelected = { viewModel.requestDeleteSelectedTrash() },
                                onRequestDeleteExpired = { viewModel.requestDeleteExpiredTrash() },
                                onRequestEmptyTrash = { viewModel.requestEmptyAllTrash() }
                            )
                        }
                    }
                }
            }
        }
    }

    // Explicit confirmation dialog (no silent deletion)
    uiState.pendingConfirmation?.let { request ->
        ExplicitConfirmationDialog(
            request = request,
            onConfirm = { viewModel.confirmPendingAction() },
            onDismiss = { viewModel.dismissPendingConfirmation() }
        )
    }

    // Re-grant permission dialog when restoring a file whose folder permission was revoked
    uiState.restorePermissionPrompt?.let { prompt ->
        RestorePermissionDialog(
            prompt = prompt,
            onGrantFolderAccess = {
                if (prompt.missingTreeUri.isBlank()) {
                    launchAllFilesSettings()
                } else {
                    val initial = runCatching { Uri.parse(prompt.missingTreeUri) }.getOrNull()
                    restorePermissionLauncher.launch(initial)
                }
            },
            onDismiss = { viewModel.dismissRestorePermissionPrompt() }
        )
    }

    // SAF Folder Manager Sheet
    if (uiState.showFolderManagerSheet) {
        FolderManagerBottomSheet(
            folders = uiState.grantedFolders,
            onAddFolder = { folderPickerLauncher.launch(null) },
            onRegrantFolder = { folderPickerLauncher.launch(null) },
            onRemoveFolder = { viewModel.removeFolder(it) },
            onDismiss = { viewModel.closeFolderManager() }
        )
    }
}

@Composable
private fun TrashTabBadgeIcon(
    trashCount: Int,
    hasExpired: Boolean
) {
    BadgedBox(
        badge = {
            if (trashCount > 0) {
                Badge(
                    containerColor = if (hasExpired) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                ) {
                    Text(text = if (trashCount > 99) "99+" else trashCount.toString())
                }
            }
        }
    ) {
        Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = stringResource(R.string.nav_trash)
        )
    }
}
