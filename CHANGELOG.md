# Changelog

All notable changes to **CommitShip** are documented in this file.

## [3.8.0] - 2027-01-02

### Added
- **GitHub Enterprise Server (GHES) Custom Host**: Per-account HTTPS-only GHES host configuration (`https://<host>/api/v3` & `/api/graphql`) in Settings & `SecureTokenStore`, rejecting cleartext HTTP and loopback hosts.
- **GitHub Star Lists**: GraphQL `viewer.lists` support surfaced in Repo & Team panel.
- **Contribution Graph Home Screen Widget & In-App Pin**: Added `CommitShipContributionWidgetProvider` plus one-tap `AppWidgetManager.requestPinAppWidget()` Pin controls in Settings for both CI/Notifications and Contribution Graph widgets.
- **PR Merge Queue & Comment Quote**: Added GraphQL Merge Queue status/enqueue (`Queue #N` / `Enqueue`) and one-tap **Quote** replies on PR review comments.
- **Environment & Organization Actions Secrets**: Added `Repository` / `Environment` / `Org` scope tabs in `ActionsSecretsPanel` encrypted locally via pure-Kotlin `SealedBoxCrypto`.
- **Release Attestations & Actions Step Summary**: Added Sigstore release attestation verification (`/attestations/{digest}`) and automatic **Step Summary** extraction from raw job logs in `WorkflowRunDetailSheet`.
- **Biometric Repo Deletion Gate & Dependabot Create Bump PR**: Gated permanent **Delete Repo** behind `BiometricPrompt` authentication and added one-tap **Create Bump PR** manifest updater for Dependabot alerts.
- **GitHub `.patch` / `.diff` & Branch Archives**: Added Commit/PR `.patch` & `.diff` exports and safe-redirect branch `.zip` / `.tar.gz` archive downloads.

## [3.7.0] - 2027-01-02
### Added
- **PR Commit Suggestion & Collapsible File-Tree Jump**: One-tap `Commit Suggestion` button on PR review comments containing ```` ```suggestion ```` blocks (commits directly to the PR head branch via GitHub Contents API) plus a collapsible `Tree` file-jump card in `PullRequestDetailSheet`.
- **Commit Cherry-Pick & Revert**: Server-side cherry-pick and revert of individual commits onto any target branch via GitHub's Git Data API directly inside `CommitDetailSheet`.
- **WorkManager Background Notification Polling (`CommitShipPollWorker`)**: Added `androidx.work:work-runtime-ktx` (`2.10.0`) with a real 15-minute `PeriodicWorkRequest` polling `/notifications`, dispatching unread alerts to `PR Reviews & Mentions` and `CI Failures & Releases` channels, and refreshing the Home Screen Widget.
- **Full Split-Detail `GitHubHubScreen` & Foldable Hinge API (`FoldablePostureState`)**: Added `androidx.window:window` (`1.3.0`) `FoldingFeature` hinge posture detection (`Flat`, `Book · Hinge`, `Tabletop · 90°`) and true side-by-side two-pane split layout in `GitHubHubScreen` for tablets and foldables.

## [3.6.0] - 2027-01-02
### Added
- **OAuth Device Flow (`GitHubOAuthDeviceFlow.kt`)**: Sign in via `https://github.com/login/device/code` and `/login/oauth/access_token` with a GitHub OAuth App Client ID — copy device code, approve in browser, and store the token directly in AES-256-GCM `SecureTokenStore`.
- **Actions Secrets Encryption (`SealedBoxCrypto.kt`)**: Pure-Kotlin libsodium `crypto_box_seal` (RFC 7748 X25519 + BLAKE2b-192 + XSalsa20-Poly1305) for creating, updating, and deleting encrypted GitHub Actions secrets with zero native JNI dependencies.
- **Repository Wiki via Git Smart HTTP (`GitWikiClient.kt`, `RepoWikiSheet`)**: Pure-JVM Git packfile v2 parser and builder over `https://github.com/<owner>/<repo>.wiki.git` to list, read, create, and edit Markdown wiki pages without JGit bloat.
- **Release Asset Binary Upload & Safe-Redirect Artifact/Log Downloads (`GitHubTransferClient`)**: Upload binary release assets via SAF to `https://uploads.github.com`, and download raw workflow job logs and inspect artifact ZIP contents across `302` redirects to `*.githubusercontent.com` without forwarding `Authorization` headers.
- **Network Security Config**: Explicitly allowlisted HTTPS-only `api.github.com`, `github.com`, `uploads.github.com`, and `*.githubusercontent.com` with `cleartextTrafficPermitted="false"`.

