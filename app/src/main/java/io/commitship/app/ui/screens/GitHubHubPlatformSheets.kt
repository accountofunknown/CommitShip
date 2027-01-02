package io.commitship.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.commitship.app.os.QueuedOfflineDraft
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.github.CheckRunAnnotationItem
import io.commitship.core.github.CodeownersRule
import io.commitship.core.github.CommitLineCommentItem
import io.commitship.core.github.CommunityProfileResponse
import io.commitship.core.github.ContributionCalendarSummary
import io.commitship.core.github.GistRevisionItem
import io.commitship.core.github.GitHubOrgItem
import io.commitship.core.github.GitHubPackageItem
import io.commitship.core.github.GitHubPagesInfo
import io.commitship.core.github.GitSubmoduleItem
import io.commitship.core.github.PendingReviewDraftComment
import io.commitship.core.github.PrTimelineEventItem
import io.commitship.core.github.RepoAutolinkItem
import io.commitship.core.github.RepoContentEntry
import io.commitship.core.github.RepoCustomPropertyItem
import io.commitship.core.github.RepoDeployKeyItem
import io.commitship.core.github.RepoWebhookItem
import io.commitship.core.github.SecurityAdvisoryItem
import io.commitship.core.github.SubIssueItem
import io.commitship.core.github.TagProtectionItem
import io.commitship.core.github.TrafficPathItem
import io.commitship.core.github.TrafficReferrerItem
import io.commitship.core.github.UserActivityEventItem
import io.commitship.core.github.UserEmailItem
import io.commitship.core.github.countMarkdownTasks
import io.commitship.core.github.parseSideBySideDiff

// ── Screen #7: Side-by-Side Diff, CODEOWNERS, PR Timeline & Batched Pending Review ──

