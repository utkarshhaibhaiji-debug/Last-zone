package com.example.render

import com.example.game.Combatant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal enum class LocomotionState {
    IDLE,
    WALK,
    RUN,
    SPRINT,
    CROUCH,
    JUMP,
    SWIM,
    THROW,
    EMOTE,
    DEATH,
}

/**
 * Reusable zero-allocation output of the Animation State Machine for one combatant.
 * Holds blended bone transforms, foot slope IK telemetry, and accessory attachment offsets.
 */
internal class CharacterPose {
    var pelvisY = 20.6f
    var hipYaw = 0f
    var hipRoll = 0f
    var hipPitch = 0f
    var spineYaw = 0f
    var spineRoll = 0f
    var spinePitch = 0f
    var chestYaw = 0f
    var chestRoll = 0f
    var chestPitch = 0f
    var headYaw = 0f
    var headRoll = 0f
    var headPitch = 0f
    var breathScale = 1f
    var breathTwist = 0f

    var lHipPitch = 0f
    var lKneePitch = 0f
    var lAnklePitch = 0f
    var lAnkleRoll = 0f
    var lHipAbduct = 0f

    var rHipPitch = 0f
    var rKneePitch = 0f
    var rAnklePitch = 0f
    var rAnkleRoll = 0f
    var rHipAbduct = 0f

    var lShoulderYaw = 0f
    var lShoulderRoll = 0f
    var lShoulderPitch = 0f
    var lElbowYaw = 0f
    var lElbowPitch = 0f

    var rShoulderYaw = 0f
    var rShoulderRoll = 0f
    var rShoulderPitch = 0f
    var rElbowYaw = 0f
    var rElbowPitch = 0f

    var lWristYaw = 0f
    var lWristRoll = 0f
    var lWristPitch = 0f
    var lFingerCurl = 0.85f
    var lIndexCurl = 0.85f
    var lThumbSpread = 0.35f

    var rWristYaw = 0f
    var rWristRoll = 0f
    var rWristPitch = 0f
    var rFingerCurl = 0.95f
    var rTriggerCurl = 0.25f
    var rThumbSpread = 0.30f

    var weaponYawOffset = 0.14f
    var weaponPitchOffset = 0f
    var weaponDropY = 0f
    var weaponMountX = 1.35f
    var weaponMountY = 1.75f
    var weaponMountZ = -0.15f
    var equipBlend = 0f

    var recoilBack = 0f
    var recoilRoll = 0f
    var reloadCurve = 0f
    var reloadMagInHand = false
    var backpackBob = 0f
    var hairSway = 0f
    var showWeaponInRightHand = true
}

/**
 * Modular Animation State Machine with smooth exponential crossfading across
 * IDLE, WALK, RUN, CROUCH, JUMP, and EMOTE states, plus 2-bone analytical
 * inverse kinematics for slope-aligned foot placement (both pitch & lateral roll)
 * and additive upper-body aim/reload/recoil blending.
 *
 * Pre-allocates all per-combatant state slots at construction for zero GC churn.
 */
internal class AnimStateMachine(maxSlots: Int = 32) {
    private class AnimSlot {
        var state = LocomotionState.IDLE
        var stateTime = 0f
        var wIdle = 1f
        var wWalk = 0f
        var wRun = 0f
        var wSprint = 0f
        var wCrouch = 0f
        var wJump = 0f
        var wSwim = 0f
        var wThrow = 0f
        var wEmote = 0f
        var wDeath = 0f
        var landSpring = 0f
        var prevAir = 0f
        var smoothFootL = 0f
        var smoothFootR = 0f
        var smoothPitchL = 0f
        var smoothPitchR = 0f
        var smoothRollL = 0f
        var smoothRollR = 0f
        var initialized = false
    }

    private val slots = Array(maxSlots) { AnimSlot() }
    private val tmpSupportPos = FloatArray(3)
    private val tmpElbowPos = FloatArray(3)

