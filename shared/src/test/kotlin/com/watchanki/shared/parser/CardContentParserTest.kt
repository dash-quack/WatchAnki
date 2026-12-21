package com.watchanki.shared.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardContentParserTest {

    @Test
    fun parsesHtmlRubyAndIgnoresRp() {
        val html = "<ruby>漢字<rp>(</rp><rt>かんじ</rt><rp>)</rp></ruby>を読む"
        val parsed = CardContentParser.parse(html)

        assertEquals(1, parsed.blocks.size)
        val paragraph = parsed.blocks[0] as CardBlock.ParagraphBlock
        assertEquals(
            listOf(
                InlineToken.RubyToken(base = "漢字", reading = "かんじ"),
                InlineToken.TextToken(text = "を読む"),
            ),
            paragraph.tokens,
        )
        assertEquals(5, parsed.plainTextLength)
    }

    @Test
    fun parsesBracketFuriganaAndPreservesParticles() {
        val html = "日本語[にほんご]を勉強[べんきょう]する"
        val parsed = CardContentParser.parse(html)

        val paragraph = parsed.blocks[0] as CardBlock.ParagraphBlock
        assertEquals(
            listOf(
                InlineToken.RubyToken(base = "日本語", reading = "にほんご"),
                InlineToken.TextToken(text = "を"),
                InlineToken.RubyToken(base = "勉強", reading = "べんきょう"),
                InlineToken.TextToken(text = "する"),
            ),
            paragraph.tokens,
        )
    }

    @Test
    fun parsesBracketFuriganaWithOkuriganaAndPreservesPrefix() {
        val html = "毎日食べる[たべる]"
        val parsed = CardContentParser.parse(html)

        val paragraph = parsed.blocks[0] as CardBlock.ParagraphBlock
        assertEquals(
            listOf(
                InlineToken.RubyToken(base = "毎日食", reading = "た"),
                InlineToken.TextToken(text = "べる"),
            ),
            paragraph.tokens,
        )
    }

    @Test
    fun parsesBracketFuriganaSpaceSeparatedWord() {
        val html = "まいにち 食べる[たべる]!"
        val parsed = CardContentParser.parse(html)

        val paragraph = parsed.blocks[0] as CardBlock.ParagraphBlock
        assertEquals(
            listOf(
                InlineToken.TextToken(text = "まいにち "),
                InlineToken.RubyToken(base = "食", reading = "た"),
                InlineToken.TextToken(text = "べる!"),
            ),
            paragraph.tokens,
        )
    }

    @Test
    fun extractsSoundAndTtsTagsAndRemovesFromVisualText() {
        val html = "東京[とうきょう] [sound:tokyo.mp3] [anki:tts lang=ja_JP voices=Apple_Otoya]東京です[/anki:tts]"
        val parsed = CardContentParser.parse(html)

        assertEquals(2, parsed.audioFiles.size)
        assertEquals(AudioRef.TtsSegment(lang = "ja_JP", text = "東京です"), parsed.audioFiles[0])
        assertEquals(AudioRef.SoundFile("tokyo.mp3"), parsed.audioFiles[1])

        val paragraph = parsed.blocks[0] as CardBlock.ParagraphBlock
        assertEquals(1, paragraph.tokens.size)
        assertEquals(InlineToken.RubyToken("東京", "とうきょう"), paragraph.tokens[0])
    }

    @Test
    fun parsesImagesClozeAndAnswerDivider() {
        val html = """
            <div>Front <span class="cloze">[...]</span></div>
            <hr id=answer>
            <div><img src="cat_01.jpg"><b>Answer</b> <span class="cloze">cat</span></div>
        """.trimIndent()

        val backOnly = CardContentParser.extractBackBody(html, hideFront = true)
        val parsedBack = CardContentParser.parse(backOnly)

        assertEquals(listOf("cat_01.jpg"), parsedBack.imageFiles)
        assertTrue(parsedBack.blocks.any { it is CardBlock.ImageBlock && it.filename == "cat_01.jpg" })

        val answerPara = parsedBack.blocks.filterIsInstance<CardBlock.ParagraphBlock>().single()
        assertEquals(InlineToken.TextToken("Answer", bold = true), answerPara.tokens[0])
        assertTrue(answerPara.tokens.any { it is InlineToken.ClozeToken && it.text == "cat" && it.revealed })

        val fullParsed = CardContentParser.parse(html)
        assertTrue(fullParsed.blocks.any { it is CardBlock.DividerBlock })
        val firstPara = fullParsed.blocks.filterIsInstance<CardBlock.ParagraphBlock>().first()
        val hiddenCloze = firstPara.tokens.filterIsInstance<InlineToken.ClozeToken>().single()
        assertFalse(hiddenCloze.revealed)
    }

    @Test
    fun convertsInlineAndDisplayLatexToUnicode() {
        val html = """Area is \(A = \pi r^2\) and \[x = \frac{-b \pm \sqrt{b^2 - 4ac}}{2a}\]"""
        val parsed = CardContentParser.parse(html)

        val inlineMath = parsed.blocks
            .filterIsInstance<CardBlock.ParagraphBlock>()
            .flatMap { it.tokens }
            .filterIsInstance<InlineToken.MathToken>()
            .single()
        assertEquals("A = π r²", inlineMath.text)

        val displayMath = parsed.blocks.filterIsInstance<CardBlock.MathBlock>().single()
        assertTrue(displayMath.text.contains("±"))
        assertTrue(displayMath.text.contains("√"))
        assertTrue(displayMath.text.contains("/"))
    }

    @Test
    fun extractsMediaFilenamesAcrossFrontAndBack() {
        val files = CardContentParser.extractMediaFilenames(
            "<div>[sound:a.mp3]<img src=\"./img1.png\"></div>",
            "<div><img src=\"img2.webp?v=1\">[sound:a.mp3][sound:b.ogg]</div>",
        )
        assertEquals(listOf("a.mp3", "img1.png", "b.ogg", "img2.webp"), files)
    }
}
