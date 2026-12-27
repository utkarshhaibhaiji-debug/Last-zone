package com.example.render

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight zero-allocation hierarchical 4x4 bone transform stack for skeletal animation.
 * Keeps parent bone matrices strictly rigid (translate + rotate) and applies leaf scale only
 * at draw time so exact inverse-scale normal matrices require zero matrix inversion.
 */
internal class BoneRig(private val drawFn: MatrixDrawFn) {
    private val stack = Array(16) { FloatArray(16) }
    private var top = 0
    private val tmp = FloatArray(16)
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

    fun push() {
        if (top >= stack.lastIndex) return
        System.arraycopy(stack[top], 0, stack[top + 1], 0, 16)
        top++
    }

    fun pop() {
        if (top > 0) top--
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

    /** Convenience helper to draw a cylinder/box limb spanning downward along -Y from the current joint. */
    fun drawLimbDown(
        mesh: GpuMesh,
        length: Float,
        rx: Float, rz: Float,
        col: FloatArray,
        texId: Int,
        mat: PbrMat,
    ) {
        draw(mesh, 0f, -length * 0.5f, 0f, rx, length, rz, col, texId, mat)
    }

    /** Convenience helper to draw a limb spanning forward along +X from the current joint. */
    fun drawLimbForward(
        mesh: GpuMesh,
        length: Float,
        sy: Float, sz: Float,
        col: FloatArray,
        texId: Int,
        mat: PbrMat,
    ) {
        draw(mesh, length * 0.5f, 0f, 0f, length, sy, sz, col, texId, mat)
    }

    /** Draws a Y-axis cylinder mesh (such as meshCylC) spanning forward along +X from the current joint. */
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

    /** Unused scratch kept private for future IK extensions */
    @Suppress("unused")
    private fun scratch(): FloatArray = tmp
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
