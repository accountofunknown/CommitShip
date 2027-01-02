# CommitShip

FOSS Android utility (GPL-3.0-or-later) for pushing clean, atomic Git commits directly to GitHub from your Android phone—replacing ZIP-upload bot workflows—with a Stitch Neo-Minimalist Compose UI, in-app code editor, on-device SHA-1 tree diffing, unified line diffs, `100755` executable mode preservation, tags, GitHub Releases, and live GitHub Actions status.

## Features
- **Zero Storage Permissions**: Import or export `.zip` archives and individual files via Android's Storage Access Framework (SAF).
- **In-App Code Editor & File Explorer**: Browse repo trees, edit multiple files in tabs with syntax highlighting (5 themes), synchronized visual line numbers, symbol/arrow accessory bar, undo/redo, find & replace, code formatting, syntax validation, and offline previews for Markdown (pure-Compose GFM), HTML (sandboxed with JS toggle & console), SVG (checkerboard/dark/light backdrop), raster images (`PNG`/`JPG`/`WebP`/`GIF`/`BMP`), CSV/TSV tables, and structured JSON.
- **Smart On-Device Diff & Sync**: Compares local files against your target branch's Git tree using local SHA-1 blob hashes and uploads only new or modified blobs (4-way parallel).
- **Data-Loss & Secret Guards**:
  - **Sync + Prune** is only enabled for full ZIP snapshots (never for single-file or editor edits), automatically protects any paths skipped by the secret filter, and requires explicit confirmation before deleting files.
  - **Stale-Edit Guard** records each staged file's remote base SHA and flags conflicting files if the remote branch changed after refresh.
  - **Safe Unwrapping & Secret Blocklist** avoids unwrapping folders that already exist in the target repo, rejects path-traversal/zip-bomb archives, and blocks accidental uploads of keystores, `.env`, `local.properties`, and `build/` directories.
- **Executable Bit Preservation & Conflict Guard**: Automatically assigns Git mode `100755` to `gradlew`, `*.sh`, and existing executable remote files, and verifies remote `HEAD` has not moved before committing (never force-pushes by default).
- **Explore & Browse GitHub**: Discover and search public repositories with topic/language filters, sort options, direct `owner/repo` or GitHub URL jump, Users & Orgs profile + repo browsing, personal Starred repos, native pure-Compose GFM Markdown README viewer, Star/Watch/Fork toggles, and one-tap open into Workspace, Code Editor, or GitHub Hub.
- **Full GitHub Hub & Live CI**: Manage Pull Requests (files, comments, reviews, edit title/body, update branch, merge, labels), Issues (edit title/body, self-assign/unassign, labels, comments), Discussions, Branches (create, compare, merge, delete), Repository Code Search, Notifications inbox, Tags (create & delete), GitHub Releases (create, edit, delete), Repository Settings (star, watch, fork, edit description/homepage/topics), and GitHub Actions workflows (dispatch, job/step status, artifact metadata, re-run all or failed jobs only, cancel, and raw log/artifact inspection) directly in-app.

## Setup & GitHub Token Permissions
1. Install the signed APK from GitHub Releases (when tagged) or the latest GitHub Actions build artifact.
2. Create a GitHub Personal Access Token (PAT):
   - **Fine-Grained PAT (recommended)**: Select target repositories and grant **Read & Write** permissions for **Contents**, **Workflows** (if updating `.github/workflows/*`), **Pull requests** (if opening PRs), and **Actions (Read-only)** for live CI status.
   - **Classic PAT**: Enable `repo` (and `workflow` if pushing workflow YAML files).
3. Open CommitShip, paste your PAT, and tap **Sign In**. The token is encrypted at rest with **Android Keystore (AES-256-GCM)** and never stored in plaintext or backed up.

## Security & Privacy
- `network_security_config.xml` blocks all cleartext HTTP traffic (`cleartextTrafficPermitted="false"`).
- `GitHubApiClient`'s OkHttp interceptor restricts API requests strictly to `https://api.github.com` by default, or to a user-configured HTTPS-only GitHub Enterprise Server (GHES) host. Switching hosts clears the active session token so a token from one host is never sent to another.
- Zero analytics, ads, trackers, or third-party servers.
- `FLAG_SECURE` enabled on token/settings screens; Android cloud/device backups disabled.

## Architecture & Packaging
- `:core-git` — Pure JVM Kotlin module: `GitBlobHasher`, `ZipArchiveImporter`, `TreeDiffEngine`, `UnifiedDiffGenerator`, `ConflictGuard`, `StaleEditDetector`, `EditorTextActions`, `DocumentFormatParsers`, `GitHubApiClient`, `GitWikiClient`, `SealedBoxCrypto`, and `AtomicCommitOrchestrator`.
- `:app` — Jetpack Compose + Material 3 Android app (`io.commitship.app`) with Android Keystore PAT storage (`SecureTokenStore`), monochrome adaptive launcher icon, and F-Droid reproducible build configuration (`dependenciesInfo` & `vcsInfo` stripped, Fastlane metadata in `fastlane/metadata/android/en-US/`).
- Release history is tracked in [CHANGELOG.md](CHANGELOG.md).

## Build, Lint & Test
```bash
gradle :core-git:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

## License
Licensed under the **GNU General Public License v3.0 or later** (`GPL-3.0-or-later`). See [LICENSE](LICENSE) for full terms.
