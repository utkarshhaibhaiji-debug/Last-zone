package com.example.render

import com.example.game.Combatant
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

internal class GpuMesh(val vbo: Int, val vertexCount: Int, val hasVertColor: Boolean = false)

internal class CharacterPropMeshes(
    val chamferBox: GpuMesh,
    val sphere: GpuMesh,
    val dome: GpuMesh,
    val capsule: GpuMesh,
)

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
    private val cEyeWhite = floatArrayOf(0.92f, 0.92f, 0.90f)
    private val cEyeIris = floatArrayOf(0.14f, 0.11f, 0.09f)
    private val cMouth = floatArrayOf(0.56f, 0.34f, 0.28f)
    private val cBeltBuckle = floatArrayOf(0.78f, 0.66f, 0.34f)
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

    // Calibrated PBR material presets with Subsurface Scattering (SSS), Anisotropy, & Fresnel Rim
    private val matFabric = PbrMat(metal = 0.0f, rough = 0.84f, coat = 0.0f, texMix = 0.48f, aniso = 0.74f, rim = 0.56f)
    private val matPantsMat = PbrMat(metal = 0.0f, rough = 0.86f, coat = 0.0f, texMix = 0.44f, aniso = 0.68f, rim = 0.50f)
    private val matFabricSolid = PbrMat(metal = 0.0f, rough = 0.84f, coat = 0.0f, texMix = 0.14f, aniso = 0.52f, rim = 0.40f)
    private val matSkin = PbrMat(metal = 0.0f, rough = 0.64f, coat = 0.04f, texMix = 0.05f, sss = 0.88f, rim = 0.55f)
    private val matLeather = PbrMat(metal = 0.0f, rough = 0.52f, coat = 0.14f, texMix = 0.12f, rim = 0.38f)
    private val matVestPlate = PbrMat(metal = 0.14f, rough = 0.64f, coat = 0.0f, texMix = 0.28f, aniso = 0.35f, rim = 0.46f)
    private val matHelmet = PbrMat(metal = 0.20f, rough = 0.38f, coat = 0.28f, texMix = 0.10f, rim = 0.52f)
    private val matVisor = PbrMat(metal = 0.35f, rough = 0.06f, coat = 0.95f, texMix = 0.0f, rim = 0.42f)
    private val matClothCape = PbrMat(metal = 0.0f, rough = 0.82f, coat = 0.0f, texMix = 0.40f, sss = 0.24f, aniso = 0.88f, rim = 0.78f)
    private val matClothScarf = PbrMat(metal = 0.0f, rough = 0.80f, coat = 0.0f, texMix = 0.18f, sss = 0.30f, aniso = 0.80f, rim = 0.84f)
    private val matGunBlack = PbrMat(metal = 0.62f, rough = 0.38f, coat = 0.10f, texMix = 0.08f, rim = 0.30f)
    private val matGunSteel = PbrMat(metal = 0.88f, rough = 0.26f, coat = 0.05f, texMix = 0.22f, rim = 0.32f)
    private val matGunChrome = PbrMat(metal = 0.96f, rough = 0.12f, coat = 0.20f, texMix = 0.04f, rim = 0.25f)
    private val matGunWood = PbrMat(metal = 0.0f, rough = 0.64f, coat = 0.12f, texMix = 0.48f, aniso = 0.32f, rim = 0.22f)
    private val matFlash = PbrMat(metal = 0.0f, rough = 0.10f, coat = 0.0f, texMix = 0.0f)
    private val matHitFlash = PbrMat(metal = 0.0f, rough = 0.30f, coat = 0.0f, texMix = 0.0f, rim = 0.85f)

    private val cCapePlayer = floatArrayOf(0.14f, 0.24f, 0.32f)
    private val cCapeBot = floatArrayOf(0.24f, 0.20f, 0.16f)
    private val cScarfPlayer = floatArrayOf(0.88f, 0.38f, 0.14f)
    private val cScarfBot = floatArrayOf(0.68f, 0.20f, 0.18f)

    /**
     * Renders a fully articulated combatant across 3 LOD tiers:
     * - LOD0 (< 540): Dual-Quaternion Skinned muscular anatomy, SSS skin, Anisotropic fabric,
     *                 Fresnel rim, and tactical belt/head/weapon gear.
     * - LOD1 (< 1150): Medium Dual-Quaternion Skinned body + core gear.
     * - LOD2 (>= 1150): Ultra-fast rigid BoneRig silhouette proxy (zero DQS overhead).
     */
    fun drawCombatantLod(
        lodLevel: Int,
        ops: SceneDrawOps,
        rig: BoneRig,
        skel: DualQuatSkeleton,
        pose: CharacterPose,
        lods: SkinnedCharacterMeshes.LodSet,
        meshBox: GpuMesh,
        meshCylC: GpuMesh,
        meshCylBase: GpuMesh,
        props: CharacterPropMeshes,
        tex: ProceduralTextures,
        q: Combatant,
        worldT: Float,
        dt: Float,
        drawSkinnedLod: (CharacterMeshLod, FloatArray, FloatArray, FloatArray, PbrMat, PbrMat, PbrMat) -> Unit,
        groundY: Float = q.py,
        softShadowTex: Int = 0,
    ) {
        val fl = q.hitFlash > 0f

        // Soft radial contact shadow grounded beneath character (fades & shrinks with height above ground)
        val agl = max(0f, q.py - groundY)
        if (agl < 180f) {
            val fade = (1f - agl / 180f).coerceIn(0f, 1f)
            val shRad = (13.8f + agl * 0.04f).coerceAtMost(20f) * (if (q.dead) 1.35f else 1f)
            val shTex = if (softShadowTex != 0) softShadowTex else tex.stucco
            val shMix = if (softShadowTex != 0) 0.96f else 0f
            val shAlpha = 0.50f * fade * fade
            if (shAlpha > 0.02f) {
                ops.draw(meshCylBase, q.x, groundY + 0.45f, q.y, shRad, 0.35f, shRad, 0f, cShadow, shAlpha, shTex, shMix, 0f)
            }
        }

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

        val vestCol = q.vestColor
        val packCol = q.packColor
        val accentCol = q.accentColor
        val hairCol = q.hairColor

        // === LOD 2: FAST DISTANT SILHOUETTE PROXY WITH DISTINCT OUTFIT COLORS ===
        if (lodLevel >= 2) {
            rig.resetRoot(q.x, q.py, q.y, q.ang)
            rig.push()
            rig.translate(0f, pose.pelvisY, 0f)
            rig.rotateY(pose.hipYaw)
            rig.rotateX(pose.hipRoll)
            rig.rotateZ(pose.hipPitch)

            fun proxyLeg(side: Float, hipA: Float, kneeA: Float) {
                rig.push()
                rig.translate(0f, -1.5f, side * 4.0f)
                rig.rotateZ(hipA)
                drawPart(props.capsule, 0f, -4.4f, 0f, 4.6f, 8.8f, 4.6f, q.pantsColor, tex.camo, matPantsMat)
                rig.translate(0f, -8.8f, 0f)
                rig.rotateZ(kneeA)
                drawPart(props.capsule, 0f, -4.4f, 0f, 4.0f, 8.8f, 4.0f, cBoot, tex.stucco, matLeather)
                rig.pop()
            }
            proxyLeg(-1f, pose.lHipPitch, pose.lKneePitch)
            proxyLeg(1f, pose.rHipPitch, pose.rKneePitch)

            rig.push()
            rig.translate(0f, 1.6f, 0f)
            rig.rotateY(pose.spineYaw + pose.chestYaw)
            rig.rotateZ(pose.spinePitch + pose.chestPitch)
            // Clothed tactical jacket torso + vest + backpack silhouette
            drawPart(props.capsule, 0.2f, 6.4f, 0f, 8.8f, 13.0f, 13.6f, q.bodyColor, tex.camo, matFabric)
            drawPart(props.chamferBox, 0.2f, 6.8f, 0f, 9.6f, 8.6f, 11.4f, vestCol, tex.camo, matVestPlate)
            drawPart(props.chamferBox, 0.2f, 0.8f, 0f, 10.2f, 1.8f, 12.6f, cBelt, tex.stucco, matLeather)
            drawPart(props.chamferBox, -6.4f, 7.0f, 0f, 4.6f, 9.4f, 9.0f, packCol, tex.camo, matFabricSolid)
            drawPart(props.sphere, 0.2f, 16.4f, 0f, 7.6f, 8.2f, 7.4f, cSkin, tex.stucco, matSkin)
            drawPart(props.dome, -0.1f, 19.6f, 0f, 9.6f, 5.4f, 9.8f, q.helmetColor, tex.stucco, matHelmet)
            if (pose.showWeaponInRightHand) {
                drawPart(props.chamferBox, 10.5f, 8.2f, 3.5f, 18.0f, 2.8f, 2.4f, cGunBlack, tex.stucco, matGunBlack)
            }
            rig.pop()
            rig.pop()
            return
        }

        // === LOD 0 & LOD 1: GPU DUAL-QUATERNION SKINNED CHARACTER BODY ===
        val skinLod = if (lodLevel == 0) lods.lod0 else lods.lod1
        drawSkinnedLod(
            skinLod,
            if (fl) cWhite else q.bodyColor,
            if (fl) cWhite else q.pantsColor,
            if (fl) cWhite else cSkin,
            if (fl) matHitFlash else matFabric,
            if (fl) matHitFlash else matPantsMat,
            if (fl) matHitFlash else matSkin,
        )

        // === POSE-SYNCED RIGID EQUIPMENT & MULTI-PART 3D WEAPON ===
        rig.resetRoot(q.x, q.py, q.y, q.ang)

        // Pelvis hierarchy
        rig.push()
        rig.translate(0f, pose.pelvisY, 0f)
        rig.rotateY(pose.hipYaw)
        rig.rotateX(pose.hipRoll)
        rig.rotateZ(pose.hipPitch)

        if (lodLevel <= 1) {
            drawPart(props.chamferBox, 0.2f, 0.7f, 0f, 10.6f, 2.1f, 14.0f, cBelt, tex.stucco, matLeather)
            drawPart(props.chamferBox, 5.3f, 0.7f, 0f, 1.4f, 2.3f, 3.2f, cBeltBuckle, tex.brushedMetal, matGunChrome)
        }
        if (lodLevel == 0) {
            drawPart(props.chamferBox, 0f, 0.2f, -7.2f, 4.1f, 3.5f, 2.5f, cVestPouch, tex.camo, matFabric)
            drawPart(props.chamferBox, 0f, -0.4f, 7.2f, 3.7f, 4.3f, 2.3f, cGunBlack, tex.stucco, matLeather)

            // Contoured dome knee pads, beveled drop-leg pouch, and textured boot soles
            fun drawLegGear(side: Float, hipAbduct: Float, hipAng: Float, kneeAng: Float, ankleRoll: Float, anklePitch: Float) {
                rig.push()
                rig.translate(0f, -1.5f, side * 4.0f)
                rig.rotateX(hipAbduct)
                rig.rotateZ(hipAng)
                if (side > 0f) {
                    drawPart(props.chamferBox, 0.2f, -4.0f, 3.2f, 3.5f, 4.1f, 1.5f, cVestPouch, tex.camo, matFabric)
                }
                rig.translate(0f, -8.8f, 0f)
                rig.rotateZ(kneeAng)
                rig.push()
                rig.translate(2.55f, 0.2f, 0f)
                rig.rotateZ(-PI.toFloat() * 0.5f)
                drawPart(props.dome, 0f, 0f, 0f, 3.8f, 2.2f, 3.8f, cKneePad, tex.stucco, matLeather)
                rig.pop()
                rig.translate(0f, -8.4f, 0f)
                rig.rotateX(ankleRoll)
                rig.rotateZ(anklePitch)
                drawPart(props.chamferBox, 1.6f, -2.0f, 0f, 6.6f, 0.9f, 3.9f, cBootSole, tex.asphalt, matFabricSolid)
                rig.pop()
            }
            drawLegGear(-1f, pose.lHipAbduct, pose.lHipPitch, pose.lKneePitch, pose.lAnkleRoll, pose.lAnklePitch)
            drawLegGear(1f, pose.rHipAbduct, pose.rHipPitch, pose.rKneePitch, pose.rAnkleRoll, pose.rAnklePitch)
        }

        // Spine -> Chest hierarchy
        rig.push()
        rig.translate(0f, 1.6f, 0f)
        rig.rotateY(pose.spineYaw)
        rig.rotateX(pose.spineRoll)
        rig.rotateZ(pose.spinePitch)

        rig.push()
        rig.translate(0f, 5.8f, 0f)
        rig.rotateY(pose.chestYaw)
        rig.rotateX(pose.chestRoll)
        rig.rotateZ(pose.chestPitch)

        // === TACTICAL PLATE-CARRIER VEST (front/back armor plates, straps, mag pouches, radio) ===
        val vestExtra = if (q.vestTier >= 2) 0.5f else 0f
        drawPart(props.chamferBox, 4.0f, -0.6f, 0f, 2.2f + vestExtra, 9.2f, 11.4f, vestCol, tex.camo, matVestPlate)
        drawPart(props.chamferBox, -3.9f, -0.4f, 0f, 2.0f + vestExtra, 9.0f, 11.2f, vestCol, tex.camo, matVestPlate)
        // Shoulder carrier straps
        drawPart(props.chamferBox, 0.2f, 4.7f, -4.1f, 8.6f, 1.3f, 2.1f, vestCol, tex.stucco, matFabricSolid)
        drawPart(props.chamferBox, 0.2f, 4.7f, 4.1f, 8.6f, 1.3f, 2.1f, vestCol, tex.stucco, matFabricSolid)
        if (lodLevel == 0) {
            // Side cummerbund straps + front MOLLE magazine pouches + comms radio & antenna
            drawPart(props.chamferBox, 0.1f, -2.2f, -6.2f, 8.0f, 3.8f, 1.2f, cBelt, tex.stucco, matLeather)
            drawPart(props.chamferBox, 0.1f, -2.2f, 6.2f, 8.0f, 3.8f, 1.2f, cBelt, tex.stucco, matLeather)
            drawPart(props.chamferBox, 5.4f, -3.0f, -3.0f, 1.5f, 3.4f, 2.3f, cVestPouch, tex.camo, matFabric)
            drawPart(props.chamferBox, 5.4f, -3.0f, 0.0f, 1.5f, 3.4f, 2.3f, cVestPouch, tex.camo, matFabric)
            drawPart(props.chamferBox, 5.4f, -3.0f, 3.0f, 1.5f, 3.4f, 2.3f, cVestPouch, tex.camo, matFabric)
            // Distinct chest accent patch / bandana collar
            drawPart(props.chamferBox, 5.3f, 2.0f, -3.1f, 0.9f, 1.5f, 2.4f, accentCol, tex.stucco, matFabricSolid)
            drawPart(props.chamferBox, 4.9f, 1.8f, 4.3f, 1.7f, 3.3f, 1.5f, cGunBlack, tex.stucco, matGunBlack)
            drawPart(props.capsule, 4.9f, 5.0f, 4.5f, 0.35f, 4.4f, 0.35f, cGunBlack, tex.stucco, matGunBlack)
            // Scarf/collar wrap around neck base
            drawPart(props.capsule, 0.3f, 5.6f, 0f, 5.6f, 2.1f, 7.6f, accentCol, tex.camo, matClothScarf)
        }

        // === TACTICAL BACKPACK WITH BEDROLL & DYNAMIC BOUNCE ===
        val packBobY = pose.backpackBob * 6.5f
        rig.push()
        rig.translate(-6.8f, -0.4f + packBobY, 0f)
        rig.rotateZ(pose.backpackBob * 0.45f)
        drawPart(props.chamferBox, 0f, 0f, 0f, 4.8f, 9.6f, 8.8f, packCol, tex.camo, matFabricSolid)
        if (lodLevel == 0) {
            drawPart(props.chamferBox, -0.2f, 4.5f, 0f, 5.1f, 2.1f, 9.0f, cPackDark, tex.camo, matFabricSolid)
            drawPart(props.chamferBox, -0.4f, -0.8f, -4.8f, 3.2f, 5.4f, 1.6f, cPackDark, tex.camo, matFabric)
            drawPart(props.chamferBox, -0.4f, -0.8f, 4.8f, 3.2f, 5.4f, 1.6f, cPackDark, tex.camo, matFabric)
            drawPart(props.chamferBox, -2.5f, 1.1f, 0f, 0.8f, 5.6f, 0.9f, cBelt, tex.stucco, matLeather)
            // Horizontal rolled bedroll strapped under the pack
            rig.push()
            rig.translate(-0.6f, -5.6f, 0f)
            rig.rotateX(PI.toFloat() * 0.5f)
            drawPart(props.capsule, 0f, 0f, 0f, 3.0f, 9.4f, 3.0f, cBedroll, tex.camo, matFabric)
            rig.pop()
            // Swaying loose pack strap tail
            rig.push()
            rig.translate(-1.8f, -4.4f, 2.8f)
            rig.rotateZ(pose.hairSway * 1.4f - 0.18f)
            drawPart(props.chamferBox, -0.4f, -2.2f, 0f, 0.6f, 4.4f, 0.8f, cBelt, tex.stucco, matLeather)
            rig.pop()
        }
        rig.pop()

        // Slung unequipped secondary gun seated cleanly outside the backpack
        if (q.slot1 >= 0 && lodLevel <= 1) {
            val slungId = if (q.activeSlot == 1) q.slot0 else q.slot1
            rig.push()
            rig.translate(-9.8f, 0.6f + packBobY, 1.0f)
            rig.rotateY(PI.toFloat() * 0.5f)
            rig.rotateZ(0.84f)
            if (lodLevel == 0) {
                drawWeaponInRig(rig, props, tex, slungId, 0.72f, muzzleFlash = false, hitFlash = fl)
            } else {
                val scCol = if (fl) cWhite else cGunBlack
                val scMat = if (fl) matHitFlash else matGunBlack
                rig.draw(meshBox, 1.5f, 0.2f, 0f, 15.0f, 2.4f, 1.8f, scCol, tex.stucco, scMat)
                rig.draw(meshBox, 11.0f, 0.6f, 0f, 9.5f, 1.1f, 1.1f, if (fl) cWhite else cGunSteel, tex.brushedMetal, if (fl) matHitFlash else matGunSteel)
            }
            rig.pop()
        }

        // Head gear (Contoured Low-Poly Helmet, Clear Face, Visible Hair, Chinstrap & Style Variants)
        rig.push()
        rig.translate(0.2f, 6.8f, 0f)
        rig.rotateY(pose.headYaw)
        rig.rotateX(pose.headRoll)
        rig.rotateZ(pose.headPitch)

        val hColor = when {
            q.isPlayer -> q.helmetColor
            q.helmetTier >= 3 -> cHelmetT3
            q.helmetTier == 2 -> cHelmetT2
            else -> q.helmetColor
        }
        drawPart(props.dome, -0.25f, 8.8f, 0f, 10.6f, 5.6f, 10.4f, hColor, tex.stucco, matHelmet)
        if (lodLevel == 0) {
            // Visible sculpted hair: back nape cap, sideburns/temples peeking under helmet rim, rear swaying tuft
            drawPart(props.sphere, -1.0f, 5.6f, 0f, 7.4f, 4.8f, 8.4f, hairCol, tex.stucco, matFabricSolid)
            drawPart(props.chamferBox, 1.4f, 6.8f, -3.75f, 2.2f, 2.6f, 1.1f, hairCol, tex.stucco, matFabricSolid)
            drawPart(props.chamferBox, 1.4f, 6.8f, 3.75f, 2.2f, 2.6f, 1.1f, hairCol, tex.stucco, matFabricSolid)
            drawPart(props.chamferBox, 3.2f, 7.6f, 0f, 1.8f, 1.1f, 6.4f, hairCol, tex.stucco, matFabricSolid)
            rig.push()
            rig.translate(-3.9f, 4.9f, 0f)
            rig.rotateZ(pose.hairSway * 1.2f)
            drawPart(props.capsule, -0.4f, -1.3f, 0f, 2.4f, 3.0f, 5.6f, hairCol, tex.stucco, matFabricSolid)
            rig.pop()

            // Helmet chinstrap (left & right cheek straps + chin cup buckle)
            rig.push()
            rig.translate(0.9f, 5.2f, -3.85f)
            rig.rotateZ(-0.28f)
            drawPart(props.chamferBox, 0f, -1.2f, 0f, 0.85f, 4.2f, 0.55f, cBelt, tex.stucco, matLeather)
            rig.pop()
            rig.push()
            rig.translate(0.9f, 5.2f, 3.85f)
            rig.rotateZ(-0.28f)
            drawPart(props.chamferBox, 0f, -1.2f, 0f, 0.85f, 4.2f, 0.55f, cBelt, tex.stucco, matLeather)
            rig.pop()
            drawPart(props.chamferBox, 1.9f, 2.8f, 0f, 1.5f, 0.75f, 7.0f, cBelt, tex.stucco, matLeather)
            drawPart(props.chamferBox, 2.5f, 2.8f, 0f, 0.65f, 0.95f, 1.5f, cBeltBuckle, tex.brushedMetal, matGunChrome)

            // Clear readable low-poly face: ears, eyebrows, eyes with whites, nose bridge & mouth
            drawPart(props.sphere, 0.1f, 5.6f, -4.05f, 1.2f, 2.0f, 0.9f, cSkinDark, tex.stucco, matSkin)
            drawPart(props.sphere, 0.1f, 5.6f, 4.05f, 1.2f, 2.0f, 0.9f, cSkinDark, tex.stucco, matSkin)
            drawPart(props.chamferBox, 4.35f, 6.95f, -1.55f, 0.8f, 0.52f, 1.85f, hairCol, tex.stucco, matFabricSolid)
            drawPart(props.chamferBox, 4.35f, 6.95f, 1.55f, 0.8f, 0.52f, 1.85f, hairCol, tex.stucco, matFabricSolid)
            drawPart(props.sphere, 4.28f, 6.05f, -1.55f, 0.75f, 0.95f, 1.35f, cEyeWhite, tex.stucco, matVisor)
            drawPart(props.sphere, 4.28f, 6.05f, 1.55f, 0.75f, 0.95f, 1.35f, cEyeWhite, tex.stucco, matVisor)
            drawPart(props.sphere, 4.58f, 6.05f, -1.48f, 0.48f, 0.68f, 0.68f, cEyeIris, tex.stucco, matVisor)
            drawPart(props.sphere, 4.58f, 6.05f, 1.48f, 0.48f, 0.68f, 0.68f, cEyeIris, tex.stucco, matVisor)
            drawPart(props.chamferBox, 4.78f, 5.15f, 0f, 1.15f, 1.35f, 1.05f, cSkinDark, tex.stucco, matSkin)
            drawPart(props.chamferBox, 4.40f, 3.95f, 0f, 0.65f, 0.42f, 1.95f, cMouth, tex.stucco, matSkin)
            // Rear helmet rim & NVG front mount
            drawPart(props.chamferBox, -4.2f, 7.0f, 0f, 2.3f, 2.6f, 9.4f, hColor, tex.stucco, matHelmet)
            drawPart(props.chamferBox, 4.7f, 8.9f, 0f, 1.5f, 1.8f, 2.5f, cGunBlack, tex.stucco, matGunBlack)

            // Distinct helmet band/goggles/comms per bot outfitStyle
            drawPart(props.chamferBox, 0.1f, 8.3f, 0f, 10.4f, 0.85f, 10.3f, accentCol, tex.stucco, matFabricSolid)
            when {
                q.helmetTier >= 3 -> {
                    drawPart(props.chamferBox, 4.8f, 5.9f, 0f, 2.1f, 6.0f, 8.8f, cHelmetT3, tex.stucco, matHelmet)
                    drawPart(props.chamferBox, 5.6f, 6.3f, 0f, 0.9f, 1.7f, 6.6f, cVisor, tex.stucco, matVisor)
                }
                q.helmetTier == 2 || q.outfitStyle == 1 -> {
                    drawPart(props.capsule, 0.2f, 5.7f, -4.9f, 2.6f, 3.0f, 1.7f, cGunBlack, tex.stucco, matGunBlack)
                    drawPart(props.capsule, 0.2f, 5.7f, 4.9f, 2.6f, 3.0f, 1.7f, cGunBlack, tex.stucco, matGunBlack)
                }
                q.outfitStyle == 2 -> {
                    // Tactical goggles resting on helmet brow
                    drawPart(props.chamferBox, 4.7f, 9.1f, -2.0f, 1.7f, 2.0f, 2.9f, cVisor, tex.stucco, matVisor)
                    drawPart(props.chamferBox, 4.7f, 9.1f, 2.0f, 1.7f, 2.0f, 2.9f, cVisor, tex.stucco, matVisor)
                }
                q.outfitStyle == 3 -> {
                    // Rear counterweight pouch + headset boom mic
                    drawPart(props.chamferBox, -5.0f, 7.5f, 0f, 1.8f, 2.6f, 4.4f, cPackDark, tex.camo, matFabric)
                    drawPart(props.capsule, 2.6f, 4.5f, -3.6f, 0.4f, 4.0f, 0.4f, cGunBlack, tex.stucco, matGunBlack)
                }
            }
        }
        rig.pop()

        // Right Articulated Hand + Weapon attached cleanly to Right Forearm bone
        rig.push()
        rig.translate(0.6f - pose.recoilBack * 0.45f, 4.8f, 7.6f)
        rig.rotateY(pose.rShoulderYaw)
        rig.rotateX(pose.rShoulderRoll)
        rig.rotateZ(pose.rShoulderPitch)
        rig.translate(7.0f, 0f, 0f)
        rig.rotateY(pose.rElbowYaw)
        rig.rotateZ(pose.rElbowPitch)
        rig.translate(6.4f, 0f, 0f)
        drawArticulatedHand(
            rig = rig,
            props = props,
            tex = tex,
            isRight = true,
            lodLevel = lodLevel,
            wristYaw = pose.rWristYaw,
            wristRoll = pose.rWristRoll,
            wristPitch = pose.rWristPitch,
            fingerCurl = pose.rFingerCurl,
            indexCurl = pose.rTriggerCurl,
            thumbSpread = pose.rThumbSpread,
            hitFlash = fl,
        )

        if (pose.showWeaponInRightHand) {
            rig.push()
            rig.translate(pose.weaponMountX - pose.recoilBack * 0.55f, pose.weaponMountY + pose.weaponDropY, pose.weaponMountZ)
            rig.rotateY(pose.weaponYawOffset)
            rig.rotateZ(pose.weaponPitchOffset + q.recoilAnim * 0.08f)
            rig.rotateX(pose.reloadCurve * 0.48f + pose.recoilRoll)
            drawWeaponInRig(rig, props, tex, q.currentWeapon().id, 1.0f, q.muzzleFlash > 0f, fl)
            rig.pop()
        } else if (q.throwAnim > 0.50f && !q.dead) {
            // Frag grenade visible in hand during throw wind-up
            drawPart(props.sphere, 1.2f, 0.4f, 0f, 2.6f, 3.2f, 2.6f, cAwmGreen, tex.stucco, matGunSteel)
            drawPart(props.chamferBox, 1.2f, 2.1f, 0f, 1.2f, 1.1f, 1.0f, cGunBlack, tex.stucco, matGunBlack)
        }
        rig.pop()

        // Left Articulated Support Hand anchored to Left Forearm bone
        rig.push()
        rig.translate(0.8f, 4.8f, -7.6f)
        rig.rotateY(pose.lShoulderYaw)
        rig.rotateX(pose.lShoulderRoll)
        rig.rotateZ(pose.lShoulderPitch)
        rig.translate(8.2f, 0f, 0f)
        rig.rotateY(pose.lElbowYaw)
        rig.rotateZ(pose.lElbowPitch)
        rig.translate(7.6f, 0f, 0f)
        drawArticulatedHand(
            rig = rig,
            props = props,
            tex = tex,
            isRight = false,
            lodLevel = lodLevel,
            wristYaw = pose.lWristYaw,
            wristRoll = pose.lWristRoll,
            wristPitch = pose.lWristPitch,
            fingerCurl = pose.lFingerCurl,
            indexCurl = pose.lIndexCurl,
            thumbSpread = pose.lThumbSpread,
            hitFlash = fl,
        )
        if (lodLevel == 0 && pose.reloadMagInHand && !q.dead) {
            // Detached magazine held in support hand during reload mid-phase
            val magCol = if (q.currentWeapon().id == 3) cBakelite else cGunBlack
            drawPart(props.chamferBox, 1.1f, -1.6f, 0.2f, 1.6f, 4.4f, 0.9f, magCol, tex.stucco, matGunBlack)
        }
        rig.pop()

        // Pop Chest, Spine, Pelvis
        rig.pop()
        rig.pop()
        rig.pop()
    }

    /**
     * Draws a realistic multi-part 3D weapon inside the active BoneRig coordinate frame.
     */
    internal fun drawWeaponInRig(
        rig: BoneRig,
        props: CharacterPropMeshes,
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
            mesh: GpuMesh = props.chamferBox,
        ) {
            rig.draw(
                mesh,
                f * scale, y * scale, r * scale,
                sx * scale, sy * scale, sz * scale,
                if (hitFlash) cWhite else col,
                tx,
                if (hitFlash) matHitFlash else mat,
            )
        }

        fun wpBarrel(
            f: Float, r: Float, y: Float,
            len: Float, diam: Float,
            col: FloatArray,
            mat: PbrMat = matGunSteel,
            tx: Int = tex.brushedMetal,
        ) {
            rig.push()
            rig.translate(f * scale, y * scale, r * scale)
            rig.rotateZ(PI.toFloat() * 0.5f)
            rig.draw(
                props.capsule,
                0f, 0f, 0f,
                diam * scale, len * scale, diam * scale,
                if (hitFlash) cWhite else col,
                tx,
                if (hitFlash) matHitFlash else mat,
            )
            rig.pop()
        }

        val muzzleF: Float
        when (weaponId) {
            // P18C Pistol
            0 -> {
                wp(0f, 0f, -2.0f, 3.0f, 4.8f, 2.0f, cGunBlack, matGunBlack)
                wp(0.3f, 0f, -4.6f, 3.4f, 1.0f, 2.2f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(3.2f, 0f, -0.1f, 9.2f, 2.0f, 2.1f, cGunBlack, matGunBlack)
                wp(3.6f, 0f, 1.4f, 9.8f, 2.2f, 2.2f, cGunSteel, matGunSteel, tex.brushedMetal)
                wpBarrel(9.2f, 0f, 1.3f, 3.4f, 1.4f, cGunChrome, matGunChrome, tex.brushedMetal)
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
                wpBarrel(16.6f, 0f, 0.5f, 4.8f, 1.5f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(15.2f, 0f, 2.0f, 1.4f, 2.2f, 1.0f, cGunBlack, matGunBlack)
                muzzleF = 20.5f
            }

            // M870 Shotgun
            2 -> {
                wp(-7.8f, 0f, -0.8f, 11.5f, 3.8f, 2.2f, cGunWood, matGunWood, tex.bark)
                wp(-13.6f, 0f, -1.0f, 1.6f, 4.6f, 2.4f, cGunBlack, matLeather)
                wp(1.8f, 0f, 0.6f, 10.6f, 3.6f, 2.7f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(2.2f, 1.45f, 0.8f, 4.2f, 1.5f, 0.4f, cGunChrome, matGunChrome, tex.brushedMetal)
                wpBarrel(11.6f, 0f, -0.5f, 9.6f, 2.8f, cGunWoodDark, matGunWood, tex.bark)
                wpBarrel(16.0f, 0f, 1.4f, 20.5f, 1.8f, cGunBlack, matGunSteel, tex.brushedMetal)
                wpBarrel(16.0f, 0f, -0.6f, 19.0f, 1.4f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(25.2f, 0f, 2.6f, 1.0f, 1.0f, 1.0f, cBrass, matGunChrome, mesh = props.sphere)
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
                wpBarrel(18.6f, 0f, 1.8f, 7.2f, 1.3f, cGunSteel, matGunSteel, tex.brushedMetal)
                wpBarrel(21.2f, 0f, 0.5f, 15.5f, 1.5f, cGunBlack, matGunSteel, tex.brushedMetal)
                wp(25.4f, 0f, 2.4f, 1.8f, 3.2f, 1.0f, cGunBlack, matGunBlack)
                wpBarrel(29.2f, 0f, 0.5f, 3.2f, 2.1f, cGunSteel, matGunSteel, tex.brushedMetal)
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
                wpBarrel(24.0f, 0f, 1.3f, 24.5f, 1.8f, cGunBlack, matGunSteel, tex.brushedMetal)
                wpBarrel(36.8f, 0f, 1.3f, 4.6f, 2.8f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(15.2f, -1.6f, -1.6f, 8.8f, 1.1f, 1.1f, cGunBlack, matGunBlack)
                wp(15.2f, 1.6f, -1.6f, 8.8f, 1.1f, 1.1f, cGunBlack, matGunBlack)
                wp(1.8f, 0f, 3.4f, 1.6f, 2.0f, 1.8f, cGunSteel, matGunSteel, tex.brushedMetal)
                wp(8.2f, 0f, 3.4f, 1.6f, 2.0f, 1.8f, cGunSteel, matGunSteel, tex.brushedMetal)
                wpBarrel(5.0f, 0f, 5.2f, 13.8f, 2.4f, cGunBlack, matGunBlack)
                wpBarrel(12.2f, 0f, 5.2f, 3.8f, 3.4f, cGunBlack, matGunBlack)
                wp(14.2f, 0f, 5.2f, 0.8f, 2.8f, 2.8f, cScopeGlass, matVisor, mesh = props.sphere)
                wpBarrel(-2.2f, 0f, 5.2f, 2.6f, 3.0f, cGunBlack, matGunBlack)
                muzzleF = 40.2f
            }
        }

        if (muzzleFlash) {
            wp(muzzleF, 0f, 0.8f, 9.5f, 6.8f, 6.8f, cMuzzleA, matFlash, mesh = props.sphere)
            wp(muzzleF + 3.2f, 0f, 0.8f, 12.0f, 2.8f, 2.8f, cMuzzleB, matFlash, mesh = props.sphere)
            wp(muzzleF + 1.0f, 0f, 0.8f, 3.2f, 10.5f, 2.8f, cMuzzleA, matFlash, mesh = props.sphere)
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
        compact: Boolean = false,
    ) {
        fun wp(f: Float, r: Float, y: Float, sx: Float, sy: Float, sz: Float, col: FloatArray, spec: Float = 0.55f, tx: Int = tex.stucco, tm: Float = 0.04f) {
            ops.drawLocal(
                meshBox, ox, oz, ang,
                baseF + f * scale, baseR + r * scale, baseY + y * scale,
                sx * scale, sy * scale, sz * scale,
                if (hitFlash) cWhite else col, 1f, tx, if (hitFlash) 0f else tm, spec,
            )
        }

        if (compact) {
            when (weaponId) {
                0 -> {
                    wp(0f, 0f, -2.0f, 3.0f, 4.8f, 2.0f, cGunBlack, 0.35f)
                    wp(3.6f, 0f, 1.2f, 9.8f, 2.2f, 2.2f, cGunSteel, 0.72f)
                }
                1 -> {
                    wp(2.0f, 0f, 0.4f, 14.0f, 3.4f, 2.4f, cGunBlack, 0.52f)
                    wp(14.0f, 0f, 0.5f, 8.0f, 1.5f, 1.5f, cGunSteel, 0.72f)
                    wp(5.8f, 0f, -3.6f, 2.3f, 6.0f, 1.7f, cGunSteel, 0.58f)
                }
                2 -> {
                    wp(-7.0f, 0f, -0.8f, 12.0f, 3.8f, 2.2f, cGunWood, 0.35f, tex.bark, 0.45f)
                    wp(2.0f, 0f, 0.6f, 12.0f, 3.6f, 2.6f, cGunSteel, 0.68f)
                    wp(16.0f, 0f, 1.4f, 20.0f, 1.8f, 1.8f, cGunBlack, 0.72f)
                }
                3 -> {
                    wp(-7.5f, 0f, -0.6f, 12.5f, 3.8f, 2.2f, cGunWood, 0.34f, tex.bark, 0.48f)
                    wp(4.0f, 0f, 0.5f, 16.0f, 3.6f, 2.5f, cGunBlack, 0.62f)
                    wp(20.0f, 0f, 0.6f, 18.0f, 1.6f, 1.6f, cGunBlack, 0.75f)
                }
                else -> {
                    wp(-4.0f, 0f, 0.0f, 26.0f, 4.0f, 2.5f, cAwmGreen, 0.32f)
                    wp(23.0f, 0f, 1.3f, 24.0f, 1.8f, 1.8f, cGunBlack, 0.74f)
                    wp(5.0f, 0f, 5.0f, 14.0f, 2.6f, 2.6f, cGunBlack, 0.65f)
                }
            }
            return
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
     * Renders an articulated wrist, sculpted palm, thumb, trigger/index finger, and curled finger cluster
     * inside the active BoneRig wrist frame using rounded capsule phalanges.
     */
    private fun drawArticulatedHand(
        rig: BoneRig,
        props: CharacterPropMeshes,
        tex: ProceduralTextures,
        isRight: Boolean,
        lodLevel: Int,
        wristYaw: Float,
        wristRoll: Float,
        wristPitch: Float,
        fingerCurl: Float,
        indexCurl: Float,
        thumbSpread: Float,
        hitFlash: Boolean,
        scale: Float = 1f,
    ) {
        val sideSign = if (isRight) 1f else -1f
        val gloveMat = if (hitFlash) matHitFlash else matLeather
        val skinMat = if (hitFlash) matHitFlash else matSkin
        val knuckleMat = if (hitFlash) matHitFlash else matVestPlate
        val gloveCol = if (hitFlash) cWhite else cGlove
        val knuckleCol = if (hitFlash) cWhite else cVestPouch
        val skinCol = if (hitFlash) cWhite else cSkin

        fun drawSegment(ox: Float, oy: Float, oz: Float, lenX: Float, thickY: Float, thickZ: Float, col: FloatArray, mat: PbrMat) {
            rig.push()
            rig.translate(ox, oy, oz)
            rig.rotateZ(PI.toFloat() * 0.5f)
            rig.draw(props.capsule, 0f, 0f, 0f, thickY, lenX, thickZ, col, tex.stucco, mat)
            rig.pop()
        }

        rig.push()
        rig.rotateY(wristYaw)
        rig.rotateX(wristRoll)
        rig.rotateZ(wristPitch)

        // Wrist cuff & sculpted chamfered glove palm
        rig.draw(props.capsule, 0.20f * scale, 0f, 0f, 1.35f * scale, 2.00f * scale, 2.25f * scale, gloveCol, tex.stucco, gloveMat)
        rig.draw(props.chamferBox, 1.50f * scale, 0f, 0f, 2.05f * scale, 1.50f * scale, 2.38f * scale, gloveCol, tex.stucco, gloveMat)

        if (lodLevel >= 1) {
            rig.push()
            rig.translate(2.45f * scale, 0f, 0f)
            rig.rotateZ(-fingerCurl * 0.85f)
            drawSegment(0.70f * scale, 0f, 0f, 1.50f * scale, 1.05f * scale, 2.20f * scale, gloveCol, gloveMat)
            rig.pop()
            rig.pop()
            return
        }

        // Reinforced knuckle armor bar across back of palm
        rig.draw(props.capsule, 2.15f * scale, 0.65f * scale, 0f, 0.72f * scale, 0.52f * scale, 2.32f * scale, knuckleCol, tex.camo, knuckleMat)

        // Articulated Thumb (inward edge of palm with SSS skin fingertip)
        rig.push()
        rig.translate(1.35f * scale, 0.25f * scale, -sideSign * 1.15f * scale)
        rig.rotateY(sideSign * (0.42f + thumbSpread * 0.55f))
        rig.rotateZ(0.18f - fingerCurl * 0.22f)
        drawSegment(0.52f * scale, 0f, 0f, 1.10f * scale, 0.72f * scale, 0.72f * scale, gloveCol, gloveMat)
        rig.translate(0.95f * scale, 0f, 0f)
        rig.rotateZ(-fingerCurl * 0.34f)
        drawSegment(0.38f * scale, 0f, 0f, 0.82f * scale, 0.60f * scale, 0.62f * scale, skinCol, skinMat)
        rig.pop()

        // Independent Index / Trigger Finger
        rig.push()
        rig.translate(2.45f * scale, 0.14f * scale, -sideSign * 0.80f * scale)
        rig.rotateZ(-indexCurl * 0.76f)
        drawSegment(0.55f * scale, 0f, 0f, 1.10f * scale, 0.64f * scale, 0.60f * scale, gloveCol, gloveMat)
        rig.translate(0.98f * scale, 0f, 0f)
        rig.rotateZ(-indexCurl * 0.70f)
        drawSegment(0.42f * scale, 0f, 0f, 0.88f * scale, 0.54f * scale, 0.52f * scale, skinCol, skinMat)
        rig.pop()

        // 2-Joint Middle, Ring & Pinky Finger Cluster
        rig.push()
        rig.translate(2.48f * scale, 0.04f * scale, sideSign * 0.36f * scale)
        rig.rotateZ(-fingerCurl * 0.82f)
        drawSegment(0.58f * scale, 0f, 0f, 1.18f * scale, 0.74f * scale, 1.56f * scale, gloveCol, gloveMat)
        rig.translate(1.02f * scale, 0f, 0f)
        rig.rotateZ(-fingerCurl * 0.80f)
        drawSegment(0.44f * scale, 0f, 0f, 0.92f * scale, 0.64f * scale, 1.46f * scale, skinCol, skinMat)
        rig.pop()

        rig.pop()
    }

    /**
     * Renders the first-person weapon, anisotropic sleeves, SSS forearms, and articulated hands
     * gripping the active gun with smooth weapon-draw, reload, recoil, and pump gestures.
     */
    fun drawFppViewmodel(
        ops: SceneDrawOps,
        rig: BoneRig,
        props: CharacterPropMeshes,
        tex: ProceduralTextures,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
        ang: Float,
        pitch: Float,
        stepPhase: Float,
        weaponId: Int,
        bodyColor: FloatArray,
        muzzleFlash: Boolean,
        fovPunch: Float,
        equipAnim: Float,
        reloadCurve: Float,
        recoilAnim: Float,
    ) {
        val bobY = sin(stepPhase * 2f) * 0.42f
        val bobR = sin(stepPhase) * 0.34f
        val recoilBack = fovPunch * 0.72f + recoilAnim * 1.4f
        val eqCurve = sin(equipAnim.coerceIn(0f, 1f) * PI.toFloat())
        val isPistol = weaponId == 0

        rig.resetRoot(eyeX, eyeY, eyeZ, ang)
        rig.rotateZ(pitch)
        rig.translate(15.2f - recoilBack, -5.4f + bobY - eqCurve * 4.4f, 4.8f + bobR)
        rig.rotateY(0.08f - eqCurve * 0.32f)
        rig.rotateZ(recoilAnim * 0.08f - eqCurve * 0.44f - reloadCurve * 0.16f)
        rig.rotateX(reloadCurve * 0.42f)

        // Active 3D weapon
        drawWeaponInRig(rig, props, tex, weaponId, 0.72f, muzzleFlash, false)

        // Right sculpted sleeve + SSS forearm + articulated trigger hand seated on pistol grip
        rig.push()
        rig.translate(-1.4f, -2.0f, 0.2f)
        rig.rotateY(0.24f)
        rig.rotateZ(0.22f)
        rig.push()
        rig.translate(-6.4f, -0.4f, 0.6f)
        rig.rotateZ(PI.toFloat() * 0.5f)
        rig.draw(props.capsule, 0f, 0f, 0f, 2.75f, 5.4f, 2.75f, bodyColor, tex.camo, matFabric)
        rig.pop()
        rig.push()
        rig.translate(-2.2f, -0.1f, 0.2f)
        rig.rotateZ(PI.toFloat() * 0.5f)
        rig.draw(props.capsule, 0f, 0f, 0f, 2.35f, 4.6f, 2.35f, cSkinDark, tex.stucco, matSkin)
        rig.pop()
        drawArticulatedHand(
            rig = rig,
            props = props,
            tex = tex,
            isRight = true,
            lodLevel = 0,
            wristYaw = -0.18f,
            wristRoll = 0.08f,
            wristPitch = 0.14f,
            fingerCurl = 1.08f,
            indexCurl = (0.24f + recoilAnim * 0.78f).coerceIn(0.18f, 1.25f),
            thumbSpread = 0.34f,
            hitFlash = false,
            scale = 0.86f,
        )
        rig.pop()

        // Left sculpted sleeve + SSS forearm + articulated support hand gripping foregrip / swapping mag
        val supportF = if (isPistol) -0.4f else 7.6f
        val supportY = (if (isPistol) -2.1f else -1.2f) - reloadCurve * 4.8f
        val supportR = if (isPistol) -0.5f else -0.2f
        rig.push()
        rig.translate(supportF, supportY, supportR)
        rig.rotateY(-0.56f + reloadCurve * 0.22f)
        rig.rotateZ(0.28f - reloadCurve * 0.45f)
        rig.push()
        rig.translate(-6.8f, -0.5f, -0.5f)
        rig.rotateZ(PI.toFloat() * 0.5f)
        rig.draw(props.capsule, 0f, 0f, 0f, 2.65f, 5.6f, 2.65f, bodyColor, tex.camo, matFabric)
        rig.pop()
        rig.push()
        rig.translate(-2.3f, -0.1f, -0.2f)
        rig.rotateZ(PI.toFloat() * 0.5f)
        rig.draw(props.capsule, 0f, 0f, 0f, 2.25f, 4.8f, 2.25f, cSkinDark, tex.stucco, matSkin)
        rig.pop()
        drawArticulatedHand(
            rig = rig,
            props = props,
            tex = tex,
            isRight = false,
            lodLevel = 0,
            wristYaw = 0.28f,
            wristRoll = if (isPistol) -0.42f else -0.82f,
            wristPitch = 0.10f + reloadCurve * 0.22f,
            fingerCurl = (if (isPistol) 0.90f else 0.76f) - reloadCurve * 0.38f,
            indexCurl = (if (isPistol) 0.82f else 0.68f) - reloadCurve * 0.35f,
            thumbSpread = 0.38f,
            hitFlash = false,
            scale = 0.84f,
        )
        rig.pop()
    }
}
