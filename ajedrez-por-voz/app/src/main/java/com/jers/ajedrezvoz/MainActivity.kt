package com.jers.ajedrezvoz

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.File
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var web: WebView
    private var pendingStart = false
    private val requestAudio = 501
    private var engine: Process? = null
    private var engineInput: OutputStreamWriter? = null
    private val engineLock = Any()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = WebViewClient()
        web.webChromeClient = WebChromeClient()
        web.addJavascriptInterface(AndroidSpeechBridge(), "AndroidSpeech")
        web.addJavascriptInterface(AndroidEngineBridge(), "AndroidEngine")
        setContentView(web)
        web.loadUrl("file:///android_asset/index.html")
    }

    inner class AndroidSpeechBridge {
        @JavascriptInterface
        fun startListening() {
            runOnUiThread {
                if (!SpeechRecognizer.isRecognitionAvailable(this@MainActivity)) {
                    jsError("service-not-allowed")
                    return@runOnUiThread
                }
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    pendingStart = true
                    requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), requestAudio)
                } else launchRecognition()
            }
        }
    }

    inner class AndroidEngineBridge {
        @JavascriptInterface
        fun start() { startStockfish() }

        @JavascriptInterface
        fun analyze(fen: String, depth: Int) {
            val safeFen = fen.trim()
            if (safeFen.split(" ").size != 6 || safeFen.length > 200) {
                engineCallback("error", "FEN inválido")
                return
            }
            thread(name = "stockfish-command") {
                try {
                    ensureStockfish()
                    synchronized(engineLock) {
                        engineInput?.apply {
                            write("stop\n")
                            write("position fen $safeFen\n")
                            write("go depth ${depth.coerceIn(8, 18)}\n")
                            flush()
                        } ?: throw IllegalStateException("No se pudo iniciar Stockfish")
                    }
                } catch (e: Exception) {
                    engineCallback("error", e.message ?: "Error al iniciar Stockfish")
                }
            }
        }

        @JavascriptInterface
        fun stop() {
            synchronized(engineLock) {
                try { engineInput?.write("stop\n"); engineInput?.flush() } catch (_: Exception) {}
            }
        }
    }

    private fun startStockfish() {
        thread(name = "stockfish-start") {
            try {
                ensureStockfish()
                engineCallback("ready", "Stockfish listo")
            } catch (e: Exception) {
                engineCallback("error", e.message ?: "Stockfish no disponible")
            }
        }
    }

    private fun ensureStockfish() {
        synchronized(engineLock) {
            if (engine?.isAlive == true && engineInput != null) return
            val binary = File(filesDir, "stockfish")
            if (!binary.exists()) {
                assets.open("stockfish").use { input -> binary.outputStream().use { input.copyTo(it) } }
                binary.setExecutable(true, true)
            }
            val process = ProcessBuilder(binary.absolutePath)
                .directory(filesDir)
                .redirectErrorStream(true)
                .start()
            engine = process
            engineInput = OutputStreamWriter(process.outputStream)
            thread(name = "stockfish-output") {
                try {
                    BufferedReader(InputStreamReader(process.inputStream)).useLines { lines ->
                        lines.forEach { line ->
                            when {
                                line.startsWith("bestmove ") -> engineCallback("bestmove", line)
                                line.startsWith("info ") -> engineCallback("info", line)
                                line.startsWith("uciok") -> engineCallback("uciok", line)
                                line.startsWith("readyok") -> engineCallback("readyok", line)
                            }
                        }
                    }
                } catch (e: Exception) {
                    engineCallback("error", e.message ?: "Se interrumpió Stockfish")
                }
            }
            engineInput?.apply {
                write("uci\n")
                write("setoption name Threads value 1\n")
                write("setoption name Hash value 64\n")
                write("setoption name MultiPV value 3\n")
                write("isready\n")
                flush()
            }
        }
    }

    private fun engineCallback(type: String, message: String) {
        val safeType = org.json.JSONObject.quote(type)
        val safeMessage = org.json.JSONObject.quote(message)
        runOnUiThread {
            if (::web.isInitialized) web.evaluateJavascript(
                "window.onStockfishMessage && window.onStockfishMessage($safeType,$safeMessage);", null
            )
        }
    }

    private fun launchRecognition() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "es-MX")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Di tu jugada de ajedrez")
        }
        try { startActivityForResult(intent, requestAudio) }
        catch (_: Exception) { jsError("service-not-allowed") }
    }

    @Deprecated("Deprecated Android callback retained for broad compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestAudio) {
            if (resultCode == RESULT_OK) {
                val transcript = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                if (!transcript.isNullOrBlank()) {
                    val safe = org.json.JSONObject.quote(transcript)
                    web.evaluateJavascript("window.onNativeSpeechResult && window.onNativeSpeechResult($safe);", null)
                } else jsError("no-speech")
            } else jsError("no-speech")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == requestAudio) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED && pendingStart) {
                pendingStart = false
                launchRecognition()
            } else {
                pendingStart = false
                jsError("not-allowed")
            }
        }
    }

    override fun onDestroy() {
        synchronized(engineLock) {
            try { engineInput?.write("quit\n"); engineInput?.flush() } catch (_: Exception) {}
            engineInput?.close()
            engine?.destroy()
            engine = null
            engineInput = null
        }
        super.onDestroy()
    }

    private fun jsError(code: String) {
        val safe = org.json.JSONObject.quote(code)
        web.evaluateJavascript("window.onNativeSpeechError && window.onNativeSpeechError($safe);", null)
    }
}
