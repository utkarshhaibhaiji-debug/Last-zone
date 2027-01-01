package com.example.render

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal class SkinnedMesh(val vbo: Int, val vertexCount: Int)

internal data class CharacterMeshLod(
    val torsoJacket: SkinnedMesh,
    val pantsAndBoots: SkinnedMesh,
    val skinParts: SkinnedMesh,
)

/**
 * Generates seamless Dual-Quaternion skinned character meshes at two tessellation LODs
 * (LOD0 high-detail hero mesh and LOD1 mid-distance mesh) matching the exact bind-pose
 * joint origins of [DualQuatSkeleton].
 */
internal object SkinnedCharacterMeshes {
    data class LodSet(
        val lod0: CharacterMeshLod,
        val lod1: CharacterMeshLod,
    )

    fun createAll(): LodSet = LodSet(
        lod0 = buildLod(radSeg = 10, headSeg = 10, includeBootSculpt = true),
        lod1 = buildLod(radSeg = 7, headSeg = 7, includeBootSculpt = false),
    )

    private data class RingSpec(
        val cx: Float,
        val cy: Float,
        val cz: Float,
        val rx: Float,
        val ry: Float,
        val rz: Float,
        val vCoord: Float,
        val b0: Float,
        val b1: Float,
        val w0: Float,
        val w1: Float,
    )

