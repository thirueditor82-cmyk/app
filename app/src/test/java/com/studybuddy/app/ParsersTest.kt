package com.studybuddy.app

import com.studybuddy.app.ai.JsonText
import com.studybuddy.app.tools.flashcards.FlashcardParser
import com.studybuddy.app.tools.quiz.QuizParser
import org.junit.Assert.assertEquals
import org.junit.Test

class ParsersTest {
    @Test fun stripsCodeFences() =
        assertEquals("{\"a\":1}", JsonText.clean("```json\n{\"a\":1}\n```"))

    @Test fun quizSkipsBadQuestions() {
        val raw = """{"questions":[
            {"question":"2+2?","options":["3","4","5","6"],"answerIndex":1,"explanation":"Two twos."},
            {"question":"bad","options":["only one"],"answerIndex":0},
            {"question":"out of range","options":["a","b"],"answerIndex":5}
        ]}"""
        val qs = QuizParser.parse(raw)
        assertEquals(1, qs.size)
        assertEquals(1, qs[0].answerIndex)
    }

    @Test fun flashcardsParseWithFallbackTitle() {
        val deck = FlashcardParser.parse("""[{"front":"H2O","back":"Water"},{"front":"","back":"x"}]""", "Chemistry")
        assertEquals("Chemistry", deck.title)
        assertEquals(listOf("H2O" to "Water"), deck.cards)
    }
}
