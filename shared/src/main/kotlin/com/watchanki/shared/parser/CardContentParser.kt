package com.watchanki.shared.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

sealed interface AudioRef {
    data class SoundFile(val filename: String) : AudioRef
    data class TtsSegment(val lang: String?, val text: String) : AudioRef
}

sealed interface CardBlock {
    data class ParagraphBlock(val tokens: List<InlineToken>) : CardBlock
    data class ImageBlock(val filename: String) : CardBlock
    data object DividerBlock : CardBlock
    data class MathBlock(val text: String) : CardBlock
}

sealed interface InlineToken {
    data class TextToken(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val colorHex: String? = null,
    ) : InlineToken

    data class RubyToken(
        val base: String,
        val reading: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
    ) : InlineToken

    data class ClozeToken(
        val text: String,
        val revealed: Boolean,
    ) : InlineToken

    data class MathToken(val text: String) : InlineToken
}

data class ParsedCardContent(
    val blocks: List<CardBlock>,
    val audioFiles: List<AudioRef>,
    val imageFiles: List<String>,
    val plainTextLength: Int,
)

object CardContentParser {

    private val SOUND_TAG_REGEX = Regex("""\[sound:([^\]]+)]""", RegexOption.IGNORE_CASE)
    private val TTS_TAG_REGEX = Regex(
        """\[anki:tts([^\]]*)](.*?)\[/anki:tts]""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val TTS_LANG_REGEX = Regex("""lang\s*=\s*["']?([A-Za-z_-]+)""", RegexOption.IGNORE_CASE)
    private val ANSWER_DIVIDER_REGEX = Regex("""<hr\b[^>]*\bid\s*=\s*["']?answer["']?[^>]*/?>""", RegexOption.IGNORE_CASE)

    private val DISPLAY_MATH_REGEX = Regex(
        """\\\[(.*?)\\]|\[latex](.*?)\[/latex]""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val INLINE_MATH_REGEX = Regex(
        """\\\((.*?)\\\)|\[\$](.*?)\[/\$]""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    // Matches a Kanji/CJK-ideograph run (plus optional trailing okurigana immediately before `[`).
    // Examples: "日本語[にほんご]を勉強[べんきょう]する" and "食べる[たべる]".
    // If both base and reading share a trailing hiragana suffix (okurigana), it is separated cleanly.
    private val BRACKET_RUBY_REGEX = Regex("""([\u3400-\u4DBF\u4E00-\u9FFF\uF900-\uFAFF々〆〇ヶ]+[\u3040-\u309F]*)\[([^\]\r\n]+)]""")

    private val COLOR_STYLE_REGEX = Regex("""color\s*:\s*(#[0-9a-fA-F]{3,8})""", RegexOption.IGNORE_CASE)
    private val STYLE_TAG_REGEX = Regex(
        """<style\b[^>]*>.*?</style>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val SCRIPT_TAG_REGEX = Regex(
        """<script\b[^>]*>.*?</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val WHITESPACE_RUN_REGEX = Regex("""[ \t\r\n]+""")
    private val IMG_SRC_REGEX = Regex(
        """<img\b[^>]*?\bsrc\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""",
        RegexOption.IGNORE_CASE,
    )

    private val BLOCK_TAGS = setOf(
        "div", "p", "li", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "tr", "ul", "ol", "table",
    )

    private const val DISPLAY_MATH_PLACEHOLDER_PREFIX = "\u0000WATCHANKI_MATH_BLK_"
    private const val INLINE_MATH_PLACEHOLDER_PREFIX = "\u0000WATCHANKI_MATH_INL_"
    private const val PLACEHOLDER_SUFFIX = "\u0000"
    private val INLINE_MATH_PLACEHOLDER_REGEX = Regex(
        Regex.escape(INLINE_MATH_PLACEHOLDER_PREFIX) + """(\d+)""" + Regex.escape(PLACEHOLDER_SUFFIX),
    )

    /**
     * Extracts the back portion after `<hr id=answer>` when [hideFront] is true.
     * Falls back to the full [backHtml] if no answer divider is present.
     */
    fun extractBackBody(backHtml: String, hideFront: Boolean = true): String {
        if (!hideFront) return backHtml
        val match = ANSWER_DIVIDER_REGEX.find(backHtml) ?: return backHtml
        val after = backHtml.substring(match.range.last + 1).trim()
        return if (after.isNotEmpty()) after else backHtml
    }

    /**
     * Extracts all media filenames (`[sound:...]` and `<img src="...">`) referenced in raw HTML.
     */
    fun extractMediaFilenames(vararg htmlSnippets: String): List<String> {
        val result = linkedSetOf<String>()
        for (html in htmlSnippets) {
            if (html.isEmpty()) continue
            if ('[' in html) {
                SOUND_TAG_REGEX.findAll(html).forEach { match ->
                    val name = match.groupValues[1].trim()
                    if (name.isNotEmpty()) result += name
                }
            }
            if (html.contains("<img", ignoreCase = true)) {
                IMG_SRC_REGEX.findAll(html).forEach { match ->
                    val rawSrc = match.groupValues[1].ifEmpty {
                        match.groupValues[2].ifEmpty { match.groupValues[3] }
                    }
                    val src = cleanMediaSrc(rawSrc)
                    if (src.isNotEmpty() && !src.startsWith("http://") && !src.startsWith("https://")) {
                        result += src
                    }
                }
            }
        }
        return result.toList()
    }

    fun parse(rawHtml: String): ParsedCardContent {
        if (rawHtml.isBlank()) {
            return ParsedCardContent(emptyList(), emptyList(), emptyList(), 0)
        }

        val audioFiles = mutableListOf<AudioRef>()
        val imageFiles = mutableListOf<String>()
        val mathBlocks = mutableListOf<String>()
        val mathInlines = mutableListOf<String>()

        // 1. Strip `<style>` / `<script>` early before regex extraction.
        var working = rawHtml
        if (working.contains("<style", ignoreCase = true)) {
            working = working.replace(STYLE_TAG_REGEX, "")
        }
        if (working.contains("<script", ignoreCase = true)) {
            working = working.replace(SCRIPT_TAG_REGEX, "")
        }

        // 2. Extract [anki:tts ...]...[/anki:tts] tags.
        working = TTS_TAG_REGEX.replace(working) { match ->
            val attrs = match.groupValues[1]
            val text = match.groupValues[2].trim()
            val lang = TTS_LANG_REGEX.find(attrs)?.groupValues?.get(1)
            if (text.isNotEmpty()) {
                audioFiles += AudioRef.TtsSegment(lang = lang, text = text)
            }
            ""
        }

        // 3. Extract [sound:...] tags.
        working = SOUND_TAG_REGEX.replace(working) { match ->
            val filename = match.groupValues[1].trim()
            if (filename.isNotEmpty()) {
                audioFiles += AudioRef.SoundFile(filename)
            }
            ""
        }

        // 4. Replace display and inline LaTeX with placeholders so Jsoup won't mangle `<` or `>`.
        working = DISPLAY_MATH_REGEX.replace(working) { match ->
            val latex = match.groupValues[1].ifEmpty { match.groupValues[2] }
            val idx = mathBlocks.size
            mathBlocks += LatexToUnicode.convert(latex)
            "<div data-watchanki-math=\"$idx\"></div>"
        }
        working = INLINE_MATH_REGEX.replace(working) { match ->
            val latex = match.groupValues[1].ifEmpty { match.groupValues[2] }
            val idx = mathInlines.size
            mathInlines += LatexToUnicode.convert(latex)
            "$INLINE_MATH_PLACEHOLDER_PREFIX$idx$PLACEHOLDER_SUFFIX"
        }

        // 5. Parse HTML DOM with Jsoup.
        val doc = Jsoup.parseBodyFragment(working)
        doc.outputSettings().prettyPrint(false)

        val blocks = mutableListOf<CardBlock>()
        val currentTokens = mutableListOf<InlineToken>()

        fun flushParagraph() {
            val trimmed = trimInlineTokens(currentTokens)
            if (trimmed.isNotEmpty()) {
                blocks += CardBlock.ParagraphBlock(trimmed)
            }
            currentTokens.clear()
        }

        fun walkNode(node: Node, style: TextStyle) {
            when (node) {
                is TextNode -> {
                    val raw = node.wholeText
                    if (raw.isEmpty()) return
                    appendTextWithInlineMathAndRuby(raw, style, mathInlines, currentTokens)
                }

                is Element -> {
                    val tag = node.tagName().lowercase()
                    when (tag) {
                        "style", "script", "rp", "head" -> return

                        "br" -> flushParagraph()

                        "hr" -> {
                            flushParagraph()
                            blocks += CardBlock.DividerBlock
                        }

                        "img" -> {
                            val src = cleanMediaSrc(node.attr("src"))
                            if (src.isNotEmpty()) {
                                flushParagraph()
                                imageFiles += src
                                blocks += CardBlock.ImageBlock(src)
                            }
                        }

                        "ruby" -> {
                            val baseSb = StringBuilder()
                            val rtSb = StringBuilder()
                            for (child in node.childNodes()) {
                                when {
                                    child is Element && child.tagName().equals("rt", ignoreCase = true) -> {
                                        rtSb.append(child.text())
                                    }
                                    child is Element && child.tagName().equals("rp", ignoreCase = true) -> Unit
                                    child is Element && child.tagName().equals("rb", ignoreCase = true) -> {
                                        baseSb.append(child.text())
                                    }
                                    child is TextNode -> baseSb.append(child.wholeText)
                                    child is Element -> baseSb.append(child.text())
                                }
                            }
                            val base = baseSb.toString().trim()
                            val reading = rtSb.toString().trim()
                            if (base.isNotEmpty() && reading.isNotEmpty()) {
                                currentTokens += InlineToken.RubyToken(
                                    base = base,
                                    reading = reading,
                                    bold = style.bold,
                                    italic = style.italic,
                                )
                            } else if (base.isNotEmpty()) {
                                currentTokens += InlineToken.TextToken(
                                    text = base,
                                    bold = style.bold,
                                    italic = style.italic,
                                    underline = style.underline,
                                    colorHex = style.colorHex,
                                )
                            }
                        }

                        "div" -> {
                            val mathIdx = node.attr("data-watchanki-math").toIntOrNull()
                            if (mathIdx != null && mathIdx in mathBlocks.indices) {
                                flushParagraph()
                                blocks += CardBlock.MathBlock(mathBlocks[mathIdx])
                            } else {
                                flushParagraph()
                                val childStyle = style.deriveFrom(node)
                                node.childNodes().forEach { walkNode(it, childStyle) }
                                flushParagraph()
                            }
                        }

                        "span" -> {
                            val classes = node.classNames().map { it.lowercase() }.toSet()
                            if ("cloze" in classes || "cloze-inactive" in classes) {
                                val text = node.text().trim()
                                if (text.isNotEmpty()) {
                                    val revealed = "cloze-inactive" in classes ||
                                        (!text.startsWith("[") || !text.endsWith("]"))
                                    currentTokens += InlineToken.ClozeToken(text = text, revealed = revealed)
                                }
                            } else {
                                val childStyle = style.deriveFrom(node)
                                node.childNodes().forEach { walkNode(it, childStyle) }
                            }
                        }

                        "b", "strong" -> {
                            val childStyle = style.deriveFrom(node).copy(bold = true)
                            node.childNodes().forEach { walkNode(it, childStyle) }
                        }

                        "i", "em" -> {
                            val childStyle = style.deriveFrom(node).copy(italic = true)
                            node.childNodes().forEach { walkNode(it, childStyle) }
                        }

                        "u" -> {
                            val childStyle = style.deriveFrom(node).copy(underline = true)
                            node.childNodes().forEach { walkNode(it, childStyle) }
                        }

                        "li" -> {
                            flushParagraph()
                            currentTokens += InlineToken.TextToken("• ", bold = style.bold)
                            val childStyle = style.deriveFrom(node)
                            node.childNodes().forEach { walkNode(it, childStyle) }
                            flushParagraph()
                        }

                        else -> {
                            if (tag in BLOCK_TAGS) {
                                flushParagraph()
                                val childStyle = style.deriveFrom(node)
                                node.childNodes().forEach { walkNode(it, childStyle) }
                                flushParagraph()
                            } else {
                                val childStyle = style.deriveFrom(node)
                                node.childNodes().forEach { walkNode(it, childStyle) }
                            }
                        }
                    }
                }
            }
        }

        doc.body().childNodes().forEach { walkNode(it, TextStyle()) }
        flushParagraph()

        val plainLength = blocks.sumOf { block ->
            when (block) {
                is CardBlock.ParagraphBlock -> block.tokens.sumOf { token ->
                    when (token) {
                        is InlineToken.TextToken -> token.text.length
                        is InlineToken.RubyToken -> token.base.length
                        is InlineToken.ClozeToken -> token.text.length
                        is InlineToken.MathToken -> token.text.length
                    }
                }
                is CardBlock.MathBlock -> block.text.length
                is CardBlock.ImageBlock, CardBlock.DividerBlock -> 0
            }
        }

        return ParsedCardContent(
            blocks = blocks,
            audioFiles = audioFiles,
            imageFiles = imageFiles,
            plainTextLength = plainLength,
        )
    }

    private fun appendTextWithInlineMathAndRuby(
        raw: String,
        style: TextStyle,
        mathInlines: List<String>,
        out: MutableList<InlineToken>,
    ) {
        if (mathInlines.isEmpty()) {
            appendTextWithBracketRuby(raw, style, out)
            return
        }
        var cursor = 0
        for (match in INLINE_MATH_PLACEHOLDER_REGEX.findAll(raw)) {
            if (match.range.first > cursor) {
                appendTextWithBracketRuby(raw.substring(cursor, match.range.first), style, out)
            }
            val idx = match.groupValues[1].toIntOrNull()
            if (idx != null && idx in mathInlines.indices) {
                out += InlineToken.MathToken(mathInlines[idx])
            }
            cursor = match.range.last + 1
        }
        if (cursor < raw.length) {
            appendTextWithBracketRuby(raw.substring(cursor), style, out)
        }
    }

    private fun appendTextWithBracketRuby(
        raw: String,
        style: TextStyle,
        out: MutableList<InlineToken>,
    ) {
        val normalized = if ('\u00A0' in raw) raw.replace('\u00A0', ' ') else raw
        if ('[' !in normalized) {
            if (normalized.isNotEmpty()) {
                out += InlineToken.TextToken(
                    text = normalized,
                    bold = style.bold,
                    italic = style.italic,
                    underline = style.underline,
                    colorHex = style.colorHex,
                )
            }
            return
        }
        var cursor = 0
        for (match in BRACKET_RUBY_REGEX.findAll(normalized)) {
            if (match.range.first > cursor) {
                val plain = normalized.substring(cursor, match.range.first)
                if (plain.isNotEmpty()) {
                    out += InlineToken.TextToken(
                        text = plain,
                        bold = style.bold,
                        italic = style.italic,
                        underline = style.underline,
                        colorHex = style.colorHex,
                    )
                }
            }
            val rawBase = match.groupValues[1]
            val rawReading = match.groupValues[2].trim()
            if (rawReading.isNotEmpty() && !rawReading.startsWith("sound:", ignoreCase = true) && !rawReading.startsWith("anki:", ignoreCase = true)) {
                var base = rawBase
                var reading = rawReading
                val suffixSb = StringBuilder()
                while (base.length > 1 && reading.length > 1 && base.last() == reading.last() && base.last() in '\u3040'..'\u309F') {
                    suffixSb.append(base.last())
                    base = base.dropLast(1)
                    reading = reading.dropLast(1)
                }
                val okurigana = suffixSb.reverse().toString()
                out += InlineToken.RubyToken(
                    base = base,
                    reading = reading,
                    bold = style.bold,
                    italic = style.italic,
                )
                if (okurigana.isNotEmpty()) {
                    out += InlineToken.TextToken(
                        text = okurigana,
                        bold = style.bold,
                        italic = style.italic,
                        underline = style.underline,
                        colorHex = style.colorHex,
                    )
                }
            } else {
                out += InlineToken.TextToken(
                    text = match.value,
                    bold = style.bold,
                    italic = style.italic,
                    underline = style.underline,
                    colorHex = style.colorHex,
                )
            }
            cursor = match.range.last + 1
        }
        if (cursor < normalized.length) {
            val tail = normalized.substring(cursor)
            if (tail.isNotEmpty()) {
                out += InlineToken.TextToken(
                    text = tail,
                    bold = style.bold,
                    italic = style.italic,
                    underline = style.underline,
                    colorHex = style.colorHex,
                )
            }
        }
    }

    private fun trimInlineTokens(tokens: List<InlineToken>): List<InlineToken> {
        if (tokens.isEmpty()) return emptyList()
        val list = tokens.toMutableList()

        // Collapse pure internal whitespace runs inside TextTokens.
        for (i in list.indices) {
            val t = list[i]
            if (t is InlineToken.TextToken) {
                val collapsed = t.text.replace(WHITESPACE_RUN_REGEX, " ")
                list[i] = t.copy(text = collapsed)
            }
        }

        while (list.isNotEmpty()) {
            val first = list.first()
            if (first is InlineToken.TextToken) {
                val trimmed = first.text.trimStart()
                if (trimmed.isEmpty()) list.removeAt(0)
                else {
                    list[0] = first.copy(text = trimmed)
                    break
                }
            } else {
                break
            }
        }

        while (list.isNotEmpty()) {
            val last = list.last()
            if (last is InlineToken.TextToken) {
                val trimmed = last.text.trimEnd()
                if (trimmed.isEmpty()) list.removeAt(list.lastIndex)
                else {
                    list[list.lastIndex] = last.copy(text = trimmed)
                    break
                }
            } else {
                break
            }
        }

        // Merge adjacent TextTokens with identical styling.
        val merged = mutableListOf<InlineToken>()
        for (token in list) {
            val prev = merged.lastOrNull()
            if (prev is InlineToken.TextToken && token is InlineToken.TextToken &&
                prev.bold == token.bold &&
                prev.italic == token.italic &&
                prev.underline == token.underline &&
                prev.colorHex == token.colorHex
            ) {
                merged[merged.lastIndex] = prev.copy(text = prev.text + token.text)
            } else {
                merged += token
            }
        }

        return merged
    }

    private fun cleanMediaSrc(rawSrc: String): String {
        val trimmed = rawSrc.trim()
            .substringBefore('?')
            .substringBefore('#')
        return trimmed.removePrefix("./")
    }

    private data class TextStyle(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val colorHex: String? = null,
    ) {
        fun deriveFrom(element: Element): TextStyle {
            val inlineStyle = element.attr("style")
            val color = COLOR_STYLE_REGEX.find(inlineStyle)?.groupValues?.get(1) ?: colorHex
            val isBold = bold || inlineStyle.contains("font-weight:bold", ignoreCase = true) ||
                inlineStyle.contains("font-weight: bold", ignoreCase = true)
            val isItalic = italic || inlineStyle.contains("font-style:italic", ignoreCase = true)
            return copy(bold = isBold, italic = isItalic, colorHex = color)
        }
    }
}
