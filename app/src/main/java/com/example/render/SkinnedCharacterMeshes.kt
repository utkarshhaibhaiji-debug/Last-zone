package com.example.render

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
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
        lod0 = buildLod(radSeg = 12, headSeg = 12, includeBootSculpt = true),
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
        val torsoVerts = ArrayList<Float>(8192)
        val pantsVerts = ArrayList<Float>(8192)
        val skinVerts = ArrayList<Float>(8192)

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
                // Estimate longitudinal normal tilt between consecutive rings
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

                    // CCW outward winding regardless of ascending or descending ring order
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
        // 1. TORSO JACKET & UPPER SLEEVES (PELVIS -> SPINE -> CHEST -> ARMS)
        // =====================================================================
        val pel = SkeletonBones.PELVIS.toFloat()
        val spn = SkeletonBones.SPINE.toFloat()
        val chs = SkeletonBones.CHEST.toFloat()
        val hed = SkeletonBones.HEAD.toFloat()
        val lUa = SkeletonBones.L_UPPER_ARM.toFloat()
        val lFa = SkeletonBones.L_FOREARM.toFloat()
        val rUa = SkeletonBones.R_UPPER_ARM.toFloat()
        val rFa = SkeletonBones.R_FOREARM.toFloat()

        // Sculpted athletic jacket torso spanning Pelvis (20.6) -> Spine (22.2) -> Chest (28.0..34.4)
        addLoftedTube(
            torsoVerts,
            listOf(
                RingSpec(0f, 20.6f, 0f, 4.7f, 0f, 6.4f, 0.00f, pel, spn, 0.70f, 0.30f),
                RingSpec(0f, 23.0f, 0f, 4.6f, 0f, 6.2f, 0.22f, spn, pel, 0.80f, 0.20f),
                RingSpec(0f, 26.2f, 0f, 5.1f, 0f, 6.8f, 0.50f, spn, chs, 0.45f, 0.55f),
                RingSpec(0f, 29.8f, 0f, 5.4f, 0f, 7.5f, 0.76f, chs, spn, 0.90f, 0.10f),
                RingSpec(0f, 33.2f, 0f, 5.0f, 0f, 7.6f, 0.94f, chs, chs, 1.00f, 0.00f),
                RingSpec(0f, 34.4f, 0f, 3.6f, 0f, 4.2f, 1.00f, chs, hed, 0.85f, 0.15f),
            ),
            seg = radSeg,
            axis = 0,
        )

        // Left & Right Sleeves seamlessly weighted from Chest shoulder cap -> Upper Arm -> Elbow blend
        fun buildSleeve(side: Float, shoulderX: Float, armLen: Float, upperB: Float, foreB: Float) {
            val zOff = side * 7.6f
            addLoftedTube(
                torsoVerts,
                listOf(
                    RingSpec(shoulderX - 1.2f, 32.6f, zOff * 0.86f, 0f, 2.7f, 2.7f, 0.00f, chs, upperB, 0.68f, 0.32f),
                    RingSpec(shoulderX + 0.4f, 32.8f, zOff, 0f, 2.55f, 2.55f, 0.22f, upperB, chs, 0.72f, 0.28f),
                    RingSpec(shoulderX + armLen * 0.52f, 32.8f, zOff, 0f, 2.15f, 2.15f, 0.62f, upperB, upperB, 1.00f, 0.00f),
                    RingSpec(shoulderX + armLen * 0.88f, 32.8f, zOff, 0f, 1.90f, 1.90f, 0.88f, upperB, foreB, 0.78f, 0.22f),
                    RingSpec(shoulderX + armLen, 32.8f, zOff, 0f, 1.78f, 1.78f, 1.00f, upperB, foreB, 0.50f, 0.50f),
                ),
                seg = radSeg,
                axis = 1,
            )
        }
        buildSleeve(side = -1f, shoulderX = 0.8f, armLen = 8.2f, upperB = lUa, foreB = lFa)
        buildSleeve(side = 1f, shoulderX = 0.6f, armLen = 7.0f, upperB = rUa, foreB = rFa)

        // =====================================================================
        // 2. PELVIS, PANTS & ARTICULATED LEGS + BOOTS
        // =====================================================================
        val lTh = SkeletonBones.L_THIGH.toFloat()
        val lSh = SkeletonBones.L_SHIN.toFloat()
        val lFt = SkeletonBones.L_FOOT.toFloat()
        val rTh = SkeletonBones.R_THIGH.toFloat()
        val rSh = SkeletonBones.R_SHIN.toFloat()
        val rFt = SkeletonBones.R_FOOT.toFloat()

        // Sculpted tactical hip/pelvis block
        addLoftedTube(
            pantsVerts,
            listOf(
                RingSpec(0f, 18.2f, 0f, 4.4f, 0f, 6.2f, 0.0f, pel, pel, 1.0f, 0.0f),
                RingSpec(0f, 20.4f, 0f, 4.9f, 0f, 6.6f, 0.5f, pel, pel, 1.0f, 0.0f),
                RingSpec(0f, 22.3f, 0f, 4.8f, 0f, 6.5f, 1.0f, pel, spn, 0.82f, 0.18f),
            ),
            seg = radSeg,
            axis = 0,
        )

        fun buildLeg(side: Float, th: Float, sh: Float, ft: Float) {
            val lz = side * 4.0f
            // Thigh -> Knee -> Shin -> Ankle seamless dual-quaternion leg mesh
            addLoftedTube(
                pantsVerts,
                listOf(
                    RingSpec(0f, 19.8f, lz * 0.92f, 3.2f, 0f, 3.0f, 0.00f, pel, th, 0.52f, 0.48f),
                    RingSpec(0f, 17.5f, lz, 3.1f, 0f, 2.95f, 0.16f, th, pel, 0.86f, 0.14f),
                    RingSpec(0f, 14.0f, lz, 2.85f, 0f, 2.75f, 0.36f, th, th, 1.00f, 0.00f),
                    // Smooth 3-ring knee blend so squats & sprints never collapse or gap
                    RingSpec(0.15f, 11.4f, lz, 2.55f, 0f, 2.50f, 0.48f, th, sh, 0.72f, 0.28f),
                    RingSpec(0.25f, 10.3f, lz, 2.50f, 0f, 2.45f, 0.54f, th, sh, 0.50f, 0.50f),
                    RingSpec(0.10f, 9.1f, lz, 2.52f, 0f, 2.48f, 0.60f, sh, th, 0.72f, 0.28f),
                    // Sculpted calf muscle bulge & taper down to ankle cuff
                    RingSpec(-0.20f, 6.2f, lz, 2.55f, 0f, 2.45f, 0.76f, sh, sh, 1.00f, 0.00f),
                    RingSpec(0f, 2.8f, lz, 2.05f, 0f, 2.00f, 0.94f, sh, ft, 0.65f, 0.35f),
                    RingSpec(0.2f, 1.4f, lz, 2.25f, 0f, 2.05f, 1.00f, ft, sh, 0.82f, 0.18f),
                ),
                seg = radSeg,
                axis = 0,
            )

            // Sculpted ankle & forefoot combat boot bound cleanly to Foot bone
            if (includeBootSculpt) {
                addLoftedTube(
                    pantsVerts,
                    listOf(
                        RingSpec(-1.4f, 1.0f, lz, 0f, 1.45f, 1.85f, 0.0f, ft, ft, 1f, 0f),
                        RingSpec(0.8f, 0.95f, lz, 0f, 1.50f, 1.90f, 0.45f, ft, ft, 1f, 0f),
                        RingSpec(3.2f, 0.68f, lz, 0f, 1.15f, 1.85f, 0.82f, ft, ft, 1f, 0f),
                        RingSpec(4.5f, 0.52f, lz, 0f, 0.78f, 1.45f, 1.0f, ft, ft, 1f, 0f),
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
        // 3. TRANSLUCENT SSS SKIN PARTS (NECK, SCULPTED HEAD, FOREARMS & WRISTS)
        // =====================================================================
        // Continuous Neck -> Jaw -> Face -> Cranium lofted onto CHEST + HEAD bones
        addLoftedTube(
            skinVerts,
            listOf(
                RingSpec(0.15f, 33.8f, 0f, 2.5f, 0f, 2.4f, 0.00f, chs, hed, 0.55f, 0.45f),
                RingSpec(0.20f, 35.6f, 0f, 2.4f, 0f, 2.3f, 0.16f, hed, chs, 0.82f, 0.18f),
                RingSpec(0.35f, 37.0f, 0f, 3.6f, 0f, 3.4f, 0.34f, hed, hed, 1.00f, 0.00f),
                RingSpec(0.45f, 39.2f, 0f, 4.35f, 0f, 4.10f, 0.58f, hed, hed, 1.00f, 0.00f),
                RingSpec(0.20f, 42.2f, 0f, 4.25f, 0f, 4.00f, 0.82f, hed, hed, 1.00f, 0.00f),
                RingSpec(-0.1f, 43.8f, 0f, 3.10f, 0f, 2.95f, 1.00f, hed, hed, 1.00f, 0.00f),
            ),
            seg = headSeg,
            axis = 0,
        )

        // Sculpted forearm + wrist bound cleanly across Elbow -> Forearm
        fun buildForearmSkin(side: Float, elbowX: Float, foreLen: Float, upperB: Float, foreB: Float) {
            val zOff = side * 7.6f
            addLoftedTube(
                skinVerts,
                listOf(
                    RingSpec(elbowX - 0.6f, 32.8f, zOff, 0f, 1.65f, 1.65f, 0.00f, upperB, foreB, 0.58f, 0.42f),
                    RingSpec(elbowX + 0.8f, 32.8f, zOff, 0f, 1.68f, 1.68f, 0.16f, foreB, upperB, 0.82f, 0.18f),
                    RingSpec(elbowX + foreLen * 0.45f, 32.8f, zOff, 0f, 1.58f, 1.52f, 0.52f, foreB, foreB, 1.00f, 0.00f),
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
