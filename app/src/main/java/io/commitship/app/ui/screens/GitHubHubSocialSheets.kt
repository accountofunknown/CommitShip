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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.github.BranchProtectionInfo
import io.commitship.core.github.CodespaceItem
import io.commitship.core.github.SocialUserItem
import io.commitship.core.github.UserGpgKeyItem
import io.commitship.core.github.UserSshKeyItem
import io.commitship.app.os.QueuedOfflineDraft
import io.commitship.core.github.ContributionCalendarSummary
import io.commitship.core.github.GitHubOrgItem
import io.commitship.core.github.UserActivityEventItem
import io.commitship.core.github.UserEmailItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SocialProfileSheet(
    currentUserLogin: String?,
    followers: List<SocialUserItem>,
    following: List<SocialUserItem>,
    sshKeys: List<UserSshKeyItem> = emptyList(),
    gpgKeys: List<UserGpgKeyItem> = emptyList(),
    codespaces: List<CodespaceItem> = emptyList(),
    blockedUsers: List<SocialUserItem> = emptyList(),
    contributions: ContributionCalendarSummary = ContributionCalendarSummary(),
    organizations: List<GitHubOrgItem> = emptyList(),
    activityFeed: List<UserActivityEventItem> = emptyList(),
    emails: List<UserEmailItem> = emptyList(),
    offlineDrafts: List<QueuedOfflineDraft> = emptyList(),
    cacheSizeKb: Int = 1,
    poll15mEnabled: Boolean = false,
    onTogglePoll15m: (Boolean) -> Unit = {},
    onClearOfflineDrafts: () -> Unit = {},
    onSyncWidget: () -> Unit = {},
    onExportCodespaceBranch: (String) -> Unit = {},
    checkedTarget: String?,
    checkedFollowing: Boolean?,
    loading: Boolean,
    actionBusy: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onLookupUser: (String) -> Unit,
    onToggleFollow: (username: String, currentlyFollowing: Boolean) -> Unit,
    onUpdateProfile: (name: String, bio: String, company: String, location: String, blog: String) -> Unit = { _, _, _, _, _ -> },
    onToggleCodespace: (name: String, start: Boolean) -> Unit = { _, _ -> },
    onToggleBlockUser: (username: String, block: Boolean) -> Unit = { _, _ -> },
    onChangeUserStatus: (emoji: String, message: String, busy: Boolean) -> Unit = { _, _, _ -> },
    onOpenUrl: (String) -> Unit,
) {
    var activeTab by remember { mutableStateOf("following") }
    var lookupInput by remember { mutableStateOf("") }
    var blockInput by remember { mutableStateOf("") }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showStatusDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "social_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Account, Social & Cloud", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (!currentUserLogin.isNullOrBlank()) {
                            Text("@$currentUserLogin", style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { showStatusDialog = true }, enabled = !actionBusy) { Text("Status") }
                        TextButton(onClick = { showEditProfileDialog = true }, enabled = !actionBusy) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Profile")
                        }
                        TextButton(onClick = onRefresh, enabled = !loading) { Text("Refresh") }
                    }
                }
            }

            if (loading) {
                item(key = "social_loading") { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            item(key = "social_tabs") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = activeTab == "following",
                        onClick = { activeTab = "following" },
                        label = { Text("Following (${following.size})") },
                    )
                    FilterChip(
                        selected = activeTab == "followers",
                        onClick = { activeTab = "followers" },
                        label = { Text("Followers (${followers.size})") },
                    )
                    FilterChip(
                        selected = activeTab == "keys",
                        onClick = { activeTab = "keys" },
                        label = { Text("Keys (${sshKeys.size + gpgKeys.size})") },
                    )
                    FilterChip(
                        selected = activeTab == "spaces",
                        onClick = { activeTab = "spaces" },
                        label = { Text("Codespaces (${codespaces.size})") },
                    )
                    FilterChip(
                        selected = activeTab == "blocked",
                        onClick = { activeTab = "blocked" },
                        label = { Text("Blocked (${blockedUsers.size})") },
                    )
                }
            }

            if (activeTab == "following" || activeTab == "followers") {
                item(key = "social_lookup") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = lookupInput,
                            onValueChange = { lookupInput = it },
                            label = { Text("Follow / check @username") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalButton(
                            onClick = { onLookupUser(lookupInput) },
                            enabled = lookupInput.isNotBlank() && !loading,
                        ) { Text("Check") }
                    }
                }

                if (!checkedTarget.isNullOrBlank() && checkedFollowing != null) {
                    item(key = "social_lookup_result") {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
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
                                Text(
                                    text = "@$checkedTarget",
                                    style = MonoCodeStyle,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedButton(
                                    onClick = { onToggleFollow(checkedTarget, checkedFollowing) },
                                    enabled = !actionBusy,
                                ) {
                                    Icon(
                                        if (checkedFollowing) Icons.Default.PersonRemove else Icons.Default.PersonAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (checkedFollowing) "Unfollow" else "Follow")
                                }
                            }
                        }
                    }
                }

                val activeList = if (activeTab == "followers") followers else following
                if (activeList.isEmpty() && !loading) {
                    item(key = "social_empty") {
                        Text(
                            text = if (activeTab == "followers") "No followers yet." else "Not following anyone yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                items(activeList, key = { "${activeTab}_${it.login}" }) { user ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = user.htmlUrl.isNotBlank()) { onOpenUrl(user.htmlUrl) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "@${user.login}",
                                style = MonoCodeStyle,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (activeTab == "following") {
                                TextButton(
                                    onClick = { onToggleFollow(user.login, true) },
                                    enabled = !actionBusy,
                                ) { Text("Unfollow") }
                            } else if (user.htmlUrl.isNotBlank()) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open profile", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            } else if (activeTab == "keys") {
                item(key = "ssh_heading") {
                    Text("SSH Keys (${sshKeys.size})", style = MaterialTheme.typography.titleSmall)
                }
                if (sshKeys.isEmpty()) {
                    item(key = "ssh_empty") {
                        Text("No SSH keys visible for this token.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    items(sshKeys, key = { "ssh_${it.id}" }) { k ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(k.title.ifBlank { "SSH Key #${k.id}" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(k.key.take(44) + "...", style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                item(key = "gpg_heading") {
                    Text("GPG Keys (${gpgKeys.size})", style = MaterialTheme.typography.titleSmall)
                }
                if (gpgKeys.isEmpty()) {
                    item(key = "gpg_empty") {
                        Text("No GPG keys visible for this token.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    items(gpgKeys, key = { "gpg_${it.id}" }) { k ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(k.name?.ifBlank { null } ?: "GPG Key", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("Key ID: ${k.keyId}", style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            } else if (activeTab == "spaces") {
                if (codespaces.isEmpty() && !loading) {
                    item(key = "cs_empty") {
                        Text(
                            text = "No Codespaces found (or token lacks codespace scope).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(codespaces, key = { "cs_${it.name}" }) { cs ->
                        val isRunning = cs.state.equals("Available", ignoreCase = true)
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = cs.displayName?.ifBlank { null } ?: cs.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${cs.repository?.fullName.orEmpty()} · ${cs.state} · ${cs.machine?.displayName.orEmpty()}".trim(' ', '·'),
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = { onToggleCodespace(cs.name, !isRunning) },
                                        enabled = !actionBusy,
                                    ) { Text(if (isRunning) "Stop" else "Start") }
                                    if (cs.webUrl.isNotBlank()) {
                                        OutlinedButton(onClick = { onOpenUrl(cs.webUrl) }) {
                                            Text("Open Web")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                item(key = "block_input_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = blockInput,
                            onValueChange = { blockInput = it },
                            label = { Text("Block @username") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalButton(
                            onClick = {
                                onToggleBlockUser(blockInput, true)
                                blockInput = ""
                            },
                            enabled = blockInput.isNotBlank() && !actionBusy,
                        ) { Text("Block") }
                    }
                }
                if (blockedUsers.isEmpty() && !loading) {
                    item(key = "blk_empty") {
                        Text(
                            text = "No blocked users.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(blockedUsers, key = { "blk_${it.login}" }) { user ->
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
                                Text(
                                    text = "@${user.login}",
                                    style = MonoCodeStyle,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { onToggleBlockUser(user.login, false) },
                                    enabled = !actionBusy,
                                ) { Text("Unblock") }
                            }
                        }
                    }
                }
            }

            item(key = "account_overview_extras_panel") {
                AccountOverviewExtrasPanel(
                    contributions = contributions,
                    organizations = organizations,
                    activityFeed = activityFeed,
                    emails = emails,
                    offlineDrafts = offlineDrafts,
                    cacheSizeKb = cacheSizeKb,
                    poll15mEnabled = poll15mEnabled,
                    onTogglePoll15m = onTogglePoll15m,
                    onClearOfflineDrafts = onClearOfflineDrafts,
                    onSyncWidget = onSyncWidget,
                )
            }
            item(key = "social_spacer") { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showEditProfileDialog) {
        var name by remember { mutableStateOf("") }
        var bio by remember { mutableStateOf("") }
        var company by remember { mutableStateOf("") }
        var location by remember { mutableStateOf("") }
        var blog by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            title = { Text("Edit GitHub Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Bio") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text("Company") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Location") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = blog, onValueChange = { blog = it }, label = { Text("Website / Blog") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateProfile(name, bio, company, location, blog)
                        showEditProfileDialog = false
                    },
                    enabled = !actionBusy,
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditProfileDialog = false }) { Text("Cancel") } },
        )
    }

    if (showStatusDialog) {
        var emoji by remember { mutableStateOf(":rocket:") }
        var message by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showStatusDialog = false },
            title = { Text("Set GitHub Status") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = emoji,
                        onValueChange = { emoji = it },
                        label = { Text("Emoji shortcode (e.g. :rocket:)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text("Status message") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Busy / limited availability")
                        Switch(checked = busy, onCheckedChange = { busy = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onChangeUserStatus(emoji, message, busy)
                        showStatusDialog = false
                    },
                    enabled = !actionBusy,
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showStatusDialog = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BranchProtectionSheet(
    branchName: String,
    info: BranchProtectionInfo?,
    message: String?,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Branch Protection: $branchName", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (!message.isNullOrBlank()) {
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (info != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Enforce for admins: ${if (info.enforceAdmins?.enabled == true) "Yes" else "No"}",
                            style = MonoCodeStyle,
                        )
                        Text(
                            text = "Allow force pushes: ${if (info.allowForcePushes?.enabled == true) "Yes" else "Blocked"}",
                            style = MonoCodeStyle,
                        )
                        Text(
                            text = "Allow deletions: ${if (info.allowDeletions?.enabled == true) "Yes" else "Blocked"}",
                            style = MonoCodeStyle,
                        )
                        info.requiredPullRequestReviews?.let { rev ->
                            Text(
                                text = "Required approvals: ${rev.requiredApprovingReviewCount} · Dismiss stale: ${rev.dismissStaleReviews} · Code owners: ${rev.requireCodeOwnerReviews}",
                                style = MonoCodeStyle,
                            )
                        }
                        info.requiredStatusChecks?.let { chk ->
                            val checksList = chk.contexts.ifEmpty { listOf("none") }.joinToString(", ")
                            Text(
                                text = "Status checks (strict=${chk.strict}): $checksList",
                                style = MonoCodeStyle,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
