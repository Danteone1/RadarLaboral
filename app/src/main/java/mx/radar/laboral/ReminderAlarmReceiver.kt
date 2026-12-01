package mx.radar.laboral

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import java.util.Locale

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val reminder = ReminderEngine.all(context).firstOrNull { it.id == id && !it.done } ?: return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("radar_alarm", "Alertas Radar Laboral", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alarmas y recordatorios persistentes"
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                enableVibration(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
        fun action(action: String, request: Int) = PendingIntent.getBroadcast(context, id.hashCode() + request,
            Intent(context, ReminderActionReceiver::class.java).setAction(action).putExtra("id", id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val urgent = reminder.priority.equals("URGENTE", true)
        val notification = NotificationCompat.Builder(context, "radar_alarm")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(if (urgent) "RADAR · ALERTA URGENTE" else "Radar Laboral · ${reminder.priority}")
            .setContentText(reminder.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .addAction(android.R.drawable.checkbox_on_background, "ATENDIDO", action(ReminderActionReceiver.ACTION_DONE, 1))
            .addAction(android.R.drawable.ic_lock_idle_alarm, "10 min", action(ReminderActionReceiver.ACTION_SNOOZE_10, 2))
            .addAction(android.R.drawable.ic_menu_recent_history, "Mañana", action(ReminderActionReceiver.ACTION_SNOOZE_DAY, 3))
            .build()
        manager.notify(id.hashCode(), notification)
        if (urgent && android.provider.Settings.canDrawOverlays(context)) {
            val overlayIntent = Intent(context, UrgentOverlayService::class.java)
                .putExtra("id", id).putExtra("text", reminder.text)
            runCatching { androidx.core.content.ContextCompat.startForegroundService(context, overlayIntent) }
        }

        val repeat = if (urgent) 1 else reminder.repeatMinutes
        if (repeat > 0) ReminderEngine.schedule(context, reminder.copy(triggerAt = System.currentTimeMillis() + repeat * 60_000L))

        val pending = goAsync()
        Thread {
            var tts: TextToSpeech? = null
            try {
                val latch = java.util.concurrent.CountDownLatch(1)
                tts = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        tts?.language = Locale("es", "MX")
                        val speech = if (urgent) "Atención. Alerta urgente. ${reminder.text}. Confirma cuando esté atendido." else "Recordatorio. ${reminder.text}"
                        val params = android.os.Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, if (urgent || reminder.voiceMode == "ENERGETICA") 1.0f else 0.75f) }
                        tts?.speak(speech, TextToSpeech.QUEUE_FLUSH, params, "radar-${id}")
                    }
                    latch.countDown()
                }
                latch.await(8, java.util.concurrent.TimeUnit.SECONDS)
                Thread.sleep(6500)
            } finally {
                tts?.shutdown()
                pending.finish()
            }
        }.start()
    }
}