@Composable
internal fun SideBySideDiffPanel(patch: String) {
    val diffColors = LocalDiffColors.current
    val rows = remember(patch) { parseSideBySideDiff(patch) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        rows.take(120).forEach { row ->
            if (row.leftType == 'H') {
                Text(
                    text = row.leftText,
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val leftBg = if (row.leftType == '-') diffColors.deletedBg else MaterialTheme.colorScheme.surface
                    val rightBg = if (row.rightType == '+') diffColors.addedBg else MaterialTheme.colorScheme.surface
                    Text(
                        text = "${row.leftLineNum?.toString()?.padStart(4) ?: "    "} ${row.leftText.take(44).padEnd(44)}",
                        style = MonoCodeStyle,
                        modifier = Modifier.background(leftBg).padding(horizontal = 4.dp),
                    )
                    Text(
                        text = "${row.rightLineNum?.toString()?.padStart(4) ?: "    "} ${row.rightText.take(44)}",
                        style = MonoCodeStyle,
                        modifier = Modifier.background(rightBg).padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun PrExtrasPanel(
    codeowners: List<CodeownersRule>,
    timelineEvents: List<PrTimelineEventItem>,
    pendingDrafts: List<PendingReviewDraftComment>,
    onSubmitBatchedReview: (event: String, body: String) -> Unit,
    onRevertPr: () -> Unit,
) {
    var reviewBody by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (codeowners.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("CODEOWNERS", style = MaterialTheme.typography.labelMedium)
                    codeowners.take(5).forEach { r ->
                        Text("${r.pattern} -> ${r.owners.joinToString(", ")}", style = MonoCodeStyle)
                    }
                }
            }
        }
        if (pendingDrafts.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Batched Pending Review (${pendingDrafts.size})", style = MaterialTheme.typography.labelMedium)
                    pendingDrafts.forEach { d ->
                        Text("${d.path}:L${d.line} — ${d.body}", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = reviewBody,
                        onValueChange = { reviewBody = it },
                        label = { Text("Summary comment (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onSubmitBatchedReview("APPROVE", reviewBody); reviewBody = "" }) {
                            Text("Approve")
                        }
                        OutlinedButton(onClick = { onSubmitBatchedReview("COMMENT", reviewBody); reviewBody = "" }) {
                            Text("Comment")
                        }
                        OutlinedButton(onClick = { onSubmitBatchedReview("REQUEST_CHANGES", reviewBody); reviewBody = "" }) {
                            Text("Request Changes")
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRevertPr) {
                Text("Revert PR")
            }
        }
        if (timelineEvents.isNotEmpty()) {
            Text("Timeline (${timelineEvents.size})", style = MaterialTheme.typography.titleSmall)
            timelineEvents.take(12).forEach { ev ->
                val who = ev.actor?.login?.let { "@$it" } ?: "system"
                val extra = ev.label?.name?.let { " [$it]" } ?: ev.commitId?.take(7)?.let { " ($it)" } ?: ""
                Text("• $who ${ev.event}$extra", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

// ── Screen #8: Issue Tasklist, Sub-Issues, Templates, Community Standards & Transfer/Convert ──

@Composable
internal fun IssueExtrasPanel(
    body: String,
    templates: List<RepoContentEntry>,
    subIssues: List<SubIssueItem>,
    communityProfile: CommunityProfileResponse?,
    onToggleTask: (Int) -> Unit,
    onTransferIssue: (String) -> Unit,
    onConvertToDiscussion: () -> Unit,
) {
    val (done, total) = remember(body) { countMarkdownTasks(body) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var targetRepoNodeId by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (total > 0) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Tasklist ($done/$total done)", style = MaterialTheme.typography.labelMedium)
                    val taskRe = Regex("""^\s*[-*+]\s+\[([ xX])\]\s*(.*)$""")
                    var idx = 0
                    body.lines().forEach { line ->
                        val m = taskRe.find(line) ?: return@forEach
                        val curIdx = idx++
                        val checked = m.groupValues[1].equals("x", ignoreCase = true)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = checked, onCheckedChange = { onToggleTask(curIdx) })
                            Text(m.groupValues[2], style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        if (subIssues.isNotEmpty()) {
            Text("Sub-issues (${subIssues.size})", style = MaterialTheme.typography.titleSmall)
            subIssues.forEach { s ->
                Text("• #${s.number} ${s.title} (${s.state})", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (templates.isNotEmpty()) {
            Text(
                "Issue Forms: ${templates.joinToString(", ") { it.name }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (communityProfile != null) {
            val f = communityProfile.files
            Text(
                "Community Standards (${communityProfile.healthPercentage}%): " +
                    listOfNotNull(
                        f.codeOfConduct?.let { "CODE_OF_CONDUCT" },
                        f.contributing?.let { "CONTRIBUTING" },
                        f.license?.let { "LICENSE" },
                        f.readme?.let { "README" },
                    ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showTransferDialog = true }) { Text("Transfer") }
            OutlinedButton(onClick = onConvertToDiscussion) { Text("To Discussion") }
        }
    }

    if (showTransferDialog) {
        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            title = { Text("Transfer Issue") },
            text = {
                OutlinedTextField(
                    value = targetRepoNodeId,
                    onValueChange = { targetRepoNodeId = it },
                    label = { Text("Target Repository Node ID") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    onTransferIssue(targetRepoNodeId)
                    showTransferDialog = false
                }) { Text("Transfer") }
            },
            dismissButton = { TextButton(onClick = { showTransferDialog = false }) { Text("Cancel") } },
        )
    }
}

// ── Screen #9: Check-Run Annotations, GitHub Pages & GHCR Packages ──────────

@Composable
internal fun ActionsExtrasPanel(
    annotations: List<CheckRunAnnotationItem>,
    pagesInfo: GitHubPagesInfo?,
    packages: List<GitHubPackageItem>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (annotations.isNotEmpty()) {
            Text("Check-Run Annotations (${annotations.size})", style = MaterialTheme.typography.titleSmall)
            annotations.take(8).forEach { a ->
                Text(
                    "• [${a.annotationLevel.uppercase()}] ${a.path}:L${a.startLine} — ${a.message}",
                    style = MonoCodeStyle,
                )
            }
        }
        if (pagesInfo != null || packages.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("GHCR Packages & GitHub Pages", style = MaterialTheme.typography.labelMedium)
                    if (pagesInfo != null) {
                        val host = pagesInfo.cname ?: pagesInfo.htmlUrl
                        Text("Pages: $host (${pagesInfo.status ?: "live"})", style = MaterialTheme.typography.bodySmall)
                    }
                    packages.take(5).forEach { p ->
                        Text("GHCR: ${p.name} (${p.visibility})", style = MonoCodeStyle)
                    }
                }
            }
        }
    }
}

// ── Screen #10 & #11: Security Advisories, Autolinks, Top Traffic, Webhooks, Deploy Keys, Submodules/LFS, Admin ──

@Composable
internal fun SecurityAdminExtrasPanel(
    advisories: List<SecurityAdvisoryItem>,
    tagProtections: List<TagProtectionItem>,
    autolinks: List<RepoAutolinkItem>,
    topReferrers: List<TrafficReferrerItem>,
    topPaths: List<TrafficPathItem>,
    webhooks: List<RepoWebhookItem>,
    deployKeys: List<RepoDeployKeyItem>,
    customProperties: List<RepoCustomPropertyItem>,
    submodules: List<GitSubmoduleItem>,
    lfsPatterns: List<String>,
    onCreateDraftAdvisory: (String, String, String) -> Unit,
    onCreateAutolink: (String, String) -> Unit,
    onRedeliverWebhook: (Long) -> Unit,
    onRenameRepo: (String) -> Unit,
    onTransferRepo: (String) -> Unit,
) {
    var showAdvisoryDialog by remember { mutableStateOf(false) }
    var advSummary by remember { mutableStateOf("") }
    var advDesc by remember { mutableStateOf("") }

    var showAutolinkDialog by remember { mutableStateOf(false) }
    var alPrefix by remember { mutableStateOf("SHIP-") }
    var alTemplate by remember { mutableStateOf("https://github.com/issues/<num>") }

    var showAdminDialog by remember { mutableStateOf<String?>(null) }
    var adminInput by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Security Advisories (${advisories.size})", style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = { showAdvisoryDialog = true }) { Text("+ New Draft") }
        }
        advisories.take(5).forEach { a ->
            Text("• ${a.ghsaId} [${a.severity}] ${a.summary} (${a.state})", style = MaterialTheme.typography.bodySmall)
        }

        if (tagProtections.isNotEmpty()) {
            Text("Tag Protection: ${tagProtections.joinToString(", ") { it.pattern }}", style = MonoCodeStyle)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Autolink References (${autolinks.size})", style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = { showAutolinkDialog = true }) { Text("+ Add") }
        }
        autolinks.take(5).forEach { al ->
            Text("• ${al.keyPrefix} -> ${al.urlTemplate}", style = MonoCodeStyle)
        }

        if (topReferrers.isNotEmpty() || topPaths.isNotEmpty()) {
            Text("Top Referrers & Popular Paths", style = MaterialTheme.typography.titleSmall)
            topReferrers.take(4).forEach { r ->
                Text("• ${r.referrer}: ${r.count} views (${r.uniques} unique)", style = MaterialTheme.typography.bodySmall)
            }
            topPaths.take(4).forEach { p ->
                Text("• ${p.path}: ${p.count} views", style = MonoCodeStyle)
            }
        }

        if (webhooks.isNotEmpty()) {
            Text("Webhooks (${webhooks.size})", style = MaterialTheme.typography.titleSmall)
            webhooks.take(5).forEach { h ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        h.config.url.ifBlank { "hook #${h.id}" },
                        style = MonoCodeStyle,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onRedeliverWebhook(h.id) }) { Text("Redeliver") }
                }
            }
        }

        if (deployKeys.isNotEmpty()) {
            Text("Deploy Keys (${deployKeys.size})", style = MaterialTheme.typography.titleSmall)
            deployKeys.take(5).forEach { k ->
                Text("• ${k.title} (${if (k.readOnly) "Read-only" else "Read/Write"})", style = MaterialTheme.typography.bodySmall)
            }
        }

        if (submodules.isNotEmpty() || lfsPatterns.isNotEmpty()) {
            Text("Submodules & Git LFS", style = MaterialTheme.typography.titleSmall)
            submodules.forEach { s -> Text("• Submodule: ${s.path} (${s.url})", style = MonoCodeStyle) }
            if (lfsPatterns.isNotEmpty()) {
                Text("• LFS patterns: ${lfsPatterns.joinToString(", ")}", style = MonoCodeStyle)
            }
        }

        if (customProperties.isNotEmpty()) {
            Text(
                "Custom Properties: ${customProperties.joinToString(", ") { "${it.propertyName}=${it.value ?: ""}" }}",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { adminInput = ""; showAdminDialog = "rename" }) { Text("Rename Repo") }
            OutlinedButton(onClick = { adminInput = ""; showAdminDialog = "transfer" }) { Text("Transfer Owner") }
        }
    }

    if (showAdvisoryDialog) {
        AlertDialog(
            onDismissRequest = { showAdvisoryDialog = false },
            title = { Text("New Draft Security Advisory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = advSummary, onValueChange = { advSummary = it }, label = { Text("Summary") })
                    OutlinedTextField(value = advDesc, onValueChange = { advDesc = it }, label = { Text("Description") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateDraftAdvisory(advSummary, advDesc, "medium")
                    showAdvisoryDialog = false
                }) { Text("Create Draft") }
            },
            dismissButton = { TextButton(onClick = { showAdvisoryDialog = false }) { Text("Cancel") } },
        )
    }

    if (showAutolinkDialog) {
        AlertDialog(
            onDismissRequest = { showAutolinkDialog = false },
            title = { Text("Add Autolink Reference") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = alPrefix, onValueChange = { alPrefix = it }, label = { Text("Key Prefix (e.g. SHIP-)") })
                    OutlinedTextField(value = alTemplate, onValueChange = { alTemplate = it }, label = { Text("URL Template (<num>)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateAutolink(alPrefix, alTemplate)
                    showAutolinkDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAutolinkDialog = false }) { Text("Cancel") } },
        )
    }

    if (showAdminDialog != null) {
        val isRename = showAdminDialog == "rename"
        AlertDialog(
            onDismissRequest = { showAdminDialog = null },
            title = { Text(if (isRename) "Rename Repository" else "Transfer Repository") },
            text = {
                OutlinedTextField(
                    value = adminInput,
                    onValueChange = { adminInput = it },
                    label = { Text(if (isRename) "New repository name" else "Target owner username/org") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (isRename) onRenameRepo(adminInput) else onTransferRepo(adminInput)
                    showAdminDialog = null
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { showAdminDialog = null }) { Text("Cancel") } },
        )
    }
}

// ── Screen #12: Commit Comments + Create Tag, Gist Revisions ────────────────

@Composable
internal fun CommitToolsPanel(
    sha: String,
    defaultBranch: String = "main",
    comments: List<CommitLineCommentItem>,
    onPostComment: (String) -> Unit,
    onCreateTag: (String) -> Unit,
    onCherryPick: (targetBranch: String) -> Unit = {},
    onRevertCommit: (targetBranch: String) -> Unit = {},
) {
    var commentText by remember { mutableStateOf("") }
    var tagName by remember { mutableStateOf("") }
    var targetBranch by remember(defaultBranch) { mutableStateOf(defaultBranch.ifBlank { "main" }) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Commit Comments (${comments.size})", style = MaterialTheme.typography.titleSmall)
        comments.forEach { c ->
            val loc = c.path?.let { "$it${c.line?.let { l -> ":L$l" } ?: ""} — " } ?: ""
            Text("• @${c.user?.login ?: "user"}: $loc${c.body}", style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = commentText,
                onValueChange = { commentText = it },
                label = { Text("Comment on ${sha.take(7)}") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            Button(onClick = { onPostComment(commentText); commentText = "" }) { Text("Post") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = tagName,
                onValueChange = { tagName = it },
                label = { Text("Create tag (e.g. v3.5.0)") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            OutlinedButton(onClick = { onCreateTag(tagName); tagName = "" }) { Text("Tag") }
        }
        OutlinedTextField(
            value = targetBranch,
            onValueChange = { targetBranch = it },
            label = { Text("Target branch for Cherry-pick / Revert") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onCherryPick(targetBranch) }) { Text("Cherry-pick") }
            OutlinedButton(onClick = { onRevertCommit(targetBranch) }) { Text("Revert Commit") }
        }
    }
}

@Composable
internal fun GistRevisionsPanel(revisions: List<GistRevisionItem>) {
    if (revisions.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Revisions (${revisions.size})", style = MaterialTheme.typography.labelMedium)
        revisions.take(5).forEach { rev ->
            Text("• ${rev.version.take(7)} · ${rev.committedAt.take(10)}", style = MonoCodeStyle)
        }
    }
}

// ── Screen #13 & #14: Contribution Graph, Orgs, Activity Feed, Emails, Android OS Controls ──

@Composable
internal fun AccountOverviewExtrasPanel(
    contributions: ContributionCalendarSummary,
    organizations: List<GitHubOrgItem>,
    activityFeed: List<UserActivityEventItem>,
    emails: List<UserEmailItem>,
    offlineDrafts: List<QueuedOfflineDraft>,
    cacheSizeKb: Int,
    poll15mEnabled: Boolean,
    onTogglePoll15m: (Boolean) -> Unit,
    onClearOfflineDrafts: () -> Unit,
    onSyncWidget: () -> Unit,
) {
    val diffColors = LocalDiffColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Contributions (${contributions.totalContributions} total)", style = MaterialTheme.typography.titleSmall)
                if (contributions.recentDays.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        contributions.recentDays.chunked(7).forEach { week ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                week.forEach { day ->
                                    val alpha = when {
                                        day.count <= 0 -> 0.12f
                                        day.count < 3 -> 0.35f
                                        day.count < 6 -> 0.65f
                                        else -> 1f
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(diffColors.ciPass.copy(alpha = alpha)),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (organizations.isNotEmpty()) {
            Text("Organizations (${organizations.size})", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                organizations.forEach { org ->
                    AssistChip(onClick = {}, label = { Text("@${org.login}") })
                }
            }
        }

        if (emails.isNotEmpty()) {
            Text("Account Emails", style = MaterialTheme.typography.titleSmall)
            emails.take(4).forEach { e ->
                val tag = if (e.primary) " (Primary)" else ""
                Text("• ${e.email}$tag", style = MonoCodeStyle)
            }
        }

        if (activityFeed.isNotEmpty()) {
            Text("Activity Feed", style = MaterialTheme.typography.titleSmall)
            activityFeed.take(6).forEach { ev ->
                Text("• ${ev.type.removeSuffix("Event")} in ${ev.repo.name}", style = MaterialTheme.typography.bodySmall)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Android OS & Background Sync", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("CI & PR Alerts (15m Poll)", style = MaterialTheme.typography.bodyMedium)
                        Text("PR Reviews & CI Failures channels", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = poll15mEnabled, onCheckedChange = onTogglePoll15m)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Offline Cache: ${cacheSizeKb} KB · ${offlineDrafts.size} queued drafts",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (offlineDrafts.isNotEmpty()) {
                        TextButton(onClick = onClearOfflineDrafts) { Text("Clear") }
                    }
                }
                OutlinedButton(onClick = onSyncWidget) {
                    Text("Refresh Home Screen Widget")
                }
            }
        }
    }
}
