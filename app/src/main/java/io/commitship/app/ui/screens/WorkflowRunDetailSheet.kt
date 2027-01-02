package io.commitship.app.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Pending
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.WorkflowRunInspectorState
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkflowRunDetailSheet(
    inspector: WorkflowRunInspectorState,
    onDismiss: () -> Unit,
    onRerun: (Long) -> Unit,
    onRerunFailed: (Long) -> Unit = {},
    onCancel: (Long) -> Unit,
    onOpenUrl: (String) -> Unit,
    rawJobLogLoading: Boolean = false,
    rawJobLogText: String? = null,
    jobStepSummary: String? = null,
    lastArtifactSummary: String? = null,
    onDownloadRawJobLog: (jobId: Long) -> Unit = {},
    onInspectArtifactZip: (artifactId: Long, name: String) -> Unit = { _, _ -> },
) {
    val diffColors = LocalDiffColors.current
    val run = inspector.run
    val isActive = run.status == "in_progress" || run.status == "queued"

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = run.displayTitle?.ifBlank { null } ?: run.name?.ifBlank { null } ?: "Workflow Run #${run.runNumber}",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "#${run.runNumber} · ${run.headBranch.orEmpty()} · ${run.status} / ${run.conclusion ?: "running"}",
                style = MonoCodeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isActive) {
                    Button(
                        onClick = { onCancel(run.id) },
                        enabled = !inspector.actionBusy,
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cancel")
                    }
                } else {
                    FilledTonalButton(
                        onClick = { onRerun(run.id) },
                        enabled = !inspector.actionBusy,
                    ) {
                        Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Re-run all")
                    }
                    if (run.conclusion != "success") {
                        OutlinedButton(
                            onClick = { onRerunFailed(run.id) },
                            enabled = !inspector.actionBusy,
                        ) {
                            Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Re-run failed")
                        }
                    }
                }
                if (run.htmlUrl.isNotBlank()) {
                    OutlinedButton(onClick = { onOpenUrl(run.htmlUrl) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open on GitHub")
                    }
                }
            }

            if (inspector.loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (inspector.artifacts.isNotEmpty()) {
                        item {
                            Text("Artifacts (${inspector.artifacts.size})", style = MaterialTheme.typography.titleSmall)
                        }
                        items(inspector.artifacts, key = { it.id }) { art ->
                            val canOpenArtifact = !art.expired && run.htmlUrl.isNotBlank()
                            Card(
                                onClick = {
                                    if (canOpenArtifact) {
                                        onOpenUrl("${run.htmlUrl}#artifacts")
                                    }
                                },
                                enabled = canOpenArtifact,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = art.name,
                                        style = MonoCodeStyle,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    TextButton(onClick = { onInspectArtifactZip(art.id, art.name) }) {
                                        Text("Inspect ZIP")
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (art.expired) "Expired" else formatArtifactSize(art.sizeInBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (canOpenArtifact) {
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = "Open artifacts on GitHub",
                                            modifier = Modifier.size(15.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text("Jobs (${inspector.jobs.size})", style = MaterialTheme.typography.titleSmall)
                    }
                    if (!lastArtifactSummary.isNullOrBlank()) {
                    item(key = "artifact_zip_summary") {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                            Text(lastArtifactSummary, style = MonoCodeStyle, modifier = Modifier.padding(10.dp))
                        }
                    }
                }
                if (!jobStepSummary.isNullOrBlank()) {
                item(key = "job_step_summary") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Step Summary", style = MaterialTheme.typography.titleSmall)
                            Text(jobStepSummary, style = MonoCodeStyle)
                        }
                    }
                }
            }
            if (rawJobLogLoading || !rawJobLogText.isNullOrBlank()) {
                    item(key = "raw_job_log_panel") {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(Modifier.padding(10.dp)) {
                                Text("Raw Job Log", style = MaterialTheme.typography.labelMedium)
                                if (rawJobLogLoading) {
                                    Text("Downloading raw log...", style = MaterialTheme.typography.bodySmall)
                                } else {
                                    Text(rawJobLogText.orEmpty().takeLast(3000), style = MonoCodeStyle)
                                }
                            }
                        }
                    }
                }
                items(inspector.jobs, key = { it.id }) { job ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${job.name} (${job.conclusion ?: job.status})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    TextButton(onClick = { onDownloadRawJobLog(job.id) }) {
                                        Text("Raw Log")
                                    }
                                    if (job.htmlUrl.isNotBlank()) {
                                        IconButton(
                                            onClick = { onOpenUrl(job.htmlUrl) },
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = "Open job logs on GitHub",
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                                job.steps.forEach { step ->
                                    val (icon, tint) = when (step.conclusion) {
                                        "success" -> Icons.Default.CheckCircle to diffColors.addedFg
                                        "failure", "timed_out" -> Icons.Default.Cancel to diffColors.deletedFg
                                        else -> Icons.Default.Pending to MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "${step.number}. ${step.name}",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatArtifactSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "%.2f MB".format(bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
