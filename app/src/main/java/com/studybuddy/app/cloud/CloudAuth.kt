package com.studybuddy.app.cloud

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** Who is signed in. [signedIn] means a real email account (not the automatic guest). */
data class Account(val signedIn: Boolean = false, val email: String = "")

/**
 * Supabase sign-in, through its Auth REST API.
 * • Nobody signed in: the app quietly becomes a guest (anonymous sign-in) so Buddy can answer.
 * • With an email account, the same token also lets the app back up and restore.
 * The session (tokens only, never the password) is kept in the app's private storage.
 */
@Singleton
class CloudAuth @Inject constructor(@ApplicationContext context: Context) {

    private data class Session(val access: String, val refresh: String, val expiresAt: Long, val userId: String, val email: String, val anonymous: Boolean)

    private val prefs = context.getSharedPreferences("cloud_session", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private var session: Session? = load()

    private val _account = MutableStateFlow(accountOf(session))
    val account: StateFlow<Account> = _account.asStateFlow()

    val userId: String? get() = session?.userId

    private fun accountOf(s: Session?) = Account(signedIn = s != null && !s.anonymous, email = s?.email.orEmpty())

    private fun load(): Session? = prefs.getString("session", null)?.let { raw ->
        runCatching {
            val j = JSONObject(raw)
            Session(j.getString("access"), j.getString("refresh"), j.getLong("expiresAt"), j.getString("userId"), j.optString("email"), j.optBoolean("anonymous"))
        }.getOrNull()
    }

    private fun save(s: Session?) {
        session = s
        if (s == null) prefs.edit().remove("session").apply()
        else prefs.edit().putString("session", JSONObject().apply {
            put("access", s.access); put("refresh", s.refresh); put("expiresAt", s.expiresAt)
            put("userId", s.userId); put("email", s.email); put("anonymous", s.anonymous)
        }.toString()).apply()
        _account.value = accountOf(s)
    }

    /** Reads a Supabase token reply ({access_token, refresh_token, expires_in, user}). */
    private fun saveTokenReply(body: String) {
        val j = JSONObject(body)
        val user = j.getJSONObject("user")
        save(Session(
            access = j.getString("access_token"),
            refresh = j.getString("refresh_token"),
            expiresAt = System.currentTimeMillis() + j.optLong("expires_in", 3600) * 1000,
            userId = user.getString("id"),
            email = user.optString("email"),
            anonymous = user.optBoolean("is_anonymous"),
        ))
    }

    private fun codeOf(reply: HttpReply): String = runCatching {
        val j = JSONObject(reply.body)
        j.optString("error_code").ifBlank { j.optString("code") }.ifBlank { j.optString("error") }
    }.getOrDefault("").ifBlank { "http_${reply.status}" }

    /**
     * A valid access token, refreshed when it is about to expire. With [guest] = true a guest
     * session is created when nobody is signed in.
     */
    suspend fun accessToken(guest: Boolean = true): String = lock.withLock {
        val current = session
        when {
            current != null && current.expiresAt - System.currentTimeMillis() > 60_000 -> current.access
            current != null && refresh(current) -> session!!.access
            !guest -> throw CloudException("signed_out")
            else -> {
                val r = SupabaseHttp.send("/auth/v1/signup", "POST", """{"data":{}}""")
                if (!r.ok) throw CloudException(codeOf(r), r.status)
                saveTokenReply(r.body)
                session!!.access
            }
        }
    }

    /** Swaps the refresh token for a new session. False (and signed out) if the session ended. */
    private suspend fun refresh(s: Session): Boolean {
        val r = SupabaseHttp.send("/auth/v1/token?grant_type=refresh_token", "POST", JSONObject().put("refresh_token", s.refresh).toString())
        if (r.ok) { saveTokenReply(r.body); return true }
        if (r.status !in 400..499) throw CloudException("offline", r.status) // server trouble: keep the session
        save(null)
        return false
    }

    /** The server refused the token: renew it on the next call. */
    fun tokenRejected() { session = session?.copy(expiresAt = 0) }

    /** Creates an account. Returns true when Supabase emailed a confirmation link first. */
    suspend fun signUp(email: String, password: String): Boolean {
        val e = email.trim()
        if (!validEmail(e) || password.length < 8) throw CloudException("bad_input")
        val r = SupabaseHttp.send("/auth/v1/signup", "POST", JSONObject().put("email", e).put("password", password).toString())
        if (!r.ok) {
            val code = codeOf(r)
            throw CloudException(when {
                code.contains("exists") || r.body.contains("already", true) -> "exists"
                code.contains("weak") || code.contains("password") || code.contains("email") -> "bad_input"
                else -> code
            }, r.status)
        }
        if (JSONObject(r.body).has("access_token")) { lock.withLock { saveTokenReply(r.body) }; return false }
        return true
    }

    suspend fun signIn(email: String, password: String) {
        val e = email.trim()
        if (!validEmail(e) || password.isEmpty()) throw CloudException("bad_input")
        val r = SupabaseHttp.send("/auth/v1/token?grant_type=password", "POST", JSONObject().put("email", e).put("password", password).toString())
        if (!r.ok) {
            val code = codeOf(r)
            throw CloudException(when {
                code.contains("not_confirmed") -> "confirm_email"
                r.status == 400 || code.contains("invalid") -> "wrong"
                else -> code
            }, r.status)
        }
        lock.withLock { saveTokenReply(r.body) }
    }

    suspend fun signOut() {
        val token = session?.access
        lock.withLock { save(null) }
        if (token != null) runCatching { SupabaseHttp.send("/auth/v1/logout", "POST", "{}", token) }
    }

    /** Forgets the session on this phone only ("Delete all my data"). */
    fun forgetLocal() = save(null)

    companion object {
        private val EMAIL = Regex("""^[^\s@]+@[^\s@]+\.[^\s@]+$""")
        fun validEmail(e: String) = EMAIL.matches(e)
    }
}
