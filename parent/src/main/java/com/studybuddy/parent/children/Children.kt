package com.studybuddy.parent.children

import android.content.Context
import com.studybuddy.parent.cloud.Cloud
import com.studybuddy.parent.cloud.CloudException
import org.json.JSONArray
import org.json.JSONObject

/** A student paired with this parent. */
data class Child(val id: String, val name: String)

/** What happened when a code was typed. */
enum class PairResult { PAIRED, WRONG_CODE, TOO_MANY_TRIES }

/** Pairing with students' phones: type their code, list them, remove one. */
class Children(context: Context) {
    private val cloud = Cloud.get(context)

    /** Pairs with the student whose phone shows [code]. On success returns the student's name too. */
    suspend fun pair(code: String): Pair<PairResult, String> {
        val r = cloud.call("/rest/v1/rpc/claim_pair_code", "POST", JSONObject().put("pair_code", code.filter(Char::isDigit)).toString())
        if (r.ok) {
            val name = r.body.trim()
            return if (name == "null" || name.isEmpty()) PairResult.WRONG_CODE to "" else PairResult.PAIRED to name.removeSurrounding("\"")
        }
        if ("too_many_tries" in r.body) return PairResult.TOO_MANY_TRIES to ""
        throw CloudException("http_${r.status}", r.status)
    }

    suspend fun list(): List<Child> {
        val uid = cloud.userId ?: return emptyList()
        val r = cloud.call("/rest/v1/parent_pairs?select=student_id,student_name&parent_id=eq.$uid&order=created_at")
        if (!r.ok) throw CloudException("http_${r.status}", r.status)
        val rows = JSONArray(r.body)
        return (0 until rows.length()).map { i ->
            val o = rows.getJSONObject(i)
            Child(o.getString("student_id"), o.optString("student_name"))
        }
    }

    /** Stops alerts from this student (they can pair again with a new code). */
    suspend fun remove(child: Child) {
        val uid = cloud.userId ?: return
        val r = cloud.call("/rest/v1/parent_pairs?parent_id=eq.$uid&student_id=eq.${child.id}", "DELETE")
        if (!r.ok) throw CloudException("http_${r.status}", r.status)
    }
}
