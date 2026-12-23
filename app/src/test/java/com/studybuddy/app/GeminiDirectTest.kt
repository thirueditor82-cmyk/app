package com.studybuddy.app

import com.studybuddy.app.ai.BuddyStream
import com.studybuddy.app.ai.GeminiDirect
import com.studybuddy.app.ai.TestModeStore
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiDirectTest {
    private fun t(role: String, text: String) = GeminiDirect.Turn(role, listOf(JSONObject().put("text", text)))

    @Test fun mergesRolesAndDropsLeadingBuddyTurn() {
        val out = GeminiDirect.clean(listOf(t("model", "Hi!"), t("user", "a"), t("user", "b"), t("model", "c"), t("user", "d")))
        assertEquals(listOf("user", "model", "user"), out.map { it.role })
        assertEquals(2, out[0].parts.size)
    }

    @Test fun requestHasSystemInstructionAndJsonMode() {
        val j = JSONObject(GeminiDirect.requestBody("You are Buddy", listOf(t("user", "hi")), json = true))
        assertEquals("You are Buddy", j.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals("application/json", j.getJSONObject("generationConfig").getString("responseMimeType"))
        assertFalse(JSONObject(GeminiDirect.requestBody("s", listOf(t("user", "hi")), json = false)).getJSONObject("generationConfig").has("responseMimeType"))
    }

    @Test fun parsesTextSkipsThoughtsAndSpotsBlocks() {
        assertEquals(
            BuddyStream.Event.Text("Hello"),
            GeminiDirect.parseLine("""data: {"candidates":[{"content":{"parts":[{"text":"thinking","thought":true},{"text":"Hello"}]}}]}"""),
        )
        assertEquals(BuddyStream.Event.Error("blocked"), GeminiDirect.parseLine("""data: {"promptFeedback":{"blockReason":"SAFETY"}}"""))
        assertEquals(BuddyStream.Event.Error("blocked"), GeminiDirect.parseLine("""data: {"candidates":[{"finishReason":"SAFETY"}]}"""))
        assertNull(GeminiDirect.parseLine(""))
        assertNull(GeminiDirect.parseLine("data: {not json"))
    }

    @Test fun errorCodes() {
        assertEquals("bad_key", GeminiDirect.errorCode(400, """{"error":{"details":[{"reason":"API_KEY_INVALID"}]}}"""))
        assertEquals("bad_key", GeminiDirect.errorCode(403, ""))
        assertEquals("bad_model", GeminiDirect.errorCode(404, ""))
        assertEquals("busy", GeminiDirect.errorCode(429, ""))
        assertEquals("busy", GeminiDirect.errorCode(503, ""))
        assertEquals("generic", GeminiDirect.errorCode(400, "{}"))
    }

    @Test fun modelNames() {
        assertTrue(TestModeStore.validModel("gemma-4-26b-a4b-it"))
        assertTrue(TestModeStore.validModel("gemini-2.5-flash"))
        assertFalse(TestModeStore.validModel("../../evil"))
        assertFalse(TestModeStore.validModel("Gemini Flash"))
        assertEquals("Gemma 4 (26B, quick)", TestModeStore.label("gemma-4-26b-a4b-it"))
        assertEquals("my-model", TestModeStore.label("my-model"))
    }
}
