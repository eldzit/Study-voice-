package com.studyvoice.app

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Energy-based end-of-speech detector for mono 16-bit little-endian PCM. */
internal class VoiceActivityDetector(
    private val sampleRate: Int = 16_000,
    private val noSpeechTimeoutMs: Long = 20_000L,
    private val endSilenceMs: Long = 1_150L,
    private val minSpeechMs: Long = 250L,
) {
    enum class Event { NONE, SPEECH_STARTED, SPEECH_ENDED, NO_SPEECH }

    private var elapsedMs = 0.0
    private var floorSum = 0.0
    private var floorFrames = 0
    private var voicedMs = 0.0
    private var silenceMs = 0.0
    private var started = false

    private fun rms(buffer: ByteArray, length: Int): Double {
        val samples = length / 2
        if (samples <= 0) return 0.0
        var sum = 0.0
        for (i in 0 until samples) {
            val sample = ((buffer[i * 2 + 1].toInt() shl 8) or (buffer[i * 2].toInt() and 0xff)).toShort().toInt()
            sum += sample.toDouble() * sample
        }
        return sqrt(sum / samples)
    }

    fun feed(buffer: ByteArray, length: Int): Event {
        val samples = length / 2
        if (samples <= 0) return Event.NONE
        val frameMs = samples * 1000.0 / sampleRate
        val level = rms(buffer, length)
        elapsedMs += frameMs

        if (!started && elapsedMs <= CALIBRATION_MS) {
            floorSum += min(level, FLOOR_CAP)
            floorFrames += 1
            return Event.NONE
        }
        val floor = if (floorFrames > 0) floorSum / floorFrames else DEFAULT_FLOOR
        val voiced = level > max(floor * 3.0, MIN_THRESHOLD)

        if (!started) {
            voicedMs = if (voiced) voicedMs + frameMs else max(0.0, voicedMs - frameMs)
            if (voicedMs >= minSpeechMs) {
                started = true
                silenceMs = 0.0
                return Event.SPEECH_STARTED
            }
            return if (elapsedMs >= noSpeechTimeoutMs) Event.NO_SPEECH else Event.NONE
        }
        silenceMs = if (voiced) 0.0 else silenceMs + frameMs
        return if (silenceMs >= endSilenceMs) Event.SPEECH_ENDED else Event.NONE
    }

    private companion object {
        const val CALIBRATION_MS = 400.0
        const val FLOOR_CAP = 500.0
        const val DEFAULT_FLOOR = 150.0
        const val MIN_THRESHOLD = 450.0
    }
}
