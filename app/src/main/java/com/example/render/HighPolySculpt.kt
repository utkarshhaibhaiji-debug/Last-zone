package com.example.render

import android.opengl.GLES20
import com.example.game.GameConst
import com.example.game.PerlinNoise
import com.example.game.terrainHeight
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal class TerrainChunk(
    val vbo: Int,
    val cx: Float,
    val cz: Float,
    val halfSpan: Float,
)

internal class ChunkedTerrain(
    val grid: Int,
    val chunkSpan: Float,
    val chunks: Array<TerrainChunk>,
    val iboLod0: Int,
    val indexCountLod0: Int,
    val iboLod1: Int,
    val indexCountLod1: Int,
)

internal class SculptedWorldMeshes(
    val mountainVariants: Array<GpuMesh>,
    val rockLod0: Array<GpuMesh>,
    val rockLod1: Array<GpuMesh>,
    val rockLod2: Array<GpuMesh>,
)

/**
 * Memory-safe procedural high-poly sculptor for alpine mountains, stratified/chiseled boulders
 * (3 seed variants x 3 LOD tiers), and 8x8 indexed LOD terrain chunks with edge skirts.
 */
internal object HighPolySculpt {
    const val TERRAIN_GRID = 8
    const val CHUNK_QUADS = 24 // 8 * 24 = 192x192 effective island resolution (4x denser than 96x96)
    private const val SKIRT_DROP = 22f

    fun buildChunkedTerrain(): ChunkedTerrain {
        val margin = 320f
        val minX = -margin
        val minZ = -margin
        val totalSpan = GameConst.MAP + margin * 2f
        val chunkSpan = totalSpan / TERRAIN_GRID
        val step = chunkSpan / CHUNK_QUADS
        val stride = CHUNK_QUADS + 1 // 25 verts per side
        val surfVerts = stride * stride // 625
        val skirtVerts = stride * 4 // 100
        val totalVerts = surfVerts + skirtVerts // 725
        val floatCount = totalVerts * 8
        val eps = 22f // sharper normals for gullies and sculpted ridge crests
        val uvRep = 96f

        val data = FloatArray(floatCount)
        val nTmp = FloatArray(3)
        val vboBuf = ByteBuffer.allocateDirect(floatCount * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

        fun sampleHeight(wx: Float, wz: Float): Float {
            return if (wx <= minX + 1f || wx >= minX + totalSpan - 1f || wz <= minZ + 1f || wz >= minZ + totalSpan - 1f) {
                -16f
            } else {
                terrainHeight(wx, wz)
            }
        }

        fun sampleNormal(wx: Float, wz: Float, out: FloatArray) {
            val hl = terrainHeight(wx - eps, wz)
            val hr = terrainHeight(wx + eps, wz)
            val hd = terrainHeight(wx, wz - eps)
            val hu = terrainHeight(wx, wz + eps)
            val nx = hl - hr
            val ny = 2f * eps
            val nz = hd - hu
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
            out[0] = nx / len
            out[1] = ny / len
            out[2] = nz / len
        }

        fun writeVert(vIdx: Int, wx: Float, wy: Float, wz: Float, nx: Float, ny: Float, nz: Float, u: Float, w: Float) {
            val p = vIdx * 8
            data[p] = wx
            data[p + 1] = wy
            data[p + 2] = wz
            data[p + 3] = nx
            data[p + 4] = ny
            data[p + 5] = nz
            data[p + 6] = u
            data[p + 7] = w
        }

        val chunks = Array(TERRAIN_GRID * TERRAIN_GRID) { ci ->
            val gz = ci / TERRAIN_GRID
            val gx = ci % TERRAIN_GRID
            val x0 = minX + gx * chunkSpan
            val z0 = minZ + gz * chunkSpan

            for (iz in 0..CHUNK_QUADS) {
                val wz = z0 + iz * step
                val vUv = ((gz * CHUNK_QUADS + iz).toFloat() / (TERRAIN_GRID * CHUNK_QUADS)) * uvRep
                for (ix in 0..CHUNK_QUADS) {
                    val wx = x0 + ix * step
                    val uUv = ((gx * CHUNK_QUADS + ix).toFloat() / (TERRAIN_GRID * CHUNK_QUADS)) * uvRep
                    val wy = sampleHeight(wx, wz)
                    sampleNormal(wx, wz, nTmp)
                    writeVert(iz * stride + ix, wx, wy, wz, nTmp[0], nTmp[1], nTmp[2], uUv, vUv)
                }
            }

            // Copy border verts downward to form crack-hiding skirts at LOD transitions
            var sBase = surfVerts
            // North edge (iz = 0)
            for (ix in 0..CHUNK_QUADS) {
                val src = ix * 8
                writeVert(sBase++, data[src], data[src + 1] - SKIRT_DROP, data[src + 2], data[src + 3], data[src + 4], data[src + 5], data[src + 6], data[src + 7])
            }
            // South edge (iz = CHUNK_QUADS)
            for (ix in 0..CHUNK_QUADS) {
                val src = (CHUNK_QUADS * stride + ix) * 8
                writeVert(sBase++, data[src], data[src + 1] - SKIRT_DROP, data[src + 2], data[src + 3], data[src + 4], data[src + 5], data[src + 6], data[src + 7])
            }
            // West edge (ix = 0)
            for (iz in 0..CHUNK_QUADS) {
                val src = (iz * stride) * 8
                writeVert(sBase++, data[src], data[src + 1] - SKIRT_DROP, data[src + 2], data[src + 3], data[src + 4], data[src + 5], data[src + 6], data[src + 7])
            }
            // East edge (ix = CHUNK_QUADS)
            for (iz in 0..CHUNK_QUADS) {
                val src = (iz * stride + CHUNK_QUADS) * 8
                writeVert(sBase++, data[src], data[src + 1] - SKIRT_DROP, data[src + 2], data[src + 3], data[src + 4], data[src + 5], data[src + 6], data[src + 7])
            }

            vboBuf.position(0)
            vboBuf.put(data, 0, floatCount)
            vboBuf.position(0)
            val vboIds = IntArray(1)
            GLES20.glGenBuffers(1, vboIds, 0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboIds[0])
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, floatCount * 4, vboBuf, GLES20.GL_STATIC_DRAW)

            TerrainChunk(
                vbo = vboIds[0],
                cx = x0 + chunkSpan * 0.5f,
                cz = z0 + chunkSpan * 0.5f,
                halfSpan = chunkSpan * 0.5f,
            )
        }

        val lod0Idx = buildTerrainIndices(stride, stepCells = 1)
        val lod1Idx = buildTerrainIndices(stride, stepCells = 2)
        return ChunkedTerrain(
            grid = TERRAIN_GRID,
            chunkSpan = chunkSpan,
            chunks = chunks,
            iboLod0 = uploadIndices(lod0Idx),
            indexCountLod0 = lod0Idx.size,
            iboLod1 = uploadIndices(lod1Idx),
            indexCountLod1 = lod1Idx.size,
        )
    }