    companion object {
        // Right-hand mount offsets in right-wrist local frame so pistol grip sits inside curled right palm
        fun weaponMountOffset(weaponId: Int, out: FloatArray) {
            if (weaponId == 0) {
                out[0] = 1.45f; out[1] = 1.55f; out[2] = 0.0f
            } else {
                out[0] = 1.35f; out[1] = 1.75f; out[2] = -0.15f
            }
        }

        // Exact weapon-local support-hand grip point (handguard, pump, or Weaver cup)
        fun weaponSupportGripLocal(weaponId: Int, pumpSlide: Float, reloadMagDrop: Float, reloadRack: Float, out: FloatArray) {
            val baseF: Float
            val baseY: Float
            val baseZ: Float
            val magF: Float
            val magY: Float
            val rackF: Float
            val rackY: Float
            when (weaponId) {
                0 -> { // P18C Pistol: Weaver cup -> mag base -> slide rack
                    baseF = 0.0f; baseY = -2.1f; baseZ = -0.65f
                    magF = 0.0f; magY = -4.6f
                    rackF = 2.6f; rackY = 1.6f
                }
                1 -> { // MP5 SMG: compact handguard -> curved mag -> charging handle
                    baseF = 9.0f; baseY = -0.25f; baseZ = -0.45f
                    magF = 5.6f; magY = -4.8f
                    rackF = 6.8f; rackY = 1.8f
                }
                2 -> { // M870 Shotgun: pump wood forend (slides back on pump!)
                    baseF = 11.4f - pumpSlide * 3.0f; baseY = -0.75f; baseZ = -0.35f
                    magF = 3.8f; magY = -3.2f
                    rackF = 8.4f; rackY = -0.6f
                }
                4 -> { // AWM Sniper: braced green forend stock -> box mag -> bolt handle
                    baseF = 11.8f; baseY = -0.45f; baseZ = -0.35f
                    magF = 6.2f; magY = -4.0f
                    rackF = 2.4f; rackY = 1.8f
                }
                else -> { // AK-M Rifle: wood lower handguard -> curved bakelite mag -> charging handle
                    baseF = 11.0f; baseY = -0.45f; baseZ = -0.35f
                    magF = 6.4f; magY = -5.2f
                    rackF = 4.2f; rackY = 1.6f
                }
            }
            var f = baseF + (magF - baseF) * reloadMagDrop
            var y = baseY + (magY - baseY) * reloadMagDrop
            var z = baseZ * (1f - reloadMagDrop) - 0.15f * reloadMagDrop
            if (reloadRack > 0.01f) {
                f += (rackF - f) * reloadRack
                y += (rackY - y) * reloadRack
                z += (-0.95f - z) * reloadRack
            }
            out[0] = f; out[1] = y; out[2] = z
        }

        // Exact forward kinematics of a weapon-local point into CHEST-local coordinates
        internal fun transformWeaponPointToChest(
            rShoulderX: Float, rShoulderY: Float, rShoulderZ: Float,
            rShYaw: Float, rShRoll: Float, rShPitch: Float,
            rElbYaw: Float, rElbPitch: Float,
            wOffX: Float, wOffY: Float, wOffZ: Float,
            wYaw: Float, wPitch: Float, wRoll: Float,
            localF: Float, localY: Float, localR: Float,
            outChest: FloatArray,
        ) {
            var x = localF; var y = localY; var z = localR
            fun rotX(rad: Float) {
                if (rad == 0f) return
                val c = cos(rad); val s = sin(rad)
                val ny = y * c - z * s
                val nz = y * s + z * c
                y = ny; z = nz
            }
            fun rotZ(rad: Float) {
                if (rad == 0f) return
                val c = cos(rad); val s = sin(rad)
                val nx = x * c - y * s
                val ny = x * s + y * c
                x = nx; y = ny
            }
            fun rotY(rad: Float) {
                if (rad == 0f) return
                val c = cos(rad); val s = sin(rad)
                val nx = x * c + z * s
                val nz = -x * s + z * c
                x = nx; z = nz
            }
            // Inverse stack order matching BoneRig calls in ModelDrawers
            rotX(wRoll)
            rotZ(wPitch)
            rotY(wYaw)
            x += wOffX; y += wOffY; z += wOffZ
            x += 6.4f
            rotZ(rElbPitch)
            rotY(rElbYaw)
            x += 7.0f
            rotZ(rShPitch)
            rotX(rShRoll)
            rotY(rShYaw)
            outChest[0] = x + rShoulderX
            outChest[1] = y + rShoulderY
            outChest[2] = z + rShoulderZ
        }

        // Exact 2-bone analytical IK for Left Arm in CHEST space using BoneRig Y -> Z euler order
        internal fun solveLeftArmIk(
            shX: Float, shY: Float, shZ: Float,
            tgtX: Float, tgtY: Float, tgtZ: Float,
            l1: Float, l2: Float,
            outAngles: FloatArray,
            outElbow: FloatArray,
        ) {
            val vx = tgtX - shX; val vy = tgtY - shY; val vz = tgtZ - shZ
            val rawD = sqrt(vx * vx + vy * vy + vz * vz)
            val d = rawD.coerceIn(abs(l1 - l2) + 0.15f, l1 + l2 - 0.12f)
            val invD = if (rawD > 0.0001f) 1f / rawD else 1f
            val ux = vx * invD; val uy = vy * invD; val uz = vz * invD
            val a = (l1 * l1 - l2 * l2 + d * d) / (2f * d)
            val h = sqrt((l1 * l1 - a * a).coerceAtLeast(0f))
            // Natural downward/outward-left elbow pole hint
            val poleX = -0.30f; val poleY = -0.82f; val poleZ = -0.48f
            val dot = poleX * ux + poleY * uy + poleZ * uz
            var px = poleX - dot * ux; var py = poleY - dot * uy; var pz = poleZ - dot * uz
            val pLen = sqrt(px * px + py * py + pz * pz)
            if (pLen > 0.0001f) { px /= pLen; py /= pLen; pz /= pLen } else { px = 0f; py = -1f; pz = 0f }
            val ex = shX + ux * a + px * h
            val ey = shY + uy * a + py * h
            val ez = shZ + uz * a + pz * h
            outElbow[0] = ex; outElbow[1] = ey; outElbow[2] = ez

            val dx1 = ex - shX; val dy1 = ey - shY; val dz1 = ez - shZ
            val l1Inv = 1f / sqrt(dx1 * dx1 + dy1 * dy1 + dz1 * dz1).coerceAtLeast(0.0001f)
            val u1x = dx1 * l1Inv; val u1y = dy1 * l1Inv; val u1z = dz1 * l1Inv
            val shPitch = asin(u1y.coerceIn(-1f, 1f))
            val shYaw = atan2(-u1z, u1x)

            // Transform forearm direction into upper-arm local space (undo Y then Z)
            val dx2 = tgtX - ex; val dy2 = tgtY - ey; val dz2 = tgtZ - ez
            val l2Inv = 1f / sqrt(dx2 * dx2 + dy2 * dy2 + dz2 * dz2).coerceAtLeast(0.0001f)
            val fx = dx2 * l2Inv; val fy = dy2 * l2Inv; val fz = dz2 * l2Inv
            val cy = cos(shYaw); val sy = sin(shYaw)
            val f1x = fx * cy - fz * sy
            val f1y = fy
            val f1z = fx * sy + fz * cy
            val cp = cos(shPitch); val sp = sin(shPitch)
            val f2x = f1x * cp + f1y * sp
            val f2y = -f1x * sp + f1y * cp
            val f2z = f1z
            val elbPitch = asin(f2y.coerceIn(-1f, 1f))
            val elbYaw = atan2(-f2z, f2x)

            outAngles[0] = shYaw
            outAngles[1] = shPitch
            outAngles[2] = elbYaw
            outAngles[3] = elbPitch
        }
    }

    private val tmpIkAngles = FloatArray(4)
    private val tmpMount = FloatArray(3)
    private val tmpGripLocal = FloatArray(3)

