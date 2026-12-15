package com.studybuddy.app.parent

import android.content.Context
import com.studybuddy.app.cloud.CloudAuth
import com.studybuddy.app.cloud.CloudException
import com.studybuddy.app.cloud.SupabaseConfig
import com.studybuddy.app.cloud.SupabaseHttp
import com.studybuddy.app.settings.Levels
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pairing with a parent's phone (the Study Buddy Parent app).
 * • The student's phone shows a 6-digit code; the parent types it into the Parent app.
 * • After that, when an app limit runs out the parent gets one alert ("YouTube limit reached"),
 *   at most once per app per day. Nothing else is sent: no screen-time history.
 * Pairing belongs to this phone's cloud account (a guest account is made if needed).
 */
@Singleton
class ParentLink @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auth: CloudAuth,
) {
    private val prefs = context.getSharedPreferences("parent_link", Context.MODE_PRIVATE)
    private val _paired = MutableStateFlow(prefs.getBoolean("paired", false))
    /** True once at least one parent has paired (as last seen on the server). */
    val paired: StateFlow<Boolean> = _paired.asStateFlow()

    /** False in builds without the Supabase settings: pairing can't work there. */
    val available: Boolean get() = SupabaseConfig.isConfigured

    private fun setPaired(value: Boolean) {
        prefs.edit().putBoolean("paired", value).apply()
        _paired.value = value
    }

    /** Makes a new code for the parent to type in (valid for 10 minutes). */
    suspend fun newCode(studentName: String): String {
        val token = auth.accessToken()
        val r = SupabaseHttp.send(
            "/rest/v1/rpc/create_pair_code", "POST", JSONObject().put("name", studentName.trim()).toString(), token,
        )
        if (r.status == 401) auth.tokenRejected()
        if (!r.ok) throw CloudException("http_${r.status}", r.status)
        return r.body.trim().removeSurrounding("\"")
    }

    /** Asks the server how many parents are paired; remembers whether there is any. */
    suspend fun refresh(): Int {
        val token = auth.accessToken()
        val uid = auth.userId ?: return 0
        val r = SupabaseHttp.send("/rest/v1/parent_pairs?select=parent_id&student_id=eq.$uid", token = token)
        if (r.status == 401) auth.tokenRejected()
        if (!r.ok) throw CloudException("http_${r.status}", r.status)
        val count = JSONArray(r.body).length()
        setPaired(count > 0)
        return count
    }

    /** Called by Focus Guard when an app's limit runs out. Sent in the background when online. */
    fun limitReached(appLabel: String, limitMinutes: Int) {
        if (!paired.value || !available) return
        // Focus Guard checks every few seconds: queue only the first alert per app per day.
        val today = LocalDate.now().toString()
        val key = "$today|$appLabel"
        val queued = prefs.getStringSet("queued", emptySet()).orEmpty()
        if (key in queued) return
        prefs.edit().putStringSet("queued", queued.filter { it.startsWith("$today|") }.toSet() + key).apply()
        ParentAlertWorker.enqueue(context, appLabel, limitMinutes, LocalDate.parse(today))
    }

    /** Sends one alert to every paired parent (the server keeps it to once per app per day). */
    suspend fun sendAlert(appLabel: String, limitMinutes: Int, day: LocalDate) {
        val body = JSONObject().put("app", appLabel).put("minutes", limitMinutes).put("local_day", day.toString())
        val r = SupabaseHttp.send("/rest/v1/rpc/send_limit_alert", "POST", body.toString(), auth.accessToken())
        if (r.status == 401) auth.tokenRejected()
        if (!r.ok) throw CloudException("http_${r.status}", r.status)
    }

    /** Forgets the pairing on this phone only ("Delete all my data", sign out). */
    fun forgetLocal() = setPaired(false)

    companion object {
        /** School students (Class 1–12) pair with a parent; College, adults and "Other" don't. */
        fun needsParent(level: String): Boolean = level in Levels.school
    }
}
