package com.studybuddy.app.ai

import android.content.Context
import com.studybuddy.app.R
import java.io.IOException
import java.net.UnknownHostException

/** Turns any AI failure into a short, friendly message. */
object AiErrors {
    fun message(context: Context, error: Throwable): String {
        val text = (error.message ?: "") + " " + (error.cause?.message ?: "")
        return when {
            error is AiNotConfiguredException -> context.getString(R.string.error_not_configured)
            error is UnknownHostException || error is IOException ||
                text.contains("Unable to resolve host", true) || text.contains("timeout", true) ->
                context.getString(R.string.error_offline)
            text.contains("quota", true) || text.contains("429") || text.contains("RESOURCE_EXHAUSTED") ->
                context.getString(R.string.error_busy)
            text.contains("API key", true) || text.contains("PERMISSION_DENIED") || text.contains("403") ->
                context.getString(R.string.error_not_configured)
            text.contains("SAFETY", true) || text.contains("blocked", true) ->
                context.getString(R.string.error_blocked)
            else -> context.getString(R.string.error_generic)
        }
    }
}