    private fun buildLod(radSeg: Int, headSeg: Int, includeBootSculpt: Boolean): CharacterMeshLod {
        val torsoVerts = ArrayList<Float>(12288)
        val pantsVerts = ArrayList<Float>(12288)
        val skinVerts = ArrayList<Float>(10240)

        fun pushVert(
            out: ArrayList<Float>,
            px: Float, py: Float, pz: Float,
            nx: Float, ny: Float, nz: Float,
            u: Float, v: Float,
            b0: Float, b1: Float, w0: Float, w1: Float,
        ) {
            out.add(px); out.add(py); out.add(pz)
            out.add(nx); out.add(ny); out.add(nz)
            out.add(u); out.add(v)
            out.add(b0); out.add(b1); out.add(w0); out.add(w1)
        }

        // Builds a smooth lofted organic tube along arbitrary curved axes (Y-axis or X-axis).
        // axis = 0 -> radial around Y (vertical torso/legs/head); axis = 1 -> radial around X (arms).
        fun addLoftedTube(
            out: ArrayList<Float>,
            rings: List<RingSpec>,
            seg: Int,
            axis: Int,
            capBottom: Boolean = true,
            capTop: Boolean = true,
            uRep: Float = 1f,
        ) {
            if (rings.size < 2) return

            fun ringPt(r: RingSpec, i: Int, posOut: FloatArray, normOut: FloatArray) {
                val a = (i.toFloat() / seg) * (PI.toFloat() * 2f)
                val ca = cos(a)
                val sa = sin(a)
                if (axis == 0) {
                    val ox = ca * r.rx
                    val oz = sa * r.rz
                    posOut[0] = r.cx + ox
                    posOut[1] = r.cy
                    posOut[2] = r.cz + oz
                    val nx = ca / r.rx.coerceAtLeast(0.1f)
                    val nz = sa / r.rz.coerceAtLeast(0.1f)
                    val nl = hypot(nx, nz).coerceAtLeast(0.0001f)
                    normOut[0] = nx / nl
                    normOut[1] = 0f
                    normOut[2] = nz / nl
                } else {
                    val oy = ca * r.ry
                    val oz = sa * r.rz
                    posOut[0] = r.cx
                    posOut[1] = r.cy + oy
                    posOut[2] = r.cz + oz
                    val ny = ca / r.ry.coerceAtLeast(0.1f)
                    val nz = sa / r.rz.coerceAtLeast(0.1f)
                    val nl = hypot(ny, nz).coerceAtLeast(0.0001f)
                    normOut[0] = 0f
                    normOut[1] = ny / nl
                    normOut[2] = nz / nl
                }
            }

            val p0 = FloatArray(3); val p1 = FloatArray(3); val p2 = FloatArray(3); val p3 = FloatArray(3)
            val n0 = FloatArray(3); val n1 = FloatArray(3); val n2 = FloatArray(3); val n3 = FloatArray(3)

            for (ri in 0 until rings.lastIndex) {
                val r0 = rings[ri]
                val r1 = rings[ri + 1]
                val dCenter = if (axis == 0) r1.cy - r0.cy else r1.cx - r0.cx
                val dirSign = if (dCenter >= 0f) 1f else -1f
                val dRad = if (axis == 0) ((r1.rx + r1.rz) - (r0.rx + r0.rz)) * 0.5f else ((r1.ry + r1.rz) - (r0.ry + r0.rz)) * 0.5f
                val slopeLen = hypot(dCenter, dRad).coerceAtLeast(0.001f)
                val radialScale = abs(dCenter) / slopeLen
                val axialComp = -dirSign * (dRad / slopeLen)

                for (i in 0 until seg) {
                    val j = (i + 1) % seg
                    val u0 = (i.toFloat() / seg) * uRep
                    val u1 = ((i + 1).toFloat() / seg) * uRep
                    ringPt(r0, i, p0, n0)
                    ringPt(r0, j, p1, n1)
                    ringPt(r1, i, p2, n2)
                    ringPt(r1, j, p3, n3)

                    fun emit(p: FloatArray, n: FloatArray, u: Float, r: RingSpec) {
                        var nx = n[0]; var ny = n[1]; var nz = n[2]
                        if (axis == 0) {
                            nx *= radialScale; nz *= radialScale; ny = axialComp
                        } else {
                            ny *= radialScale; nz *= radialScale; nx = axialComp
                        }
                        val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
                        pushVert(out, p[0], p[1], p[2], nx / l, ny / l, nz / l, u, r.vCoord, r.b0, r.b1, r.w0, r.w1)
                    }

                    val flipWind = (axis == 0) xor (dCenter < 0f)
                    if (flipWind) {
                        emit(p0, n0, u0, r0); emit(p2, n2, u0, r1); emit(p1, n1, u1, r0)
                        emit(p1, n1, u1, r0); emit(p2, n2, u0, r1); emit(p3, n3, u1, r1)
                    } else {
                        emit(p0, n0, u0, r0); emit(p1, n1, u1, r0); emit(p2, n2, u0, r1)
                        emit(p1, n1, u1, r0); emit(p3, n3, u1, r1); emit(p2, n2, u0, r1)
                    }
                }
            }

            val axisAsc = if (axis == 0) rings.last().cy >= rings.first().cy else rings.last().cx >= rings.first().cx
            val startSign = if (axisAsc) -1f else 1f
            val endSign = -startSign

            if (capBottom) {
                val rb = rings.first()
                val nAxY = if (axis == 0) startSign else 0f
                val nAxX = if (axis == 1) startSign else 0f
                val flipBot = (axis == 0) xor !axisAsc
                for (i in 0 until seg) {
                    val j = (i + 1) % seg
                    ringPt(rb, i, p0, n0)
                    ringPt(rb, j, p1, n1)
                    if (flipBot) {
                        pushVert(out, rb.cx, rb.cy, rb.cz, nAxX, nAxY, 0f, 0.5f, 0.5f, rb.b0, rb.b1, rb.w0, rb.w1)
                        pushVert(out, p0[0], p0[1], p0[2], nAxX, nAxY, 0f, 0.5f, 0.5f, rb.b0, rb.b1, rb.w0, rb.w1)
                        pushVert(out, p1[0], p1[1], p1[2], nAxX, nAxY, 0f, 0.5f, 0.5f, rb.b0, rb.b1, rb.w0, rb.w1)
                    } else {
                        pushVert(out, rb.cx, rb.cy, rb.cz, nAxX, nAxY, 0f, 0.5f, 0.5f, rb.b0, rb.b1, rb.w0, rb.w1)
                        pushVert(out, p1[0], p1[1], p1[2], nAxX, nAxY, 0f, 0.5f, 0.5f, rb.b0, rb.b1, rb.w0, rb.w1)
                        pushVert(out, p0[0], p0[1], p0[2], nAxX, nAxY, 0f, 0.5f, 0.5f, rb.b0, rb.b1, rb.w0, rb.w1)
                    }
                }
            }
            if (capTop) {
                val rt = rings.last()
                val nAxY = if (axis == 0) endSign else 0f
                val nAxX = if (axis == 1) endSign else 0f
                val flipTop = (axis == 0) xor !axisAsc
                for (i in 0 until seg) {
                    val j = (i + 1) % seg
                    ringPt(rt, i, p0, n0)
                    ringPt(rt, j, p1, n1)
                    if (flipTop) {
                        pushVert(out, rt.cx, rt.cy, rt.cz, nAxX, nAxY, 0f, 0.5f, 0.5f, rt.b0, rt.b1, rt.w0, rt.w1)
                        pushVert(out, p1[0], p1[1], p1[2], nAxX, nAxY, 0f, 0.5f, 0.5f, rt.b0, rt.b1, rt.w0, rt.w1)
                        pushVert(out, p0[0], p0[1], p0[2], nAxX, nAxY, 0f, 0.5f, 0.5f, rt.b0, rt.b1, rt.w0, rt.w1)
                    } else {
                        pushVert(out, rt.cx, rt.cy, rt.cz, nAxX, nAxY, 0f, 0.5f, 0.5f, rt.b0, rt.b1, rt.w0, rt.w1)
                        pushVert(out, p0[0], p0[1], p0[2], nAxX, nAxY, 0f, 0.5f, 0.5f, rt.b0, rt.b1, rt.w0, rt.w1)
                        pushVert(out, p1[0], p1[1], p1[2], nAxX, nAxY, 0f, 0.5f, 0.5f, rt.b0, rt.b1, rt.w0, rt.w1)
                    }
                }
            }
        }

        // =====================================================================
        // 1. ANATOMICAL BONE- & MUSCLE-SCULPTED UPPER BODY (CHEST, RIBS, ABS, BACK, ARMS)
        // =====================================================================
        val pel = SkeletonBones.PELVIS.toFloat()
        val spn = SkeletonBones.SPINE.toFloat()
        val chs = SkeletonBones.CHEST.toFloat()
        val hed = SkeletonBones.HEAD.toFloat()
        val lUa = SkeletonBones.L_UPPER_ARM.toFloat()
        val lFa = SkeletonBones.L_FOREARM.toFloat()
        val rUa = SkeletonBones.R_UPPER_ARM.toFloat()
        val rFa = SkeletonBones.R_FOREARM.toFloat()

        fun gauss(v: Float, c: Float, w: Float): Float {
            val d = (v - c) / w
            return exp(-d * d)
        }

        fun smoothBand(v: Float, lo: Float, hi: Float, edge: Float): Float {
            val t0 = ((v - (lo - edge)) / max(0.001f, edge * 2f)).coerceIn(0f, 1f)
            val t1 = (((hi + edge) - v) / max(0.001f, edge * 2f)).coerceIn(0f, 1f)
            val s0 = t0 * t0 * (3f - 2f * t0)
            val s1 = t1 * t1 * (3f - 2f * t1)
            return s0 * s1
        }

        fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

        // Sculpted muscular torso spanning pelvis (20.2) -> ribcage/abs -> pectorals/clavicles -> neck (34.4)
        run {
            val torsoRows = if (radSeg >= 10) 10 else 7
            val torsoSeg = if (radSeg >= 10) 16 else 12
            val yMin = 20.2f
            val yMax = 34.2f

            val pos = Array(torsoRows) { Array(torsoSeg) { FloatArray(3) } }
            val nrm = Array(torsoRows) { Array(torsoSeg) { FloatArray(3) } }
            val b0Arr = FloatArray(torsoRows)
            val b1Arr = FloatArray(torsoRows)
            val w0Arr = FloatArray(torsoRows)
            val w1Arr = FloatArray(torsoRows)
            val vArr = FloatArray(torsoRows)

            val stopsT = floatArrayOf(0.00f, 0.25f, 0.54f, 0.78f, 0.90f, 1.00f)
            val stopsRx = floatArrayOf(4.55f, 4.00f, 4.65f, 4.85f, 3.95f, 2.55f)
            val stopsRz = floatArrayOf(6.10f, 5.35f, 6.85f, 7.65f, 6.50f, 2.55f)
            val stopsCx = floatArrayOf(0.00f, 0.05f, 0.25f, 0.20f, 0.15f, 0.15f)

            fun sampleProfile(t: Float, vals: FloatArray): Float {
                for (k in 0 until stopsT.lastIndex) {
                    if (t <= stopsT[k + 1] || k == stopsT.lastIndex - 1) {
                        val lt = ((t - stopsT[k]) / max(0.0001f, stopsT[k + 1] - stopsT[k])).coerceIn(0f, 1f)
                        return lerp(vals[k], vals[k + 1], lt)
                    }
                }
                return vals.last()
            }

            for (ri in 0 until torsoRows) {
                val t = ri.toFloat() / (torsoRows - 1)
                val y = lerp(yMin, yMax, t)
                vArr[ri] = t

                // Smooth skeletal DQS bone weights across Pelvis -> Spine -> Chest -> Head
                when {
                    y <= 22.0f -> {
                        val k = ((y - 20.2f) / 1.8f).coerceIn(0f, 1f)
                        b0Arr[ri] = pel; b1Arr[ri] = spn
                        w0Arr[ri] = lerp(0.84f, 0.45f, k); w1Arr[ri] = 1f - w0Arr[ri]
                    }
                    y <= 27.6f -> {
                        val k = ((y - 22.0f) / 5.6f).coerceIn(0f, 1f)
                        b0Arr[ri] = spn; b1Arr[ri] = chs
                        w0Arr[ri] = lerp(0.88f, 0.20f, k); w1Arr[ri] = 1f - w0Arr[ri]
                    }
                    y <= 33.2f -> {
                        val k = ((y - 27.6f) / 5.6f).coerceIn(0f, 1f)
                        b0Arr[ri] = chs; b1Arr[ri] = spn
                        w0Arr[ri] = lerp(0.82f, 1.00f, k); w1Arr[ri] = 1f - w0Arr[ri]
                    }
                    else -> {
                        val k = ((y - 33.2f) / 1.2f).coerceIn(0f, 1f)
                        b0Arr[ri] = chs; b1Arr[ri] = hed
                        w0Arr[ri] = lerp(0.96f, 0.68f, k); w1Arr[ri] = 1f - w0Arr[ri]
                    }
                }

                val rxB = sampleProfile(t, stopsRx)
                val rzB = sampleProfile(t, stopsRz)
                val cxB = sampleProfile(t, stopsCx)

                for (ci in 0 until torsoSeg) {
                    val a = (ci.toFloat() / torsoSeg) * (PI.toFloat() * 2f)
                    val ca = cos(a)
                    val sa = sin(a)
                    val absSa = abs(sa)
                    val front = max(0f, ca)
                    val back = max(0f, -ca)
                    var disp = 0f

                    if (front > 0.01f) {
                        // Twin Pectoralis Major chest plates + sharp central sternum cleft + sub-pec crease
                        val pecPlate = gauss(y, 30.2f, 2.0f) * smoothBand(absSa, 0.14f, 0.78f, 0.12f)
                        val sternumCleft = -0.82f * gauss(sa, 0f, 0.095f) * smoothBand(y, 27.5f, 32.8f, 0.6f)
                        val subPecCrease = -0.44f * gauss(y, 27.3f, 0.45f) * smoothBand(absSa, 0.08f, 0.72f, 0.12f)
                        // Clavicle / collarbone ridges + suprasternal notch
                        val clavY = 32.65f + absSa * 0.85f
                        val clavicle = 0.52f * gauss(y, clavY, 0.34f) * smoothBand(absSa, 0.09f, 0.68f, 0.08f)
                        val supraHollow = -0.36f * gauss(y, clavY + 0.68f, 0.42f) * smoothBand(absSa, 0.0f, 0.58f, 0.12f)
                        // Costal ribcage arch + serratus anterior rib ridges
                        val costalArch = 0.38f * gauss(y, 26.4f, 1.0f) * gauss(absSa, 0.30f, 0.22f)
                        val serratusRibs = 0.28f * gauss(absSa, 0.68f, 0.15f) * smoothBand(y, 24.4f, 27.5f, 0.5f) *
                            (0.5f + 0.5f * cos((y - 25.0f) * 4.6f))
                        // Sculpted 6-pack Rectus Abdominis + Linea Alba center furrow + oblique V-taper
                        val absRowPulse = 0.45f + 0.55f * abs(sin((y - 21.1f) * (PI.toFloat() / 1.85f)))
                        val rectusAbs = 0.64f * gauss(absSa, 0.19f, 0.105f) * smoothBand(y, 21.3f, 26.7f, 0.6f) * absRowPulse
                        val lineaAlba = -0.42f * gauss(sa, 0f, 0.075f) * smoothBand(y, 21.0f, 27.2f, 0.6f)
                        val obliques = 0.46f * gauss(y, 23.1f, 1.6f) * gauss(absSa, 0.78f, 0.17f)

                        disp += front * (1.22f * pecPlate + sternumCleft + subPecCrease + clavicle + supraHollow +
                            costalArch + serratusRibs + rectusAbs + lineaAlba + obliques)
                    }

                    if (back > 0.01f) {
                        // Central spinal furrow + subtle vertebral ridge
                        val spinalFurrow = (-0.72f * gauss(sa, 0f, 0.11f) + 0.20f * gauss(sa, 0f, 0.032f)) *
                            smoothBand(y, 20.6f, 33.4f, 0.5f)
                        // Erector spinae lower back muscle columns
                        val erectors = 0.62f * gauss(absSa, 0.23f, 0.13f) * smoothBand(y, 20.8f, 27.4f, 0.7f)
                        // Scapulae (shoulder blades) ridges
                        val scapulae = 0.74f * gauss(y, 30.8f, 1.35f) * gauss(absSa, 0.42f, 0.17f)
                        // Latissimus dorsi V-taper wings & trapezius neck yoke
                        val lats = 0.85f * gauss(y, 28.5f, 2.2f) * gauss(absSa, 0.74f, 0.20f)
                        val traps = 0.72f * gauss(y, 33.1f, 0.85f) * smoothBand(absSa, 0.12f, 0.72f, 0.12f)

                        disp += back * (spinalFurrow + erectors + scapulae + lats + traps)
                    }

                    // Subtle tactical combat shirt folds, collar yoke & waist blousing creases
                    val collarRim = 0.42f * gauss(y, 33.75f, 0.38f)
                    val clothFolds = (sin(y * 3.1f + sa * 2.4f) * 0.16f + sin(y * 5.2f - ca * 1.8f) * 0.08f) *
                        smoothBand(y, 21.2f, 32.0f, 0.8f)
                    val waistHem = 0.32f * gauss(y, 21.3f, 0.55f)
                    val totalDisp = disp * 0.58f + collarRim + clothFolds + waistHem

                    val px = cxB + ca * (rxB + 0.36f + totalDisp)
                    val pz = sa * (rzB + 0.34f + totalDisp * 0.82f)
                    pos[ri][ci][0] = px
                    pos[ri][ci][1] = y
                    pos[ri][ci][2] = pz
                }
            }

            // Compute smooth vertex normals from finite-difference surface tangents
            for (ri in 0 until torsoRows) {
                val rPrev = max(0, ri - 1)
                val rNext = min(torsoRows - 1, ri + 1)
                for (ci in 0 until torsoSeg) {
                    val cPrev = (ci - 1 + torsoSeg) % torsoSeg
                    val cNext = (ci + 1) % torsoSeg
                    val tyx = pos[rNext][ci][0] - pos[rPrev][ci][0]
                    val tyy = pos[rNext][ci][1] - pos[rPrev][ci][1]
                    val tyz = pos[rNext][ci][2] - pos[rPrev][ci][2]
                    val tax = pos[ri][cNext][0] - pos[ri][cPrev][0]
                    val tay = pos[ri][cNext][1] - pos[ri][cPrev][1]
                    val taz = pos[ri][cNext][2] - pos[ri][cPrev][2]
                    var nx = tyy * taz - tyz * tay
                    var ny = tyz * tax - tyx * taz
                    var nz = tyx * tay - tyy * tax
                    val nl = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
                    nx /= nl; ny /= nl; nz /= nl
                    nrm[ri][ci][0] = nx
                    nrm[ri][ci][1] = ny
                    nrm[ri][ci][2] = nz
                }
            }

            for (ri in 0 until torsoRows - 1) {
                for (ci in 0 until torsoSeg) {
                    val cj = (ci + 1) % torsoSeg
                    val u0 = ci.toFloat() / torsoSeg
                    val u1 = (ci + 1).toFloat() / torsoSeg

                    fun emitTorso(r: Int, c: Int, u: Float) {
                        val p = pos[r][c]
                        val n = nrm[r][c]
                        pushVert(torsoVerts, p[0], p[1], p[2], n[0], n[1], n[2], u, vArr[r], b0Arr[r], b1Arr[r], w0Arr[r], w1Arr[r])
                    }

                    emitTorso(ri, ci, u0); emitTorso(ri + 1, ci, u0); emitTorso(ri, cj, u1)
                    emitTorso(ri, cj, u1); emitTorso(ri + 1, ci, u0); emitTorso(ri + 1, cj, u1)
                }
            }
        }

        // Tactical jacket upper-arm sleeves (with shoulder seam & rolled sleeve cuff) connecting cleanly to bare forearms
        fun buildUpperArmSleeve(side: Float, shoulderX: Float, armLen: Float, upperB: Float, foreB: Float) {
            val zOff = side * 7.6f
            addLoftedTube(
                torsoVerts,
                listOf(
                    RingSpec(shoulderX - 1.5f, 32.6f, zOff * 0.80f, 0f, 3.25f, 3.05f, 0.00f, chs, upperB, 0.68f, 0.32f),
                    RingSpec(shoulderX + 0.4f, 32.95f, zOff, 0f, 3.12f, 2.95f, 0.18f, upperB, chs, 0.72f, 0.28f),
                    RingSpec(shoulderX + armLen * 0.32f, 32.72f, zOff, 0f, 2.48f, 2.34f, 0.40f, upperB, upperB, 1.00f, 0.00f),
                    RingSpec(shoulderX + armLen * 0.62f, 32.92f, zOff, 0f, 2.66f, 2.44f, 0.64f, upperB, upperB, 1.00f, 0.00f),
                    // Rolled tactical sleeve cuff
                    RingSpec(shoulderX + armLen * 0.82f, 32.84f, zOff, 0f, 2.32f, 2.24f, 0.84f, upperB, foreB, 0.78f, 0.22f),
                    RingSpec(shoulderX + armLen * 0.90f, 32.82f, zOff, 0f, 1.92f, 1.84f, 0.92f, upperB, foreB, 0.66f, 0.34f),
                    RingSpec(shoulderX + armLen, 32.80f, zOff, 0f, 1.72f, 1.70f, 1.00f, upperB, foreB, 0.54f, 0.46f),
                ),
                seg = radSeg,
                axis = 1,
            )
        }
        buildUpperArmSleeve(side = -1f, shoulderX = 0.8f, armLen = 8.2f, upperB = lUa, foreB = lFa)
        buildUpperArmSleeve(side = 1f, shoulderX = 0.6f, armLen = 7.0f, upperB = rUa, foreB = rFa)

        // =====================================================================
        // 2. PELVIS, CARGO PANTS & ARTICULATED LEGS + COMBAT BOOTS
        // =====================================================================
        val lTh = SkeletonBones.L_THIGH.toFloat()
        val lSh = SkeletonBones.L_SHIN.toFloat()
        val lFt = SkeletonBones.L_FOOT.toFloat()
        val rTh = SkeletonBones.R_THIGH.toFloat()
        val rSh = SkeletonBones.R_SHIN.toFloat()
        val rFt = SkeletonBones.R_FOOT.toFloat()

        addLoftedTube(
            pantsVerts,
            listOf(
                RingSpec(0f, 18.0f, 0f, 4.45f, 0f, 6.25f, 0.0f, pel, pel, 1.0f, 0.0f),
                RingSpec(0f, 20.4f, 0f, 4.95f, 0f, 6.65f, 0.5f, pel, pel, 1.0f, 0.0f),
                RingSpec(0f, 22.4f, 0f, 4.80f, 0f, 6.50f, 1.0f, pel, spn, 0.82f, 0.18f),
            ),
            seg = radSeg,
            axis = 0,
        )

        fun buildLeg(side: Float, th: Float, sh: Float, ft: Float) {
            val lz = side * 4.0f
            addLoftedTube(
                pantsVerts,
                listOf(
                    RingSpec(0f, 19.8f, lz * 0.92f, 3.28f, 0f, 3.08f, 0.00f, pel, th, 0.52f, 0.48f),
                    RingSpec(0.10f, 17.5f, lz, 3.20f, 0f, 3.05f, 0.16f, th, pel, 0.86f, 0.14f),
                    RingSpec(0.10f, 14.0f, lz, 2.95f, 0f, 2.90f, 0.36f, th, th, 1.00f, 0.00f),
                    // Smooth 3-ring knee blend so crouching & running maintain leg volume
                    RingSpec(0.22f, 11.4f, lz, 2.58f, 0f, 2.52f, 0.48f, th, sh, 0.72f, 0.28f),
                    RingSpec(0.32f, 10.3f, lz, 2.52f, 0f, 2.48f, 0.54f, th, sh, 0.50f, 0.50f),
                    RingSpec(0.15f, 9.1f, lz, 2.55f, 0f, 2.50f, 0.60f, sh, th, 0.72f, 0.28f),
                    // Sculpted gastrocnemius calf bulge & ankle boot cuff lip
                    RingSpec(-0.30f, 6.4f, lz, 2.66f, 0f, 2.52f, 0.75f, sh, sh, 1.00f, 0.00f),
                    RingSpec(0f, 3.4f, lz, 2.28f, 0f, 2.20f, 0.90f, sh, ft, 0.72f, 0.28f),
                    RingSpec(0.15f, 2.4f, lz, 2.38f, 0f, 2.28f, 0.95f, sh, ft, 0.55f, 0.45f),
                    RingSpec(0.25f, 1.2f, lz, 2.32f, 0f, 2.10f, 1.00f, ft, sh, 0.85f, 0.15f),
                ),
                seg = radSeg,
                axis = 0,
            )

            if (includeBootSculpt) {
                addLoftedTube(
                    pantsVerts,
                    listOf(
                        RingSpec(-1.55f, 1.02f, lz, 0f, 1.50f, 1.92f, 0.0f, ft, ft, 1f, 0f),
                        RingSpec(0.85f, 0.96f, lz, 0f, 1.55f, 1.96f, 0.45f, ft, ft, 1f, 0f),
                        RingSpec(3.35f, 0.70f, lz, 0f, 1.20f, 1.90f, 0.80f, ft, ft, 1f, 0f),
                        RingSpec(4.65f, 0.52f, lz, 0f, 0.78f, 1.48f, 1.0f, ft, ft, 1f, 0f),
                    ),
                    seg = maxOf(6, radSeg - 2),
                    axis = 1,
                )
            } else {
                addLoftedTube(
                    pantsVerts,
                    listOf(
                        RingSpec(-1.2f, 0.9f, lz, 0f, 1.35f, 1.8f, 0f, ft, ft, 1f, 0f),
                        RingSpec(4.2f, 0.6f, lz, 0f, 0.85f, 1.6f, 1f, ft, ft, 1f, 0f),
                    ),
                    seg = 6,
                    axis = 1,
                )
            }
        }
        buildLeg(side = -1f, th = lTh, sh = lSh, ft = lFt)
        buildLeg(side = 1f, th = rTh, sh = rSh, ft = rFt)

        // =====================================================================
        // 3. TRANSLUCENT SSS SKIN PARTS (NECK, SCULPTED CRANIUM/JAW, FOREARMS)
        // =====================================================================
        // Sculpted neck (33.8..36.2) -> crisp jawline -> brow -> cranium dome reaching ~44.6u (helmet top = 45.0u = 1.80 m)
        addLoftedTube(
            skinVerts,
            listOf(
                RingSpec(0.15f, 33.8f, 0f, 2.35f, 0f, 2.25f, 0.00f, chs, hed, 0.55f, 0.45f),
                RingSpec(0.28f, 35.8f, 0f, 2.15f, 0f, 2.08f, 0.16f, hed, chs, 0.85f, 0.15f),
                RingSpec(0.85f, 36.8f, 0f, 3.55f, 0f, 3.05f, 0.30f, hed, hed, 1.00f, 0.00f),
                RingSpec(0.95f, 39.0f, 0f, 4.30f, 0f, 3.85f, 0.52f, hed, hed, 1.00f, 0.00f),
                RingSpec(0.45f, 41.6f, 0f, 4.35f, 0f, 4.05f, 0.74f, hed, hed, 1.00f, 0.00f),
                RingSpec(-0.05f, 43.4f, 0f, 3.60f, 0f, 3.40f, 0.90f, hed, hed, 1.00f, 0.00f),
                RingSpec(-0.20f, 44.6f, 0f, 2.15f, 0f, 2.05f, 1.00f, hed, hed, 1.00f, 0.00f),
            ),
            seg = headSeg,
            axis = 0,
        )

        // Muscular forearm -> tapered wrist bound cleanly across Elbow -> Forearm
        fun buildForearmSkin(side: Float, elbowX: Float, foreLen: Float, upperB: Float, foreB: Float) {
            val zOff = side * 7.6f
            addLoftedTube(
                skinVerts,
                listOf(
                    RingSpec(elbowX - 0.6f, 32.8f, zOff, 0f, 1.66f, 1.66f, 0.00f, upperB, foreB, 0.58f, 0.42f),
                    RingSpec(elbowX + 1.1f, 32.8f, zOff, 0f, 1.78f, 1.74f, 0.20f, foreB, upperB, 0.85f, 0.15f),
                    RingSpec(elbowX + foreLen * 0.50f, 32.8f, zOff, 0f, 1.62f, 1.54f, 0.55f, foreB, foreB, 1.00f, 0.00f),
                    RingSpec(elbowX + foreLen, 32.8f, zOff, 0f, 1.32f, 1.28f, 1.00f, foreB, foreB, 1.00f, 0.00f),
                ),
                seg = radSeg,
                axis = 1,
            )
        }
        buildForearmSkin(side = -1f, elbowX = 9.0f, foreLen = 7.6f, upperB = lUa, foreB = lFa)
        buildForearmSkin(side = 1f, elbowX = 7.6f, foreLen = 6.4f, upperB = rUa, foreB = rFa)

        return CharacterMeshLod(
            torsoJacket = uploadSkinnedMesh(torsoVerts.toFloatArray()),
            pantsAndBoots = uploadSkinnedMesh(pantsVerts.toFloatArray()),
            skinParts = uploadSkinnedMesh(skinVerts.toFloatArray()),
        )
    }

    private fun uploadSkinnedMesh(data: FloatArray): SkinnedMesh {
        if (data.isEmpty()) return SkinnedMesh(0, 0)
        val bb = ByteBuffer
            .allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data)
        bb.position(0)
        val vbos = IntArray(1)
        GLES20.glGenBuffers(1, vbos, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbos[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, bb, GLES20.GL_STATIC_DRAW)
        return SkinnedMesh(vbos[0], data.size / 12)
    }
}
