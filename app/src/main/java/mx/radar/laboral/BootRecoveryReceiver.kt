package mx.radar.laboral

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != "android.intent.action.MY_PACKAGE_REPLACED") return
        val now = System.currentTimeMillis()
        ReminderEngine.all(context).filter { !it.done }.forEach { reminder ->
            // Si venció mientras el teléfono estaba apagado, disparar al terminar el arranque.
            val restored = if (reminder.triggerAt <= now)
                reminder.copy(triggerAt = now + 5_000L) else reminder
            ReminderEngine.schedule(context, restored)
        }
    }
}
