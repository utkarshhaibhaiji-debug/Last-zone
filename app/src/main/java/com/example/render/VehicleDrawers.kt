package com.example.render

import com.example.game.Combatant
import com.example.game.Vehicle
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Full 3D PBR material descriptor passed to the shader per draw call.
 */
internal data class PbrMat(
    val metal: Float = 0f,
    val rough: Float = 0.72f,
    val coat: Float = 0f,
    val texMix: Float = 0.08f,
    val alpha: Float = 1f,
    val sss: Float = 0f,
    val aniso: Float = 0f,
    val rim: Float = 0f,
)

internal interface VehicleDrawOps {
    fun drawPart(
        mesh: GpuMesh,
        ox: Float, oz: Float, ang: Float,
        f: Float, r: Float, y: Float,
        sx: Float, sy: Float, sz: Float,
        col: FloatArray,
        textureId: Int,
        mat: PbrMat,
        pitchZ: Float = 0f,
        rollX: Float = 0f,
        yawY: Float = 0f,
        spinY: Float = 0f,
    )

    fun drawGroundShadow(
        ox: Float, oz: Float, ang: Float,
        rx: Float, rz: Float,
        alpha: Float,
        textureId: Int,
    )
}

/**
 * High-detail PBR vehicle drawers:
 * - Kora Hatch compact car (metallic clearcoat paint, chrome trim, sloped glass, alloy wheels)
 * - Mule Cargo moped (spoked wheels, steerable forks, engine, heavy steel rack, wooden crate & panniers)
 * - Sand Viper desert buggy (tubular steel roll cage, coilover suspension, exposed engine, knobby beadlock wheels)
 */
internal object VehicleDrawers {
    private const val HALF_PI = (PI * 0.5).toFloat()

    // Core calibrated PBR materials
    private val matPaint = PbrMat(metal = 0.42f, rough = 0.24f, coat = 0.96f, texMix = 0.16f)
    private val matPaintAccent = PbrMat(metal = 0.36f, rough = 0.28f, coat = 0.85f, texMix = 0.14f)
    private val matChrome = PbrMat(metal = 0.98f, rough = 0.08f, coat = 0.25f, texMix = 0.04f)
    private val matBrushedSteel = PbrMat(metal = 0.88f, rough = 0.30f, coat = 0.08f, texMix = 0.36f)
    private val matDarkSteel = PbrMat(metal = 0.78f, rough = 0.38f, coat = 0.0f, texMix = 0.20f)
    private val matAlloyGold = PbrMat(metal = 0.92f, rough = 0.20f, coat = 0.40f, texMix = 0.10f)
    private val matEngineAlum = PbrMat(metal = 0.86f, rough = 0.34f, coat = 0.0f, texMix = 0.38f)
    private val matGlass = PbrMat(metal = 0.10f, rough = 0.05f, coat = 1.00f, texMix = 0.0f, alpha = 0.36f)
    private val matMirror = PbrMat(metal = 0.98f, rough = 0.04f, coat = 0.50f, texMix = 0.0f)
    private val matTire = PbrMat(metal = 0.0f, rough = 0.86f, coat = 0.0f, texMix = 0.48f)
    private val matRubber = PbrMat(metal = 0.0f, rough = 0.82f, coat = 0.0f, texMix = 0.12f)
    private val matPlasticTrim = PbrMat(metal = 0.0f, rough = 0.58f, coat = 0.06f, texMix = 0.08f)
    private val matSeat = PbrMat(metal = 0.0f, rough = 0.66f, coat = 0.12f, texMix = 0.14f)
    private val matCrateWood = PbrMat(metal = 0.0f, rough = 0.76f, coat = 0.0f, texMix = 0.78f)
    private val matGrille = PbrMat(metal = 0.45f, rough = 0.42f, coat = 0.0f, texMix = 0.82f)
    private val matLamp = PbrMat(metal = 0.15f, rough = 0.08f, coat = 1.00f, texMix = 0.0f)
    private val matPlate = PbrMat(metal = 0.12f, rough = 0.42f, coat = 0.25f, texMix = 0.05f)
    private val matInterior = PbrMat(metal = 0.0f, rough = 0.74f, coat = 0.0f, texMix = 0.05f)
    private val matBrakeDisc = PbrMat(metal = 0.92f, rough = 0.26f, coat = 0.0f, texMix = 0.30f)

    // Calibrated PBR albedo swatches (slightly darkened so metallic specular pops naturally)
    private val cChrome = floatArrayOf(0.88f, 0.90f, 0.93f)
    private val cSteel = floatArrayOf(0.56f, 0.59f, 0.63f)
    private val cDarkSteel = floatArrayOf(0.20f, 0.22f, 0.25f)
    private val cEngineAlum = floatArrayOf(0.68f, 0.69f, 0.68f)
    private val cExhaust = floatArrayOf(0.22f, 0.21f, 0.20f)
    private val cBumper = floatArrayOf(0.11f, 0.12f, 0.13f)
    private val cTire = floatArrayOf(0.11f, 0.11f, 0.12f)
    private val cSidewall = floatArrayOf(0.08f, 0.08f, 0.09f)
    private val cSeat = floatArrayOf(0.13f, 0.13f, 0.15f)
    private val cGlass = floatArrayOf(0.12f, 0.22f, 0.32f)
    private val cMirror = floatArrayOf(0.82f, 0.88f, 0.92f)
    private val cInterior = floatArrayOf(0.10f, 0.11f, 0.12f)
    private val cHeadlight = floatArrayOf(1.00f, 0.96f, 0.80f)
    private val cAmber = floatArrayOf(0.98f, 0.58f, 0.10f)
    private val cTaillight = floatArrayOf(0.94f, 0.12f, 0.12f)
    private val cReverse = floatArrayOf(0.95f, 0.95f, 0.96f)
    private val cPlate = floatArrayOf(0.94f, 0.93f, 0.86f)
    private val cGold = floatArrayOf(0.92f, 0.72f, 0.22f)
    private val cSpringRed = floatArrayOf(0.86f, 0.16f, 0.14f)
    private val cCrate = floatArrayOf(0.76f, 0.56f, 0.34f)
    private val cStrap = floatArrayOf(0.16f, 0.18f, 0.20f)
    private val cRotor = floatArrayOf(0.66f, 0.68f, 0.72f)
    private val cCaliper = floatArrayOf(0.80f, 0.14f, 0.14f)
    private val cGrille = floatArrayOf(0.28f, 0.30f, 0.33f)
    private val cMud = floatArrayOf(0.30f, 0.24f, 0.17f)
    private val cSeam = floatArrayOf(0.09f, 0.10f, 0.11f)
    private val matMud = PbrMat(metal = 0.0f, rough = 0.94f, coat = 0.0f, texMix = 0.72f)

    // Reusable static arrays to prevent per-frame GC allocations
    private val sides = floatArrayOf(-1f, 1f)
    private val axlesSuv = floatArrayOf(22.2f, -22.2f)
    private val axlesBuggy = floatArrayOf(23.0f, -23.0f)
    private val crateEnds = floatArrayOf(-20.6f, -35.4f)
    private val crateStraps = floatArrayOf(-24.2f, -31.8f)

    // Mule Cargo moped geometry constants shared between steered handlebar and seated rider IK
    internal const val MULE_STEER_PIVOT_F = 14.8f
    internal const val MULE_GRIP_LOCAL_DF = -3.6f
    internal const val MULE_GRIP_HALF_SPAN = 10.6f
    internal const val MULE_GRIP_H = 31.2f
    internal const val MULE_SEAT_TOP_H = 24.2f
    internal const val MULE_HIP_F = -4.8f
    internal const val MULE_HIP_H = 25.8f
    internal const val MULE_FOOT_F = 4.6f
    internal const val MULE_FOOT_HALF_SPAN = 7.2f
    internal const val MULE_FOOT_H = 10.8f
    internal const val MULE_CRATE_CENTER_F = -28.0f
    internal const val MULE_CRATE_LENGTH = 15.2f

    // Kora Hatch driver seat, rotating steering wheel & pedal coordinates (shared with character.glb IK)
    internal const val KORA_HIP_F = -2.4f
    internal const val KORA_HIP_H = 12.6f
    internal const val KORA_HIP_R = -6.8f
    internal const val KORA_WHEEL_F = 6.2f
    internal const val KORA_WHEEL_H = 20.4f
    internal const val KORA_WHEEL_R = -6.8f
    internal const val KORA_WHEEL_RADIUS = 2.9f
    internal const val KORA_WHEEL_TILT = 0.42f
    internal const val KORA_PEDAL_F = 10.6f
    internal const val KORA_PEDAL_H = 9.8f

