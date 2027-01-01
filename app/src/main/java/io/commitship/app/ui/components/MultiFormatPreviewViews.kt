package io.commitship.app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.commitship.app.ui.theme.LocalDiffColors
import io.commitship.app.ui.theme.MonoCodeStyle
import io.commitship.core.git.DelimitedTableParser
import io.commitship.core.git.JsonPreviewFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val RASTER_IMAGE_EXTENSIONS: Set<String> = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")

private val SVG_SCRIPT_REGEX = Regex(
    "<script\\b[^>]*>.*?</script>",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
)

private sealed interface DecodedRasterState {
    data object Loading : DecodedRasterState
    data class Ready(val bitmap: ImageBitmap, val width: Int, val height: Int) : DecodedRasterState
    data object Failed : DecodedRasterState
}

@Composable
fun RasterImagePreview(
    bytes: ByteArray,
    fileName: String,
    modifier: Modifier = Modifier,
) {
    var backdrop by remember { mutableStateOf("Checker") }

    val decodedState by produceState<DecodedRasterState>(
        initialValue = DecodedRasterState.Loading,
        key1 = bytes,
    ) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                val origW = bounds.outWidth
                val origH = bounds.outHeight
                if (origW <= 0 || origH <= 0) return@runCatching DecodedRasterState.Failed

                var sample = 1
                while ((origW / sample) > 2048 || (origH / sample) > 2048) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    ?: return@runCatching DecodedRasterState.Failed
                DecodedRasterState.Ready(bmp.asImageBitmap(), origW, origH)
            }.getOrElse { DecodedRasterState.Failed }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val sizeLabel = remember(bytes.size) {
                when {
                    bytes.size >= 1024 * 1024 -> "%.1f MB".format(bytes.size / (1024.0 * 1024.0))
                    bytes.size >= 1024 -> "${bytes.size / 1024} KB"
                    else -> "${bytes.size} B"
                }
            }
            val dims = when (val st = decodedState) {
                is DecodedRasterState.Ready -> "${st.width}×${st.height} px · $sizeLabel"
                else -> sizeLabel
            }
            Text(
                text = dims,
                style = MonoCodeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            BackdropSelectorRow(selected = backdrop, onSelect = { backdrop = it })
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                when (backdrop) {
                    "Light" -> Box(Modifier.fillMaxSize().background(Color(0xFFFFFFFF)))
                    "Dark" -> Box(Modifier.fillMaxSize().background(Color(0xFF101415)))
                    else -> CheckerboardBackdrop(Modifier.fillMaxSize())
                }
                when (val st = decodedState) {
                    DecodedRasterState.Loading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                    is DecodedRasterState.Ready -> {
                        Image(
                            bitmap = st.bitmap,
                            contentDescription = fileName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                        )
                    }
                    DecodedRasterState.Failed -> {
                        Text(
                            text = "Unable to decode image ($fileName).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BackdropSelectorRow(
    selected: String,
    onSelect: (String) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Checker", "Light", "Dark").forEach { mode ->
            val active = selected == mode
            Surface(
                onClick = { onSelect(mode) },
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                shape = CircleShape,
                border = if (active) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    text = mode,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun CheckerboardBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val tile = 16.dp.toPx()
        val light = Color(0xFFE5E7EB)
        val dark = Color(0xFFCBD5E1)
        val cols = (size.width / tile).toInt() + 1
        val rows = (size.height / tile).toInt() + 1
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) light else dark,
                    topLeft = Offset(c * tile, r * tile),
                    size = Size(tile, tile),
                )
            }
        }
    }
}

@Composable
fun DelimitedTablePreview(
    sourceText: String,
    delimiter: Char,
    modifier: Modifier = Modifier,
) {
    val table = remember(sourceText, delimiter) {
        DelimitedTableParser.parse(sourceText, delimiter)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val badge = buildString {
            append("${table.headers.size} col(s) · ${table.totalRowCount} row(s)")
            if (table.truncated) append(" (showing first ${table.rows.size})")
        }
        Text(
            text = badge,
            style = MonoCodeStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (table.headers.isEmpty()) {
            Text(
                text = "No tabular rows found.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return
        }
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    table.headers.forEach { header ->
                        Text(
                            text = header,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.widthIn(min = 90.dp, max = 220.dp),
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                table.rows.forEachIndexed { idx, row ->
                    val rowBg = if (idx % 2 == 1) {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    } else {
                        Color.Transparent
                    }
                    Row(
                        modifier = Modifier
                            .background(rowBg)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        row.forEach { cell ->
                            Text(
                                text = cell,
                                style = MonoCodeStyle,
                                modifier = Modifier.widthIn(min = 90.dp, max = 220.dp),
                            )
                        }
                    }
                    if (idx < table.rows.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

@Composable
fun JsonStructuredPreview(
    sourceText: String,
    isJsonLines: Boolean,
    modifier: Modifier = Modifier,
) {
    val result = remember(sourceText, isJsonLines) {
        JsonPreviewFormatter.format(sourceText, isJsonLines)
    }
    val diffColors = LocalDiffColors.current
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = if (result.valid) diffColors.ciPassBg else diffColors.ciFailBg,
                shape = CircleShape,
            ) {
                Text(
                    text = result.summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (result.valid) diffColors.ciPass else diffColors.ciFail,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            if (result.valid && result.formattedText.isNotEmpty()) {
                IconButton(
                    onClick = { clipboard.setText(AnnotatedString(result.formattedText)) },
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = "Copy formatted JSON",
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        val err = result.error
        if (!err.isNullOrBlank()) {
            Text(
                text = err,
                style = MonoCodeStyle,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                Text(
                    text = result.formattedText.take(25000),
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

fun renderBackdropSvgToHtml(svg: String, backdrop: String): String {
    val safeSvg = svg.replace(SVG_SCRIPT_REGEX, "")
    val bgCss = when (backdrop) {
        "Light" -> "background:#ffffff;"
        "Dark" -> "background:#101415;"
        else -> "background-color:#e5e7eb;background-image:linear-gradient(45deg,#cbd5e1 25%,transparent 25%),linear-gradient(-45deg,#cbd5e1 25%,transparent 25%),linear-gradient(45deg,transparent 75%,#cbd5e1 75%),linear-gradient(-45deg,transparent 75%,#cbd5e1 75%);background-size:20px 20px;background-position:0 0,0 10px,10px -10px,-10px 0;"
    }
    return """
        <!DOCTYPE html>
        <html>
        <head>
        <meta name="viewport" content="width=device-width, initial-scale=1.0">
        <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; img-src data:;">
        <style>
        html,body{margin:0;padding:16px;min-height:100vh;box-sizing:border-box;display:flex;align-items:center;justify-content:center;$bgCss}
        svg{max-width:100%;max-height:85vh;height:auto;}
        </style>
        </head>
        <body>$safeSvg</body>
        </html>
    """.trimIndent()
}
