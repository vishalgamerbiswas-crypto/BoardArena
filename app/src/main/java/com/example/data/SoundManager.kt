package com.example.data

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

/**
 * Lightweight zero-asset procedural sound effect synthesizer using AudioTrack.
 * Works 100% offline with instant response for dice rolls, moves, captures,
 * ladders, snakes, home entries, and win fanfares.
 */
class SoundManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile var enabled: Boolean = true

    fun playDiceRoll() {
        if (!enabled) return
        scope.launch {
            playChirpSequence(
                listOf(
                    ToneNote(220.0, 35, 0.25),
                    ToneNote(310.0, 30, 0.28),
                    ToneNote(260.0, 35, 0.24),
                    ToneNote(380.0, 40, 0.30),
                    ToneNote(440.0, 55, 0.32)
                )
            )
        }
    }

    fun playMove() {
        if (!enabled) return
        scope.launch {
            playChirpSequence(listOf(ToneNote(520.0, 55, 0.28)))
        }
    }

    fun playCapture() {
        if (!enabled) return
        scope.launch {
            playChirpSequence(
                listOf(
                    ToneNote(240.0, 80, 0.45),
                    ToneNote(170.0, 120, 0.38),
                    ToneNote(620.0, 90, 0.32)
                )
            )
        }
    }

    fun playLadder() {
        if (!enabled) return
        scope.launch {
            playChirpSequence(
                listOf(
                    ToneNote(392.0, 65, 0.30),
                    ToneNote(494.0, 65, 0.32),
                    ToneNote(587.0, 65, 0.34),
                    ToneNote(784.0, 110, 0.38)
                )
            )
        }
    }

    fun playSnake() {
        if (!enabled) return
        scope.launch {
            playChirpSequence(
                listOf(
                    ToneNote(520.0, 70, 0.34),
                    ToneNote(420.0, 75, 0.32),
                    ToneNote(320.0, 85, 0.30),
                    ToneNote(210.0, 130, 0.28)
                )
            )
        }
    }

    fun playHome() {
        if (!enabled) return
        scope.launch {
            playChirpSequence(
                listOf(
                    ToneNote(523.25, 70, 0.32),
                    ToneNote(659.25, 70, 0.34),
                    ToneNote(783.99, 130, 0.38)
                )
            )
        }
    }

    fun playWin() {
        if (!enabled) return
        scope.launch {
            playChirpSequence(
                listOf(
                    ToneNote(523.25, 95, 0.38),
                    ToneNote(659.25, 95, 0.38),
                    ToneNote(783.99, 95, 0.40),
                    ToneNote(1046.50, 260, 0.44)
                )
            )
        }
    }

    fun playClick() {
        if (!enabled) return
        scope.launch {
            playChirpSequence(listOf(ToneNote(720.0, 24, 0.16)))
        }
    }

    private data class ToneNote(val freqHz: Double, val durationMs: Int, val volume: Double)

    private fun playChirpSequence(notes: List<ToneNote>) {
        val sampleRate = 22050
        val totalSamples = notes.sumOf { (sampleRate * it.durationMs) / 1000 }
        if (totalSamples <= 0) return

        val pcm = ShortArray(totalSamples)
        var offset = 0
        for (note in notes) {
            val count = (sampleRate * note.durationMs) / 1000
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val env = (if (i < 60) i / 60.0 else 1.0) * exp(-4.5 * i / count.coerceAtLeast(1))
                val sample = sin(2.0 * PI * note.freqHz * t) * env * note.volume
                pcm[offset + i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            offset += count
        }

        runCatching {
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
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((totalSamples * 1000L / sampleRate) + 40L)
            track.stop()
            track.release()
        }
    }
}
