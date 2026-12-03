package ir.radarkhabar.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class RadarNotificationWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : Worker(appContext, workerParams) {
    override fun doWork(): Result {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL("$ENDPOINT/notifications/latest").openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 15000
                requestMethod = "GET"
                setRequestProperty("Cache-Control", "no-cache")
            }
            val code = connection.responseCode
            if (code !in 200..299) return if (code >= 500 || code == 429) Result.retry() else Result.success()
            val payload = connection.inputStream.bufferedReader().use { it.readText() }
            val latest = JSONObject(payload).optJSONObject("latest") ?: return Result.success()
            val id = latest.optString("id", "")
            val message = latest.optString("message", "").trim()
            if (id.isBlank() || message.isBlank()) return Result.success()

            val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val previousId = prefs.getString("last_notification_id", null)
            val seedOnly = inputData.getBoolean("seed_only", false)
            if (previousId != id) {
                if (previousId != null || !seedOnly) showNotification(message, id)
                prefs.edit().putString("last_notification_id", id).apply()
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        } finally {
            connection?.disconnect()
        }
    }

    private fun showNotification(message: String, id: String) {
        val context = applicationContext
        val channelId = "radar_broadcasts"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "اعلان‌های همگانی رادار خبر",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "پیام‌های همگانی مدیر رادار خبر"
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            id.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("پیام همگانی رادار خبر")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id.hashCode(), notification)
        } catch (_: SecurityException) {
            // Notification permission is controlled by Android and may be denied by the user.
        }
    }

    companion object {
        private const val ENDPOINT = "https://radar-khabar-ai.mo30manam.workers.dev"
        private const val PREFS = "radar_broadcast_notifications"
    }
}
