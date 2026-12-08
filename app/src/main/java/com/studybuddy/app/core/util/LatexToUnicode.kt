package com.studybuddy.app.core.util

/**
 * Turns the simple LaTeX that Gemini often uses for maths ($x^2$, \frac{a}{b}, \sqrt{x}, \alpha)
 * into readable Unicode, so formulas look nice without a web view.
 */
object LatexToUnicode {

    private val symbols = linkedMapOf(
        "\\times" to "×", "\\cdot" to "·", "\\div" to "÷", "\\pm" to "±", "\\mp" to "∓",
        "\\leq" to "≤", "\\le" to "≤", "\\geq" to "≥", "\\ge" to "≥", "\\neq" to "≠", "\\ne" to "≠",
        "\\approx" to "≈", "\\equiv" to "≡", "\\infty" to "∞", "\\rightarrow" to "→", "\\to" to "→",
        "\\leftarrow" to "←", "\\Rightarrow" to "⇒", "\\iff" to "⇔", "\\degree" to "°", "\\circ" to "°",
        "\\sum" to "∑", "\\prod" to "∏", "\\int" to "∫", "\\partial" to "∂", "\\nabla" to "∇",
        "\\in" to "∈", "\\notin" to "∉", "\\subset" to "⊂", "\\cup" to "∪", "\\cap" to "∩",
        "\\forall" to "∀", "\\exists" to "∃", "\\angle" to "∠", "\\perp" to "⊥", "\\parallel" to "∥",
        "\\therefore" to "∴", "\\ldots" to "…", "\\dots" to "…", "\\percent" to "%",
        "\\alpha" to "α", "\\beta" to "β", "\\gamma" to "γ", "\\delta" to "δ", "\\epsilon" to "ε",
        "\\theta" to "θ", "\\lambda" to "λ", "\\mu" to "μ", "\\pi" to "π", "\\rho" to "ρ",
        "\\sigma" to "σ", "\\tau" to "τ", "\\phi" to "φ", "\\omega" to "ω", "\\Delta" to "Δ",
        "\\Sigma" to "Σ", "\\Omega" to "Ω", "\\Pi" to "Π", "\\Theta" to "Θ",
        "\\left" to "", "\\right" to "", "\\," to " ", "\\;" to " ", "\\!" to "", "\\quad" to "  ",
        "\\{" to "{", "\\}" to "}", "\\%" to "%",
    )

    private val superscripts = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴', '5' to '⁵', '6' to '⁶',
        '7' to '⁷', '8' to '⁸', '9' to '⁹', '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽',
        ')' to '⁾', 'n' to 'ⁿ', 'i' to 'ⁱ', 'x' to 'ˣ', 'y' to 'ʸ', 'a' to 'ᵃ', 'b' to 'ᵇ',
        'c' to 'ᶜ', 'd' to 'ᵈ', 'e' to 'ᵉ', 'k' to 'ᵏ', 'm' to 'ᵐ', 't' to 'ᵗ',
    )
    private val subscripts = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄', '5' to '₅', '6' to '₆',
        '7' to '₇', '8' to '₈', '9' to '₉', '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍',
        ')' to '₎', 'a' to 'ₐ', 'e' to 'ₑ', 'o' to 'ₒ', 'x' to 'ₓ', 'n' to 'ₙ', 'i' to 'ᵢ',
        'k' to 'ₖ', 'm' to 'ₘ', 't' to 'ₜ',
    )

    private val mathSpan = Regex("""\$\$(.+?)\$\$|\$(.+?)\$|\\\((.+?)\\\)|\\\[(.+?)\\]""", RegexOption.DOT_MATCHES_ALL)

    /** Converts every maths span ($...$, $$...$$, \(...\), \[...\]) inside ordinary text. */
    fun convertText(text: String): String = mathSpan.replace(text) { m ->
        val inner = m.groupValues.drop(1).firstOrNull { it.isNotEmpty() } ?: ""
        convert(inner)
    }

    /** Converts a single LaTeX expression (without the $ delimiters). */
    fun convert(latex: String): String {
        var s = latex.trim()
        s = replaceCommandWithArgs(s, "\\frac", 2) { (a, b) -> "${wrap(convert(a))}⁄${wrap(convert(b))}" }
        s = replaceCommandWithArgs(s, "\\dfrac", 2) { (a, b) -> "${wrap(convert(a))}⁄${wrap(convert(b))}" }
        s = replaceCommandWithArgs(s, "\\sqrt", 1) { (a) -> "√" + wrap(convert(a)) }
        s = replaceCommandWithArgs(s, "\\text", 1) { (a) -> a }
        s = replaceCommandWithArgs(s, "\\mathrm", 1) { (a) -> a }
        s = replaceCommandWithArgs(s, "\\mathbf", 1) { (a) -> a }
        s = replaceCommandWithArgs(s, "\\overline", 1) { (a) -> a.map { "$it̅" }.joinToString("") }
        // Longest commands first so \leq is not eaten by \le.
        for ((k, v) in symbols.entries.sortedByDescending { it.key.length }) {
            s = s.replace(Regex(Regex.escape(k) + "(?![a-zA-Z])"), Regex.escapeReplacement(v))
        }
        s = scripts(s, '^', superscripts)
        s = scripts(s, '_', subscripts)
        return s.replace("{", "").replace("}", "")
    }

    private fun wrap(s: String) = if (s.length <= 1 || s.all { it.isLetterOrDigit() }) s else "($s)"

    /** Replaces e.g. \frac{a}{b} by calling [build] with the brace arguments. */
    private fun replaceCommandWithArgs(input: String, cmd: String, argCount: Int, build: (List<String>) -> String): String {
        var s = input
        var idx = s.indexOf(cmd)
        while (idx >= 0) {
            var pos = idx + cmd.length
            if (pos < s.length && s[pos].isLetter()) { idx = s.indexOf(cmd, pos); continue }
            val args = mutableListOf<String>()
            while (args.size < argCount) {
                while (pos < s.length && s[pos] == ' ') pos++
                if (pos >= s.length) break
                if (s[pos] == '{') {
                    val end = matchingBrace(s, pos) ?: break
                    args += s.substring(pos + 1, end)
                    pos = end + 1
                } else {
                    args += s[pos].toString(); pos++
                }
            }
            if (args.size < argCount) break
            val replacement = build(args)
            s = s.substring(0, idx) + replacement + s.substring(pos)
            idx = s.indexOf(cmd, idx + replacement.length)
        }
        return s
    }

    private fun matchingBrace(s: String, open: Int): Int? {
        var depth = 0
        for (i in open until s.length) {
            if (s[i] == '{') depth++
            if (s[i] == '}') { depth--; if (depth == 0) return i }
        }
        return null
    }

    /** x^2 / x^{10} / a_n: uses Unicode super/subscripts where they exist, else falls back to ^(...). */
    private fun scripts(input: String, marker: Char, table: Map<Char, Char>): String {
        val sb = StringBuilder()
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (c == marker && i + 1 < input.length) {
                val (body, next) = if (input[i + 1] == '{') {
                    val end = matchingBrace(input, i + 1) ?: input.lastIndex
                    input.substring(i + 2, end) to end + 1
                } else input[i + 1].toString() to i + 2
                val mapped = body.map { table[it] }
                if (mapped.all { it != null }) sb.append(mapped.joinToString(""))
                else sb.append(marker).append(if (body.length > 1) "($body)" else body)
                i = next
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }
}
