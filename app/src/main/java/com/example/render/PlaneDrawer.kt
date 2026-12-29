package com.example.render

import com.example.game.CargoPlane
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Custom sculpted procedural meshes for the supply-drop cargo airplane:
 * curved lofted fuselage, airfoil tapered swept wings, vertical tail fin,
 * and streamlined engine nacelles.
 */
internal data class PlaneMeshes(
    val fuselage: GpuMesh,
    val wing: GpuMesh,
    val tailFin: GpuMesh,
)

/**
 * High-detail metallic cargo plane drawer (C-130 / An-12 inspired silhouette):
 * - Smoothly lofted rounded fuselage with tapered nose cone & upswept tail
 * - Tapered airfoil wings with de-ice leading edge & wingtip beacons
 * - Tall vertical tail fin & horizontal stabilizers
 * - Multi-pane tinted glass cockpit canopy with reflective clearcoat
 * - Twin wing-mounted turboprop engine nacelles with spinning 4-blade propellers
 * - Tucked landing gear pods, struts & rubber tires
 * - Slight banking roll/pitch wobble in flight
 */
internal object PlaneDrawer {
    private const val HALF_PI = (PI * 0.5).toFloat()

    // PBR materials
    private val matBodyMetal = PbrMat(metal = 0.80f, rough = 0.30f, coat = 0.55f, texMix = 0.38f)
    private val matDarkMetal = PbrMat(metal = 0.86f, rough = 0.34f, coat = 0.20f, texMix = 0.32f)
    private val matStripe = PbrMat(metal = 0.40f, rough = 0.36f, coat = 0.65f, texMix = 0.16f)
    private val matGlass = PbrMat(metal = 0.12f, rough = 0.05f, coat = 1.00f, texMix = 0.0f, alpha = 0.88f)
    private val matProp = PbrMat(metal = 0.65f, rough = 0.24f, coat = 0.35f, texMix = 0.18f)
    private val matPropBlur = PbrMat(metal = 0.30f, rough = 0.22f, coat = 0.10f, texMix = 0.0f, alpha = 0.26f)
    private val matTire = PbrMat(metal = 0.0f, rough = 0.88f, coat = 0.0f, texMix = 0.40f)
    private val matNav = PbrMat(metal = 0.10f, rough = 0.08f, coat = 1.00f, texMix = 0.0f)

    // Calibrated weathered aviation metal & livery palette
    private val cFuse = floatArrayOf(0.68f, 0.71f, 0.74f)
    private val cBelly = floatArrayOf(0.46f, 0.50f, 0.54f)
    private val cWing = floatArrayOf(0.62f, 0.65f, 0.68f)
    private val cDeIce = floatArrayOf(0.18f, 0.20f, 0.23f)
    private val cNacelle = floatArrayOf(0.50f, 0.53f, 0.56f)
    private val cIntake = floatArrayOf(0.09f, 0.10f, 0.12f)
    private val cStripeOlive = floatArrayOf(0.24f, 0.33f, 0.22f)
    private val cStripeOrange = floatArrayOf(0.86f, 0.36f, 0.14f)
    private val cCockpit = floatArrayOf(0.10f, 0.20f, 0.30f)
    private val cProp = floatArrayOf(0.16f, 0.17f, 0.19f)
    private val cPropTip = floatArrayOf(0.95f, 0.80f, 0.18f)
    private val cBlur = floatArrayOf(0.82f, 0.86f, 0.90f)
    private val cTire = floatArrayOf(0.11f, 0.11f, 0.12f)
    private val cNavRed = floatArrayOf(1.00f, 0.14f, 0.12f)
    private val cNavGreen = floatArrayOf(0.16f, 1.00f, 0.28f)
    private val cNavWhite = floatArrayOf(1.00f, 0.98f, 0.90f)

    private val sides = floatArrayOf(-1f, 1f)

    fun createMeshes(uploadMesh: (FloatBuf) -> GpuMesh): PlaneMeshes {
        return PlaneMeshes(
            fuselage = uploadMesh(buildFuselage()),
            wing = uploadMesh(buildTaperedAirfoil(spanHalf = 1f, rootChord = 1f, tipChord = 0.42f, sweep = 0.18f, thick = 0.14f)),
            tailFin = uploadMesh(buildTailFin()),
        )
    }

