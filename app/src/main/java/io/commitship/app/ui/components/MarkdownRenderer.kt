package io.commitship.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.git.MarkdownBlock
import io.commitship.core.git.MarkdownInlineSpan
import io.commitship.core.git.MarkdownParser

/**
 * Shared pure-Compose GitHub Flavored Markdown renderer for Explore READMEs,
 * GitHub Hub PR/Issue/Release bodies, and in-app Markdown previews.
 * Strictly offline (zero remote image loads) with safe HTTPS-only clickable links.
 */
@Composable
fun ComposeMarkdownView(
    markdown: String,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialCharLimit: Int = 6000,
) {
    var expanded by remember(markdown) { mutableStateOf(false) }
    val isTruncated = !expanded && markdown.length > initialCharLimit
    val visibleText = remember(markdown, expanded, initialCharLimit) {
        if (isTruncated) markdown.take(initialCharLimit) else markdown
    }
    val blocks = remember(visibleText) { MarkdownParser.parseBlocks(visibleText) }
    val clipboard = LocalClipboardManager.current

    val primaryColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val codeFg = MaterialTheme.colorScheme.onSurface
    val bodyStyle = MaterialTheme.typography.bodySmall

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        2 -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = primaryColor)
                        3 -> MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        else -> MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                    }
                    InlineMarkdownText(
                        text = block.text,
                        style = style,
                        primaryColor = primaryColor,
                        codeBg = codeBg,
                        codeFg = codeFg,
                        onOpenUrl = onOpenUrl,
                    )
                    if (block.level <= 2) {
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }

                is MarkdownBlock.CodeBlock -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = block.language.ifBlank { "code" },
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                IconButton(
                                    onClick = { clipboard.setText(AnnotatedString(block.code)) },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = "Copy code block",
                                        modifier = Modifier.size(15.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(10.dp),
                            ) {
                                Text(
                                    text = block.code,
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                is MarkdownBlock.Quote -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(primaryColor),
                            )
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                block.lines.forEach { qLine ->
                                    InlineMarkdownText(
                                        text = qLine,
                                        style = bodyStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                        primaryColor = primaryColor,
                                        codeBg = MaterialTheme.colorScheme.surface,
                                        codeFg = codeFg,
                                        onOpenUrl = onOpenUrl,
                                    )
                                }
                            }
                        }
                    }
                }

                is MarkdownBlock.BulletItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val isChecked = block.checked
                        if (isChecked != null) {
                            Icon(
                                imageVector = if (isChecked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                contentDescription = if (isChecked) "Checked" else "Unchecked",
                                tint = if (isChecked) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp).padding(top = 1.dp),
                            )
                        } else {
                            Text(
                                text = "•",
                                style = bodyStyle.copy(fontWeight = FontWeight.Bold),
                                color = primaryColor,
                            )
                        }
                        InlineMarkdownText(
                            text = block.text,
                            style = bodyStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                            primaryColor = primaryColor,
                            codeBg = codeBg,
                            codeFg = codeFg,
                            onOpenUrl = onOpenUrl,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.OrderedItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${block.number}.",
                            style = MonoCodeStyle,
                            color = primaryColor,
                        )
                        InlineMarkdownText(
                            text = block.text,
                            style = bodyStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                            primaryColor = primaryColor,
                            codeBg = codeBg,
                            codeFg = codeFg,
                            onOpenUrl = onOpenUrl,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.Table -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            Row(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                block.headers.forEach { header ->
                                    Text(
                                        text = header,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.widthIn(min = 90.dp, max = 200.dp),
                                    )
                                }
                            }
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            block.rows.forEachIndexed { idx, row ->
                                val rowBg = if (idx % 2 == 1) {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                } else {
                                    Color.Transparent
                                }
                                Row(
                                    modifier = Modifier
                                        .background(rowBg)
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    row.forEach { cell ->
                                        InlineMarkdownText(
                                            text = cell,
                                            style = bodyStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                                            primaryColor = primaryColor,
                                            codeBg = codeBg,
                                            codeFg = codeFg,
                                            onOpenUrl = onOpenUrl,
                                            modifier = Modifier.widthIn(min = 90.dp, max = 200.dp),
                                        )
                                    }
                                }
                                if (idx < block.rows.lastIndex) {
                                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }

                is MarkdownBlock.Divider -> {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }

                is MarkdownBlock.Paragraph -> {
                    InlineMarkdownText(
                        text = block.text,
                        style = bodyStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                        primaryColor = primaryColor,
                        codeBg = codeBg,
                        codeFg = codeFg,
                        onOpenUrl = onOpenUrl,
                    )
                }
            }
        }

        if (isTruncated) {
            val sizeKb = ((markdown.length + 1023) / 1024).coerceAtLeast(1)
            OutlinedButton(
                onClick = { expanded = true },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Show full document (~$sizeKb KB)")
            }
        }
    }
}

@Composable
private fun InlineMarkdownText(
    text: String,
    style: TextStyle,
    primaryColor: Color,
    codeBg: Color,
    codeFg: Color,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spans = remember(text) { MarkdownParser.parseInline(text) }
    val annotated = remember(spans, primaryColor, codeBg, codeFg) {
        buildAnnotatedString {
            spans.forEach { span ->
                when (span) {
                    is MarkdownInlineSpan.Plain -> append(span.text)
                    is MarkdownInlineSpan.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(span.text)
                    }
                    is MarkdownInlineSpan.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(span.text)
                    }
                    is MarkdownInlineSpan.Strikethrough -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        append(span.text)
                    }
                    is MarkdownInlineSpan.InlineCode -> withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBg,
                            color = codeFg,
                        )
                    ) {
                        append(" ${span.code} ")
                    }
                    is MarkdownInlineSpan.Link -> {
                        val safeHttps = span.url.startsWith("https://", ignoreCase = true)
                        if (safeHttps) {
                            withLink(
                                LinkAnnotation.Clickable(
                                    tag = "md_link",
                                    styles = TextLinkStyles(
                                        style = SpanStyle(
                                            color = primaryColor,
                                            textDecoration = TextDecoration.Underline,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    ),
                                    linkInteractionListener = { onOpenUrl(span.url) },
                                )
                            ) {
                                append(span.label)
                            }
                        } else {
                            withStyle(SpanStyle(color = primaryColor)) {
                                append(span.label)
                            }
                        }
                    }
                }
            }
        }
    }
    Text(
        text = annotated,
        style = style,
        modifier = modifier,
    )
}
