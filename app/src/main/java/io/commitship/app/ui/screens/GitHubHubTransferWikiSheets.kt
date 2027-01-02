package io.commitship.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.github.ActionsSecretItem
import io.commitship.core.github.GitHubOAuthDeviceFlow
import io.commitship.core.github.OAuthDeviceCodeResponse
import io.commitship.core.github.WikiPageItem
import io.commitship.core.github.WikiSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// ── 1. OAuth Device Flow Card (SettingsAuthScreen) ──────────────────────────

@Composable
internal fun OAuthDeviceFlowCard(
    onTokenObtained: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val oauth = remember { GitHubOAuthDeviceFlow() }
    var clientId by remember { mutableStateOf("") }
    var deviceResp by remember { mutableStateOf<OAuthDeviceCodeResponse?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("OAuth Device Flow (No PAT Paste)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "Pair via github.com/login/device using your GitHub OAuth App Client ID.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = clientId,
                onValueChange = { clientId = it },
                label = { Text("GitHub OAuth App Client ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            val activeCode = deviceResp
            if (activeCode != null) {
                Text(
                    "Device Code: ${activeCode.userCode}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        clipboard.setText(AnnotatedString(activeCode.userCode))
                        onOpenUrl(activeCode.verificationUri)
                    }) { Text("Copy & Open GitHub") }
                    Button(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            statusMsg = "Checking authorization..."
                            scope.launch {
                                try {
                                    val tok = oauth.pollAccessToken(clientId, activeCode.deviceCode)
                                    if (tok.accessToken.isNotBlank()) {
                                        statusMsg = "Paired successfully!"
                                        deviceResp = null
                                        onTokenObtained(tok.accessToken)
                                    } else {
                                        statusMsg = tok.errorDescription ?: tok.error ?: "Authorization pending — approve on GitHub then tap Verify."
                                    }
                                } catch (e: Exception) {
                                    if (e is CancellationException) throw e
                                    statusMsg = "Poll failed: ${e.message}"
                                } finally {
                                    busy = false
                                }
                            }
                        },
                    ) { Text("Verify & Pair") }
                }
            } else {
                Button(
                    enabled = !busy && clientId.isNotBlank(),
                    onClick = {
                        busy = true
                        statusMsg = null
                        scope.launch {
                            try {
                                deviceResp = oauth.requestDeviceCode(clientId)
                                statusMsg = "Enter the code on GitHub, then tap Verify & Pair."
                            } catch (e: Exception) {
                                if (e is CancellationException) throw e
                                statusMsg = "Device code error: ${e.message}"
                            } finally {
                                busy = false
                            }
                        }
                    },
                ) { Text("Request Device Code") }
            }
            if (!statusMsg.isNullOrBlank()) {
                Text(statusMsg.orEmpty(), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

// ── 2. Actions Secrets Panel (SealedBoxCrypto) ──────────────────────────────

@Composable
internal fun ActionsSecretsPanel(
    secrets: List<ActionsSecretItem>,
    onPutSecret: (name: String, plainValue: String) -> Unit,
    onDeleteSecret: (name: String) -> Unit,
    onLoadRepoSecrets: () -> Unit = {},
    onLoadEnvSecrets: (envName: String) -> Unit = {},
    onPutEnvSecret: (envName: String, name: String, plainValue: String) -> Unit = { _, _, _ -> },
    onDeleteEnvSecret: (envName: String, name: String) -> Unit = { _, _ -> },
    onLoadOrgSecrets: (org: String) -> Unit = {},
    onPutOrgSecret: (org: String, name: String, plainValue: String) -> Unit = { _, _, _ -> },
    onDeleteOrgSecret: (org: String, name: String) -> Unit = { _, _ -> },
) {
    var showDialog by remember { mutableStateOf(false) }
    var secretName by remember { mutableStateOf("") }
    var secretVal by remember { mutableStateOf("") }
    var scopeTab by remember { mutableStateOf(0) } // 0=Repository, 1=Environment, 2=Org
    var envName by remember { mutableStateOf("production") }
    var orgName by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Actions Secrets (${secrets.size})", style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = { secretName = ""; secretVal = ""; showDialog = true }) { Text("+ Secret") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Repository", "Environment", "Org").forEachIndexed { idx, label ->
                if (scopeTab == idx) {
                    Button(onClick = {
                        scopeTab = idx
                        when (idx) {
                            0 -> onLoadRepoSecrets()
                            1 -> onLoadEnvSecrets(envName)
                            2 -> onLoadOrgSecrets(orgName)
                        }
                    }) { Text(label) }
                } else {
                    OutlinedButton(onClick = {
                        scopeTab = idx
                        when (idx) {
                            0 -> onLoadRepoSecrets()
                            1 -> onLoadEnvSecrets(envName)
                            2 -> onLoadOrgSecrets(orgName)
                        }
                    }) { Text(label) }
                }
            }
        }
        if (scopeTab == 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = envName,
                    onValueChange = { envName = it },
                    label = { Text("Environment") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = { onLoadEnvSecrets(envName) }) { Text("Load") }
            }
        } else if (scopeTab == 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = orgName,
                    onValueChange = { orgName = it },
                    label = { Text("Org login (blank = owner)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = { onLoadOrgSecrets(orgName) }) { Text("Load") }
            }
        }
        secrets.forEach { sec ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(sec.name, style = MonoCodeStyle, modifier = Modifier.weight(1f))
                TextButton(onClick = { secretName = sec.name; secretVal = ""; showDialog = true }) { Text("Update") }
                TextButton(onClick = {
                    when (scopeTab) {
                        1 -> onDeleteEnvSecret(envName, sec.name)
                        2 -> onDeleteOrgSecret(orgName, sec.name)
                        else -> onDeleteSecret(sec.name)
                    }
                }) { Text("Delete") }
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Encrypt & Save Actions Secret") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Encrypted locally with pure-Kotlin X25519 + XSalsa20-Poly1305 SealedBox before upload.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = secretName,
                        onValueChange = { secretName = it },
                        label = { Text("Secret Name (e.g. KEYSTORE_BASE64)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = secretVal,
                        onValueChange = { secretVal = it },
                        label = { Text("Secret Value") },
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    when (scopeTab) {
                        1 -> onPutEnvSecret(envName, secretName, secretVal)
                        2 -> onPutOrgSecret(orgName, secretName, secretVal)
                        else -> onPutSecret(secretName, secretVal)
                    }
                    showDialog = false
                }) { Text("Encrypt & Save") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Cancel") } },
        )
    }
}

// ── 3. Repository Wiki Sheet (Git Smart HTTP) ───────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RepoWikiSheet(
    snapshot: WikiSnapshot?,
    loading: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSavePage: (filename: String, content: String, message: String) -> Unit,
) {
    var editingPage by remember { mutableStateOf<WikiPageItem?>(null) }
    var isNewPage by remember { mutableStateOf(false) }
    var editFilename by remember { mutableStateOf("") }
    var editContent by remember { mutableStateOf("") }
    var editCommitMsg by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "wiki_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Repository Wiki (${snapshot?.pages?.size ?: 0})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row {
                        TextButton(onClick = {
                            isNewPage = true
                            editFilename = "New-Page.md"
                            editContent = "# New Page\n"
                            editCommitMsg = "Create wiki page"
                        }) { Text("+ Page") }
                        TextButton(onClick = onRefresh, enabled = !loading) { Text("Refresh") }
                    }
                }
            }
            if (loading) {
                item(key = "wiki_loading") { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }
            if (!error.isNullOrBlank()) {
                item(key = "wiki_err") {
                    Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            items(snapshot?.pages.orEmpty(), key = { it.filename }) { page ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(page.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                editingPage = page
                                isNewPage = false
                                editFilename = page.filename
                                editContent = page.content
                                editCommitMsg = "Update ${page.filename}"
                            }) { Text("Edit") }
                        }
                        Text(page.content.take(400), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    if (editingPage != null || isNewPage) {
        AlertDialog(
            onDismissRequest = { editingPage = null; isNewPage = false },
            title = { Text(if (isNewPage) "New Wiki Page" else "Edit ${editFilename}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isNewPage) {
                        OutlinedTextField(
                            value = editFilename,
                            onValueChange = { editFilename = it },
                            label = { Text("Filename (e.g. Architecture.md)") },
                            singleLine = true,
                        )
                    }
                    OutlinedTextField(
                        value = editContent,
                        onValueChange = { editContent = it },
                        label = { Text("Markdown Content") },
                        minLines = 4,
                        maxLines = 8,
                    )
                    OutlinedTextField(
                        value = editCommitMsg,
                        onValueChange = { editCommitMsg = it },
                        label = { Text("Commit Message") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSavePage(editFilename, editContent, editCommitMsg)
                    editingPage = null
                    isNewPage = false
                }) { Text("Push Wiki") }
            },
            dismissButton = {
                TextButton(onClick = { editingPage = null; isNewPage = false }) { Text("Cancel") }
            },
        )
    }
}
