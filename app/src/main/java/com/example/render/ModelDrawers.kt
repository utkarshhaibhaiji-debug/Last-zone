package com.example.render

import com.example.game.Combatant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal class GpuMesh(val vbo: Int, val vertexCount: Int)

internal interface SceneDrawOps {
    fun draw(
        mesh: GpuMesh,
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        ry: Float,
        col: FloatArray,
        alpha: Float,
        textureId: Int,
        texMix: Float,
        spec: Float,
    )

    fun drawLocal(
        mesh: GpuMesh,
        ox: Float, oz: Float, ang: Float,
        f: Float, r: Float, y: Float,
        sx: Float, sy: Float, sz: Float,
        col: FloatArray,
        alpha: Float,
        textureId: Int,
        texMix: Float,
        spec: Float,
    )
}

/**
 * Hierarchical skeletal soldier animator & per-weapon 3D models shared across
 * third-person combatants, first-person viewmodel, and ground weapon pickups.
 */
internal object ModelDrawers {
    private val cWhite = floatArrayOf(1f, 1f, 1f)
    private val cShadow = floatArrayOf(0.05f, 0.08f, 0.06f)
    private val cSkin = floatArrayOf(0.86f, 0.68f, 0.52f)
    private val cSkinDark = floatArrayOf(0.72f, 0.54f, 0.40f)
    private val cHair = floatArrayOf(0.14f, 0.11f, 0.09f)
    private val cBoot = floatArrayOf(0.11f, 0.10f, 0.10f)
    private val cBootSole = floatArrayOf(0.07f, 0.07f, 0.08f)
    private val cPants = floatArrayOf(0.20f, 0.23f, 0.22f)
    private val cBelt = floatArrayOf(0.15f, 0.13f, 0.10f)
    private val cVest = floatArrayOf(0.22f, 0.25f, 0.20f)
    private val cVestPouch = floatArrayOf(0.28f, 0.30f, 0.22f)
    private val cPack = floatArrayOf(0.32f, 0.26f, 0.18f)
    private val cPackDark = floatArrayOf(0.24f, 0.19f, 0.13f)
    private val cBedroll = floatArrayOf(0.24f, 0.34f, 0.26f)
    private val cGlove = floatArrayOf(0.13f, 0.14f, 0.15f)
    private val cKneePad = floatArrayOf(0.12f, 0.13f, 0.14f)
    private val cVisor = floatArrayOf(0.14f, 0.28f, 0.42f)
    private val cHelmetT3 = floatArrayOf(0.15f, 0.16f, 0.18f)
    private val cHelmetT2 = floatArrayOf(0.28f, 0.33f, 0.24f)

    // Weapon materials
    private val cGunBlack = floatArrayOf(0.12f, 0.13f, 0.15f)
    private val cGunSteel = floatArrayOf(0.34f, 0.37f, 0.42f)
    private val cGunChrome = floatArrayOf(0.80f, 0.84f, 0.88f)
    private val cGunWood = floatArrayOf(0.46f, 0.26f, 0.12f)
    private val cGunWoodDark = floatArrayOf(0.32f, 0.17f, 0.08f)
    private val cBakelite = floatArrayOf(0.58f, 0.24f, 0.10f)
    private val cAwmGreen = floatArrayOf(0.26f, 0.36f, 0.22f)
    private val cScopeGlass = floatArrayOf(0.20f, 0.56f, 0.78f)
    private val cBrass = floatArrayOf(0.88f, 0.70f, 0.24f)
    private val cMuzzleA = floatArrayOf(1.00f, 0.88f, 0.34f)
    private val cMuzzleB = floatArrayOf(1.00f, 0.52f, 0.14f)

    // Calibrated PBR material presets for skeletal character & weapon parts
    private val matFabric = PbrMat(metal = 0.0f, rough = 0.88f, coat = 0.0f, texMix = 0.48f)
    private val matFabricSolid = PbrMat(metal = 0.0f, rough = 0.86f, coat = 0.0f, texMix = 0.14f)
    private val matSkin = PbrMat(metal = 0.0f, rough = 0.68f, coat = 0.04f, texMix = 0.05f)
    private val matLeather = PbrMat(metal = 0.0f, rough = 0.54f, coat = 0.12f, texMix = 0.12f)
    private val matVestPlate = PbrMat(metal = 0.12f, rough = 0.66f, coat = 0.0f, texMix = 0.28f)
    private val matHelmet = PbrMat(metal = 0.18f, rough = 0.40f, coat = 0.25f, texMix = 0.10f)
    private val matVisor = PbrMat(metal = 0.35f, rough = 0.06f, coat = 0.95f, texMix = 0.0f)
    private val matGunBlack = PbrMat(metal = 0.62f, rough = 0.38f, coat = 0.10f, texMix = 0.08f)
    private val matGunSteel = PbrMat(metal = 0.88f, rough = 0.26f, coat = 0.05f, texMix = 0.22f)
    private val matGunChrome = PbrMat(metal = 0.96f, rough = 0.12f, coat = 0.20f, texMix = 0.04f)
    private val matGunWood = PbrMat(metal = 0.0f, rough = 0.64f, coat = 0.12f, texMix = 0.48f)
    private val matFlash = PbrMat(metal = 0.0f, rough = 0.10f, coat = 0.0f, texMix = 0.0f)
    private val matHitFlash = PbrMat(metal = 0.0f, rough = 0.30f, coat = 0.0f, texMix = 0.0f)

