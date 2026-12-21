package com.watchanki.shared.parser

object LatexToUnicode {

    private val greekMap = mapOf(
        "\\alpha" to "α", "\\beta" to "β", "\\gamma" to "γ", "\\delta" to "δ",
        "\\epsilon" to "ε", "\\varepsilon" to "ε", "\\zeta" to "ζ", "\\eta" to "η",
        "\\theta" to "θ", "\\vartheta" to "ϑ", "\\iota" to "ι", "\\kappa" to "κ",
        "\\lambda" to "λ", "\\mu" to "μ", "\\nu" to "ν", "\\xi" to "ξ",
        "\\pi" to "π", "\\rho" to "ρ", "\\sigma" to "σ", "\\tau" to "τ",
        "\\upsilon" to "υ", "\\phi" to "φ", "\\varphi" to "φ", "\\chi" to "χ",
        "\\psi" to "ψ", "\\omega" to "ω",
        "\\Gamma" to "Γ", "\\Delta" to "Δ", "\\Theta" to "Θ", "\\Lambda" to "Λ",
        "\\Xi" to "Ξ", "\\Pi" to "Π", "\\Sigma" to "Σ", "\\Upsilon" to "Υ",
        "\\Phi" to "Φ", "\\Psi" to "Ψ", "\\Omega" to "Ω",
    )

    private val symbolMap = mapOf(
        "\\times" to "×", "\\div" to "÷", "\\pm" to "±", "\\mp" to "∓",
        "\\cdot" to "·", "\\ast" to "∗", "\\star" to "⋆",
        "\\leq" to "≤", "\\le" to "≤", "\\geq" to "≥", "\\ge" to "≥",
        "\\neq" to "≠", "\\ne" to "≠", "\\approx" to "≈", "\\equiv" to "≡",
        "\\sim" to "∼", "\\propto" to "∝", "\\infty" to "∞",
        "\\to" to "→", "\\rightarrow" to "→", "\\leftarrow" to "←",
        "\\leftrightarrow" to "↔", "\\Rightarrow" to "⇒", "\\Leftarrow" to "⇐",
        "\\Leftrightarrow" to "⇔", "\\implies" to "⇒", "\\iff" to "⇔",
        "\\in" to "∈", "\\notin" to "∉", "\\subset" to "⊂", "\\subseteq" to "⊆",
        "\\supset" to "⊃", "\\supseteq" to "⊇", "\\cup" to "∪", "\\cap" to "∩",
        "\\emptyset" to "∅", "\\forall" to "∀", "\\exists" to "∃",
        "\\partial" to "∂", "\\nabla" to "∇", "\\sum" to "∑", "\\prod" to "∏",
        "\\int" to "∫", "\\oint" to "∮", "\\degree" to "°", "\\circ" to "∘",
        "\\dots" to "…", "\\ldots" to "…", "\\cdots" to "⋯",
        "\\angle" to "∠", "\\perp" to "⊥", "\\parallel" to "∥",
        "\\quad" to "  ", "\\qquad" to "    ", "\\," to " ", "\\;" to " ", "\\!" to "",
        "\\{" to "{", "\\}" to "}", "\\%" to "%",
    )

