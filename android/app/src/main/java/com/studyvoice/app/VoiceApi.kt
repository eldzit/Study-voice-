package com.studyvoice.app

import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSource
import org.json.JSONObject
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit

internal data class VoiceTurnResult(
    val transcript: String,
    val spokenText: String,
    val audioChunks: List<String>,
    val recordingId: String,
)

/** Client for the existing ELDZIT API. No provider or database secrets are stored in this app. */
internal object VoiceApi {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .callTimeout(210, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val wavType = "audio/wav".toMediaType()

    private fun baseUrl(raw: String): String {
        val value = raw.trim().trimEnd('/')
        val uri = URI(value)
        require(
            uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() &&
                uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null,
        ) { "Configure a valid HTTPS ELDZIT API URL before building." }
        return value
    }

    private fun authRequest(url: String, token: String): Request.Builder =
        Request.Builder().url(url).header("Authorization", "Bearer $token").header("Accept", "application/json")

    private fun parseJsonResponse(response: okhttp3.Response, fallback: String): JSONObject {
        val body = response.body?.string().orEmpty()
        val json = runCatching { JSONObject(body) }.getOrElse { JSONObject() }
        if (!response.isSuccessful) {
            throw IllegalStateException(json.optString("message").ifBlank {
                json.optString("error").ifBlank { fallback }
            })
        }
        return json
    }

    fun login(rawBaseUrl: String, email: String, password: String): String {
        require(email.isNotBlank() && password.isNotBlank()) { "Enter your ELDZIT email and password." }
        val payload = JSONObject().put("email", email.trim()).put("password", password)
        val request = Request.Builder()
            .url(baseUrl(rawBaseUrl) + "/v1/auth/continue")
            .post(payload.toString().toRequestBody(jsonType))
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val json = parseJsonResponse(response, "Could not continue. Check your email and password; new accounts need a password with at least 10 characters.")
            return json.optString("token").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("The ELDZIT API did not return an access token.")
        }
    }

    fun createConversation(rawBaseUrl: String, token: String, onCall: (Call?) -> Unit = {}): String {
        val request = authRequest(baseUrl(rawBaseUrl) + "/v1/conversations", token)
            .post("{}".toRequestBody(jsonType))
            .build()
        val call = client.newCall(request)
        onCall(call)
        try {
            call.execute().use { response ->
                val json = parseJsonResponse(response, "Could not start an ELDZIT conversation.")
                return json.optString("conversationId").takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("The ELDZIT API did not return a conversation ID.")
            }
        } finally {
            onCall(null)
        }
    }

    private fun announceRecording(rawBaseUrl: String, token: String): String {
        val payload = JSONObject()
            .put("clientRef", UUID.randomUUID().toString())
            .put("origin", "android")
        val request = authRequest(baseUrl(rawBaseUrl) + "/v1/recordings/announce", token)
            .post(payload.toString().toRequestBody(jsonType))
            .build()
        client.newCall(request).execute().use { response ->
            val json = parseJsonResponse(response, "Could not register this recording with ELDZIT.")
            return json.optString("recordingId").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("The ELDZIT API did not return a recording ID.")
        }
    }

    fun sendTurn(
        rawBaseUrl: String,
        token: String,
        conversationId: String,
        wav: ByteArray,
        onCall: (Call?) -> Unit = {},
    ): VoiceTurnResult {
        require(isUuid(conversationId)) { "Invalid conversation ID." }
        val root = baseUrl(rawBaseUrl).toHttpUrl()
        val recordingId = announceRecording(rawBaseUrl, token)
        val url = root.newBuilder()
            .addPathSegments("v1/voice/stream")
            .addQueryParameter("recordingId", recordingId)
            .addQueryParameter("conversationId", conversationId)
            .build()
        val request = authRequest(url.toString(), token)
            .header("Accept", "application/x-ndjson")
            .header("Content-Type", "audio/wav")
            .header("Cache-Control", "no-store")
            .post(wav.toRequestBody(wavType))
            .build()
        val call = client.newCall(request)
        onCall(call)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    val json = runCatching { JSONObject(body) }.getOrElse { JSONObject() }
                    throw IllegalStateException(json.optString("message").ifBlank {
                        json.optString("error").ifBlank { "The ELDZIT voice request failed (${response.code})." }
                    })
                }
                val source = response.body?.source()
                    ?: throw IllegalStateException("The ELDZIT voice service returned an empty response.")
                return readVoiceEvents(source, recordingId)
            }
        } finally {
            onCall(null)
        }
    }

    private fun readVoiceEvents(source: BufferedSource, recordingId: String): VoiceTurnResult {
        var receivedBytes = 0L
        var transcript = ""
        val spokenText = StringBuilder()
        val audioChunks = mutableListOf<String>()
        var done = false

        while (true) {
            val line = source.readUtf8Line() ?: break
            if (line.isBlank()) continue
            receivedBytes += line.length.toLong()
            if (receivedBytes > MAX_STREAM_BYTES) throw IllegalStateException("The voice response exceeded the allowed size.")
            val event = runCatching { JSONObject(line) }.getOrElse {
                throw IllegalStateException("The ELDZIT voice response was not valid event data.")
            }
            when (event.optString("type")) {
                "transcript" -> transcript = event.optString("text")
                "speech_text" -> {
                    val text = event.optString("text")
                    if (text.isNotBlank()) spokenText.append(text)
                }
                "audio" -> {
                    val chunk = event.optString("data")
                    if (chunk.isNotBlank()) {
                        audioChunks.add(chunk)
                        if (audioChunks.sumOf { it.length.toLong() } > MAX_AUDIO_BASE64_CHARS) {
                            throw IllegalStateException("The spoken response was too large to play safely.")
                        }
                    }
                }
                "error" -> throw IllegalStateException(
                    event.optString("message").ifBlank { "ELDZIT could not complete this voice turn." },
                )
                "done" -> done = true
            }
        }
        if (!done) throw IllegalStateException("The ELDZIT voice stream ended before the answer was complete.")
        if (audioChunks.isEmpty()) {
            throw IllegalStateException(spokenText.toString().ifBlank { "The voice service returned no spoken audio." })
        }
        return VoiceTurnResult(transcript, spokenText.toString(), audioChunks.toList(), recordingId)
    }

    fun acknowledgeDelivery(rawBaseUrl: String, token: String, recordingId: String) {
        require(isUuid(recordingId)) { "Invalid recording ID." }
        val request = authRequest(baseUrl(rawBaseUrl) + "/v1/recordings/$recordingId/delivered", token)
            .post("{}".toRequestBody(jsonType))
            .build()
        client.newCall(request).execute().use { response ->
            parseJsonResponse(response, "The answer played, but ELDZIT could not confirm delivery.")
        }
    }

    fun endConversation(rawBaseUrl: String, token: String, conversationId: String) {
        if (!isUuid(conversationId)) return
        val request = authRequest(baseUrl(rawBaseUrl) + "/v1/conversations/$conversationId/end", token)
            .post(JSONObject().put("deleteHistory", true).toString().toRequestBody(jsonType))
            .build()
        client.newCall(request).execute().use { response ->
            parseJsonResponse(response, "The ELDZIT conversation could not be closed cleanly.")
        }
    }

    private fun isUuid(value: String): Boolean =
        value.matches(Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"))

    private const val MAX_STREAM_BYTES = 12L * 1024 * 1024
    private const val MAX_AUDIO_BASE64_CHARS = 8 * 1024 * 1024
}
