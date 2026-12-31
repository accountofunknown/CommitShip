package io.commitship.app.ui.screens

import androidx.compose.foundation.layout.imePadding
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.components.SecureScreenEffect
import io.commitship.app.ui.theme.MonoCodeStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAuthScreen(
    uiState: CommitShipUiState,
    onSignIn: (String) -> Unit,
    onSignOut: () -> Unit,
    onSaveRepoRules: (
        managedFolders: List<String>,
        protectedPaths: List<String>,
        executableRules: List<String>,
    ) -> Unit,
    onBack: (() -> Unit)?,
) {
    // Enforce FLAG_SECURE while PAT login and Settings are displayed
    SecureScreenEffect(enabled = true)
    BackHandler(enabled = onBack != null) {
        onBack?.invoke()
    }

    var patInput by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }

    var managedFoldersText by remember(uiState.selectedRepo?.fullName, uiState.repoDefaults) {
        mutableStateOf(uiState.repoDefaults.managedFolders.joinToString("\n"))
    }
    var protectedPathsText by remember(uiState.selectedRepo?.fullName, uiState.repoDefaults) {
        mutableStateOf(uiState.repoDefaults.protectedPaths.joinToString("\n"))
    }
    var executableRulesText by remember(uiState.selectedRepo?.fullName, uiState.repoDefaults) {
        mutableStateOf(uiState.repoDefaults.executableRules.joinToString("\n"))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (uiState.hasToken) "Settings & Security" else "Sign in to GitHub") },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
            )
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
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Tokens are encrypted on-device with Android Keystore (AES-256-GCM). Network traffic is locked exclusively to https://api.github.com over TLS. Screenshots are blocked on this screen.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            // PAT Authentication Section
            Card {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("GitHub Personal Access Token", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Use a Fine-Grained PAT (Contents: Read & Write, Workflows: Read & Write, Pull Requests: Read & Write) or Classic PAT with repo + workflow scopes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    uiState.currentUser?.let { user ->
                        Text(
                            text = "Connected as @${user.login}",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    OutlinedTextField(
                        value = patInput,
                        onValueChange = { patInput = it },
                        label = { Text("ghp_... or github_pat_...") },
                        singleLine = true,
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
                        modifier = Modifier.fillMaxWidth(),
                    )

                    uiState.authError?.let { err ->
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onSignIn(patInput) },
                            enabled = patInput.isNotBlank() && !uiState.authLoading,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (uiState.authLoading) {
                                CircularProgressIndicator(modifier = Modifier.height(18.dp).width(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text(if (uiState.hasToken) "Update Token" else "Connect GitHub")
                            }
                        }
                        if (uiState.hasToken) {
                            OutlinedButton(
                                onClick = onSignOut,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Sign Out")
                            }
                        }
                    }
                }
            }

            // Per-Repo Rules Editor
            uiState.selectedRepo?.let { repo ->
                Card {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Sync Rules · ${repo.name}",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        OutlinedTextField(
                            value = managedFoldersText,
                            onValueChange = { managedFoldersText = it },
                            label = { Text("Managed folders for Sync + Prune (one per line)") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = protectedPathsText,
                            onValueChange = { protectedPathsText = it },
                            label = { Text("Protected paths never deleted (one per line)") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = executableRulesText,
                            onValueChange = { executableRulesText = it },
                            label = { Text("Executable 100755 rules (e.g. gradlew, *.sh)") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                onSaveRepoRules(
                                    managedFoldersText.lines(),
                                    protectedPathsText.lines(),
                                    executableRulesText.lines(),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Save Repo Rules")
                        }
                    }
                }
            }
        }
    }
}
