package io.commitship.app.ui

import android.content.Intent
import androidx.core.net.toUri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import io.commitship.app.ui.screens.CommitPushSheet
import io.commitship.app.ui.screens.DiffViewerSheet
import io.commitship.app.ui.screens.EditorScreen
import io.commitship.app.ui.screens.ExploreScreen
import io.commitship.app.ui.downloadRawJobLogsAction
import io.commitship.app.ui.inspectArtifactZipAction
import io.commitship.app.ui.markNotificationDoneAction
import io.commitship.app.ui.screens.GitHubHubScreen
import io.commitship.app.ui.screens.NotificationsSheet
import io.commitship.app.ui.screens.ReposScreen
import io.commitship.app.ui.screens.SettingsAuthScreen
import io.commitship.app.ui.screens.StageDiffScreen
import io.commitship.app.ui.screens.WorkflowRunDetailSheet
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommitShipApp(
    uiState: CommitShipUiState,
    viewModel: CommitShipViewModel,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val hubState by viewModel.hub.state.collectAsStateWithLifecycle()
    val exploreState by viewModel.explore.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val diffColors = LocalDiffColors.current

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
                val uri = url.trim().toUri()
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
            onSwitchAccount = viewModel::switchAccount,
            onRemoveAccount = viewModel::removeSavedAccount,
            onSetActiveHost = viewModel::setActiveHost,
            onSignOut = viewModel::signOut,
            onSelectTheme = viewModel::setThemePreference,
            onUpdateSafetyGuards = viewModel::updateSafetyGuards,
            onSaveRepoRules = viewModel::updateRepoRules,
            onBack = if (uiState.hasToken) {
                { viewModel.openSettings(false) }
            } else {
                null
            },
        )
        return
    }

    var backPressedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(backPressedOnce, uiState.activeTab) {
        if (backPressedOnce) {
            delay(2000L)
            backPressedOnce = false
        }
    }

    // Non-home tabs return to Workspace instead of exiting the app
    BackHandler(enabled = uiState.activeTab != AppTab.REPOS) {
        backPressedOnce = false
        viewModel.setActiveTab(AppTab.REPOS)
    }

    // Home tab uses Predictive-Back-compatible double-back-to-exit guard
    BackHandler(enabled = uiState.activeTab == AppTab.REPOS && !backPressedOnce) {
        backPressedOnce = true
        Toast.makeText(context, "Press back again to exit", Toast.LENGTH_SHORT).show()
    }

    val isExpandedWidth = LocalConfiguration.current.screenWidthDp >= 600
    var splitPaneEnabled by remember { mutableStateOf(true) }
    val showTwoPaneWorkspace = isExpandedWidth &&
        splitPaneEnabled &&
        uiState.selectedRepo != null &&
        (uiState.activeTab == AppTab.REPOS || uiState.activeTab == AppTab.STAGE_DIFF)
    val hideChrome = uiState.zenMode && uiState.activeTab == AppTab.EDITOR && uiState.editorSession != null
    val showGlobalTopBar = !hideChrome && (uiState.activeTab != AppTab.STAGE_DIFF || showTwoPaneWorkspace)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (showGlobalTopBar) {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.RocketLaunch,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "CommitShip",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    uiState.currentUser?.let { user ->
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.VerifiedUser,
                                                contentDescription = "Authenticated",
                                                modifier = Modifier.size(12.dp),
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "@${user.login}",
                                                style = MonoCodeStyle,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        actions = {
                            if (isExpandedWidth && uiState.selectedRepo != null && (uiState.activeTab == AppTab.REPOS || uiState.activeTab == AppTab.STAGE_DIFF)) {
                                FilterChip(
                                    selected = splitPaneEnabled,
                                    onClick = { splitPaneEnabled = !splitPaneEnabled },
                                    label = { Text(if (splitPaneEnabled) "Split" else "Focus") },
                                )
                            }
                            if (uiState.hasToken) {
                                IconButton(onClick = { viewModel.hub.openNotifications(true) }) {
                                    Box {
                                        Icon(
                                            imageVector = Icons.Default.Notifications,
                                            contentDescription = "GitHub notifications",
                                        )
                                        if (hubState.unreadNotificationCount > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 1.dp, y = (-1).dp)
                                                    .clip(CircleShape)
                                                    .background(diffColors.ciFail),
                                            )
                                        }
                                    }
                                }
                            }
                            IconButton(onClick = { viewModel.openSettings(true) }) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Settings and GitHub token",
                                )
                            }
                        },
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        bottomBar = {
            if (!hideChrome && !isExpandedWidth) {
                Column {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                    ) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        NavigationBarItem(
                            selected = uiState.activeTab == AppTab.REPOS || uiState.activeTab == AppTab.STAGE_DIFF,
                            onClick = { viewModel.setActiveTab(AppTab.REPOS) },
                            icon = { Icon(Icons.Default.FolderCopy, contentDescription = null) },
                            label = { Text("Workspace") },
                            colors = navColors,
                        )
                        NavigationBarItem(
                            selected = uiState.activeTab == AppTab.EDITOR,
                            onClick = { viewModel.setActiveTab(AppTab.EDITOR) },
                            icon = { Icon(Icons.Default.Code, contentDescription = null) },
                            label = { Text("Editor") },
                            colors = navColors,
                        )
                        NavigationBarItem(
                            selected = uiState.activeTab == AppTab.EXPLORE,
                            onClick = { viewModel.setActiveTab(AppTab.EXPLORE) },
                            icon = { Icon(Icons.Default.Explore, contentDescription = null) },
                            label = { Text("Explore") },
                            colors = navColors,
                        )
                        NavigationBarItem(
                            selected = uiState.activeTab == AppTab.HUB || uiState.activeTab == AppTab.RELEASES_CI,
                            onClick = { viewModel.setActiveTab(AppTab.HUB) },
                            icon = { Icon(Icons.Default.Hub, contentDescription = null) },
                            label = { Text("GitHub") },
                            colors = navColors,
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            if (!hideChrome && isExpandedWidth) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    NavigationRailItem(
                        selected = uiState.activeTab == AppTab.REPOS || uiState.activeTab == AppTab.STAGE_DIFF,
                        onClick = { viewModel.setActiveTab(AppTab.REPOS) },
                        icon = { Icon(Icons.Default.FolderCopy, contentDescription = null) },
                        label = { Text("Workspace") },
                    )
                    NavigationRailItem(
                        selected = uiState.activeTab == AppTab.EDITOR,
                        onClick = { viewModel.setActiveTab(AppTab.EDITOR) },
                        icon = { Icon(Icons.Default.Code, contentDescription = null) },
                        label = { Text("Editor") },
                    )
                    NavigationRailItem(
                        selected = uiState.activeTab == AppTab.EXPLORE,
                        onClick = { viewModel.setActiveTab(AppTab.EXPLORE) },
                        icon = { Icon(Icons.Default.Explore, contentDescription = null) },
                        label = { Text("Explore") },
                    )
                    NavigationRailItem(
                        selected = uiState.activeTab == AppTab.HUB || uiState.activeTab == AppTab.RELEASES_CI,
                        onClick = { viewModel.setActiveTab(AppTab.HUB) },
                        icon = { Icon(Icons.Default.Hub, contentDescription = null) },
                        label = { Text("GitHub") },
                    )
                }
                VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            if (showTwoPaneWorkspace) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(0.42f).fillMaxHeight()) {
                        ReposScreen(
                            uiState = uiState,
                            onSearchChange = viewModel::updateRepoSearch,
                            onRefresh = viewModel::refreshAccountAndRepos,
                            onSelectRepo = viewModel::selectRepo,
                            onSelectBranch = viewModel::selectBranch,
                            onOpenStageCommit = { viewModel.setActiveTab(AppTab.STAGE_DIFF) },
                            onOpenEditor = { viewModel.setActiveTab(AppTab.EDITOR) },
                            onOpenCi = {
                                viewModel.hub.setSection(HubSection.ACTIONS_CI)
                                viewModel.setActiveTab(AppTab.HUB)
                            },
                            onCreateRepo = viewModel.hub::createRepository,
                        )
                    }
                    VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Box(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                        StageDiffScreen(
                            uiState = uiState,
                            onBack = { splitPaneEnabled = false; viewModel.setActiveTab(AppTab.REPOS) },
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
                    }
                }
            } else when (uiState.activeTab) {
                AppTab.REPOS -> ReposScreen(
                    uiState = uiState,
                    onSearchChange = viewModel::updateRepoSearch,
                    onRefresh = viewModel::refreshAccountAndRepos,
                    onSelectRepo = viewModel::selectRepo,
                    onSelectBranch = viewModel::selectBranch,
                    onOpenStageCommit = { viewModel.setActiveTab(AppTab.STAGE_DIFF) },
                    onOpenEditor = { viewModel.setActiveTab(AppTab.EDITOR) },
                    onOpenCi = {
                        viewModel.hub.setSection(HubSection.ACTIONS_CI)
                        viewModel.setActiveTab(AppTab.HUB)
                    },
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
                    onOpenUrl = openUrl,
                )
                AppTab.STAGE_DIFF -> StageDiffScreen(
                    uiState = uiState,
                    onBack = { viewModel.setActiveTab(AppTab.REPOS) },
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
                AppTab.EXPLORE -> ExploreScreen(
                    exploreState = exploreState,
                    explore = viewModel.explore,
                    onOpenInWorkspace = { repo -> viewModel.selectRepo(repo, AppTab.REPOS) },
                    onOpenInEditor = { repo -> viewModel.selectRepo(repo, AppTab.EDITOR) },
                    onOpenInHub = { repo -> viewModel.selectRepo(repo, AppTab.HUB) },
                    onOpenUrl = openUrl,
                )
                AppTab.HUB, AppTab.RELEASES_CI -> GitHubHubScreen(
                    uiState = uiState,
                    isTwoPane = isExpandedWidth && splitPaneEnabled,
                    tokenProvider = viewModel::currentToken,
                    hubState = hubState,
                    hub = viewModel.hub,
                    onSelectBranch = viewModel::selectBranch,
                    onOpenFileInEditor = { path ->
                        viewModel.openFileInEditor(path)
                        viewModel.setActiveTab(AppTab.EDITOR)
                    },
                    onRefreshCiAndReleases = {
                        viewModel.refreshReleasesAndCi()
                        viewModel.hub.refreshWorkflows()
                    },
                    onCreateTagRelease = viewModel::createTagAndRelease,
                    onOpenUrl = openUrl,
                )
            }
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
            onMuteThread = { viewModel.hub.muteNotification(it) },
            onMarkDone = { viewModel.hub.markNotificationDoneAction(it) },
            onMarkAllRead = viewModel.hub::markAllNotificationsRead,
            onLoadMore = viewModel.hub::loadMoreNotifications,
            onOpenUrl = openUrl,
        )
    }

    hubState.runInspector?.let { inspector ->
        WorkflowRunDetailSheet(
            inspector = inspector,
            rawJobLogLoading = hubState.rawJobLogLoading,
            rawJobLogText = hubState.rawJobLogText,
            lastArtifactSummary = hubState.lastArtifactSummary,
            onDownloadRawJobLog = { jid -> viewModel.hub.downloadRawJobLogsAction(viewModel::currentToken, jid) },
            onInspectArtifactZip = { aid, name -> viewModel.hub.inspectArtifactZipAction(viewModel::currentToken, aid, name) },
            onDismiss = viewModel.hub::closeRunInspector,
            onRerun = viewModel.hub::rerunWorkflowRun,
            onRerunFailed = viewModel.hub::rerunFailedJobs,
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
                viewModel.hub.setSection(HubSection.ACTIONS_CI)
                viewModel.setActiveTab(AppTab.HUB)
            },
        )
    }

    uiState.pendingSharedPayload?.let { payload ->
        var gistFilename by remember(payload) {
            mutableStateOf(payload.displayNames.firstOrNull() ?: "shared-snippet.txt")
        }
        AlertDialog(
            onDismissRequest = { viewModel.dismissPendingShare() },
            title = { Text("Incoming Share") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val summary = when {
                        payload.uris.isNotEmpty() -> "${payload.uris.size} file(s): ${payload.displayNames.take(3).joinToString(", ")}"
                        !payload.sharedText.isNullOrBlank() -> payload.sharedText.take(160)
                        else -> "Shared item"
                    }
                    Text(summary, style = MonoCodeStyle)
                    OutlinedTextField(
                        value = gistFilename,
                        onValueChange = { gistFilename = it },
                        label = { Text("Gist filename (if creating Gist)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { viewModel.stagePendingShareToCurrentRepo() },
                            enabled = uiState.selectedRepo != null,
                            modifier = Modifier.weight(1f),
                        ) { Text("Stage to Repo") }
                        OutlinedButton(
                            onClick = { viewModel.createGistFromPendingShare(gistFilename, isPublic = false) },
                            enabled = uiState.hasToken,
                            modifier = Modifier.weight(1f),
                        ) { Text("Secret Gist") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissPendingShare() }) { Text("Cancel") }
            },
        )
    }
}
