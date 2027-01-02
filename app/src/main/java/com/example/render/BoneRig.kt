package com.example.render

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Bone indices for the articulated 14-bone combatant skeleton used by
 * Dual-Quaternion Skinning (DQS), slope-aligned foot IK, cloth anchors,
 * and rigid weapon/gear attachments.
 */
internal object SkeletonBones {
    const val PELVIS = 0
    const val SPINE = 1
    const val CHEST = 2
    const val HEAD = 3
    const val L_THIGH = 4
    const val L_SHIN = 5
    const val L_FOOT = 6
    const val R_THIGH = 7
    const val R_SHIN = 8
    const val R_FOOT = 9
    const val L_UPPER_ARM = 10
    const val L_FOREARM = 11
    const val R_UPPER_ARM = 12
    const val R_FOREARM = 13
    const val COUNT = 14
}

/**
 * Zero-allocation 14-bone Dual-Quaternion skeleton evaluator.
 * Computes hierarchical character-space bone dual quaternions and skinning
 * dual quaternions (worldBone * invBindTranslation) with shortest-hemisphere
 * antipodality enforcement so DQS produces smooth volume-preserving joints
 * with zero candy-wrapper twist and zero GC churn per frame.
 */
internal class DualQuatSkeleton {
    // Character-space bone transforms: qReal (x,y,z,w) & qDual (x,y,z,w) per bone
    val boneReal = FloatArray(SkeletonBones.COUNT * 4)
    val boneDual = FloatArray(SkeletonBones.COUNT * 4)

    // Pre-multiplied skinning palette (boneTransform * inverseBindTransform) ready for GL uniforms
    val skinReal = FloatArray(SkeletonBones.COUNT * 4)
    val skinDual = FloatArray(SkeletonBones.COUNT * 4)

    // Bind-pose origin of each bone in character-local space (used for inverse-bind offsets)
    val bindPosX = FloatArray(SkeletonBones.COUNT)
    val bindPosY = FloatArray(SkeletonBones.COUNT)
    val bindPosZ = FloatArray(SkeletonBones.COUNT)

    // Extracted character-local origin & matrix helper for rigid accessories / cloth anchors
    private val tmpQ = FloatArray(4)
    private val tmpD = FloatArray(4)
    private val tmpInvBind = FloatArray(8)

    init {
        setBindPose(SkeletonBones.PELVIS, 0f, 20.6f, 0f)
        setBindPose(SkeletonBones.SPINE, 0f, 22.2f, 0f)
        setBindPose(SkeletonBones.CHEST, 0f, 28.0f, 0f)
        setBindPose(SkeletonBones.HEAD, 0.2f, 34.8f, 0f)

        setBindPose(SkeletonBones.L_THIGH, 0f, 19.1f, -4.0f)
        setBindPose(SkeletonBones.L_SHIN, 0f, 10.3f, -4.0f)
        setBindPose(SkeletonBones.L_FOOT, 0f, 1.9f, -4.0f)

        setBindPose(SkeletonBones.R_THIGH, 0f, 19.1f, 4.0f)
        setBindPose(SkeletonBones.R_SHIN, 0f, 10.3f, 4.0f)
        setBindPose(SkeletonBones.R_FOOT, 0f, 1.9f, 4.0f)

        setBindPose(SkeletonBones.L_UPPER_ARM, 0.8f, 32.8f, -7.6f)
        setBindPose(SkeletonBones.L_FOREARM, 9.0f, 32.8f, -7.6f)

        setBindPose(SkeletonBones.R_UPPER_ARM, 0.6f, 32.8f, 7.6f)
        setBindPose(SkeletonBones.R_FOREARM, 7.6f, 32.8f, 7.6f)
    }

    private fun setBindPose(bone: Int, x: Float, y: Float, z: Float) {
        bindPosX[bone] = x
        bindPosY[bone] = y
        bindPosZ[bone] = z
    }