    /**
     * Multi-station lofted fuselage aligned along +X (nose at +0.5, tail tip at -0.5).
     */
    private fun buildFuselage(): FloatBuf {
        // (xPos, halfWidthZ, halfHeightY, yOffset)
        val stations = arrayOf(
            floatArrayOf(0.50f, 0.00f, 0.00f, -0.05f),
            floatArrayOf(0.47f, 0.16f, 0.16f, -0.04f),
            floatArrayOf(0.42f, 0.30f, 0.28f, -0.02f),
            floatArrayOf(0.35f, 0.40f, 0.38f,  0.00f),
            floatArrayOf(0.27f, 0.47f, 0.48f,  0.02f), // cockpit brow rise
            floatArrayOf(0.16f, 0.50f, 0.50f,  0.01f),
            floatArrayOf(0.00f, 0.50f, 0.50f,  0.00f),
            floatArrayOf(-0.14f, 0.48f, 0.47f, 0.02f),
            floatArrayOf(-0.28f, 0.38f, 0.36f, 0.08f), // upswept cargo ramp tail
            floatArrayOf(-0.40f, 0.24f, 0.23f, 0.14f),
            floatArrayOf(-0.48f, 0.11f, 0.11f, 0.18f),
            floatArrayOf(-0.52f, 0.00f, 0.00f, 0.20f),
        )
        val segs = 14
        val buf = FloatBuf((stations.size - 1) * segs * 6 * 8)

        fun ringPt(si: Int, j: Int, out: FloatArray) {
            val st = stations[si]
            val ang = (j.toFloat() / segs) * (PI.toFloat() * 2f)
            val cz = cos(ang)
            val sy = sin(ang)
            // Slightly flatten belly for realistic cargo transport cross-section
            val yScale = if (sy < 0f) 0.84f else 1.0f
            out[0] = st[0]
            out[1] = st[3] + sy * st[2] * yScale
            out[2] = cz * st[1]
        }

        fun ringNorm(si: Int, j: Int, out: FloatArray) {
            val st = stations[si]
            val ang = (j.toFloat() / segs) * (PI.toFloat() * 2f)
            val nz = cos(ang)
            val ny = sin(ang)
            val prev = stations[(si - 1).coerceAtLeast(0)]
            val next = stations[(si + 1).coerceAtMost(stations.lastIndex)]
            val dx = (next[0] - prev[0]).let { if (kotlin.math.abs(it) < 0.001f) 1f else it }
            val dr = ((prev[1] + prev[2]) * 0.5f - (next[1] + next[2]) * 0.5f)
            var nx = dr / dx
            var rny = ny
            var rnz = nz
            if (st[1] < 0.01f) {
                nx = if (si == 0) 1f else -1f
                rny = ny * 0.25f
                rnz = nz * 0.25f
            }
            val len = sqrt(nx * nx + rny * rny + rnz * rnz).let { if (it < 0.0001f) 1f else it }
            out[0] = nx / len; out[1] = rny / len; out[2] = rnz / len
        }

        val p00 = FloatArray(3); val p10 = FloatArray(3); val p01 = FloatArray(3); val p11 = FloatArray(3)
        val n00 = FloatArray(3); val n10 = FloatArray(3); val n01 = FloatArray(3); val n11 = FloatArray(3)

        for (si in 0 until stations.size - 1) {
            val u0 = si.toFloat() / (stations.size - 1) * 3f
            val u1 = (si + 1).toFloat() / (stations.size - 1) * 3f
            for (j in 0 until segs) {
                val j1 = j + 1
                val v0 = j.toFloat() / segs * 2f
                val v1 = j1.toFloat() / segs * 2f
                ringPt(si, j, p00); ringPt(si + 1, j, p10)
                ringPt(si, j1, p01); ringPt(si + 1, j1, p11)
                ringNorm(si, j, n00); ringNorm(si + 1, j, n10)
                ringNorm(si, j1, n01); ringNorm(si + 1, j1, n11)

                buf.add8(p00[0], p00[1], p00[2], n00[0], n00[1], n00[2], u0, v0)
                buf.add8(p10[0], p10[1], p10[2], n10[0], n10[1], n10[2], u1, v0)
                buf.add8(p11[0], p11[1], p11[2], n11[0], n11[1], n11[2], u1, v1)

                buf.add8(p00[0], p00[1], p00[2], n00[0], n00[1], n00[2], u0, v0)
                buf.add8(p11[0], p11[1], p11[2], n11[0], n11[1], n11[2], u1, v1)
                buf.add8(p01[0], p01[1], p01[2], n01[0], n01[1], n01[2], u0, v1)
            }
        }
        return buf
    }

