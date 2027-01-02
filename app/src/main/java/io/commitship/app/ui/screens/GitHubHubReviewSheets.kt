package io.commitship.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.components.ComposeMarkdownView
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.github.GitHubExtendedApi
import io.commitship.core.github.GitHubLabel
import io.commitship.core.github.GitHubMilestone
import io.commitship.core.github.GitHubReactionsSummary
import io.commitship.core.github.GitHubRepoDetail
import io.commitship.core.github.IssueCommentItem

private val REACTION_OPTIONS: List<Pair<String, String>> = listOf(
    "+1" to "\uD83D\uDC4D",
    "-1" to "\uD83D\uDC4E",
    "laugh" to "\uD83D\uDE04",
    "hooray" to "\uD83C\uDF89",
    "confused" to "\uD83D\uDE15",
    "heart" to "\u2764\uFE0F",
    "rocket" to "\uD83D\uDE80",
    "eyes" to "\uD83D\uDC40",
)

private val LABEL_COLOR_PRESETS: List<String> = listOf(
    "b2c5ff", "d73a4a", "0e8a16", "0075ca", "a2eeef", "7057ff", "e4e669", "d93f0b",
)

private fun parseLabelColor(hex: String): Color {
    val clean = GitHubExtendedApi.normalizeLabelColorHex(hex)
    val rgb = clean.toLongOrNull(16) ?: 0x6E7781L
    return Color(0xFF000000L or rgb)
}

