package com.watchanki.shared.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardContentParserBenchmarkTest {

    @Test
    fun parsesComplexCardsAccuratelyAndMeasuresThroughput() {
        val japaneseHtml = """
            <div style="color:#4F9CF9">
                <b>日本語[にほんご]</b>を勉強[べんきょう]する。
                <ruby>漢字<rp>(</rp><rt>かんじ</rt><rp>)</rp></ruby>は毎日食べる[たべる]!
            </div>
            <hr id=answer>
            <div>
                <img src="./diagram_01.png?v=2">
                [sound:jp_audio.mp3]
                [anki:tts lang=ja_JP]日本語を勉強する[/anki:tts]
                <span class="cloze">studying Japanese</span>
            </div>
        """.trimIndent()

        val mathHtml = """
            <div>
                Quadratic formula: \(x = \frac{-b \pm \sqrt{b^2 - 4ac}}{2a}\)
                and \[E = mc^2, \quad \alpha \leq \beta \Rightarrow \gamma \neq 0\]
            </div>
        """.trimIndent()

        val plainHtml = "<div>Simple English flashcard with <b>bold</b> and <i>italic</i> text.</div>"

        // Correctness assertions before timing
        val jpBack = CardContentParser.extractBackBody(japaneseHtml, hideFront = true)
        val parsedJp = CardContentParser.parse(jpBack)
        assertEquals(listOf("diagram_01.png"), parsedJp.imageFiles)
        assertEquals(2, parsedJp.audioFiles.size)

        val media = CardContentParser.extractMediaFilenames(japaneseHtml, mathHtml)
        assertEquals(listOf("jp_audio.mp3", "diagram_01.png"), media)

        val parsedMath = CardContentParser.parse(mathHtml)
        assertTrue(parsedMath.blocks.any { it is CardBlock.MathBlock })

        val parsedPlain = CardContentParser.parse(plainHtml)
        assertEquals(1, parsedPlain.blocks.size)

        // Warmup
        repeat(100) {
            CardContentParser.parse(japaneseHtml)
            CardContentParser.parse(mathHtml)
            CardContentParser.parse(plainHtml)
            CardContentParser.extractMediaFilenames(japaneseHtml, mathHtml)
        }

        val iterations = 1_000
        val startNs = System.nanoTime()
        repeat(iterations) {
            CardContentParser.parse(japaneseHtml)
            CardContentParser.parse(mathHtml)
            CardContentParser.parse(plainHtml)
            CardContentParser.extractMediaFilenames(japaneseHtml, mathHtml)
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        val avgPerCardMs = elapsedMs / (iterations * 3)
        println(
            "PARSER_BENCH: $iterations cycles (3000 parses + 1000 media extracts) in " +
                String.format("%.2f ms (avg %.4f ms/card)", elapsedMs, avgPerCardMs),
        )
        assertTrue("Expected fast parsing, got ${elapsedMs}ms", elapsedMs < 30_000.0)
    }
}
