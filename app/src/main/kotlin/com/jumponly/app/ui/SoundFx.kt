package com.jumponly.app.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.jumponly.core.SoundEvent
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.sin

/**
 * Tiny offline procedural chiptune sound generator.
 * All calls are guarded with runCatching so headless/Robolectric tests remain silent and safe.
 */
object SoundFx {
    private const val SAMPLE_RATE = 22050
    private val activeTracks = AtomicInteger(0)

    fun play(event: SoundEvent, enabled: Boolean) {
        if (!enabled) return
        if (activeTracks.incrementAndGet() > 3) {
            activeTracks.decrementAndGet()
            return
        }
        Thread {
            try {
                runCatching {
                    when (event) {
                        SoundEvent.JUMP -> playSweep(280.0, 560.0, 90, 0.20)
                        SoundEvent.SPRING -> playSweep(220.0, 880.0, 140, 0.24)
                        SoundEvent.COIN -> playTwoTone(988.0, 1319.0, 55, 95, 0.18)
                        SoundEvent.BUMP -> playSweep(190.0, 110.0, 60, 0.22)
                        SoundEvent.BREAK_BRICK -> playSweep(320.0, 95.0, 110, 0.25)
                        SoundEvent.POWER_UP -> playTwoTone(523.0, 784.0, 70, 130, 0.22)
                        SoundEvent.FIREBALL -> playSweep(620.0, 260.0, 70, 0.18)
                        SoundEvent.STOMP -> playSweep(300.0, 140.0, 80, 0.22)
                        SoundEvent.HURT -> playSweep(380.0, 120.0, 180, 0.25)
                        SoundEvent.ONE_UP -> playTwoTone(659.0, 1046.0, 75, 160, 0.22)
                        SoundEvent.RESCUE -> playTwoTone(440.0, 659.0, 60, 100, 0.20)
                        SoundEvent.BOSS_HIT -> playSweep(240.0, 90.0, 130, 0.26)
                        SoundEvent.AXE_DROP -> playSweep(520.0, 110.0, 240, 0.26)
                        SoundEvent.LEVEL_CLEAR -> playTwoTone(523.0, 1046.0, 100, 260, 0.24)
                        SoundEvent.GAME_OVER -> playTwoTone(330.0, 196.0, 140, 280, 0.24)
                    }
                }
            } finally {
                activeTracks.decrementAndGet()
            }
        }.start()
    }

    private fun playSweep(startHz: Double, endHz: Double, durationMs: Int, gain: Double) {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val pcm = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = startHz + (endHz - startHz) * t
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = (1.0 - t) * gain
            // Soft square-ish wave for classic retro tone
            val wave = if (sin(phase) >= 0.0) 0.7 else -0.7
            pcm[i] = (wave * env * Short.MAX_VALUE).toInt().toShort()
        }
        emitPcm(pcm)
    }

    private fun playTwoTone(hz1: Double, hz2: Double, ms1: Int, ms2: Int, gain: Double) {
        val c1 = (SAMPLE_RATE * ms1) / 1000
        val c2 = (SAMPLE_RATE * ms2) / 1000
        val pcm = ShortArray(c1 + c2)
        var phase = 0.0
        for (i in 0 until c1 + c2) {
            val freq = if (i < c1) hz1 else hz2
            val env = if (i < c1) gain else gain * (1.0 - (i - c1).toDouble() / c2.coerceAtLeast(1))
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val wave = if (sin(phase) >= 0.0) 0.7 else -0.7
            pcm[i] = (wave * env * Short.MAX_VALUE).toInt().toShort()
        }
        emitPcm(pcm)
    }

    private fun emitPcm(pcm: ShortArray) {
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = maxOf(minBuf.coerceAtLeast(0), pcm.size * 2)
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
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((pcm.size * 1000L / SAMPLE_RATE) + 40L)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }
}