    // Sand Viper Buggy driver bucket seat, rotating steering wheel & pedal coordinates (shared with character.glb IK)
    internal const val BUGGY_HIP_F = -3.6f
    internal const val BUGGY_HIP_H = 15.6f
    internal const val BUGGY_HIP_R = -6.4f
    internal const val BUGGY_WHEEL_F = 6.8f
    internal const val BUGGY_WHEEL_H = 20.6f
    internal const val BUGGY_WHEEL_R = -6.4f
    internal const val BUGGY_WHEEL_RADIUS = 2.6f
    internal const val BUGGY_WHEEL_TILT = 0.45f
    internal const val BUGGY_PEDAL_F = 10.8f
    internal const val BUGGY_PEDAL_H = 11.4f

    // Reusable rider scratch buffers (zero per-frame allocations)
    private val riderGrip = FloatArray(3)
    private val riderJoint = FloatArray(3)
    private val riderShoulder = FloatArray(3)
    private val cSkin = floatArrayOf(0.84f, 0.65f, 0.50f)
    private val cGlove = floatArrayOf(0.14f, 0.14f, 0.16f)
    private val cBoot = floatArrayOf(0.12f, 0.10f, 0.09f)
    private val cVisor = floatArrayOf(0.08f, 0.12f, 0.16f)
    private val matCloth = PbrMat(metal = 0.0f, rough = 0.84f, coat = 0.0f, texMix = 0.35f)
    private val matSkin = PbrMat(metal = 0.0f, rough = 0.62f, coat = 0.0f, texMix = 0.05f, sss = 0.35f)
    private val matHelmet = PbrMat(metal = 0.25f, rough = 0.26f, coat = 0.82f, texMix = 0.08f)

    /**
     * Exact chassis-local position (forward, up, right) of the Mule handlebar grip
     * after rotating the steered front assembly around MULE_STEER_PIVOT_F by `steer`.
     */
    internal fun muleSteerGripPoint(steer: Float, sideSign: Float, out: FloatArray) {
        val df = MULE_GRIP_LOCAL_DF
        val dr = sideSign * MULE_GRIP_HALF_SPAN
        val c = cos(steer)
        val s = sin(steer)
        out[0] = MULE_STEER_PIVOT_F + df * c + dr * s
        out[1] = MULE_GRIP_H
        out[2] = -df * s + dr * c
    }

    /**
     * Returns whether the seated Mule rider should be rendered in third-person.
     * Hides only the local player in FPP so the camera is never inside the rider's head.
     */
    internal fun shouldShowMuleRider(
        hasDriver: Boolean,
        driverIsPlayer: Boolean,
        isLobby: Boolean,
        freeCam: Boolean,
        fpp: Boolean,
    ): Boolean = hasDriver && !(driverIsPlayer && !isLobby && !freeCam && fpp)

    /**
     * Exact 2-bone analytic IK solver in chassis-local (f, h, r) coordinates.
     */
    internal fun solveTwoBoneIk(
        rootF: Float, rootH: Float, rootR: Float,
        tgtF: Float, tgtH: Float, tgtR: Float,
        l1: Float, l2: Float,
        poleF: Float, poleH: Float, poleR: Float,
        outJoint: FloatArray,
    ) {
        val vx = tgtF - rootF
        val vy = tgtH - rootH
        val vz = tgtR - rootR
        val rawD = sqrt(vx * vx + vy * vy + vz * vz)
        val maxD = (l1 + l2) - 0.08f
        val minD = kotlin.math.abs(l1 - l2) + 0.08f
        val d = rawD.coerceIn(minD, maxD)
        val invD = if (rawD > 0.0001f) 1f / rawD else 1f
        val ux = vx * invD
        val uy = vy * invD
        val uz = vz * invD
        val a = (l1 * l1 - l2 * l2 + d * d) / (2f * d)
        val hSq = (l1 * l1 - a * a).coerceAtLeast(0f)
        val h = sqrt(hSq)
        val dot = poleF * ux + poleH * uy + poleR * uz
        var px = poleF - dot * ux
        var py = poleH - dot * uy
        var pz = poleR - dot * uz
        val pLen = sqrt(px * px + py * py + pz * pz)
        if (pLen > 0.0001f) {
            val invP = 1f / pLen
            px *= invP; py *= invP; pz *= invP
        } else {
            px = 1f; py = 0f; pz = 0f
        }
        outJoint[0] = rootF + ux * a + px * h
        outJoint[1] = rootH + uy * a + py * h
        outJoint[2] = rootR + uz * a + pz * h
    }

    private fun drawSegment(
        rig: BoneRig,
        mesh: GpuMesh,
        f0: Float, h0: Float, r0: Float,
        f1: Float, h1: Float, r1: Float,
        diaF: Float, diaR: Float,
        col: FloatArray,
        texId: Int,
        mat: PbrMat,
    ) {
        val df = f1 - f0
        val dh = h1 - h0
        val dr = r1 - r0
        val len = sqrt(df * df + dh * dh + dr * dr)
        if (len < 0.05f) return
        val horiz = hypot(df, dr)
        val yaw = if (horiz > 0.0001f) atan2(-dr, df) else 0f
        val tilt = -atan2(horiz, dh)
        rig.push()
        rig.translate((f0 + f1) * 0.5f, (h0 + h1) * 0.5f, (r0 + r1) * 0.5f)
        if (yaw != 0f) rig.rotateY(yaw)
        if (tilt != 0f) rig.rotateZ(tilt)
        rig.draw(mesh, 0f, 0f, 0f, diaF, len, diaR, col, texId, mat)
        rig.pop()
    }