    /**
     * Evaluates state weights, analytical foot IK, and 14-bone skeletal hierarchy into
     * both [outPose] and [outSkel] (Dual-Quaternion palette).
     */
    fun evaluate(
        q: Combatant,
        worldT: Float,
        dt: Float,
        groundPitch: Float,
        groundRoll: Float,
        footDyL: Float,
        footPitchL: Float,
        footRollL: Float,
        footDyR: Float,
        footPitchR: Float,
        footRollR: Float,
        outPose: CharacterPose,
        outSkel: DualQuatSkeleton,
    ) {
        val slot = slots[q.id.coerceIn(0, slots.lastIndex)]
        val mv = q.moveBlend.coerceIn(0f, 1f)
        val spr = q.sprintBlend.coerceIn(0f, 1f)
        val air = q.airBlend.coerceIn(0f, 1f)
        val crouchFlag = q.crouch
        val swimFlag = q.swimming && !q.dead
        val throwFlag = q.throwAnim > 0.04f && !q.dead
        val emotingFlag = q.emoteTimer > 0f && mv < 0.25f && air < 0.25f && !swimFlag && !throwFlag && !q.dead

        val nextState = when {
            q.dead -> LocomotionState.DEATH
            swimFlag -> LocomotionState.SWIM
            air > 0.25f -> LocomotionState.JUMP
            throwFlag -> LocomotionState.THROW
            emotingFlag -> LocomotionState.EMOTE
            crouchFlag -> LocomotionState.CROUCH
            spr > 0.55f && mv > 0.55f -> LocomotionState.SPRINT
            mv > 0.78f -> LocomotionState.RUN
            mv > 0.08f -> LocomotionState.WALK
            else -> LocomotionState.IDLE
        }

        if (!slot.initialized) {
            slot.initialized = true
            slot.state = nextState
            slot.wIdle = if (nextState == LocomotionState.IDLE) 1f else 0f
            slot.wWalk = if (nextState == LocomotionState.WALK) 1f else 0f
            slot.wRun = if (nextState == LocomotionState.RUN) 1f else 0f
            slot.wSprint = if (nextState == LocomotionState.SPRINT) 1f else 0f
            slot.wCrouch = if (nextState == LocomotionState.CROUCH) 1f else 0f
            slot.wJump = if (nextState == LocomotionState.JUMP) 1f else 0f
            slot.wSwim = if (nextState == LocomotionState.SWIM) 1f else 0f
            slot.wThrow = if (nextState == LocomotionState.THROW) 1f else 0f
            slot.wEmote = if (nextState == LocomotionState.EMOTE) 1f else 0f
            slot.wDeath = if (nextState == LocomotionState.DEATH) 1f else 0f
            slot.smoothFootL = footDyL
            slot.smoothFootR = footDyR
        }

        if (nextState != slot.state) {
            slot.state = nextState
            slot.stateTime = 0f
        } else {
            slot.stateTime += dt
        }

        // Landing compression impulse on touchdown (scaled stronger for high jumps / parachute landings)
        if (slot.prevAir > 0.40f && air <= 0.12f) {
            slot.landSpring = max(slot.landSpring, 0.75f + q.landImpact * 0.65f)
        }
        if (q.landImpact > slot.landSpring * 0.75f) {
            slot.landSpring = max(slot.landSpring, q.landImpact)
        }
        slot.prevAir = air
        slot.landSpring *= exp(-8.5f * dt)

        // Smooth exponential state weight crossfading (normalized partition of unity)
        val rate = when (nextState) {
            LocomotionState.DEATH -> 12f
            LocomotionState.THROW -> 18f
            LocomotionState.JUMP -> 16f
            LocomotionState.SWIM -> 9f
            LocomotionState.EMOTE -> 11f
            LocomotionState.CROUCH -> 12f
            LocomotionState.SPRINT, LocomotionState.RUN, LocomotionState.WALK -> 10f
            LocomotionState.IDLE -> 8.5f
        }
        val k = 1f - exp(-rate * dt)
        val tIdle = if (nextState == LocomotionState.IDLE) 1f else 0f
        val tWalk = if (nextState == LocomotionState.WALK) 1f else 0f
        val tRun = if (nextState == LocomotionState.RUN) 1f else 0f
        val tSprint = if (nextState == LocomotionState.SPRINT) 1f else 0f
        val tCrouch = if (nextState == LocomotionState.CROUCH) 1f else 0f
        val tJump = if (nextState == LocomotionState.JUMP) 1f else 0f
        val tSwim = if (nextState == LocomotionState.SWIM) 1f else 0f
        val tThrow = if (nextState == LocomotionState.THROW) 1f else 0f
        val tEmote = if (nextState == LocomotionState.EMOTE) 1f else 0f
        val tDeath = if (nextState == LocomotionState.DEATH) 1f else 0f

        slot.wIdle += (tIdle - slot.wIdle) * k
        slot.wWalk += (tWalk - slot.wWalk) * k
        slot.wRun += (tRun - slot.wRun) * k
        slot.wSprint += (tSprint - slot.wSprint) * k
        slot.wCrouch += (tCrouch - slot.wCrouch) * k
        slot.wJump += (tJump - slot.wJump) * k
        slot.wSwim += (tSwim - slot.wSwim) * k
        slot.wThrow += (tThrow - slot.wThrow) * k
        slot.wEmote += (tEmote - slot.wEmote) * k
        slot.wDeath += (tDeath - slot.wDeath) * k

        val sumW = (slot.wIdle + slot.wWalk + slot.wRun + slot.wSprint + slot.wCrouch +
            slot.wJump + slot.wSwim + slot.wThrow + slot.wEmote + slot.wDeath).coerceAtLeast(0.0001f)
        val wIdle = slot.wIdle / sumW
        val wWalk = slot.wWalk / sumW
        val wRun = slot.wRun / sumW
        val wSprint = slot.wSprint / sumW
        val wCrouch = slot.wCrouch / sumW
        val wJump = slot.wJump / sumW
        val wSwim = slot.wSwim / sumW
        val wThrow = slot.wThrow / sumW
        val wEmote = slot.wEmote / sumW
        val wDeath = slot.wDeath / sumW

        // Filter terrain foot IK offsets smoothly so feet hug irregular Perlin ridges without jitter
        val ikFilter = 1f - exp(-18f * dt)
        val targetFootL = footDyL.coerceIn(-6.8f, 6.8f)
        val targetFootR = footDyR.coerceIn(-6.8f, 6.8f)
        slot.smoothFootL += (targetFootL - slot.smoothFootL) * ikFilter
        slot.smoothFootR += (targetFootR - slot.smoothFootR) * ikFilter
        slot.smoothPitchL += (footPitchL.coerceIn(-0.56f, 0.56f) - slot.smoothPitchL) * ikFilter
        slot.smoothPitchR += (footPitchR.coerceIn(-0.56f, 0.56f) - slot.smoothPitchR) * ikFilter
        slot.smoothRollL += (footRollL.coerceIn(-0.42f, 0.42f) - slot.smoothRollL) * ikFilter
        slot.smoothRollR += (footRollR.coerceIn(-0.42f, 0.42f) - slot.smoothRollR) * ikFilter

        val ph = q.stepPhase
        val sinPh = sin(ph)
        val cosPh = cos(ph)
        val locoBlend = (wWalk + wRun + wSprint + wCrouch * mv).coerceIn(0f, 1f)
        val grounded = (1f - wJump - wSwim - wDeath).coerceIn(0f, 1f)
        val turnLean = (q.turnRate * 0.045f).coerceIn(-0.22f, 0.22f) * (0.25f + locoBlend * 0.75f) * (1f - wDeath)

        // Subtle breathing, head/hair wind sway & reload / flinch / recoil drivers
        val breath = sin(worldT * 2.4f + q.id * 1.7f)
        outPose.breathScale = 1f + breath * 0.028f * (1f - mv * 0.45f) * (1f - wDeath)
        outPose.breathTwist = breath * 0.018f * wIdle
        outPose.hairSway = (sin(worldT * 2.6f + q.id * 1.3f) * 0.08f +
            sin(worldT * 5.2f + q.x * 0.01f) * 0.04f +
            mv * 0.14f * sinPh) * (1f - wDeath)

        val w = q.currentWeapon()
        val reloading = q.reloadMsLeft > 0f
        val reloadT = if (reloading) (1f - (q.reloadMsLeft / max(1f, w.reloadMs))).coerceIn(0f, 1f) else 0f
        // 3-phase reload: (0..0.32) mag drop, (0.32..0.72) seat new mag, (0.72..1.0) rack bolt/slide
        val reloadMagDrop = when {
            !reloading -> 0f
            reloadT < 0.32f -> sin((reloadT / 0.32f) * (PI.toFloat() * 0.5f))
            reloadT < 0.72f -> 1f - 0.15f * sin(((reloadT - 0.32f) / 0.40f) * PI.toFloat())
            else -> max(0f, 1f - (reloadT - 0.72f) / 0.28f)
        }
        val reloadRack = if (reloading && reloadT > 0.70f) {
            sin(((reloadT - 0.70f) / 0.30f).coerceIn(0f, 1f) * PI.toFloat())
        } else 0f
        val reloadCurve = if (reloading) sin(reloadT * PI.toFloat()) else 0f
        outPose.reloadCurve = reloadCurve
        outPose.reloadMagInHand = reloading && reloadT in 0.24f..0.70f

        val rec = q.recoilAnim.coerceIn(0f, 1f)
        val recScale = when (w.id) {
            0 -> 0.85f  // P18C: snappy light kick
            1 -> 0.65f  // MP5: tight rapid control
            2 -> 1.55f  // M870: heavy buckshot kick
            3 -> 1.05f  // AK-M: punchy rifle climb
            else -> 1.75f // AWM: heavy sniper recoil
        }
        outPose.recoilBack = rec * 2.4f * recScale
        outPose.recoilRoll = rec * 0.08f * recScale * sin(worldT * 31f + q.id)
        val flinchStrength = if (q.hitFlash > 0f) (q.hitFlash / 0.14f).coerceIn(0f, 1f) else 0f
        val flinchPitch = flinchStrength * cos(q.hitDir) * 0.18f
        val flinchRoll = flinchStrength * sin(q.hitDir) * 0.16f

        // Skydiving free-fall (belly-down X-pose) vs hanging upright under canopy
        val skydiveW = if (q.parachuting && !q.dead) (1f - q.chuteOpenBlend).coerceIn(0f, 1f) else 0f
        val canopyW = if (q.parachuting && !q.dead) q.chuteOpenBlend.coerceIn(0f, 1f) else 0f

        // Smooth death collapse curve: knee buckle -> torso fall back flat
        val dT = q.deathAnim.coerceIn(0f, 1f)
        val dEase = dT * dT * (3f - 2f * dT)
        val dDrop = dEase * 17.0f
        val dPitch = -dEase * 1.48f

        // Swimming breaststroke cycle
        val swimT = worldT * 3.8f + q.id * 0.9f
        val swimBob = sin(swimT * 0.7f) * 1.2f

        // Emote clip beat phase
        val et = slot.stateTime * 3.8f
        val emoteBounce = when (q.emoteKind) {
            1 -> abs(sin(et * 1.4f)) * 1.6f // Victory cheer bounce
            2 -> sin(et * 1.6f) * 0.8f       // Warmup weave
            else -> 0f                        // Salute crisp stance
        } * wEmote

        // === PELVIS JOINT ===
        val slopeDrop = max(0f, -min(slot.smoothFootL, slot.smoothFootR)) * 0.58f * grounded
        val strideAmpBob = (wWalk * 1.65f + wRun * 2.55f + wSprint * 3.25f + wCrouch * mv * 0.9f)
        val strideBob = abs(sinPh) * strideAmpBob * grounded
        val crouchDrop = wCrouch * 4.8f
        val landDrop = slot.landSpring * 3.4f * grounded
        val pelvisY = (20.6f + strideBob - crouchDrop - slopeDrop - landDrop + emoteBounce + breath * 0.25f * wIdle) *
            (1f - wSwim - wDeath) +
            (11.5f + swimBob) * wSwim +
            (20.6f - dDrop) * wDeath
        val hipYaw = -sinPh * (0.14f * wWalk + 0.22f * wRun + 0.28f * wSprint + 0.09f * wCrouch * mv) +
            (if (q.emoteKind == 2) sin(et * 1.6f) * 0.22f * wEmote else 0f) +
            (if (wThrow > 0.01f) sin((1f - q.throwAnim) * PI.toFloat()) * -0.26f * wThrow else 0f)
        val hipRoll = cosPh * (0.05f * wWalk + 0.085f * wRun + 0.10f * wSprint) +
            groundRoll * 0.16f * grounded + turnLean * 0.45f
        val hipPitch = -(0.04f * wWalk + 0.10f * wRun + 0.18f * wSprint + 0.19f * wCrouch + 0.12f * wJump) * (1f - wDeath - wSwim) +
            groundPitch * 0.28f * grounded - slot.landSpring * 0.14f +
            (-1.22f + sin(swimT) * 0.06f) * wSwim +
            dPitch * wDeath

        outPose.pelvisY = pelvisY
        outPose.hipYaw = hipYaw
        outPose.hipRoll = hipRoll
        outPose.hipPitch = hipPitch

        // === 2-BONE ANALYTICAL FOOT IK FOR SLOPE-ALIGNED PLACEMENT ===
        val thighLen = 8.8f
        val shinLen = 8.4f
        val strideSpan = (wWalk * 7.6f + wRun * 10.2f + wSprint * 12.6f + wCrouch * mv * 4.8f).coerceAtLeast(0.001f)
        val liftAmp = (wWalk * 4.2f + wRun * 6.4f + wSprint * 7.8f + wCrouch * mv * 2.8f)

        fun solveLeg(
            side: Float,
            legPhase: Float,
            footDy: Float,
            fPitch: Float,
            fRoll: Float,
        ): Triple<Float, Float, Pair<Float, Float>> {
            val s = sin(legPhase)
            val c = cos(legPhase)
            val strideX = s * strideSpan * mv
            val liftPhase = max(0f, c)
            val strideLift = liftPhase * liftAmp * mv
            val plantWeight = (1f - liftPhase * 0.72f * mv) * grounded

            val hipToSole = (pelvisY - 1.5f) - 2.4f
            val targetDy = (hipToSole - footDy - strideLift).coerceIn(4.8f, thighLen + shinLen - 0.08f)
            val reach = hypot(strideX, targetDy).coerceIn(abs(thighLen - shinLen) + 0.4f, thighLen + shinLen - 0.08f)
            val cosKnee = ((thighLen * thighLen + shinLen * shinLen - reach * reach) /
                (2f * thighLen * shinLen)).coerceIn(-1f, 1f)
            val ikKnee = -(PI.toFloat() - acos(cosKnee))
            val baseDir = atan2(strideX, targetDy)
            val cosHip = ((thighLen * thighLen + reach * reach - shinLen * shinLen) /
                (2f * thighLen * reach)).coerceIn(-1f, 1f)
            val ikHip = baseDir + acos(cosHip)
            val ikAnklePitch = -(ikHip + ikKnee) + fPitch * plantWeight - hipPitch * 0.35f
            val ikAnkleRoll = fRoll * plantWeight

            // Blend across Jump / Crouch / Emote stances smoothly
            val jumpHip = if (side < 0f) 0.58f else -0.22f
            val jumpKnee = if (side < 0f) -1.16f else -0.72f
            val jumpAnkle = 0.38f

            val crouchIdleWeight = wCrouch * (1f - mv * 0.45f)
            val crouchHip = 0.90f + strideX * 0.04f
            val crouchKnee = -1.42f
            val crouchAnkle = 0.54f + fPitch * 0.5f

            val emoteWide = if (q.emoteKind == 2) sin(et * 1.6f) * side * 0.14f else 0f
            val emoteHip = 0.08f + emoteWide
            val emoteKnee = -0.18f - abs(emoteWide) * 0.6f
            val emoteAnkle = 0.10f + fPitch * 0.8f

            val swimKick = sin(swimT * 2.1f + if (side < 0f) 0f else PI.toFloat())
            val swimHip = 0.22f + swimKick * 0.34f
            val swimKnee = -0.35f - max(0f, -swimKick) * 0.30f
            val swimAnkle = 0.38f

            val deathHip = (if (side < 0f) 0.18f else 0.06f) * (1f - dEase * 0.65f)
            val deathKnee = -0.45f * sin(dEase * PI.toFloat())
            val deathAnkle = 0.25f * dEase

            val groundWeight = (wIdle + wWalk + wRun + wSprint + wThrow + wCrouch * mv * 0.45f).coerceIn(0f, 1f)
            val hipAng = ikHip * groundWeight +
                crouchHip * crouchIdleWeight +
                jumpHip * wJump +
                emoteHip * wEmote +
                swimHip * wSwim +
                deathHip * wDeath -
                hipPitch * 0.62f * groundWeight +
                slot.landSpring * 0.38f * grounded
            val kneeAng = ikKnee * groundWeight +
                crouchKnee * crouchIdleWeight +
                jumpKnee * wJump +
                emoteKnee * wEmote +
                swimKnee * wSwim +
                deathKnee * wDeath -
                slot.landSpring * 0.72f * grounded
            val anklePitch = ikAnklePitch * groundWeight +
                crouchAnkle * crouchIdleWeight +
                jumpAnkle * wJump +
                emoteAnkle * wEmote +
                swimAnkle * wSwim +
                deathAnkle * wDeath +
                slot.landSpring * 0.34f * grounded

            return Triple(hipAng, kneeAng, anklePitch to ikAnkleRoll)
        }

        val lSolved = solveLeg(-1f, ph, slot.smoothFootL, slot.smoothPitchL, slot.smoothRollL)
        val rSolved = solveLeg(1f, ph + PI.toFloat(), slot.smoothFootR, slot.smoothPitchR, slot.smoothRollR)

        outPose.lHipPitch = lSolved.first
        outPose.lKneePitch = lSolved.second
        outPose.lAnklePitch = lSolved.third.first
        outPose.lAnkleRoll = lSolved.third.second
        outPose.lHipAbduct = -(0.04f + 0.055f * wCrouch + 0.08f * wEmote)

        outPose.rHipPitch = rSolved.first
        outPose.rKneePitch = rSolved.second
        outPose.rAnklePitch = rSolved.third.first
        outPose.rAnkleRoll = rSolved.third.second
        outPose.rHipAbduct = (0.04f + 0.055f * wCrouch + 0.08f * wEmote)

        // === SPINE & CHEST BONES (upper-body aim pitch distribution, counter-twist, sprint/turn lean, hit stagger, skydive, death) ===
        val throwTwist = if (wThrow > 0.01f) cos((1f - q.throwAnim) * PI.toFloat()) * 0.44f * wThrow else 0f
        val aimSpineShare = q.pitch * (1f - wDeath - wSwim - skydiveW)
        val totalSpineYaw = -hipYaw * 1.15f + throwTwist +
            (if (q.emoteKind == 2) -sin(et * 1.6f) * 0.25f * wEmote else 0f)
        val diveW = skydiveW * q.diveBlend.coerceIn(0f, 1f)
        val totalSpinePitch = -(0.08f * wWalk + 0.22f * wRun + 0.32f * wSprint + 0.16f * wCrouch) +
            aimSpineShare * 0.48f +
            0.12f * rec * recScale + flinchPitch - hipPitch * 0.48f * (1f - wDeath) -
            skydiveW * 0.92f - diveW * 0.42f + canopyW * 0.08f +
            (if (q.emoteKind == 0) 0.10f * wEmote else if (q.emoteKind == 1) 0.14f * sin(et * 1.4f) * wEmote else 0f)
        val totalSpineRoll = -hipRoll * 0.72f + turnLean * 0.78f + flinchRoll +
            (if (q.emoteKind == 2) cos(et * 1.6f) * 0.12f * wEmote else 0f)

        outPose.spineYaw = totalSpineYaw * 0.45f
        outPose.spinePitch = totalSpinePitch * 0.42f
        outPose.spineRoll = totalSpineRoll * 0.50f

        outPose.chestYaw = totalSpineYaw * 0.55f
        outPose.chestPitch = totalSpinePitch * 0.58f
        outPose.chestRoll = totalSpineRoll * 0.50f

        // === NECK & HEAD BONE (aim tracking, idle breathing scan, run head bob, skydiving look-down) ===
        val idleScan = sin(worldT * 0.9f + q.id * 2.3f) * 0.09f * wIdle
        val runHeadBob = sin(ph * 2f) * (0.025f * wWalk + 0.048f * wRun + 0.068f * wSprint)
        val emoteHeadYaw = when (q.emoteKind) {
            0 -> -0.06f * wEmote
            1 -> sin(et * 1.4f) * 0.14f * wEmote
            else -> sin(et * 1.6f) * 0.18f * wEmote
        }
        val emoteHeadPitch = when (q.emoteKind) {
            1 -> 0.18f * wEmote
            else -> 0f
        }
        outPose.headYaw = (-(hipYaw + totalSpineYaw) * 0.78f + idleScan + emoteHeadYaw) * (1f - wDeath) +
            dEase * 0.36f * wDeath
        outPose.headPitch = (-(hipPitch + totalSpinePitch) * 0.48f + q.pitch * 0.52f - flinchPitch * 0.5f +
            emoteHeadPitch + runHeadBob + skydiveW * 0.42f) * (1f - wDeath) + 0.38f * wSwim - 0.12f * dEase * wDeath
        outPose.headRoll = -totalSpineRoll * 0.42f

        // === ARMS & ARTICULATED HAND GESTURES (Per-Weapon Posture + 3-Phase Reload + Switch + Throw + Skydive + Emotes + Death) ===
        val weaponId = w.id
        val isPistol = weaponId == 0
        val eqRaw = q.equipAnim.coerceIn(0f, 1f)
        // Smooth weapon switch arc: holster dip -> sweep up -> quick chamber check
        val eqDip = sin(eqRaw * PI.toFloat())
        val eqRaise = if (eqRaw > 0.35f) sin(((eqRaw - 0.35f) / 0.65f) * PI.toFloat()) else 0f
        val pumpSlide = if (weaponId == 2 && q.fireCdMs > 280f) {
            sin(((q.fireCdMs - 280f) / 380f).coerceIn(0f, 1f) * PI.toFloat())
        } else 0f
        val boltCycle = if (weaponId == 4 && q.fireCdMs > 420f) {
            sin(((q.fireCdMs - 420f) / 560f).coerceIn(0f, 1f) * PI.toFloat())
        } else 0f

        val aimPitch = q.pitch * 0.76f + rec * 0.18f * recScale - (hipPitch + totalSpinePitch) * 0.74f
        val weaponRunBob = sinPh * (0.045f * wWalk + 0.095f * wRun + 0.135f * wSprint)
        outPose.backpackBob = abs(sinPh) * (0.05f * wWalk + 0.09f * wRun + 0.14f * wSprint)

        // Weapon-specific shoulder tuck & elbow bracing
        val wRPitchBias = when (weaponId) {
            0 -> -0.30f; 1 -> -0.36f; 2 -> -0.33f; 3 -> -0.34f; else -> -0.29f
        }
        val wRYawBias = when (weaponId) {
            0 -> 0.54f; 1 -> 0.64f; 2 -> 0.56f; 3 -> 0.58f; else -> 0.62f
        }
        val wRElbowBias = when (weaponId) {
            0 -> 0.48f; 1 -> 0.62f; 2 -> 0.52f; 3 -> 0.54f; else -> 0.58f
        }

        val combRShoulderPitch = aimPitch + weaponRunBob + wRPitchBias - reloadMagDrop * 0.22f - eqDip * 0.62f + boltCycle * 0.12f
        val combRShoulderYaw = wRYawBias + reloadMagDrop * 0.20f - eqDip * 0.28f
        val combRElbowPitch = wRElbowBias + rec * 0.22f * recScale + eqDip * 0.42f + boltCycle * 0.24f
        val combRElbowYaw = -0.24f - boltCycle * 0.16f

        // Per-weapon support hand placement (Weaver cup / SMG C-clamp / Shotgun pump / Rifle grip / Sniper brace)
        val combLShoulderPitch: Float
        val combLShoulderYaw: Float
        val combLElbowPitch: Float
        val combLElbowYaw: Float
        when (weaponId) {
            0 -> { // P18C Pistol: tight Weaver two-hand cup
                combLShoulderPitch = aimPitch + weaponRunBob - 0.36f - reloadMagDrop * 0.88f + reloadRack * 0.28f - eqDip * 0.44f
                combLShoulderYaw = -0.84f - reloadMagDrop * 0.28f + eqDip * 0.22f
                combLElbowPitch = 0.62f + reloadMagDrop * 0.68f - reloadRack * 0.24f + eqDip * 0.28f
                combLElbowYaw = 0.28f
            }
            1 -> { // MP5 SMG: compact high-ready C-clamp
                combLShoulderPitch = aimPitch + weaponRunBob - 0.34f - reloadMagDrop * 0.82f + reloadRack * 0.24f - eqDip * 0.40f
                combLShoulderYaw = -0.74f - reloadMagDrop * 0.24f + eqDip * 0.18f
                combLElbowPitch = 0.62f + reloadMagDrop * 0.64f - reloadRack * 0.18f + eqDip * 0.26f
                combLElbowYaw = 0.24f
            }
            2 -> { // M870 Shotgun: extended forend pump rack
                combLShoulderPitch = aimPitch + weaponRunBob - 0.26f - reloadMagDrop * 0.72f + pumpSlide * 0.16f - eqDip * 0.38f
                combLShoulderYaw = -0.58f - reloadMagDrop * 0.22f - pumpSlide * 0.18f + eqDip * 0.18f
                combLElbowPitch = 0.42f + reloadMagDrop * 0.56f - pumpSlide * 0.22f + eqDip * 0.24f
                combLElbowYaw = 0.18f + pumpSlide * 0.18f
            }
            4 -> { // AWM Sniper: steady braced cheek-weld foregrip
                combLShoulderPitch = aimPitch + weaponRunBob - 0.24f - reloadMagDrop * 0.78f + reloadRack * 0.22f - eqDip * 0.42f
                combLShoulderYaw = -0.60f - reloadMagDrop * 0.24f + eqDip * 0.20f
                combLElbowPitch = 0.46f + reloadMagDrop * 0.58f + eqDip * 0.26f
                combLElbowYaw = 0.16f
            }
            else -> { // AK-M Rifle: balanced mid-handguard grip + charging-handle rack
                combLShoulderPitch = aimPitch + weaponRunBob - 0.28f - reloadMagDrop * 0.82f + reloadRack * 0.24f - eqDip * 0.38f
                combLShoulderYaw = -0.66f - reloadMagDrop * 0.26f + eqDip * 0.18f
                combLElbowPitch = 0.50f + reloadMagDrop * 0.62f - reloadRack * 0.16f + eqDip * 0.24f
                combLElbowYaw = 0.20f
            }
        }

        // Expressive Emote arm + hand clips
        val emoteRShoulderPitch: Float
        val emoteRShoulderYaw: Float
        val emoteRShoulderRoll: Float
        val emoteRElbowPitch: Float
        val emoteLShoulderPitch: Float
        val emoteLShoulderYaw: Float
        val emoteLShoulderRoll: Float
        val emoteLElbowPitch: Float

        val emoteRWristPitch: Float
        val emoteRWristRoll: Float
        val emoteRWristYaw: Float
        val emoteRFingerCurl: Float
        val emoteRTriggerCurl: Float
        val emoteRThumbSpread: Float

        val emoteLWristPitch: Float
        val emoteLWristRoll: Float
        val emoteLWristYaw: Float
        val emoteLFingerCurl: Float
        val emoteLIndexCurl: Float
        val emoteLThumbSpread: Float

        when (q.emoteKind) {
            0 -> { // Tactical knife-hand salute (crisp open palm tilted neatly to temple)
                val snap = sin(min(slot.stateTime * 3.8f, PI.toFloat() * 0.5f))
                emoteRShoulderPitch = 0.46f * snap
                emoteRShoulderYaw = 0.38f * snap
                emoteRShoulderRoll = -0.26f * snap
                emoteRElbowPitch = 1.62f * snap
                emoteLShoulderPitch = -1.22f
                emoteLShoulderYaw = -0.14f
                emoteLShoulderRoll = -0.16f
                emoteLElbowPitch = 0.26f

                emoteRWristPitch = -0.18f * snap
                emoteRWristRoll = -0.38f * snap
                emoteRWristYaw = 0.16f * snap
                emoteRFingerCurl = 0.06f
                emoteRTriggerCurl = 0.05f
                emoteRThumbSpread = 0.10f

                emoteLWristPitch = 0f
                emoteLWristRoll = 0.12f
                emoteLWristYaw = 0f
                emoteLFingerCurl = 0.52f
                emoteLIndexCurl = 0.48f
                emoteLThumbSpread = 0.20f
            }
            1 -> { // Victory double clenched-fist pump / cheer
                val pump = sin(et * 2.1f) * 0.34f
                emoteRShoulderPitch = 1.05f + pump
                emoteRShoulderYaw = -0.25f
                emoteRShoulderRoll = 0.38f
                emoteRElbowPitch = 0.62f - pump * 0.4f
                emoteLShoulderPitch = 1.05f - pump
                emoteLShoulderYaw = 0.25f
                emoteLShoulderRoll = -0.38f
                emoteLElbowPitch = 0.62f + pump * 0.4f

                emoteRWristPitch = 0.08f
                emoteRWristRoll = -0.42f
                emoteRWristYaw = 0.18f
                emoteRFingerCurl = 1.38f
                emoteRTriggerCurl = 1.38f
                emoteRThumbSpread = 0.56f

                emoteLWristPitch = 0.08f
                emoteLWristRoll = 0.42f
                emoteLWristYaw = -0.18f
                emoteLFingerCurl = 1.38f
                emoteLIndexCurl = 1.38f
                emoteLThumbSpread = 0.56f
            }
            else -> { // Shadowbox / tactical warmup wave & fist jab
                val jab = sin(et * 2.4f)
                val rOpen = max(0f, -jab)
                val lOpen = max(0f, jab)
                emoteRShoulderPitch = 0.24f + max(0f, jab) * 0.58f
                emoteRShoulderYaw = 0.18f - max(0f, jab) * 0.22f
                emoteRShoulderRoll = 0.12f
                emoteRElbowPitch = 0.96f - max(0f, jab) * 0.78f
                emoteLShoulderPitch = 0.24f + max(0f, -jab) * 0.58f
                emoteLShoulderYaw = -0.18f + max(0f, -jab) * 0.22f
                emoteLShoulderRoll = -0.12f
                emoteLElbowPitch = 0.96f - max(0f, -jab) * 0.78f

                emoteRWristPitch = rOpen * 0.25f
                emoteRWristRoll = -0.25f
                emoteRWristYaw = 0f
                emoteRFingerCurl = 1.28f - rOpen * 0.95f
                emoteRTriggerCurl = 1.28f - rOpen * 1.02f
                emoteRThumbSpread = 0.48f - rOpen * 0.22f

                emoteLWristPitch = lOpen * 0.25f
                emoteLWristRoll = 0.25f
                emoteLWristYaw = 0f
                emoteLFingerCurl = 1.28f - lOpen * 0.95f
                emoteLIndexCurl = 1.28f - lOpen * 1.02f
                emoteLThumbSpread = 0.48f - lOpen * 0.22f
            }
        }

        // Grenade throw arc (wind-up -> overhand whip -> follow-through)
        val thT = (1f - q.throwAnim).coerceIn(0f, 1f)
        val thWind = if (thT < 0.42f) thT / 0.42f else max(0f, 1f - (thT - 0.42f) / 0.25f)
        val thWhip = if (thT > 0.35f) ((thT - 0.35f) / 0.65f).coerceIn(0f, 1f) else 0f
        val throwRShoulderPitch = 0.85f * thWind - 0.45f * sin(thWhip * PI.toFloat())
        val throwRShoulderYaw = -0.58f * thWind + 0.42f * thWhip
        val throwRShoulderRoll = -0.35f * thWind
        val throwRElbowPitch = 1.25f * thWind + 0.22f * thWhip
        val throwLShoulderPitch = 0.18f * thWind - 0.30f * thWhip
        val throwLShoulderYaw = 0.36f
        val throwLElbowPitch = 0.68f

        // Breaststroke swimming arm sweep
        val stroke = sin(swimT)
        val strokeOut = max(0f, cos(swimT))
        val swimRShoulderPitch = 0.15f + stroke * 0.55f
        val swimRShoulderYaw = -0.38f + strokeOut * 0.88f
        val swimRElbowPitch = 0.42f + (1f - strokeOut) * 0.36f
        val swimLShoulderPitch = swimRShoulderPitch
        val swimLShoulderYaw = -swimRShoulderYaw
        val swimLElbowPitch = swimRElbowPitch

        // Slumped death collapse arm angles
        val deathRShoulderPitch = -1.18f + dEase * 0.42f
        val deathRShoulderYaw = -0.45f * dEase
        val deathRShoulderRoll = 0.38f * dEase
        val deathRElbowPitch = 0.25f * dEase
        val deathLShoulderPitch = -1.12f + dEase * 0.36f
        val deathLShoulderYaw = 0.42f * dEase
        val deathLShoulderRoll = -0.34f * dEase
        val deathLElbowPitch = 0.22f * dEase

        // Skydiving spread-eagle arms & upright parachute riser-grip arms
        val airArmW = (skydiveW + canopyW).coerceIn(0f, 1f)
        val skydiveArmPitch = -0.18f - diveW * 0.96f + sin(worldT * (7.5f + diveW * 6.5f) + q.id) * (0.06f + diveW * 0.04f)
        val skydiveArmYaw = -0.88f + diveW * 0.52f
        val skydiveElbow = 0.58f - diveW * 0.36f
        val canopyArmPitch = 0.96f
        val canopyArmYaw = -0.22f
        val canopyElbow = 0.36f

        val combW = (1f - wEmote - wThrow - wSwim - wDeath - airArmW).coerceIn(0f, 1f)
        outPose.weaponYawOffset = 0.14f - eqDip * 0.28f + eqRaise * 0.08f
        outPose.weaponPitchOffset = -0.04f + rec * 0.12f * recScale - eqDip * 0.44f + eqRaise * 0.12f
        outPose.weaponDropY = -eqDip * 2.5f + reloadMagDrop * 0.35f
        weaponMountOffset(weaponId, tmpMount)
        outPose.weaponMountX = tmpMount[0]
        outPose.weaponMountY = tmpMount[1]
        outPose.weaponMountZ = tmpMount[2]
        outPose.equipBlend = eqDip
        outPose.showWeaponInRightHand = wEmote < 0.35f && wThrow < 0.35f && wSwim < 0.35f && wDeath < 0.30f && airArmW < 0.35f

        val rShPitchFinal = combRShoulderPitch * combW + emoteRShoulderPitch * wEmote +
            throwRShoulderPitch * wThrow + swimRShoulderPitch * wSwim + deathRShoulderPitch * wDeath +
            skydiveArmPitch * skydiveW + canopyArmPitch * canopyW -
            (wRun * 0.06f + wSprint * 0.14f) * locoBlend
        val rShYawFinal = combRShoulderYaw * combW + emoteRShoulderYaw * wEmote +
            throwRShoulderYaw * wThrow + swimRShoulderYaw * wSwim + deathRShoulderYaw * wDeath +
            skydiveArmYaw * skydiveW + canopyArmYaw * canopyW
        val rShRollFinal = emoteRShoulderRoll * wEmote + throwRShoulderRoll * wThrow + deathRShoulderRoll * wDeath
        val rElbPitchFinal = combRElbowPitch * combW + emoteRElbowPitch * wEmote +
            throwRElbowPitch * wThrow + swimRElbowPitch * wSwim + deathRElbowPitch * wDeath +
            skydiveElbow * skydiveW + canopyElbow * canopyW
        val rElbYawFinal = combRElbowYaw * combW

        outPose.rShoulderPitch = rShPitchFinal
        outPose.rShoulderYaw = rShYawFinal
        outPose.rShoulderRoll = rShRollFinal
        outPose.rElbowPitch = rElbPitchFinal
        outPose.rElbowYaw = rElbYawFinal

        // Solve exact 2-bone left-arm IK onto the active weapon's support grip / magazine well / charging handle
        var ikLShYaw = combLShoulderYaw
        var ikLShPitch = combLShoulderPitch
        var ikLElbYaw = combLElbowYaw
        var ikLElbPitch = combLElbowPitch
        if (outPose.showWeaponInRightHand && combW > 0.05f) {
            weaponSupportGripLocal(weaponId, pumpSlide, reloadMagDrop, reloadRack, tmpGripLocal)
            transformWeaponPointToChest(
                rShoulderX = 0.6f - outPose.recoilBack * 0.45f,
                rShoulderY = 4.8f,
                rShoulderZ = 7.6f,
                rShYaw = rShYawFinal,
                rShRoll = rShRollFinal,
                rShPitch = rShPitchFinal,
                rElbYaw = rElbYawFinal,
                rElbPitch = rElbPitchFinal,
                wOffX = outPose.weaponMountX - outPose.recoilBack * 0.55f,
                wOffY = outPose.weaponMountY + outPose.weaponDropY,
                wOffZ = outPose.weaponMountZ,
                wYaw = outPose.weaponYawOffset,
                wPitch = outPose.weaponPitchOffset + q.recoilAnim * 0.08f,
                wRoll = outPose.reloadCurve * 0.48f + outPose.recoilRoll,
                localF = tmpGripLocal[0],
                localY = tmpGripLocal[1],
                localR = tmpGripLocal[2],
                outChest = tmpSupportPos,
            )
            solveLeftArmIk(
                shX = 0.8f, shY = 4.8f, shZ = -7.6f,
                tgtX = tmpSupportPos[0], tgtY = tmpSupportPos[1], tgtZ = tmpSupportPos[2],
                l1 = 8.2f, l2 = 9.0f,
                outAngles = tmpIkAngles,
                outElbow = tmpElbowPos,
            )
            val ikBlend = (1f - eqDip * 0.85f).coerceIn(0.15f, 1f)
            ikLShYaw += (tmpIkAngles[0] - ikLShYaw) * ikBlend
            ikLShPitch += (tmpIkAngles[1] - ikLShPitch) * ikBlend
            ikLElbYaw += (tmpIkAngles[2] - ikLElbYaw) * ikBlend
            ikLElbPitch += (tmpIkAngles[3] - ikLElbPitch) * ikBlend
        }

        outPose.lShoulderPitch = ikLShPitch * combW + emoteLShoulderPitch * wEmote +
            throwLShoulderPitch * wThrow + swimLShoulderPitch * wSwim + deathLShoulderPitch * wDeath +
            skydiveArmPitch * skydiveW + canopyArmPitch * canopyW
        outPose.lShoulderYaw = ikLShYaw * combW + emoteLShoulderYaw * wEmote +
            throwLShoulderYaw * wThrow + swimLShoulderYaw * wSwim + deathLShoulderYaw * wDeath -
            skydiveArmYaw * skydiveW - canopyArmYaw * canopyW
        outPose.lShoulderRoll = emoteLShoulderRoll * wEmote + deathLShoulderRoll * wDeath
        outPose.lElbowPitch = ikLElbPitch * combW + emoteLElbowPitch * wEmote +
            throwLElbowPitch * wThrow + swimLElbowPitch * wSwim + deathLElbowPitch * wDeath +
            skydiveElbow * skydiveW + canopyElbow * canopyW
        outPose.lElbowYaw = ikLElbYaw * combW

        // Combat wrist & finger articulation blended smoothly into emote hand gestures
        val combRWristPitch = 0.04f - eqDip * 0.28f + rec * 0.16f * recScale
        val combRWristRoll = 0.10f + outPose.recoilRoll
        val combRWristYaw = 0.06f
        val combRFingerCurl = 1.08f
        val combRTriggerCurl = (0.24f + rec * 0.80f).coerceIn(0.18f, 1.25f)
        val combRThumbSpread = 0.34f

        val combLWristPitch = 0.08f + reloadMagDrop * 0.28f - reloadRack * 0.18f
        val combLWristRoll = if (isPistol) -0.45f else -0.82f
        val combLWristYaw = 0.14f
        val combLFingerCurl = ((if (isPistol) 0.88f else 0.76f) - reloadMagDrop * 0.34f).coerceIn(0.25f, 1.25f)
        val combLIndexCurl = (combLFingerCurl - 0.10f).coerceIn(0.20f, 1.25f)
        val combLThumbSpread = 0.36f + reloadMagDrop * 0.16f

        val restWristBlend = (1f - wEmote).coerceIn(0f, 1f)
        outPose.rWristPitch = combRWristPitch * restWristBlend + emoteRWristPitch * wEmote
        outPose.rWristRoll = combRWristRoll * restWristBlend + emoteRWristRoll * wEmote
        outPose.rWristYaw = combRWristYaw * restWristBlend + emoteRWristYaw * wEmote
        outPose.rFingerCurl = combRFingerCurl * restWristBlend + emoteRFingerCurl * wEmote
        outPose.rTriggerCurl = combRTriggerCurl * restWristBlend + emoteRTriggerCurl * wEmote
        outPose.rThumbSpread = combRThumbSpread * restWristBlend + emoteRThumbSpread * wEmote

        outPose.lWristPitch = combLWristPitch * restWristBlend + emoteLWristPitch * wEmote
        outPose.lWristRoll = combLWristRoll * restWristBlend + emoteLWristRoll * wEmote
        outPose.lWristYaw = combLWristYaw * restWristBlend + emoteLWristYaw * wEmote
        outPose.lFingerCurl = combLFingerCurl * restWristBlend + emoteLFingerCurl * wEmote
        outPose.lIndexCurl = combLIndexCurl * restWristBlend + emoteLIndexCurl * wEmote
        outPose.lThumbSpread = combLThumbSpread * restWristBlend + emoteLThumbSpread * wEmote

        // === EVALUATE 14-BONE DUAL-QUATERNION HIERARCHY ===
        outSkel.evalBone(SkeletonBones.PELVIS, -1, 0f, outPose.pelvisY, 0f, outPose.hipYaw, outPose.hipRoll, outPose.hipPitch)
        outSkel.evalBone(SkeletonBones.SPINE, SkeletonBones.PELVIS, 0f, 1.6f, 0f, outPose.spineYaw, outPose.spineRoll, outPose.spinePitch)
        outSkel.evalBone(SkeletonBones.CHEST, SkeletonBones.SPINE, 0f, 5.8f, 0f, outPose.chestYaw, outPose.chestRoll, outPose.chestPitch)
        outSkel.evalBone(SkeletonBones.HEAD, SkeletonBones.CHEST, 0.2f, 6.8f, 0f, outPose.headYaw, outPose.headRoll, outPose.headPitch)

        outSkel.evalBone(SkeletonBones.L_THIGH, SkeletonBones.PELVIS, 0f, -1.5f, -4.0f, 0f, outPose.lHipAbduct, outPose.lHipPitch)
        outSkel.evalBone(SkeletonBones.L_SHIN, SkeletonBones.L_THIGH, 0f, -8.8f, 0f, 0f, 0f, outPose.lKneePitch)
        outSkel.evalBone(SkeletonBones.L_FOOT, SkeletonBones.L_SHIN, 0f, -8.4f, 0f, 0f, outPose.lAnkleRoll, outPose.lAnklePitch)

        outSkel.evalBone(SkeletonBones.R_THIGH, SkeletonBones.PELVIS, 0f, -1.5f, 4.0f, 0f, outPose.rHipAbduct, outPose.rHipPitch)
        outSkel.evalBone(SkeletonBones.R_SHIN, SkeletonBones.R_THIGH, 0f, -8.8f, 0f, 0f, 0f, outPose.rKneePitch)
        outSkel.evalBone(SkeletonBones.R_FOOT, SkeletonBones.R_SHIN, 0f, -8.4f, 0f, 0f, outPose.rAnkleRoll, outPose.rAnklePitch)

        outSkel.evalBone(SkeletonBones.L_UPPER_ARM, SkeletonBones.CHEST, 0.8f, 4.8f, -7.6f, outPose.lShoulderYaw, outPose.lShoulderRoll, outPose.lShoulderPitch)
        outSkel.evalBone(SkeletonBones.L_FOREARM, SkeletonBones.L_UPPER_ARM, 8.2f, 0f, 0f, outPose.lElbowYaw, 0f, outPose.lElbowPitch)

        outSkel.evalBone(SkeletonBones.R_UPPER_ARM, SkeletonBones.CHEST, 0.6f, 4.8f, 7.6f, outPose.rShoulderYaw, outPose.rShoulderRoll, outPose.rShoulderPitch)
        outSkel.evalBone(SkeletonBones.R_FOREARM, SkeletonBones.R_UPPER_ARM, 7.0f, 0f, 0f, outPose.rElbowYaw, 0f, outPose.rElbowPitch)

        outSkel.enforceHemisphereConsistency()
    }
}