    /**
     * Renders a fully articulated hierarchical skeletal combatant using BoneRig:
     * Root -> Pelvis -> (L/R Hip -> Knee -> Ankle -> Boot) + (Spine -> Vest/Pack -> Head/Helmet + R/L Shoulder -> Elbow -> Hand -> Weapon).
     */
    fun drawCombatantSkeleton(
        ops: SceneDrawOps,
        rig: BoneRig,
        meshBox: GpuMesh,
        meshCylC: GpuMesh,
        meshCylBase: GpuMesh,
        tex: ProceduralTextures,
        q: Combatant,
        worldT: Float,
        groundPitch: Float = 0f,
        footOffsetL: Float = 0f,
        footOffsetR: Float = 0f,
    ) {
        val fl = q.hitFlash > 0f
        val mv = q.moveBlend.coerceIn(0f, 1f)
        val air = q.airBlend.coerceIn(0f, 1f)
        val crouch = if (q.crouch) 1f else 0f
        val rec = q.recoilAnim.coerceIn(0f, 1f)
        val ph = q.stepPhase
        val sinPh = sin(ph)
        val cosPh = cos(ph)

        // Subtle idle breathing phase offset per combatant so squads don't breathe in unison
        val breath = sin(worldT * 2.5f + q.id * 1.7f)
        val breathScale = 1f + breath * 0.025f * (1f - mv * 0.5f)

        // Reload animation progress (0..1 bell curve driving left-hand mag swap & rifle tilt)
        val w = q.currentWeapon()
        val reloading = q.reloadMsLeft > 0f
        val reloadT = if (reloading) (1f - (q.reloadMsLeft / max(1f, w.reloadMs))).coerceIn(0f, 1f) else 0f
        val reloadCurve = if (reloading) sin(reloadT * PI.toFloat()) else 0f

        // Hit flinch impulse
        val flinch = if (fl) 0.16f else 0f

        // Ground contact shadow (shrinks subtly while jumping)
        val shRad = max(6.5f, 13.8f - q.py * 0.12f)
        ops.draw(meshCylBase, q.x, q.py + 0.45f, q.y, shRad, 0.6f, shRad, 0f, cShadow, 0.46f, tex.stucco, 0f, 0f)

        fun drawPart(
            mesh: GpuMesh,
            ox: Float, oy: Float, oz: Float,
            sx: Float, sy: Float, sz: Float,
            col: FloatArray, tx: Int, mat: PbrMat,
        ) {
            rig.draw(
                mesh, ox, oy, oz, sx, sy, sz,
                if (fl) cWhite else col,
                tx,
                if (fl) matHitFlash else mat,
            )
        }

        // === ROOT JOINT (world position + character heading) ===
        rig.resetRoot(q.x, q.py, q.y, q.ang)

        // === PELVIS BONE (center of mass bob, crouch drop, jump lift, slope counter-drop, hip twist & sway) ===
        val clampedFootL = footOffsetL.coerceIn(-6.5f, 6.5f)
        val clampedFootR = footOffsetR.coerceIn(-6.5f, 6.5f)
        val slopeDrop = max(0f, -min(clampedFootL, clampedFootR)) * 0.55f * (1f - air)
        val strideBob = abs(sinPh) * 1.85f * mv * (1f - air)
        val crouchDrop = crouch * 4.8f
        val pelvisY = 20.6f + strideBob - crouchDrop - slopeDrop + breath * 0.25f * (1f - mv)
        val hipYaw = -sinPh * 0.16f * mv
        val hipRoll = cosPh * 0.06f * mv
        val hipPitch = -0.06f * mv - 0.18f * crouch - 0.12f * air + groundPitch * 0.28f * (1f - air)

        rig.push()
        rig.translate(0f, pelvisY, 0f)
        rig.rotateY(hipYaw)
        rig.rotateX(hipRoll)
        rig.rotateZ(hipPitch)

        // Pelvis mesh + tactical utility belt + buckle + side pouches + pistol holster
        drawPart(meshBox, 0f, 0f, 0f, 9.2f, 4.2f, 12.8f, cPants, tex.camo, matFabric)
        drawPart(meshBox, 0.2f, 0.7f, 0f, 10.1f, 2.1f, 13.8f, cBelt, tex.stucco, matLeather)
        drawPart(meshBox, 5.1f, 0.7f, 0f, 1.3f, 2.3f, 3.0f, cGunSteel, tex.brushedMetal, matGunSteel)
        drawPart(meshBox, 0f, 0.2f, -7.2f, 4.0f, 3.4f, 2.4f, cVestPouch, tex.camo, matFabric)
        drawPart(meshBox, 0f, -0.4f, 7.2f, 3.6f, 4.2f, 2.2f, cGunBlack, tex.stucco, matLeather)

        // === LEFT & RIGHT LEG BONE CHAINS (2-bone Law-of-Cosines IK planted on sloped terrain!) ===
        fun drawLeg(side: Float, legPhase: Float, footGroundDy: Float) {
            val s = sin(legPhase)
            val c = cos(legPhase)
            val thighLen = 8.8f
            val shinLen = 8.4f

            // Grounded 2-bone analytical IK foot target relative to hip joint
            val strideX = s * (8.4f * mv)
            val strideLift = max(0f, c) * (4.6f * mv)
            val hipToGround = (pelvisY - 1.5f) - 2.4f // boot sole rests 2.4 below ankle
            val targetDy = (hipToGround - footGroundDy - strideLift).coerceIn(5.2f, thighLen + shinLen - 0.08f)
            val reach = hypot(strideX, targetDy).coerceIn(abs(thighLen - shinLen) + 0.4f, thighLen + shinLen - 0.08f)
            val cosKnee = ((thighLen * thighLen + shinLen * shinLen - reach * reach) /
                (2f * thighLen * shinLen)).coerceIn(-1f, 1f)
            val ikKnee = -(PI.toFloat() - acos(cosKnee))
            val baseDir = atan2(strideX, targetDy)
            val cosHip = ((thighLen * thighLen + reach * reach - shinLen * shinLen) /
                (2f * thighLen * reach)).coerceIn(-1f, 1f)
            val ikHip = baseDir + acos(cosHip)
            val ikAnkle = -(ikHip + ikKnee) + groundPitch * (1f - max(0f, c) * 0.65f * mv)

            val jumpHip = (if (side < 0f) 0.58f else -0.18f) * air
            val jumpKnee = (if (side < 0f) -1.15f else -0.68f) * air
            val jumpAnkle = 0.38f * air

            val crouchBlend = crouch * (1f - mv * 0.35f) * (1f - air)
            val crouchHip = 0.88f * crouchBlend
            val crouchKnee = -1.42f * crouchBlend
            val crouchAnkle = 0.56f * crouchBlend

            val hipAng = ikHip * (1f - air) * (1f - crouchBlend) + crouchHip + jumpHip - hipPitch * 0.65f
            val kneeAng = ikKnee * (1f - air) * (1f - crouchBlend) + crouchKnee + jumpKnee
            val ankleAng = ikAnkle * (1f - air) * (1f - crouchBlend) + crouchAnkle + jumpAnkle

            rig.push()
            rig.translate(0f, -1.5f, side * 4.0f)
            // Slight natural toe-out hip abduction
            rig.rotateX(-side * (0.04f + 0.05f * crouch))
            rig.rotateZ(hipAng)

            // Hip joint ball + tapered thigh cylinder
            drawPart(meshCylC, 0f, -thighLen * 0.5f, 0f, 5.8f, thighLen + 0.8f, 5.4f, cPants, tex.camo, matFabric)
            // Outer thigh drop-leg pouch on right leg
            if (side > 0f) {
                drawPart(meshBox, 0.2f, -thighLen * 0.45f, 3.0f, 3.4f, 4.0f, 1.4f, cVestPouch, tex.camo, matFabric)
            }

            // Knee Joint (rotates backward relative to thigh!)
            rig.translate(0f, -thighLen, 0f)
            rig.rotateZ(kneeAng)
            // Hard-shell tactical knee pad anchored right on the knee joint
            drawPart(meshBox, 2.5f, 0.2f, 0f, 2.2f, 3.4f, 3.6f, cKneePad, tex.stucco, matLeather)
            // Shin cylinder
            drawPart(meshCylC, 0f, -shinLen * 0.5f, 0f, 4.8f, shinLen + 0.6f, 4.6f, cPants, tex.camo, matFabric)

            // Ankle Joint -> Combat boot (sole rests flush on sloped terrain!)
            rig.translate(0f, -shinLen, 0f)
            rig.rotateZ(ankleAng)
            drawPart(meshBox, 0.8f, -0.7f, 0f, 4.8f, 2.4f, 3.6f, cBoot, tex.stucco, matLeather)
            drawPart(meshBox, 2.2f, -1.3f, 0f, 4.6f, 1.6f, 3.5f, cBoot, tex.stucco, matLeather)
            drawPart(meshBox, 1.5f, -2.0f, 0f, 6.4f, 0.8f, 3.8f, cBootSole, tex.asphalt, matFabricSolid)
            rig.pop()
        }

        drawLeg(side = -1f, legPhase = ph, footGroundDy = clampedFootL)
        drawLeg(side = 1f, legPhase = ph + PI.toFloat(), footGroundDy = clampedFootR)

        // === SPINE / TORSO BONE (counter-twists against hips, leans into run, recoils & flinches!) ===
        val spineYaw = -hipYaw * 1.15f // stabilizes weapon & chest toward aim direction!
        val spinePitch = -0.14f * mv - 0.16f * crouch + 0.12f * rec + flinch - hipPitch * 0.5f
        val spineRoll = -hipRoll * 0.75f

        rig.push()
        rig.translate(0f, 1.6f, 0f)
        rig.rotateY(spineYaw)
        rig.rotateX(spineRoll)
        rig.rotateZ(spinePitch)

        // Athletic torso + shirt/jacket (subtle breathing scale!)
        drawPart(meshBox, 0f, 6.2f, 0f, 9.6f * breathScale, 12.2f, 14.0f * breathScale, q.bodyColor, tex.camo, matFabric)
        // Plate carrier tactical vest & magazine pouches
        val hasVest = q.vestTier > 0 || q.armor > 1f
        if (hasVest) {
            drawPart(meshBox, 0.5f, 6.4f, 0f, 10.9f * breathScale, 10.0f, 12.8f, cVest, tex.container, matVestPlate)
            drawPart(meshBox, 6.1f * breathScale, 4.5f, -3.2f, 1.8f, 4.0f, 2.6f, cVestPouch, tex.camo, matFabric)
            drawPart(meshBox, 6.1f * breathScale, 4.5f, 0f, 1.8f, 4.0f, 2.6f, cVestPouch, tex.camo, matFabric)
            drawPart(meshBox, 6.1f * breathScale, 4.5f, 3.2f, 1.8f, 4.0f, 2.6f, cVestPouch, tex.camo, matFabric)
        }
        // Shoulder carrier straps
        drawPart(meshBox, 0.2f, 12.0f, -4.6f, 8.8f, 2.0f, 2.6f, cVest, tex.stucco, matVestPlate)
        drawPart(meshBox, 0.2f, 12.0f, 4.6f, 8.8f, 2.0f, 2.6f, cVest, tex.stucco, matVestPlate)

        // === BACKPACK BONE (subtle lagged bounce while running) ===
        rig.push()
        rig.translate(-5.8f, 6.2f, 0f)
        rig.rotateZ(abs(sinPh) * 0.06f * mv)
        drawPart(meshBox, -1.6f, 0f, 0f, 5.2f, 11.2f, 10.4f, cPack, tex.camo, matFabric)
        drawPart(meshBox, -2.0f, 4.2f, 0f, 5.6f, 3.2f, 10.8f, cPackDark, tex.camo, matFabric)
        rig.push()
        rig.translate(-1.6f, 6.8f, 0f)
        rig.rotateX(PI.toFloat() * 0.5f)
        drawPart(meshCylC, 0f, 0f, 0f, 3.2f, 9.6f, 3.2f, cBedroll, tex.camo, matFabric)
        rig.pop()
        // Side canteen pouch
        drawPart(meshBox, -2.2f, -1.4f, -5.8f, 3.0f, 5.0f, 2.0f, cVestPouch, tex.camo, matFabric)
        rig.pop()

        // === NECK & HEAD BONE (cancels spine lean/twist so eyes lock onto target & pitch!) ===
        rig.push()
        rig.translate(0.2f, 12.6f, 0f)
        val idleScan = sin(worldT * 0.9f + q.id * 2.3f) * 0.08f * (1f - mv)
        rig.rotateY(-(hipYaw + spineYaw) * 0.8f + idleScan)
        rig.rotateZ(-(hipPitch + spinePitch) * 0.72f + q.pitch * 0.55f - flinch * 0.5f)
        drawPart(meshCylC, 0f, 1.3f, 0f, 5.0f, 3.0f, 4.8f, cSkinDark, tex.stucco, matSkin)
        // Sculpted head
        drawPart(meshCylC, 0.2f, 5.6f, 0f, 8.6f, 7.6f, 8.2f, cSkin, tex.stucco, matSkin)
        drawPart(meshBox, -0.8f, 5.4f, 0f, 7.6f, 5.2f, 7.8f, cHair, tex.stucco, matFabricSolid)
        // Reflective tactical sunglasses / eye visor
        drawPart(meshBox, 4.1f, 6.2f, 0f, 1.6f, 1.9f, 6.8f, cVisor, tex.stucco, matVisor)
        drawPart(meshBox, 4.5f, 4.9f, 0f, 1.2f, 1.6f, 1.3f, cSkinDark, tex.stucco, matSkin)

        // Tiered tactical helmet
        val hColor = when {
            q.isPlayer -> q.helmetColor
            q.helmetTier >= 3 -> cHelmetT3
            q.helmetTier == 2 -> cHelmetT2
            else -> q.helmetColor
        }
        drawPart(meshBox, -0.2f, 8.6f, 0f, 10.4f, 4.4f, 10.6f, hColor, tex.stucco, matHelmet)
        drawPart(meshBox, -0.2f, 11.2f, 0f, 8.6f, 2.2f, 8.6f, hColor, tex.stucco, matHelmet)
        drawPart(meshBox, -4.4f, 7.2f, 0f, 2.4f, 2.8f, 9.8f, hColor, tex.stucco, matHelmet)
        drawPart(meshBox, 5.0f, 8.8f, 0f, 1.4f, 2.0f, 2.6f, cGunBlack, tex.stucco, matGunBlack)
        if (q.helmetTier >= 3) {
            // Level 3 ballistic face shield
            drawPart(meshBox, 4.8f, 6.0f, 0f, 2.0f, 6.8f, 9.2f, cHelmetT3, tex.stucco, matHelmet)
            drawPart(meshBox, 5.5f, 6.5f, 0f, 1.0f, 1.8f, 6.8f, cVisor, tex.stucco, matVisor)
        } else if (q.helmetTier == 2) {
            // Comms headset ear cups
            drawPart(meshBox, 0.2f, 5.8f, -5.0f, 3.0f, 3.2f, 1.8f, cGunBlack, tex.stucco, matGunBlack)
            drawPart(meshBox, 0.2f, 5.8f, 5.0f, 3.0f, 3.2f, 1.8f, cGunBlack, tex.stucco, matGunBlack)
        }
        rig.pop()

        // === RIGHT ARM & WEAPON BONE CHAIN (Shoulder -> Elbow -> Forearm -> Glove -> Gun!) ===
        val aimPitch = q.pitch * 0.72f + rec * 0.16f - (hipPitch + spinePitch) * 0.75f
        val weaponRunBob = sinPh * 0.06f * mv
        val recoilBack = rec * 2.4f

        rig.push()
        rig.translate(0.6f - recoilBack * 0.45f, 10.6f, 7.6f)
        // Shoulder cap sphere/cylinder
        drawPart(meshCylC, 0f, -0.4f, 0.2f, 5.2f, 5.0f, 4.8f, q.bodyColor, tex.camo, matFabric)
        rig.rotateZ(aimPitch + weaponRunBob - 0.18f - reloadCurve * 0.24f)
        rig.rotateY(0.42f + reloadCurve * 0.18f) // tuck arm inward across chest toward pistol grip

        // Right upper arm
        rig.drawCylForward(meshCylC, 7.0f, 3.8f, 3.8f, if (fl) cWhite else q.bodyColor, tex.camo, if (fl) matHitFlash else matFabric)
        // Right elbow joint
        rig.translate(7.0f, 0f, 0f)
        rig.rotateZ(0.28f + rec * 0.18f)
        rig.rotateY(-0.22f)
        // Right forearm + tactical glove
        rig.drawCylForward(meshCylC, 6.4f, 3.1f, 3.0f, if (fl) cWhite else cSkinDark, tex.stucco, if (fl) matHitFlash else matSkin)
        rig.translate(6.4f, 0f, 0f)
        drawPart(meshBox, 0.4f, 0f, 0f, 3.2f, 3.2f, 3.0f, cGlove, tex.stucco, matLeather)

        // Attach the 3D Weapon directly to the Right Hand bone (moves & recoils seamlessly!)
        rig.push()
        rig.translate(0.4f - recoilBack * 0.55f, 0.8f, -0.2f)
        // Align gun straight downrange despite elbow inward angle
        rig.rotateY(-0.20f)
        rig.rotateZ(-0.10f + rec * 0.08f)
        rig.rotateX(reloadCurve * 0.48f) // tilt weapon sideways while reloading!
        drawWeaponInRig(rig, meshBox, tex, w.id, 1.0f, q.muzzleFlash > 0f, fl)
        rig.pop()
        rig.pop()

        // === LEFT ARM BONE CHAIN (Supports rifle handguard; reaches down to mag well on reload!) ===
        rig.push()
        rig.translate(0.8f, 10.6f, -7.6f)
        drawPart(meshCylC, 0f, -0.4f, -0.2f, 5.2f, 5.0f, 4.8f, q.bodyColor, tex.camo, matFabric)
        // Blend between holding handguard and swapping magazine from chest pouch
        val lShoulderPitch = aimPitch + weaponRunBob - 0.14f - reloadCurve * 0.82f
        val lShoulderYaw = -0.52f - reloadCurve * 0.28f
        rig.rotateZ(lShoulderPitch)
        rig.rotateY(lShoulderYaw)

        // Left upper arm
        rig.drawCylForward(meshCylC, 8.2f, 3.8f, 3.8f, if (fl) cWhite else q.bodyColor, tex.camo, if (fl) matHitFlash else matFabric)
        // Left elbow joint
        rig.translate(8.2f, 0f, 0f)
        rig.rotateZ(0.24f + reloadCurve * 0.65f)
        rig.rotateY(0.18f)
        // Left forearm + glove supporting the rifle
        rig.drawCylForward(meshCylC, 7.6f, 3.1f, 3.1f, if (fl) cWhite else cSkinDark, tex.stucco, if (fl) matHitFlash else matSkin)
        rig.translate(7.6f, 0f, 0f)
        drawPart(meshBox, 0.4f, 0f, 0f, 3.4f, 3.2f, 3.2f, cGlove, tex.stucco, matLeather)
        rig.pop()

        // Pop Spine & Pelvis
        rig.pop()
        rig.pop()
    }

