# CommitShip

FOSS Android utility (GPL-3.0-or-later) for pushing clean, atomic Git commits directly to GitHub from your Android phone—replacing ZIP-upload bot workflows—with on-device SHA-1 tree diffing, unified line diffs, `100755` executable mode preservation, tags, GitHub Releases, and live GitHub Actions status.

## Features
- **Zero Storage Permissions**: Import `.zip` archives or individual files via Android's Storage Access Framework (SAF).
- **Smart On-Device Diff & Sync**: Compares local files against your target branch's Git tree using local SHA-1 blob hashes and uploads only new or modified blobs (4-way parallel).
- **Safe Unwrapping & Secret Guard**: Unwraps single wrapper folders only when they do not already exist in the target repo, rejects path-traversal/zip-bomb archives, and blocks accidental uploads of keystores, `.env`, `local.properties`, and `build/` directories.
- **Executable Bit Preservation**: Automatically assigns Git mode `100755` to `gradlew`, `*.sh`, and existing executable remote files.
- **Conflict Guard**: Verifies remote `HEAD` has not moved before committing (never force-pushes by default).
- **Tags, Releases & Live CI**: Create Git tags, publish GitHub Releases, and monitor GitHub Actions runs directly in-app.

## Setup & GitHub Token Permissions
1. Install the signed APK from GitHub Releases or the latest GitHub Actions artifact.
2. Create a GitHub Personal Access Token (PAT):
   - **Fine-Grained PAT (recommended)**: Select target repositories and grant **Read & Write** permissions for **Contents**, **Workflows** (if updating `.github/workflows/*`), **Pull requests** (if opening PRs), and **Actions (Read-only)** for live CI status.
   - **Classic PAT**: Enable `repo` (and `workflow` if pushing workflow YAML files).
3. Open CommitShip, paste your PAT, and tap **Sign In**. The token is encrypted at rest with **Android Keystore (AES-256-GCM)** and never stored in plaintext or backed up.

## Security & Privacy
- Network traffic is strictly limited to `https://api.github.com` (enforced both in `network_security_config.xml` and `GitHubApiClient`).
- Zero analytics, ads, trackers, or third-party servers.
- `FLAG_SECURE` enabled on token/settings screens; Android cloud/device backups disabled.

## Architecture
- `:core-git` — Pure JVM Kotlin module: `GitBlobHasher`, `ZipArchiveImporter`, `TreeDiffEngine`, `UnifiedDiffGenerator`, `ConflictGuard`, `GitHubApiClient`, and `AtomicCommitOrchestrator`.
- `:app` — Jetpack Compose + Material 3 Android app (`io.commitship.app`) with Android Keystore PAT storage (`SecureTokenStore`) and F-Droid reproducible build configuration.

## Build & Test
```bash
gradle :core-git:test :app:testDebugUnitTest :app:assembleDebug
```

## License
Licensed under the **GNU General Public License v3.0 or later** (`GPL-3.0-or-later`). See [LICENSE](LICENSE) for full terms.
