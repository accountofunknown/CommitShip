package io.commitship.app.ui.screens

import androidx.compose.runtime.saveable.rememberSaveable
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.commitship.app.data.ThemePreference
import io.commitship.app.ui.CommitShipUiState
import io.commitship.app.ui.components.RasterImagePreview
import io.commitship.app.ui.EditorSessionState
import io.commitship.app.ui.editor.CodeSyntaxVisualTransformation
import io.commitship.app.ui.editor.EditorColorTheme
import io.commitship.app.ui.editor.syntaxPaletteForTheme
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.git.EditorTextActions
import kotlinx.coroutines.launch


private val QUICK_SYMBOLS = listOf(
    "Tab" to "    ",
    "{" to "{",
    "}" to "}",
    "(" to "(",
    ")" to ")",
    "[" to "[",
    "]" to "]",
    "<" to "<",
    ">" to ">",
    "=" to "=",
    "\"" to "\"",
    "'" to "'",
    ":" to ":",
    ";" to ";",
    "/" to "/",
    "_" to "_",
    "-" to "-",
    "$" to "$",
)

@Composable
internal fun EditorFindReplaceBar(
    textFieldValue: TextFieldValue,
    findQuery: String,
    replaceQuery: String,
    matchCase: Boolean,
    useRegex: Boolean,
    currentMatchIndex: Int,
    fontSizeSp: Int,
    onFindQueryChange: (String) -> Unit,
    onReplaceQueryChange: (String) -> Unit,
    onToggleMatchCase: () -> Unit,
    onToggleUseRegex: () -> Unit,
    onFontSizeChange: (Int) -> Unit,
    onSelectMatch: (index: Int, range: IntRange) -> Unit,
    onPushEdit: (TextFieldValue) -> Unit,
) {
    val regexInvalid = remember(useRegex, findQuery) { useRegex && !EditorTextActions.isValidRegex(findQuery) }
    val matchRanges = remember(textFieldValue.text, findQuery, matchCase, useRegex) {
        EditorTextActions.findMatchRanges(
            text = textFieldValue.text,
            query = findQuery,
            ignoreCase = !matchCase,
            useRegex = useRegex,
        )
    }
    Surface(tonalElevation = 1.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = findQuery,
                    onValueChange = onFindQueryChange,
                    label = { Text(if (regexInvalid) "Invalid regex" else "Find (${matchRanges.size})") },
                    isError = regexInvalid,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = replaceQuery,
                    onValueChange = onReplaceQueryChange,
                    label = { Text("Replace") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = matchCase,
                    onClick = onToggleMatchCase,
                    label = { Text("Aa") },
                )
                FilterChip(
                    selected = useRegex,
                    onClick = onToggleUseRegex,
                    label = { Text(".*") },
                )
                OutlinedButton(
                    onClick = { onFontSizeChange((fontSizeSp - 1).coerceAtLeast(10)) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) { Text("A-") }
                OutlinedButton(
                    onClick = { onFontSizeChange((fontSizeSp + 1).coerceAtMost(22)) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) { Text("A+") }
                TextButton(
                    onClick = {
                        if (matchRanges.isNotEmpty()) {
                            val nextIdx = (currentMatchIndex - 1 + matchRanges.size) % matchRanges.size
                            onSelectMatch(nextIdx, matchRanges[nextIdx])
                        }
                    },
                    enabled = matchRanges.isNotEmpty(),
                ) { Text("Prev") }
                TextButton(
                    onClick = {
                        if (matchRanges.isNotEmpty()) {
                            val nextIdx = (currentMatchIndex + 1) % matchRanges.size
                            onSelectMatch(nextIdx, matchRanges[nextIdx])
                        }
                    },
                    enabled = matchRanges.isNotEmpty(),
                ) { Text("Next") }
                TextButton(
                    onClick = {
                        val r = matchRanges.getOrNull(currentMatchIndex) ?: matchRanges.firstOrNull()
                        if (findQuery.isNotEmpty() && r != null) {
                            val replaced = textFieldValue.text.substring(0, r.first) + replaceQuery + textFieldValue.text.substring(r.last + 1)
                            onPushEdit(TextFieldValue(replaced, TextRange(r.first + replaceQuery.length)))
                        }
                    },
                    enabled = matchRanges.isNotEmpty(),
                ) { Text("Replace") }
                FilledTonalButton(
                    onClick = {
                        if (findQuery.isNotEmpty() && !regexInvalid) {
                            val replaced = EditorTextActions.replaceAllMatches(
                                text = textFieldValue.text,
                                query = findQuery,
                                replacement = replaceQuery,
                                ignoreCase = !matchCase,
                                useRegex = useRegex,
                            )
                            onPushEdit(TextFieldValue(replaced, TextRange(replaced.length)))
                        }
                    },
                    enabled = matchRanges.isNotEmpty(),
                ) { Text("All") }
            }
        }
    }
}

