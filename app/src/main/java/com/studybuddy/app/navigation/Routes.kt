package com.studybuddy.app.navigation

import android.net.Uri

/** All navigation destinations. String routes keep things simple. */
object Routes {
    const val ONBOARDING = "onboarding"
    const val CHAT = "chat?id={id}"
    const val TOOLS = "tools"
    const val PROBLEM = "problem"
    const val QUIZ = "quiz?topic={topic}"
    const val FLASHCARDS = "flashcards?fromNotes={fromNotes}"
    const val SUMMARISER = "summariser"
    const val PLANNER = "planner"
    const val EXAM = "exam"
    const val WRITING = "writing"
    const val TIPS = "tips"
    const val FOCUS = "focus"
    const val FOCUS_INFO = "focus_info"
    const val REPORTS = "reports"
    const val SETTINGS = "settings"

    fun chat(id: Long = -1L) = "chat?id=$id"
    fun quiz(topic: String = "") = "quiz?topic=${Uri.encode(topic)}"
    fun flashcards(fromNotes: Boolean = false) = "flashcards?fromNotes=$fromNotes"
}