    fun drawKoraHatch(
        ops: VehicleDrawOps,
        box: GpuMesh,
        cyl: GpuMesh,
        wheel: GpuMesh,
        tex: ProceduralTextures,
        v: Vehicle,
        simpleLod: Boolean = false,
        chamfer: GpuMesh = box,
        capsule: GpuMesh = box,
        suspBounce: Float = 0f,
    ) {
        val x = v.x
        val y = v.y
        val ang = v.ang
        val body = v.color
        val steer = v.steerAng
        val spin = v.wheelSpin

        fun b(
            f: Float, r: Float, h: Float,
            sx: Float, sy: Float, sz: Float,
            col: FloatArray, texId: Int = tex.metalPaint, mat: PbrMat = matPaint,
            pz: Float = 0f, rx: Float = 0f, yw: Float = 0f,
        ) = ops.drawPart(box, x, y, ang, f, r, h, sx, sy, sz, col, texId, mat, pz, rx, yw)

        fun rb(
            f: Float, r: Float, h: Float,
            sx: Float, sy: Float, sz: Float,
            col: FloatArray, texId: Int = tex.metalPaint, mat: PbrMat = matPaint,
            pz: Float = 0f, rx: Float = 0f, yw: Float = 0f,
        ) = ops.drawPart(chamfer, x, y, ang, f, r, h, sx, sy, sz, col, texId, mat, pz, rx, yw)

        fun c(
            f: Float, r: Float, h: Float,
            dia: Float, len: Float,
            col: FloatArray, texId: Int = tex.brushedMetal, mat: PbrMat = matChrome,
            pz: Float = 0f, rx: Float = 0f, yw: Float = 0f, sp: Float = 0f,
        ) = ops.drawPart(cyl, x, y, ang, f, r, h, dia, len, dia, col, texId, mat, pz, rx, yw, sp)

        ops.drawGroundShadow(x, y, ang, 43f, 27f, 0.44f, tex.stucco)

        // Underbody chassis pan & wheel well arch liners
        b(0f, 0f, 7.2f, 68f, 3.0f, 33f, cBumper, tex.asphalt, matPlasticTrim)
        b(-0.5f, 0f, 10.6f, 31f, 4.6f, 36.2f, cBumper, tex.asphalt, matPlasticTrim)

        // Sculpted rounded front & rear bumpers with molded end caps & lower skid guard
        rb(35.8f, 0f, 9.4f, 6.8f, 6.8f, 37.2f, cBumper, tex.stucco, matPlasticTrim)
        rb(38.5f, 0f, 10.0f, 2.4f, 3.0f, 34.4f, cSteel, tex.brushedMetal, matBrushedSteel)
        b(38.8f, 0f, 7.2f, 1.8f, 2.2f, 22f, cChrome, tex.brushedMetal, matChrome)
        rb(-36.4f, 0f, 9.8f, 6.4f, 6.8f, 36.8f, cBumper, tex.stucco, matPlasticTrim)
        rb(-38.7f, 0f, 10.2f, 2.4f, 3.0f, 33.8f, cSteel, tex.brushedMetal, matBrushedSteel)
        b(-39.0f, 0f, 7.5f, 1.6f, 2.0f, 20f, cChrome, tex.brushedMetal, matChrome)

        // Main rounded metallic hatchback/SUV lower body & mud-weathered rocker skirts
        rb(-1.0f, 0f, 15.8f, 74.0f, 10.6f, 36.4f, body, tex.metalPaint, matPaint)
        // Lower mud/grime splash band along both flanks and rear apron
        b(0f, -18.0f, 11.4f, 34f, 2.3f, 1.6f, body, tex.metalPaint, matPaint)
        b(0f, 18.0f, 11.4f, 34f, 2.3f, 1.6f, body, tex.metalPaint, matPaint)
        if (!simpleLod) {
            b(-1.0f, -18.18f, 11.8f, 52f, 1.8f, 0.55f, cMud, tex.terrainDirt, matMud)
            b(-1.0f, 18.18f, 11.8f, 52f, 1.8f, 0.55f, cMud, tex.terrainDirt, matMud)
            b(-36.8f, 0f, 11.4f, 0.8f, 2.6f, 33.2f, cMud, tex.terrainDirt, matMud)
            // Crisp dark door seam lines
            for (side in sides) {
                b(9.8f, side * 18.22f, 16.2f, 0.55f, 8.8f, 0.45f, cSeam, tex.stucco, matPlasticTrim)
                b(-6.2f, side * 18.22f, 16.2f, 0.55f, 8.8f, 0.45f, cSeam, tex.stucco, matPlasticTrim)
                b(-22.0f, side * 18.22f, 16.2f, 0.55f, 8.6f, 0.45f, cSeam, tex.stucco, matPlasticTrim)
            }
        }
        b(-1.0f, -17.95f, 17.8f, 68f, 1.1f, 0.9f, body, tex.metalPaint, matPaint)
        b(-1.0f, 17.95f, 17.8f, 68f, 1.1f, 0.9f, body, tex.metalPaint, matPaint)
        // Side black protective door molding strip
        b(0f, -18.05f, 13.8f, 35f, 1.5f, 0.9f, cBumper, tex.stucco, matPlasticTrim)
        b(0f, 18.05f, 13.8f, 35f, 1.5f, 0.9f, cBumper, tex.stucco, matPlasticTrim)
        // Dark wheel-well housings & rounded fender lip flares so round tires sit recessed
        for (fi in axlesSuv.indices) {
            val af = axlesSuv[fi]
            val cL = v.wheelComp[fi * 2]
            val cR = v.wheelComp[fi * 2 + 1]
            b(af, -15.4f, 12.8f, 17.4f, 8.2f, 6.8f, cInterior, tex.asphalt, matRubber)
            b(af, 15.4f, 12.8f, 17.4f, 8.2f, 6.8f, cInterior, tex.asphalt, matRubber)
            ops.drawPart(wheel, x, y, ang, af, -17.6f, 10.6f, 18.6f, 17.0f, 2.6f, body, tex.metalPaint, matPaint)
            ops.drawPart(wheel, x, y, ang, af, 17.6f, 10.6f, 18.6f, 17.0f, 2.6f, body, tex.metalPaint, matPaint)
            // Visible suspension coilover struts inside arches flexing per wheel
            if (!simpleLod) {
                for (si in sides.indices) {
                    val side = sides[si]
                    val wc = if (si == 0) cL else cR
                    val strutLen = (7.6f - wc * 0.65f).coerceIn(4.8f, 10.8f)
                    c(af, side * 14.2f, 12.6f - wc * 0.35f, 1.6f, strutLen, cDarkSteel, tex.brushedMetal, matDarkSteel)
                }
            }
        }

        // Sloped rounded metallic bonnet / hood with sculpted center bulge
        rb(23.8f, 0f, 19.9f, 25.0f, 3.8f, 34.0f, body, tex.metalPaint, matPaint, pz = -0.14f)
        rb(22.2f, 0f, 21.5f, 17.5f, 1.8f, 16.4f, body, tex.metalPaint, matPaint, pz = -0.14f)
        // Hood front cowl vent strip & windshield wiper blades
        if (!simpleLod) {
            b(12.2f, 0f, 21.8f, 3.2f, 1.4f, 29.0f, cBumper, tex.grilleMesh, matGrille)
            b(11.6f, -6.2f, 22.8f, 1.1f, 0.9f, 9.2f, cBumper, tex.stucco, matPlasticTrim, yw = 0.25f)
            b(11.6f, 4.8f, 22.8f, 1.1f, 0.9f, 9.2f, cBumper, tex.stucco, matPlasticTrim, yw = 0.25f)
        }

        // Front radiator grille, chrome mustache bar & emblem
        b(35.8f, 0f, 13.8f, 1.8f, 4.8f, 17.6f, cGrille, tex.grilleMesh, matGrille)
        if (!simpleLod) {
            b(36.6f, 0f, 14.9f, 1.0f, 1.1f, 16.4f, cChrome, tex.brushedMetal, matChrome)
            b(36.9f, 0f, 14.9f, 0.9f, 2.7f, 2.8f, cChrome, tex.brushedMetal, matChrome)
            // Lower bumper intake slot & genuinely round chrome fog lamp bezels (using wheel mesh)
            b(39.1f, 0f, 9.4f, 1.0f, 2.8f, 14.5f, cBumper, tex.grilleMesh, matGrille)
            for (side in sides) {
                ops.drawPart(wheel, x, y, ang, 39.2f, side * 12.8f, 9.4f, 3.2f, 3.2f, 1.4f, cChrome, tex.brushedMetal, matChrome, yawY = HALF_PI)
                ops.drawPart(wheel, x, y, ang, 39.6f, side * 12.8f, 9.4f, 2.2f, 2.2f, 0.9f, cHeadlight, tex.stucco, matLamp, yawY = HALF_PI)
                // Sculpted headlight clusters (chrome reflector + warm-white glowing lens + amber turn signal)
                b(35.8f, side * 12.4f, 15.6f, 2.8f, 4.0f, 7.2f, cChrome, tex.brushedMetal, matChrome)
                b(36.9f, side * 11.6f, 15.6f, 1.2f, 3.1f, 5.2f, cHeadlight, tex.stucco, matLamp)
                b(36.7f, side * 15.2f, 15.6f, 1.6f, 3.1f, 1.8f, cAmber, tex.stucco, matLamp)
            }
        } else {
            for (side in sides) {
                b(36.6f, side * 12.2f, 15.6f, 1.6f, 3.2f, 6.4f, cHeadlight, tex.stucco, matLamp)
            }
        }
        // Front license plate
        b(39.2f, 0f, 11.4f, 0.9f, 2.8f, 9.2f, cPlate, tex.stucco, matPlate)

        // Subtle interior dashboard, steering column/wheel & twin front headrests visible through glass
        b(9.2f, 0f, 21.8f, 8.2f, 5.2f, 28.0f, cInterior, tex.stucco, matInterior)
        if (!simpleLod) {
            c(7.8f, KORA_WHEEL_R, 20.8f, 1.0f, 4.6f, cDarkSteel, tex.brushedMetal, matDarkSteel, pz = HALF_PI + 0.35f)
            ops.drawPart(
                wheel, x, y, ang, KORA_WHEEL_F, KORA_WHEEL_R, KORA_WHEEL_H,
                KORA_WHEEL_RADIUS * 2f, KORA_WHEEL_RADIUS * 2f, 1.0f,
                cSeat, tex.stucco, matRubber,
                yawY = HALF_PI, rollX = KORA_WHEEL_TILT, pitchZ = steer * 1.35f,
            )
        }
        b(-2.0f, -7.2f, 25.0f, 3.6f, 4.8f, 5.2f, cSeat, tex.stucco, matSeat)
        b(-2.0f, 7.2f, 25.0f, 3.6f, 4.8f, 5.2f, cSeat, tex.stucco, matSeat)

        // Sloped tinted windshield & rear hatchback window (mirror-like clearcoat glass!)
        b(10.0f, 0f, 28.2f, 1.8f, 14.6f, 29.8f, cGlass, tex.stucco, matGlass, pz = 0.42f)
        b(-29.2f, 0f, 28.0f, 1.8f, 14.2f, 29.8f, cGlass, tex.stucco, matGlass, pz = -0.34f)
        // Side greenhouse glass windows
        b(-8.6f, -15.3f, 27.8f, 35.8f, 12.2f, 1.4f, cGlass, tex.stucco, matGlass)
        b(-8.6f, 15.3f, 27.8f, 35.8f, 12.2f, 1.4f, cGlass, tex.stucco, matGlass)

        // Angled painted A-pillars, B-pillars, C-pillars framing glass
        for (side in sides) {
            b(9.9f, side * 15.4f, 28.0f, 2.6f, 14.8f, 2.4f, body, tex.metalPaint, matPaint, pz = 0.42f)
            b(-6.2f, side * 15.55f, 27.6f, 2.6f, 13.0f, 1.9f, cBumper, tex.stucco, matPlasticTrim)
            b(-26.8f, side * 15.4f, 27.8f, 4.6f, 14.0f, 2.6f, body, tex.metalPaint, matPaint, pz = -0.26f)
            if (!simpleLod) {
                // Body-colored side wing mirrors on black stalks + reflective mirror face
                b(10.2f, side * 17.6f, 21.8f, 1.8f, 1.8f, 3.0f, cBumper, tex.stucco, matPlasticTrim)
                b(10.0f, side * 19.6f, 22.8f, 3.2f, 2.7f, 4.0f, body, tex.metalPaint, matPaint)
                b(8.4f, side * 19.7f, 22.8f, 0.5f, 2.1f, 3.2f, cMirror, tex.stucco, matMirror)
                // 4 gleaming chrome door handles
                b(1.8f, side * 18.25f, 18.0f, 4.0f, 0.9f, 1.1f, cChrome, tex.brushedMetal, matChrome)
                b(-14.2f, side * 18.25f, 18.0f, 4.0f, 0.9f, 1.1f, cChrome, tex.brushedMetal, matChrome)
            }
        }
        // Metallic painted rounded roof + brushed chrome roof rack rails + antenna
        rb(-9.6f, 0f, 34.4f, 39.2f, 3.4f, 31.8f, body, tex.metalPaint, matPaint)
        if (!simpleLod) {
            b(-22.5f, 17.9f, 18.6f, 4.4f, 3.8f, 0.8f, body, tex.metalPaint, matPaintAccent)
            rb(-9.6f, 0f, 35.8f, 34.8f, 1.6f, 26.8f, body, tex.metalPaint, matPaint)
            for (side in sides) {
                c(-9.8f, side * 11.8f, 37.0f, 1.2f, 29.0f, cChrome, tex.brushedMetal, matChrome, pz = HALF_PI)
                b(2.2f, side * 11.8f, 36.1f, 2.6f, 1.9f, 1.5f, cBumper, tex.stucco, matPlasticTrim)
                b(-21.8f, side * 11.8f, 36.1f, 2.6f, 1.9f, 1.5f, cBumper, tex.stucco, matPlasticTrim)
            }
            c(-2.0f, 0f, 38.4f, 0.45f, 7.6f, cDarkSteel, tex.brushedMetal, matDarkSteel, pz = 0.42f)
        }

        // Rear hatchback tailgate, chrome garnish strip, plate, rear wiper & vertical taillights
        b(-35.6f, 0f, 17.6f, 2.8f, 11.4f, 34.2f, body, tex.metalPaint, matPaint)
        if (!simpleLod) {
            b(-37.2f, 0f, 17.4f, 1.0f, 1.5f, 12.6f, cChrome, tex.brushedMetal, matChrome)
            b(-37.1f, 0f, 12.8f, 1.0f, 3.0f, 9.6f, cPlate, tex.stucco, matPlate)
            b(-32.2f, 2.4f, 23.0f, 0.9f, 0.8f, 8.2f, cBumper, tex.stucco, matPlasticTrim)
            for (side in sides) {
                b(-36.4f, side * 13.8f, 18.6f, 2.4f, 6.2f, 4.4f, cTaillight, tex.stucco, matLamp)
                b(-37.1f, side * 13.8f, 17.2f, 1.2f, 1.4f, 3.4f, cAmber, tex.stucco, matLamp)
                b(-37.1f, side * 13.8f, 15.8f, 1.2f, 1.1f, 3.0f, cReverse, tex.stucco, matLamp)
            }
            // Chrome rear exhaust tailpipe
            c(-38.0f, 9.6f, 6.8f, 2.5f, 7.5f, cChrome, tex.brushedMetal, matChrome, pz = HALF_PI)
        } else {
            for (side in sides) {
                b(-36.4f, side * 13.8f, 18.2f, 2.4f, 5.8f, 4.4f, cTaillight, tex.stucco, matLamp)
            }
        }

        // 4 round spinning rubber wheels with independent per-wheel spring-damper travel
        for (fi in axlesSuv.indices) {
            val fOff = axlesSuv[fi]
            val st = if (fi == 0) steer else 0f
            for (si in sides.indices) {
                val side = sides[si]
                val wc = v.wheelComp[fi * 2 + si]
                drawDetailedWheel(
                    ops, box, wheel, tex,
                    x, y, ang,
                    fOff, side * 17.2f, 8.4f + wc - v.suspHeave * 0.5f,
                    radius = 8.4f, width = 5.8f, sideSign = side,
                    steer = st, spin = spin,
                    rimCol = cChrome, rimMat = matChrome, spokeCount = 5, hasDisc = !simpleLod,
                    simpleLod = simpleLod,
                )
            }
        }
    }

