package com.studyvoice.app

internal object VoiceContract {
    const val PREFS = "studyvoice_preferences"
    const val KEY_DOT_ENABLED = "floating_dot_enabled"

    const val ACTION_VOICE_STATE = "com.studyvoice.app.VOICE_STATE"
    const val EXTRA_VOICE_STATE = "voice_state"
    const val ACTION_CONVERSATION_STATE = "com.studyvoice.app.CONVERSATION_STATE"
    const val EXTRA_CONVERSATION_ACTIVE = "conversation_active"

    const val ACTION_START = "com.studyvoice.app.START_CONVERSATION"
    const val ACTION_STOP = "com.studyvoice.app.STOP_CONVERSATION"

    const val STATE_IDLE = "IDLE"
    const val STATE_LISTENING = "LISTENING"
    const val STATE_THINKING = "THINKING"
    const val STATE_SPEAKING = "SPEAKING"
    const val STATE_ERROR = "ERROR"
}
