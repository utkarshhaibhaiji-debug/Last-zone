package com.example.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.locks.LockSupport
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

data class SpatialAudio(val gain: Float, val pan: Float)

class SoundEngine(context: Context) {
    private val appContext = context.applicationContext
    private val sampleRate = 22050

    private class VoiceSlot {
        var active: Boolean = false
        var pcm: ShortArray? = null
        var framePos: Int = 0
        var leftGain: Float = 0f
        var rightGain: Float = 0f
        var priority: Int = PRIORITY_LOW
        var seq: Long = 0L
    }

    // Fixed reusable audio source pool (no per-shot AudioTrack or slot allocations)
    private val voiceLock = Any()
    private val voicePool = Array(MAX_CONCURRENT_SFX) { VoiceSlot() }
    private var voiceSeq: Long = 0L

    @Volatile var enabled: Boolean = true
    @Volatile var masterVolume: Float = 1.0f
    @Volatile var sfxVolume: Float = 1.0f
    @Volatile var ambientVolume: Float = 0.75f
    @Volatile var unlocked: Boolean = false
        private set
    @Volatile private var released: Boolean = false

    // Persistent interactive low-latency audio context (created once, resumed on first tap)
    @Volatile private var sfxTrack: AudioTrack? = null
    @Volatile private var audioContextCreated: Boolean = false
    @Volatile private var sfxMixerThread: Thread? = null

    // Continuous ambience mixer state (read by single stereo AudioTrack loop)
    @Volatile private var engineActive: Boolean = false
    @Volatile private var engineSpeedRatio: Float = 0f
    @Volatile private var engineKind: Int = 0
    @Volatile private var planeGain: Float = 0f
    @Volatile private var planePan: Float = 0f
    @Volatile private var fallWindGain: Float = 0f
    @Volatile private var fallWindBright: Float = 0.5f
    @Volatile private var stormWindGain: Float = 0f

    private var ambienceThread: Thread? = null
    @Volatile private var bankReady: Boolean = false

    // Preloaded & decoded offline procedural sound bank (retained in memory before match starts)
    private lateinit var shotBank: Array<ShortArray>
    private lateinit var stepGrassBank: Array<ShortArray>
    private lateinit var stepRoadBank: Array<ShortArray>
    private lateinit var stepIndoorBank: Array<ShortArray>
    private lateinit var reloadStartPcm: ShortArray
    private lateinit var reloadDonePcm: ShortArray
    private lateinit var emptyMagPcm: ShortArray
    private lateinit var hitBodyPcm: ShortArray
    private lateinit var hitHeadPcm: ShortArray
    private lateinit var hitKillPcm: ShortArray
    private lateinit var impactPcm: ShortArray
    private lateinit var boomPcm: ShortArray
    private lateinit var crashPcm: ShortArray
    private lateinit var brakePcm: ShortArray
    private lateinit var chuteOpenPcm: ShortArray
    private lateinit var stormSirenPcm: ShortArray

    private var stepToggle = 0
    private var lastEmptyClickMs = 0L
    private var lastBrakeMs = 0L
    private var lastImpactMs = 0L

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    val isPreloaded: Boolean
        get() = bankReady

    val latencyHint: String
        get() = LATENCY_HINT

    val audioContextReady: Boolean
        get() = audioContextCreated

    init {
        // Preload and decode all sound waveforms into memory before any match begins
        ensurePreloaded()
        // Create persistent low-latency audio context once; stays paused until first user tap
        initAudioContextOnce()
    }

    @Synchronized
    fun ensurePreloaded() {
        if (bankReady || released) return
        buildSoundBank()
        bankReady = true
    }

    @Synchronized
    private fun initAudioContextOnce() {
        if (audioContextCreated || released) return
        audioContextCreated = true
        sfxTrack = createInteractiveStreamTrack(SFX_MIX_FRAMES * 4)
    }

    private fun createInteractiveStreamTrack(minTargetBytes: Int): AudioTrack? = runCatching {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) return@runCatching null
        val bufBytes = max(minBuf, minTargetBytes)
        val builder = AudioTrack.Builder()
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
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(bufBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        builder.build()
    }.getOrNull()

    fun applyVolumes(sndEnabled: Boolean, master: Float, sfx: Float, ambient: Float) {
        enabled = sndEnabled
        masterVolume = master.coerceIn(0f, 1f)
        sfxVolume = sfx.coerceIn(0f, 1f)
        ambientVolume = ambient.coerceIn(0f, 1f)
    }

    /** Called on the user's first screen tap to resume the persistent interactive audio context. */
    fun unlock() {
        if (released) return
        ensurePreloaded()
        initAudioContextOnce()
        if (!unlocked) {
            unlocked = true
        }
        val tr = sfxTrack
        if (tr != null && tr.playState != AudioTrack.PLAYSTATE_PLAYING && enabled) {
            runCatching { tr.play() }
        }
        ensureSfxMixerLoop()
        ensureAmbienceLoop()
    }

    private fun sfxGain(scale: Float): Float {
        if (!enabled || !unlocked || released) return 0f
        return (scale * masterVolume * sfxVolume).coerceIn(0f, 1.35f)
    }