    /**
     * Tapered airfoil wing spanning from z = -spanHalf to +spanHalf.
     * Local +X is leading edge direction, +Y is upper cambered surface.
     */
    private fun buildTaperedAirfoil(
        spanHalf: Float,
        rootChord: Float,
        tipChord: Float,
        sweep: Float,
        thick: Float,
    ): FloatBuf {
        val profSeg = 8
        val spanStations = floatArrayOf(-spanHalf, -spanHalf * 0.45f, 0f, spanHalf * 0.45f, spanHalf)
        val buf = FloatBuf((spanStations.size - 1) * profSeg * 6 * 8)

        fun ptAt(si: Int, pi: Int, out: FloatArray) {
            val z = spanStations[si]
            val t = kotlin.math.abs(z) / spanHalf
            val chord = rootChord + (tipChord - rootChord) * t
            val xOff = -sweep * t
            val yDihedral = 0.045f * t
            val th = (1f - t * 0.55f) * thick
            val ang = (pi.toFloat() / profSeg) * (PI.toFloat() * 2f)
            val ca = cos(ang) // +1 LE, -1 TE
            val sa = sin(ang)
            val xLocal = ca * 0.5f * chord + xOff
            // Rounded airfoil thickness profile (thicker near leading edge, sharp trailing edge)
            val teTaper = 0.35f + 0.65f * ((ca + 1f) * 0.5f)
            val camber = if (sa > 0f) 1.25f else 0.72f
            val yLocal = yDihedral + sa * th * teTaper * camber
            out[0] = xLocal
            out[1] = yLocal
            out[2] = z
        }

        val p00 = FloatArray(3); val p10 = FloatArray(3); val p01 = FloatArray(3); val p11 = FloatArray(3)
        fun emitQuad(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, u0: Float, u1: Float, v0: Float, v1: Float) {
            val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
            val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz).let { if (it < 0.0001f) 1f else it }
            nx /= len; ny /= len; nz /= len
            buf.add8(a[0], a[1], a[2], nx, ny, nz, u0, v0)
            buf.add8(b[0], b[1], b[2], nx, ny, nz, u1, v0)
            buf.add8(c[0], c[1], c[2], nx, ny, nz, u1, v1)
            buf.add8(a[0], a[1], a[2], nx, ny, nz, u0, v0)
            buf.add8(c[0], c[1], c[2], nx, ny, nz, u1, v1)
            buf.add8(d[0], d[1], d[2], nx, ny, nz, u0, v1)
        }

