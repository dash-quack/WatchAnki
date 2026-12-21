package com.watchanki.wear.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButton
import androidx.wear.compose.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import com.watchanki.shared.parser.AudioRef
import com.watchanki.shared.parser.CardBlock
import com.watchanki.shared.parser.InlineToken
import com.watchanki.shared.parser.ParsedCardContent
import com.watchanki.wear.ui.theme.WatchAnkiColors
import kotlinx.coroutines.flow.StateFlow
import java.io.File

private val WORD_CHUNK_REGEX = Regex("""\S+\s*|\s+""")
private val CARD_IMAGE_SIZE = Size(420, 420)
private val LIGHTBOX_IMAGE_SIZE = Size(900, 900)

private data class AdaptiveTypeScale(
    val bodySp: TextUnit,
    val rubySp: TextUnit,
    val lineHeightSp: TextUnit,
)

private fun adaptiveScaleFor(plainTextLength: Int): AdaptiveTypeScale = when {
    plainTextLength <= 6 -> AdaptiveTypeScale(bodySp = 24.sp, rubySp = 11.sp, lineHeightSp = 28.sp)
    plainTextLength <= 20 -> AdaptiveTypeScale(bodySp = 19.sp, rubySp = 9.5.sp, lineHeightSp = 23.sp)
    else -> AdaptiveTypeScale(bodySp = 14.5.sp, rubySp = 8.5.sp, lineHeightSp = 18.sp)
}

private sealed interface PreparedFlowItem {
    data class Ruby(
        val base: String,
        val reading: String,
        val bold: Boolean,
        val italic: Boolean,
    ) : PreparedFlowItem

    data class TextChunk(
        val text: String,
        val bold: Boolean,
        val italic: Boolean,
        val underline: Boolean,
        val color: Color,
    ) : PreparedFlowItem

    data class Cloze(val text: String, val revealed: Boolean) : PreparedFlowItem
    data class Math(val text: String) : PreparedFlowItem
}

