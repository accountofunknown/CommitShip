package io.commitship.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.components.ComposeMarkdownView
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.github.ActionsCacheItem
import io.commitship.core.github.ActionsRunnerItem
import io.commitship.core.github.ActionsSecretItem
import io.commitship.core.github.ActionsVariableItem
import io.commitship.core.github.PendingDeploymentItem
import io.commitship.core.github.RepoRulesetItem
import io.commitship.core.github.CheckRunAnnotationItem
import io.commitship.core.github.GitHubPackageItem
import io.commitship.core.github.GitHubPagesInfo
import io.commitship.core.github.GitSubmoduleItem
import io.commitship.core.github.RepoAutolinkItem
import io.commitship.core.github.RepoCustomPropertyItem
import io.commitship.core.github.RepoDeployKeyItem
import io.commitship.core.github.RepoWebhookItem
import io.commitship.core.github.SecurityAdvisoryItem
import io.commitship.core.github.TagProtectionItem
import io.commitship.core.github.TrafficPathItem
import io.commitship.core.github.TrafficReferrerItem
import io.commitship.core.github.SecretScanningAlertItem
import io.commitship.core.github.formatCacheSizeMb
import io.commitship.core.github.CheckRunItem
import io.commitship.core.github.CodeScanningAlertItem
import io.commitship.core.github.DependabotAlertItem
import io.commitship.core.github.GistRevisionItem
import io.commitship.core.github.GitHubGistItem
import io.commitship.core.github.PullRequestReviewCommentItem
import io.commitship.core.github.RepoContributorItem
import io.commitship.core.github.RepoDeploymentItem
import io.commitship.core.github.RepoEnvironmentItem
import io.commitship.core.github.RepoWorkflowItem
import io.commitship.core.github.SbomDocument
import io.commitship.core.github.TrafficCountResponse
import io.commitship.core.github.computeLanguagePercentages

