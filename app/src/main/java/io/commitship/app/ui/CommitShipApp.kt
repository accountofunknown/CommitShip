package io.commitship.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.commitship.app.data.ThemePreference
import io.commitship.app.ui.screens.CommitPushSheet
import io.commitship.app.ui.screens.DiffViewerSheet
import io.commitship.app.ui.screens.EditorScreen
import io.commitship.app.ui.screens.GitHubHubScreen
import io.commitship.app.ui.screens.NotificationsSheet
import io.commitship.app.ui.screens.WorkflowRunDetailSheet
import io.commitship.app.ui.screens.ReleasesCiScreen
import io.commitship.app.ui.screens.ReposScreen
import io.commitship.app.ui.screens.SettingsAuthScreen
import io.commitship.app.ui.screens.StageDiffScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommitShipApp(
    uiState: CommitShipUiState,
    viewModel: CommitShipViewModel,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val hubState by viewModel.hub.state.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val openUrl: (String) -> Unit = remember(context) {
        { url ->
            runCatching {
                val uri = Uri.parse(url.trim())
                if (uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                }
            }
        }
    }

    if (uiState.showSettingsAuth) {
        SettingsAuthScreen(
            uiState = uiState,
            onSignIn = viewModel::signInWithToken,
            onSignOut = viewModel::signOut,
            onSaveRepoRules = viewModel::updateRepoRules,
            onBack = if (uiState.hasToken) {
                { viewModel.openSettings(false) }
            } else {
                null
            },
        )
        return
    }

    val hideChrome = uiState.zenMode && uiState.activeTab == AppTab.EDITOR && uiState.editorSession != null

    Scaffold(
        topBar = {
            if (!hideChrome) {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "CommitShip",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        uiState.currentUser?.let { user ->
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = "Authenticated",
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "@${user.login}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                },
                actions = {
                    if (uiState.hasToken) {
                        IconButton(onClick = { viewModel.hub.openNotifications(true) }) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "GitHub notifications",
                            )
                        }
                    }
                    IconButton(onClick = viewModel::cycleTheme) {
                        Icon(
                            imageVector = if (uiState.themePreference == ThemePreference.DARK) {
                                Icons.Default.LightMode
                            } else {
                                Icons.Default.DarkMode
                            },
                            contentDescription = "Toggle theme",
                        )
                    }
                    IconButton(onClick = { viewModel.openSettings(true) }) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings and GitHub token",
                        )
                    }
                },
            )
            }
        },
        bottomBar = {
            if (!hideChrome) {
            NavigationBar {
                NavigationBarItem(
                    selected = uiState.activeTab == AppTab.REPOS,
                    onClick = { viewModel.setActiveTab(AppTab.REPOS) },
                    icon = { Icon(Icons.Default.FolderCopy, contentDescription = null) },
                    label = { Text("Repos") },
                )
                NavigationBarItem(
                    selected = uiState.activeTab == AppTab.EDITOR,
                    onClick = { viewModel.setActiveTab(AppTab.EDITOR) },
                    icon = { Icon(Icons.Default.Code, contentDescription = null) },
                    label = { Text("Editor") },
                )
                NavigationBarItem(
                    selected = uiState.activeTab == AppTab.STAGE_DIFF,
                    onClick = { viewModel.setActiveTab(AppTab.STAGE_DIFF) },
                    icon = { Icon(Icons.Default.Difference, contentDescription = null) },
                    label = { Text("Stage") },
                )
                NavigationBarItem(
                    selected = uiState.activeTab == AppTab.HUB,
                    onClick = { viewModel.setActiveTab(AppTab.HUB) },
                    icon = { Icon(Icons.Default.Hub, contentDescription = null) },
                    label = { Text("Hub") },
                )
                NavigationBarItem(
                    selected = uiState.activeTab == AppTab.RELEASES_CI,
                    onClick = { viewModel.setActiveTab(AppTab.RELEASES_CI) },
                    icon = { Icon(Icons.Default.RocketLaunch, contentDescription = null) },
                    label = { Text("CI") },
                )
            }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (uiState.activeTab) {
                AppTab.REPOS -> ReposScreen(
                    uiState = uiState,
                    onSearchChange = viewModel::updateRepoSearch,
                    onRefresh = viewModel::refreshAccountAndRepos,
                    onSelectRepo = viewModel::selectRepo,
                    onCreateRepo = viewModel.hub::createRepository,
                )
                AppTab.EDITOR -> EditorScreen(
                    uiState = uiState,
                    onOpenFile = viewModel::openFileInEditor,
                    onCreateNewFile = viewModel::createNewFileInEditor,
                    onDeleteFile = viewModel::stageFileDeletion,
                    onRenameFile = viewModel::renameEditorFile,
                    onEditorContentChanged = viewModel::updateEditorDraft,
                    onDiscardEditorDraft = viewModel::discardEditorDraft,
                    onSaveEditorContent = viewModel::saveEditorContent,
                    onCloseTab = viewModel::closeEditorTab,
                    onCloseEditor = viewModel::closeEditor,
                    onExportStagedZip = viewModel::exportStagedFilesToZip,
                    onToggleZenMode = viewModel::toggleZenMode,
                )
                AppTab.STAGE_DIFF -> StageDiffScreen(
                    uiState = uiState,
                    onSelectBranch = viewModel::selectBranch,
                    onRefreshTree = viewModel::refreshRemoteTree,
                    onImportZip = { uri -> viewModel.importZipFromUri(uri) },
                    onConfirmZipUnwrap = viewModel::confirmPendingZipUnwrap,
                    onDismissZipUnwrap = viewModel::dismissPendingZipUnwrap,
                    onPickSingleFiles = viewModel::prepareSingleFiles,
                    onConfirmSingleFiles = viewModel::confirmSingleFiles,
                    onDismissSingleFiles = viewModel::dismissPendingSingleFiles,
                    onClearStaged = viewModel::clearStagedFiles,
                    onSyncModeChange = viewModel::updateSyncMode,
                    onToggleInclude = viewModel::toggleFileIncluded,
                    onOpenDiff = viewModel::openDiffViewer,
                    onOpenCommitSheet = viewModel::openCommitSheet,
                    onOpenSettings = { viewModel.openSettings(true) },
                )
                AppTab.HUB -> GitHubHubScreen(
                    uiState = uiState,
                    hubState = hubState,
                    hub = viewModel.hub,
                    onSelectBranch = viewModel::selectBranch,
                    onOpenFileInEditor = { path ->
                        viewModel.openFileInEditor(path)
                        viewModel.setActiveTab(AppTab.EDITOR)
                    },
                    onOpenUrl = openUrl,
                )
                AppTab.RELEASES_CI -> ReleasesCiScreen(
                    uiState = uiState,
                    workflows = hubState.workflows,
                    onRefresh = {
                        viewModel.refreshReleasesAndCi()
                        viewModel.hub.refreshWorkflows()
                    },
                    onDispatchWorkflow = viewModel.hub::dispatchWorkflow,
                    onInspectRun = viewModel.hub::openRunInspector,
                    onDeleteRelease = viewModel.hub::deleteRelease,
                    onCreateTagRelease = viewModel::createTagAndRelease,
                    onOpenUrl = openUrl,
                )
            }
        }
    }

    if (hubState.showNotifications) {
        NotificationsSheet(
            hubState = hubState,
            onDismiss = { viewModel.hub.openNotifications(false) },
            onRefresh = viewModel.hub::refreshNotifications,
            onToggleShowAll = viewModel.hub::setShowAllNotifications,
            onMarkRead = viewModel.hub::markNotificationRead,
            onMarkAllRead = viewModel.hub::markAllNotificationsRead,
            onLoadMore = viewModel.hub::loadMoreNotifications,
            onOpenUrl = openUrl,
        )
    }

    hubState.runInspector?.let { inspector ->
        WorkflowRunDetailSheet(
            inspector = inspector,
            onDismiss = viewModel.hub::closeRunInspector,
            onRerun = viewModel.hub::rerunWorkflowRun,
            onCancel = viewModel.hub::cancelWorkflowRun,
            onOpenUrl = openUrl,
        )
    }

    uiState.diffViewer?.let { viewerState ->
        DiffViewerSheet(
            state = viewerState,
            onDismiss = viewModel::closeDiffViewer,
        )
    }

    if (uiState.commitSheet.visible) {
        CommitPushSheet(
            uiState = uiState,
            onDismiss = viewModel::closeCommitSheet,
            onPush = viewModel::executeAtomicCommit,
            onRefreshTree = {
                viewModel.closeCommitSheet()
                viewModel.refreshRemoteTree()
            },
            onOpenUrl = openUrl,
            onWatchCi = {
                viewModel.closeCommitSheet()
                viewModel.setActiveTab(AppTab.RELEASES_CI)
            },
        )
    }
}
