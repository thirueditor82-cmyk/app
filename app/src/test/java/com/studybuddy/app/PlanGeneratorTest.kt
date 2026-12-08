package com.studybuddy.app

import com.studybuddy.app.tools.planner.PlanGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PlanGeneratorTest {
    private val today = LocalDate.of(2026, 1, 1)

    @Test fun allocateUsesAllBlocksAndGivesEveryoneOne() {
        val r = PlanGenerator.allocate(listOf(1.0, 0.5, 0.1), 8)
        assertEquals(8, r.sum())
        assertTrue(r.all { it >= 1 })
        assertTrue(r[0] >= r[1] && r[1] >= r[2])
    }

    @Test fun planStopsBeforeExamAndFocusesDayBefore() {
        val exams = listOf(
            PlanGenerator.Exam("Maths", today.plusDays(3)),
            PlanGenerator.Exam("Science", today.plusDays(10)),
        )
        val items = PlanGenerator.generate(exams, today, 120) { "task$it" }
        assertTrue(items.none { LocalDate.parse(it.date) >= today.plusDays(10) })
        // Day before the maths exam: maths only.
        val dayBefore = items.filter { it.date == today.plusDays(2).toString() }
        assertEquals(listOf("Maths"), dayBefore.map { it.subject })
        // Every day's total equals the free time.
        items.groupBy { it.date }.values.forEach { day -> assertEquals(120, day.sumOf { it.minutes }) }
    }

    @Test fun noFutureExams_noPlan() =
        assertTrue(PlanGenerator.generate(listOf(PlanGenerator.Exam("X", today)), today, 60) { "" }.isEmpty())
}