    /**
     * Draws a realistic multi-part 3D weapon inside the active BoneRig coordinate frame.
     */
    private fun drawWeaponInRig(
        rig: BoneRig,
        meshBox: GpuMesh,
        tex: ProceduralTextures,
        weaponId: Int,
        scale: Float,
        muzzleFlash: Boolean,
        hitFlash: Boolean = false,
    ) {
        fun wp(
            f: Float, r: Float, y: Float,
            sx: Float, sy: Float, sz: Float,
            col: FloatArray,
            mat: PbrMat = matGunBlack,
            tx: Int = tex.stucco,
        ) {
            rig.draw(
                meshBox,
                f * scale, y * scale, r * scale,
                sx * scale, sy * scale, sz * scale,
                if (hitFlash) cWhite else col,
                tx,
                if (hitFlash) matHitFlash else mat,
            )
        }

        val muzzleF: Float
        when (weaponId) {
            // P18C Pistol
            0 -> {
                wp(0f, 0f, -2.0f, 3.0f, 4.8f, 2.0f, cGunBlack, matGunBlack)
                wp(0.3f, 0f, -4.6f, 3.4f, 1.0f, 2.2f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(3.2f, 0f, -0.1f, 9.2f, 2.0f, 2.1f, cGunBlack, matGunBlack)
                wp(3.6f, 0f, 1.4f, 9.8f, 2.2f, 2.2f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(9.2f, 0f, 1.3f, 3.2f, 1.3f, 1.3f, cGunChrome, matGunChrome, tex.brushedMetal)
                wp(7.6f, 0f, 2.7f, 1.0f, 0.8f, 0.8f, cGunBlack, matGunBlack)
                wp(-0.4f, 0f, 2.7f, 1.2f, 0.9f, 1.4f, cGunBlack, matGunBlack)
                muzzleF = 12.2f
            }

            // MP5 SMG
            1 -> {
                wp(-7.0f, 0f, 0.4f, 10.5f, 1.6f, 1.4f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(-12.2f, 0f, -0.2f, 1.6f, 4.8f, 2.0f, cGunBlack, matLeather)
                wp(-0.4f, 0f, -2.4f, 2.8f, 4.6f, 1.9f, cGunBlack, matGunBlack)
                wp(2.2f, 0f, 0.4f, 11.4f, 3.4f, 2.4f, cGunBlack, matGunBlack)
                wp(2.2f, 0f, 2.6f, 6.2f, 1.0f, 1.6f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(1.8f, 0f, 3.8f, 3.4f, 2.0f, 1.8f, cGunBlack, matGunBlack)
                wp(5.8f, 0f, -3.6f, 2.3f, 6.2f, 1.7f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(10.6f, 0f, 0.2f, 8.6f, 2.8f, 2.6f, cGunBlack, matVestPlate, tex.container)
                wp(16.6f, 0f, 0.5f, 4.6f, 1.4f, 1.4f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(15.2f, 0f, 2.0f, 1.4f, 2.2f, 1.0f, cGunBlack, matGunBlack)
                muzzleF = 20.5f
            }

            // M870 Shotgun
            2 -> {
                wp(-7.8f, 0f, -0.8f, 11.5f, 3.8f, 2.2f, cGunWood, matGunWood, tex.bark)
                wp(-13.6f, 0f, -1.0f, 1.6f, 4.6f, 2.4f, cGunBlack, matLeather)
                wp(1.8f, 0f, 0.6f, 10.6f, 3.6f, 2.7f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(2.2f, 1.45f, 0.8f, 4.2f, 1.5f, 0.4f, cGunChrome, matGunChrome, tex.brushedMetal)
                wp(11.6f, 0f, -0.5f, 9.6f, 2.8f, 2.8f, cGunWoodDark, matGunWood, tex.bark)
                wp(16.0f, 0f, 1.4f, 20.5f, 1.8f, 1.8f, cGunBlack, matGunSteel, tex.brushedMetal)
                wp(16.0f, 0f, -0.6f, 19.0f, 1.4f, 1.4f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(25.2f, 0f, 2.6f, 1.0f, 1.0f, 1.0f, cBrass, matGunChrome)
                muzzleF = 27.6f
            }

            // AK-M Assault Rifle
            3 -> {
                wp(-8.2f, 0f, -0.6f, 11.8f, 3.8f, 2.2f, cGunWood, matGunWood, tex.bark)
                wp(-14.2f, 0f, -0.8f, 1.4f, 4.4f, 2.3f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(-1.2f, 0f, -2.8f, 2.6f, 5.2f, 2.0f, cGunWoodDark, matGunWood, tex.bark)
                wp(2.6f, 0f, 0.5f, 13.0f, 3.6f, 2.5f, cGunBlack, matGunBlack)
                wp(2.6f, 0f, 2.4f, 11.5f, 1.3f, 2.2f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(3.2f, 1.55f, 1.2f, 2.4f, 0.9f, 1.4f, cGunChrome, matGunChrome, tex.brushedMetal)
                wp(5.8f, 0f, -3.2f, 3.4f, 4.8f, 1.9f, cBakelite, matLeather)
                wp(7.2f, 0f, -6.8f, 3.2f, 4.2f, 1.8f, cBakelite, matLeather)
                wp(12.2f, 0f, 0.0f, 8.8f, 2.4f, 2.5f, cGunWood, matGunWood, tex.bark)
                wp(12.0f, 0f, 1.8f, 8.2f, 1.4f, 2.1f, cGunWoodDark, matGunWood, tex.bark)
                wp(18.6f, 0f, 1.8f, 7.2f, 1.2f, 1.2f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(21.2f, 0f, 0.5f, 15.5f, 1.5f, 1.5f, cGunBlack, matGunSteel, tex.brushedMetal)
                wp(25.4f, 0f, 2.4f, 1.8f, 3.2f, 1.0f, cGunBlack, matGunBlack)
                wp(29.2f, 0f, 0.5f, 3.0f, 2.1f, 2.0f, cGunSteel, matGunSteel, tex.brushedMetal)
                muzzleF = 32.0f
            }

            // AWM Sniper Rifle
            else -> {
                wp(-9.2f, 0f, -0.4f, 13.8f, 4.2f, 2.4f, cAwmGreen, matVestPlate)
                wp(-9.0f, 0f, 2.0f, 5.8f, 1.6f, 2.0f, cGunBlack, matLeather)
                wp(-16.2f, 0f, -0.6f, 1.8f, 4.8f, 2.6f, cGunBlack, matLeather)
                wp(-1.2f, 0f, -2.6f, 2.8f, 5.0f, 2.1f, cAwmGreen, matVestPlate)
                wp(4.4f, 0f, 0.4f, 18.0f, 3.6f, 2.6f, cAwmGreen, matVestPlate)
                wp(4.0f, 0f, 1.8f, 12.2f, 2.0f, 2.3f, cGunBlack, matGunBlack)
                wp(2.2f, 2.1f, 1.8f, 1.4f, 1.2f, 2.4f, cGunChrome, matGunChrome, tex.brushedMetal)
                wp(6.2f, 0f, -2.6f, 4.0f, 4.0f, 1.9f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(24.0f, 0f, 1.3f, 24.5f, 1.7f, 1.7f, cGunBlack, matGunSteel, tex.brushedMetal)
                wp(36.8f, 0f, 1.3f, 4.4f, 2.8f, 2.8f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(15.2f, -1.6f, -1.6f, 8.8f, 1.1f, 1.1f, cGunBlack, matGunBlack)
                wp(15.2f, 1.6f, -1.6f, 8.8f, 1.1f, 1.1f, cGunBlack, matGunBlack)
                wp(1.8f, 0f, 3.4f, 1.6f, 2.0f, 1.8f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(8.2f, 0f, 3.4f, 1.6f, 2.0f, 1.8f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(5.0f, 0f, 5.2f, 13.8f, 2.4f, 2.4f, cGunBlack, matGunBlack)
                wp(12.2f, 0f, 5.2f, 3.8f, 3.4f, 3.4f, cGunBlack, matGunBlack)
                wp(14.2f, 0f, 5.2f, 0.8f, 2.8f, 2.8f, cScopeGlass, matVisor)
                wp(-2.2f, 0f, 5.2f, 2.6f, 3.0f, 3.0f, cGunBlack, matGunBlack)
                muzzleF = 40.2f
            }
        }

        if (muzzleFlash) {
            wp(muzzleF, 0f, 0.8f, 9.5f, 6.8f, 6.8f, cMuzzleA, matFlash)
            wp(muzzleF + 3.2f, 0f, 0.8f, 12.0f, 2.8f, 2.8f, cMuzzleB, matFlash)
            wp(muzzleF + 1.0f, 0f, 0.8f, 3.2f, 10.5f, 2.8f, cMuzzleA, matFlash)
        }
    }

    /**
     * Legacy world-space weapon drawer used for ground weapon pickups & FPP viewmodel.
     */
    fun drawWeaponWorld(
        ops: SceneDrawOps,
        meshBox: GpuMesh,
        tex: ProceduralTextures,
        ox: Float,
        oz: Float,
        ang: Float,
        baseF: Float,
        baseR: Float,
        baseY: Float,
        weaponId: Int,
        scale: Float,
        muzzleFlash: Boolean,
        hitFlash: Boolean = false,
    ) {
        fun wp(f: Float, r: Float, y: Float, sx: Float, sy: Float, sz: Float, col: FloatArray, spec: Float = 0.55f, tx: Int = tex.stucco, tm: Float = 0.04f) {
            ops.drawLocal(
                meshBox, ox, oz, ang,
                baseF + f * scale, baseR + r * scale, baseY + y * scale,
                sx * scale, sy * scale, sz * scale,
                if (hitFlash) cWhite else col, 1f, tx, if (hitFlash) 0f else tm, spec,
            )
        }

        val muzzleF: Float
        when (weaponId) {
            0 -> {
                wp(0f, 0f, -2.0f, 3.0f, 4.8f, 2.0f, cGunBlack, 0.35f)
                wp(0.3f, 0f, -4.6f, 3.4f, 1.0f, 2.2f, cGunSteel, 0.6f)
                wp(3.2f, 0f, -0.1f, 9.2f, 2.0f, 2.1f, cGunBlack, 0.38f)
                wp(3.6f, 0f, 1.4f, 9.8f, 2.2f, 2.2f, cGunSteel, 0.72f)
                wp(9.2f, 0f, 1.3f, 3.2f, 1.3f, 1.3f, cGunChrome, 0.85f)
                wp(7.6f, 0f, 2.7f, 1.0f, 0.8f, 0.8f, cGunBlack, 0.4f)
                wp(-0.4f, 0f, 2.7f, 1.2f, 0.9f, 1.4f, cGunBlack, 0.4f)
                muzzleF = 12.2f
            }
            1 -> {
                wp(-7.0f, 0f, 0.4f, 10.5f, 1.6f, 1.4f, cGunSteel, 0.62f)
                wp(-12.2f, 0f, -0.2f, 1.6f, 4.8f, 2.0f, cGunBlack, 0.25f)
                wp(-0.4f, 0f, -2.4f, 2.8f, 4.6f, 1.9f, cGunBlack, 0.3f)
                wp(2.2f, 0f, 0.4f, 11.4f, 3.4f, 2.4f, cGunBlack, 0.52f)
                wp(2.2f, 0f, 2.6f, 6.2f, 1.0f, 1.6f, cGunSteel, 0.7f)
                wp(1.8f, 0f, 3.8f, 3.4f, 2.0f, 1.8f, cGunBlack, 0.6f)
                wp(5.8f, 0f, -3.6f, 2.3f, 6.2f, 1.7f, cGunSteel, 0.58f)
                wp(10.6f, 0f, 0.2f, 8.6f, 2.8f, 2.6f, cGunBlack, 0.32f, tex.container, 0.25f)
                wp(16.6f, 0f, 0.5f, 4.6f, 1.4f, 1.4f, cGunSteel, 0.72f)
                wp(15.2f, 0f, 2.0f, 1.4f, 2.2f, 1.0f, cGunBlack, 0.5f)
                muzzleF = 20.5f
            }
            2 -> {
                wp(-7.8f, 0f, -0.8f, 11.5f, 3.8f, 2.2f, cGunWood, 0.35f, tex.bark, 0.45f)
                wp(-13.6f, 0f, -1.0f, 1.6f, 4.6f, 2.4f, cGunBlack, 0.2f)
                wp(1.8f, 0f, 0.6f, 10.6f, 3.6f, 2.7f, cGunSteel, 0.68f)
                wp(2.2f, 1.45f, 0.8f, 4.2f, 1.5f, 0.4f, cGunChrome, 0.85f)
                wp(11.6f, 0f, -0.5f, 9.6f, 2.8f, 2.8f, cGunWoodDark, 0.32f, tex.bark, 0.5f)
                wp(16.0f, 0f, 1.4f, 20.5f, 1.8f, 1.8f, cGunBlack, 0.72f)
                wp(16.0f, 0f, -0.6f, 19.0f, 1.4f, 1.4f, cGunSteel, 0.68f)
                wp(25.2f, 0f, 2.6f, 1.0f, 1.0f, 1.0f, cBrass, 0.9f)
                muzzleF = 27.6f
            }
            3 -> {
                wp(-8.2f, 0f, -0.6f, 11.8f, 3.8f, 2.2f, cGunWood, 0.34f, tex.bark, 0.48f)
                wp(-14.2f, 0f, -0.8f, 1.4f, 4.4f, 2.3f, cGunSteel, 0.6f)
                wp(-1.2f, 0f, -2.8f, 2.6f, 5.2f, 2.0f, cGunWoodDark, 0.3f, tex.bark, 0.4f)
                wp(2.6f, 0f, 0.5f, 13.0f, 3.6f, 2.5f, cGunBlack, 0.62f)
                wp(2.6f, 0f, 2.4f, 11.5f, 1.3f, 2.2f, cGunSteel, 0.7f)
                wp(3.2f, 1.55f, 1.2f, 2.4f, 0.9f, 1.4f, cGunChrome, 0.85f)
                wp(5.8f, 0f, -3.2f, 3.4f, 4.8f, 1.9f, cBakelite, 0.38f)
                wp(7.2f, 0f, -6.8f, 3.2f, 4.2f, 1.8f, cBakelite, 0.38f)
                wp(12.2f, 0f, 0.0f, 8.8f, 2.4f, 2.5f, cGunWood, 0.34f, tex.bark, 0.5f)
                wp(12.0f, 0f, 1.8f, 8.2f, 1.4f, 2.1f, cGunWoodDark, 0.34f, tex.bark, 0.5f)
                wp(18.6f, 0f, 1.8f, 7.2f, 1.2f, 1.2f, cGunSteel, 0.68f)
                wp(21.2f, 0f, 0.5f, 15.5f, 1.5f, 1.5f, cGunBlack, 0.75f)
                wp(25.4f, 0f, 2.4f, 1.8f, 3.2f, 1.0f, cGunBlack, 0.55f)
                wp(29.2f, 0f, 0.5f, 3.0f, 2.1f, 2.0f, cGunSteel, 0.75f)
                muzzleF = 32.0f
            }
            else -> {
                wp(-9.2f, 0f, -0.4f, 13.8f, 4.2f, 2.4f, cAwmGreen, 0.28f)
                wp(-9.0f, 0f, 2.0f, 5.8f, 1.6f, 2.0f, cGunBlack, 0.35f)
                wp(-16.2f, 0f, -0.6f, 1.8f, 4.8f, 2.6f, cGunBlack, 0.22f)
                wp(-1.2f, 0f, -2.6f, 2.8f, 5.0f, 2.1f, cAwmGreen, 0.28f)
                wp(4.4f, 0f, 0.4f, 18.0f, 3.6f, 2.6f, cAwmGreen, 0.32f)
                wp(4.0f, 0f, 1.8f, 12.2f, 2.0f, 2.3f, cGunBlack, 0.68f)
                wp(2.2f, 2.1f, 1.8f, 1.4f, 1.2f, 2.4f, cGunChrome, 0.9f)
                wp(6.2f, 0f, -2.6f, 4.0f, 4.0f, 1.9f, cGunSteel, 0.55f)
                wp(24.0f, 0f, 1.3f, 24.5f, 1.7f, 1.7f, cGunBlack, 0.74f)
                wp(36.8f, 0f, 1.3f, 4.4f, 2.8f, 2.8f, cGunSteel, 0.72f)
                wp(15.2f, -1.6f, -1.6f, 8.8f, 1.1f, 1.1f, cGunBlack, 0.45f)
                wp(15.2f, 1.6f, -1.6f, 8.8f, 1.1f, 1.1f, cGunBlack, 0.45f)
                wp(1.8f, 0f, 3.4f, 1.6f, 2.0f, 1.8f, cGunSteel, 0.65f)
                wp(8.2f, 0f, 3.4f, 1.6f, 2.0f, 1.8f, cGunSteel, 0.65f)
                wp(5.0f, 0f, 5.2f, 13.8f, 2.4f, 2.4f, cGunBlack, 0.65f)
                wp(12.2f, 0f, 5.2f, 3.8f, 3.4f, 3.4f, cGunBlack, 0.65f)
                wp(14.2f, 0f, 5.2f, 0.8f, 2.8f, 2.8f, cScopeGlass, 0.95f)
                wp(-2.2f, 0f, 5.2f, 2.6f, 3.0f, 3.0f, cGunBlack, 0.65f)
                muzzleF = 40.2f
            }
        }

        if (muzzleFlash) {
            wp(muzzleF, 0f, 0.8f, 9.5f, 6.8f, 6.8f, cMuzzleA, 0.95f, tex.stucco, 0f)
            wp(muzzleF + 3.2f, 0f, 0.8f, 12.0f, 2.8f, 2.8f, cMuzzleB, 0.95f, tex.stucco, 0f)
            wp(muzzleF + 1.0f, 0f, 0.8f, 3.2f, 10.5f, 2.8f, cMuzzleA, 0.95f, tex.stucco, 0f)
        }
    }

    /**
     * Renders the held weapon + gloved arms from the player's camera perspective in FPP mode.
     */
    fun drawFppViewmodel(
        ops: SceneDrawOps,
        meshBox: GpuMesh,
        tex: ProceduralTextures,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
        ang: Float,
        pitch: Float,
        stepPhase: Float,
        weaponId: Int,
        muzzleFlash: Boolean,
        fovPunch: Float,
    ) {
        val bobY = sin(stepPhase * 2f) * 0.45f
        val bobR = sin(stepPhase) * 0.35f
        val recoilBack = fovPunch * 0.72f
        val baseF = 16.5f - recoilBack
        val baseR = 6.8f + bobR
        val baseY = eyeY - 6.0f + sin(pitch) * 6.5f + bobY

        ops.drawLocal(meshBox, eyeX, eyeZ, ang, baseF - 3.5f, baseR + 2.2f, baseY - 3.2f, 7.2f, 3.2f, 3.2f, cSkinDark, 1f, tex.stucco, 0.05f, 0.1f)
        ops.drawLocal(meshBox, eyeX, eyeZ, ang, baseF - 0.5f, baseR + 0.5f, baseY - 2.2f, 3.0f, 3.0f, 2.8f, cGlove, 1f, tex.stucco, 0.08f, 0.25f)
        ops.drawLocal(meshBox, eyeX, eyeZ, ang, baseF + 4.5f, baseR - 2.8f, baseY - 2.2f, 7.6f, 2.8f, 2.8f, cSkinDark, 1f, tex.stucco, 0.05f, 0.1f)
        ops.drawLocal(meshBox, eyeX, eyeZ, ang, baseF + 7.2f, baseR - 0.6f, baseY - 1.2f, 2.8f, 2.8f, 2.8f, cGlove, 1f, tex.stucco, 0.08f, 0.25f)

        drawWeaponWorld(
            ops = ops,
            meshBox = meshBox,
            tex = tex,
            ox = eyeX,
            oz = eyeZ,
            ang = ang,
            baseF = baseF,
            baseR = baseR,
            baseY = baseY,
            weaponId = weaponId,
            scale = 0.72f,
            muzzleFlash = muzzleFlash,
        )
    }
}