@Composable
internal fun PrCheckRunsStrip(
    checkRuns: List<CheckRunItem>,
    onOpenUrl: (String) -> Unit,
) {
    if (checkRuns.isEmpty()) return
    val diffColors = LocalDiffColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("CI Checks (${checkRuns.size})", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            checkRuns.forEach { check ->
                val (bg, fg, iconPrefix) = when (check.conclusion) {
                    "success" -> Triple(diffColors.ciPassBg, diffColors.ciPass, "✓")
                    "failure", "timed_out", "action_required" -> Triple(diffColors.ciFailBg, diffColors.ciFail, "✕")
                    else -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, "•")
                }
                Surface(
                    color = bg,
                    shape = CircleShape,
                    modifier = Modifier.clickable(enabled = check.htmlUrl.isNotBlank()) { onOpenUrl(check.htmlUrl) },
                ) {
                    Text(
                        text = "$iconPrefix ${check.name}",
                        style = MaterialTheme.typography.labelSmall,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun PrInlineReviewCommentCard(
    comment: PullRequestReviewCommentItem,
    onOpenUrl: (String) -> Unit,
) {
    val lineLabel = comment.line ?: comment.originalLine
    val location = if (lineLabel != null) "${comment.path}:$lineLabel" else comment.path
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = location,
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "@${comment.user?.login ?: "reviewer"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ComposeMarkdownView(markdown = comment.body, onOpenUrl = onOpenUrl, initialCharLimit = 2000)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeploymentsAndVarsSheet(
    workflows: List<RepoWorkflowItem> = emptyList(),
    variables: List<ActionsVariableItem>,
    environments: List<RepoEnvironmentItem>,
    deployments: List<RepoDeploymentItem>,
    caches: List<ActionsCacheItem> = emptyList(),
    runners: List<ActionsRunnerItem> = emptyList(),
    checkRunAnnotations: List<CheckRunAnnotationItem> = emptyList(),
    pagesInfo: GitHubPagesInfo? = null,
    ghcrPackages: List<GitHubPackageItem> = emptyList(),
    secrets: List<ActionsSecretItem> = emptyList(),
    onPutSecret: (name: String, plainValue: String) -> Unit = { _, _ -> },
    onDeleteSecret: (name: String) -> Unit = {},
    onLoadRepoSecrets: () -> Unit = {},
    onLoadEnvSecrets: (String) -> Unit = {},
    onPutEnvSecret: (String, String, String) -> Unit = { _, _, _ -> },
    onDeleteEnvSecret: (String, String) -> Unit = { _, _ -> },
    onLoadOrgSecrets: (String) -> Unit = {},
    onPutOrgSecret: (String, String, String) -> Unit = { _, _, _ -> },
    onDeleteOrgSecret: (String, String) -> Unit = { _, _ -> },
    pendingDeploymentRunId: Long? = null,
    pendingDeployments: List<PendingDeploymentItem> = emptyList(),
    loading: Boolean,
    actionBusy: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onToggleWorkflow: (workflowId: Long, name: String, currentlyActive: Boolean) -> Unit = { _, _, _ -> },
    onDeleteCache: (Long) -> Unit = {},
    onReviewPendingDeployment: (runId: Long, environmentId: Long, approve: Boolean) -> Unit = { _, _, _ -> },
    onSaveVariable: (name: String, value: String, isEdit: Boolean) -> Unit,
    onDeleteVariable: (name: String) -> Unit,
) {
    var showCreateVar by remember { mutableStateOf(false) }
    var editingVar by remember { mutableStateOf<ActionsVariableItem?>(null) }
    var deletingVar by remember { mutableStateOf<ActionsVariableItem?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "dep_vars_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Deployments & Variables", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onRefresh, enabled = !loading) { Text("Refresh") }
                        FilledTonalButton(onClick = { showCreateVar = true }, enabled = !actionBusy) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Var")
                        }
                    }
                }
            }

            if (loading) {
                item(key = "dep_vars_loading") { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            if (workflows.isNotEmpty()) {
                item(key = "wf_toggle_heading") {
                    Text("Workflows (${workflows.size})", style = MaterialTheme.typography.titleSmall)
                }
                items(workflows, key = { "wf_${it.id}" }) { wf ->
                    val isActive = wf.state == "active"
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(wf.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(wf.state, style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(
                                onClick = { onToggleWorkflow(wf.id, wf.name, isActive) },
                                enabled = !actionBusy,
                            ) {
                                Text(if (isActive) "Disable" else "Enable")
                            }
                        }
                    }
                }
            }

            item(key = "env_heading") {
                Text("Environments (${environments.size})", style = MaterialTheme.typography.titleSmall)
            }
            if (environments.isEmpty()) {
                item(key = "env_empty") {
                    Text("No configured environments.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                item(key = "env_pills") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        environments.forEach { env ->
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = CircleShape,
                            ) {
                                Text(
                                    text = env.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "vars_heading") {
                Text("Actions Variables (${variables.size})", style = MaterialTheme.typography.titleSmall)
            }
            if (variables.isEmpty()) {
                item(key = "vars_empty") {
                    Text("No repository Actions variables.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                items(variables, key = { it.name }) { v ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(v.name, style = MonoCodeStyle, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = v.value,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { editingVar = v }, enabled = !actionBusy) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit variable", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { deletingVar = v }, enabled = !actionBusy) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete variable", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            item(key = "deps_heading") {
                Text("Recent Deployments (${deployments.size})", style = MaterialTheme.typography.titleSmall)
            }
            if (deployments.isEmpty()) {
                item(key = "deps_empty") {
                    Text("No deployments recorded.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                items(deployments, key = { it.id }) { dep ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${dep.environment} · ${dep.ref}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${dep.sha.take(7)} · @${dep.creator?.login ?: "system"} · ${dep.createdAt?.take(10).orEmpty()}",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (pendingDeploymentRunId != null && pendingDeployments.isNotEmpty()) {
                item(key = "pending_dep_heading") {
                    Text("Pending Deployment Reviews (${pendingDeployments.size})", style = MaterialTheme.typography.titleSmall)
                }
                items(pendingDeployments, key = { "pd_${it.environment.id}" }) { pd ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = pd.environment.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = { onReviewPendingDeployment(pendingDeploymentRunId, pd.environment.id, true) },
                                    enabled = !actionBusy,
                                ) { Text("Approve") }
                                TextButton(
                                    onClick = { onReviewPendingDeployment(pendingDeploymentRunId, pd.environment.id, false) },
                                    enabled = !actionBusy,
                                ) { Text("Reject") }
                            }
                        }
                    }
                }
            }

            if (caches.isNotEmpty()) {
                item(key = "caches_heading") {
                    Text("Actions Caches (${caches.size})", style = MaterialTheme.typography.titleSmall)
                }
                items(caches, key = { "cache_${it.id}" }) { c ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(c.key, style = MonoCodeStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${formatCacheSizeMb(c.sizeInBytes)} · ${c.ref}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onDeleteCache(c.id) }, enabled = !actionBusy) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete cache", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            if (runners.isNotEmpty()) {
                item(key = "runners_heading") {
                    Text("Self-Hosted Runners (${runners.size})", style = MaterialTheme.typography.titleSmall)
                }
                items(runners, key = { "runner_${it.id}" }) { r ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(r.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("${r.os} · ${r.status}", style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = if (r.busy) "Busy" else "Idle",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            item(key = "actions_secrets_panel") {
                ActionsSecretsPanel(
                    secrets = secrets,
                    onPutSecret = onPutSecret,
                    onDeleteSecret = onDeleteSecret,
                )
            }
            item(key = "actions_extras_panel") {
                ActionsExtrasPanel(
                    annotations = checkRunAnnotations,
                    pagesInfo = pagesInfo,
                    packages = ghcrPackages,
                )
            }
            item(key = "dep_vars_spacer") { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showCreateVar) {
        var name by remember { mutableStateOf("") }
        var value by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateVar = false },
            title = { Text("New Actions Variable") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name (e.g. RELEASE_CHANNEL)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text("Value") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveVariable(name, value, false)
                        showCreateVar = false
                    },
                    enabled = name.isNotBlank() && !actionBusy,
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateVar = false }) { Text("Cancel") } },
        )
    }

    editingVar?.let { v ->
        var value by remember(v.name, v.value) { mutableStateOf(v.value) }
        AlertDialog(
            onDismissRequest = { editingVar = null },
            title = { Text("Edit ${v.name}") },
            text = {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text("Value") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveVariable(v.name, value, true)
                        editingVar = null
                    },
                    enabled = !actionBusy,
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingVar = null }) { Text("Cancel") } },
        )
    }

    deletingVar?.let { v ->
        AlertDialog(
            onDismissRequest = { deletingVar = null },
            title = { Text("Delete ${v.name}?") },
            text = { Text("This permanently deletes this GitHub Actions variable.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteVariable(v.name)
                        deletingVar = null
                    },
                    enabled = !actionBusy,
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deletingVar = null }) { Text("Cancel") } },
        )
    }
}
