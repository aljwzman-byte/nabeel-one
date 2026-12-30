package com.inotify.island.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.inotify.island.data.PrefsManager
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Synthesizes clean, glassy iOS-inspired notification chimes on the fly using AudioTrack.
 * Zero bundled proprietary audio files are required.
 */
object SoundEngine {

    private const val SAMPLE_RATE = 44100
    private val executor = Executors.newSingleThreadExecutor()

    private data class Note(val freqHz: Double, val startSec: Double, val durationSec: Double, val amp: Double)

    fun playAlert(context: Context, preset: String, forcePlay: Boolean = false) {
        val prefs = PrefsManager.getInstance(context)
        if (prefs.vibrationEnabled || forcePlay) {
            if (prefs.vibrationEnabled) {
                triggerHaptic(context)
            }
        }

        if (preset == PrefsManager.SOUND_SILENT) return

        val audioManager = context.getSystemService(AudioManager::class.java)
        if (!forcePlay && audioManager != null && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            return
        }

        val notes = when (preset) {
            PrefsManager.SOUND_NOTE -> listOf(
                Note(987.77, 0.00, 0.42, 0.55),   // B5 soft crystal ping
                Note(1975.53, 0.00, 0.25, 0.14)   // harmonic shimmer
            )
            PrefsManager.SOUND_AURORA -> listOf(
                Note(523.25, 0.00, 0.55, 0.35),   // C5
                Note(659.25, 0.08, 0.55, 0.35),   // E5
                Note(783.99, 0.16, 0.65, 0.38),   // G5
                Note(1046.50, 0.24, 0.72, 0.30)   // C6
            )
            PrefsManager.SOUND_BOUNCE -> listOf(
                Note(740.00, 0.00, 0.18, 0.48),   // F#5
                Note(1108.73, 0.11, 0.34, 0.52)   // C#6
            )
            else -> listOf( // TRI_TONE inspired bright glassy arpeggio
                Note(1174.66, 0.00, 0.26, 0.40),  // D6
                Note(880.00, 0.11, 0.26, 0.38),   // A5
                Note(1318.51, 0.22, 0.52, 0.44),  // E6
                Note(2637.02, 0.22, 0.32, 0.10)   // airy upper overtone
            )
        }

        executor.execute {
            runCatching { playNotes(notes) }
        }
    }

    private fun playNotes(notes: List<Note>) {
        val totalSec = notes.maxOfOrNull { it.startSec + it.durationSec } ?: return
        val totalSamples = ((totalSec + 0.06) * SAMPLE_RATE).toInt()
        val pcm = ShortArray(totalSamples)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            var sample = 0.0
            for (note in notes) {
                val local = t - note.startSec
                if (local >= 0.0 && local < note.durationSec) {
                    val attack = (local / 0.008).coerceAtMost(1.0)
                    val decay = exp(-local * (5.2 / note.durationSec.coerceAtLeast(0.15)))
                    val env = attack * decay
                    val fundamental = sin(2.0 * PI * note.freqHz * local)
                    val overtone = 0.20 * sin(2.0 * PI * note.freqHz * 2.0 * local) * exp(-local * 9.0)
                    sample += (fundamental + overtone) * note.amp * env
                }
            }
            val clamped = sample.coerceIn(-0.95, 0.95)
            pcm[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
        }

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val minBuffer = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = maxOf(minBuffer, pcm.size * 2)

        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((totalSec * 1000).toLong() + 120L)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    @Suppress("DEPRECATION")
    fun triggerHaptic(context: Context) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                context.getSystemService(Vibrator::class.java)
            } ?: return

            if (!vibrator.hasVibrator()) return

            // Crisp iOS-style double subtle tap
            val timings = longArrayOf(0, 18, 45, 22)
            val amplitudes = intArrayOf(0, 120, 0, 180)
            if (vibrator.hasAmplitudeControl()) {
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
            }
        }
    }
}
