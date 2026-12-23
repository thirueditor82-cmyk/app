package com.studybuddy.app.ai

import android.content.Context
import com.studybuddy.app.R
import java.io.IOException
import com.studybuddy.app.cloud.CloudException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Turns any AI failure into a short, friendly message. */
object AiErrors {
    fun message(context: Context, error: Throwable): String {
        val code = (error as? AiException)?.code ?: (error as? CloudException)?.code
        return when {
            error is AiNotConfiguredException || code == "not_configured" -> context.getString(R.string.error_not_configured)
            code == "limit" -> context.getString(R.string.error_limit)
            code == "bad_key" -> context.getString(R.string.error_bad_key)
            code == "bad_model" -> context.getString(R.string.error_bad_model)
            code == "busy" -> context.getString(R.string.error_busy)
            code == "blocked" -> context.getString(R.string.error_blocked)
            code == "offline" || error is UnknownHostException || error is SocketTimeoutException ||
                (error is IOException && error !is AiException) -> context.getString(R.string.error_offline)
            else -> context.getString(R.string.error_generic)
        }
    }
}