    internal fun buildTerrainIndices(stride: Int, stepCells: Int): ShortArray {
        val cells = (stride - 1) / stepCells
        val surfVerts = stride * stride
        val idxCount = (cells * cells + cells * 4) * 6
        val out = ShortArray(idxCount)
        var p = 0

        fun emitQuad(a: Int, b: Int, c: Int, d: Int) {
            out[p++] = a.toShort()
            out[p++] = b.toShort()
            out[p++] = c.toShort()
            out[p++] = b.toShort()
            out[p++] = d.toShort()
            out[p++] = c.toShort()
        }

        // Surface grid (CCW upward +Y normal)
        for (iz in 0 until cells) {
            val z0 = iz * stepCells
            val z1 = z0 + stepCells
            for (ix in 0 until cells) {
                val x0 = ix * stepCells
                val x1 = x0 + stepCells
                val i00 = z0 * stride + x0
                val i10 = z0 * stride + x1
                val i01 = z1 * stride + x0
                val i11 = z1 * stride + x1
                emitQuad(i00, i01, i10, i11)
            }
        }

        // North skirt (iz = 0, faces -Z)
        val nBase = surfVerts
        for (ix in 0 until cells) {
            val x0 = ix * stepCells
            val x1 = x0 + stepCells
            emitQuad(x1, nBase + x1, x0, nBase + x0)
        }
        // South skirt (iz = stride - 1, faces +Z)
        val sBase = surfVerts + stride
        val sRow = (stride - 1) * stride
        for (ix in 0 until cells) {
            val x0 = ix * stepCells
            val x1 = x0 + stepCells
            emitQuad(sRow + x0, sBase + x0, sRow + x1, sBase + x1)
        }
        // West skirt (ix = 0, faces -X)
        val wBase = surfVerts + stride * 2
        for (iz in 0 until cells) {
            val z0 = iz * stepCells
            val z1 = z0 + stepCells
            emitQuad(z0 * stride, wBase + z0, z1 * stride, wBase + z1)
        }
        // East skirt (ix = stride - 1, faces +X)
        val eBase = surfVerts + stride * 3
        val eCol = stride - 1
        for (iz in 0 until cells) {
            val z0 = iz * stepCells
            val z1 = z0 + stepCells
            emitQuad(z1 * stride + eCol, eBase + z1, z0 * stride + eCol, eBase + z0)
        }
        return out
    }

