# Changelog

All notable changes to **CommitShip** are documented in this file.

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