    private fun buildSoundBank() {
        val rng = Random(4207)
        shotBank = arrayOf(
            synthPistolShot(rng),
            synthSmgShot(rng),
            synthShotgunShot(rng),
            synthRifleShot(rng),
            synthSniperShot(rng),
        )
        stepGrassBank = arrayOf(synthStepGrass(rng, 1.0f), synthStepGrass(rng, 1.14f))
        stepRoadBank = arrayOf(synthStepRoad(rng, 1.0f), synthStepRoad(rng, 1.11f))
        stepIndoorBank = arrayOf(synthStepIndoor(rng, 1.0f), synthStepIndoor(rng, 0.92f))
        reloadStartPcm = synthReloadStart(rng)
        reloadDonePcm = synthReloadDone(rng)
        emptyMagPcm = synthEmptyMag(rng)
        hitBodyPcm = synthHitBody(rng)
        hitHeadPcm = synthHitHead()
        hitKillPcm = synthHitKill()
        impactPcm = synthBulletImpact(rng)
        boomPcm = synthExplosion(rng)
        crashPcm = synthVehicleCrash(rng)
        brakePcm = synthTireBrake(rng)
        chuteOpenPcm = synthParachuteOpen(rng)
        stormSirenPcm = synthStormSiren()
    }

    fun playShot(weaponId: Int, pan: Float = 0f, gain: Float = 1f) {
        val g = sfxGain(gain)
        if (g <= 0.01f) return
        ensurePreloaded()
        val id = weaponId.coerceIn(0, 4)
        val isPlayerShot = gain >= 0.85f && pan == 0f
        if (isPlayerShot) {
            val (ms, amp) = when (id) {
                0 -> 7L to 65
                1 -> 6L to 75
                2 -> 18L to 150
                3 -> 10L to 105
                else -> 22L to 180
            }
            haptic(ms, amp)
        }
        dispatchPcm(
            pcm = shotBank[id],
            gain = g,
            pan = pan,
            priority = if (isPlayerShot) PRIORITY_CRITICAL else PRIORITY_HIGH,
        )
    }

    fun playFootstep(pan: Float = 0f, volume: Float = 0.08f, surface: SurfaceType = SurfaceType.GRASS) {
        val g = sfxGain(volume * 5.2f)
        if (g <= 0.01f || !bankReady) return
        val idx = (stepToggle++ and 1)
        val pcm = when (surface) {
            SurfaceType.GRASS -> stepGrassBank[idx]
            SurfaceType.ROAD -> stepRoadBank[idx]
            SurfaceType.INDOORS -> stepIndoorBank[idx]
        }
        dispatchPcm(pcm, g.coerceAtMost(0.95f), pan, priority = PRIORITY_LOW)
    }

    fun playReloadStart() {
        val g = sfxGain(0.8f)
        if (g <= 0.01f || !bankReady) return
        dispatchPcm(reloadStartPcm, g, 0f, priority = PRIORITY_HIGH)
    }

    fun playReloadDone() {
        val g = sfxGain(0.95f)
        if (g <= 0.01f || !bankReady) return
        dispatchPcm(reloadDonePcm, g, 0f, priority = PRIORITY_HIGH)
        haptic(14L, 110)
    }

    fun playEmptyMag() {
        val now = System.currentTimeMillis()
        if (now - lastEmptyClickMs < 240L) return
        lastEmptyClickMs = now
        val g = sfxGain(0.85f)
        if (g <= 0.01f || !bankReady) return
        dispatchPcm(emptyMagPcm, g, 0f, priority = PRIORITY_HIGH)
    }

    fun playBulletImpact(pan: Float = 0f, gain: Float = 0.5f) {
        val now = System.currentTimeMillis()
        if (now - lastImpactMs < 75L) return
        lastImpactMs = now
        val g = sfxGain(gain)
        if (g <= 0.01f || !bankReady) return
        dispatchPcm(impactPcm, g, pan, priority = PRIORITY_LOW)
    }

    fun playHit(kill: Boolean, headshot: Boolean) {
        val g = sfxGain(1.0f)
        if (kill) {
            if (g > 0.01f && bankReady) dispatchPcm(hitKillPcm, g, 0f, priority = PRIORITY_CRITICAL)
            haptic(36L, 210)
        } else if (headshot) {
            if (g > 0.01f && bankReady) dispatchPcm(hitHeadPcm, g, 0f, priority = PRIORITY_HIGH)
            haptic(22L, 165)
        } else {
            if (g > 0.01f && bankReady) dispatchPcm(hitBodyPcm, g * 0.9f, 0f, priority = PRIORITY_HIGH)
            haptic(10L, 75)
        }
    }

    fun playHurt() {
        haptic(45L, 200)
    }

    fun playBoom(pan: Float = 0f, gain: Float = 1f) {
        val g = sfxGain(gain)
        if (g <= 0.01f || !bankReady) return
        dispatchPcm(boomPcm, g, pan, priority = PRIORITY_CRITICAL)
        if (gain > 0.4f) haptic(85L, 255)
    }

    fun playVehicleBump(intensity: Float, pan: Float = 0f, gain: Float = 1f) {
        val clamped = intensity.coerceIn(0.2f, 1f)
        val g = sfxGain((0.55f + 0.45f * clamped) * gain)
        if (g <= 0.01f || !bankReady) return
        dispatchPcm(crashPcm, g, pan, priority = PRIORITY_HIGH)
        if (gain > 0.5f) {
            haptic((22L + (clamped * 32f).toLong()), (110 + (clamped * 120f).toInt()).coerceIn(1, 255))
        }
    }