@Composable
internal fun ReactionBar(
    reactions: GitHubReactionsSummary?,
    enabled: Boolean,
    onReact: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }
    val active = remember(reactions) {
        if (reactions == null) emptyList()
        else REACTION_OPTIONS.mapNotNull { (key, emoji) ->
            val count = reactions.countFor(key)
            if (count > 0) Triple(key, emoji, count) else null
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        active.forEach { (key, emoji, count) ->
            Surface(
                onClick = { if (enabled) onReact(key) },
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    text = "$emoji $count",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Box {
            Surface(
                onClick = { if (enabled) showPicker = true },
                color = MaterialTheme.colorScheme.surface,
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    text = "+ React",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            DropdownMenu(expanded = showPicker, onDismissRequest = { showPicker = false }) {
                REACTION_OPTIONS.forEach { (key, emoji) ->
                    DropdownMenuItem(
                        text = { Text("$emoji  $key") },
                        onClick = {
                            showPicker = false
                            onReact(key)
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun EditableCommentCard(
    comment: IssueCommentItem,
    currentUserLogin: String?,
    actionBusy: Boolean,
    onReact: (String) -> Unit,
    onEdit: (String) -> Unit,
    onDelete: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val isAuthor = !currentUserLogin.isNullOrBlank() &&
        comment.user?.login.equals(currentUserLogin, ignoreCase = true)
    var showEditDialog by remember(comment.id) { mutableStateOf(false) }
    var showDeleteDialog by remember(comment.id) { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "@${comment.user?.login ?: "unknown"}",
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isAuthor) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showEditDialog = true },
                            enabled = !actionBusy,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Edit comment",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            enabled = !actionBusy,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete comment",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            ComposeMarkdownView(markdown = comment.body, onOpenUrl = onOpenUrl, initialCharLimit = 2500)
            ReactionBar(
                reactions = comment.reactions,
                enabled = !actionBusy,
                onReact = onReact,
            )
        }
    }

    if (showEditDialog) {
        var editedBody by remember(comment.id, comment.body) { mutableStateOf(comment.body) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Comment") },
            text = {
                OutlinedTextField(
                    value = editedBody,
                    onValueChange = { editedBody = it },
                    label = { Text("Comment body") },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEdit(editedBody)
                        showEditDialog = false
                    },
                    enabled = editedBody.isNotBlank() && !actionBusy,
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Comment?") },
            text = { Text("This permanently deletes your comment on GitHub.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDelete()
                    },
                    enabled = !actionBusy,
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
internal fun MilestonePickerChip(
    currentMilestone: GitHubMilestone?,
    availableMilestones: List<GitHubMilestone>,
    enabled: Boolean,
    onSelectMilestone: (Int?) -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { showPicker = true },
            enabled = enabled,
            leadingIcon = {
                Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            label = {
                Text(
                    text = currentMilestone?.title ?: "Set Milestone",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        )
        DropdownMenu(expanded = showPicker, onDismissRequest = { showPicker = false }) {
            if (currentMilestone != null) {
                DropdownMenuItem(
                    text = { Text("Clear milestone") },
                    onClick = {
                        showPicker = false
                        onSelectMilestone(null)
                    },
                )
            }
            if (availableMilestones.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("No milestones yet") },
                    enabled = false,
                    onClick = { showPicker = false },
                )
            } else {
                availableMilestones.forEach { ms ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "${ms.title} (${ms.closedIssues}/${ms.totalIssues})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        onClick = {
                            showPicker = false
                            onSelectMilestone(ms.number)
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MilestonesManagerSheet(
    milestones: List<GitHubMilestone>,
    loading: Boolean,
    actionBusy: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onCreateMilestone: (title: String, description: String, dueOn: String) -> Unit,
    onToggleState: (milestoneNumber: Int, targetState: String) -> Unit,
    onDeleteMilestone: (milestoneNumber: Int) -> Unit,
) {
    val diffColors = LocalDiffColors.current
    var filterState by remember { mutableStateOf("open") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<GitHubMilestone?>(null) }

    val visible = remember(milestones, filterState) {
        if (filterState == "all") milestones else milestones.filter { it.state == filterState }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "milestones_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Milestones", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onRefresh, enabled = !loading) { Text("Refresh") }
                        FilledTonalButton(onClick = { showCreateDialog = true }, enabled = !actionBusy) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New")
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("open", "closed", "all").forEach { st ->
                        FilterChip(
                            selected = filterState == st,
                            onClick = { filterState = st },
                            label = { Text(st.replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
            }

            if (loading) {
                item(key = "milestones_loading") {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            if (visible.isEmpty() && !loading) {
                item(key = "milestones_empty") {
                    Text(
                        text = "No $filterState milestones found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            items(visible, key = { it.number }) { ms ->
                val isOpen = ms.state == "open"
                val pct = (ms.completionProgress * 100f).toInt()
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = ms.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = if (isOpen) diffColors.ciPassBg else diffColors.ciFailBg,
                                shape = CircleShape,
                            ) {
                                Text(
                                    text = if (isOpen) "Open" else "Closed",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isOpen) diffColors.ciPass else diffColors.ciFail,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        val msDesc = ms.description
                        if (!msDesc.isNullOrBlank()) {
                            Text(
                                text = msDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { ms.completionProgress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val dueText = ms.dueOn?.take(10)?.let { " · Due $it" }.orEmpty()
                        Text(
                            text = "$pct% complete · ${ms.openIssues} open · ${ms.closedIssues} closed$dueText",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onToggleState(ms.number, if (isOpen) "closed" else "open") },
                                enabled = !actionBusy,
                            ) {
                                Text(if (isOpen) "Close" else "Reopen")
                            }
                            TextButton(
                                onClick = { pendingDelete = ms },
                                enabled = !actionBusy,
                            ) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
            item(key = "milestones_bottom_spacer") { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showCreateDialog) {
        var title by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var dueOn by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Milestone") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title (e.g. v2.8.0)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = dueOn,
                        onValueChange = { dueOn = it },
                        label = { Text("Due date (YYYY-MM-DD, optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description (optional)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateMilestone(title, description, dueOn)
                        showCreateDialog = false
                    },
                    enabled = title.isNotBlank() && !actionBusy,
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            },
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Milestone '${target.title}'?") },
            text = { Text("This removes the milestone from GitHub without deleting its issues.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMilestone(target.number)
                        pendingDelete = null
                    },
                    enabled = !actionBusy,
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LabelsManagerSheet(
    labels: List<GitHubLabel>,
    actionBusy: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onCreateLabel: (name: String, color: String, description: String) -> Unit,
    onUpdateLabel: (currentName: String, newName: String, color: String, description: String) -> Unit,
    onDeleteLabel: (name: String) -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingLabel by remember { mutableStateOf<GitHubLabel?>(null) }
    var pendingDelete by remember { mutableStateOf<GitHubLabel?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "labels_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Labels (${labels.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onRefresh) { Text("Refresh") }
                        FilledTonalButton(onClick = { showCreateDialog = true }, enabled = !actionBusy) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New")
                        }
                    }
                }
            }

            if (labels.isEmpty()) {
                item(key = "labels_empty") {
                    Text(
                        text = "No repository labels found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            items(labels, key = { it.name }) { lbl ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(parseLabelColor(lbl.color)),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = lbl.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val lblDesc = lbl.description
                            if (!lblDesc.isNullOrBlank()) {
                                Text(
                                    text = lblDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "#${GitHubExtendedApi.normalizeLabelColorHex(lbl.color)}",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { editingLabel = lbl },
                            enabled = !actionBusy,
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit label", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { pendingDelete = lbl },
                            enabled = !actionBusy,
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete label",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
            item(key = "labels_bottom_spacer") { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showCreateDialog) {
        LabelEditorDialog(
            title = "New Label",
            initialName = "",
            initialColor = "b2c5ff",
            initialDescription = "",
            confirmLabel = "Create",
            actionBusy = actionBusy,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, color, desc ->
                onCreateLabel(name, color, desc)
                showCreateDialog = false
            },
        )
    }

    editingLabel?.let { lbl ->
        LabelEditorDialog(
            title = "Edit Label",
            initialName = lbl.name,
            initialColor = lbl.color,
            initialDescription = lbl.description.orEmpty(),
            confirmLabel = "Save",
            actionBusy = actionBusy,
            onDismiss = { editingLabel = null },
            onConfirm = { newName, color, desc ->
                onUpdateLabel(lbl.name, newName, color, desc)
                editingLabel = null
            },
        )
    }

    pendingDelete?.let { lbl ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Label '${lbl.name}'?") },
            text = { Text("This permanently deletes the label from this repository.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteLabel(lbl.name)
                        pendingDelete = null
                    },
                    enabled = !actionBusy,
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun LabelEditorDialog(
    title: String,
    initialName: String,
    initialColor: String,
    initialDescription: String,
    confirmLabel: String,
    actionBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, color: String, description: String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var colorHex by remember(initialColor) { mutableStateOf(GitHubExtendedApi.normalizeLabelColorHex(initialColor)) }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Label name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = colorHex,
                    onValueChange = { colorHex = it },
                    label = { Text("Hex color (6 chars, e.g. b2c5ff)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LABEL_COLOR_PRESETS.forEach { preset ->
                        val selected = GitHubExtendedApi.normalizeLabelColorHex(colorHex) == preset
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(parseLabelColor(preset))
                                .clickable { colorHex = preset }
                                .let { m ->
                                    if (selected) m.padding(2.dp) else m
                                },
                        )
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, colorHex, description) },
                enabled = name.isNotBlank() && !actionBusy,
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
internal fun SyncForkBanner(
    detail: GitHubRepoDetail?,
    selectedBranch: String,
    actionBusy: Boolean,
    onSyncFork: (branch: String) -> Unit,
) {
    if (detail == null || !detail.fork) return
    val upstream = detail.parent?.fullName?.takeIf { it.isNotBlank() } ?: "upstream repository"
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Forked Repository",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Upstream: $upstream ($selectedBranch)",
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(
                onClick = { onSyncFork(selectedBranch) },
                enabled = !actionBusy,
            ) {
                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Sync Fork", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
