package com.studybuddy.parent.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.studybuddy.parent.R
import com.studybuddy.parent.cloud.Cloud
import com.studybuddy.parent.cloud.CloudException
import com.studybuddy.parent.ui.MainActivity
import org.json.JSONArray

/** "Limit reached" from a student's phone. */
data class LimitAlert(
    val id: Long,
    val studentName: String,
    val appLabel: String,
    val limitMinutes: Int,
    val day: String,
    val createdAt: String,
)

/** Reads alerts from the cloud and shows a notification for each new one. */
class Alerts(private val context: Context) {
    private val cloud = Cloud.get(context)
    private val prefs = context.getSharedPreferences("alerts", Context.MODE_PRIVATE)

    /** The newest alerts (last 50). */
    suspend fun recent(): List<LimitAlert> {
        val uid = cloud.userId ?: return emptyList()
        val r = cloud.call(
            "/rest/v1/parent_alerts?select=id,student_name,app_label,limit_minutes,day,created_at" +
                "&parent_id=eq.$uid&order=id.desc&limit=50",
        )
        if (!r.ok) throw CloudException("http_${r.status}", r.status)
        val rows = JSONArray(r.body)
        return (0 until rows.length()).map { i ->
            val o = rows.getJSONObject(i)
            LimitAlert(
                o.getLong("id"), o.optString("student_name"), o.optString("app_label"),
                o.optInt("limit_minutes"), o.optString("day"), o.optString("created_at"),
            )
        }
    }

    /** Fetches alerts and notifies about the ones not seen before. Returns the list. */
    suspend fun check(): List<LimitAlert> {
        val list = recent()
        val lastSeen = prefs.getLong("lastSeen", -1L)
        val newest = list.maxOfOrNull { it.id } ?: return list
        // First run: don't replay old alerts as notifications.
        if (lastSeen >= 0) list.filter { it.id > lastSeen }.sortedBy { it.id }.forEach(::notify)
        if (newest > lastSeen) prefs.edit().putLong("lastSeen", newest).apply()
        return list
    }

    private fun notify(a: LimitAlert) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF2F6B57.toInt())
            .setContentTitle(context.getString(R.string.alert_title, a.studentName.ifBlank { context.getString(R.string.your_child) }))
            .setContentText(context.getString(R.string.alert_text, a.appLabel, a.limitMinutes))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(a.id.toInt(), n) }
    }

    companion object {
        const val CHANNEL = "limit_alerts"

        fun createChannel(context: Context) {
            val ch = NotificationChannel(CHANNEL, context.getString(R.string.channel_alerts), NotificationManager.IMPORTANCE_HIGH)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }
}
