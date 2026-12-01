package mx.radar.laboral

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class UrgentOverlayService : Service() {
    private var windowManager: WindowManager? = null
    private var overlay: LinearLayout? = null
    private var colorAnimator: ValueAnimator? = null
    private var blinkAnimator: ValueAnimator? = null
    private var reminderId: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        reminderId = intent?.getStringExtra("id") ?: ""
        val text = intent?.getStringExtra("text") ?: "Alerta urgente"
        if (reminderId.isBlank()) { stopSelf(); return START_NOT_STICKY }

        val notification = NotificationCompat.Builder(this, "radar_alarm")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Radar Laboral activo")
            .setContentText("Alerta urgente en pantalla")
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .build()
        startForeground(7301, notification)

        if (!Settings.canDrawOverlays(this)) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        showOverlay(text)
        return START_NOT_STICKY
    }

    private fun showOverlay(text: String) {
        removeOverlay()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(Color.rgb(150, 0, 0))
                setStroke(dp(3), Color.YELLOW)
            }
            elevation = dp(12).toFloat()
        }
        val heading = TextView(this).apply {
            this.text = "⚠ ALERTA URGENTE · RADAR"
            setTextColor(Color.WHITE)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val body = TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(14))
        }
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun actionButton(label: String, action: String) = Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener {
                sendBroadcast(Intent(this@UrgentOverlayService, ReminderActionReceiver::class.java)
                    .setAction(action).putExtra("id", reminderId))
                stopSelf()
            }
        }
        actions.addView(actionButton("Atendido", ReminderActionReceiver.ACTION_DONE),
            LinearLayout.LayoutParams(0, dp(48), 1f))
        actions.addView(actionButton("10 min", ReminderActionReceiver.ACTION_SNOOZE_10),
            LinearLayout.LayoutParams(0, dp(48), 1f))
        actions.addView(actionButton("Mañana", ReminderActionReceiver.ACTION_SNOOZE_DAY),
            LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(heading)
        root.addView(body)
        root.addView(actions)
        overlay = root
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(42)
        }
        runCatching { windowManager?.addView(root, params) }.onFailure { stopSelf() }

        colorAnimator = ValueAnimator.ofObject(ArgbEvaluator(), Color.rgb(125, 0, 0), Color.rgb(255, 145, 0)).apply {
            duration = 650
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener {
                (root.background as? GradientDrawable)?.setColor(it.animatedValue as Int)
            }
            start()
        }
        blinkAnimator = ValueAnimator.ofFloat(1f, 0.45f).apply {
            duration = 420
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener { root.alpha = it.animatedValue as Float }
            start()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun removeOverlay() {
        colorAnimator?.cancel(); colorAnimator = null
        blinkAnimator?.cancel(); blinkAnimator = null
        overlay?.let { view -> runCatching { windowManager?.removeView(view) } }
        overlay = null
    }

    override fun onDestroy() {
        removeOverlay()
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        super.onDestroy()
    }
}