## [3.5.0] - 2027-01-02
### Added
- **Full Stitch 15-Screen Parity**: Completed all `api.github.com`-compatible items across every partial Stitch screen:
  - **PR Review**: Side-by-Side diff toggle, CODEOWNERS display, PR Timeline events, batched pending reviews, and Revert PR.
  - **Issues & Projects v2**: Interactive Markdown tasklist checkboxes, Sub-issues, Issue Forms/Community Standards, Transfer Issue, Convert to Discussion, Minimize Comment, and Projects v2 Board/Table/Roadmap + Add Draft item.
  - **Actions, Security & Admin**: Check-run annotations, GitHub Pages & GHCR packages, Security Advisories (New Draft), Tag Protection, Autolinks, Top Referrers/Paths, Webhooks redeliver, Deploy Keys, Submodules & Git LFS, Custom Properties, Rename & Transfer Repo.
  - **Discussions, Git & Social**: Discussion Pin/Delete/Mark Answer, Commit line comments & Create Tag, Gist Revisions, Codespaces Export Branch, Commit & Topic Search, Account Emails, Contribution Graph, Organizations, and Activity Feed.
  - **Android OS & Stitch Design Polish**: Native Home Screen Widget (`CommitShipAppWidgetProvider`), Android Notification Channels (`PR Reviews & Mentions`, `CI Failures & Releases`) + 15m poll toggle, Offline Cache & Queued Drafts store, Notification Done action, `#0B57D0` `primaryContainer`, `tabular-nums` (`tnum`), and StageDiffScreen Stitch micro-copy.

## [3.4.0] - 2027-01-02
### Added
- **Actions Caches, Runners & Deployment Approvals**: Expanded `DeploymentsAndVarsSheet` to list/delete Actions Caches (with human-readable sizes), inspect Self-Hosted Runners, and Approve/Reject pending environment deployments.
- **PR Resolve Threads & Viewed Files**: Added GraphQL `resolveReviewThread`/`unresolveReviewThread` controls and per-file **Viewed** checkboxes (`X/Y viewed`, collapsing reviewed diffs) in `PullRequestDetailSheet`.
- **Secret Scanning & Repository Rulesets**: Added open Secret Scanning alerts and active Repository Rulesets sections in `RepoInsightsSecuritySheet`.
- **Notification Mute / Unsubscribe**: Added one-tap **Mute** (`PUT /notifications/threads/{id}/subscription`) on notification cards in `NotificationsSheet`.
- **GitHub User Status**: Added a **Status** dialog (`changeUserStatus` GraphQL mutation with emoji shortcode, message, and Busy toggle) in `SocialProfileSheet`.
- **Discussion Upvote, Lock & Close**: Added `▲ Upvote`, `Lock`, and `Close` GraphQL moderation actions on discussion cards in `DiscussionsPane`.
- **Unit Tests**: Added `GitHubOperationsModelsTest.kt` (`107` `@Test` methods total across `16` test suites).

