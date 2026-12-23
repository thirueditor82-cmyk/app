package com.studybuddy.app.ai

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.FlowCollector

private val WORD = Regex("""\S+\s*|\s+""")

/** Splits a streamed chunk into words so the reply appears word by word. */
internal suspend fun FlowCollector<String>.emitWords(chunk: String) {
    for (match in WORD.findAll(chunk)) {
        emit(match.value)
        delay(14)
    }
}
