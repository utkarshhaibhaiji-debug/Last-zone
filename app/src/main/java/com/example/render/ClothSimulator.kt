package com.example.render

import android.opengl.GLES20
import com.example.game.Combatant
import com.example.game.terrainHeight
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Zero-allocation dynamic Verlet cloth physics simulator for combatant tactical capes,
 * ballistic vest waist hems, and trailing scarf/bandana ribbons.
 *
 * Uses pre-allocated pooled particle buffers and streams vertex positions/normals into a
 * single reusable GL_DYNAMIC_DRAW VBO without triggering garbage collection.
 */
internal class ClothSimulator(maxSlots: Int = 32) {
    companion object {
        private const val CAPE_COLS = 5
        private const val CAPE_ROWS = 5
        private const val CAPE_SEG_W = 3.1f
        private const val CAPE_SEG_H = 3.6f

        private const val HEM_COLS = 5
        private const val HEM_ROWS = 3
        private const val HEM_SEG_W = 3.0f
        private const val HEM_SEG_H = 2.6f

        private const val SCARF_LEN = 5
        private const val SCARF_SEG = 2.6f

        private const val MAX_VERTICES = 256
        private const val FLOATS_PER_VERT = 8
    }

    private class ClothGrid(
        val cols: Int,
        val rows: Int,
        val segW: Float,
        val segH: Float,
    ) {
        val count = cols * rows
        val pos = FloatArray(count * 3)
        val prev = FloatArray(count * 3)
        val norm = FloatArray(count * 3)
        var initialized = false

        fun resetAt(anchors: FloatArray, dirX: Float, dirY: Float, dirZ: Float) {
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val idx = (r * cols + c) * 3
                    val ac = c * 3
                    val px = anchors[ac] + dirX * (r * segH)
                    val py = anchors[ac + 1] + dirY * (r * segH)
                    val pz = anchors[ac + 2] + dirZ * (r * segH)
                    pos[idx] = px; pos[idx + 1] = py; pos[idx + 2] = pz
                    prev[idx] = px; prev[idx + 1] = py; prev[idx + 2] = pz
                }
            }
            initialized = true
        }
    }

    private class RibbonChain(val count: Int, val segLen: Float) {
        val pos = FloatArray(count * 3)
        val prev = FloatArray(count * 3)
        var initialized = false

        fun resetAt(ax: Float, ay: Float, az: Float, dx: Float, dy: Float, dz: Float) {
            for (i in 0 until count) {
                val o = i * 3
                val px = ax + dx * (i * segLen)
                val py = ay + dy * (i * segLen)
                val pz = az + dz * (i * segLen)
                pos[o] = px; pos[o + 1] = py; pos[o + 2] = pz
                prev[o] = px; prev[o + 1] = py; prev[o + 2] = pz
            }
            initialized = true
        }
    }

    private class CombatantCloth {
        val cape = ClothGrid(CAPE_COLS, CAPE_ROWS, CAPE_SEG_W, CAPE_SEG_H)
        val hem = ClothGrid(HEM_COLS, HEM_ROWS, HEM_SEG_W, HEM_SEG_H)
        val scarfL = RibbonChain(SCARF_LEN, SCARF_SEG)
        val scarfR = RibbonChain(SCARF_LEN, SCARF_SEG)
        var lastX = 0f
        var lastY = 0f
        var lastZ = 0f
        var hasPos = false
    }

    private val slots = Array(maxSlots) { CombatantCloth() }

    private val capeAnchors = FloatArray(CAPE_COLS * 3)
    private val hemAnchors = FloatArray(HEM_COLS * 3)
    private val scarfAnchorL = FloatArray(3)
    private val scarfAnchorR = FloatArray(3)
    private val colChest = FloatArray(3)
    private val colSpine = FloatArray(3)
    private val colPelvis = FloatArray(3)
    private val colBack = FloatArray(3)

    private val vertexScratch = FloatArray(MAX_VERTICES * FLOATS_PER_VERT)
    private val uploadBuf: FloatBuffer = ByteBuffer
        .allocateDirect(MAX_VERTICES * FLOATS_PER_VERT * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    var dynamicVbo: Int = 0
        private set

    fun initGl() {
        val vbos = IntArray(1)
        GLES20.glGenBuffers(1, vbos, 0)
        dynamicVbo = vbos[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, dynamicVbo)
        GLES20.glBufferData(
            GLES20.GL_ARRAY_BUFFER,
            MAX_VERTICES * FLOATS_PER_VERT * 4,
            null,
            GLES20.GL_DYNAMIC_DRAW,
        )
    }

    fun stepForCombatant(
        q: Combatant,
        skel: DualQuatSkeleton,
        worldT: Float,
        dt: Float,
        fullDetail: Boolean,
    ) {
        val slot = slots[q.id.coerceIn(0, slots.lastIndex)]
        val stepDt = dt.coerceIn(0.001f, 0.032f)
        val teleported = !slot.hasPos ||
            abs(q.x - slot.lastX) + abs(q.py - slot.lastY) + abs(q.y - slot.lastZ) > 95f
        slot.lastX = q.x
        slot.lastY = q.py
        slot.lastZ = q.y
        slot.hasPos = true

        skel.transformToWorld(SkeletonBones.CHEST, 0f, 30.2f, 0f, q.x, q.py, q.y, q.ang, colChest, 0)
        skel.transformToWorld(SkeletonBones.SPINE, 0f, 24.8f, 0f, q.x, q.py, q.y, q.ang, colSpine, 0)
        skel.transformToWorld(SkeletonBones.PELVIS, 0f, 20.0f, 0f, q.x, q.py, q.y, q.ang, colPelvis, 0)
        skel.transformToWorld(SkeletonBones.CHEST, -6.4f, 29.2f, 0f, q.x, q.py, q.y, q.ang, colBack, 0)

        for (c in 0 until CAPE_COLS) {
            val zLocal = (c - 2) * 3.1f
            val xLocal = -4.2f - (2 - abs(c - 2)) * 0.45f
            skel.transformToWorld(SkeletonBones.CHEST, xLocal, 33.4f, zLocal, q.x, q.py, q.y, q.ang, capeAnchors, c * 3)
        }

        val ca = cos(q.ang)
        val sa = sin(q.ang)
        if (teleported || !slot.cape.initialized) {
            slot.cape.resetAt(capeAnchors, -ca * 0.28f, -0.96f, -sa * 0.28f)
        }

        val windX = cos(worldT * 0.65f + q.x * 0.008f) * 48f + 36f
        val windZ = sin(worldT * 0.85f + q.y * 0.008f) * 42f
        val damp = 0.91f

        stepGrid(slot.cape, capeAnchors, stepDt, damp, gravity = -290f, windX, windZ, q.py)
        collideGrid(slot.cape)

        if (fullDetail) {
            for (c in 0 until HEM_COLS) {
                val frac = (c - 2) / 2f
                val ang = frac * 1.35f
                val hx = cos(ang) * 5.6f
                val hz = sin(ang) * 6.5f
                skel.transformToWorld(SkeletonBones.SPINE, hx, 21.6f, hz, q.x, q.py, q.y, q.ang, hemAnchors, c * 3)
            }
            if (teleported || !slot.hem.initialized) {
                slot.hem.resetAt(hemAnchors, ca * 0.14f, -0.98f, sa * 0.14f)
            }
            stepGrid(slot.hem, hemAnchors, stepDt, damp = 0.88f, gravity = -310f, windX * 0.6f, windZ * 0.6f, q.py)
            collideHem(slot.hem)

            skel.transformToWorld(SkeletonBones.CHEST, -3.4f, 34.0f, -1.6f, q.x, q.py, q.y, q.ang, scarfAnchorL, 0)
            skel.transformToWorld(SkeletonBones.CHEST, -3.4f, 34.0f, 1.6f, q.x, q.py, q.y, q.ang, scarfAnchorR, 0)
            if (teleported || !slot.scarfL.initialized) {
                slot.scarfL.resetAt(scarfAnchorL[0], scarfAnchorL[1], scarfAnchorL[2], -ca * 0.65f, -0.75f, -sa * 0.65f - 0.18f)
                slot.scarfR.resetAt(scarfAnchorR[0], scarfAnchorR[1], scarfAnchorR[2], -ca * 0.65f, -0.75f, -sa * 0.65f + 0.18f)
            }
            stepRibbon(slot.scarfL, scarfAnchorL, stepDt, windX * 1.35f, windZ * 1.35f, worldT + q.id)
            stepRibbon(slot.scarfR, scarfAnchorR, stepDt, windX * 1.35f, windZ * 1.35f, worldT + q.id + 1.9f)
        }
    }

    fun uploadCapeAndHem(qId: Int, includeHem: Boolean): Int {
        val slot = slots[qId.coerceIn(0, slots.lastIndex)]
        if (!slot.cape.initialized) return 0
        var floatPtr = 0
        floatPtr = writeGridMesh(slot.cape, floatPtr)
        if (includeHem && slot.hem.initialized) {
            floatPtr = writeGridMesh(slot.hem, floatPtr)
        }
        if (floatPtr == 0) return 0
        uploadScratch(floatPtr)
        return floatPtr / FLOATS_PER_VERT
    }

    fun uploadHemOnly(qId: Int): Int {
        val slot = slots[qId.coerceIn(0, slots.lastIndex)]
        if (!slot.hem.initialized) return 0
        val floatPtr = writeGridMesh(slot.hem, 0)
        if (floatPtr == 0) return 0
        uploadScratch(floatPtr)
        return floatPtr / FLOATS_PER_VERT
    }

    fun uploadScarfRibbons(qId: Int): Int {
        val slot = slots[qId.coerceIn(0, slots.lastIndex)]
        if (!slot.scarfL.initialized || !slot.scarfR.initialized) return 0
        var floatPtr = 0
        floatPtr = writeRibbonMesh(slot.scarfL, width = 1.45f, floatPtr)
        floatPtr = writeRibbonMesh(slot.scarfR, width = 1.45f, floatPtr)
        if (floatPtr == 0) return 0
        uploadScratch(floatPtr)
        return floatPtr / FLOATS_PER_VERT
    }

    private fun uploadScratch(floatCount: Int) {
        uploadBuf.clear()
        uploadBuf.put(vertexScratch, 0, floatCount)
        uploadBuf.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, dynamicVbo)
        GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, floatCount * 4, uploadBuf)
    }

    private fun stepGrid(
        g: ClothGrid,
        anchors: FloatArray,
        dt: Float,
        damp: Float,
        gravity: Float,
        windX: Float,
        windZ: Float,
        charPy: Float,
    ) {
        val dt2 = dt * dt
        val cols = g.cols
        val rows = g.rows
        val pos = g.pos
        val prev = g.prev

        for (c in 0 until cols) {
            val o = c * 3
            pos[o] = anchors[o]; pos[o + 1] = anchors[o + 1]; pos[o + 2] = anchors[o + 2]
            prev[o] = pos[o]; prev[o + 1] = pos[o + 1]; prev[o + 2] = pos[o + 2]
        }

        for (r in 1 until rows) {
            val flutter = 0.65f + 0.35f * sin(windX * 0.05f + r * 1.1f)
            for (c in 0 until cols) {
                val o = (r * cols + c) * 3
                val px = pos[o]; val py = pos[o + 1]; val pz = pos[o + 2]
                val vx = (px - prev[o]) * damp
                val vy = (py - prev[o + 1]) * damp
                val vz = (pz - prev[o + 2]) * damp
                prev[o] = px; prev[o + 1] = py; prev[o + 2] = pz
                pos[o] = px + vx + windX * flutter * dt2
                pos[o + 1] = py + vy + gravity * dt2
                pos[o + 2] = pz + vz + windZ * flutter * dt2
            }
        }

        val diagLen = sqrt(g.segW * g.segW + g.segH * g.segH)
        repeat(2) {
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val i0 = (r * cols + c) * 3
                    val pin0 = r == 0
                    if (c + 1 < cols) {
                        val i1 = (r * cols + c + 1) * 3
                        relaxEdge(pos, i0, i1, g.segW, pin0, pin1 = (r == 0))
                    }
                    if (r + 1 < rows) {
                        val i1 = ((r + 1) * cols + c) * 3
                        relaxEdge(pos, i0, i1, g.segH, pin0, pin1 = false)
                        if (c + 1 < cols) {
                            val iDiag = ((r + 1) * cols + c + 1) * 3
                            relaxEdge(pos, i0, iDiag, diagLen, pin0, pin1 = false)
                        }
                        if (c - 1 >= 0) {
                            val iDiag2 = ((r + 1) * cols + c - 1) * 3
                            relaxEdge(pos, i0, iDiag2, diagLen, pin0, pin1 = false)
                        }
                    }
                }
            }
            val minY = charPy + 2.2f
            for (r in 1 until rows) {
                for (c in 0 until cols) {
                    val o = (r * cols + c) * 3
                    val floor = maxOf(minY, terrainHeight(pos[o], pos[o + 2]) + 1.5f)
                    if (pos[o + 1] < floor) pos[o + 1] = floor
                }
            }
        }
    }

    private fun collideGrid(g: ClothGrid) {
        val pos = g.pos
        for (r in 1 until g.rows) {
            for (c in 0 until g.cols) {
                val o = (r * g.cols + c) * 3
                pushOutSphere(pos, o, colBack, 7.6f)
                pushOutSphere(pos, o, colChest, 7.4f)
                pushOutSphere(pos, o, colSpine, 7.2f)
                pushOutSphere(pos, o, colPelvis, 7.4f)
            }
        }
    }

    private fun collideHem(g: ClothGrid) {
        val pos = g.pos
        for (r in 1 until g.rows) {
            for (c in 0 until g.cols) {
                val o = (r * g.cols + c) * 3
                pushOutSphere(pos, o, colPelvis, 7.1f)
            }
        }
    }

    private fun stepRibbon(
        rib: RibbonChain,
        anchor: FloatArray,
        dt: Float,
        windX: Float,
        windZ: Float,
        phase: Float,
    ) {
        val pos = rib.pos
        val prev = rib.prev
        pos[0] = anchor[0]; pos[1] = anchor[1]; pos[2] = anchor[2]
        prev[0] = anchor[0]; prev[1] = anchor[1]; prev[2] = anchor[2]
        val dt2 = dt * dt
        for (i in 1 until rib.count) {
            val o = i * 3
            val px = pos[o]; val py = pos[o + 1]; val pz = pos[o + 2]
            val vx = (px - prev[o]) * 0.90f
            val vy = (py - prev[o + 1]) * 0.90f
            val vz = (pz - prev[o + 2]) * 0.90f
            prev[o] = px; prev[o + 1] = py; prev[o + 2] = pz
            val wave = sin(phase * 4.5f + i * 1.15f)
            pos[o] = px + vx + (windX + wave * 28f) * dt2
            pos[o + 1] = py + vy + (-210f + cos(phase * 3.8f + i) * 35f) * dt2
            pos[o + 2] = pz + vz + (windZ + wave * 34f) * dt2
        }
        repeat(2) {
            for (i in 0 until rib.count - 1) {
                relaxEdge(pos, i * 3, (i + 1) * 3, rib.segLen, i == 0, false)
            }
            for (i in 1 until rib.count) {
                pushOutSphere(pos, i * 3, colBack, 7.4f)
                pushOutSphere(pos, i * 3, colChest, 7.2f)
            }
        }
    }

    private fun relaxEdge(
        pos: FloatArray,
        i0: Int, i1: Int,
        rest: Float,
        pin0: Boolean,
        pin1: Boolean,
    ) {
        if (pin0 && pin1) return
        val dx = pos[i1] - pos[i0]
        val dy = pos[i1 + 1] - pos[i0 + 1]
        val dz = pos[i1 + 2] - pos[i0 + 2]
        val d = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.0001f)
        val diff = (d - rest) / d
        when {
            pin0 -> {
                pos[i1] -= dx * diff
                pos[i1 + 1] -= dy * diff
                pos[i1 + 2] -= dz * diff
            }
            pin1 -> {
                pos[i0] += dx * diff
                pos[i0 + 1] += dy * diff
                pos[i0 + 2] += dz * diff
            }
            else -> {
                val h = diff * 0.5f
                pos[i0] += dx * h; pos[i0 + 1] += dy * h; pos[i0 + 2] += dz * h
                pos[i1] -= dx * h; pos[i1 + 1] -= dy * h; pos[i1 + 2] -= dz * h
            }
        }
    }

    private fun pushOutSphere(pos: FloatArray, o: Int, center: FloatArray, radius: Float) {
        val dx = pos[o] - center[0]
        val dy = pos[o + 1] - center[1]
        val dz = pos[o + 2] - center[2]
        val d2 = dx * dx + dy * dy + dz * dz
        if (d2 < radius * radius) {
            val d = sqrt(d2.coerceAtLeast(0.0001f))
            val s = radius / d
            pos[o] = center[0] + dx * s
            pos[o + 1] = center[1] + dy * s
            pos[o + 2] = center[2] + dz * s
        }
    }

    private fun writeGridMesh(g: ClothGrid, startPtr: Int): Int {
        val cols = g.cols
        val rows = g.rows
        val pos = g.pos
        val norm = g.norm
        for (r in 0 until rows) {
            val rPrev = (r - 1).coerceAtLeast(0)
            val rNext = (r + 1).coerceAtMost(rows - 1)
            for (c in 0 until cols) {
                val cPrev = (c - 1).coerceAtLeast(0)
                val cNext = (c + 1).coerceAtMost(cols - 1)
                val il = (r * cols + cPrev) * 3
                val ir = (r * cols + cNext) * 3
                val iu = (rPrev * cols + c) * 3
                val id = (rNext * cols + c) * 3
                val ux = pos[ir] - pos[il]; val uy = pos[ir + 1] - pos[il + 1]; val uz = pos[ir + 2] - pos[il + 2]
                val vx = pos[id] - pos[iu]; val vy = pos[id + 1] - pos[iu + 1]; val vz = pos[id + 2] - pos[iu + 2]
                var nx = uy * vz - uz * vy
                var ny = uz * vx - ux * vz
                var nz = ux * vy - uy * vx
                val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
                nx /= l; ny /= l; nz /= l
                val o = (r * cols + c) * 3
                norm[o] = nx; norm[o + 1] = ny; norm[o + 2] = nz
            }
        }

        var ptr = startPtr
        fun emit(r: Int, c: Int) {
            val o = (r * cols + c) * 3
            val u = c.toFloat() / (cols - 1)
            val v = r.toFloat() / (rows - 1)
            vertexScratch[ptr++] = pos[o]; vertexScratch[ptr++] = pos[o + 1]; vertexScratch[ptr++] = pos[o + 2]
            vertexScratch[ptr++] = norm[o]; vertexScratch[ptr++] = norm[o + 1]; vertexScratch[ptr++] = norm[o + 2]
            vertexScratch[ptr++] = u; vertexScratch[ptr++] = v
        }

        for (r in 0 until rows - 1) {
            for (c in 0 until cols - 1) {
                emit(r, c); emit(r + 1, c); emit(r, c + 1)
                emit(r, c + 1); emit(r + 1, c); emit(r + 1, c + 1)
            }
        }
        return ptr
    }

    private fun writeRibbonMesh(rib: RibbonChain, width: Float, startPtr: Int): Int {
        var ptr = startPtr
        val pos = rib.pos
        for (i in 0 until rib.count - 1) {
            val i0 = i * 3
            val i1 = (i + 1) * 3
            val dx = pos[i1] - pos[i0]
            val dy = pos[i1 + 1] - pos[i0 + 1]
            val dz = pos[i1 + 2] - pos[i0 + 2]
            var sx = dz
            var sz = -dx
            val sl = sqrt(sx * sx + sz * sz).coerceAtLeast(0.001f)
            sx = (sx / sl) * (width * (1f - i * 0.14f))
            sz = (sz / sl) * (width * (1f - i * 0.14f))
            var nx = -dy * sz
            var ny = dz * sx - dx * sz
            var nz = dy * sx
            val nl = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
            nx /= nl; ny /= nl; nz /= nl

            val v0 = i.toFloat() / (rib.count - 1)
            val v1 = (i + 1).toFloat() / (rib.count - 1)

            fun push(x: Float, y: Float, z: Float, u: Float, v: Float) {
                vertexScratch[ptr++] = x; vertexScratch[ptr++] = y; vertexScratch[ptr++] = z
                vertexScratch[ptr++] = nx; vertexScratch[ptr++] = ny; vertexScratch[ptr++] = nz
                vertexScratch[ptr++] = u; vertexScratch[ptr++] = v
            }
            push(pos[i0] - sx, pos[i0 + 1], pos[i0 + 2] - sz, 0f, v0)
            push(pos[i1] - sx, pos[i1 + 1], pos[i1 + 2] - sz, 0f, v1)
            push(pos[i0] + sx, pos[i0 + 1], pos[i0 + 2] + sz, 1f, v0)
            push(pos[i0] + sx, pos[i0 + 1], pos[i0 + 2] + sz, 1f, v0)
            push(pos[i1] - sx, pos[i1 + 1], pos[i1 + 2] - sz, 0f, v1)
            push(pos[i1] + sx, pos[i1 + 1], pos[i1 + 2] + sz, 1f, v1)
        }
        return ptr
    }
}
