# CommitShip

FOSS Android utility for pushing atomic Git commits directly to GitHub from an Android phone with on-device SHA-1 tree diffing, unified line diffs, `100755` executable mode preservation, tags, GitHub Releases, and live GitHub Actions status.

## Architecture
- `:core-git` — Pure JVM Kotlin module implementing Git blob SHA-1 hashing (`GitBlobHasher`), safe SAF ZIP extraction with path-traversal validation (`ZipArchiveImporter`), tree diffing (`TreeDiffEngine`), on-device unified diffs (`UnifiedDiffGenerator`), conflict detection (`ConflictGuard`), strict TLS-only `api.github.com` client (`GitHubApiClient`), and atomic commit orchestration (`AtomicCommitOrchestrator`).
- `:app` — Android Jetpack Compose + Material 3 application with Android Keystore AES-256-GCM PAT storage (`SecureTokenStore`), `FLAG_SECURE` protection on token/settings screens, zero storage permissions (SAF only), and F-Droid reproducible build configuration.

## Build & Test
```bash
gradle :core-git:test :app:assembleDebug
```
