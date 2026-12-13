package com.example.jarvis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import java.util.Locale

class JarvisListeningService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var speechEngine: TextToSpeech? = null
    private var speechReady = false
    private var listening = false
    private var speaking = false
    private var languageTag = "en-IN"
    private var awaitingCommandUntil = 0L

    override fun onCreate() {
        super.onCreate()
        languageTag = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
            .getString(PREF_LANGUAGE, "en-IN") ?: "en-IN"
        createNotificationChannel()
        speechEngine = TextToSpeech(this) { status ->
            speechReady = status == TextToSpeech.SUCCESS
            if (speechReady) {
                speechEngine?.language = Locale.forLanguageTag(languageTag)
                speechEngine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit

                    override fun onDone(utteranceId: String?) {
                        handler.post {
                            speaking = false
                            scheduleListening(500)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        handler.post {
                            speaking = false
                            scheduleListening(500)
                        }
                    }
                })
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopListening()
            return START_NOT_STICKY
        }

        val nextLanguage = intent?.getStringExtra(EXTRA_LANGUAGE)
        if (!nextLanguage.isNullOrBlank() && nextLanguage != languageTag) {
            languageTag = nextLanguage
            speechEngine?.language = Locale.forLanguageTag(languageTag)
            releaseRecognizer()
        }

        getSharedPreferences(PREFERENCES, MODE_PRIVATE)
            .edit()
            .putBoolean(PREF_ENABLED, true)
            .putString(PREF_LANGUAGE, languageTag)
            .apply()

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (recognizer == null) createRecognizer()
        else scheduleListening(100)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        releaseRecognizer()
        speechEngine?.stop()
        speechEngine?.shutdown()
        speechEngine = null
        super.onDestroy()
    }

    private fun createRecognizer() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        ) {
            updateNotification("On-device speech recognition isn't available on this device.")
            stopListening()
            return
        }

        recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {
                    listening = true
                    updateNotification("Listening for “Jarvis” · ${languageLabel()}")
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    listening = false
                }

                override fun onError(error: Int) {
                    listening = false
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        stopListening()
                    } else if (!speaking) {
                        when (error) {
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                            SpeechRecognizer.ERROR_SERVER_DISCONNECTED
                            -> updateNotification("Offline speech pack unavailable. Install the ${languageLabel()} voice pack.")
                        }
                        scheduleListening(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1500 else 2500)
                    }
                }

                override fun onResults(results: android.os.Bundle?) {
                    listening = false
                    val transcript = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    if (!transcript.isNullOrBlank()) processTranscript(transcript)
                    else scheduleListening(300)
                }

                override fun onPartialResults(partialResults: android.os.Bundle?) = Unit
                override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
            })
        }
        scheduleListening(300)
    }

    private fun processTranscript(transcript: String) {
        val wakeWord = WAKE_WORD.find(transcript)
        if (wakeWord != null) {
            val command = transcript.removeRange(wakeWord.range).trim(' ', ',', '.', '!', '?')
            if (command.isBlank()) {
                awaitingCommandUntil = System.currentTimeMillis() + COMMAND_WINDOW_MS
                speak(
                    wakeGreeting(
                        getSharedPreferences(PREFERENCES, MODE_PRIVATE).getString(PREF_NAME, "Boss") ?: "Boss",
                        languageTag,
                    ),
                )
            } else {
                awaitingCommandUntil = 0L
                runCommand(command)
            }
        } else if (System.currentTimeMillis() <= awaitingCommandUntil) {
            awaitingCommandUntil = 0L
            runCommand(transcript)
        } else {
            scheduleListening(250)
        }
    }

    private fun runCommand(command: String) {
        val parsed = parseAssistantCommand(command)
        val reply = parsed.action?.let(::performAction) ?: parsed.reply.orEmpty()
        if (reply.isNotBlank()) {
            val name = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
                .getString(PREF_NAME, "Boss") ?: "Boss"
            val completion = commandCompletion(localizeAssistantReply(reply, languageTag), name, languageTag)
            updateNotification(completion)
            speak(completion)
        }
        else scheduleListening(700)
    }

    private fun performAction(action: AssistantAction): String = performAssistantAction(action)

    private fun speak(message: String) {
        if (!speechReady) {
            scheduleListening(500)
            return
        }
        listening = false
        speaking = true
        recognizer?.cancel()
        speechEngine?.setLanguage(Locale.forLanguageTag(languageTag))
        speechEngine?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis-background-reply")
    }

    private fun scheduleListening(delayMillis: Long) {
        if (recognizer == null || listening || speaking || !getSharedPreferences(PREFERENCES, MODE_PRIVATE)
                .getBoolean(PREF_ENABLED, false)
        ) {
            return
        }
        handler.removeCallbacks(startListeningRunnable)
        handler.postDelayed(startListeningRunnable, delayMillis)
    }

    private val startListeningRunnable = Runnable {
        val speechRecognizer = recognizer ?: return@Runnable
        if (listening) return@Runnable
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            speechRecognizer.startListening(intent)
            listening = true
        } catch (_: IllegalStateException) {
            listening = false
            scheduleListening(1200)
        }
    }

    private fun releaseRecognizer() {
        handler.removeCallbacks(startListeningRunnable)
        recognizer?.setRecognitionListener(null)
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        listening = false
    }

    private fun stopListening() {
        getSharedPreferences(PREFERENCES, MODE_PRIVATE)
            .edit()
            .putBoolean(PREF_ENABLED, false)
            .apply()
        releaseRecognizer()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Jarvis hands-free listening",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Visible while Jarvis listens for its wake word."
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(message: String = "Listening on this device for “Jarvis” · $languageTag"): Notification {
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, JarvisListeningService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val openIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Jarvis hands-free is on")
            .setContentText(message)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Stop listening", stopIntent)
            .build()
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(message))
    }

    private fun languageLabel(): String = if (languageTag == "hi-IN") "Hindi" else "English"

    companion object {
        const val ACTION_START = "com.example.jarvis.action.START_LISTENING"
        const val ACTION_STOP = "com.example.jarvis.action.STOP_LISTENING"
        const val EXTRA_LANGUAGE = "speech_language"
        const val PREFERENCES = "jarvis_settings"
        const val PREF_ENABLED = "hands_free_enabled"
        const val PREF_LANGUAGE = "speech_language"
        const val PREF_NAME = "assistant_user_name"
        const val NOTIFICATION_ID = 4210
        private const val CHANNEL_ID = "jarvis_hands_free"
        private const val COMMAND_WINDOW_MS = 10_000L
        private val WAKE_WORD = Regex("""(?i)(?:\bhey\s+)?jarvis\b|जार्विस|जारविस""")
    }
}
