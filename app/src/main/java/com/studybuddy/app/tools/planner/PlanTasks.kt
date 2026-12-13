package com.studybuddy.app.tools.planner

import android.content.Context
import com.studybuddy.app.R

/** The task written into the timetable, by how many days are left until the exam. */
object PlanTasks {
    fun label(context: Context, daysUntilExam: Long): String = context.getString(
        when {
            daysUntilExam <= 1L -> R.string.task_final_revision
            daysUntilExam <= 3L -> R.string.task_practice_test
            daysUntilExam <= 7L -> R.string.task_practice_questions
            else -> R.string.task_learn_new
        },
    )
}