    /**
     * Evaluates a child bone directly from its parent dual quaternion plus a local
     * translation (lx, ly, lz) and local Euler rotation Y -> X -> Z (matching BoneRig).
     */
    fun evalBone(
        bone: Int,
        parent: Int,
        lx: Float, ly: Float, lz: Float,
        ry: Float, rx: Float, rz: Float,
    ) {
        // Compute local quaternion q = qY * qX * qZ
        eulerYXZToQuat(ry, rx, rz, tmpQ)

        val o4 = bone * 4
        if (parent < 0) {
            boneReal[o4] = tmpQ[0]
            boneReal[o4 + 1] = tmpQ[1]
            boneReal[o4 + 2] = tmpQ[2]
            boneReal[o4 + 3] = tmpQ[3]
            setDualFromTransQuat(lx, ly, lz, tmpQ, 0, boneDual, o4)
        } else {
            // Local dual quaternion for (lx, ly, lz) + tmpQ
            setDualFromTransQuat(lx, ly, lz, tmpQ, 0, tmpD, 0)
            val p4 = parent * 4
            // World = Parent * Local
            quatMul(boneReal, p4, tmpQ, 0, boneReal, o4)
            // Enforce positive scalar hemisphere consistency across chain
            normalizeQuat(boneReal, o4)

            // qd = pReal * lDual + pDual * lReal
            val ax = boneReal[p4]; val ay = boneReal[p4 + 1]; val az = boneReal[p4 + 2]; val aw = boneReal[p4 + 3]
            val bx = tmpD[0]; val by = tmpD[1]; val bz = tmpD[2]; val bw = tmpD[3]
            val d1x = aw * bx + ax * bw + ay * bz - az * by
            val d1y = aw * by - ax * bz + ay * bw + az * bx
            val d1z = aw * bz + ax * by - ay * bx + az * bw
            val d1w = aw * bw - ax * bx - ay * by - az * bz

            val cx = boneDual[p4]; val cy = boneDual[p4 + 1]; val cz = boneDual[p4 + 2]; val cw = boneDual[p4 + 3]
            val rx2 = tmpQ[0]; val ry2 = tmpQ[1]; val rz2 = tmpQ[2]; val rw2 = tmpQ[3]
            val d2x = cw * rx2 + cx * rw2 + cy * rz2 - cz * ry2
            val d2y = cw * ry2 - cx * rz2 + cy * rw2 + cz * rx2
            val d2z = cw * rz2 + cx * ry2 - cy * rx2 + cz * rw2
            val d2w = cw * rw2 - cx * rx2 - cy * ry2 - cz * rz2

            boneDual[o4] = d1x + d2x
            boneDual[o4 + 1] = d1y + d2y
            boneDual[o4 + 2] = d1z + d2z
            boneDual[o4 + 3] = d1w + d2w
        }

        // Compute skinning dual quaternion: skin = bone * invBindTranslation(-bindX, -bindY, -bindZ)
        val ibx = -bindPosX[bone]
        val iby = -bindPosY[bone]
        val ibz = -bindPosZ[bone]
        // invBind is pure translation: qReal = (0,0,0,1), qDual = 0.5*(ibx, iby, ibz, 0)
        tmpInvBind[0] = ibx * 0.5f
        tmpInvBind[1] = iby * 0.5f
        tmpInvBind[2] = ibz * 0.5f
        tmpInvBind[3] = 0f

        skinReal[o4] = boneReal[o4]
        skinReal[o4 + 1] = boneReal[o4 + 1]
        skinReal[o4 + 2] = boneReal[o4 + 2]
        skinReal[o4 + 3] = boneReal[o4 + 3]

        // skinDual = boneReal * invBindDual + boneDual * (0,0,0,1)
        val brx = boneReal[o4]; val bry = boneReal[o4 + 1]; val brz = boneReal[o4 + 2]; val brw = boneReal[o4 + 3]
        val idx = tmpInvBind[0]; val idy = tmpInvBind[1]; val idz = tmpInvBind[2]
        skinDual[o4] = boneDual[o4] + (brw * idx + bry * idz - brz * idy)
        skinDual[o4 + 1] = boneDual[o4 + 1] + (brw * idy - brx * idz + brz * idx)
        skinDual[o4 + 2] = boneDual[o4 + 2] + (brw * idz + brx * idy - bry * idx)
        skinDual[o4 + 3] = boneDual[o4 + 3] + (-brx * idx - bry * idy - brz * idz)
    }

