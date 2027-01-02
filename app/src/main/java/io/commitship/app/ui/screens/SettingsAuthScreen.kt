package io.commitship.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.commitship.app.data.SafetyGuardPreferences
import io.commitship.app.data.ThemePreference
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.widget.CommitShipAppWidgetProvider
import io.commitship.app.widget.CommitShipContributionWidgetProvider
import io.commitship.app.ui.components.SecureScreenEffect
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAuthScreen(
    uiState: CommitShipUiState,
    onSignIn: (String) -> Unit,
    onSwitchAccount: (String) -> Unit = {},
    onRemoveAccount: (String) -> Unit = {},
    onSetActiveHost: (String) -> Unit = {},
    onSignOut: () -> Unit,
    onSelectTheme: (ThemePreference) -> Unit,
    onUpdateSafetyGuards: (SafetyGuardPreferences) -> Unit,
    onSaveRepoRules: (
        managedFolders: List<String>,
        protectedPaths: List<String>,
        executableRules: List<String>,
    ) -> Unit,
    onBack: (() -> Unit)?,
    onOpenUrl: (String) -> Unit = {},
) {
    SecureScreenEffect(enabled = true)
    BackHandler(enabled = onBack != null) {
        onBack?.invoke()
    }

    val diffColors = LocalDiffColors.current
    var patInput by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var showPermissionsGuide by remember { mutableStateOf(!uiState.hasToken) }

    var managedFoldersText by remember(uiState.selectedRepo?.fullName, uiState.repoDefaults) {
        mutableStateOf(uiState.repoDefaults.managedFolders.joinToString("\n"))
    }
    var protectedPathsText by remember(uiState.selectedRepo?.fullName, uiState.repoDefaults) {
        mutableStateOf(uiState.repoDefaults.protectedPaths.joinToString("\n"))
    }
    var executableRulesText by remember(uiState.selectedRepo?.fullName, uiState.repoDefaults) {
        mutableStateOf(uiState.repoDefaults.executableRules.joinToString("\n"))
    }

    val guards = uiState.safetyGuards

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    title = {
                        Column {
                            Text(
                                text = if (uiState.hasToken) "Settings & Security" else "Sign in to GitHub",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Keystore auth & repo rules",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        if (onBack != null) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    },
                    actions = {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = CircleShape,
                            modifier = Modifier.padding(end = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Secure",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    },
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Section 1: GitHub Authentication
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "GitHub authentication",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiState.currentUser?.let { "@${it.login}" } ?: "Not signed in",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "AES-256-GCM Android Keystore",
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (uiState.hasToken) {
                                Surface(
                                    color = diffColors.ciPassBg,
                                    shape = CircleShape,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Default.VerifiedUser,
                                            contentDescription = null,
                                            tint = diffColors.ciPass,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Active", style = MaterialTheme.typography.labelSmall, color = diffColors.ciPass)
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Personal Access Token (PAT)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedTextField(
                                value = patInput,
                                onValueChange = { patInput = it },
                                placeholder = { Text("ghp_... or github_pat_...", style = MonoCodeStyle) },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                visualTransformation = if (showToken) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(onClick = { showToken = !showToken }) {
                                        Icon(
                                            imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showToken) "Hide token" else "Show token",
                                        )
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        // Collapsible Fine-Grained PAT Permissions guide
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPermissionsGuide = !showPermissionsGuide },
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Required Fine-Grained PAT permissions",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Icon(
                                        imageVector = if (showPermissionsGuide) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Toggle permissions guide",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                if (showPermissionsGuide) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "• Fine-Grained PAT: Contents (Read & Write), Workflows (Read & Write for .github/workflows/*), Pull requests (Read & Write), Actions (Read-only).\n• Classic PAT: repo + workflow scopes.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        uiState.authError?.let { err ->
                            Text(
                                text = err,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }

                        Button(
                            onClick = { onSignIn(patInput) },
                            enabled = patInput.isNotBlank() && !uiState.authLoading,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (uiState.authLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text(if (uiState.hasToken) "Add / Update Account Token" else "Connect GitHub")
                            }
                        }

                        if (uiState.savedAccounts.isNotEmpty()) {
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "Saved accounts (${uiState.savedAccounts.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            uiState.savedAccounts.forEach { login ->
                                val acctHost = uiState.savedAccountHosts[login] ?: "github.com"
                                val bareLogin = login.substringBefore('@')
                                val isCurrent = uiState.currentUser?.login.equals(bareLogin, ignoreCase = true) &&
                                    uiState.activeHost.equals(acctHost, ignoreCase = true)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "@$login" + if (isCurrent) " (active)" else "",
                                        style = MonoCodeStyle,
                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (!isCurrent) {
                                        TextButton(onClick = { onSwitchAccount(login) }) {
                                            Text("Switch")
                                        }
                                    }
                                    IconButton(onClick = { onRemoveAccount(login) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Remove @$login",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }


            // ── Accounts & GHES Custom Host ────────────────────────
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                var hostInput by remember(uiState.activeHost) { mutableStateOf(uiState.activeHost) }
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Accounts & GHES Host", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (uiState.activeHost == "github.com") "github.com" else "GHES · ${uiState.activeHost}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = "Connect github.com or an HTTPS-only GitHub Enterprise Server host (e.g. git.corp.dev). Switching hosts clears the active session so your previous token is never sent to a different host.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = hostInput,
                            onValueChange = { hostInput = it },
                            label = { Text("Host (HTTPS)") },
                            placeholder = { Text("github.com or git.corp.dev") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = { onSetActiveHost(hostInput.trim().ifBlank { "github.com" }) }) {
                            Text("Save")
                        }
                    }
                    if (uiState.activeHost != "github.com") {
                        TextButton(onClick = { onSetActiveHost("github.com") }) {
                            Text("Reset to github.com")
                        }
                    }
                }
            }

            // ── Home Screen Widgets (Pin CI & Contribution Graph) ─────────────
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val widgetContext = LocalContext.current
                var widgetPinNote by remember { mutableStateOf<String?>(null) }
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Home Screen Widgets", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Unread Notifications & CI", style = MaterialTheme.typography.bodyMedium)
                            Text("Active repo, CI status & unread count", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = {
                            val ok = CommitShipAppWidgetProvider.requestPinWidget(widgetContext, CommitShipAppWidgetProvider::class.java)
                            widgetPinNote = if (ok) "Pin request sent to launcher." else "Add via your launcher's Widgets menu."
                        }) { Text("Pin") }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Contribution Graph", style = MaterialTheme.typography.bodyMedium)
                            Text("Yearly total & recent activity strip", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = {
                            val ok = CommitShipAppWidgetProvider.requestPinWidget(widgetContext, CommitShipContributionWidgetProvider::class.java)
                            widgetPinNote = if (ok) "Pin request sent to launcher." else "Add via your launcher's Widgets menu."
                        }) { Text("Pin") }
                    }
                    widgetPinNote?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            OAuthDeviceFlowCard(
            onTokenObtained = onSignIn,
            onOpenUrl = onOpenUrl,
        )

        // Section 2: Appearance Segmented Control (System / Light / Dark)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf(
                                ThemePreference.SYSTEM to "System",
                                ThemePreference.LIGHT to "Light",
                                ThemePreference.DARK to "Dark",
                            ).forEach { (pref, label) ->
                                val selected = uiState.themePreference == pref
                                Surface(
                                    onClick = { onSelectTheme(pref) },
                                    color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(6.dp),
                                    border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 3: Safety & Commit Guards (live toggles)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Safety & commit guards",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        GuardToggleRow(
                            title = "Secret blocklist",
                            subtitle = "Skip .env, keystores, and build/ folders",
                            checked = guards.secretBlocklistEnabled,
                            onCheckedChange = { onUpdateSafetyGuards(guards.copy(secretBlocklistEnabled = it)) },
                        )
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        GuardToggleRow(
                            title = "Stale-edit & conflict guard",
                            subtitle = "Verify remote HEAD before committing",
                            checked = guards.staleEditGuardEnabled,
                            onCheckedChange = { onUpdateSafetyGuards(guards.copy(staleEditGuardEnabled = it)) },
                        )
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        GuardToggleRow(
                            title = "Preserve 100755 mode",
                            subtitle = "Keep executable bit on gradlew & *.sh",
                            checked = guards.preserveExecutableMode,
                            onCheckedChange = { onUpdateSafetyGuards(guards.copy(preserveExecutableMode = it)) },
                        )
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        GuardToggleRow(
                            title = "Biometric / device lock",
                            subtitle = "Require fingerprint, face, or device PIN on launch",
                            checked = guards.biometricLockEnabled,
                            onCheckedChange = { onUpdateSafetyGuards(guards.copy(biometricLockEnabled = it)) },
                        )
                    }
                }
            }

            // Section 4: Per-Repo Sync Rules
            uiState.selectedRepo?.let { repo ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Sync Rules · ${repo.name}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Per-repo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = managedFoldersText,
                                onValueChange = { managedFoldersText = it },
                                label = { Text("Managed folders for Sync + Prune") },
                                minLines = 2,
                                shape = RoundedCornerShape(10.dp),
                                textStyle = MonoCodeStyle,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = protectedPathsText,
                                onValueChange = { protectedPathsText = it },
                                label = { Text("Protected paths (never deleted)") },
                                minLines = 2,
                                shape = RoundedCornerShape(10.dp),
                                textStyle = MonoCodeStyle,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = executableRulesText,
                                onValueChange = { executableRulesText = it },
                                label = { Text("Executable 100755 rules") },
                                minLines = 2,
                                shape = RoundedCornerShape(10.dp),
                                textStyle = MonoCodeStyle,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedButton(
                                onClick = {
                                    onSaveRepoRules(
                                        managedFoldersText.lines(),
                                        protectedPathsText.lines(),
                                        executableRulesText.lines(),
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Save Repo Rules")
                            }
                        }
                    }
                }
            }

            // Security Notice Well
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "All traffic is restricted to HTTPS api.github.com. Zero analytics, trackers, or cloud backups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (uiState.hasToken) {
                Button(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sign Out & Wipe Keystore")
                }
            }
        }
    }
}

@Composable
private fun GuardToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
    }
}