## [3.3.0] - 2027-01-02
### Added
- **Adaptive Tablet & Foldable Two-Pane Layout**: Expanded screens (`>= 600dp`) automatically switch to a left-hand `NavigationRail` and offer a `Split / Focus` two-pane Workspace view (Repositories on the left, Stage/Diff/Commit on the right).
- **BiometricPrompt Vault Lock**: Added `BiometricAuthHelper` (`androidx.biometric:biometric:1.1.0`) with strong biometric + device credential fallback, controlled by a new **Biometric / device lock** toggle in Settings.
- **Multi-Account PAT Switcher**: Upgraded `SecureTokenStore` (AES-256-GCM Android Keystore) to store multiple GitHub accounts securely with one-tap `Switch` and account removal in Settings.
- **Android App Links (`github.com/*`)**: Added pure-JVM `GitHubDeepLinkParser` + `ACTION_VIEW` intent filter to open GitHub repo, PR, Issue, Actions, Releases, Discussions, file blob, and user URLs directly in CommitShip.
- **Android Share Target (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`)**: Receive shared files, `.zip` archives, or text snippets from any app to either **Stage to Current Repo** or **Create Secret Gist**.
- **Unit Tests**: Added `GitHubDeepLinkParserTest.kt` (`104` `@Test` methods total across `15` test suites).

## [3.2.0] - 2027-01-02
### Added
- **Discussions Create & Reply**: Added GraphQL `createDiscussion` with live category picker and `addDiscussionComment` reply dialogs in `DiscussionsPane`.
- **PR Inline Diff Comment & Hide-Whitespace Toggle**: Added `Hide WS` diff filter chip (`filterPatchHideWhitespace`) and `+ Inline` line-comment dialog (`POST /pulls/{n}/comments`) in `PullRequestDetailSheet`.
- **Issue Pin / Unpin**: Added GraphQL `Pin` / `Unpin` actions in `IssueDetailSheet`.
- **Projects v2 Viewer**: Added `ProjectsV2Sheet` from `IssuesPane` listing linked repository Projects v2 boards, status, and item counts via GraphQL.
- **Dismiss Security Alerts**: Added one-tap `Dismiss` actions on open Dependabot and Code Scanning alerts in `RepoInsightsSecuritySheet`.
- **Per-File Commit History & Git Blame**: Added `FileHistoryBlameSheet` from `GitBranchesCommitsPane` combining per-file commit history (`GET /commits?path=...`) and GraphQL line-range `blame`.
- **Gist Edit & Fork**: Added `Edit` dialog (`PATCH /gists/{id}`) and `Fork` action (`POST /gists/{id}/forks`) in `GistsManagerSheet`.
- **User Block / Unblock**: Added `Blocked` tab in `SocialProfileSheet` to list, block, and unblock users (`/user/blocks`).
- **Unit Tests**: Added `GitHubCollaborationModelsTest.kt` (`102` `@Test` methods total across `14` test suites).

## [3.1.0] - 2027-01-02
### Added
- **PR Draft & Auto-Merge**: Added GraphQL `Convert to Draft` / `Mark Ready` and `Auto-Merge` buttons in `PullRequestDetailSheet`.
- **Issue Lock & Create Branch**: Added `Lock`/`Unlock` conversation toggle and one-tap `+ Branch` (`issue-{n}-{slug}`) creation in `IssueDetailSheet`.
- **Actions Workflow Enable/Disable & Delete Run**: Added workflow Enable/Disable toggles in `DeploymentsAndVarsSheet` and Delete Run confirmation on completed workflow runs in `ActionsCiPane`.
- **Repo Visibility, Archive & SBOM**: Added admin-gated `Make Public`/`Make Private` and `Archive` confirmation flows in `RepoTeamPane`, plus SPDX `Load SBOM` package summary in `RepoInsightsSecuritySheet`.
- **Edit Profile, SSH/GPG Keys & Codespaces**: Expanded `SocialProfileSheet` with an `Edit Profile` dialog (`PATCH /user`), `SSH/GPG Keys` viewer, and `Codespaces` list with Start/Stop and Web launch.
- **Unit Tests**: Added `GitHubGovernanceModelsTest.kt` (`99` `@Test` methods total across `13` test suites).

## [3.0.0] - 2027-01-02
### Added
- **Social Profile & Follow Graph**: Added `SocialProfileSheet` from the GitHub Hub header with Followers/Following lists, `@username` follow status lookup, and Follow/Unfollow actions.
- **Collaborator Invite & Removal**: Added Invite Collaborator dialog (`pull`, `triage`, `push`, `maintain`, `admin`) and Remove Collaborator confirmation in `RepoTeamPane`.
- **Branch Protection Inspector**: Added `BranchProtectionSheet` on protected branches in `GitBranchesCommitsPane` displaying admin enforcement, force-push/deletion rules, required PR approvals, and required status checks.
- **Instant PR & Issue Search Filters**: Added Stitch `StitchSearchBar` client-side filters in both `PullRequestsPane` and `IssuesPane` (filtering by `#number`, title, branch, author, assignee, label, or milestone).
- **Unit Tests**: Added `GitHubSocialModelsTest.kt` (`97` `@Test` methods total across `:core-git` and `:app`).

## [2.9.0] - 2027-01-02
### Added
- **PR Check Runs, Inline Review Comments & Reviewers**: Live CI check-run status pills, inline diff review comments (`path:line`), and Request Reviewers dialog inside `PullRequestDetailSheet`.
- **Actions Variables, Environments & Deployments**: Dedicated Stitch `DeploymentsAndVarsSheet` from `ActionsCiPane` with full Actions Variables CRUD, repository environments, and recent deployments.
- **Repository Insights & Security Alerts**: Dedicated Stitch `RepoInsightsSecuritySheet` from `RepoTeamPane` displaying 14-day traffic views/clones, language breakdown bars, top contributors, and open Dependabot & Code Scanning security alerts.
- **GitHub Gists Manager**: Full Gists sheet reachable from the GitHub Hub header to list, inspect file contents inline, create public/secret Gists, and delete Gists.
- **Unit Tests**: Added `GitHubSecurityModelsTest.kt` covering variable name normalization, language percentage math, check runs, review comments, deployments, security alerts, and Gists.

## [2.8.0] - 2027-01-01
### Added
- **PR & Issue Emoji Reactions**: Compact Stitch reaction pill bar on issues, pull requests, and comments (`+1`, `-1`, `laugh`, `hooray`, `confused`, `heart`, `rocket`, `eyes`).
- **Edit & Delete Comments**: Inline Edit dialog and Delete confirmation for user-authored comments on Pull Requests and Issues.
- **Milestones Management**: Dedicated Milestones manager sheet with progress bars, due dates, open/closed filters, create/close/reopen/delete, plus milestone picker chips in Issue and PR detail sheets.
- **Repository Label CRUD**: Dedicated Labels manager sheet with color swatch presets, hex normalization, and full create/edit/delete support.
- **Sync Fork with Upstream**: Stitch `Sync Fork` banner on forked repositories in Branches and Repo panes (`POST /repos/{owner}/{repo}/merge-upstream`).
- **GitHub Release Auto-Notes**: One-tap `Auto-Generate Notes` button in the Create Tag & Release dialog (`POST /repos/{owner}/{repo}/releases/generate-notes`).
- **Unit Tests**: Added JUnit tests for reactions, milestones, label hex normalization, fork sync, and auto-generated release notes models.

## [2.7.4] - 2027-01-01
### Fixed
- **Workspace Repo Cards**: Fixed vertical date wrapping and CI status dot overlap on long repository names by constraining the left title/badge group inside a weighted row with single-line ellipsizing and non-wrapping timestamps.
- **Hero Action Buttons**: Locked **Stage ZIP** and **Open Editor** to uniform `42dp` height and single-line text so labels never wrap onto two lines.
- **File Explorer & Search Bars**: Replaced bloated multi-line `OutlinedTextField` search boxes across Workspace, Editor File Explorer, Explore, and GitHub Commits with a unified, compact `44dp` **`StitchSearchBar`**, aligned `+ New` / `Go` buttons to `44dp`, and unified File Explorer rows and Starter Template items with bordered Stitch `Surface` cards.

### Added
- **CI/CD Hardening**: Added non-tag `concurrency` cancellation, `:app:lintDebug` execution with HTML/XML Lint report artifact uploads, `CHANGELOG.md`, and F-Droid/IzzyOnDroid `fastlane/metadata/android/en-US/` metadata.

## [2.7.3] - 2027-01-01
### Fixed
- **Hierarchical Back Navigation**: Enabled `BackHandler` unconditionally in the Code Editor (closes Find & Replace → exits Zen Mode → returns to File Explorer with unsaved-changes guard), added folder/search back-stepping in `RepoFileExplorer`, routed non-home tabs back to Workspace, and added a Predictive-Back-compatible 2-second double-back-to-exit guard on the home tab.

## [2.7.2] - 2027-01-01
### Fixed
- **Visual-Line-Aligned Editor Gutter**: Mapped `BasicTextField(onTextLayout)` visual rows 1:1 to logical line numbers so soft-wrapped files stay aligned and cover 100% of both short viewports and full document heights.
- **Edge-to-Edge Keyboard Handling**: Added `consumeWindowInsets(innerPadding)` and `imePadding()` so the soft keyboard never covers the editor status bar, Quick Symbols bar, or bottom lines.
- **Editor Scrolling & State Retention**: Hoisted scroll states with animated `scrollToOffset()` on Jump to Line, Find Prev/Next, Arrow Up/Down, and Undo/Redo; preserved cursor position and `TextFieldValue` Undo/Redo history across Stage saves; protected Quick Open with `requestProtectedExit`.
- **Diff Viewer & Source Hygiene**: Replaced per-row shared `horizontalScroll` inside `DiffViewerSheet` with a synchronized container and replaced a literal NUL byte in `EditorTextActions.kt` with `'\u0000'`.

## [2.7.1] - 2027-01-01
### Fixed
- Implemented `contentEquals`/`contentHashCode` in `EditorSessionState` for `binaryBytes`.
- Fixed `MarkdownParser.parseBlocks()` skipping the line immediately following stripped HTML blocks, hoisted `MULTI_SPACE_REGEX`, and added a JUnit regression test.
- Moved `BitmapFactory.decodeByteArray()` in `RasterImagePreview` off the main thread via `produceState` + `Dispatchers.Default`.
- Added a strict `Content-Security-Policy` meta tag and `<script>` block stripping to `renderBackdropSvgToHtml()`.
- Removed unused `CodeSyntaxVisualTransformation.renderSvgToHtml()`.

## [2.7.0] - 2027-01-01
### Added
- **Unified Pure-Compose GFM Markdown Renderer** (`ComposeMarkdownView` + `MarkdownParser`) across Explore READMEs, GitHub Hub PRs/Issues/Comments/Releases, and Editor `.md` preview (with Native/WebView toggle).
- **Upgraded Offline Multi-Format Previews**: HTML preview with JS On/Off toggle and Clear Console, SVG preview with Checker/Light/Dark backdrop, offline raster image viewer (`PNG`, `JPG`, `WebP`, `GIF`, `BMP`), RFC-4180 CSV/TSV table viewer, and JSON/JSONL structured validator & formatter.

## [2.6.0 - 2.6.1] - 2026-12-31
### Added & Hardened
- Stitch Neo-Minimalist UI/UX redesign across Workspace, Editor, Explore, and GitHub Hub, plus monospaced editor status bar (`Ln/Col · UTF-8 · EOL · Git mode`).
- Security & reliability hardening: Android Keystore entry wipe on sign-out, cancellable OkHttp calls via `suspendCancellableCoroutine`, pagination cancellation/stale-merge guards in `ExploreController`, and strict `https://api.github.com`-only host lock.