    fun drawMuleCargoMoped(
        ops: VehicleDrawOps,
        box: GpuMesh,
        cyl: GpuMesh,
        wheel: GpuMesh,
        tex: ProceduralTextures,
        v: Vehicle,
        simpleLod: Boolean = false,
        chamfer: GpuMesh = box,
        capsule: GpuMesh = box,
        suspBounce: Float = 0f,
        rig: BoneRig? = null,
        showRider: Boolean = false,
    ) {
        val x = v.x
        val y = v.y
        val ang = v.ang
        val body = v.color
        val steer = v.steerAng
        val spin = v.wheelSpin

        fun b(
            f: Float, r: Float, h: Float,
            sx: Float, sy: Float, sz: Float,
            col: FloatArray, texId: Int = tex.metalPaint, mat: PbrMat = matPaint,
            pz: Float = 0f, rx: Float = 0f, yw: Float = 0f,
        ) = ops.drawPart(box, x, y, ang, f, r, h, sx, sy, sz, col, texId, mat, pz, rx, yw)

        fun rb(
            f: Float, r: Float, h: Float,
            sx: Float, sy: Float, sz: Float,
            col: FloatArray, texId: Int = tex.metalPaint, mat: PbrMat = matPaint,
            pz: Float = 0f, rx: Float = 0f, yw: Float = 0f,
        ) = ops.drawPart(chamfer, x, y, ang, f, r, h, sx, sy, sz, col, texId, mat, pz, rx, yw)

        fun c(
            f: Float, r: Float, h: Float,
            dia: Float, len: Float,
            col: FloatArray, texId: Int = tex.brushedMetal, mat: PbrMat = matChrome,
            pz: Float = 0f, rx: Float = 0f, yw: Float = 0f, sp: Float = 0f,
        ) = ops.drawPart(cyl, x, y, ang, f, r, h, dia, len, dia, col, texId, mat, pz, rx, yw, sp)

        ops.drawGroundShadow(x, y, ang, 38f, 16f, 0.44f, tex.stucco)

        // Clamp wheel travel so tires stay cleanly grounded and never clip into ground or fenders
        val wFront = (v.wheelComp[0] - v.suspHeave * 0.45f).coerceIn(-1.2f, 2.2f)
        val wRear = (v.wheelComp[2] - v.suspHeave * 0.45f).coerceIn(-1.2f, 2.2f)

        // Rear spoked wheel fixed to swingarm
        drawDetailedWheel(
            ops, box, wheel, tex,
            x, y, ang, -20.5f, 0f, 9.2f + wRear,
            radius = 9.2f, width = 4.1f, sideSign = 1f,
            steer = 0f, spin = spin,
            rimCol = cChrome, rimMat = matChrome, spokeCount = 6, hasDisc = false, isMoped = true,
            simpleLod = simpleLod,
        )

        // Step-through tubular steel main spine & flat rubberized floorboard footrest deck
        c(2.0f, 0f, 10.6f, 3.0f, 24.0f, body, tex.metalPaint, matPaint, pz = HALF_PI + 0.14f)
        b(3.8f, 0f, 8.2f, 22.4f, 2.1f, 12.2f, body, tex.metalPaint, matPaint)
        b(3.8f, 0f, 9.6f, 20.6f, 1.0f, 13.0f, cBumper, tex.asphalt, matRubber)
        // Side footrest pegs aligned exactly with rider boot IK targets
        for (side in sides) {
            c(MULE_FOOT_F, side * MULE_FOOT_HALF_SPAN, 9.1f, 1.5f, 4.4f, cBumper, tex.stucco, matRubber, rx = HALF_PI)
            if (!simpleLod) {
                c(MULE_FOOT_F, side * 5.6f, 9.1f, 1.0f, 1.8f, cDarkSteel, tex.brushedMetal, matDarkSteel, rx = HALF_PI)
            }
        }
        // Side tubular steel crash/footguard bars & center stand
        if (!simpleLod) {
            for (side in sides) {
                c(11.5f, side * 7.8f, 12.6f, 1.2f, 10.0f, cChrome, tex.brushedMetal, matChrome, pz = 0.25f)
                c(5.0f, side * 7.8f, 8.0f, 1.2f, 14.0f, cChrome, tex.brushedMetal, matChrome, pz = HALF_PI)
            }
            c(-3.2f, -4.8f, 4.8f, 1.0f, 6.2f, cDarkSteel, tex.brushedMetal, matDarkSteel, pz = -0.55f)
            c(-3.2f, 4.8f, 4.8f, 1.0f, 6.2f, cDarkSteel, tex.brushedMetal, matDarkSteel, pz = -0.55f)
        }

        // === RIGIDLY PIVOTED FRONT STEERING ASSEMBLY ===
        // Front wheel, forks, fender, leg shield, headlamp, gauge pod, handlebars, grips & mirrors
        // all turn together around the steering column pivot (MULE_STEER_PIVOT_F, 0f).
        if (rig != null) {
            rig.push()
            rig.translate(MULE_STEER_PIVOT_F, 0f, 0f)
            rig.rotateY(steer)
            rig.translate(-MULE_STEER_PIVOT_F, 0f, 0f)
        }
        val partSteer = if (rig != null) 0f else steer

        drawDetailedWheel(
            ops, box, wheel, tex,
            x, y, ang, 21.0f, 0f, 9.2f + wFront,
            radius = 9.2f, width = 3.8f, sideSign = 1f,
            steer = partSteer, spin = spin,
            rimCol = cChrome, rimMat = matChrome, spokeCount = 6, hasDisc = false, isMoped = true,
            simpleLod = simpleLod,
        )

        // Front angled steering column & painted leg shield apron
        b(15.2f, 0f, 18.8f, 5.2f, 18.2f, 6.8f, body, tex.metalPaint, matPaint, pz = 0.28f, yw = partSteer)
        if (!simpleLod) {
            b(17.1f, 0f, 18.8f, 2.0f, 12.6f, 10.6f, body, tex.metalPaint, matPaint, pz = 0.28f, yw = partSteer)
            b(18.4f, 0f, 20.6f, 0.9f, 1.8f, 6.8f, cChrome, tex.brushedMetal, matChrome, pz = 0.28f, yw = partSteer)
        }

        // Twin telescopic chrome front forks + rubber dust boots + top steering triple clamp
        for (side in sides) {
            c(19.2f, side * 3.1f, 14.8f, 1.9f, 14.2f, cChrome, tex.brushedMetal, matChrome, pz = 0.28f, yw = partSteer)
            if (!simpleLod) {
                c(19.7f, side * 3.1f, 12.2f, 2.4f, 4.6f, cBumper, tex.stucco, matRubber, pz = 0.28f, yw = partSteer)
                c(21.0f, side * 3.1f, 9.2f + wFront, 2.2f, 1.6f, cDarkSteel, tex.brushedMetal, matDarkSteel, rx = HALF_PI, yw = partSteer)
            }
        }
        b(16.2f, 0f, 25.8f, 3.0f, 1.3f, 8.6f, cDarkSteel, tex.brushedMetal, matDarkSteel, yw = partSteer)

        // Curved painted metallic front mudguard fender hugging the wheel
        b(21.0f, 0f, 19.0f, 11.8f, 2.0f, 5.8f, body, tex.metalPaint, matPaint, pz = -0.05f, yw = partSteer)
        if (!simpleLod) {
            b(16.2f, 0f, 16.5f, 6.2f, 1.8f, 5.6f, body, tex.metalPaint, matPaint, pz = 0.72f, yw = partSteer)
            b(25.8f, 0f, 16.8f, 5.2f, 1.6f, 5.4f, body, tex.metalPaint, matPaint, pz = -0.68f, yw = partSteer)
        }

        // Classic round chrome headlamp bezel, glowing lens, amber indicators & speedometer pod
        ops.drawPart(wheel, x, y, ang, 20.6f, 0f, 24.4f, 6.6f, 6.6f, 5.0f, cChrome, tex.brushedMetal, matChrome, yawY = HALF_PI + partSteer)
        ops.drawPart(wheel, x, y, ang, 23.1f, 0f, 24.4f, 5.4f, 5.4f, 1.1f, cHeadlight, tex.stucco, matLamp, yawY = HALF_PI + partSteer)
        if (!simpleLod) {
            c(16.2f, 0f, 28.6f, 4.8f, 2.2f, cDarkSteel, tex.brushedMetal, matDarkSteel, pz = -0.45f, yw = partSteer)
            c(16.0f, 0f, 29.2f, 3.8f, 1.2f, cPlate, tex.stucco, matPlate, pz = -0.45f, yw = partSteer)
            for (side in sides) {
                c(19.8f, side * 5.2f, 23.8f, 0.9f, 3.4f, cDarkSteel, tex.brushedMetal, matDarkSteel, rx = HALF_PI, yw = partSteer)
                ops.drawPart(wheel, x, y, ang, 20.2f, side * 6.9f, 23.8f, 2.2f, 2.2f, 1.8f, cAmber, tex.stucco, matLamp, yawY = HALF_PI + partSteer)
            }
        }

        // Swept pull-back chrome handlebar, risers, rubber grips, brake levers & rear-view mirrors
        val gripF = MULE_STEER_PIVOT_F + MULE_GRIP_LOCAL_DF
        if (rig != null) {
            drawSegment(rig, cyl, 15.0f, 26.2f, -2.2f, gripF + 1.6f, MULE_GRIP_H - 0.6f, -3.4f, 1.4f, 1.4f, cChrome, tex.brushedMetal, matChrome)
            drawSegment(rig, cyl, 15.0f, 26.2f, 2.2f, gripF + 1.6f, MULE_GRIP_H - 0.6f, 3.4f, 1.4f, 1.4f, cChrome, tex.brushedMetal, matChrome)
            drawSegment(rig, cyl, gripF + 1.6f, MULE_GRIP_H - 0.6f, -3.4f, gripF, MULE_GRIP_H, -MULE_GRIP_HALF_SPAN, 1.5f, 1.5f, cChrome, tex.brushedMetal, matChrome)
            drawSegment(rig, cyl, gripF + 1.6f, MULE_GRIP_H - 0.6f, 3.4f, gripF, MULE_GRIP_H, MULE_GRIP_HALF_SPAN, 1.5f, 1.5f, cChrome, tex.brushedMetal, matChrome)
        } else {
            c(gripF, 0f, MULE_GRIP_H, 1.7f, 23.5f, cChrome, tex.brushedMetal, matChrome, rx = HALF_PI, yw = partSteer)
        }
        // Rubber grips, brake levers, stalk mirrors & reflective glass
        for (side in sides) {
            c(gripF, side * MULE_GRIP_HALF_SPAN, MULE_GRIP_H, 2.4f, 4.8f, cSeat, tex.stucco, matRubber, rx = HALF_PI, yw = partSteer)
            if (!simpleLod) {
                b(gripF + 1.5f, side * (MULE_GRIP_HALF_SPAN - 1.4f), MULE_GRIP_H - 0.6f, 1.0f, 0.7f, 4.2f, cChrome, tex.brushedMetal, matChrome, yw = partSteer)
                c(gripF + 0.6f, side * 8.2f, MULE_GRIP_H + 3.4f, 0.75f, 5.8f, cChrome, tex.brushedMetal, matChrome, rx = side * 0.24f, yw = partSteer)
                rb(gripF + 0.8f, side * 9.6f, MULE_GRIP_H + 6.4f, 1.2f, 2.4f, 4.0f, cDarkSteel, tex.brushedMetal, matDarkSteel, yw = partSteer)
                b(gripF + 0.1f, side * 9.6f, MULE_GRIP_H + 6.4f, 0.45f, 1.8f, 3.4f, cMirror, tex.stucco, matMirror, yw = partSteer)
            }
        }

        if (rig != null) {
            rig.pop()
        }

        // Exposed 100cc horizontal finned engine block, crankcase & chain cover
        b(-6.0f, 0f, 10.4f, 13.5f, 6.2f, 8.8f, cEngineAlum, tex.brushedMetal, matEngineAlum)
        if (!simpleLod) {
            c(-1.0f, 0f, 11.4f, 5.2f, 7.6f, cEngineAlum, tex.brushedMetal, matEngineAlum, pz = HALF_PI)
            b(-13.8f, -3.4f, 9.6f, 15.0f, 4.0f, 2.4f, body, tex.metalPaint, matPaintAccent)
            c(-7.2f, 5.4f, 10.2f, 0.9f, 5.0f, cChrome, tex.brushedMetal, matChrome, pz = 0.65f)
        }

        // Under-seat rounded metallic fuel tank with chrome cap & trim strip
        ops.drawPart(capsule, x, y, ang, -5.2f, 0f, 15.8f, 17.6f, 9.0f, 10.4f, body, tex.metalPaint, matPaint)
        if (!simpleLod) {
            c(-6.5f, 0f, 20.0f, 3.2f, 1.2f, cChrome, tex.brushedMetal, matChrome)
            for (side in sides) {
                b(-5.2f, side * 5.2f, 16.0f, 12.8f, 1.4f, 0.6f, cChrome, tex.brushedMetal, matChrome)
            }
        }

        // Thick contoured ribbed leatherette rider seat + chrome rear grab hoop
        rb(-5.4f, 0f, 22.0f, 16.4f, 4.4f, 10.8f, cSeat, tex.stucco, matSeat)
        if (!simpleLod) {
            // Subtle stitched seat ribbing
            for (rf in floatArrayOf(-10.2f, -7.2f, -4.2f, -1.2f)) {
                b(rf, 0f, 24.22f, 0.6f, 0.25f, 9.4f, cInterior, tex.stucco, matRubber)
            }
            b(-14.2f, 0f, 23.4f, 2.0f, 1.6f, 10.2f, cChrome, tex.brushedMetal, matChrome)
            for (side in sides) {
                c(-11.4f, side * 5.1f, 22.8f, 1.1f, 5.6f, cChrome, tex.brushedMetal, matChrome, pz = HALF_PI + 0.14f)
            }
        }

        // Painted rear mudguard fender & rear twin coilover shock absorbers
        b(-20.4f, 0f, 18.2f, 18.8f, 2.6f, 8.2f, body, tex.metalPaint, matPaint)
        if (!simpleLod) {
            b(-29.2f, 0f, 14.0f, 2.2f, 7.6f, 7.4f, cBumper, tex.stucco, matRubber, pz = 0.35f)
            for (side in sides) {
                c(-19.2f, side * 4.8f, 15.2f, 1.2f, 11.4f, cChrome, tex.brushedMetal, matChrome, pz = 0.28f)
                c(-19.0f, side * 4.8f, 16.2f, 2.3f, 6.2f, cSpringRed, tex.metalPaint, matPaintAccent, pz = 0.28f)
                c(-4.2f, side * 5.8f, 7.8f, 1.6f, 12.0f, cExhaust, tex.brushedMetal, matDarkSteel, pz = HALF_PI + 0.15f)
                c(-15.8f, side * 6.8f, 10.2f, 3.2f, 19.6f, cExhaust, tex.brushedMetal, matDarkSteel, pz = HALF_PI - 0.08f)
                c(-15.6f, side * 7.6f, 10.8f, 3.5f, 12.0f, cChrome, tex.brushedMetal, matChrome, pz = HALF_PI - 0.08f)
            }
        }

        // === CARGO RACK, SLATTED CRATE & PANNIERS SHIFTED CLEANLY BEHIND THE RIDER ===
        b(MULE_CRATE_CENTER_F, 0f, 20.4f, 17.6f, 1.6f, 15.6f, cSteel, tex.brushedMetal, matBrushedSteel)
        for (side in sides) {
            b(-26.8f, side * 9.6f, 16.4f, 12.6f, 7.6f, 4.2f, body, tex.metalPaint, matPaintAccent)
            if (!simpleLod) {
                c(-24.6f, side * 6.8f, 16.0f, 1.3f, 12.4f, cSteel, tex.brushedMetal, matBrushedSteel, pz = -0.35f)
                c(MULE_CRATE_CENTER_F, side * 7.8f, 22.6f, 1.1f, 17.2f, cChrome, tex.brushedMetal, matChrome, pz = HALF_PI)
                b(-19.6f, side * 7.8f, 21.6f, 1.2f, 2.4f, 1.2f, cChrome, tex.brushedMetal, matChrome)
                b(-36.4f, side * 7.8f, 21.6f, 1.2f, 2.4f, 1.2f, cChrome, tex.brushedMetal, matChrome)
                b(-26.8f, side * 11.7f, 19.0f, 12.8f, 1.1f, 0.7f, cChrome, tex.brushedMetal, matChrome)
            }
        }
        if (!simpleLod) {
            c(-36.6f, 0f, 22.6f, 1.1f, 15.6f, cChrome, tex.brushedMetal, matChrome, rx = HALF_PI)
            c(-19.4f, 0f, 22.6f, 1.1f, 15.6f, cChrome, tex.brushedMetal, matChrome, rx = HALF_PI)
        }

        // Sleeker slatted wooden cargo crate clear of rider's back and backpack
        b(MULE_CRATE_CENTER_F, 0f, 25.4f, MULE_CRATE_LENGTH, 8.4f, 13.0f, cCrate, tex.crateWood, matCrateWood)
        if (!simpleLod) {
            for (cf in crateEnds) {
                for (side in sides) {
                    b(cf, side * 6.5f, 25.4f, 1.1f, 8.8f, 1.1f, cSteel, tex.brushedMetal, matBrushedSteel)
                }
            }
            for (sf in crateStraps) {
                b(sf, 0f, 29.7f, 1.4f, 0.5f, 13.5f, cStrap, tex.stucco, matRubber)
                b(sf, -6.7f, 25.4f, 1.4f, 8.8f, 0.5f, cStrap, tex.stucco, matRubber)
                b(sf, 6.7f, 25.4f, 1.4f, 8.8f, 0.5f, cStrap, tex.stucco, matRubber)
                b(sf, 7.0f, 23.2f, 2.0f, 1.8f, 0.9f, cChrome, tex.brushedMetal, matChrome)
            }
        }

        // Rear red tail lamp, amber turn blinkers & rear number plate at tail of cargo rack
        b(-36.8f, 0f, 18.6f, 1.8f, 2.8f, 5.2f, cTaillight, tex.stucco, matLamp)
        for (side in sides) {
            b(-36.4f, side * 4.8f, 18.6f, 1.6f, 1.8f, 2.0f, cAmber, tex.stucco, matLamp)
        }
        b(-36.6f, 0f, 14.8f, 0.9f, 2.6f, 6.4f, cPlate, tex.stucco, matPlate)

        // Seated rider drawn inside the same slope-aligned, leaning vehicle chassis rig
        val driver = v.driver
        if (showRider && driver != null && rig != null) {
            drawMuleRider(rig, box, cyl, chamfer, capsule, tex, driver, steer, simpleLod)
        }
    }

