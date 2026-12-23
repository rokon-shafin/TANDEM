package com.tandem.mobile.notifications

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Alarm-like tones synthesized on-device: no audio assets, nothing copyrighted. */
enum class AlarmTone { BEEP_TRIPLE, RISING_SIREN, BELL_TOLL, DIGITAL_PULSE }

/** One seamless looping pattern cycle, mono 16-bit PCM. Pure Kotlin, unit-testable. */
internal fun renderAlarmPattern(tone: AlarmTone, sampleRate: Int = 44_100): ShortArray {
    val seconds = when (tone) {
        AlarmTone.BEEP_TRIPLE -> 1.5
        AlarmTone.RISING_SIREN -> 1.2
        AlarmTone.BELL_TOLL -> 1.6
        AlarmTone.DIGITAL_PULSE -> 1.2
    }
    val frames = (sampleRate * seconds).toInt()
    val out = ShortArray(frames)
    var phase = 0.0
    for (i in 0 until frames) {
        val t = i.toDouble() / sampleRate
        val sample = when (tone) {
            AlarmTone.BEEP_TRIPLE -> {
                val cycle = t % 0.5
                if (cycle < 0.18) {
                    val env = envelope(cycle, 0.18)
                    env * (sin(2 * PI * 880 * t) + 0.3 * sin(2 * PI * 2640 * t)) / 1.3
                } else 0.0
            }
            AlarmTone.RISING_SIREN -> {
                val frac = t / seconds
                val freq = if (frac < 0.5) 660 + 1320 * frac else 1980 - 1320 * frac
                phase += 2 * PI * freq / sampleRate
                envelope(t, seconds) * sin(phase)
            }
            AlarmTone.BELL_TOLL -> {
                val strike = t % 0.8
                val decay = exp(-4.5 * strike)
                decay * (sin(2 * PI * 1568 * strike) +
                    0.5 * sin(2 * PI * 1568 * 2.76 * strike) +
                    0.25 * sin(2 * PI * 1568 * 5.4 * strike)) / 1.75
            }
            AlarmTone.DIGITAL_PULSE -> {
                val on = (t < 0.12) || (t in 0.24..0.36) || (t in 0.48..0.84)
                if (on) 0.9 * sin(2 * PI * 1046 * t) else 0.0
            }
        }
        out[i] = (sample.coerceIn(-1.0, 1.0) * 0.8 * Short.MAX_VALUE).toInt().toShort()
    }
    return out
}

private fun envelope(t: Double, length: Double): Double {
    val attack = (t / 0.005).coerceIn(0.0, 1.0)
    val release = ((length - t) / 0.01).coerceIn(0.0, 1.0)
    return minOf(attack, release)
}

/** Looping synth player used by the alarm service and by sound previews. */
internal class SynthAlarmPlayer(tone: AlarmTone, usage: Int) {
    private val track: AudioTrack
    init {
        val pcm = renderAlarmPattern(tone)
        track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(44_100)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(pcm, 0, pcm.size)
        track.setLoopPoints(0, pcm.size, -1)
    }
    fun start() = track.play()
    fun stop() { runCatching { track.pause(); track.flush(); track.release() } }
}

/** Short (3s) preview when a sound chip is tapped, audible even on silent. */
object AlarmSoundPreview {
    private var synth: SynthAlarmPlayer? = null
    private var media: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val stopRunnable = Runnable { stop() }

    fun play(context: Context, choice: NotificationSoundChoice) {
        stop()
        if (choice == NotificationSoundChoice.SILENT) return
        runCatching {
            val tone = choice.synth
            if (tone != null) {
                synth = SynthAlarmPlayer(tone, AudioAttributes.USAGE_MEDIA).also { it.start() }
            } else if (choice.rawId != null) {
                media = MediaPlayer.create(
                    context, choice.rawId,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(), 0
                )?.apply { isLooping = true; start() }
            }
            handler.postDelayed(stopRunnable, 3_000L)
        }.onFailure { stop() }
    }

    fun stop() {
        handler.removeCallbacks(stopRunnable)
        synth?.stop(); synth = null
        media?.runCatching { stop(); release() }; media = null
    }
}
