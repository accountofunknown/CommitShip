package io.commitship.app.ui

import io.commitship.core.github.GeneratedReleaseNotes
import io.commitship.core.github.GitHubReactionsSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Reactions, Edit/Delete Comments, Milestones, Label CRUD, Sync Fork, Auto Release Notes ---

fun GitHubHubController.addIssueReaction(issueNumber: Int, content: String, isPr: Boolean) {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            extApi.createIssueReaction(repo.owner.login, repo.name, issueNumber, content)
            if (!isStillCurrentRepo(repo)) return@launch
            if (!isPr) {
                _state.update { s ->
                    val current = s.selectedIssueDetail
                    val updatedDetail = if (current != null && current.issue.number == issueNumber) {
                        val nextReactions = (current.issue.reactions ?: GitHubReactionsSummary()).incrementing(content)
                        current.copy(issue = current.issue.copy(reactions = nextReactions))
                    } else current
                    s.copy(
                        selectedIssueDetail = updatedDetail,
                        issues = s.issues.map { item ->
                            if (item.number == issueNumber) {
                                item.copy(reactions = (item.reactions ?: GitHubReactionsSummary()).incrementing(content))
                            } else item
                        },
                    )
                }
            }
            onSnackbar("Reacted with $content")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Reaction failed: ${e.message}")
        }
    }
}

fun GitHubHubController.addCommentReaction(commentId: Long, content: String, isPr: Boolean) {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            extApi.createIssueCommentReaction(repo.owner.login, repo.name, commentId, content)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                if (isPr) {
                    s.copy(
                        selectedPrDetail = s.selectedPrDetail?.let { d ->
                            d.copy(
                                comments = d.comments.map { c ->
                                    if (c.id == commentId) {
                                        c.copy(reactions = (c.reactions ?: GitHubReactionsSummary()).incrementing(content))
                                    } else c
                                }
                            )
                        }
                    )
                } else {
                    s.copy(
                        selectedIssueDetail = s.selectedIssueDetail?.let { d ->
                            d.copy(
                                comments = d.comments.map { c ->
                                    if (c.id == commentId) {
                                        c.copy(reactions = (c.reactions ?: GitHubReactionsSummary()).incrementing(content))
                                    } else c
                                }
                            )
                        }
                    )
                }
            }
            onSnackbar("Reacted with $content")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Comment reaction failed: ${e.message}")
        }
    }
}

fun GitHubHubController.editComment(commentId: Long, newBody: String, isPr: Boolean) {
    val repo = currentRepo() ?: return
    val cleanBody = newBody.trim()
    if (cleanBody.isBlank()) return
    scope.launch {
        _state.update { s ->
            if (isPr) s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = true))
            else s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = true))
        }
        try {
            val updated = extApi.updateIssueComment(repo.owner.login, repo.name, commentId, cleanBody)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                if (isPr) {
                    s.copy(
                        selectedPrDetail = s.selectedPrDetail?.let { d ->
                            d.copy(
                                actionBusy = false,
                                comments = d.comments.map { if (it.id == commentId) updated else it },
                            )
                        }
                    )
                } else {
                    s.copy(
                        selectedIssueDetail = s.selectedIssueDetail?.let { d ->
                            d.copy(
                                actionBusy = false,
                                comments = d.comments.map { if (it.id == commentId) updated else it },
                            )
                        }
                    )
                }
            }
            onSnackbar("Comment updated")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                if (isPr) s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false))
                else s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = false))
            }
            onSnackbar("Edit comment failed: ${e.message}")
        }
    }
}

fun GitHubHubController.deleteComment(commentId: Long, isPr: Boolean) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { s ->
            if (isPr) s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = true))
            else s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = true))
        }
        try {
            extApi.deleteIssueComment(repo.owner.login, repo.name, commentId)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                if (isPr) {
                    s.copy(
                        selectedPrDetail = s.selectedPrDetail?.let { d ->
                            d.copy(
                                actionBusy = false,
                                comments = d.comments.filterNot { it.id == commentId },
                            )
                        }
                    )
                } else {
                    s.copy(
                        selectedIssueDetail = s.selectedIssueDetail?.let { d ->
                            d.copy(
                                actionBusy = false,
                                comments = d.comments.filterNot { it.id == commentId },
                            )
                        }
                    )
                }
            }
            onSnackbar("Comment deleted")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                if (isPr) s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false))
                else s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = false))
            }
            onSnackbar("Delete comment failed: ${e.message}")
        }
    }
}

// --- Milestones ---

fun GitHubHubController.refreshMilestones() {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(milestonesLoading = true) }
        try {
            val list = extApi.listMilestones(repo.owner.login, repo.name, state = "all")
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(milestones = list, milestonesLoading = false) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(milestonesLoading = false) }
            onSnackbar("Milestones load failed: ${e.message}")
        }
    }
}