    /**
     * Ensures skinning quaternions stay in a consistent shortest-path hemisphere
     * relative to the Pelvis root so dual-quaternion blending across any joint
     * never takes the long arc or pinches mesh volume.
     */
    fun enforceHemisphereConsistency() {
        val rx0 = skinReal[0]; val ry0 = skinReal[1]; val rz0 = skinReal[2]; val rw0 = skinReal[3]
        for (b in 1 until SkeletonBones.COUNT) {
            val o = b * 4
            val dot = skinReal[o] * rx0 + skinReal[o + 1] * ry0 + skinReal[o + 2] * rz0 + skinReal[o + 3] * rw0
            if (dot < 0f) {
                skinReal[o] = -skinReal[o]
                skinReal[o + 1] = -skinReal[o + 1]
                skinReal[o + 2] = -skinReal[o + 2]
                skinReal[o + 3] = -skinReal[o + 3]
                skinDual[o] = -skinDual[o]
                skinDual[o + 1] = -skinDual[o + 1]
                skinDual[o + 2] = -skinDual[o + 2]
                skinDual[o + 3] = -skinDual[o + 3]
            }
        }
    }

    /**
     * Transforms a character-local point (px, py, pz) bound to `bone` (relative to bone origin)
     * into character-local posed coordinates, stored into `out[outOffset..outOffset+2]`.
     */
    fun transformBonePoint(
        bone: Int,
        px: Float, py: Float, pz: Float,
        out: FloatArray, outOffset: Int,
    ) {
        val o = bone * 4
        val qx = boneReal[o]; val qy = boneReal[o + 1]; val qz = boneReal[o + 2]; val qw = boneReal[o + 3]
        val dx = boneDual[o]; val dy = boneDual[o + 1]; val dz = boneDual[o + 2]; val dw = boneDual[o + 3]

        // Rotate point p by unit quaternion q: v + 2*cross(q.xyz, cross(q.xyz, v) + q.w*v)
        val cx1 = qy * pz - qz * py + qw * px
        val cy1 = qz * px - qx * pz + qw * py
        val cz1 = qx * py - qy * px + qw * pz
        val rx = px + 2f * (qy * cz1 - qz * cy1)
        val ry = py + 2f * (qz * cx1 - qx * cz1)
        val rz = pz + 2f * (qx * cy1 - qy * cx1)

        // Translation t = 2 * (qw*qd.xyz - dw*q.xyz + cross(q.xyz, qd.xyz))
        val tx = 2f * (qw * dx - dw * qx + (qy * dz - qz * dy))
        val ty = 2f * (qw * dy - dw * qy + (qz * dx - qx * dz))
        val tz = 2f * (qw * dz - dw * qz + (qx * dy - qy * dx))

        out[outOffset] = rx + tx
        out[outOffset + 1] = ry + ty
        out[outOffset + 2] = rz + tz
    }

    /** Computes world-space position of a bone-local point given character world origin & heading. */
    fun transformToWorld(
        bone: Int,
        px: Float, py: Float, pz: Float,
        charX: Float, charY: Float, charZ: Float, headingAng: Float,
        out: FloatArray, outOffset: Int,
    ) {
        transformBonePoint(bone, px, py, pz, out, outOffset)
        val lx = out[outOffset]
        val ly = out[outOffset + 1]
        val lz = out[outOffset + 2]
        val ca = cos(headingAng)
        val sa = sin(headingAng)
        out[outOffset] = charX + lx * ca - lz * sa
        out[outOffset + 1] = charY + ly
        out[outOffset + 2] = charZ + lx * sa + lz * ca
    }

    private fun eulerYXZToQuat(ry: Float, rx: Float, rz: Float, out: FloatArray) {
        val hy = ry * 0.5f; val hx = rx * 0.5f; val hz = rz * 0.5f
        val cy = cos(hy); val sy = sin(hy)
        val cx = cos(hx); val sx = sin(hx)
        val cz = cos(hz); val sz = sin(hz)
        // q = qY * qX * qZ
        // Intermediate t = qY * qX = (cy*sx, sy*cx, -sy*sx, cy*cx)
        val tx = cy * sx
        val ty = sy * cx
        val tz = -sy * sx
        val tw = cy * cx
        // q = t * qZ (0, 0, sz, cz)
        out[0] = tx * cz + ty * sz
        out[1] = ty * cz - tx * sz
        out[2] = tw * sz + tz * cz
        out[3] = tw * cz - tz * sz
    }