    fun playVehicleBrake(intensity: Float) {
        val now = System.currentTimeMillis()
        if (now - lastBrakeMs < 460L) return
        lastBrakeMs = now
        val g = sfxGain(intensity.coerceIn(0.25f, 1f) * 0.72f)
        if (g <= 0.01f || !bankReady) return
        dispatchPcm(brakePcm, g, 0f, priority = PRIORITY_LOW)
    }

    fun playParachuteOpen() {
        val g = sfxGain(1.0f)
        if (g <= 0.01f || !bankReady) return
        dispatchPcm(chuteOpenPcm, g, 0f, priority = PRIORITY_HIGH)
        haptic(26L, 140)
    }

    fun playStormSiren() {
        val g = sfxGain(0.85f)
        if (g <= 0.01f || !bankReady) return
        dispatchPcm(stormSirenPcm, g, 0f, priority = PRIORITY_HIGH)
    }

    fun playTone(f1: Float, f2: Float, dur: Float, vol: Float = 0.12f) {
        val g = sfxGain(1.0f)
        if (g <= 0.01f) return
        if (!canAcceptLowPriority()) return
        val effectiveVol = (vol * g).coerceIn(0.01f, 0.9f)
        val pcm = synthTone(f1, f2, dur, effectiveVol)
        dispatchPcm(pcm, 1f, 0f, priority = PRIORITY_LOW)
    }

    fun updateEngineSound(active: Boolean, speedRatio: Float, kindIndex: Int) {
        engineActive = active && !released
        engineSpeedRatio = speedRatio.coerceIn(0f, 1.25f)
        engineKind = kindIndex
        if (unlocked && engineActive) ensureAmbienceLoop()
    }

    fun updateAmbience(
        planeAudibleGain: Float,
        planeStereoPan: Float,
        freeFallWindGain: Float,
        freeFallWindBrightness: Float,
        stormGain: Float,
    ) {
        planeGain = planeAudibleGain.coerceIn(0f, 1f)
        planePan = planeStereoPan.coerceIn(-1f, 1f)
        fallWindGain = freeFallWindGain.coerceIn(0f, 1f)
        fallWindBright = freeFallWindBrightness.coerceIn(0.1f, 1f)
        stormWindGain = stormGain.coerceIn(0f, 1f)
        if (unlocked && (planeGain > 0.01f || fallWindGain > 0.01f || stormWindGain > 0.01f)) {
            ensureAmbienceLoop()
        }
    }

    private fun canAcceptLowPriority(): Boolean = synchronized(voiceLock) {
        var total = 0
        var low = 0
        for (slot in voicePool) {
            if (slot.active) {
                total++
                if (slot.priority == PRIORITY_LOW) low++
            }
        }
        low < MAX_LOW_PRIORITY_VOICES && total < MAX_CONCURRENT_SFX - 1
    }

    fun activeVoiceCount(): Int = synchronized(voiceLock) {
        var count = 0
        for (slot in voicePool) if (slot.active) count++
        count
    }

    fun activeLowPriorityCount(): Int = synchronized(voiceLock) {
        var count = 0
        for (slot in voicePool) if (slot.active && slot.priority == PRIORITY_LOW) count++
        count
    }

    fun hasActiveCriticalVoice(): Boolean = synchronized(voiceLock) {
        voicePool.any { it.active && it.priority >= PRIORITY_CRITICAL }
    }

    private fun dispatchPcm(pcm: ShortArray, gain: Float, pan: Float, priority: Int) {
        if (released || pcm.isEmpty()) return
        val clampedPan = pan.coerceIn(-1f, 1f)
        val angle = (clampedPan + 1f) * (PI.toFloat() * 0.25f)
        val lGain = (cos(angle) * gain).coerceIn(0f, 1.35f)
        val rGain = (sin(angle) * gain).coerceIn(0f, 1.35f)

        var assigned = false
        synchronized(voiceLock) {
            var activeTotal = 0
            var activeLow = 0
            var freeSlot: VoiceSlot? = null
            for (slot in voicePool) {
                if (slot.active) {
                    activeTotal++
                    if (slot.priority == PRIORITY_LOW) activeLow++
                } else if (freeSlot == null) {
                    freeSlot = slot
                }
            }
            // Low-priority footsteps/grass/impacts never crowd or block gunshots
            if (priority == PRIORITY_LOW &&
                (activeLow >= MAX_LOW_PRIORITY_VOICES || activeTotal >= MAX_CONCURRENT_SFX - 1)
            ) {
                return
            }

            val chosen: VoiceSlot? = freeSlot ?: if (priority >= PRIORITY_HIGH) {
                var victim: VoiceSlot? = null
                for (slot in voicePool) {
                    if (!slot.active) continue
                    val eligible = (slot.priority < priority) || (priority >= PRIORITY_CRITICAL)
                    if (!eligible) continue
                    if (victim == null ||
                        slot.priority < victim.priority ||
                        (slot.priority == victim.priority && slot.seq < victim.seq)
                    ) {
                        victim = slot
                    }
                }
                victim
            } else {
                null
            }

            if (chosen != null) {
                chosen.pcm = pcm
                chosen.framePos = 0
                chosen.leftGain = lGain
                chosen.rightGain = rGain
                chosen.priority = priority
                chosen.seq = ++voiceSeq
                chosen.active = true
                assigned = true
            }
        }
        if (assigned) {
            ensureSfxMixerLoop()
            sfxMixerThread?.let { LockSupport.unpark(it) }
        }
    }

