package com.studyvoice.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class FloatingDotService : Service() {
    private lateinit var windowManager: WindowManager
    private var dot: TextView? = null
    private var conversationActive = false
    private var currentState = VoiceContract.STATE_IDLE

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                VoiceContract.ACTION_CONVERSATION_STATE -> {
                    conversationActive = intent.getBooleanExtra(VoiceContract.EXTRA_CONVERSATION_ACTIVE, false)
                    updateDot()
                }
                VoiceContract.ACTION_VOICE_STATE -> {
                    currentState = intent.getStringExtra(VoiceContract.EXTRA_VOICE_STATE) ?: VoiceContract.STATE_IDLE
                    updateDot()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startOwnForeground()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val filter = IntentFilter().apply {
            addAction(VoiceContract.ACTION_CONVERSATION_STATE)
            addAction(VoiceContract.ACTION_VOICE_STATE)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(stateReceiver, filter)
        }
        addDot()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (dot == null) addDot()
        return START_STICKY
    }

    private fun startOwnForeground() {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("StudyVoice is ready")
            .setContentText("Double-tap the floating dot to talk")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun addDot() {
        if (dot != null || !android.provider.Settings.canDrawOverlays(this)) return
        val view = TextView(this).apply {
            text = "S"
            textSize = 19f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            elevation = dp(8).toFloat()
            contentDescription = "StudyVoice floating dot. Double-tap to start or end a conversation."
            background = circle(Color.rgb(169, 184, 207))
        }
        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(event: MotionEvent): Boolean = true
            override fun onDoubleTap(event: MotionEvent): Boolean {
                toggleConversation()
                return true
            }
        })
        view.setOnTouchListener { _, event -> detector.onTouchEvent(event); true }

        val params = WindowManager.LayoutParams(
            dp(54), dp(54),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = dp(14)
            y = 0
        }
        try {
            windowManager.addView(view, params)
            dot = view
            updateDot()
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun toggleConversation() {
        try {
            val action = if (conversationActive) VoiceContract.ACTION_STOP else VoiceContract.ACTION_START
            val intent = Intent(this, VoiceConversationService::class.java).setAction(action)
            if (conversationActive) startService(intent) else ContextCompat.startForegroundService(this, intent)
        } catch (_: Exception) {
            currentState = VoiceContract.STATE_ERROR
            updateDot()
        }
    }

    private fun updateDot() {
        val stroke = when (currentState) {
            VoiceContract.STATE_LISTENING -> Color.rgb(238, 117, 117)
            VoiceContract.STATE_THINKING -> Color.rgb(233, 190, 112)
            VoiceContract.STATE_SPEAKING -> Color.rgb(135, 194, 255)
            VoiceContract.STATE_ERROR -> Color.rgb(255, 150, 90)
            else -> if (conversationActive) Color.rgb(116, 201, 157) else Color.rgb(169, 184, 207)
        }
        dot?.background = circle(stroke)
        dot?.contentDescription = when {
            conversationActive && currentState == VoiceContract.STATE_LISTENING -> "StudyVoice is listening. Double-tap to end."
            conversationActive && currentState == VoiceContract.STATE_THINKING -> "StudyVoice is thinking. Double-tap to end."
            conversationActive && currentState == VoiceContract.STATE_SPEAKING -> "StudyVoice is speaking. Double-tap to end."
            else -> "StudyVoice floating dot. Double-tap to start a conversation."
        }
    }

    private fun circle(stroke: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(Color.rgb(14, 17, 23))
        setStroke(dp(2), stroke)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "StudyVoice floating dot", NotificationManager.IMPORTANCE_LOW))
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(stateReceiver) }
        dot?.let { runCatching { windowManager.removeView(it) } }
        dot = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val CHANNEL_ID = "studyvoice_dot"
        private const val NOTIFICATION_ID = 5101
    }
}