    private fun uploadIndices(indices: ShortArray): Int {
        val sb: ShortBuffer = ByteBuffer.allocateDirect(indices.size * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .put(indices)
        sb.position(0)
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ids[0])
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, indices.size * 2, sb, GLES20.GL_STATIC_DRAW)
        return ids[0]
    }

    fun buildSculptedMeshes(uploadColored: (FloatArray) -> GpuMesh): SculptedWorldMeshes {
        val mountains = Array(3) { i -> uploadColored(buildMountainPeakData(seed = i * 17.3f + 3.1f)) }
        val r0 = Array(3) { i -> uploadColored(buildSculptedRockData(seed = i * 11.7f + 1.9f, subdiv = 3)) }
        val r1 = Array(3) { i -> uploadColored(buildSculptedRockData(seed = i * 11.7f + 1.9f, subdiv = 2)) }
        val r2 = Array(3) { i -> uploadColored(buildSculptedRockData(seed = i * 11.7f + 1.9f, subdiv = 1)) }
        return SculptedWorldMeshes(mountains, r0, r1, r2)
    }

    /**
     * Sculpted high-poly alpine peak with radiating glacial ridges, gullies, talus apron,
     * smoothed crease normals, and vertex colors encoding rock strata, crevice AO, and snow drift.
     * Normalized radius ~1.0 and height ~1.0 so callers scale directly by (m.rad, m.h, m.rad).
     */
    internal fun buildMountainPeakData(seed: Float, segs: Int = 28, rings: Int = 14): FloatArray {
        val cols = segs + 1
        val rows = rings + 1
        val px = FloatArray(cols * rows)
        val py = FloatArray(cols * rows)
        val pz = FloatArray(cols * rows)
        val uArr = FloatArray(cols * rows)
        val vArr = FloatArray(cols * rows)
        val aoArr = FloatArray(cols * rows)

        val ox = seed * 0.43f
        val oz = seed * 0.71f
        val ridgeCount = 4 + (seed.toInt() and 1)

        for (ri in 0..rings) {
            val t = ri.toFloat() / rings // 0 = base apron, 1 = summit
            val baseRad = (1f - t).pow(0.86f) * (1.06f - 0.08f * t)
            for (si in 0..segs) {
                val u = si.toFloat() / segs
                val a = (if (si == segs) 0f else u * 6.2831855f)
                val ca = cos(a)
                val sa = sin(a)

                // Radiating glacial arête ridges & carved gullies
                val ridgeWave = abs(sin(a * ridgeCount * 0.5f + seed * 0.2f))
                val noiseDomainX = ca * (1.4f + (1f - t) * 1.1f) + ox
                val noiseDomainZ = sa * (1.4f + (1f - t) * 1.1f) + oz
                val ridged = PerlinNoise.ridged(noiseDomainX * 1.45f, noiseDomainZ * 1.45f, octaves = 4)
                val warped = PerlinNoise.warpedFbm(noiseDomainX * 1.8f, noiseDomainZ * 1.8f, octaves = 3, warpAmp = 0.45f)
                val crag = PerlinNoise.turbulence(noiseDomainX * 2.8f, noiseDomainZ * 2.8f, octaves = 3)

                val envelope = sin(t * 3.1415927f).coerceAtLeast(0f)
                val radWarp = 1f + (ridged - 0.42f) * 0.56f * (1f - t * 0.65f) +
                    warped * 0.24f * (1f - t * 0.45f) +
                    (1f - ridgeWave) * 0.16f * envelope

                val strata = sin(t * 24f + warped * 3.2f) * 0.022f * envelope
                val summitShiftX = sin(seed * 1.7f) * 0.09f * t
                val summitShiftZ = cos(seed * 2.1f) * 0.09f * t

                val rFinal = if (ri == rings) 0f else (baseRad * radWarp + strata).coerceAtLeast(0.02f)
                val hFinal = if (ri == 0) {
                    0f
                } else {
                    (t.pow(1.16f) + (ridged - 0.35f) * 0.19f * envelope + strata * 0.7f - (1f - crag) * 0.06f * envelope)
                        .coerceIn(0f, 1.06f)
                }

                val idx = ri * cols + si
                px[idx] = summitShiftX + ca * rFinal
                py[idx] = hFinal
                pz[idx] = summitShiftZ + sa * rFinal
                uArr[idx] = u * 3.5f
                vArr[idx] = t * 2.4f
                aoArr[idx] = (0.58f + ridged * 0.28f + t * 0.24f - (1f - ridgeWave) * 0.12f * envelope)
                    .coerceIn(0.46f, 1.05f)
            }
        }

        // Accumulate smooth area-weighted normals
        val nx = FloatArray(cols * rows)
        val ny = FloatArray(cols * rows)
        val nz = FloatArray(cols * rows)
        fun addFace(a: Int, b: Int, c: Int) {
            val ux = px[b] - px[a]; val uy = py[b] - py[a]; val uz = pz[b] - pz[a]
            val vx = px[c] - px[a]; val vy = py[c] - py[a]; val vz = pz[c] - pz[a]
            val fx = uy * vz - uz * vy
            val fy = uz * vx - ux * vz
            val fz = ux * vy - uy * vx
            nx[a] += fx; ny[a] += fy; nz[a] += fz
            nx[b] += fx; ny[b] += fy; nz[b] += fz
            nx[c] += fx; ny[c] += fy; nz[c] += fz
        }
        for (ri in 0 until rings) {
            for (si in 0 until segs) {
                val i0 = ri * cols + si
                val i1 = i0 + 1
                val i2 = i0 + cols
                val i3 = i2 + 1
                addFace(i0, i2, i1)
                addFace(i1, i2, i3)
            }
        }
        // Weld seam normals (si == 0 and si == segs)
        for (ri in 0..rings) {
            val a = ri * cols
            val b = a + segs
            val sx = nx[a] + nx[b]; val sy = ny[a] + ny[b]; val sz = nz[a] + nz[b]
            nx[a] = sx; ny[a] = sy; nz[a] = sz
            nx[b] = sx; ny[b] = sy; nz[b] = sz
        }
        for (i in nx.indices) {
            val l = sqrt(nx[i] * nx[i] + ny[i] * ny[i] + nz[i] * nz[i]).coerceAtLeast(0.0001f)
            nx[i] /= l; ny[i] /= l; nz[i] /= l
        }

        val out = FloatArray(segs * rings * 6 * 12)
        var ptr = 0
        fun emit(idx: Int) {
            val h = py[idx]
            val nUp = ny[idx].coerceIn(0f, 1f)
            val ao = aoArr[idx]
            // Alpine palette multiplied with m.color in WORLD_FS: keeps base rock neutral bright,
            // deepens talus crevices, and lifts upward-facing high ridges into crisp sunlit snow.
            val strataTint = 0.90f + 0.14f * sin(h * 34f + px[idx] * 6f)
            val mossMask = ((1f - (h / 0.34f)).coerceIn(0f, 1f)) * (nUp * nUp)
            val snowLine = ((h - 0.56f) / 0.18f).coerceIn(0f, 1f)
            val snowSlope = ((nUp - 0.34f) / 0.28f).coerceIn(0f, 1f)
            val snow = (snowLine * (0.28f + 0.72f * snowSlope)).coerceIn(0f, 1f)

            var r = (0.76f + h * 0.24f) * strataTint
            var g = (0.76f + h * 0.22f) * strataTint
            var b = (0.78f + h * 0.20f) * strataTint

            // Lower grassy scree & talus tone
            r = r * (1f - mossMask * 0.36f) + 0.54f * mossMask * 0.36f
            g = g * (1f - mossMask * 0.26f) + 0.66f * mossMask * 0.26f
            b = b * (1f - mossMask * 0.44f) + 0.40f * mossMask * 0.44f

            // High-altitude alpine snow cap pushed brighter to override dark slate m.color tint
            val snowBoost = 2.65f
            r = r * (1f - snow) + snowBoost * snow
            g = g * (1f - snow) + snowBoost * 1.02f * snow
            b = b * (1f - snow) + snowBoost * 1.08f * snow

            out[ptr++] = px[idx]
            out[ptr++] = py[idx]
            out[ptr++] = pz[idx]
            out[ptr++] = nx[idx]
            out[ptr++] = ny[idx]
            out[ptr++] = nz[idx]
            out[ptr++] = uArr[idx]
            out[ptr++] = vArr[idx]
            out[ptr++] = (r * ao).coerceIn(0.18f, 3.0f)
            out[ptr++] = (g * ao).coerceIn(0.18f, 3.0f)
            out[ptr++] = (b * ao).coerceIn(0.18f, 3.0f)
            out[ptr++] = 1f
        }

        for (ri in 0 until rings) {
            for (si in 0 until segs) {
                val i0 = ri * cols + si
                val i1 = i0 + 1
                val i2 = i0 + cols
                val i3 = i2 + 1
                // Outward-facing CCW winding
                emit(i0); emit(i2); emit(i1)
                emit(i1); emit(i2); emit(i3)
            }
        }
        return out
    }

    /**
     * Sculpted granite/limestone boulder using icosphere subdivision + ridged/warped Perlin noise
     * + flat fracture cleavage planes + sedimentary strata ledges + blended crease normals + vertex AO.
     * Normalized base at y=0, top ~1.0, radius ~1.0.
     */
    internal fun buildSculptedRockData(seed: Float, subdiv: Int): FloatArray {
        val tris = buildIcosphereTris(subdiv)

        // 5 deterministic fracture cleavage plane normals for authentic chiseled rock facets
        val planeCount = 5
        val plNx = FloatArray(planeCount)
        val plNy = FloatArray(planeCount)
        val plNz = FloatArray(planeCount)
        val plDist = FloatArray(planeCount)
        for (pi in 0 until planeCount) {
            val a = seed * 1.13f + pi * 1.37f
            val e = 0.25f + 0.65f * abs(sin(seed * 0.7f + pi * 2.1f))
            var x = cos(a) * sqrt(1f - e * e)
            var y = e * if (pi % 2 == 0) 1f else -0.45f
            var z = sin(a) * sqrt(1f - e * e)
            val l = sqrt(x * x + y * y + z * z).coerceAtLeast(0.0001f)
            x /= l; y /= l; z /= l
            plNx[pi] = x; plNy[pi] = y; plNz[pi] = z
            plDist[pi] = 0.78f + 0.20f * abs(cos(seed * 1.9f + pi * 1.7f))
        }

        fun sculptVertex(dx: Float, dy: Float, dz: Float, out: FloatArray): Float {
            val ox = seed * 0.37f
            val oz = seed * 0.61f
            val ridged = PerlinNoise.ridged(dx * 1.65f + ox, dz * 1.65f + dy * 1.25f + oz, octaves = 3)
            val warped = PerlinNoise.warpedFbm(dx * 2.2f - oz, dy * 1.8f + dz * 2.1f + ox, octaves = 3, warpAmp = 0.42f)
            val strata = sin((dy + warped * 0.16f) * 14.5f) * 0.048f

            var rad = 0.88f + (ridged - 0.36f) * 0.34f + warped * 0.16f + strata
            var px = dx * rad
            var py = dy * rad
            var pz = dz * rad

            // Apply smooth fracture cleavage planes for angular granite faces
            for (pi in 0 until planeCount) {
                val dot = px * plNx[pi] + py * plNy[pi] + pz * plNz[pi]
                if (dot > plDist[pi]) {
                    val push = (dot - plDist[pi]) * 0.68f
                    px -= plNx[pi] * push
                    py -= plNy[pi] * push
                    pz -= plNz[pi] * push
                }
            }

            // Slight natural flatten & grounding at bottom skirt
            if (py < -0.32f) {
                py = -0.32f + (py + 0.32f) * 0.25f
            }
            val normY = ((py + 0.42f) / 1.38f).coerceIn(0f, 1.08f)
            out[0] = px
            out[1] = normY
            out[2] = pz
            return (0.62f + ridged * 0.30f + normY * 0.22f - abs(warped) * 0.14f).coerceIn(0.46f, 1.08f)
        }

        // Cache welded vertex positions to compute smooth averaged normals alongside crisp face normals
        val vertCount = tris.size * 3
        val p0 = FloatArray(3); val p1 = FloatArray(3); val p2 = FloatArray(3)
        val out = FloatArray(vertCount * 12)
        val vPos = FloatArray(vertCount * 3)
        val vAo = FloatArray(vertCount)
        val smoothMap = HashMap<Long, FloatArray>(vertCount / 2)

        fun vKey(x: Float, y: Float, z: Float): Long {
            val qx = (x * 1000f).toInt().toLong() and 0x1FFFFF
            val qy = (y * 1000f).toInt().toLong() and 0x1FFFFF
            val qz = (z * 1000f).toInt().toLong() and 0x1FFFFF
            return (qx shl 42) or (qy shl 21) or qz
        }

        var ptr = 0
        val faceNx = FloatArray(tris.size)
        val faceNy = FloatArray(tris.size)
        val faceNz = FloatArray(tris.size)

        for (ti in tris.indices) {
            val tri = tris[ti]
            val ao0 = sculptVertex(tri[0], tri[1], tri[2], p0)
            val ao1 = sculptVertex(tri[3], tri[4], tri[5], p1)
            val ao2 = sculptVertex(tri[6], tri[7], tri[8], p2)
            val ux = p1[0] - p0[0]; val uy = p1[1] - p0[1]; val uz = p1[2] - p0[2]
            val vx = p2[0] - p0[0]; val vy = p2[1] - p0[1]; val vz = p2[2] - p0[2]
            val fnx = uy * vz - uz * vy
            val fny = uz * vx - ux * vz
            val fnz = ux * vy - uy * vx
            val fl = sqrt(fnx * fnx + fny * fny + fnz * fnz).coerceAtLeast(0.0001f)
            faceNx[ti] = fnx / fl; faceNy[ti] = fny / fl; faceNz[ti] = fnz / fl

            val pts = arrayOf(p0, p1, p2)
            val aos = floatArrayOf(ao0, ao1, ao2)
            for (k in 0 until 3) {
                val pt = pts[k]
                val vi = ti * 3 + k
                vPos[vi * 3] = pt[0]; vPos[vi * 3 + 1] = pt[1]; vPos[vi * 3 + 2] = pt[2]
                vAo[vi] = aos[k]
                val key = vKey(tri[k * 3], tri[k * 3 + 1], tri[k * 3 + 2])
                val acc = smoothMap.getOrPut(key) { FloatArray(3) }
                acc[0] += fnx; acc[1] += fny; acc[2] += fnz
            }
        }

        // Blend 58% smooth averaged normal + 42% flat fracture normal for crisp sculpted facets
        for (ti in tris.indices) {
            val tri = tris[ti]
            for (k in 0 until 3) {
                val vi = ti * 3 + k
                val px = vPos[vi * 3]; val py = vPos[vi * 3 + 1]; val pz = vPos[vi * 3 + 2]
                val acc = smoothMap[vKey(tri[k * 3], tri[k * 3 + 1], tri[k * 3 + 2])]!!
                val sl = sqrt(acc[0] * acc[0] + acc[1] * acc[1] + acc[2] * acc[2]).coerceAtLeast(0.0001f)
                val snx = acc[0] / sl; val sny = acc[1] / sl; val snz = acc[2] / sl
                var nx = snx * 0.58f + faceNx[ti] * 0.42f
                var ny = sny * 0.58f + faceNy[ti] * 0.42f
                var nz = snz * 0.58f + faceNz[ti] * 0.42f
                val nl = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
                nx /= nl; ny /= nl; nz /= nl

                // Subtle lichen/moss dusting on top-facing rock shelves + darkened crevice base
                val topMoss = ((ny - 0.58f) / 0.35f).coerceIn(0f, 1f) * ((py - 0.25f) / 0.55f).coerceIn(0f, 1f)
                val ao = vAo[vi]
                val baseDark = (0.76f + py * 0.24f).coerceIn(0.68f, 1.0f)
                val colR = (1.00f - topMoss * 0.22f) * ao * baseDark
                val colG = (0.98f - topMoss * 0.04f) * ao * baseDark
                val colB = (0.95f - topMoss * 0.28f) * ao * baseDark

                out[ptr++] = px
                out[ptr++] = py
                out[ptr++] = pz
                out[ptr++] = nx
                out[ptr++] = ny
                out[ptr++] = nz
                out[ptr++] = px * 0.55f + 0.5f
                out[ptr++] = py * 0.55f + pz * 0.35f
                out[ptr++] = colR.coerceIn(0.32f, 1.08f)
                out[ptr++] = colG.coerceIn(0.32f, 1.08f)
                out[ptr++] = colB.coerceIn(0.32f, 1.08f)
                out[ptr++] = 1f
            }
        }
        return out
    }

    private fun buildIcosphereTris(subdiv: Int): ArrayList<FloatArray> {
        val t = (1f + sqrt(5f)) * 0.5f
        val raw = arrayOf(
            floatArrayOf(-1f, t, 0f), floatArrayOf(1f, t, 0f), floatArrayOf(-1f, -t, 0f), floatArrayOf(1f, -t, 0f),
            floatArrayOf(0f, -1f, t), floatArrayOf(0f, 1f, t), floatArrayOf(0f, -1f, -t), floatArrayOf(0f, 1f, -t),
            floatArrayOf(t, 0f, -1f), floatArrayOf(t, 0f, 1f), floatArrayOf(-t, 0f, -1f), floatArrayOf(-t, 0f, 1f),
        )
        val verts = Array(raw.size) { i ->
            val v = raw[i]
            val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
            floatArrayOf(v[0] / l, v[1] / l, v[2] / l)
        }
        val faces = arrayOf(
            intArrayOf(0, 11, 5), intArrayOf(0, 5, 1), intArrayOf(0, 1, 7), intArrayOf(0, 7, 10), intArrayOf(0, 10, 11),
            intArrayOf(1, 5, 9), intArrayOf(5, 11, 4), intArrayOf(11, 10, 2), intArrayOf(10, 7, 6), intArrayOf(7, 1, 8),
            intArrayOf(3, 9, 4), intArrayOf(3, 4, 2), intArrayOf(3, 2, 6), intArrayOf(3, 6, 8), intArrayOf(3, 8, 9),
            intArrayOf(4, 9, 5), intArrayOf(2, 4, 11), intArrayOf(6, 2, 10), intArrayOf(8, 6, 7), intArrayOf(9, 8, 1),
        )
        fun mid(a0: Float, a1: Float, a2: Float, b0: Float, b1: Float, b2: Float): FloatArray {
            val mx = a0 + b0; val my = a1 + b1; val mz = a2 + b2
            val l = sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(0.0001f)
            return floatArrayOf(mx / l, my / l, mz / l)
        }
        var tris = ArrayList<FloatArray>(faces.size * 4)
        for (f in faces) {
            val a = verts[f[0]]; val b = verts[f[1]]; val c = verts[f[2]]
            tris.add(floatArrayOf(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2]))
        }
        repeat(subdiv) {
            val next = ArrayList<FloatArray>(tris.size * 4)
            for (tr in tris) {
                val m01 = mid(tr[0], tr[1], tr[2], tr[3], tr[4], tr[5])
                val m12 = mid(tr[3], tr[4], tr[5], tr[6], tr[7], tr[8])
                val m20 = mid(tr[6], tr[7], tr[8], tr[0], tr[1], tr[2])
                next.add(floatArrayOf(tr[0], tr[1], tr[2], m01[0], m01[1], m01[2], m20[0], m20[1], m20[2]))
                next.add(floatArrayOf(m01[0], m01[1], m01[2], tr[3], tr[4], tr[5], m12[0], m12[1], m12[2]))
                next.add(floatArrayOf(m20[0], m20[1], m20[2], m12[0], m12[1], m12[2], tr[6], tr[7], tr[8]))
                next.add(floatArrayOf(m01[0], m01[1], m01[2], m12[0], m12[1], m12[2], m20[0], m20[1], m20[2]))
            }
            tris = next
        }
        // Guarantee outward CCW triangle winding
        for (tr in tris) {
            val ux = tr[3] - tr[0]; val uy = tr[4] - tr[1]; val uz = tr[5] - tr[2]
            val vx = tr[6] - tr[0]; val vy = tr[7] - tr[1]; val vz = tr[8] - tr[2]
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            if (nx * tr[0] + ny * tr[1] + nz * tr[2] < 0f) {
                val tx = tr[3]; val ty = tr[4]; val tz = tr[5]
                tr[3] = tr[6]; tr[4] = tr[7]; tr[5] = tr[8]
                tr[6] = tx; tr[7] = ty; tr[8] = tz
            }
        }
        return tris
    }
}