@Composable
fun RichCardRenderer(
    content: ParsedCardContent,
    resolvedImages: Map<String, File>,
    resolveMediaFile: (String) -> File?,
    playingLabelFlow: StateFlow<String?>,
    onPlayAudio: (AudioRef) -> Unit,
    modifier: Modifier = Modifier,
    maxImageHeight: Dp = 110.dp,
) {
    val scale = remember(content.plainTextLength) { adaptiveScaleFor(content.plainTextLength) }
    var zoomedImage by remember { mutableStateOf<File?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (content.audioFiles.isNotEmpty()) {
            AudioPillsRow(
                audioFiles = content.audioFiles,
                playingLabelFlow = playingLabelFlow,
                onPlayAudio = onPlayAudio,
            )
        }

        content.blocks.forEach { block ->
            when (block) {
                is CardBlock.ParagraphBlock -> ParagraphRenderer(
                    tokens = block.tokens,
                    scale = scale,
                )

                is CardBlock.ImageBlock -> {
                    val file = resolvedImages[block.filename]
                        ?: remember(block.filename) { resolveMediaFile(block.filename) }
                    if (file != null) {
                        CardImage(
                            file = file,
                            contentDescription = block.filename,
                            maxHeight = maxImageHeight,
                            onClick = { zoomedImage = file },
                        )
                    } else {
                        Text(
                            text = "[Image: ${block.filename}]",
                            fontSize = 10.sp,
                            color = WatchAnkiColors.TextFurigana,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                is CardBlock.DividerBlock -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(1.dp)
                            .background(WatchAnkiColors.SurfaceSubtle),
                    )
                }

                is CardBlock.MathBlock -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(WatchAnkiColors.SurfaceSubtle)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = block.text,
                            fontFamily = FontFamily.Serif,
                            fontSize = 13.sp,
                            color = WatchAnkiColors.TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }

    zoomedImage?.let { file ->
        FullscreenImageLightbox(
            file = file,
            onDismiss = { zoomedImage = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AudioPillsRow(
    audioFiles: List<AudioRef>,
    playingLabelFlow: StateFlow<String?>,
    onPlayAudio: (AudioRef) -> Unit,
) {
    val playingLabel by playingLabelFlow.collectAsStateWithLifecycle()
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        audioFiles.forEachIndexed { idx, ref ->
            val label = when (ref) {
                is AudioRef.SoundFile -> if (audioFiles.size == 1) "Play" else "Audio ${idx + 1}"
                is AudioRef.TtsSegment -> "Speak"
            }
            val active = when (ref) {
                is AudioRef.SoundFile -> playingLabel == ref.filename
                is AudioRef.TtsSegment -> playingLabel == ref.text.take(18)
            }
            AudioPill(
                label = label,
                active = active,
                onClick = { onPlayAudio(ref) },
            )
        }
    }
}

@Composable
private fun CardImage(
    file: File,
    contentDescription: String,
    maxHeight: Dp,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val request = remember(context, file) {
        ImageRequest.Builder(context)
            .data(file)
            .size(CARD_IMAGE_SIZE)
            .precision(Precision.INEXACT)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .heightIn(max = maxHeight)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    )
}

/**
 * Fast-path paragraph renderer:
 * - Plain / styled / inline-math paragraphs render as a **single** `Text` with `AnnotatedString`.
 * - Paragraphs containing furigana (`RubyToken`) or cloze pills use `FlowRow` with memoized,
 *   whitespace-merged word chunks (~2x fewer layout nodes than separate word+space nodes).
 */
@Composable
private fun ParagraphRenderer(
    tokens: List<InlineToken>,
    scale: AdaptiveTypeScale,
) {
    val hasComplexInline = remember(tokens) {
        tokens.any { it is InlineToken.RubyToken || it is InlineToken.ClozeToken }
    }

    if (!hasComplexInline) {
        val annotated = remember(tokens, scale) {
            buildAnnotatedString {
                for (token in tokens) {
                    when (token) {
                        is InlineToken.TextToken -> {
                            val color = parseHexColor(token.colorHex) ?: WatchAnkiColors.TextPrimary
                            val start = length
                            append(token.text)
                            addStyle(
                                style = SpanStyle(
                                    color = color,
                                    fontWeight = if (token.bold) FontWeight.Bold else null,
                                    fontStyle = if (token.italic) FontStyle.Italic else null,
                                    textDecoration = if (token.underline) TextDecoration.Underline else null,
                                ),
                                start = start,
                                end = length,
                            )
                        }
                        is InlineToken.MathToken -> {
                            val start = length
                            append(token.text)
                            addStyle(
                                style = SpanStyle(
                                    fontFamily = FontFamily.Serif,
                                    fontSize = scale.bodySp * 0.92f,
                                    color = WatchAnkiColors.TextPrimary,
                                ),
                                start = start,
                                end = length,
                            )
                        }
                        is InlineToken.RubyToken,
                        is InlineToken.ClozeToken,
                        -> Unit
                    }
                }
            }
        }
        Text(
            text = annotated,
            fontSize = scale.bodySp,
            lineHeight = scale.lineHeightSp,
            color = WatchAnkiColors.TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        RubyFlowParagraph(tokens = tokens, scale = scale)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RubyFlowParagraph(
    tokens: List<InlineToken>,
    scale: AdaptiveTypeScale,
) {
    val items = remember(tokens) {
        buildList {
            for (token in tokens) {
                when (token) {
                    is InlineToken.RubyToken -> add(
                        PreparedFlowItem.Ruby(token.base, token.reading, token.bold, token.italic),
                    )
                    is InlineToken.TextToken -> {
                        val color = parseHexColor(token.colorHex) ?: WatchAnkiColors.TextPrimary
                        WORD_CHUNK_REGEX.findAll(token.text).forEach { match ->
                            val chunk = match.value
                            if (chunk.isNotEmpty()) {
                                add(
                                    PreparedFlowItem.TextChunk(
                                        text = chunk,
                                        bold = token.bold,
                                        italic = token.italic,
                                        underline = token.underline,
                                        color = color,
                                    ),
                                )
                            }
                        }
                    }
                    is InlineToken.ClozeToken -> add(
                        PreparedFlowItem.Cloze(token.text, token.revealed),
                    )
                    is InlineToken.MathToken -> add(
                        PreparedFlowItem.Math(token.text),
                    )
                }
            }
        }
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.Bottom,
    ) {
        items.forEach { item ->
            when (item) {
                is PreparedFlowItem.Ruby -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 1.dp),
                    ) {
                        Text(
                            text = item.reading,
                            fontSize = scale.rubySp,
                            lineHeight = scale.rubySp * 1.15f,
                            color = WatchAnkiColors.TextFurigana,
                            maxLines = 1,
                        )
                        Text(
                            text = item.base,
                            fontSize = scale.bodySp,
                            lineHeight = scale.lineHeightSp,
                            fontWeight = if (item.bold) FontWeight.Bold else FontWeight.Normal,
                            fontStyle = if (item.italic) FontStyle.Italic else FontStyle.Normal,
                            color = WatchAnkiColors.TextPrimary,
                        )
                    }
                }

                is PreparedFlowItem.TextChunk -> {
                    Text(
                        text = item.text,
                        fontSize = scale.bodySp,
                        lineHeight = scale.lineHeightSp,
                        fontWeight = if (item.bold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (item.italic) FontStyle.Italic else FontStyle.Normal,
                        textDecoration = if (item.underline) TextDecoration.Underline else TextDecoration.None,
                        color = item.color,
                    )
                }

                is PreparedFlowItem.Cloze -> {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (item.revealed) {
                                    WatchAnkiColors.AccentPrimary.copy(alpha = 0.22f)
                                } else {
                                    WatchAnkiColors.SurfaceSubtle
                                },
                            )
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = item.text,
                            fontSize = scale.bodySp,
                            lineHeight = scale.lineHeightSp,
                            fontWeight = FontWeight.SemiBold,
                            color = WatchAnkiColors.AccentPrimary,
                        )
                    }
                }

                is PreparedFlowItem.Math -> {
                    Text(
                        text = item.text,
                        fontFamily = FontFamily.Serif,
                        fontSize = scale.bodySp * 0.92f,
                        lineHeight = scale.lineHeightSp,
                        color = WatchAnkiColors.TextPrimary,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (active) WatchAnkiColors.AccentPrimary.copy(alpha = 0.25f) else WatchAnkiColors.SurfaceSubtle
    val fg = if (active) WatchAnkiColors.AccentPrimary else WatchAnkiColors.TextPrimary
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = WatchAnkiIcons.VolumeUp,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun FullscreenImageLightbox(
    file: File,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val request = remember(context, file) {
        ImageRequest.Builder(context)
            .data(file)
            .size(LIGHTBOX_IMAGE_SIZE)
            .precision(Precision.INEXACT)
            .build()
    }
    var scale by remember { mutableFloatStateOf(1f) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 3.5f)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = request,
                contentDescription = file.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(scaleX = scale, scaleY = scale),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp),
            ) {
                Icon(
                    imageVector = WatchAnkiIcons.Close,
                    contentDescription = "Close",
                    tint = WatchAnkiColors.TextPrimary,
                )
            }
        }
    }
}

private fun parseHexColor(raw: String?): Color? {
    if (raw.isNullOrBlank()) return null
    return runCatching {
        Color(android.graphics.Color.parseColor(raw))
    }.getOrNull()
}
