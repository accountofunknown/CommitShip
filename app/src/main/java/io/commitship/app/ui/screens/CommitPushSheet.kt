package io.commitship.app.ui.screens

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.git.ChangeType
import io.commitship.core.github.AtomicCommitOutcome
import io.commitship.core.github.CommitStage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommitPushSheet(
    uiState: CommitShipUiState,
    onDismiss: () -> Unit,
    onPush: (title: String, body: String, createNewBranch: Boolean, newBranchName: String, openPr: Boolean) -> Unit,
    onRefreshTree: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onWatchCi: () -> Unit,
) {
    val sheet = uiState.commitSheet
    val selectedItems = remember(uiState.diffResult) {
        uiState.diffResult?.items?.filter {
            it.included && it.changeType != ChangeType.UNCHANGED
        }.orEmpty()
    }

    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var createNewBranch by rememberSaveable { mutableStateOf(false) }
    var newBranchName by rememberSaveable { mutableStateOf("commitship/update") }
    var openPr by rememberSaveable { mutableStateOf(true) }
    val deletedCount = remember(selectedItems) { selectedItems.count { it.changeType == ChangeType.DELETED } }
    var confirmDeletions by remember(deletedCount) { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (val outcome = sheet.outcome) {
                is AtomicCommitOutcome.Success -> {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Atomic Commit Pushed",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Text(
                                text = "Branch: ${outcome.targetBranch} · SHA: ${outcome.commitSha.take(10)}",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = "Uploaded ${outcome.uploadedBlobCount} changed blob(s) as 1 atomic commit.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            outcome.pullRequestWarning?.let { warning ->
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = MaterialTheme.shapes.small,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = "PR creation warning",
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = warning,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { onOpenUrl(outcome.pullRequestUrl ?: outcome.commitUrl) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (outcome.pullRequestUrl != null) "View PR #${outcome.pullRequestNumber}" else "View on GitHub")
                                }
                                Button(
                                    onClick = onWatchCi,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Watch CI Run")
                                }
                            }
                        }
                    }
                }

                is AtomicCommitOutcome.Conflict -> {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Conflict Guard Stopped Push",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                            Text(
                                text = "Remote HEAD moved from ${outcome.expectedHeadSha.take(7)} to ${outcome.actualHeadSha.take(7)}. Force-push is disabled by default.",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            FilledTonalButton(
                                onClick = onRefreshTree,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Refresh Remote Tree & Re-diff")
                            }
                        }
                    }
                }

                null -> {
                    Text(
                        text = "Atomic Commit & Push",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "${selectedItems.size} file change(s) -> ${uiState.selectedRepo?.fullName} (${uiState.selectedBranch})",
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (sheet.running) {
                        StageProgressPanel(stage = sheet.stage)
                    } else {
                        sheet.error?.let { err ->
                            Text(
                                text = err,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Commit title (required)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = body,
                            onValueChange = { body = it },
                            label = { Text("Commit description (optional)") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Push to new branch instead of ${uiState.selectedBranch}")
                            Switch(
                                checked = createNewBranch,
                                onCheckedChange = { createNewBranch = it },
                            )
                        }

                        if (createNewBranch) {
                            OutlinedTextField(
                                value = newBranchName,
                                onValueChange = { newBranchName = it },
                                label = { Text("New branch name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Open Pull Request automatically")
                                Switch(checked = openPr, onCheckedChange = { openPr = it })
                            }
                        }

                        if (deletedCount > 0) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = confirmDeletions,
                                        onCheckedChange = { confirmDeletions = it },
                                    )
                                    Text(
                                        text = "I confirm deleting $deletedCount file(s) from ${if (createNewBranch) newBranchName else uiState.selectedBranch}.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                onPush(title, body, createNewBranch, newBranchName, openPr)
                            },
                            enabled = title.isNotBlank() &&
                                (!createNewBranch || newBranchName.isNotBlank()) &&
                                (deletedCount == 0 || confirmDeletions),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (createNewBranch && openPr) "Push Branch & Open PR" else "Push Atomic Commit")
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun StageProgressPanel(stage: CommitStage?) {
    val label = when (stage) {
        CommitStage.CheckingHead -> "Checking remote HEAD (Conflict Guard)..."
        is CommitStage.UploadingBlobs -> "Uploading blobs (${stage.completed}/${stage.total})..."
        CommitStage.BuildingTree -> "Building Git tree..."
        CommitStage.CreatingCommit -> "Creating atomic commit..."
        CommitStage.UpdatingBranch -> "Updating branch reference..."
        CommitStage.OpeningPullRequest -> "Opening Pull Request..."
        null -> "Preparing..."
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = label, style = MonoCodeStyle)
        if (stage is CommitStage.UploadingBlobs && stage.total > 0) {
            LinearProgressIndicator(
                progress = { stage.completed.toFloat() / stage.total.toFloat() },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}
