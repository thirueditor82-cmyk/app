package com.studybuddy.app.settings

/** Learner levels offered in onboarding and Settings. Stored as plain text and shared with Buddy. */
object Levels {
    /** School classes: these learners pair with a parent's phone during setup. */
    val school: List<String> = (1..12).map { "Class $it" }
    val all: List<String> = school + listOf("College", "Adult learner")
}