    /**
     * Draws an articulated seated rider directly inside the Mule Cargo chassis BoneRig so they
     * automatically match ground slope, suspension heave/pitch/roll, turning yaw, and cornering lean.
     */
    private fun drawMuleRider(
        rig: BoneRig,
        box: GpuMesh,
        cyl: GpuMesh,
        chamfer: GpuMesh,
        capsule: GpuMesh,
        tex: ProceduralTextures,
        rider: Combatant,
        steer: Float,
        simpleLod: Boolean,
    ) {
        val torsoLean = 0.30f
        val torsoYaw = steer * 0.28f
        val torsoRoll = -steer * 0.14f
        val headYaw = steer * 0.55f

        val hipF = MULE_HIP_F
        val hipH = MULE_HIP_H
        val torsoLen = 11.4f
        val cosLean = cos(torsoLean)
        val sinLean = sin(torsoLean)

        // Pelvis seated squarely on the ribbed leatherette seat pad
        rig.push()
        rig.translate(hipF, hipH, 0f)
        rig.rotateY(torsoYaw * 0.35f)
        rig.rotateX(torsoRoll * 0.4f)
        rig.draw(chamfer, 0f, 0f, 0f, 7.6f, 4.4f, 9.6f, rider.pantsColor, tex.stucco, matCloth)
        rig.pop()

        // Torso leaning slightly forward and gently into turns
        rig.push()
        rig.translate(hipF, hipH + 1.6f, 0f)
        rig.rotateY(torsoYaw)
        rig.rotateX(torsoRoll)
        rig.rotateZ(-torsoLean)
        rig.draw(chamfer, 0f, 5.4f, 0f, 7.2f, 11.2f, 10.6f, rider.bodyColor, tex.stucco, matCloth)
        if (!simpleLod) {
            val vestCol = if (rider.vestTier > 0) rider.vestColor else rider.accentColor
            rig.draw(box, 0.2f, 5.8f, 0f, 7.8f, 8.2f, 10.9f, vestCol, tex.stucco, matCloth)
            // Compact riding backpack kept tight against upper back so crate stays clear behind
            rig.draw(chamfer, -5.2f, 5.8f, 0f, 3.6f, 8.2f, 7.8f, rider.packColor, tex.stucco, matCloth)
        }

        // Neck + head + helmet/hair tracking into the turn
        rig.push()
        rig.translate(0.2f, 12.2f, 0f)
        rig.rotateZ(torsoLean * 0.65f)
        rig.rotateY(headYaw)
        rig.draw(cyl, 0f, -0.8f, 0f, 3.0f, 2.6f, 3.0f, cSkin, tex.stucco, matSkin)
        rig.draw(capsule, 0f, 2.2f, 0f, 5.8f, 6.4f, 5.4f, cSkin, tex.stucco, matSkin)
        if (rider.helmetTier > 0) {
            rig.draw(chamfer, -0.2f, 3.0f, 0f, 6.8f, 4.8f, 6.6f, rider.helmetColor, tex.metalPaint, matHelmet)
            rig.draw(box, 2.6f, 2.4f, 0f, 1.4f, 2.0f, 5.4f, cVisor, tex.stucco, matGlass)
        } else {
            rig.draw(chamfer, -0.3f, 3.6f, 0f, 6.2f, 3.4f, 5.8f, rider.hairColor, tex.stucco, matCloth)
            rig.draw(box, 2.4f, 2.6f, 0f, 1.0f, 1.5f, 4.6f, cVisor, tex.stucco, matGlass)
        }
        rig.pop()
        rig.pop()

        // Compute exact chassis-local shoulder positions after torso lean/yaw/roll for arm IK
        val cy = cos(torsoYaw); val sy = sin(torsoYaw)
        val cx = cos(torsoRoll); val sx = sin(torsoRoll)
        val shLocalX = torsoLen * sinLean
        val shLocalY = torsoLen * cosLean

        for (side in sides) {
            // Arms: 2-bone IK from leaned/twisted shoulder straight to pivoted handlebar grip
            val shLocalZ = side * 6.0f
            val ry = shLocalY * cx - shLocalZ * sx
            val rz = shLocalY * sx + shLocalZ * cx
            riderShoulder[0] = hipF + shLocalX * cy + rz * sy
            riderShoulder[1] = hipH + 1.6f + ry
            riderShoulder[2] = -shLocalX * sy + rz * cy

            muleSteerGripPoint(steer, side, riderGrip)
            solveTwoBoneIk(
                riderShoulder[0], riderShoulder[1], riderShoulder[2],
                riderGrip[0], riderGrip[1], riderGrip[2],
                l1 = 9.5f, l2 = 9.8f,
                poleF = -0.35f, poleH = -0.55f, poleR = side * 0.75f,
                outJoint = riderJoint,
            )
            drawSegment(
                rig, capsule,
                riderShoulder[0], riderShoulder[1], riderShoulder[2],
                riderJoint[0], riderJoint[1], riderJoint[2],
                2.8f, 2.8f, rider.bodyColor, tex.stucco, matCloth,
            )
            drawSegment(
                rig, capsule,
                riderJoint[0], riderJoint[1], riderJoint[2],
                riderGrip[0], riderGrip[1], riderGrip[2],
                2.4f, 2.4f, if (simpleLod) rider.bodyColor else cSkin, tex.stucco, matSkin,
            )
            // Gloved hand gripping handlebar
            rig.push()
            rig.translate(riderGrip[0], riderGrip[1], riderGrip[2])
            rig.draw(chamfer, 0f, 0f, 0f, 2.5f, 2.4f, 2.8f, cGlove, tex.stucco, matRubber)
            rig.pop()

            // Legs: 2-bone IK from hip on seat to boot resting squarely on footrest peg
            val legHipR = side * 3.8f
            val footF = MULE_FOOT_F
            val footH = MULE_FOOT_H
            val footR = side * MULE_FOOT_HALF_SPAN
            solveTwoBoneIk(
                hipF + 0.6f, hipH - 0.6f, legHipR,
                footF, footH, footR,
                l1 = 9.6f, l2 = 9.6f,
                poleF = 1.0f, poleH = 0.35f, poleR = side * 0.45f,
                outJoint = riderJoint,
            )
            drawSegment(
                rig, capsule,
                hipF + 0.6f, hipH - 0.6f, legHipR,
                riderJoint[0], riderJoint[1], riderJoint[2],
                4.2f, 4.0f, rider.pantsColor, tex.stucco, matCloth,
            )
            drawSegment(
                rig, capsule,
                riderJoint[0], riderJoint[1], riderJoint[2],
                footF, footH, footR,
                3.2f, 3.2f, rider.pantsColor, tex.stucco, matCloth,
            )
            // Boot planted flat on footrest peg
            rig.push()
            rig.translate(footF + 1.0f, footH - 0.5f, footR)
            rig.draw(chamfer, 0f, 0f, 0f, 5.2f, 2.4f, 3.1f, cBoot, tex.stucco, matRubber)
            rig.pop()
        }
    }

