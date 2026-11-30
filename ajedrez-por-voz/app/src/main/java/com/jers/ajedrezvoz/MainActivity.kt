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

class MainActivity : Activity() {
    private lateinit var web: WebView
    private var pendingStart = false
    private val requestAudio = 501
    private val requestSpeech = 502

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = WebViewClient()
        web.webChromeClient = WebChromeClient()
        web.addJavascriptInterface(AndroidSpeechBridge(), "AndroidSpeech")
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

    private fun launchRecognition() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "es-MX")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Di tu jugada de ajedrez")
        }
        try { startActivityForResult(intent, requestSpeech) }
        catch (_: Exception) { jsError("service-not-allowed") }
    }

    @Deprecated("Deprecated Android callback retained for broad compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestSpeech) {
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

    private fun jsError(code: String) {
        val safe = org.json.JSONObject.quote(code)
        web.evaluateJavascript("window.onNativeSpeechError && window.onNativeSpeechError($safe);", null)
    }
}