fun GitHubHubController.createMilestone(title: String, description: String, dueOn: String) {
    val repo = currentRepo() ?: return
    if (title.isBlank()) return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            val created = extApi.createMilestone(repo.owner.login, repo.name, title, description, dueOn)
            onSnackbar("Created milestone '${created.title}'")
            if (isStillCurrentRepo(repo)) refreshMilestones()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Create milestone failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.toggleMilestoneState(milestoneNumber: Int, targetState: String) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            val updated = extApi.updateMilestone(
                owner = repo.owner.login,
                repo = repo.name,
                milestoneNumber = milestoneNumber,
                state = targetState,
            )
            onSnackbar("Milestone '${updated.title}' marked $targetState")
            if (isStillCurrentRepo(repo)) refreshMilestones()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Update milestone failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.deleteMilestone(milestoneNumber: Int) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.deleteMilestone(repo.owner.login, repo.name, milestoneNumber)
            onSnackbar("Milestone deleted")
            if (isStillCurrentRepo(repo)) refreshMilestones()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Delete milestone failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.assignMilestone(issueNumber: Int, milestoneNumber: Int?, isPr: Boolean) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { s ->
            if (isPr) s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = true))
            else s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = true))
        }
        try {
            val updated = extApi.setIssueMilestone(repo.owner.login, repo.name, issueNumber, milestoneNumber)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                if (isPr) {
                    s.copy(
                        selectedPrDetail = s.selectedPrDetail?.let { d ->
                            d.copy(actionBusy = false, pr = d.pr.copy(milestone = updated.milestone))
                        },
                        pullRequests = s.pullRequests.map { pr ->
                            if (pr.number == issueNumber) pr.copy(milestone = updated.milestone) else pr
                        },
                    )
                } else {
                    s.copy(
                        selectedIssueDetail = s.selectedIssueDetail?.let { d ->
                            d.copy(actionBusy = false, issue = d.issue.copy(milestone = updated.milestone))
                        },
                        issues = s.issues.map { item ->
                            if (item.number == issueNumber) item.copy(milestone = updated.milestone) else item
                        },
                    )
                }
            }
            onSnackbar(updated.milestone?.let { "Milestone set to ${it.title}" } ?: "Milestone cleared")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { s ->
                if (isPr) s.copy(selectedPrDetail = s.selectedPrDetail?.copy(actionBusy = false))
                else s.copy(selectedIssueDetail = s.selectedIssueDetail?.copy(actionBusy = false))
            }
            onSnackbar("Assign milestone failed: ${e.message}")
        }
    }
}

// --- Repository Label CRUD ---

fun GitHubHubController.refreshRepoLabels() {
    val repo = currentRepo() ?: return
    scope.launch {
        try {
            val labels = extApi.listRepoLabels(repo.owner.login, repo.name)
            if (!isStillCurrentRepo(repo)) return@launch
            _state.update { it.copy(repoLabels = labels) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Labels load failed: ${e.message}")
        }
    }
}

fun GitHubHubController.createRepoLabel(name: String, color: String, description: String) {
    val repo = currentRepo() ?: return
    if (name.isBlank()) return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            val created = extApi.createRepoLabel(repo.owner.login, repo.name, name, color, description)
            onSnackbar("Created label '${created.name}'")
            if (isStillCurrentRepo(repo)) refreshRepoLabels()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Create label failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.updateRepoLabel(currentName: String, newName: String, color: String, description: String) {
    val repo = currentRepo() ?: return
    if (newName.isBlank()) return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            val updated = extApi.updateRepoLabel(repo.owner.login, repo.name, currentName, newName, color, description)
            onSnackbar("Updated label '${updated.name}'")
            if (isStillCurrentRepo(repo)) refreshRepoLabels()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Update label failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

fun GitHubHubController.deleteRepoLabel(name: String) {
    val repo = currentRepo() ?: return
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            extApi.deleteRepoLabel(repo.owner.login, repo.name, name)
            onSnackbar("Deleted label '$name'")
            if (isStillCurrentRepo(repo)) refreshRepoLabels()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Delete label failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

// --- Sync Fork with Upstream ---

fun GitHubHubController.syncForkWithUpstream(branch: String) {
    val repo = currentRepo() ?: return
    val targetBranch = branch.trim().ifBlank { repo.defaultBranch }
    scope.launch {
        _state.update { it.copy(actionBusy = true) }
        try {
            val res = extApi.syncForkWithUpstream(repo.owner.login, repo.name, targetBranch)
            onSnackbar(res.message.ifBlank { "Synced '$targetBranch' with upstream" })
            if (isStillCurrentRepo(repo)) {
                onRefreshBranchesAndTree()
                refreshRepoDetailsAndTeam()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Sync fork failed: ${e.message}")
        } finally {
            _state.update { it.copy(actionBusy = false) }
        }
    }
}

// --- GitHub Release Auto-Notes ---

fun GitHubHubController.generateReleaseNotes(
    tagName: String,
    onResult: (GeneratedReleaseNotes) -> Unit,
) {
    val repo = currentRepo() ?: return
    val cleanTag = tagName.trim()
    if (cleanTag.isBlank()) {
        onSnackbar("Enter a tag name first (e.g. v2.8.0)")
        return
    }
    scope.launch {
        _state.update { it.copy(releaseNotesLoading = true) }
        try {
            val notes = extApi.generateReleaseNotes(
                owner = repo.owner.login,
                repo = repo.name,
                tagName = cleanTag,
                targetCommitish = currentBranch(),
            )
            if (!isStillCurrentRepo(repo)) return@launch
            onResult(notes)
            onSnackbar("Generated release notes for $cleanTag")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            onSnackbar("Auto-notes failed: ${e.message}")
        } finally {
            _state.update { it.copy(releaseNotesLoading = false) }
        }
    }
}
