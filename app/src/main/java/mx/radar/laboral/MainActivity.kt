package mx.radar.laboral

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.app.TimePickerDialog
import android.provider.Settings
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity(), SensorEventListener {
    private var sensorManager: SensorManager? = null
    private var lastShake = 0L
    private val quickCaptureRequested = mutableStateOf(false)
    override fun onResume() {
        super.onResume()
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.also { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }
    override fun onPause() { sensorManager?.unregisterListener(this); super.onPause() }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    override fun onSensorChanged(event: SensorEvent?) {
        val e = event ?: return
        val magnitude = kotlin.math.sqrt(e.values[0]*e.values[0] + e.values[1]*e.values[1] + e.values[2]*e.values[2])
        val now = System.currentTimeMillis()
        if (magnitude > 25f && now - lastShake > 1800) { lastShake = now; runOnUiThread { quickCaptureRequested.value = true } }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 41)
        }
        setContent {
            MaterialTheme {
                var entries by remember { mutableStateOf(WhatsAppCaptureService.history.toList()) }
                var reminders by remember { mutableStateOf(ReminderEngine.all(this@MainActivity)) }
                var command by remember { mutableStateOf("") }
                var possibleTasks by remember { mutableStateOf(ReminderEngine.possibleTasks(this@MainActivity)) }
                var aliases by remember { mutableStateOf(ReminderEngine.aliases(this@MainActivity).joinToString(", ")) }
                var trustedSenders by remember { mutableStateOf(ReminderEngine.trustedSenders(this@MainActivity).joinToString(", ")) }
                var feedback by remember { mutableStateOf("Escribe: Avísame a las 10 de la mañana que debo comprar el pan") }
                var quickTask by remember { mutableStateOf("") }
                var quickPriority by remember { mutableStateOf("NORMAL") }
                var quickRepeat by remember { mutableStateOf(0) }
                var quickTime by remember { mutableStateOf("09:00") }
                if (quickCaptureRequested.value) {
                    AlertDialog(onDismissRequest = { quickCaptureRequested.value = false },
                        title = { Text("Captura rápida") },
                        text = { OutlinedTextField(value = quickTask, onValueChange = { quickTask = it }, label = { Text("¿Qué necesitas recordar?") }) },
                        confirmButton = { TextButton(onClick = { if (quickTask.isNotBlank()) { ReminderEngine.add(this@MainActivity, quickTask, System.currentTimeMillis() + 5 * 60_000L, quickPriority, quickRepeat); reminders = ReminderEngine.all(this@MainActivity); quickTask = "" }; quickCaptureRequested.value = false }) { Text("Guardar · 5 min") } },
                        dismissButton = { TextButton(onClick = { quickCaptureRequested.value = false }) { Text("Cancelar") } })
                }
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    Text("RADAR LABORAL", style = MaterialTheme.typography.headlineMedium)
                    Text("Una agenda única para tus recordatorios y avisos")
                    Text("CAPTURA RÁPIDA · Agita el teléfono con Radar abierto", style = MaterialTheme.typography.labelSmall)
                    OutlinedTextField(value = quickTask, onValueChange = { quickTask = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Nuevo recordatorio") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("NORMAL", "IMPORTANTE", "URGENTE").forEach { p -> FilterChip(selected = quickPriority == p, onClick = { quickPriority = p }, label = { Text(p) }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 10, 60, 1440).forEach { m -> FilterChip(selected = quickRepeat == m, onClick = { quickRepeat = m }, label = { Text(when(m) { 0 -> "Una vez"; 10 -> "10 min"; 60 -> "1 hora"; else -> "Diario" }) }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { TimePickerDialog(this@MainActivity, { _, h, m -> quickTime = String.format(Locale.US, "%02d:%02d", h, m) }, 9, 0, true).show() }) { Text("Hora: $quickTime") }
                        Button(onClick = {
                            val parts = quickTime.split(":"); val h = parts.getOrNull(0)?.toIntOrNull(); val m = parts.getOrNull(1)?.toIntOrNull()
                            if (quickTask.isBlank() || h == null || m == null || h !in 0..23 || m !in 0..59) feedback = "Revisa descripción y hora HH:mm."
                            else { val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY,h); set(Calendar.MINUTE,m); set(Calendar.SECOND,0); set(Calendar.MILLISECOND,0); if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR,1) }; val r = ReminderEngine.add(this@MainActivity, quickTask, cal.timeInMillis, quickPriority, quickRepeat, if (quickPriority == "URGENTE") "ENERGETICA" else "NORMAL"); reminders = ReminderEngine.all(this@MainActivity); feedback = "Agendado: ${r.text} · ${ReminderEngine.format(r.triggerAt)}"; quickTask = "" }
                        }, enabled = quickTask.isNotBlank()) { Text("Agendar") }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("RECONOCIMIENTO PERSONAL", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = aliases,
                        onValueChange = { aliases = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Tus nombres o alias, separados por coma") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = trustedSenders,
                        onValueChange = { trustedSenders = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Remitentes autorizados (opcional)") },
                        singleLine = true
                    )
                    OutlinedButton(
                        onClick = {
                            ReminderEngine.saveAliases(this@MainActivity, aliases)
                            ReminderEngine.saveTrustedSenders(this@MainActivity, trustedSenders)
                            feedback = "Reconocimiento personal guardado."
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Guardar reconocimiento") }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = command,
                        onValueChange = { command = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Escribe o dicta un recordatorio") },
                        placeholder = { Text("Avísame a las 10 de la mañana que debo comprar el pan") },
                        minLines = 2
                    )
                    Button(
                        onClick = {
                            val parsed = ReminderEngine.parse(command)
                            if (parsed == null) {
                                feedback = "No reconocí el comando. Usa «Avísame a las 10:00 que ...»."
                            } else {
                                val saved = ReminderEngine.add(this@MainActivity, parsed.task, parsed.at, parsed.priority)
                                reminders = ReminderEngine.all(this@MainActivity)
                                command = ""
                                feedback = "Agendado: ${saved.text} · ${ReminderEngine.format(saved.triggerAt)} · ${saved.priority}"
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = command.isNotBlank()
                    ) { Text("Crear recordatorio") }
                    Text(feedback, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Activar acceso a notificaciones") }
                    OutlinedButton(
                        onClick = {
                            if (Settings.canDrawOverlays(this@MainActivity)) {
                                feedback = "Permiso de ventana flotante concedido."
                            } else {
                                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (Settings.canDrawOverlays(this@MainActivity)) "Ventana flotante: activada" else "Permitir ventana flotante urgente") }
                    OutlinedButton(
                        onClick = {
                            entries = WhatsAppCaptureService.history.toList()
                            reminders = ReminderEngine.all(this@MainActivity)
                            possibleTasks = ReminderEngine.possibleTasks(this@MainActivity)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Actualizar") }
                    Spacer(Modifier.height(12.dp))
                    Text("POSIBLES TAREAS · ${possibleTasks.size}", style = MaterialTheme.typography.titleLarge)
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(possibleTasks) { candidate ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Text("POR CONFIRMAR · ${candidate.source}", style = MaterialTheme.typography.labelSmall)
                                    Text("Remitente: ${candidate.sender}", style = MaterialTheme.typography.bodySmall)
                                    Text(candidate.body, style = MaterialTheme.typography.bodyMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = {
                                            command = "Avísame a las 10:00 am que ${candidate.body}"
                                            ReminderEngine.dismissPossibleTask(this@MainActivity, candidate.id)
                                            possibleTasks = ReminderEngine.possibleTasks(this@MainActivity)
                                            feedback = "Revisa y edita el texto: cambia la hora y elimina lo que no sea parte de la tarea."
                                        }) { Text("Preparar recordatorio") }
                                        TextButton(onClick = {
                                            ReminderEngine.dismissPossibleTask(this@MainActivity, candidate.id)
                                            possibleTasks = ReminderEngine.possibleTasks(this@MainActivity)
                                        }) { Text("Descartar") }
                                    }
                                }
                            }
                        }
                        item { Text("AGENDA · ${reminders.count { !it.done }} pendientes", style = MaterialTheme.typography.titleLarge) }
                        items(reminders.filter { !it.done }) { reminder ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(reminder.priority, style = MaterialTheme.typography.labelSmall)
                                    Text(reminder.text, style = MaterialTheme.typography.titleMedium)
                                    Text(ReminderEngine.format(reminder.triggerAt), style = MaterialTheme.typography.bodySmall)
                                    TextButton(onClick = {
                                        ReminderEngine.markDone(this@MainActivity, reminder.id)
                                        reminders = ReminderEngine.all(this@MainActivity)
                                    }) { Text("Atendido") }
                                }
                            }
                        }
                        item { Text("AVISOS CAPTURADOS · ${entries.size}", style = MaterialTheme.typography.titleMedium) }
                        items(entries.reversed()) { item ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp)) {
                                    Text("${item.priority} · ${item.source}", style = MaterialTheme.typography.titleSmall)
                                    Text(item.sender)
                                    Text(item.body)
                                    Text(item.time, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