    fun drawBuggy(
        ops: VehicleDrawOps,
        box: GpuMesh,
        cyl: GpuMesh,
        wheel: GpuMesh,
        tex: ProceduralTextures,
        v: Vehicle,
        simpleLod: Boolean = false,
        chamfer: GpuMesh = box,
        capsule: GpuMesh = box,
        suspBounce: Float = 0f,
    ) {
        val x = v.x
        val y = v.y
        val ang = v.ang
        val body = v.color
        val steer = v.steerAng
        val spin = v.wheelSpin

        fun b(
            f: Float, r: Float, h: Float,
            sx: Float, sy: Float, sz: Float,
            col: FloatArray, texId: Int = tex.metalPaint, mat: PbrMat = matPaint,
            pz: Float = 0f, rx: Float = 0f, yw: Float = 0f,
        ) = ops.drawPart(box, x, y, ang, f, r, h, sx, sy, sz, col, texId, mat, pz, rx, yw)

        fun rb(
            f: Float, r: Float, h: Float,
            sx: Float, sy: Float, sz: Float,
            col: FloatArray, texId: Int = tex.metalPaint, mat: PbrMat = matPaint,
            pz: Float = 0f, rx: Float = 0f, yw: Float = 0f,
        ) = ops.drawPart(chamfer, x, y, ang, f, r, h, sx, sy, sz, col, texId, mat, pz, rx, yw)

        fun c(
            f: Float, r: Float, h: Float,
            dia: Float, len: Float,
            col: FloatArray, texId: Int = tex.brushedMetal, mat: PbrMat = matChrome,
            pz: Float = 0f, rx: Float = 0f, yw: Float = 0f, sp: Float = 0f,
        ) = ops.drawPart(cyl, x, y, ang, f, r, h, dia, len, dia, col, texId, mat, pz, rx, yw, sp)

        ops.drawGroundShadow(x, y, ang, 45f, 32f, 0.44f, tex.stucco)

        // Heavy steel off-road axle arms & angled coilover shocks with bright red springs compressing per wheel
        for (fi in axlesBuggy.indices) {
            val fOff = axlesBuggy[fi]
            val wcAvg = (v.wheelComp[fi * 2] + v.wheelComp[fi * 2 + 1]) * 0.5f
            c(fOff, 0f, 9.8f + wcAvg * 0.65f - v.suspHeave * 0.35f, 2.4f, 44.0f, cDarkSteel, tex.brushedMetal, matDarkSteel, rx = HALF_PI)
            if (!simpleLod) {
                for (si in sides.indices) {
                    val side = sides[si]
                    val wc = v.wheelComp[fi * 2 + si] - v.suspHeave * 0.5f
                    c(fOff, side * 14.5f, 15.2f + wc * 0.35f, 1.4f, (12.2f - wc * 0.65f).coerceIn(7.0f, 16.0f), cChrome, tex.brushedMetal, matChrome, rx = -side * 0.42f)
                    c(fOff, side * 14.8f, 16.0f + wc * 0.28f, 2.9f, (6.8f - wc * 0.55f).coerceIn(3.8f, 9.8f), cSpringRed, tex.metalPaint, matPaintAccent, rx = -side * 0.42f)
                }
            }
        }

        // Low sculpted rounded fiberglass desert buggy tub chassis + mud splash + aluminum skid plate
        rb(-0.5f, 0f, 10.6f, 64f, 6.2f, 27.6f, body, tex.metalPaint, matPaint)
        rb(20.8f, 0f, 15.6f, 25.0f, 4.6f, 21.6f, body, tex.metalPaint, matPaint, pz = -0.18f)
        if (!simpleLod) {
            b(-2.0f, -13.9f, 9.4f, 48f, 2.2f, 0.6f, cMud, tex.terrainDirt, matMud)
            b(-2.0f, 13.9f, 9.4f, 48f, 2.2f, 0.6f, cMud, tex.terrainDirt, matMud)
            b(32.0f, 0f, 9.8f, 10.0f, 1.6f, 18.0f, cSteel, tex.brushedMetal, matBrushedSteel, pz = 0.35f)
            b(20.5f, 0f, 17.5f, 9.5f, 1.2f, 11.0f, cGrille, tex.grilleMesh, matGrille, pz = -0.18f)
            for (side in sides) {
                c(0f, side * 15.0f, 10.8f, 2.0f, 34f, cDarkSteel, tex.brushedMetal, matDarkSteel, pz = HALF_PI)
            }
        }

        // Front tubular bullbar bumper + twin glowing round chrome rally headlights
        c(35.8f, 0f, 12.6f, 2.6f, 29f, cDarkSteel, tex.brushedMetal, matDarkSteel, rx = HALF_PI)
        if (!simpleLod) {
            c(34.8f, -10.5f, 16.0f, 2.0f, 8.2f, cDarkSteel, tex.brushedMetal, matDarkSteel, pz = -0.35f)
            c(34.8f, 10.5f, 16.0f, 2.0f, 8.2f, cDarkSteel, tex.brushedMetal, matDarkSteel, pz = -0.35f)
            for (side in sides) {
                ops.drawPart(wheel, x, y, ang, 33.2f, side * 6.5f, 18.2f, 4.6f, 4.6f, 2.8f, cChrome, tex.brushedMetal, matChrome, yawY = HALF_PI)
                ops.drawPart(wheel, x, y, ang, 34.7f, side * 6.5f, 18.2f, 3.7f, 3.7f, 0.9f, cHeadlight, tex.stucco, matLamp, yawY = HALF_PI)
            }
        }

        // Open cockpit: dual sculpted bucket seats, center console, dash & steering wheel
        if (!simpleLod) {
            for (side in sides) {
                b(-3.5f, side * 6.4f, 15.2f, 10.5f, 3.0f, 8.4f, cSeat, tex.stucco, matSeat)
                b(-7.8f, side * 6.4f, 21.0f, 3.0f, 11.2f, 8.2f, cSeat, tex.stucco, matSeat, pz = 0.22f)
            }
            b(2.0f, 0f, 15.0f, 16.0f, 4.2f, 4.0f, cDarkSteel, tex.brushedMetal, matDarkSteel)
            c(0.5f, 0f, 19.2f, 0.9f, 5.2f, cChrome, tex.brushedMetal, matChrome, pz = -0.3f)
            b(9.8f, 0f, 18.8f, 4.4f, 4.8f, 22.0f, cBumper, tex.stucco, matPlasticTrim)
            ops.drawPart(
                wheel, x, y, ang, BUGGY_WHEEL_F, BUGGY_WHEEL_R, BUGGY_WHEEL_H,
                BUGGY_WHEEL_RADIUS * 2f, BUGGY_WHEEL_RADIUS * 2f, 1.1f,
                cSeat, tex.stucco, matRubber,
                yawY = HALF_PI, rollX = BUGGY_WHEEL_TILT, pitchZ = steer * 1.35f,
            )
        }

        // Full angled tubular gunmetal steel roll cage + painted roof visor + LED light bar
        for (side in sides) {
            c(11.6f, side * 12.2f, 24.4f, 2.2f, 20.5f, cDarkSteel, tex.brushedMetal, matDarkSteel, pz = 0.34f)
            c(-16.6f, side * 12.2f, 24.2f, 2.2f, 19.2f, cDarkSteel, tex.brushedMetal, matDarkSteel)
            c(-4.2f, side * 12.2f, 33.4f, 2.2f, 27.6f, cDarkSteel, tex.brushedMetal, matDarkSteel, pz = HALF_PI)
            c(-25.4f, side * 10.6f, 24.8f, 2.0f, 22.0f, cDarkSteel, tex.brushedMetal, matDarkSteel, pz = -0.78f)
        }
        if (!simpleLod) {
            c(9.2f, 0f, 33.4f, 2.2f, 26.2f, cDarkSteel, tex.brushedMetal, matDarkSteel, rx = HALF_PI)
            c(-16.6f, 0f, 33.4f, 2.2f, 26.2f, cDarkSteel, tex.brushedMetal, matDarkSteel, rx = HALF_PI)
            b(9.6f, 0f, 35.0f, 2.0f, 1.6f, 15.6f, cDarkSteel, tex.brushedMetal, matDarkSteel)
            b(10.7f, 0f, 35.0f, 0.8f, 1.1f, 14.4f, cHeadlight, tex.stucco, matLamp)
        }
        b(-3.8f, 0f, 34.6f, 24.0f, 1.4f, 22.8f, body, tex.metalPaint, matPaint)

        // Exposed rear brushed-aluminum engine block, chrome valve covers & twin upright exhausts
        b(-22.8f, 0f, 16.0f, 16.8f, 8.6f, 18.2f, cEngineAlum, tex.brushedMetal, matEngineAlum)
        if (!simpleLod) {
            for (side in sides) {
                b(-22.8f, side * 6.8f, 17.6f, 12.6f, 3.2f, 4.6f, cChrome, tex.brushedMetal, matChrome, rx = side * 0.25f)
                c(-30.2f, side * 6.4f, 21.8f, 2.6f, 12.2f, cChrome, tex.brushedMetal, matChrome, pz = -0.25f)
            }
            c(-18.2f, 0f, 21.4f, 4.4f, 5.2f, cSpringRed, tex.grilleMesh, matGrille, pz = HALF_PI)
            for (side in sides) {
                b(-32.2f, side * 11.2f, 13.8f, 2.2f, 3.0f, 4.6f, cTaillight, tex.stucco, matLamp)
            }
        }
        ops.drawPart(wheel, x, y, ang, -33.4f, 0f, 18.8f, 16.0f, 16.0f, 5.8f, cTire, tex.tireTread, matTire, yawY = HALF_PI, rollX = -0.52f)
        if (!simpleLod) {
            ops.drawPart(wheel, x, y, ang, -33.8f, 0f, 19.2f, 8.2f, 8.2f, 6.2f, cGold, tex.brushedMetal, matAlloyGold, yawY = HALF_PI, rollX = -0.52f)
        }

        // 4 oversized chunky off-road rounded wheels with independent long-travel spring-damper articulation
        for (fi in axlesBuggy.indices) {
            val fOff = axlesBuggy[fi]
            val st = if (fi == 0) steer else 0f
            for (si in sides.indices) {
                val side = sides[si]
                val wc = v.wheelComp[fi * 2 + si]
                drawDetailedWheel(
                    ops, box, wheel, tex,
                    x, y, ang,
                    fOff, side * 22.8f, 10.6f + wc - v.suspHeave * 0.55f,
                    radius = 10.6f, width = 9.2f, sideSign = side,
                    steer = st, spin = spin,
                    rimCol = cGold, rimMat = matAlloyGold, spokeCount = 6, hasDisc = !simpleLod,
                    simpleLod = simpleLod,
                )
            }
        }
    }