    @Synchronized
    private fun ensureSfxMixerLoop() {
        val tr = sfxTrack ?: return
        if (sfxMixerThread != null || released) return
        val thread = Thread({
            val frames = SFX_MIX_FRAMES
            val mixL = FloatArray(frames)
            val mixR = FloatArray(frames)
            val outPcm = ShortArray(frames * 2)
            val slotPcm = arrayOfNulls<ShortArray>(MAX_CONCURRENT_SFX)
            val slotStart = IntArray(MAX_CONCURRENT_SFX)
            val slotCount = IntArray(MAX_CONCURRENT_SFX)
            val slotL = FloatArray(MAX_CONCURRENT_SFX)
            val slotR = FloatArray(MAX_CONCURRENT_SFX)
            var idleBlocks = 0

            while (!released) {
                if (!unlocked || !enabled) {
                    if (tr.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        runCatching { tr.pause(); tr.flush() }
                    }
                    LockSupport.parkNanos(25_000_000L)
                    continue
                }

                var activeCount = 0
                synchronized(voiceLock) {
                    for (i in 0 until MAX_CONCURRENT_SFX) {
                        val slot = voicePool[i]
                        val pcm = slot.pcm
                        if (!slot.active || pcm == null) {
                            slotCount[i] = 0
                            slotPcm[i] = null
                            continue
                        }
                        val pos = slot.framePos
                        val rem = pcm.size - pos
                        if (rem <= 0) {
                            slot.active = false
                            slot.pcm = null
                            slotCount[i] = 0
                            slotPcm[i] = null
                            continue
                        }
                        val take = min(frames, rem)
                        slotPcm[i] = pcm
                        slotStart[i] = pos
                        slotCount[i] = take
                        slotL[i] = slot.leftGain
                        slotR[i] = slot.rightGain
                        slot.framePos = pos + take
                        if (slot.framePos >= pcm.size) {
                            slot.active = false
                            slot.pcm = null
                        }
                        activeCount++
                    }
                }

                if (activeCount == 0) {
                    idleBlocks++
                    // Keep the interactive audio track warm for ~2.5s after a sound so rapid shots have 0ms wake latency
                    if (idleBlocks > 220) {
                        if (tr.playState == AudioTrack.PLAYSTATE_PLAYING) {
                            runCatching { tr.pause(); tr.flush() }
                        }
                        LockSupport.park()
                        idleBlocks = 0
                        continue
                    }
                    java.util.Arrays.fill(outPcm, 0.toShort())
                } else {
                    idleBlocks = 0
                    java.util.Arrays.fill(mixL, 0f)
                    java.util.Arrays.fill(mixR, 0f)
                    for (i in 0 until MAX_CONCURRENT_SFX) {
                        val cnt = slotCount[i]
                        val src = slotPcm[i] ?: continue
                        if (cnt <= 0) continue
                        val start = slotStart[i]
                        val lg = slotL[i]
                        val rg = slotR[i]
                        for (k in 0 until cnt) {
                            val s = src[start + k].toFloat()
                            mixL[k] += s * lg
                            mixR[k] += s * rg
                        }
                        slotPcm[i] = null
                    }
                    for (k in 0 until frames) {
                        val l = mixL[k]
                        val r = mixR[k]
                        outPcm[k * 2] = l.toInt().coerceIn(-32767, 32767).toShort()
                        outPcm[k * 2 + 1] = r.toInt().coerceIn(-32767, 32767).toShort()
                    }
                }

                if (tr.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    runCatching { tr.play() }
                }
                runCatching { tr.write(outPcm, 0, outPcm.size) }
            }
            runCatching { tr.stop(); tr.release() }
        }, "BgSfxAudio").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
            start()
        }
        sfxMixerThread = thread
    }

    @Synchronized
    private fun ensureAmbienceLoop() {
        if (ambienceThread != null || released) return
        val thread = Thread({
            var track: AudioTrack? = null
            val frames = 1024
            val stereoPcm = ShortArray(frames * 2)
            var carP1 = 0.0; var carP2 = 0.0; var carLpf = 0.0
            var plnP1 = 0.0; var plnP2 = 0.0; var plnP3 = 0.0; var plnLpf = 0.0
            var windLpf = 0.0; var windBp = 0.0
            var stormLpf = 0.0; var stormSweep = 0.0; var stormHumP = 0.0
            var smCar = 0f; var smPln = 0f; var smWind = 0f; var smStorm = 0f
            val rng = Random(9137)

            while (!released) {
                val ambScale = if (enabled && unlocked) (masterVolume * ambientVolume) else 0f
                val anyActive = ambScale > 0.005f && (engineActive || planeGain > 0.01f || fallWindGain > 0.01f || stormWindGain > 0.01f)
                if (!anyActive) {
                    smCar *= 0.8f; smPln *= 0.8f; smWind *= 0.8f; smStorm *= 0.8f
                    if (track != null) {
                        runCatching { track?.pause(); track?.flush() }
                    }
                    try { Thread.sleep(55L) } catch (_: InterruptedException) { break }
                    continue
                }
                if (track == null) {
                    track = createInteractiveStreamTrack(frames * 8)?.also { runCatching { it.play() } }
                    if (track == null) {
                        try { Thread.sleep(160L) } catch (_: InterruptedException) { break }
                        continue
                    }
                } else if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    runCatching { track?.play() }
                }

                val sr = engineSpeedRatio
                val tCar = if (engineActive) (0.09f + sr * 0.13f).coerceAtMost(0.24f) else 0f
                val tPln = planeGain * 0.20f
                val tWind = fallWindGain * 0.26f
                val tStorm = stormWindGain * 0.22f
                val carHz = when (engineKind) {
                    2 -> 58.0 + sr * 124.0
                    1 -> 44.0 + sr * 102.0
                    else -> 39.0 + sr * 86.0
                }
                val carCutoff = when (engineKind) {
                    2 -> 420.0 + sr * 520.0
                    1 -> 330.0 + sr * 460.0
                    else -> 260.0 + sr * 380.0
                }
                val carAlpha = lpfAlpha(carCutoff)
                val windAlpha = lpfAlpha(320.0 + fallWindBright * 1450.0)
                val plnAngle = (planePan + 1f) * (PI.toFloat() * 0.25f)
                val plnL = cos(plnAngle)
                val plnR = sin(plnAngle)

                for (i in 0 until frames) {
                    smCar += (tCar - smCar) * 0.004f
                    smPln += (tPln - smPln) * 0.003f
                    smWind += (tWind - smWind) * 0.0035f
                    smStorm += (tStorm - smStorm) * 0.0025f

                    val white = (rng.nextFloat() * 2f - 1f).toDouble()
                    var mixL = 0.0
                    var mixR = 0.0

                    if (smCar > 0.002f) {
                        carP1 += (2.0 * PI * carHz) / sampleRate
                        carP2 += (2.0 * PI * carHz * 2.02) / sampleRate
                        if (carP1 > 6.2831853) carP1 -= 6.2831853
                        if (carP2 > 6.2831853) carP2 -= 6.2831853
                        val raw = sin(carP1) * 0.62 + sin(carP2) * 0.30 + white * 0.22
                        carLpf += carAlpha * (raw - carLpf)
                        val c = carLpf * smCar
                        mixL += c; mixR += c
                    }
                    if (smPln > 0.002f) {
                        plnP1 += (2.0 * PI * 74.0) / sampleRate
                        plnP2 += (2.0 * PI * 148.5) / sampleRate
                        plnP3 += (2.0 * PI * 222.0) / sampleRate
                        if (plnP1 > 6.2831853) plnP1 -= 6.2831853
                        if (plnP2 > 6.2831853) plnP2 -= 6.2831853
                        if (plnP3 > 6.2831853) plnP3 -= 6.2831853
                        val beat = 0.78 + 0.22 * sin(plnP1 * 0.25)
                        val raw = (sin(plnP1) * 0.45 + sin(plnP2) * 0.28 + sin(plnP3) * 0.14 + white * 0.34) * beat
                        plnLpf += 0.10 * (raw - plnLpf)
                        val p = plnLpf * smPln
                        mixL += p * plnL; mixR += p * plnR
                    }
                    if (smWind > 0.002f) {
                        windLpf += windAlpha * (white - windLpf)
                        windBp += 0.015 * (windLpf - windBp)
                        val w = (windLpf - windBp * 0.5) * smWind * 1.65
                        mixL += w * 0.96; mixR += w * 1.04
                    }
                    if (smStorm > 0.002f) {
                        stormSweep += (2.0 * PI * 0.22) / sampleRate
                        stormHumP += (2.0 * PI * 58.0) / sampleRate
                        if (stormSweep > 6.2831853) stormSweep -= 6.2831853
                        if (stormHumP > 6.2831853) stormHumP -= 6.2831853
                        val gust = 0.65 + 0.35 * sin(stormSweep)
                        val sAlpha = lpfAlpha(340.0 + 420.0 * gust)
                        stormLpf += sAlpha * (white - stormLpf)
                        val s = (stormLpf * 1.45 * gust + sin(stormHumP) * 0.24) * smStorm
                        mixL += s * 1.03; mixR += s * 0.97
                    }

                    val sl = (mixL * ambScale * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
                    val srOut = (mixR * ambScale * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
                    stereoPcm[i * 2] = sl
                    stereoPcm[i * 2 + 1] = srOut
                }
                runCatching { track?.write(stereoPcm, 0, stereoPcm.size) }
            }
            runCatching { track?.stop(); track?.release() }
        }, "BgAmbienceAudio").apply {
            isDaemon = true
            start()
        }
        ambienceThread = thread
    }

    // ---- Offline procedural synthesis helpers ----

    private fun lpfAlpha(cutoffHz: Double): Double {
        val rc = 1.0 / (2.0 * PI * cutoffHz.coerceAtLeast(30.0))
        val dt = 1.0 / sampleRate
        return dt / (rc + dt)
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

    private fun synthPistolShot(rng: Random): ShortArray {
        val len = (sampleRate * 0.12f).toInt()
        val pcm = ShortArray(len)
        val aCrack = lpfAlpha(3600.0); val aBody = lpfAlpha(720.0)
        var f1 = 0.0; var f2 = 0.0; var ph = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / len
            val w = rng.nextFloat() * 2.0 - 1.0
            f1 += aCrack * (w - f1); f2 += aBody * (w - f2)
            ph += 2.0 * PI * (230.0 * exp(-t * 16.0) + 88.0) / sampleRate
            val snap = if (i < (sampleRate * 0.014f).toInt()) f1 * 0.35 else 0.0
            val s = f1 * exp(-t * 26.0) * 0.72 + f2 * exp(-t * 14.0) * 0.44 + sin(ph) * exp(-t * 28.0) * 0.32 + snap
            pcm[i] = (s * 0.74 * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthSmgShot(rng: Random): ShortArray {
        val len = (sampleRate * 0.088f).toInt()
        val pcm = ShortArray(len)
        val aCrack = lpfAlpha(4200.0); val aBody = lpfAlpha(980.0)
        var f1 = 0.0; var f2 = 0.0; var ph = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / len
            val w = rng.nextFloat() * 2.0 - 1.0
            f1 += aCrack * (w - f1); f2 += aBody * (w - f2)
            ph += 2.0 * PI * (290.0 * exp(-t * 20.0) + 120.0) / sampleRate
            val bolt = if (i in (sampleRate * 0.030f).toInt()..(sampleRate * 0.044f).toInt()) w * 0.32 else 0.0
            val s = f1 * exp(-t * 30.0) * 0.74 + f2 * exp(-t * 18.0) * 0.44 + sin(ph) * exp(-t * 32.0) * 0.28 + bolt
            pcm[i] = (s * 0.68 * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthShotgunShot(rng: Random): ShortArray {
        val len = (sampleRate * 0.42f).toInt()
        val pcm = ShortArray(len)
        val aBlast = lpfAlpha(1150.0); val aSub = lpfAlpha(185.0)
        var f1 = 0.0; var f2 = 0.0; var ph = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / len
            val w = rng.nextFloat() * 2.0 - 1.0
            f1 += aBlast * (w - f1); f2 += aSub * (w - f2)
            ph += 2.0 * PI * (112.0 * exp(-t * 8.5) + 34.0) / sampleRate
            val s = (f1 * exp(-t * 7.8) * 0.96 + f2 * exp(-t * 4.8) * 1.25 + sin(ph) * exp(-t * 9.5) * 0.62)
            // Distinct pump-action rack clack near the tail
            val pump = if (i in (sampleRate * 0.27f).toInt()..(sampleRate * 0.31f).toInt()) f1 * 0.34 else 0.0
            pcm[i] = ((s + pump) * 0.90 * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthRifleShot(rng: Random): ShortArray {
        val len = (sampleRate * 0.21f).toInt()
        val pcm = ShortArray(len)
        val aCrack = lpfAlpha(2550.0); val aPunch = lpfAlpha(360.0)
        var f1 = 0.0; var f2 = 0.0; var ph = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / len
            val w = rng.nextFloat() * 2.0 - 1.0
            f1 += aCrack * (w - f1); f2 += aPunch * (w - f2)
            ph += 2.0 * PI * (162.0 * exp(-t * 11.5) + 48.0) / sampleRate
            val metallic = if (i in (sampleRate * 0.042f).toInt()..(sampleRate * 0.056f).toInt()) f1 * 0.24 else 0.0
            val s = f1 * exp(-t * 14.0) * 0.88 + f2 * exp(-t * 7.8) * 0.86 + sin(ph) * exp(-t * 16.0) * 0.48 + metallic
            pcm[i] = (s * 0.84 * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthSniperShot(rng: Random): ShortArray {
        val len = (sampleRate * 0.62f).toInt()
        val pcm = ShortArray(len)
        val aCrack = lpfAlpha(4100.0); val aBoom = lpfAlpha(210.0); val aEcho = lpfAlpha(680.0)
        var f1 = 0.0; var f2 = 0.0; var f3 = 0.0; var ph = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / len
            val w = rng.nextFloat() * 2.0 - 1.0
            f1 += aCrack * (w - f1); f2 += aBoom * (w - f2); f3 += aEcho * (w - f3)
            ph += 2.0 * PI * (138.0 * exp(-t * 6.5) + 30.0) / sampleRate
            val crack = f1 * exp(-t * 25.0) * 1.15
            val boom = f2 * exp(-t * 4.5) * 1.25 + sin(ph) * exp(-t * 8.2) * 0.68
            val echo = f3 * exp(-((t - 0.24).coerceAtLeast(0.0)) * 5.0) * (if (t > 0.12) 0.42 else 0.0)
            val bolt = if (i in (sampleRate * 0.46f).toInt()..(sampleRate * 0.51f).toInt()) f1 * 0.26 else 0.0
            pcm[i] = ((crack + boom + echo + bolt) * 0.92 * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthStepGrass(rng: Random, pitch: Float): ShortArray {
        val len = (sampleRate * 0.095f).toInt()
        val pcm = ShortArray(len)
        val a = lpfAlpha(620.0 * pitch)
        var f = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / len
            val env = sin(t * PI).pow(1.4) * exp(-t * 3.8)
            f += a * ((rng.nextFloat() * 2.0 - 1.0) - f)
            pcm[i] = (f * env * 0.72 * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthStepRoad(rng: Random, pitch: Float): ShortArray {
        val len = (sampleRate * 0.068f).toInt()
        val pcm = ShortArray(len)
        val aHi = lpfAlpha(2100.0 * pitch); val aLo = lpfAlpha(420.0 * pitch)
        var f1 = 0.0; var f2 = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / len
            val w = rng.nextFloat() * 2.0 - 1.0
            f1 += aHi * (w - f1); f2 += aLo * (w - f2)
            val s = (f1 - f2) * exp(-t * 18.0) * 0.75 + f2 * exp(-t * 14.0) * 0.45
            pcm[i] = (s * 0.65 * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthStepIndoor(rng: Random, pitch: Float): ShortArray {
        val len = (sampleRate * 0.11f).toInt()
        val pcm = ShortArray(len)
        var ph = 0.0; var f = 0.0; val a = lpfAlpha(340.0 * pitch)
        for (i in 0 until len) {
            val t = i.toDouble() / len
            ph += 2.0 * PI * (115.0 * pitch * exp(-t * 9.0) + 58.0) / sampleRate
            f += a * ((rng.nextFloat() * 2.0 - 1.0) - f)
            val s = sin(ph) * exp(-t * 16.0) * 0.55 + f * exp(-t * 11.0) * 0.52
            pcm[i] = (s * 0.68 * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthReloadStart(rng: Random): ShortArray {
        val partA = synthTone(520f, 300f, 0.05f, 0.24f)
        val scratch = ShortArray((sampleRate * 0.05f).toInt())
        val a = lpfAlpha(1800.0); var f = 0.0
        for (i in scratch.indices) {
            val t = i.toDouble() / scratch.size
            f += a * ((rng.nextFloat() * 2.0 - 1.0) - f)
            scratch[i] = (f * exp(-t * 8.0) * 0.24 * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return concat(partA, ShortArray((sampleRate * 0.02f).toInt()), scratch)
    }

    private fun synthReloadDone(rng: Random): ShortArray {
        val click1 = synthTone(620f, 920f, 0.042f, 0.28f)
        val gap = ShortArray((sampleRate * 0.045f).toInt())
        val rack = ShortArray((sampleRate * 0.075f).toInt())
        var f = 0.0; val a = lpfAlpha(2600.0)
        for (i in rack.indices) {
            val t = i.toDouble() / rack.size
            f += a * ((rng.nextFloat() * 2.0 - 1.0) - f)
            val chime = sin(2.0 * PI * 1180.0 * i / sampleRate) * 0.28
            rack[i] = ((f * 0.42 + chime) * exp(-t * 10.0) * 0.65 * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return concat(click1, gap, rack)
    }

    private fun synthEmptyMag(rng: Random): ShortArray {
        val len = (sampleRate * 0.045f).toInt()
        val pcm = ShortArray(len)
        var f = 0.0; val a = lpfAlpha(3900.0)
        for (i in 0 until len) {
            val t = i.toDouble() / len
            f += a * ((rng.nextFloat() * 2.0 - 1.0) - f)
            val s = f * exp(-t * 36.0) * 0.42 + sin(2.0 * PI * 2100.0 * i / sampleRate) * exp(-t * 42.0) * 0.28
            pcm[i] = (s * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthHitBody(rng: Random): ShortArray {
        val len = (sampleRate * 0.06f).toInt()
        val pcm = ShortArray(len)
        var f = 0.0; val a = lpfAlpha(900.0)
        for (i in 0 until len) {
            val t = i.toDouble() / len
            f += a * ((rng.nextFloat() * 2.0 - 1.0) - f)
            val s = f * exp(-t * 20.0) * 0.42 + sin(2.0 * PI * (1200.0 - 520.0 * t) * i / sampleRate) * exp(-t * 22.0) * 0.22
            pcm[i] = (s * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthHitHead(): ShortArray = synthTone(2150f, 1480f, 0.085f, 0.34f)

    private fun synthHitKill(): ShortArray {
        val a = synthTone(980f, 1480f, 0.07f, 0.30f)
        val b = synthTone(1480f, 2100f, 0.11f, 0.32f)
        return concat(a, ShortArray((sampleRate * 0.015f).toInt()), b)
    }

    private fun synthBulletImpact(rng: Random): ShortArray {
        val len = (sampleRate * 0.085f).toInt()
        val pcm = ShortArray(len)
        var f = 0.0; val a = lpfAlpha(2300.0)
        for (i in 0 until len) {
            val t = i.toDouble() / len
            f += a * ((rng.nextFloat() * 2.0 - 1.0) - f)
            val zip = sin(2.0 * PI * (2400.0 * exp(-t * 6.5)) * i / sampleRate) * 0.18
            pcm[i] = ((f * 0.46 + zip) * exp(-t * 18.0) * 0.7 * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthExplosion(rng: Random): ShortArray {
        val len = (sampleRate * 0.65f).toInt()
        val pcm = ShortArray(len)
        val aSub = lpfAlpha(160.0); val aMid = lpfAlpha(620.0)
        var f1 = 0.0; var f2 = 0.0; var ph = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / len
            val w = rng.nextFloat() * 2.0 - 1.0
            f1 += aSub * (w - f1); f2 += aMid * (w - f2)
            ph += 2.0 * PI * (82.0 * exp(-t * 4.5) + 26.0) / sampleRate
            val s = f1 * exp(-t * 3.8) * 1.15 + f2 * exp(-t * 6.2) * 0.68 + sin(ph) * exp(-t * 6.0) * 0.55
            pcm[i] = (s * 0.88 * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthVehicleCrash(rng: Random): ShortArray {
        val len = (sampleRate * 0.30f).toInt()
        val pcm = ShortArray(len)
        val aLo = lpfAlpha(220.0); val aHi = lpfAlpha(1650.0)
        var f1 = 0.0; var f2 = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / len
            val w = rng.nextFloat() * 2.0 - 1.0
            f1 += aLo * (w - f1); f2 += aHi * (w - f2)
            val s = f1 * exp(-t * 7.5) * 1.15 + (f2 - f1) * exp(-t * 14.0) * 0.65
            pcm[i] = (s * 0.84 * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthTireBrake(rng: Random): ShortArray {
        val len = (sampleRate * 0.32f).toInt()
        val pcm = ShortArray(len)
        val aLo = lpfAlpha(900.0); val aHi = lpfAlpha(2350.0)
        var f1 = 0.0; var f2 = 0.0; var ph = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / len
            val env = sin(t * PI).pow(0.75)
            val w = rng.nextFloat() * 2.0 - 1.0
            f1 += aLo * (w - f1); f2 += aHi * (w - f2)
            ph += 2.0 * PI * (1120.0 + sin(t * 28.0) * 85.0) / sampleRate
            val s = ((f2 - f1) * 0.55 + sin(ph) * 0.22) * env * 0.52
            pcm[i] = (s * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthParachuteOpen(rng: Random): ShortArray {
        val len = (sampleRate * 0.56f).toInt()
        val pcm = ShortArray(len)
        val a = lpfAlpha(780.0); var f = 0.0; var ph = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / len
            val env = (1.0 - exp(-t * 22.0)) * exp(-t * 3.8)
            f += a * ((rng.nextFloat() * 2.0 - 1.0) - f)
            ph += 2.0 * PI * (98.0 * exp(-t * 5.0) + 42.0) / sampleRate
            val s = (f * 1.45 + sin(ph) * 0.42) * env * 0.85
            pcm[i] = (s * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun synthStormSiren(): ShortArray {
        val len = (sampleRate * 1.35f).toInt()
        val pcm = ShortArray(len)
        var ph = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / len
            val env = min(1.0, t * 8.0) * min(1.0, (1.0 - t) * 5.0)
            val sweep = 360.0 + 190.0 * sin(t * PI * 2.0 - PI * 0.5)
            ph += 2.0 * PI * sweep / sampleRate
            val s = (sin(ph) * 0.55 + sin(ph * 2.0) * 0.16) * env * 0.42
            pcm[i] = (s * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return pcm
    }

    private fun concat(vararg arrays: ShortArray): ShortArray {
        val total = arrays.sumOf { it.size }
        val out = ShortArray(total)
        var off = 0
        for (arr in arrays) {
            System.arraycopy(arr, 0, out, off, arr.size)
            off += arr.size
        }
        return out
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

    fun release() {
        released = true
        engineActive = false
        planeGain = 0f
        fallWindGain = 0f
        stormWindGain = 0f
        synchronized(voiceLock) {
            for (slot in voicePool) {
                slot.active = false
                slot.pcm = null
            }
        }
        val thread = sfxMixerThread
        sfxMixerThread = null
        if (thread != null) {
            LockSupport.unpark(thread)
            thread.interrupt()
        } else {
            runCatching { sfxTrack?.stop(); sfxTrack?.release() }
        }
        sfxTrack = null
        ambienceThread?.interrupt()
        ambienceThread = null
    }

    companion object {
        const val MAX_CONCURRENT_SFX = 6
        const val MAX_LOW_PRIORITY_VOICES = 2
        const val PRIORITY_LOW = 0
        const val PRIORITY_HIGH = 2
        const val PRIORITY_CRITICAL = 3
        const val LATENCY_HINT = "interactive"
        private const val SFX_MIX_FRAMES = 256

        fun spatialize(
            listenerX: Float,
            listenerY: Float,
            listenerAng: Float,
            srcX: Float,
            srcY: Float,
            maxDist: Float,
        ): SpatialAudio {
            val d = hypot(srcX - listenerX, srcY - listenerY)
            if (d >= maxDist) return SpatialAudio(0f, 0f)
            val norm = (d / max(1f, maxDist)).coerceIn(0f, 1f)
            val gain = (1f - norm) * (1f - norm * 0.55f)
            val angTo = atan2(srcY - listenerY, srcX - listenerX)
            val pan = sin(angTo - listenerAng).coerceIn(-1f, 1f)
            return SpatialAudio(gain.coerceIn(0f, 1f), pan)
        }
    }
}
