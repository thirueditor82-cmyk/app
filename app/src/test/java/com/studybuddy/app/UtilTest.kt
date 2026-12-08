package com.studybuddy.app

import com.studybuddy.app.core.data.db.StudyDayEntity
import com.studybuddy.app.core.study.Streaks
import com.studybuddy.app.core.util.Dates
import com.studybuddy.app.core.util.LatexToUnicode
import com.studybuddy.app.core.util.PinHasher
import com.studybuddy.app.ui.components.MarkdownParser
import com.studybuddy.app.ui.components.MdBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class UtilTest {
    @Test fun pinHashVerifies() {
        val rec = PinHasher.create("4821")
        assertTrue(PinHasher.verify("4821", rec))
        assertFalse(PinHasher.verify("1234", rec))
        assertFalse(rec.hash.contains("4821"))
    }

    @Test fun latex() {
        assertEquals("x² + y²", LatexToUnicode.convert("x^2 + y^2"))
        assertEquals("√x", LatexToUnicode.convert("\\sqrt{x}"))
        assertEquals("a⁄b", LatexToUnicode.convert("\\frac{a}{b}"))
        assertEquals("2 × π", LatexToUnicode.convert("2 \\times \\pi"))
        assertEquals("Area = πr²", LatexToUnicode.convertText("Area = \$\\pi r^2\$").replace("π r", "πr"))
    }

    @Test fun streakCountsBackFromToday() {
        val today = LocalDate.of(2026, 3, 10)
        val days = listOf(10, 9, 8, 6).map { StudyDayEntity(LocalDate.of(2026, 3, it).toString(), 20) }
        assertEquals(3, Streaks.current(days, today))
        assertEquals(0, Streaks.current(emptyList(), today))
    }

    @Test fun minutesLabel() {
        assertEquals("40m", Dates.minutesLabel(40))
        assertEquals("1h 20m", Dates.minutesLabel(80))
        assertEquals("06:58", Dates.countdown(418_000))
    }

    @Test fun markdownBlocks() {
        val blocks = MarkdownParser.parse("# Title\n\nSome **bold** text\n1. First\n- Point")
        assertEquals(MdBlock.Heading(1, "Title"), blocks[0])
        assertEquals(MdBlock.Paragraph("Some **bold** text"), blocks[1])
        assertEquals(MdBlock.Numbered("1", "First", 0), blocks[2])
        assertEquals(MdBlock.Bullet("Point", 0), blocks[3])
    }
}
