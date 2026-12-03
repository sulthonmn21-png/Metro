package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class SoundFxPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile
    var enabled: Boolean = true

    fun playCoin() = playToneAsync(freqStart = 988f, freqEnd = 1480f, durationMs = 95, gain = 0.22f)

    fun playJump() = playToneAsync(freqStart = 280f, freqEnd = 660f, durationMs = 120, gain = 0.20f)

    fun playSlide() = playToneAsync(freqStart = 420f, freqEnd = 170f, durationMs = 110, gain = 0.18f)

    fun playSwipe() = playToneAsync(freqStart = 340f, freqEnd = 460f, durationMs = 55, gain = 0.12f)

    fun playHoverboard() = playToneAsync(freqStart = 320f, freqEnd = 960f, durationMs = 200, gain = 0.24f)

    fun playPowerUp() {
        if (!enabled) return
        scope.launch {
            playBuffer(synthesizeTone(523f, 659f, 90, 0.22f))
            playBuffer(synthesizeTone(659f, 1046f, 140, 0.24f))
        }
    }

    fun playCrash() {
        if (!enabled) return
        scope.launch {
            playBuffer(synthesizeNoiseBurst(220, 0.30f))
        }
    }

    private fun playToneAsync(freqStart: Float, freqEnd: Float, durationMs: Int, gain: Float) {
        if (!enabled) return
        scope.launch {
            playBuffer(synthesizeTone(freqStart, freqEnd, durationMs, gain))
        }
    }

    private fun synthesizeTone(
        freqStart: Float,
        freqEnd: Float,
        durationMs: Int,
        gain: Float
    ): ShortArray {
        val sampleRate = 22050
        val count = (sampleRate * durationMs) / 1000
        val samples = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toFloat() / count
            val freq = freqStart + (freqEnd - freqStart) * t
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-3.5f * t) * (1f - t * 0.2f)
            val sample = (sin(phase) * gain * env * Short.MAX_VALUE).toInt()
            samples[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return samples
    }

    private fun synthesizeNoiseBurst(durationMs: Int, gain: Float): ShortArray {
        val sampleRate = 22050
        val count = (sampleRate * durationMs) / 1000
        val samples = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / count
            val env = exp(-5.0f * t)
            val noise = Random.nextFloat() * 2f - 1f
            val bass = sin(2.0 * PI * 90.0 * i / sampleRate).toFloat()
            val sample = ((noise * 0.55f + bass * 0.45f) * gain * env * Short.MAX_VALUE).toInt()
            samples[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return samples
    }

    private fun playBuffer(pcm: ShortArray) {
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                22050,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferBytes = maxOf(minBuf, pcm.size * 2)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(22050)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((pcm.size * 1000L / 22050L) + 40L)
            track.release()
        } catch (_: Throwable) {
            // Safe no-op in headless/test environments without audio output
        }
    }
}
