package com.studyvoice.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.util.Base64
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import okhttp3.Call
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class VoiceConversationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile private var conversationActive = false
    @Volatile private var audioRecord: AudioRecord? = null
    private var loopJob: Job? = null
    private var sessionId: String? = null
    private var mediaPlayer: MediaPlayer? = null
    private var playbackContinuation: CancellableContinuation<Unit>? = null
    @Volatile private var activeHttpCall: Call? = null
    private var lastError: String? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            VoiceContract.ACTION_STOP -> stopConversation()
            VoiceContract.ACTION_START, null -> startConversation()
        }
        return START_NOT_STICKY
    }

    private fun startConversation() {
        if (conversationActive) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Microphone permission is required.", Toast.LENGTH_LONG).show()
            stopSelf()
            return
        }
        conversationActive = true
        lastError = null
        updateForeground("Starting conversation…")
        broadcastConversation(true)
        broadcastState(VoiceContract.STATE_THINKING)
        loopJob = scope.launch { runConversationLoop() }
    }

    private fun stopConversation() {
        if (!conversationActive) {
            if (loopJob == null) stopSelf()
            return
        }
        conversationActive = false
        activeHttpCall?.cancel()
        activeHttpCall = null
        runCatching { audioRecord?.stop() }
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        playbackContinuation?.let { continuation ->
            if (continuation.isActive) continuation.resume(Unit)
        }
        playbackContinuation = null
        updateForeground("Ending conversation…")
        // The loop owns session cleanup; it exits after the current provider request returns.
    }

    private suspend fun runConversationLoop() {
        var silenceCount = 0
        var accessToken: String? = null
        try {
            val token = CredentialStore(this).getToken()
                ?: throw IllegalStateException("Sign in to your ELDZIT account before starting a conversation.")
            accessToken = token
            sessionId = withContext(Dispatchers.IO) {
                VoiceApi.createConversation(BuildConfig.API_BASE_URL, token) { call ->
                    activeHttpCall = call
                    if (!conversationActive) call?.cancel()
                }
            }
            while (conversationActive) {
                broadcastState(VoiceContract.STATE_LISTENING)
                updateForeground("Listening for your next question")
                val wav = withContext(Dispatchers.IO) { captureUtterance() }
                if (!conversationActive) {
                    wav?.fill(0)
                    break
                }
                if (wav == null) {
                    silenceCount += 1
                    if (silenceCount >= 2) {
                        lastError = "No speech detected. Double-tap the dot to start again."
                        break
                    }
                    updateForeground("Still here? Say something to continue")
                    delay(500)
                    continue
                }
                silenceCount = 0
                broadcastState(VoiceContract.STATE_THINKING)
                updateForeground("Thinking about your question")
                val result = try {
                    withContext(Dispatchers.IO) {
                        VoiceApi.sendTurn(
                            BuildConfig.API_BASE_URL,
                            token,
                            sessionId ?: error("Conversation session ended"),
                            wav,
                        ) { call ->
                            activeHttpCall = call
                            if (!conversationActive) call?.cancel()
                        }
                    }
                } finally {
                    wav.fill(0)
                }
                if (!conversationActive) break
                broadcastState(VoiceContract.STATE_SPEAKING)
                updateForeground("Speaking · Double-tap the dot to end")
                for (audioChunk in result.audioChunks) {
                    if (!conversationActive) break
                    playReply(audioChunk)
                }
                if (conversationActive) {
                    withContext(Dispatchers.IO) {
                        VoiceApi.acknowledgeDelivery(BuildConfig.API_BASE_URL, token, result.recordingId)
                    }
                    delay(300)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (conversationActive) lastError = error.message ?: "The conversation could not continue."
        } finally {
            conversationActive = false
            activeHttpCall?.cancel()
            activeHttpCall = null
            runCatching { audioRecord?.stop() }
            audioRecord = null
            val oldSession = sessionId
            sessionId = null
            val cleanupToken = accessToken
            if (oldSession != null && cleanupToken != null) {
                withContext(NonCancellable + Dispatchers.IO) {
                    runCatching { VoiceApi.endConversation(BuildConfig.API_BASE_URL, cleanupToken, oldSession) }
                }
            }
            broadcastConversation(false)
            broadcastState(if (lastError.isNullOrBlank()) VoiceContract.STATE_IDLE else VoiceContract.STATE_ERROR)
            lastError?.let { message -> Toast.makeText(this@VoiceConversationService, message, Toast.LENGTH_LONG).show() }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    /** Returns a complete WAV after end-of-speech; null means no usable speech was detected. */
    private fun captureUtterance(): ByteArray? {
        val sampleRate = 16_000
        val minimum = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minimum <= 0) throw IllegalStateException("This device cannot record microphone audio.")
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minimum * 2, 8192),
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw IllegalStateException("Could not initialise the microphone.")
        }
        audioRecord = recorder
        val pcm = WipingOutputStream()
        val chunk = ByteArray(4096)
        var noSpeech = false
        val startedAt = System.currentTimeMillis()
        val detector = VoiceActivityDetector(noSpeechTimeoutMs = 22_000L)
        try {
            recorder.startRecording()
            while (conversationActive && System.currentTimeMillis() - startedAt < MAX_CAPTURE_MS) {
                val count = recorder.read(chunk, 0, chunk.size)
                if (count > 0) {
                    pcm.write(chunk, 0, count)
                    when (detector.feed(chunk, count)) {
                        VoiceActivityDetector.Event.SPEECH_ENDED -> break
                        VoiceActivityDetector.Event.NO_SPEECH -> {
                            noSpeech = true
                            break
                        }
                        else -> Unit
                    }
                } else if (count < 0) {
                    throw IllegalStateException("Microphone capture failed ($count).")
                }
            }
        } finally {
            runCatching { if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop() }
            runCatching { recorder.release() }
            if (audioRecord === recorder) audioRecord = null
            chunk.fill(0)
        }
        if (!conversationActive || noSpeech) {
            pcm.wipe()
            return null
        }
        val bytes = pcm.toByteArray()
        pcm.wipe()
        if (bytes.size < MIN_AUDIO_BYTES) {
            bytes.fill(0)
            return null
        }
        return try {
            makeWav(bytes, sampleRate)
        } finally {
            bytes.fill(0)
        }
    }

    private suspend fun playReply(audioBase64: String) {
        val audio = Base64.decode(audioBase64, Base64.DEFAULT)
        if (audio.isEmpty() || audio.size > MAX_REPLY_BYTES) {
            audio.fill(0)
            throw IllegalStateException("The spoken answer audio was invalid.")
        }
        val file = File(cacheDir, "studyvoice-${UUID.randomUUID()}.mp3")
        try {
            file.writeBytes(audio)
        } finally {
            audio.fill(0)
        }
        try {
            withContext(Dispatchers.Main.immediate) {
                suspendCancellableCoroutine { continuation ->
                    val player = MediaPlayer()
                    mediaPlayer = player
                    playbackContinuation = continuation
                    val finish: () -> Unit = {
                        if (mediaPlayer === player) mediaPlayer = null
                        if (playbackContinuation === continuation) playbackContinuation = null
                        runCatching { player.reset() }
                        runCatching { player.release() }
                    }
                    player.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    player.setOnPreparedListener {
                        if (conversationActive) it.start()
                        else {
                            finish()
                            if (continuation.isActive) continuation.resume(Unit)
                        }
                    }
                    player.setOnCompletionListener {
                        finish()
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                    player.setOnErrorListener { _, what, extra ->
                        finish()
                        if (continuation.isActive) continuation.resumeWithException(
                            IllegalStateException("Audio playback failed ($what/$extra)."),
                        )
                        true
                    }
                    continuation.invokeOnCancellation { finish() }
                    try {
                        player.setDataSource(file.absolutePath)
                        player.prepareAsync()
                    } catch (error: Exception) {
                        finish()
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
                }
            }
        } finally {
            runCatching { file.delete() }
            mediaPlayer = null
        }
    }

    private fun makeWav(pcm: ByteArray, sampleRate: Int): ByteArray {
        val size = 44 + pcm.size
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(size - 8)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1.toShort())
            putShort(1.toShort())
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2.toShort())
            putShort(16.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcm.size)
            put(pcm)
        }.array()
    }

    private fun updateForeground(message: String) {
        val stopIntent = Intent(this, VoiceConversationService::class.java).setAction(VoiceContract.ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("StudyVoice conversation")
            .setContentText(message)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "End conversation", stopPendingIntent)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "StudyVoice conversation", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun broadcastState(state: String) {
        sendBroadcast(Intent(VoiceContract.ACTION_VOICE_STATE).setPackage(packageName).putExtra(VoiceContract.EXTRA_VOICE_STATE, state))
    }

    private fun broadcastConversation(active: Boolean) {
        sendBroadcast(Intent(VoiceContract.ACTION_CONVERSATION_STATE).setPackage(packageName).putExtra(VoiceContract.EXTRA_CONVERSATION_ACTIVE, active))
    }

    override fun onDestroy() {
        conversationActive = false
        activeHttpCall?.cancel()
        activeHttpCall = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        playbackContinuation?.let { continuation -> if (continuation.isActive) continuation.cancel() }
        playbackContinuation = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private class WipingOutputStream : ByteArrayOutputStream() {
        fun wipe() { buf.fill(0); reset() }
    }

    companion object {
        private const val CHANNEL_ID = "studyvoice_conversation"
        private const val NOTIFICATION_ID = 5102
        private const val MAX_CAPTURE_MS = 30_000L
        private const val MIN_AUDIO_BYTES = 9_600 // 300 ms at 16 kHz PCM16 mono
        private const val MAX_REPLY_BYTES = 3 * 1024 * 1024
    }
}
