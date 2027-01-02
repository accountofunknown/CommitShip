package io.commitship.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.ViewKanban
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import io.commitship.app.security.BiometricAuthHelper
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.components.StitchSearchBar
import io.commitship.app.ui.GitHubHubState
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.github.DiscussionItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DiscussionsPane(
    hubState: GitHubHubState,
    onRefresh: () -> Unit = {},
    onLoadCategories: () -> Unit = {},
    onCreateDiscussion: (categoryId: String, title: String, body: String) -> Unit = { _, _, _ -> },
    onReplyDiscussion: (discussionId: String, body: String) -> Unit = { _, _ -> },
    onUpvoteDiscussion: (discussionId: String) -> Unit = {},
    onLockDiscussion: (discussionId: String, lock: Boolean) -> Unit = { _, _ -> },
    onCloseDiscussion: (discussionId: String) -> Unit = {},
    onPinDiscussion: (discussionId: String) -> Unit = {},
    onDeleteDiscussion: (discussionId: String) -> Unit = {},
    onOpenUrl: (String) -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var replyTarget by remember { mutableStateOf<DiscussionItem?>(null) }

    PullToRefreshBox(
        isRefreshing = hubState.loading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "disc_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                FilledTonalButton(
                    onClick = {
                        onLoadCategories()
                        showCreateDialog = true
                    },
                    enabled = !hubState.actionBusy,
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Discussion")
                }
            }
        }
        hubState.discussionsMessage?.let { msg ->
            item {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(hubState.discussions, key = { it.number }) { disc ->
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { if (disc.url.isNotBlank()) onOpenUrl(disc.url) },
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "#${disc.number} ${disc.title}",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (disc.categoryName.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    text = disc.categoryName,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    if (disc.bodyText.isNotBlank()) {
                        Text(
                            text = disc.bodyText,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "@${disc.authorLogin} · ${disc.commentCount} comment(s)",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (disc.id.isNotBlank()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                TextButton(
                                    onClick = { onUpvoteDiscussion(disc.id) },
                                    enabled = !hubState.actionBusy,
                                ) { Text("▲ Upvote") }
                                TextButton(
                                    onClick = { onLockDiscussion(disc.id, true) },
                                    enabled = !hubState.actionBusy,
                                ) { Text("Lock") }
                                TextButton(
                                    onClick = { onCloseDiscussion(disc.id) },
                                    enabled = !hubState.actionBusy,
                                ) { Text("Close") }
                                TextButton(
                                    onClick = { replyTarget = disc },
                                    enabled = !hubState.actionBusy,
                                ) { Text("Reply") }
                                TextButton(
                                    onClick = { onPinDiscussion(disc.id) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                ) { Text("Pin") }
                                TextButton(
                                    onClick = { onDeleteDiscussion(disc.id) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                ) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (showCreateDialog) {
        var selectedCatId by remember(hubState.discussionCategories) {
            mutableStateOf(hubState.discussionCategories.firstOrNull()?.id.orEmpty())
        }
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Discussion") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hubState.discussionCategories.isEmpty()) {
                        Text(
                            text = "Loading categories (ensure Discussions are enabled on this repo)...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            hubState.discussionCategories.forEach { cat ->
                                FilterChip(
                                    selected = selectedCatId == cat.id,
                                    onClick = { selectedCatId = cat.id },
                                    label = { Text(cat.name) },
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Body") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateDiscussion(selectedCatId, title, body)
                        showCreateDialog = false
                    },
                    enabled = selectedCatId.isNotBlank() && title.isNotBlank() && body.isNotBlank() && !hubState.actionBusy,
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } },
        )
    }

    replyTarget?.let { disc ->
        var replyBody by remember(disc.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { replyTarget = null },
            title = { Text("Reply to #${disc.number}") },
            text = {
                OutlinedTextField(
                    value = replyBody,
                    onValueChange = { replyBody = it },
                    label = { Text("Your reply") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReplyDiscussion(disc.id, replyBody)
                        replyTarget = null
                    },
                    enabled = replyBody.isNotBlank() && !hubState.actionBusy,
                ) { Text("Post Reply") }
            },
            dismissButton = { TextButton(onClick = { replyTarget = null }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun CodeSearchPane(
    hubState: GitHubHubState,
    onSearch: (String) -> Unit,
    onSearchCommitsAndTopics: (String) -> Unit = {},
    onOpenFileInEditor: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    var query by remember(hubState.codeSearchQuery) { mutableStateOf(hubState.codeSearchQuery) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StitchSearchBar(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = "Search code in repository...",
                    onSearch = { if (query.isNotBlank() && !hubState.codeSearchLoading) onSearch(query) },
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = { onSearch(query); onSearchCommitsAndTopics(query) },
                    enabled = query.isNotBlank() && !hubState.codeSearchLoading,
                    modifier = Modifier.height(44.dp),
                ) {
                    Text("Find", maxLines = 1, softWrap = false)
                }
            }
        }
        if (hubState.codeSearchLoading) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }
        hubState.codeSearchError?.let { err ->
            item {
                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        if (!hubState.codeSearchLoading && hubState.codeSearchQuery.isNotBlank() && hubState.codeSearchResults.isEmpty() && hubState.codeSearchError == null) {
            item {
                Text("No matching files found.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (hubState.codeSearchResults.isNotEmpty()) {
            item {
                Text(
                    "Showing ${hubState.codeSearchResults.size} of ${hubState.codeSearchTotal} match(es) — tap to open in Editor",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(hubState.codeSearchResults, key = { "${it.path}:${it.sha}" }) { item ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenFileInEditor(item.path) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.path, style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        if (item.htmlUrl.isNotBlank()) {
                            IconButton(onClick = { onOpenUrl(item.htmlUrl) }) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open on GitHub", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