    /**
     * Renders a genuine round pneumatic wheel using the reusable Z-axis horizontal wheel mesh:
     * deep tread, rounded sidewall shoulders, metallic alloy hubcap rim, brake rotor & caliper,
     * and rotating spokes/hub.
     */
    private fun drawDetailedWheel(
        ops: VehicleDrawOps,
        box: GpuMesh,
        wheel: GpuMesh,
        tex: ProceduralTextures,
        ox: Float, oz: Float, ang: Float,
        f: Float, r: Float, y: Float,
        radius: Float, width: Float, sideSign: Float,
        steer: Float, spin: Float,
        rimCol: FloatArray, rimMat: PbrMat,
        spokeCount: Int, hasDisc: Boolean,
        isMoped: Boolean = false,
        simpleLod: Boolean = false,
    ) {
        val dia = radius * 2f
        val rollAng = -spin
        // Main rubber tire tread band (rotates forward around local Z axle!)
        ops.drawPart(
            wheel, ox, oz, ang, f, r, y,
            dia, dia, width,
            cTire, tex.tireTread, matTire,
            pitchZ = rollAng, yawY = steer,
        )
        val rimRatio = if (isMoped) 0.72f else 0.58f
        if (simpleLod) {
            ops.drawPart(
                wheel, ox, oz, ang, f, r, y,
                dia * rimRatio, dia * rimRatio, width * 1.08f,
                rimCol, tex.brushedMetal, rimMat,
                pitchZ = rollAng, yawY = steer,
            )
            return
        }
        // Rounded pneumatic sidewall shoulder ring
        ops.drawPart(
            wheel, ox, oz, ang, f, r, y,
            dia * 0.88f, dia * 0.88f, width * 1.05f,
            cSidewall, tex.stucco, matRubber,
            pitchZ = rollAng, yawY = steer,
        )
        // Metallic outer alloy wheel rim hoop
        ops.drawPart(
            wheel, ox, oz, ang, f, r, y,
            dia * rimRatio, dia * rimRatio, width * 1.08f,
            rimCol, tex.brushedMetal, rimMat,
            pitchZ = rollAng, yawY = steer,
        )
        // Recessed dark inner rim barrel (gives deep-dish wheel depth)
        ops.drawPart(
            wheel, ox, oz, ang, f, r, y,
            dia * (rimRatio - 0.10f), dia * (rimRatio - 0.10f), width * 1.11f,
            cInterior, tex.stucco, matRubber,
            pitchZ = rollAng, yawY = steer,
        )
        // Optional visible steel brake disc rotor & red caliper behind spokes
        if (hasDisc) {
            ops.drawPart(
                wheel, ox, oz, ang, f, r + sideSign * (width * 0.18f), y,
                dia * 0.38f, dia * 0.38f, width * 0.32f,
                cRotor, tex.brushedMetal, matBrakeDisc,
                pitchZ = rollAng, yawY = steer,
            )
            ops.drawPart(
                box, ox, oz, ang, f - radius * 0.22f, r + sideSign * (width * 0.24f), y + radius * 0.18f,
                radius * 0.26f, radius * 0.30f, width * 0.36f,
                cCaliper, tex.metalPaint, matPaintAccent,
                yawY = steer,
            )
        }
        // Rotating metallic alloy spokes / moped wire spokes in the X-Y wheel plane
        val spokeFace = if (isMoped) r else r + sideSign * (width * 0.53f)
        val spokeThick = if (isMoped) radius * 0.08f else radius * 0.16f
        val spokeLen = dia * (rimRatio - 0.06f)
        val spokeDepth = if (isMoped) width * 0.58f else width * 0.16f
        for (i in 0 until spokeCount) {
            val spAng = rollAng + i.toFloat() * (PI.toFloat() / spokeCount)
            ops.drawPart(
                box, ox, oz, ang, f, spokeFace, y,
                spokeLen, spokeThick, spokeDepth,
                rimCol, tex.brushedMetal, rimMat,
                pitchZ = spAng, yawY = steer,
            )
        }
        // Center metallic axle hubcap & lug cap
        ops.drawPart(
            wheel, ox, oz, ang, f, r, y,
            dia * 0.20f, dia * 0.20f, width * 1.24f,
            if (isMoped) cDarkSteel else rimCol, tex.brushedMetal, if (isMoped) matDarkSteel else rimMat,
            pitchZ = rollAng, yawY = steer,
        )
    }
}
