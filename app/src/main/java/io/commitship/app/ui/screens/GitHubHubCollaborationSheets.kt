package io.commitship.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.github.BlameRangeItem
import io.commitship.core.github.CommitListItem
import io.commitship.core.github.ProjectV2Item
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProjectsV2Sheet(
    projects: List<ProjectV2Item>,
    loading: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onAddDraftItem: (projectId: String, title: String) -> Unit = { _, _ -> },
) {
    var viewMode by remember { mutableStateOf("Board") }
    var draftProjectId by remember { mutableStateOf<String?>(null) }
    var draftTitle by remember { mutableStateOf("") }
    val diffColors = LocalDiffColors.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "proj_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Projects v2 (${projects.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onRefresh, enabled = !loading) { Text("Refresh") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Board", "Table", "Roadmap").forEach { mode ->
                        FilterChip(
                            selected = viewMode == mode,
                            onClick = { viewMode = mode },
                            label = { Text(mode) },
                        )
                    }
                    projects.firstOrNull()?.let { firstProj ->
                        TextButton(onClick = { draftTitle = ""; draftProjectId = firstProj.id }) {
                            Text("+ Draft")
                        }
                    }
                }
            }
            if (loading) {
                item(key = "proj_loading") { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }
            if (projects.isEmpty() && !loading) {
                item(key = "proj_empty") {
                    Text(
                        text = "No Projects v2 boards linked to this repository (or token lacks read:project scope).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(projects, key = { it.id }) { proj ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = proj.url.isNotBlank()) { onOpenUrl(proj.url) },
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "#${proj.number} ${proj.title}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Surface(
                                color = if (!proj.closed) diffColors.ciPassBg else diffColors.ciFailBg,
                                shape = CircleShape,
                            ) {
                                Text(
                                    text = if (!proj.closed) "Open" else "Closed",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (!proj.closed) diffColors.ciPass else diffColors.ciFail,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        if (proj.shortDescription.isNotBlank()) {
                            Text(
                                text = proj.shortDescription,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "${proj.totalItems} item(s)",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item(key = "proj_spacer") { Spacer(Modifier.height(20.dp)) }
        }
    }

    val activeDraftProj = draftProjectId
    if (activeDraftProj != null) {
        AlertDialog(
            onDismissRequest = { draftProjectId = null },
            title = { Text("Add Project Draft Item") },
            text = {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    label = { Text("Draft title") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    onAddDraftItem(activeDraftProj, draftTitle)
                    draftProjectId = null
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { draftProjectId = null }) { Text("Cancel") } },
        )
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FileHistoryBlameSheet(
    initialPath: String,
    commits: List<CommitListItem>,
    blameRanges: List<BlameRangeItem>,
    loading: Boolean,
    onDismiss: () -> Unit,
    onLoadPath: (String) -> Unit,
    onInspectCommit: (String) -> Unit,
) {
    var pathInput by remember(initialPath) { mutableStateOf(initialPath) }
    var activeTab by remember { mutableStateOf("history") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "fh_header") {
                Text("File History & Git Blame", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = pathInput,
                        onValueChange = { pathInput = it },
                        label = { Text("Repository file path (e.g. README.md)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = { onLoadPath(pathInput) },
                        enabled = pathInput.isNotBlank() && !loading,
                    ) { Text("Load") }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activeTab == "history",
                        onClick = { activeTab = "history" },
                        label = { Text("History (${commits.size})") },
                    )
                    FilterChip(
                        selected = activeTab == "blame",
                        onClick = { activeTab = "blame" },
                        label = { Text("Blame (${blameRanges.size})") },
                    )
                }
            }

            if (loading) {
                item(key = "fh_loading") { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            if (activeTab == "history") {
                if (commits.isEmpty() && !loading) {
                    item(key = "fh_empty") {
                        Text(
                            text = "Enter a file path and tap Load to inspect commit history.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(commits, key = { it.sha }) { c ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onInspectCommit(c.sha) },
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = c.commit.message.lineSequence().firstOrNull().orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${c.sha.take(7)} · ${c.commit.author?.name ?: "unknown"}",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                if (blameRanges.isEmpty() && !loading) {
                    item(key = "blame_empty") {
                        Text(
                            text = "No blame ranges loaded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(blameRanges, key = { "${it.startingLine}_${it.endingLine}_${it.shortOid}" }) { r ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = r.commitOid.isNotBlank()) { onInspectCommit(r.commitOid) },
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "L${r.startingLine}–${r.endingLine} · ${r.shortOid} · ${r.authorName}",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = r.headline,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            item(key = "fh_spacer") { Spacer(Modifier.height(20.dp)) }
        }
    }
}
