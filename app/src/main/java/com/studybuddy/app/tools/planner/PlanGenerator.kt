package com.studybuddy.app.tools.planner

import com.studybuddy.app.core.data.db.PlanItemEntity
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Builds a day-by-day timetable on the device (no AI needed, works offline).
 * Subjects whose exams are sooner get more time; time is given in 15-minute blocks.
 */
object PlanGenerator {
    private const val BLOCK = 15
    private const val MAX_DAYS = 60

    data class Exam(val subject: String, val date: LocalDate)

    fun generate(
        exams: List<Exam>,
        start: LocalDate,
        minutesPerDay: Int,
        taskFor: (daysUntilExam: Long) -> String,
    ): List<PlanItemEntity> {
        val upcoming = exams.filter { it.date.isAfter(start) }
        if (upcoming.isEmpty() || minutesPerDay < BLOCK) return emptyList()
        val lastDay = minOf(upcoming.maxOf { it.date }.minusDays(1), start.plusDays(MAX_DAYS.toLong() - 1))
        val totalBlocks = minutesPerDay / BLOCK
        val items = mutableListOf<PlanItemEntity>()

        var day = start
        while (!day.isAfter(lastDay)) {
            val active = upcoming.filter { it.date.isAfter(day) }
            if (active.isNotEmpty()) {
                val until = active.associateWith { ChronoUnit.DAYS.between(day, it.date) }
                // Day before an exam: that subject only.
                val tomorrow = active.filter { until.getValue(it) == 1L }
                val today = tomorrow.ifEmpty { active }
                val blocks = allocate(today.map { 1.0 / until.getValue(it) }, totalBlocks)
                today.forEachIndexed { i, exam ->
                    if (blocks[i] > 0) {
                        items += PlanItemEntity(
                            date = day.toString(), subject = exam.subject,
                            task = taskFor(until.getValue(exam)), minutes = blocks[i] * BLOCK,
                        )
                    }
                }
            }
            day = day.plusDays(1)
        }
        return items
    }

    /** Largest-remainder split of [total] blocks by [weights]; everyone gets ≥1 block when possible. */
    fun allocate(weights: List<Double>, total: Int): List<Int> {
        if (weights.isEmpty() || total <= 0) return List(weights.size) { 0 }
        val n = weights.size
        val result = IntArray(n)
        var remaining = total
        if (total >= n) { for (i in 0 until n) result[i] = 1; remaining -= n }
        val sum = weights.sum()
        val exact = weights.map { it / sum * remaining }
        for (i in 0 until n) result[i] += exact[i].toInt()
        var left = total - result.sum()
        val order = exact.indices.sortedByDescending { exact[it] - exact[it].toInt() }
        var k = 0
        while (left > 0) { result[order[k % n]]++; left--; k++ }
        return result.toList()
    }
}
