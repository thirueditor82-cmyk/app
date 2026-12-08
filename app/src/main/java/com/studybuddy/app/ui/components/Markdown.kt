package com.studybuddy.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.studybuddy.app.core.util.LatexToUnicode
import com.studybuddy.app.ui.theme.SbTheme

/** Block-level Markdown elements we support (enough for Buddy's answers). */
sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Bullet(val text: String, val indent: Int) : MdBlock
    data class Numbered(val number: String, val text: String, val indent: Int) : MdBlock
    data class Code(val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data object Rule : MdBlock
}

/** A tiny, dependency-free Markdown parser. Pure Kotlin so it is unit-tested. */
object MarkdownParser {
    private val heading = Regex("""^(#{1,6})\s+(.*)$""")
    private val bullet = Regex("""^(\s*)[-*•+]\s+(.*)$""")
    private val numbered = Regex("""^(\s*)(\d+)[.)]\s+(.*)$""")

    fun parse(markdown: String): List<MdBlock> {
        val blocks = mutableListOf<MdBlock>()
        val para = StringBuilder()
        fun flush() {
            if (para.isNotBlank()) blocks += MdBlock.Paragraph(para.toString().trim())
            para.clear()
        }
        val lines = LatexToUnicode.convertText(markdown).replace("\r", "").split('\n')
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            when {
                trimmed.startsWith("```") -> {
                    flush()
                    val code = StringBuilder()
                    i++
                    while (i < lines.size && !lines[i].trim().startsWith("```")) {
                        code.append(lines[i]).append('\n'); i++
                    }
                    blocks += MdBlock.Code(code.toString().trimEnd())
                }
                trimmed.isEmpty() -> flush()
                trimmed == "---" || trimmed == "***" || trimmed == "___" -> { flush(); blocks += MdBlock.Rule }
                heading.matches(trimmed) -> {
                    flush()
                    val m = heading.find(trimmed)!!
                    blocks += MdBlock.Heading(m.groupValues[1].length, m.groupValues[2])
                }
                bullet.matches(line) -> {
                    flush()
                    val m = bullet.find(line)!!
                    blocks += MdBlock.Bullet(m.groupValues[2], m.groupValues[1].length / 2)
                }
                numbered.matches(line) -> {
                    flush()
                    val m = numbered.find(line)!!
                    blocks += MdBlock.Numbered(m.groupValues[2], m.groupValues[3], m.groupValues[1].length / 2)
                }
                trimmed.startsWith(">") -> { flush(); blocks += MdBlock.Quote(trimmed.removePrefix(">").trim()) }
                else -> { if (para.isNotEmpty()) para.append(' '); para.append(trimmed) }
            }
            i++
        }
        flush()
        return blocks
    }

    /** Inline styles: **bold**, *italic* / _italic_, `code`. */
    fun inline(text: String, codeBackground: Color, boldColor: Color): AnnotatedString = buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) || text.startsWith("__", i) -> {
                    val marker = text.substring(i, i + 2)
                    val end = text.indexOf(marker, i + 2)
                    if (end > i + 2) {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = boldColor)) {
                            append(inline(text.substring(i + 2, end), codeBackground, boldColor))
                        }
                        i = end + 2
                    } else { append(marker); i += 2 }
                }
                (text[i] == '*' || text[i] == '_') && i + 1 < text.length && !text[i + 1].isWhitespace() -> {
                    val end = text.indexOf(text[i], i + 1)
                    val wordBoundary = text[i] != '_' || i == 0 || !text[i - 1].isLetterOrDigit()
                    if (end > i + 1 && wordBoundary) {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(text.substring(i + 1, end)) }
                        i = end + 1
                    } else { append(text[i]); i++ }
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i) {
                        withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground)) {
                            append(text.substring(i + 1, end))
                        }
                        i = end + 1
                    } else { append('`'); i++ }
                }
                else -> { append(text[i]); i++ }
            }
        }
    }
}

/** Renders Buddy's Markdown with comfortable 1.6 line height, bold key words and numbered lists. */
@Composable
fun MarkdownText(markdown: String, modifier: Modifier = Modifier) {
    val c = SbTheme.colors
    val blocks = remember(markdown) { MarkdownParser.parse(markdown) }
    val body = MaterialTheme.typography.bodyLarge.copy(color = c.text)
    fun styled(t: String) = MarkdownParser.inline(t, c.userBubble, c.text)
    SelectionContainer(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEach { block ->
                when (block) {
                    is MdBlock.Heading -> Text(
                        styled(block.text),
                        style = if (block.level <= 2) MaterialTheme.typography.titleLarge.copy(color = c.text)
                        else MaterialTheme.typography.titleMedium.copy(color = c.text),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    is MdBlock.Paragraph -> Text(styled(block.text), style = body)
                    is MdBlock.Bullet -> Row(Modifier.padding(start = (block.indent * 16).dp)) {
                        Text("•", style = body, color = c.accent, modifier = Modifier.widthIn(min = 18.dp))
                        Text(styled(block.text), style = body)
                    }
                    is MdBlock.Numbered -> Row(Modifier.padding(start = (block.indent * 16).dp)) {
                        Text(
                            "${block.number}.", style = body.copy(fontWeight = FontWeight.SemiBold),
                            color = c.accentDark, modifier = Modifier.widthIn(min = 24.dp),
                        )
                        Text(styled(block.text), style = body)
                    }
                    is MdBlock.Code -> Box(
                        Modifier.fillMaxWidth().background(c.userBubble, RoundedCornerShape(12.dp))
                            .horizontalScroll(rememberScrollState()).padding(12.dp),
                    ) {
                        Text(block.text, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, color = c.text))
                    }
                    is MdBlock.Quote -> Row {
                        Box(Modifier.padding(end = 10.dp).background(c.accent, RoundedCornerShape(2.dp)).padding(horizontal = 1.5.dp, vertical = 12.dp))
                        Text(styled(block.text), style = body.copy(color = c.textMuted))
                    }
                    MdBlock.Rule -> CardDivider()
                }
            }
        }
    }
}