    private fun setDualFromTransQuat(
        tx: Float, ty: Float, tz: Float,
        q: FloatArray, qOff: Int,
        outD: FloatArray, dOff: Int,
    ) {
        val qx = q[qOff]; val qy = q[qOff + 1]; val qz = q[qOff + 2]; val qw = q[qOff + 3]
        outD[dOff] = 0.5f * (tx * qw + ty * qz - tz * qy)
        outD[dOff + 1] = 0.5f * (-tx * qz + ty * qw + tz * qx)
        outD[dOff + 2] = 0.5f * (tx * qy - ty * qx + tz * qw)
        outD[dOff + 3] = 0.5f * (-tx * qx - ty * qy - tz * qz)
    }

    private fun quatMul(
        a: FloatArray, aOff: Int,
        b: FloatArray, bOff: Int,
        out: FloatArray, oOff: Int,
    ) {
        val ax = a[aOff]; val ay = a[aOff + 1]; val az = a[aOff + 2]; val aw = a[aOff + 3]
        val bx = b[bOff]; val by = b[bOff + 1]; val bz = b[bOff + 2]; val bw = b[bOff + 3]
        out[oOff] = aw * bx + ax * bw + ay * bz - az * by
        out[oOff + 1] = aw * by - ax * bz + ay * bw + az * bx
        out[oOff + 2] = aw * bz + ax * by - ay * bx + az * bw
        out[oOff + 3] = aw * bw - ax * bx - ay * by - az * bz
    }

    private fun normalizeQuat(q: FloatArray, off: Int) {
        val l2 = q[off] * q[off] + q[off + 1] * q[off + 1] + q[off + 2] * q[off + 2] + q[off + 3] * q[off + 3]
        val inv = 1f / sqrt(l2.coerceAtLeast(1e-8f))
        q[off] *= inv
        q[off + 1] *= inv
        q[off + 2] *= inv
        q[off + 3] *= inv
    }
}

/**
 * Lightweight zero-allocation hierarchical 4x4 bone transform stack for skeletal animation
 * and vehicle rig articulation. Keeps parent bone matrices strictly rigid (translate + rotate)
 * and applies leaf scale only at draw time so exact inverse-scale normal matrices require zero inversion.
 */
internal class BoneRig(private val drawFn: MatrixDrawFn) {
    private val stack = Array(16) { FloatArray(16) }
    private var top = 0
    private val outM = FloatArray(16)
    private val outN = FloatArray(9)

    val current: FloatArray
        get() = stack[top]

    fun resetRoot(worldX: Float, worldY: Float, worldZ: Float, headingAng: Float) {
        top = 0
        val m = stack[0]
        val c = cos(-headingAng)
        val s = sin(-headingAng)
        // Maps local +X to Forward (cos(ang), 0, sin(ang)), +Y to Up, +Z to Right (-sin(ang), 0, cos(ang))
        m[0] = c; m[1] = 0f; m[2] = -s; m[3] = 0f
        m[4] = 0f; m[5] = 1f; m[6] = 0f; m[7] = 0f
        m[8] = s; m[9] = 0f; m[10] = c; m[11] = 0f
        m[12] = worldX; m[13] = worldY; m[14] = worldZ; m[15] = 1f
    }

    fun setCurrentMatrix(mat: FloatArray) {
        top = 0
        System.arraycopy(mat, 0, stack[0], 0, 16)
    }

    fun push() {
        if (top >= stack.lastIndex) return
        System.arraycopy(stack[top], 0, stack[top + 1], 0, 16)
        top++
    }

    fun pop() {
        if (top > 0) top--
    }

    fun getCurrentMatrix(out: FloatArray) {
        System.arraycopy(stack[top], 0, out, 0, 16)
    }

    fun translate(x: Float, y: Float, z: Float) {
        val m = stack[top]
        m[12] += m[0] * x + m[4] * y + m[8] * z
        m[13] += m[1] * x + m[5] * y + m[9] * z
        m[14] += m[2] * x + m[6] * y + m[10] * z
    }

    /** Pitch in the Forward (+X) / Up (+Y) plane. +rz swings hanging legs forward & aims gun up. */
    fun rotateZ(rad: Float) {
        if (rad == 0f) return
        val c = cos(rad)
        val s = sin(rad)
        val m = stack[top]
        val m0 = m[0]; val m1 = m[1]; val m2 = m[2]
        val m4 = m[4]; val m5 = m[5]; val m6 = m[6]
        m[0] = m0 * c + m4 * s
        m[1] = m1 * c + m5 * s
        m[2] = m2 * c + m6 * s
        m[4] = -m0 * s + m4 * c
        m[5] = -m1 * s + m5 * c
        m[6] = -m2 * s + m6 * c
    }

