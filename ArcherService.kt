package com.archer.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

/** Background voice loop: onno app-er bhitore thakleo shunte thake. */
class ArcherService : Service() {
    companion object {
        @Volatile var instance: ArcherService? = null
        @Volatile var state = "IDLE"
        var stateCb: ((String) -> Unit)? = null
        var logCb: (() -> Unit)? = null
        val logBuf = StringBuilder()
        fun running() = instance != null

        fun submit(text: String) { instance?.let { s -> s.ui.post { if (!s.busy) s.handleUser(text) } } }
    }

    val ui = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val history = mutableListOf<Msg>()
    private lateinit var store: Store
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    var busy = false
    private var muted = false
    private var wm: WindowManager? = null
    private var orb: OrbView? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        instance = this
        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                ttsReady = true
                val loc = if (store.lang == "bn") Locale("bn", "BD") else Locale.US
                val r = tts?.setLanguage(loc)
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) tts?.language = Locale.US
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onError(id: String?) { ui.post { doneSpeaking() } }
                    override fun onDone(id: String?) { ui.post { doneSpeaking() } }
                })
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startFg()
        addOverlay()
        muted = false
        listen()
        return START_STICKY
    }

    private fun startFg() {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel("archer", "ARCHER AI", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        }
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n: Notification = NotificationCompat.Builder(this, "archer")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("ARCHER AI shunchhe")
            .setContentText("Kotha bolo. Bondho korte app khule STOP chapo.")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(1, n)
    }

    // ------------------------------------------------------------ overlay orb

    private fun addOverlay() {
        if (orb != null || !Settings.canDrawOverlays(this)) return
        val d = resources.displayMetrics.density
        val size = (84 * d).toInt()
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val lp = WindowManager.LayoutParams(
            size, size, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = (8 * d).toInt(); y = (90 * d).toInt() }
        val o = OrbView(this)
        o.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - sx).toInt(); val dy = (e.rawY - sy).toInt()
                        if (abs(dx) > 12 || abs(dy) > 12) moved = true
                        lp.x = ox - dx; lp.y = oy + dy
                        wm?.updateViewLayout(v, lp)
                    }
                    MotionEvent.ACTION_UP -> if (!moved) toggleMute()
                }
                return true
            }
        })
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        try { wm?.addView(o, lp); orb = o } catch (_: Exception) {}
    }

    private fun toggleMute() {
        muted = !muted
        if (muted) { recognizer?.cancel(); if (!busy) setState("IDLE") }
        else if (!busy) listen()
    }

    // ------------------------------------------------------------ voice loop

    private fun setState(s: String) {
        state = s
        orb?.state = when (s) {
            "LISTENING" -> OrbView.State.LISTENING
            "THINKING" -> OrbView.State.THINKING
            "SPEAKING" -> OrbView.State.SPEAKING
            else -> OrbView.State.IDLE
        }
        stateCb?.invoke(s)
    }

    private fun addLog(who: String, text: String) {
        logBuf.append("$who: $text\n\n")
        if (logBuf.length > 6000) logBuf.delete(0, logBuf.length - 6000)
        logCb?.invoke()
    }

    private fun listen() {
        if (busy || muted) return
        if (!Perms.micOk(this)) { stopSelf(); return }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { addLog("ARCHER", "Speech recognition nai (Google app lagbe)"); stopSelf(); return }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(p: Bundle?) { setState("LISTENING") }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(v: Float) {}
                    override fun onBufferReceived(b: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onPartialResults(p: Bundle?) {}
                    override fun onEvent(t: Int, p: Bundle?) {}
                    override fun onError(e: Int) {
                        if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { stopSelf(); return }
                        if (!busy && !muted) ui.postDelayed({ listen() }, 700)
                    }
                    override fun onResults(r: Bundle?) {
                        val t = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (t.isNullOrBlank()) { if (!busy && !muted) ui.postDelayed({ listen() }, 300) }
                        else handleUser(t)
                    }
                })
            }
        }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, store.langTag)
        }
        try { recognizer?.startListening(i) } catch (_: Exception) {}
    }

    fun handleUser(text: String) {
        busy = true
        addLog("YOU", text)
        history.add(Msg("user", text))
        setState("THINKING")
        io.execute {
            val res = try { Brain.ask(store, history) }
            catch (e: Exception) { BrainResult("Network error: ${e.message}", emptyList()) }
            ui.post {
                history.add(Msg("assistant", res.reply.ifBlank { "ok" }))
                addLog("ARCHER", res.reply)
                for (a in res.actions) Actions.run(this, store, a) {
                    startActivity(Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra("news", true))
                }
                speak(res.reply)
            }
        }
    }

    private fun speak(text: String) {
        if (!ttsReady || text.isBlank()) { doneSpeaking(); return }
        setState("SPEAKING")
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "u")
    }

    private fun doneSpeaking() {
        busy = false
        if (muted) setState("IDLE") else { setState("LISTENING"); ui.postDelayed({ listen() }, 300) }
    }

    override fun onDestroy() {
        instance = null
        recognizer?.destroy(); tts?.shutdown(); io.shutdownNow()
        try { orb?.let { wm?.removeView(it) } } catch (_: Exception) {}
        orb = null
        state = "IDLE"; stateCb?.invoke("IDLE")
        super.onDestroy()
    }
}
