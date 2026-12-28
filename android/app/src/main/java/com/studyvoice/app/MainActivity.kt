package com.studyvoice.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var signInPanel: LinearLayout
    private lateinit var emailInput: EditText
    private lateinit var passwordInput: EditText
    private lateinit var signInButton: Button
    private lateinit var enableButton: Button
    private lateinit var disableButton: Button
    private lateinit var signOutButton: Button
    private var waitingForOverlay = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 9, 12)
        window.navigationBarColor = Color.rgb(8, 9, 12)
        buildScreen()
        updateAuthUi()

        val wasEnabled = getSharedPreferences(VoiceContract.PREFS, MODE_PRIVATE)
            .getBoolean(VoiceContract.KEY_DOT_ENABLED, false)
        if (wasEnabled) {
            if (CredentialStore(this).getToken() != null &&
                Settings.canDrawOverlays(this) && hasPermission(Manifest.permission.RECORD_AUDIO)
            ) {
                runCatching { ContextCompat.startForegroundService(this, Intent(this, FloatingDotService::class.java)) }
                setStatus("Floating dot is enabled. Double-tap it to talk.")
            } else {
                getSharedPreferences(VoiceContract.PREFS, MODE_PRIVATE).edit()
                    .putBoolean(VoiceContract.KEY_DOT_ENABLED, false)
                    .apply()
                refreshButtons()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (waitingForOverlay) {
            waitingForOverlay = false
            if (Settings.canDrawOverlays(this)) {
                requestNotificationPermissionOrEnable()
            } else {
                setStatus("Floating window permission was not enabled. You can try again.")
            }
        }
        updateAuthUi()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(30), dp(28), dp(30))
            setBackgroundColor(Color.rgb(8, 9, 12))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
        val mark = TextView(this).apply {
            text = "S"
            textSize = 32f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(22, 26, 34))
                setStroke(dp(2), Color.rgb(176, 190, 210))
            }
        }
        root.addView(mark, LinearLayout.LayoutParams(dp(92), dp(92)))

        val title = TextView(this).apply {
            text = "StudyVoice"
            textSize = 29f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(22), 0, dp(5))
        }
        root.addView(title)
        val subtitle = TextView(this).apply {
            text = "A hands-free voice study companion"
            textSize = 14f
            setTextColor(Color.rgb(165, 173, 187))
            gravity = Gravity.CENTER
        }
        root.addView(subtitle)

        status = TextView(this).apply {
            text = "Enter your email and password. A new email creates an account; new passwords need at least 10 characters."
            textSize = 14f
            setTextColor(Color.rgb(208, 213, 222))
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(28), dp(12), dp(24))
        }
        root.addView(status)

        signInPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        emailInput = EditText(this).apply {
            hint = "ELDZIT email"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            isSingleLine = true
            textSize = 15f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(151, 161, 178))
            setPadding(dp(16), 0, dp(16), 0)
            background = inputBackground()
        }
        signInPanel.addView(emailInput, LinearLayout.LayoutParams(-1, dp(54)))
        passwordInput = EditText(this).apply {
            hint = "Password"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
            textSize = 15f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(151, 161, 178))
            setPadding(dp(16), 0, dp(16), 0)
            background = inputBackground()
        }
        val passwordParams = LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(10) }
        signInPanel.addView(passwordInput, passwordParams)
        signInButton = Button(this).apply {
            text = "Continue"
            setOnClickListener { signIn() }
        }
        val signInParams = LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(14) }
        signInPanel.addView(signInButton, signInParams)
        root.addView(signInPanel, LinearLayout.LayoutParams(-1, -2))

        enableButton = Button(this).apply {
            text = "Enable floating dot"
            setOnClickListener { enableDot() }
        }
        root.addView(enableButton, LinearLayout.LayoutParams(-1, dp(54)))

        disableButton = Button(this).apply {
            text = "Disable floating dot"
            setOnClickListener { disableDot() }
        }
        val disableParams = LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(10) }
        root.addView(disableButton, disableParams)

        signOutButton = Button(this).apply {
            text = "Sign out"
            setOnClickListener { signOut() }
        }
        val signOutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) }
        root.addView(signOutButton, signOutParams)

        val note = TextView(this).apply {
            text = "Double-tap the dot to start or end a conversation. A notification stays visible while the microphone is active. Use this during a stationary study session."
            textSize = 12f
            setTextColor(Color.rgb(125, 134, 149))
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(22), dp(10), 0)
        }
        root.addView(note)
        setContentView(scroll)
    }

    private fun signIn() {
        val email = emailInput.text?.toString()?.trim().orEmpty()
        val password = passwordInput.text?.toString().orEmpty()
        if (email.isBlank() || password.isBlank()) {
            setStatus("Enter your ELDZIT email and password.")
            return
        }
        signInButton.isEnabled = false
        setStatus("Connecting securely…")
        Thread {
            try {
                val token = VoiceApi.login(BuildConfig.API_BASE_URL, email, password)
                CredentialStore(this).saveToken(token)
                runOnUiThread {
                    passwordInput.text?.clear()
                    updateAuthUi()
                    setStatus("Account ready. Enable the floating dot to begin.")
                }
            } catch (error: Exception) {
                runOnUiThread {
                    setStatus(error.message ?: "Could not continue. Check your email and password, then try again.")
                    signInButton.isEnabled = true
                }
            }
        }.start()
    }

    private fun signOut() {
        disableDot()
        CredentialStore(this).clearToken()
        updateAuthUi()
        setStatus("You have been signed out.")
    }

    private fun updateAuthUi() {
        if (!::signInPanel.isInitialized) return
        val signedIn = CredentialStore(this).getToken() != null
        signInPanel.visibility = if (signedIn) View.GONE else View.VISIBLE
        enableButton.visibility = if (signedIn) View.VISIBLE else View.GONE
        disableButton.visibility = if (signedIn) View.VISIBLE else View.GONE
        signOutButton.visibility = if (signedIn) View.VISIBLE else View.GONE
        if (!signedIn) {
            setStatus("Enter your email and password. A new email creates an account; new passwords need at least 10 characters.")
            refreshButtons()
        } else {
            refreshButtons()
        }
    }

    private fun enableDot() {
        if (CredentialStore(this).getToken() == null) {
            updateAuthUi()
            return
        }
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            waitingForOverlay = true
            setStatus("Allow StudyVoice to display over other apps, then return here.")
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            startActivity(intent)
            return
        }
        requestNotificationPermissionOrEnable()
    }

    private fun requestNotificationPermissionOrEnable() {
        if (Build.VERSION.SDK_INT >= 33 && !hasPermission(Manifest.permission.POST_NOTIFICATIONS)) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
            return
        }
        startDotService()
    }

    private fun startDotService() {
        if (CredentialStore(this).getToken() == null) {
            updateAuthUi()
            return
        }
        try {
            ContextCompat.startForegroundService(this, Intent(this, FloatingDotService::class.java))
            getSharedPreferences(VoiceContract.PREFS, MODE_PRIVATE).edit()
                .putBoolean(VoiceContract.KEY_DOT_ENABLED, true)
                .apply()
            setStatus("Floating dot is enabled. Double-tap it to talk.")
            refreshButtons()
        } catch (error: Exception) {
            setStatus("Could not enable the floating dot: ${error.message ?: "check Android permissions"}")
        }
    }

    private fun disableDot() {
        try {
            startService(Intent(this, VoiceConversationService::class.java).setAction(VoiceContract.ACTION_STOP))
        } catch (_: Exception) { }
        stopService(Intent(this, FloatingDotService::class.java))
        getSharedPreferences(VoiceContract.PREFS, MODE_PRIVATE).edit()
            .putBoolean(VoiceContract.KEY_DOT_ENABLED, false)
            .apply()
        setStatus("Floating dot disabled.")
        refreshButtons()
    }

    private fun refreshButtons() {
        if (!::enableButton.isInitialized) return
        val enabled = getSharedPreferences(VoiceContract.PREFS, MODE_PRIVATE)
            .getBoolean(VoiceContract.KEY_DOT_ENABLED, false)
        val signedIn = CredentialStore(this).getToken() != null
        enableButton.isEnabled = signedIn && !enabled
        disableButton.isEnabled = signedIn && enabled
    }

    private fun setStatus(message: String) {
        if (::status.isInitialized) status.text = message
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQUEST_MIC -> {
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) enableDot()
                else setStatus("Microphone permission is required for voice conversations.")
            }
            REQUEST_NOTIFICATIONS -> startDotService()
        }
    }

    private fun inputBackground() = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(12).toFloat()
        setColor(Color.rgb(25, 29, 39))
        setStroke(dp(1), Color.rgb(65, 76, 96))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQUEST_MIC = 1001
        private const val REQUEST_NOTIFICATIONS = 1002
    }
}