    private val superscriptMap = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
        '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
        'n' to 'ⁿ', 'i' to 'ⁱ', 'x' to 'ˣ', 'y' to 'ʸ',
    )

    private val subscriptMap = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
        '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
        'a' to 'ₐ', 'e' to 'ₑ', 'h' to 'ₕ', 'i' to 'ᵢ', 'j' to 'ⱼ',
        'k' to 'ₖ', 'l' to 'ₗ', 'm' to 'ₘ', 'n' to 'ₙ', 'o' to 'ₒ',
        'p' to 'ₚ', 'r' to 'ᵣ', 's' to 'ₛ', 't' to 'ₜ', 'u' to 'ᵤ',
        'v' to 'ᵥ', 'x' to 'ₓ',
    )

    private data class SymbolRule(
        val literal: String,
        val regex: Regex?,
        val replacement: String,
        val escapedReplacement: String,
    )

    // Pre-compile and sort longer command names first to prevent prefix collisions (\le vs \leftarrow).
    private val compiledRules: List<SymbolRule> = (greekMap + symbolMap).entries
        .sortedByDescending { it.key.length }
        .map { (cmd, repl) ->
            val needsWordBoundary = cmd.length > 2 && cmd.all { it == '\\' || it.isLetter() }
            SymbolRule(
                literal = cmd,
                regex = if (needsWordBoundary) Regex(Regex.escape(cmd) + "(?![a-zA-Z])") else null,
                replacement = repl,
                escapedReplacement = Regex.escapeReplacement(repl),
            )
        }

    private val MULTI_SPACE_REGEX = Regex("\\s+")

    fun convert(rawLatex: String): String {
        var s = rawLatex.trim()
        if ('\\' in s) {
            s = replaceWrapperCommands(s, "\\text")
            s = replaceWrapperCommands(s, "\\mathrm")
            s = replaceWrapperCommands(s, "\\mathbf")
            s = replaceWrapperCommands(s, "\\mathit")
            s = replaceFrac(s)
            s = replaceSqrt(s)
        }
        if ('^' in s) s = replaceScripts(s, '^', superscriptMap)
        if ('_' in s) s = replaceScripts(s, '_', subscriptMap)

        if ('\\' in s) {
            for (rule in compiledRules) {
                if (!s.contains(rule.literal)) continue
                s = if (rule.regex != null) {
                    rule.regex.replace(s, rule.escapedReplacement)
                } else {
                    s.replace(rule.literal, rule.replacement)
                }
            }
            s = s.replace("\\left", "").replace("\\right", "")
        }

        if ('{' in s || '}' in s) {
            s = s.replace("{", "").replace("}", "")
        }
        s = s.replace(MULTI_SPACE_REGEX, " ").trim()
        return s
    }

    private fun replaceWrapperCommands(input: String, command: String): String {
        var result = input
        while (true) {
            val idx = result.indexOf("$command{")
            if (idx < 0) break
            val contentStart = idx + command.length + 1
            val contentEnd = findMatchingBrace(result, contentStart - 1) ?: break
            val inner = result.substring(contentStart, contentEnd)
            result = result.substring(0, idx) + inner + result.substring(contentEnd + 1)
        }
        return result
    }

    private fun replaceFrac(input: String): String {
        var result = input
        while (true) {
            val idx = result.indexOf("\\frac")
            if (idx < 0) break
            val numOpen = result.indexOf('{', idx + 5)
            if (numOpen < 0) break
            val numClose = findMatchingBrace(result, numOpen) ?: break
            val denOpen = result.indexOf('{', numClose + 1)
            if (denOpen < 0) break
            val denClose = findMatchingBrace(result, denOpen) ?: break
            val num = convert(result.substring(numOpen + 1, numClose))
            val den = convert(result.substring(denOpen + 1, denClose))
            val numStr = if (num.length > 1 && num.any { it in "+- " }) "($num)" else num
            val denStr = if (den.length > 1 && den.any { it in "+- " }) "($den)" else den
            result = result.substring(0, idx) + "$numStr/$denStr" + result.substring(denClose + 1)
        }
        return result
    }

    private fun replaceSqrt(input: String): String {
        var result = input
        while (true) {
            val idx = result.indexOf("\\sqrt")
            if (idx < 0) break
            val openIdx = idx + 5
            if (openIdx < result.length && result[openIdx] == '{') {
                val closeIdx = findMatchingBrace(result, openIdx) ?: break
                val inner = convert(result.substring(openIdx + 1, closeIdx))
                val formatted = if (inner.length <= 1) "√$inner" else "√($inner)"
                result = result.substring(0, idx) + formatted + result.substring(closeIdx + 1)
            } else {
                break
            }
        }
        return result
    }

    private fun replaceScripts(
        input: String,
        marker: Char,
        map: Map<Char, Char>,
    ): String {
        val sb = StringBuilder()
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch == marker && i + 1 < input.length) {
                if (input[i + 1] == '{') {
                    val close = findMatchingBrace(input, i + 1)
                    if (close != null) {
                        val inner = input.substring(i + 2, close)
                        if (inner.isNotEmpty() && inner.all { it in map }) {
                            inner.forEach { sb.append(map.getValue(it)) }
                            i = close + 1
                            continue
                        } else {
                            sb.append(marker).append('(').append(inner).append(')')
                            i = close + 1
                            continue
                        }
                    }
                } else {
                    val next = input[i + 1]
                    val mapped = map[next]
                    if (mapped != null) {
                        sb.append(mapped)
                        i += 2
                        continue
                    }
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    private fun findMatchingBrace(s: String, openIndex: Int): Int? {
        var depth = 0
        for (i in openIndex until s.length) {
            when (s[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return null
    }
}
