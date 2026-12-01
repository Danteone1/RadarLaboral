package mx.radar.laboral

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        when (intent.action) {
            ACTION_DONE -> ReminderEngine.markDone(context, id)
            ACTION_SNOOZE_10 -> ReminderEngine.snooze(context, id, 10)
            ACTION_SNOOZE_DAY -> ReminderEngine.snooze(context, id, 24 * 60)
        }
    }
    companion object {
        const val ACTION_DONE = "mx.radar.laboral.ACTION_DONE"
        const val ACTION_SNOOZE_10 = "mx.radar.laboral.ACTION_SNOOZE_10"
        const val ACTION_SNOOZE_DAY = "mx.radar.laboral.ACTION_SNOOZE_DAY"
    }
}