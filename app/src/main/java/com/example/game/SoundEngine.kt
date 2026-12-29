package com.example.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class SoundEngine(context: Context) {
    private val appContext = context.applicationContext
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val sampleRate = 22050
    @Volatile
    var enabled: Boolean = true

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    fun playShot(weaponId: Int) {
        if (!enabled) return
        val dur = when (weaponId) {
            4 -> 0.25f
            2 -> 0.18f
            else -> 0.10f
        }
        val cutoff = when (weaponId) {
            4 -> 1700f
            2 -> 850f
            else -> 1450f
        }
        executor.execute { playNoise(dur, cutoff, 0.22f, 0.26f) }
        haptic(if (weaponId == 4 || weaponId == 2) 22L else 10L, 120)
    }

    fun playTone(f1: Float, f2: Float, dur: Float, vol: Float = 0.12f) {
        if (!enabled) return
        executor.execute {
            val len = (sampleRate * dur).toInt().coerceAtLeast(64)
            val pcm = ShortArray(len)
            var phase = 0.0
            for (i in 0 until len) {
                val t = i.toFloat() / len
                val freq = f1 * (f2 / f1).toDouble().pow(t.toDouble())
                phase += 2.0 * PI * freq / sampleRate
                val env = (1f - t).coerceAtLeast(0f)
                pcm[i] = (sin(phase) * vol * env * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
            }
            writeTrack(pcm)
        }
    }

    fun playBoom() {
        if (!enabled) return
        executor.execute { playNoise(0.42f, 340f, 0.38f, 0.35f) }
        haptic(85L, 255)
    }

    fun playHit(kill: Boolean, headshot: Boolean) {
        if (kill) {
            playTone(1200f, 1700f, 0.14f, 0.14f)
            haptic(40L, 220)
        } else if (headshot) {
            playTone(1900f, 950f, 0.06f, 0.12f)
            haptic(18L, 180)
        } else {
            playTone(1500f, 900f, 0.05f, 0.10f)
        }
    }

    fun playHurt() {
        haptic(45L, 200)
    }

    fun playFootstep(pan: Float = 0f, volume: Float = 0.08f) {
        if (!enabled) return
        val clampedPan = pan.coerceIn(-1f, 1f)
        val vol = volume.coerceIn(0.01f, 0.25f)
        executor.execute { playNoise(0.055f, 380f, vol, 0.22f, clampedPan) }
    }

    fun playReloadDone() {
        if (!enabled) return
        executor.execute {
            val partA = synthTone(540f, 760f, 0.045f, 0.11f)
            val gap = ShortArray((sampleRate * 0.035f).toInt())
            val partB = synthTone(880f, 1240f, 0.06f, 0.13f)
            val combined = ShortArray(partA.size + gap.size + partB.size)
            System.arraycopy(partA, 0, combined, 0, partA.size)
            System.arraycopy(partB, 0, combined, partA.size + gap.size, partB.size)
            writeTrack(combined, 0f)
        }
        haptic(14L, 110)
    }

    fun playVehicleBump(intensity: Float) {
        if (!enabled) return
        val clamped = intensity.coerceIn(0.2f, 1f)
        executor.execute { playNoise(0.14f, 220f, 0.16f + 0.16f * clamped, 0.28f, 0f) }
        haptic((22L + (clamped * 32f).toLong()), (110 + (clamped * 120f).toInt()).coerceIn(1, 255))
    }

    private fun synthTone(f1: Float, f2: Float, dur: Float, vol: Float): ShortArray {
        val len = (sampleRate * dur).toInt().coerceAtLeast(64)
        val pcm = ShortArray(len)
        var phase = 0.0
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val freq = f1 * (f2 / f1).toDouble().pow(t.toDouble())
            phase += 2.0 * PI * freq / sampleRate
            val env = (1f - t).coerceAtLeast(0f)
            pcm[i] = (sin(phase) * vol * env * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
        }
        return pcm
    }

    private fun playNoise(dur: Float, cutoffHz: Float, volume: Float, decayFactor: Float, pan: Float = 0f) {
        val len = (sampleRate * dur).toInt().coerceAtLeast(64)
        val pcm = ShortArray(len)
        val rc = 1.0 / (2.0 * PI * cutoffHz)
        val dt = 1.0 / sampleRate
        val alpha = dt / (rc + dt)
        var filtered = 0.0
        for (i in 0 until len) {
            val env = exp(-i.toDouble() / (len * decayFactor))
            val white = (Random.nextFloat() * 2f - 1f).toDouble()
            filtered += alpha * (white - filtered)
            val s = (filtered * 2.4 * env * volume).coerceIn(-1.0, 1.0)
            pcm[i] = (s * 32767.0).toInt().toShort()
        }
        writeTrack(pcm, pan)
    }

    private fun writeTrack(pcm: ShortArray, pan: Float = 0f) {
        runCatching {
            val bytes = pcm.size * 2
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
                .setBufferSizeInBytes(bytes.coerceAtLeast(2048))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            if (pan != 0f) {
                val left = (1f - pan).coerceIn(0.15f, 1f)
                val right = (1f + pan).coerceIn(0.15f, 1f)
                @Suppress("DEPRECATION")
                track.setStereoVolume(left, right)
            }
            track.write(pcm, 0, pcm.size)
            track.play()
            val sleepMs = (pcm.size * 1000L / sampleRate) + 40L
            Thread.sleep(sleepMs)
            track.stop()
            track.release()
        }
    }

    private fun haptic(durationMs: Long, amplitude: Int) {
        runCatching {
            val v = vibrator ?: return
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        }
    }

    @Volatile
    private var engineActive: Boolean = false
    @Volatile
    private var engineSpeedRatio: Float = 0f
    @Volatile
    private var engineKind: Int = 0 // 0=Maruti, 1=Buggy, 2=XL100 moped
    @Volatile
    private var released: Boolean = false
    private var engineThread: Thread? = null

    fun updateEngineSound(active: Boolean, speedRatio: Float, kindIndex: Int) {
        engineActive = active && enabled && !released
        engineSpeedRatio = speedRatio.coerceIn(0f, 1.25f)
        engineKind = kindIndex
        if (engineActive && engineThread == null) {
            startEngineLoop()
        }
    }

    @Synchronized
    private fun startEngineLoop() {
        if (engineThread != null || released) return
        val thread = Thread({
            var track: AudioTrack? = null
            val bufSamples = 1024
            val pcm = ShortArray(bufSamples)
            var phase1 = 0.0
            var phase2 = 0.0
            var lpf = 0.0
            while (!released) {
                if (!engineActive || !enabled) {
                    if (track != null) {
                        runCatching {
                            track?.pause()
                            track?.flush()
                        }
                    }
                    try {
                        Thread.sleep(60L)
                    } catch (_: InterruptedException) {
                        break
                    }
                    continue
                }
                if (track == null) {
                    track = runCatching {
                        val minBuf = AudioTrack.getMinBufferSize(
                            sampleRate,
                            AudioFormat.CHANNEL_OUT_MONO,
                            AudioFormat.ENCODING_PCM_16BIT,
                        ).coerceAtLeast(bufSamples * 4)
                        AudioTrack.Builder()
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
                            .setBufferSizeInBytes(minBuf)
                            .setTransferMode(AudioTrack.MODE_STREAM)
                            .build()
                            .also { it.play() }
                    }.getOrNull()
                    if (track == null) {
                        try { Thread.sleep(150L) } catch (_: InterruptedException) { break }
                        continue
                    }
                } else if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    runCatching { track?.play() }
                }

                val sr = engineSpeedRatio
                val baseHz = when (engineKind) {
                    2 -> 56.0 + sr * 112.0  // lighter higher-pitched moped
                    1 -> 44.0 + sr * 98.0   // punchy buggy boxer rumble
                    else -> 40.0 + sr * 82.0 // hatchback 4-cylinder hum
                }
                val cutoff = when (engineKind) {
                    2 -> 420.0 + sr * 480.0
                    1 -> 340.0 + sr * 420.0
                    else -> 280.0 + sr * 340.0
                }
                val alpha = (1.0 / sampleRate) / ((1.0 / (2.0 * PI * cutoff)) + (1.0 / sampleRate))
                val vol = (0.045 + sr * 0.055).coerceAtMost(0.11)
                for (i in 0 until bufSamples) {
                    phase1 += (2.0 * PI * baseHz) / sampleRate
                    phase2 += (2.0 * PI * baseHz * 1.98) / sampleRate
                    if (phase1 > 2.0 * PI) phase1 -= 2.0 * PI
                    if (phase2 > 2.0 * PI) phase2 -= 2.0 * PI
                    val pulse = sin(phase1) * 0.65 + sin(phase2) * 0.35
                    val rasp = (Random.nextFloat() * 2f - 1f) * 0.22
                    val raw = pulse + rasp
                    lpf += alpha * (raw - lpf)
                    val s = (lpf * vol * 32767.0).toInt().coerceIn(-32767, 32767)
                    pcm[i] = s.toShort()
                }
                runCatching { track?.write(pcm, 0, bufSamples) }
            }
            runCatching {
                track?.stop()
                track?.release()
            }
        }, "BgEngineAudio").apply {
            isDaemon = true
            start()
        }
        engineThread = thread
    }

    fun release() {
        released = true
        engineActive = false
        engineThread?.interrupt()
        engineThread = null
        executor.shutdownNow()
    }
}