        for (si in 0 until spanStations.size - 1) {
            val v0 = si.toFloat() / (spanStations.size - 1) * 3f
            val v1 = (si + 1).toFloat() / (spanStations.size - 1) * 3f
            for (pi in 0 until profSeg) {
                val p1 = pi + 1
                val u0 = pi.toFloat() / profSeg
                val u1 = p1.toFloat() / profSeg
                ptAt(si, pi, p00); ptAt(si + 1, pi, p10)
                ptAt(si, p1, p01); ptAt(si + 1, p1, p11)
                emitQuad(p00, p01, p11, p10, u0, u1, v0, v1)
            }
        }
        return buf
    }

    /**
     * Swept vertical stabilizer fin standing from y = 0 (root) to y = 1 (tip).
     */
    private fun buildTailFin(): FloatBuf {
        val profSeg = 6
        val yLevels = floatArrayOf(0f, 0.55f, 1f)
        val buf = FloatBuf((yLevels.size - 1) * profSeg * 6 * 8)
        fun ptAt(yi: Int, pi: Int, out: FloatArray) {
            val t = yLevels[yi]
            val chord = 1f - 0.50f * t
            val sweep = -0.34f * t
            val th = 0.08f * (1f - 0.45f * t)
            val ang = (pi.toFloat() / profSeg) * (PI.toFloat() * 2f)
            val ca = cos(ang); val sa = sin(ang)
            out[0] = ca * 0.5f * chord + sweep
            out[1] = t
            out[2] = sa * th * (0.35f + 0.65f * ((ca + 1f) * 0.5f))
        }
        val a = FloatArray(3); val b = FloatArray(3); val c = FloatArray(3); val d = FloatArray(3)
        for (yi in 0 until yLevels.size - 1) {
            for (pi in 0 until profSeg) {
                ptAt(yi, pi, a); ptAt(yi, pi + 1, b)
                ptAt(yi + 1, pi + 1, c); ptAt(yi + 1, pi, d)
                val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
                val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
                var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
                val len = sqrt(nx * nx + ny * ny + nz * nz).let { if (it < 0.0001f) 1f else it }
                nx /= len; ny /= len; nz /= len
                buf.add8(a[0], a[1], a[2], nx, ny, nz, 0f, 0f)
                buf.add8(b[0], b[1], b[2], nx, ny, nz, 1f, 0f)
                buf.add8(c[0], c[1], c[2], nx, ny, nz, 1f, 1f)
                buf.add8(a[0], a[1], a[2], nx, ny, nz, 0f, 0f)
                buf.add8(c[0], c[1], c[2], nx, ny, nz, 1f, 1f)
                buf.add8(d[0], d[1], d[2], nx, ny, nz, 0f, 1f)
            }
        }
        return buf
    }

    fun drawCargoPlane(
        rig: BoneRig,
        planeMeshes: PlaneMeshes,
        meshBox: GpuMesh,
        meshCyl: GpuMesh,
        meshWheel: GpuMesh,
        meshSphere: GpuMesh,
        meshCapsule: GpuMesh,
        tex: ProceduralTextures,
        plane: CargoPlane,
        worldT: Float,
    ) {
        // Gentle flight wobble: slow banking roll and soft nose pitch sway
        val bankRoll = sin(worldT * 0.65f) * 0.085f + sin(worldT * 1.9f) * 0.02f
        val pitchWobble = cos(worldT * 0.52f) * 0.028f + sin(worldT * 2.3f) * 0.008f
        val altBob = sin(worldT * 1.1f) * 2.5f
        val propSpin = worldT * 38f
        val beaconPulse = sin(worldT * 7.5f) > 0.35f

        rig.resetRoot(plane.x, plane.z + altBob, plane.y, plane.ang)
        rig.rotateX(bankRoll)
        rig.rotateZ(pitchWobble)

        fun d(
            mesh: GpuMesh,
            ox: Float, oy: Float, oz: Float,
            sx: Float, sy: Float, sz: Float,
            col: FloatArray, texId: Int, mat: PbrMat,
            ry: Float = 0f, rz: Float = 0f,
        ) {
            if (ry == 0f && rz == 0f) {
                rig.draw(mesh, ox, oy, oz, sx, sy, sz, col, texId, mat)
            } else {
                rig.push()
                rig.translate(ox, oy, oz)
                if (ry != 0f) rig.rotateY(ry)
                if (rz != 0f) rig.rotateZ(rz)
                rig.draw(mesh, 0f, 0f, 0f, sx, sy, sz, col, texId, mat)
                rig.pop()
            }
        }

        // Main curved metallic lofted fuselage with riveted panel texture
        d(planeMeshes.fuselage, 0f, 0f, 0f, 185f, 32f, 32f, cFuse, tex.brushedMetal, matBodyMetal)

        // Lower fuselage belly fairing & landing gear sponsons
        d(meshCapsule, -6f, -12.5f, 0f, 82f, 11f, 22f, cBelly, tex.brushedMetal, matDarkMetal)
        for (side in sides) {
            d(meshCapsule, -2f, -10.5f, side * 16.5f, 52f, 10.5f, 10.5f, cNacelle, tex.brushedMetal, matBodyMetal)
            // Tucked main landing gear doors + exposed lower rubber tire rim
            d(meshWheel, -10f, -15.2f, side * 16.2f, 8.2f, 8.2f, 3.6f, cTire, tex.tireTread, matTire)
            d(meshWheel, 6f, -15.2f, side * 16.2f, 8.2f, 8.2f, 3.6f, cTire, tex.tireTread, matTire)
        }
        // Nose landing gear bay + tucked dual wheel + strut
        d(meshWheel, 64f, -12.2f, -1.8f, 6.2f, 6.2f, 2.2f, cTire, tex.tireTread, matTire)
        d(meshWheel, 64f, -12.2f, 1.8f, 6.2f, 6.2f, 2.2f, cTire, tex.tireTread, matTire)

        // Rescue / military livery cheatline stripes wrapping torso & tail
        d(meshCyl, 22f, 0f, 0f, 30.8f, 36f, 30.8f, cStripeOlive, tex.metalPaint, matStripe, rz = HALF_PI)
        d(meshCyl, -18f, 0f, 0f, 30.2f, 18f, 30.2f, cStripeOrange, tex.metalPaint, matStripe, rz = HALF_PI)

        // Rounded nose radar radome & glass cockpit canopy with center mullions
        d(meshSphere, 86f, -1.6f, 0f, 18f, 14f, 15f, cDeIce, tex.metalPaint, matStripe)
        d(meshSphere, 58f, 7.6f, 0f, 28f, 13.5f, 20.5f, cCockpit, tex.stucco, matGlass)
        d(meshBox, 61f, 8.5f, 0f, 18f, 10f, 1.4f, cFuse, tex.brushedMetal, matDarkMetal, rz = -0.35f)
        for (side in sides) {
            d(meshBox, 57f, 7.4f, side * 6.8f, 18f, 10f, 1.2f, cFuse, tex.brushedMetal, matDarkMetal, rz = -0.35f)
        }

        // Tapered high-mounted airfoil main wings + de-icing leading edge trim
        d(planeMeshes.wing, 8f, 11.5f, 0f, 46f, 36f, 128f, cWing, tex.brushedMetal, matBodyMetal)
        for (side in sides) {
            // Wingtip navigation lights (port = red, starboard = green)
            val navCol = if (side < 0f) cNavRed else cNavGreen
            d(meshSphere, -1f, 16.5f, side * 126f, 3.8f, 3.8f, 3.8f, navCol, tex.stucco, matNav)
        }

        // Swept vertical tail fin + orange rescue cap + horizontal stabilizers
        d(planeMeshes.tailFin, -70f, 8.5f, 0f, 48f, 52f, 44f, cWing, tex.brushedMetal, matBodyMetal)
        d(meshBox, -80f, 54f, 0f, 22f, 9f, 3.2f, cStripeOrange, tex.metalPaint, matStripe)
        d(planeMeshes.wing, -74f, 12.5f, 0f, 26f, 18f, 48f, cWing, tex.brushedMetal, matBodyMetal)
        if (beaconPulse) {
            d(meshSphere, -92f, 60f, 0f, 4.4f, 4.4f, 4.4f, cNavWhite, tex.stucco, matNav)
            d(meshSphere, 20f, 17f, 0f, 3.6f, 3.6f, 3.6f, cNavRed, tex.stucco, matNav)
        }

        // Twin wing-mounted turboprop engine nacelles + spinning 4-blade propellers
        val engineZs = floatArrayOf(-44f, 44f)
        for (ez in engineZs) {
            val zSign = if (ez < 0f) -1f else 1f
            // Streamlined nacelle cowling & dark intake mouth
            d(meshCapsule, 18f, 6.2f, ez, 48f, 14f, 14f, cNacelle, tex.brushedMetal, matBodyMetal)
            d(meshCyl, 38f, 6.2f, ez, 11.4f, 3.5f, 11.4f, cIntake, tex.asphalt, matDarkMetal, rz = HALF_PI)
            // Engine under-wing pylon fairing & exhaust nozzle
            d(meshBox, 10f, 11.2f, ez, 24f, 6f, 6.5f, cBelly, tex.brushedMetal, matDarkMetal)
            d(meshCyl, -4f, 5.2f, ez, 7.6f, 9f, 7.6f, cIntake, tex.brushedMetal, matDarkMetal, rz = HALF_PI)

            // Spinner cone & 4 spinning propeller blades with yellow safety tips
            d(meshSphere, 43f, 6.2f, ez, 10.5f, 7.2f, 7.2f, cDeIce, tex.metalPaint, matDarkMetal)
            // Translucent high-RPM motion-blur disc
            d(meshWheel, 42.5f, 6.2f, ez, 38f, 38f, 0.9f, cBlur, tex.stucco, matPropBlur, ry = HALF_PI)
            val spinBase = propSpin + zSign * 0.65f
            for (bi in 0 until 2) {
                val bAng = spinBase + bi * HALF_PI
                rig.push()
                rig.translate(42.5f, 6.2f, ez)
                rig.rotateX(bAng)
                rig.draw(meshBox, 0f, 0f, 0f, 1.3f, 38f, 3.0f, cProp, tex.brushedMetal, matProp)
                rig.draw(meshBox, 0f, 17.6f, 0f, 1.4f, 3.2f, 3.1f, cPropTip, tex.metalPaint, matStripe)
                rig.draw(meshBox, 0f, -17.6f, 0f, 1.4f, 3.2f, 3.1f, cPropTip, tex.metalPaint, matStripe)
                rig.pop()
            }
        }
    }
}
