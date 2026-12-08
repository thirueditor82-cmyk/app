package com.studybuddy.app.settings

/** Learner levels offered in onboarding and Settings. Stored as plain text and shared with Buddy. */
object Levels {
    val all: List<String> = (1..12).map { "Class $it" } + listOf("College", "Adult learner")
}