    /** Yaw twist around local Up (+Y). */
    fun rotateY(rad: Float) {
        if (rad == 0f) return
        val c = cos(rad)
        val s = sin(rad)
        val m = stack[top]
        val m0 = m[0]; val m1 = m[1]; val m2 = m[2]
        val m8 = m[8]; val m9 = m[9]; val m10 = m[10]
        m[0] = m0 * c - m8 * s
        m[1] = m1 * c - m9 * s
        m[2] = m2 * c - m10 * s
        m[8] = m0 * s + m8 * c
        m[9] = m1 * s + m9 * c
        m[10] = m2 * s + m10 * c
    }

    /** Roll / abduction in the Up (+Y) / Right (+Z) plane. */
    fun rotateX(rad: Float) {
        if (rad == 0f) return
        val c = cos(rad)
        val s = sin(rad)
        val m = stack[top]
        val m4 = m[4]; val m5 = m[5]; val m6 = m[6]
        val m8 = m[8]; val m9 = m[9]; val m10 = m[10]
        m[4] = m4 * c + m8 * s
        m[5] = m5 * c + m9 * s
        m[6] = m6 * c + m10 * s
        m[8] = -m4 * s + m8 * c
        m[9] = -m5 * s + m9 * c
        m[10] = -m6 * s + m10 * c
    }

    /**
     * Draws a mesh centered at local offset (ox, oy, oz) scaled by (sx, sy, sz)
     * inside the active bone's rigid coordinate frame with exact PBR normals.
     */
    fun draw(
        mesh: GpuMesh,
        ox: Float, oy: Float, oz: Float,
        sx: Float, sy: Float, sz: Float,
        col: FloatArray,
        texId: Int,
        mat: PbrMat,
    ) {
        val m = stack[top]
        val tx = m[12] + m[0] * ox + m[4] * oy + m[8] * oz
        val ty = m[13] + m[1] * ox + m[5] * oy + m[9] * oz
        val tz = m[14] + m[2] * ox + m[6] * oy + m[10] * oz

        outM[0] = m[0] * sx; outM[1] = m[1] * sx; outM[2] = m[2] * sx; outM[3] = 0f
        outM[4] = m[4] * sy; outM[5] = m[5] * sy; outM[6] = m[6] * sy; outM[7] = 0f
        outM[8] = m[8] * sz; outM[9] = m[9] * sz; outM[10] = m[10] * sz; outM[11] = 0f
        outM[12] = tx; outM[13] = ty; outM[14] = tz; outM[15] = 1f

        val isx = 1f / (if (abs(sx) < 0.001f) 0.001f else sx)
        val isy = 1f / (if (abs(sy) < 0.001f) 0.001f else sy)
        val isz = 1f / (if (abs(sz) < 0.001f) 0.001f else sz)
        outN[0] = m[0] * isx; outN[1] = m[1] * isx; outN[2] = m[2] * isx
        outN[3] = m[4] * isy; outN[4] = m[5] * isy; outN[5] = m[6] * isy
        outN[6] = m[8] * isz; outN[7] = m[9] * isz; outN[8] = m[10] * isz

        drawFn.drawMatrix(mesh, outM, outN, col, texId, mat)
    }

    /** Convenience helper to draw a Y-axis cylinder spanning forward along +X from the current joint. */
    fun drawCylForward(
        mesh: GpuMesh,
        length: Float,
        sy: Float, sz: Float,
        col: FloatArray,
        texId: Int,
        mat: PbrMat,
    ) {
        push()
        translate(length * 0.5f, 0f, 0f)
        rotateZ(-(Math.PI.toFloat() * 0.5f))
        draw(mesh, 0f, 0f, 0f, sy, length, sz, col, texId, mat)
        pop()
    }
}

internal fun interface MatrixDrawFn {
    fun drawMatrix(
        mesh: GpuMesh,
        model: FloatArray,
        normal: FloatArray,
        col: FloatArray,
        texId: Int,
        mat: PbrMat,
    )
}
