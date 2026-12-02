package com.wavelength.music.voice

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.provider.Settings
import android.speech.*
import androidx.core.content.ContextCompat
import com.wavelength.music.MainActivity

class VoiceActivationService : Service() {
    companion object {
        const val PREFS = "az_voice"
        const val ENABLED = "enabled"
        private const val CHANNEL = "az_voice_listening"
        fun enabled(context: Context) = context.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(ENABLED, false)
        fun supported(context: Context) = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        fun start(context: Context): Boolean {
            if (!supported(context) || !Settings.canDrawOverlays(context) ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
            return runCatching { ContextCompat.startForegroundService(context, Intent(context, VoiceActivationService::class.java)); true }.getOrDefault(false)
        }
        fun setEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(ENABLED, enabled).apply()
        }
    }
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var generation = 0
    private var lastLaunch = -10000L
    private var registered = false
    private fun unlocked() = getSystemService(PowerManager::class.java).isInteractive &&
        !getSystemService(KeyguardManager::class.java).isKeyguardLocked
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) cancelListening() else schedule(300)
        }
    }
    override fun onBind(intent: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(CHANNEL, "AzMusic voice activation", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 1, Intent(this, VoiceActivationService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else Notification.Builder(this)
        startForeground(7831, builder.setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("AzMusic voice activation").setContentText("Say Hey Music when unlocked")
            .setContentIntent(open).setOngoing(true).addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stop).build())
        ContextCompat.registerReceiver(this, receiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        registered = true
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { setEnabled(this, false); stopSelf() }
        else if (!enabled(this) || !supported(this)) stopSelf()
        else if (recognizer == null) schedule(0)
        return START_NOT_STICKY
    }
    private fun cancelListening() {
        generation++
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
    }
    private fun schedule(delay: Long) {
        cancelListening()
        if (enabled(this) && unlocked()) handler.postDelayed({ listen() }, delay)
    }
    private fun listen() {
        if (!enabled(this) || !unlocked()) return
        if (!supported(this) || !Settings.canDrawOverlays(this) ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            setEnabled(this, false); stopSelf(); return
        }
        val token = generation
        try {
            val engine = SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            recognizer = engine
            engine.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    if (token != generation) return
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS || error == 12 || error == 13) {
                        setEnabled(this@VoiceActivationService, false); stopSelf()
                    } else schedule(1500)
                }
                override fun onResults(results: Bundle?) {
                    if (token != generation) return
                    val match = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().any {
                        it.trim().lowercase(java.util.Locale.ROOT).replace(Regex("[^a-z ]"), "").replace(Regex(" +"), " ") == "hey music"
                    }
                    val now = SystemClock.elapsedRealtime()
                    if (match && unlocked() && enabled(this@VoiceActivationService) && now - lastLaunch > 3000) {
                        lastLaunch = now
                        runCatching { startActivity(Intent(this@VoiceActivationService, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
                    }
                    schedule(400)
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            engine.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            })
        } catch (e: Exception) { setEnabled(this, false); stopSelf() }
    }
    override fun onDestroy() {
        cancelListening()
        if (registered) unregisterReceiver(receiver)
        super.onDestroy()
    }
}