@Composable
internal fun EditorStatusBar(
    textFieldValue: TextFieldValue,
    sessionPath: String,
    remoteTree: List<io.commitship.core.github.GitTreeEntry>,
) {
    val cursorPos = textFieldValue.selection.start.coerceIn(0, textFieldValue.text.length)
    val (cursorLine, cursorCol) = remember(textFieldValue.text, cursorPos) {
        val text = textFieldValue.text
        var ln = 1
        var lastNl = -1
        for (idx in 0 until cursorPos) {
            if (text[idx] == '\n') {
                ln++
                lastNl = idx
            }
        }
        val col = if (lastNl < 0) cursorPos + 1 else cursorPos - lastNl
        ln to col
    }
    val eolLabel = remember(textFieldValue.text) {
        if (textFieldValue.text.contains("\r\n")) "CRLF" else "LF"
    }
    val gitModeLabel = remember(sessionPath, remoteTree) {
        remoteTree.firstOrNull { it.path == sessionPath }?.mode
            ?: if (sessionPath.endsWith(".sh") || sessionPath.endsWith("gradlew")) "100755" else "100644"
    }
    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Ln $cursorLine, Col $cursorCol",
                style = MonoCodeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "UTF-8 · $eolLabel · $gitModeLabel",
                style = MonoCodeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun EditorTouchActionBar(
    textFieldValue: TextFieldValue,
    sessionPath: String,
    onMoveCursor: (Int) -> Unit,
    onMoveCursorVertical: (Int) -> Unit,
    onApplyTextResult: (io.commitship.core.git.TextEditResult) -> Unit,
    onPushEdit: (TextFieldValue) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    Surface(tonalElevation = 3.dp) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AccessoryKey("←") { onMoveCursor(-1) }
                AccessoryKey("→") { onMoveCursor(1) }
                AccessoryKey("↑") { onMoveCursorVertical(-1) }
                AccessoryKey("↓") { onMoveCursorVertical(1) }
                AccessoryKey("//") {
                    onApplyTextResult(
                        EditorTextActions.toggleLineComment(
                            textFieldValue.text,
                            textFieldValue.selection.start,
                            sessionPath,
                        )
                    )
                }
                AccessoryKey("Dup") {
                    onApplyTextResult(
                        EditorTextActions.duplicateLine(
                            textFieldValue.text,
                            textFieldValue.selection.start,
                        )
                    )
                }
                IconButton(
                    onClick = {
                        val sel = textFieldValue.selection
                        if (!sel.collapsed) {
                            val s = textFieldValue.text.substring(sel.min, sel.max)
                            clipboard.setText(AnnotatedString(s))
                        }
                    },
                    modifier = Modifier.size(30.dp),
                ) { Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp)) }
                IconButton(
                    onClick = {
                        val sel = textFieldValue.selection
                        if (!sel.collapsed) {
                            val s = textFieldValue.text.substring(sel.min, sel.max)
                            clipboard.setText(AnnotatedString(s))
                            val updated = textFieldValue.text.removeRange(sel.min, sel.max)
                            onPushEdit(TextFieldValue(updated, TextRange(sel.min)))
                        }
                    },
                    modifier = Modifier.size(30.dp),
                ) { Icon(Icons.Default.ContentCut, contentDescription = "Cut", modifier = Modifier.size(16.dp)) }
                IconButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text ?: return@IconButton
                        val sel = textFieldValue.selection
                        val updated = textFieldValue.text.substring(0, sel.min) + pasted + textFieldValue.text.substring(sel.max)
                        onPushEdit(TextFieldValue(updated, TextRange(sel.min + pasted.length)))
                    },
                    modifier = Modifier.size(30.dp),
                ) { Icon(Icons.Default.ContentPaste, contentDescription = "Paste", modifier = Modifier.size(16.dp)) }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                QUICK_SYMBOLS.forEach { (label, snippet) ->
                    AccessoryKey(label) {
                        onApplyTextResult(
                            EditorTextActions.insertOrSurround(
                                text = textFieldValue.text,
                                selectionStart = textFieldValue.selection.start,
                                selectionEnd = textFieldValue.selection.end,
                                symbol = snippet,
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EditorUnsavedExitDialog(
    fileName: String,
    onSaveAndContinue: () -> Unit,
    onDiscardAndContinue: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Unsaved changes") },
        text = {
            Text("You have unsaved edits in $fileName. Save and stage them before leaving?")
        },
        confirmButton = {
            Button(onClick = onSaveAndContinue) {
                Text("Save & continue")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDiscardAndContinue) {
                    Text("Discard")
                }
                TextButton(onClick = onCancel) {
                    Text("Cancel")
                }
            }
        },
    )
}
