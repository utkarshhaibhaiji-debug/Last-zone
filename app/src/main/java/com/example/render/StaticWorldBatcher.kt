package com.example.render

import android.opengl.GLES20
import com.example.game.GameConst
import com.example.game.GameEngine
import com.example.game.House
import com.example.game.Hut
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal class FloatBuf(initialCapacity: Int = 512) {
    var data: FloatArray = FloatArray(initialCapacity.coerceAtLeast(16))
        private set
    var size: Int = 0
        private set

    fun isEmpty(): Boolean = size == 0
    fun isNotEmpty(): Boolean = size > 0

    private fun ensure(extra: Int) {
        val need = size + extra
        if (need <= data.size) return
        var cap = data.size * 2
        if (cap < need) cap = need
        data = data.copyOf(cap)
    }

    fun add(v: Float) {
        ensure(1)
        data[size++] = v
    }

    fun add8(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, w: Float) {
        ensure(8)
        val d = data
        var s = size
        d[s++] = x; d[s++] = y; d[s++] = z
        d[s++] = nx; d[s++] = ny; d[s++] = nz
        d[s++] = u; d[s++] = w
        size = s
    }

    fun add12(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, w: Float,
        r: Float, g: Float, b: Float, m: Float,
    ) {
        ensure(12)
        val d = data
        var s = size
        d[s++] = x; d[s++] = y; d[s++] = z
        d[s++] = nx; d[s++] = ny; d[s++] = nz
        d[s++] = u; d[s++] = w
        d[s++] = r; d[s++] = g; d[s++] = b; d[s++] = m
        size = s
    }

    fun toFloatArray(): FloatArray = data.copyOf(size)
}

internal enum class StaticBucket(
    val metal: Float,
    val rough: Float,
    val coat: Float,
    val alpha: Float,
) {
    STUCCO(metal = 0f, rough = 0.78f, coat = 0f, alpha = 1f),
    WOOD(metal = 0f, rough = 0.80f, coat = 0f, alpha = 1f),
    METAL_RUST(metal = 0.45f, rough = 0.44f, coat = 0.08f, alpha = 1f),
    IRON_GLASS(metal = 0.48f, rough = 0.24f, coat = 0.34f, alpha = 1f),
    FOLIAGE(metal = 0f, rough = 0.84f, coat = 0f, alpha = 1f),
    SHADOW(metal = 0f, rough = 0.90f, coat = 0f, alpha = 0.32f),
    ;

    fun textureId(tex: ProceduralTextures): Int = when (this) {
        STUCCO, IRON_GLASS, SHADOW -> tex.stucco
        WOOD -> tex.bark
        METAL_RUST -> tex.container
        FOLIAGE -> tex.foliage
    }
}

internal class StaticMeshSet(val buckets: Array<GpuMesh?>)

internal class HouseBatch(
    val lower: StaticMeshSet,
    val upper: StaticMeshSet,
)

internal class StaticWorldCache(
    val sig: Long,
    val houses: List<HouseBatch>,
    val huts: List<StaticMeshSet>,
    val towers: List<StaticMeshSet>,
    val propGrid: Int,
    val propChunkSpan: Float,
    val propChunks: Array<StaticMeshSet?>,
    private val allVbos: IntArray,
) {
    fun dispose() {
        if (allVbos.isNotEmpty()) {
            GLES20.glDeleteBuffers(allVbos.size, allVbos, 0)
        }
    }
}

internal object StaticWorldBatcher {
    private val cWood = floatArrayOf(0.28f, 0.22f, 0.17f)
    private val cGoldTrim = floatArrayOf(0.96f, 0.76f, 0.24f)
    private val cStair = floatArrayOf(0.50f, 0.36f, 0.22f)
    private val cShadow = floatArrayOf(0.05f, 0.08f, 0.06f)
    private val cRock = floatArrayOf(0.46f, 0.47f, 0.45f)
    private val cTrunk = floatArrayOf(0.40f, 0.27f, 0.16f)
    private val cPine1 = floatArrayOf(0.13f, 0.42f, 0.21f)
    private val cPine2 = floatArrayOf(0.18f, 0.52f, 0.26f)
    private val cOak = floatArrayOf(0.22f, 0.52f, 0.21f)

    private val cErangelCream = floatArrayOf(0.76f, 0.70f, 0.58f)
    private val cErangelOlive = floatArrayOf(0.46f, 0.49f, 0.37f)
    private val cErangelTerracotta = floatArrayOf(0.64f, 0.44f, 0.34f)
    private val cErangelWalls = arrayOf(cErangelCream, cErangelOlive, cErangelTerracotta)
    private val cErangelRoof = floatArrayOf(0.39f, 0.38f, 0.36f)
    private val cErangelRoofDark = floatArrayOf(0.28f, 0.28f, 0.27f)
    private val cErangelWeather = floatArrayOf(0.32f, 0.31f, 0.27f)
    private val cErangelTrim = floatArrayOf(0.55f, 0.52f, 0.47f)
    private val cErangelRust = floatArrayOf(0.46f, 0.27f, 0.18f)
    private val cErangelGlass = floatArrayOf(0.11f, 0.17f, 0.22f)
    private val cErangelIron = floatArrayOf(0.15f, 0.15f, 0.16f)
    private val cErangelTank = floatArrayOf(0.24f, 0.40f, 0.54f)
    private val cErangelTankCap = floatArrayOf(0.17f, 0.26f, 0.36f)
    private val erangelSides = floatArrayOf(-1f, 1f)

    private val cHutStucco = floatArrayOf(0.68f, 0.62f, 0.51f)
    private val cHutWood = floatArrayOf(0.45f, 0.33f, 0.22f)
    private val cHutCream = floatArrayOf(0.73f, 0.67f, 0.56f)
    private val cHutWalls = arrayOf(cHutStucco, cHutWood, cHutCream)
    private val cHutRoofTin = floatArrayOf(0.40f, 0.41f, 0.39f)
    private val cHutPad = floatArrayOf(0.38f, 0.35f, 0.29f)

    private class BatchBuilder {
        val lists = Array(StaticBucket.entries.size) { FloatBuf(512) }

        fun isEmpty(): Boolean = lists.all { it.isEmpty() }

        fun emit(
            bucket: StaticBucket,
            proto: FloatArray,
            x: Float, y: Float, z: Float,
            sx: Float, sy: Float, sz: Float,
            ry: Float,
            col: FloatArray,
            texMix: Float,
            pitchZ: Float = 0f,
        ) {
            val out = lists[bucket.ordinal]
            val c = cos(ry); val s = sin(ry)
            val cz = cos(pitchZ); val szp = sin(pitchZ)
            val isx = 1f / (if (abs(sx) < 0.001f) 0.001f else sx)
            val isy = 1f / (if (abs(sy) < 0.001f) 0.001f else sy)
            val isz = 1f / (if (abs(sz) < 0.001f) 0.001f else sz)
            val cr = col[0]; val cg = col[1]; val cb = col[2]

            var i = 0
            val n = proto.size
            if (pitchZ == 0f) {
                while (i < n) {
                    val px = proto[i] * sx
                    val py = proto[i + 1] * sy
                    val pz = proto[i + 2] * sz
                    val lnx = proto[i + 3] * isx
                    val lny = proto[i + 4] * isy
                    val lnz = proto[i + 5] * isz
                    val u = proto[i + 6]
                    val v = proto[i + 7]

                    val wx = c * px + s * pz + x
                    val wy = py + y
                    val wz = -s * px + c * pz + z

                    var wnx = c * lnx + s * lnz
                    var wny = lny
                    var wnz = -s * lnx + c * lnz
                    val nl = sqrt(wnx * wnx + wny * wny + wnz * wnz).let { if (it < 0.0001f) 1f else it }
                    wnx /= nl; wny /= nl; wnz /= nl

                    out.add12(wx, wy, wz, wnx, wny, wnz, u, v, cr, cg, cb, texMix)
                    i += 8
                }
            } else {
                while (i < n) {
                    val sxp = proto[i] * sx
                    val syp = proto[i + 1] * sy
                    val szp0 = proto[i + 2] * sz
                    val lnx0 = proto[i + 3] * isx
                    val lny0 = proto[i + 4] * isy
                    val lnz0 = proto[i + 5] * isz
                    val u = proto[i + 6]
                    val v = proto[i + 7]

                    val rx = cz * sxp - szp * syp
                    val ry2 = szp * sxp + cz * syp
                    val wx = c * rx + s * szp0 + x
                    val wy = ry2 + y
                    val wz = -s * rx + c * szp0 + z

                    val rnx = cz * lnx0 - szp * lny0
                    val rny = szp * lnx0 + cz * lny0
                    var wnx = c * rnx + s * lnz0
                    var wny = rny
                    var wnz = -s * rnx + c * lnz0
                    val nl = sqrt(wnx * wnx + wny * wny + wnz * wnz).let { if (it < 0.0001f) 1f else it }
                    wnx /= nl; wny /= nl; wnz /= nl

                    out.add12(wx, wy, wz, wnx, wny, wnz, u, v, cr, cg, cb, texMix)
                    i += 8
                }
            }
        }

        fun upload(vboCollector: ArrayList<Int>): StaticMeshSet {
            val arr = arrayOfNulls<GpuMesh>(StaticBucket.entries.size)
            for (bi in lists.indices) {
                val buf = lists[bi]
                if (buf.isNotEmpty()) {
                    val count = buf.size
                    val bb = ByteBuffer
                        .allocateDirect(count * 4)
                        .order(ByteOrder.nativeOrder())
                        .asFloatBuffer()
                        .put(buf.data, 0, count)
                    bb.position(0)
                    val vbos = IntArray(1)
                    GLES20.glGenBuffers(1, vbos, 0)
                    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbos[0])
                    GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, count * 4, bb, GLES20.GL_STATIC_DRAW)
                    vboCollector.add(vbos[0])
                    arr[bi] = GpuMesh(vbos[0], count / 12, hasVertColor = true)
                }
            }
            return StaticMeshSet(arr)
        }
    }

    fun build(engine: GameEngine, sig: Long): StaticWorldCache {
        val box = buildBoxData(1f)
        val cyl = buildCylData(seg = 10, rb = 1f, rt = 1f, caps = true, uRep = 1f, centered = false)
        val boulder = buildBoulderData()
        val trunk = buildTrunkData(seg = 7)
        val pineCrown = buildPineCrownData(seg = 9)
        val canopy = buildCanopyData()

        val vboCollector = ArrayList<Int>(512)

        // 1. Houses (split into lower & upper so inside camera roof-hiding keeps working)
        val fh = GameConst.FLOOR_HEIGHT
        val rh = GameConst.ROOF_HEIGHT
        val houseBatches = ArrayList<HouseBatch>(engine.houses.size)
        for (hi in engine.houses.indices) {
            val h = engine.houses[hi]
            val lowerB = BatchBuilder()
            val upperB = BatchBuilder()
            emitErangelHouse(lowerB, upperB, box, cyl, h, hi, fh, rh)
            houseBatches.add(HouseBatch(lowerB.upload(vboCollector), upperB.upload(vboCollector)))
        }

        // 2. Rural huts
        val hutBatches = ArrayList<StaticMeshSet>(engine.huts.size)
        for (hi in engine.huts.indices) {
            val hb = BatchBuilder()
            emitRuralHut(hb, box, engine.huts[hi], hi)
            hutBatches.add(hb.upload(vboCollector))
        }

        // 3. Watchtowers
        val towerBatches = ArrayList<StaticMeshSet>(engine.towers.size)
        for (t in engine.towers) {
            val tb = BatchBuilder()
            val cx = t.x + t.w * 0.5f; val cz = t.y + t.h * 0.5f
            val sink = kotlin.math.max(28f, t.baseY - t.minGroundY + 24f)
            val totalH = t.height + sink
            tb.emit(StaticBucket.STUCCO, box, cx, t.baseY - sink + totalH * 0.5f, cz, t.w, totalH, t.h, 0f, t.color, 0.45f)
            tb.emit(StaticBucket.STUCCO, box, cx, t.baseY + t.height + 6f, cz, t.w + 18f, 12f, t.h + 18f, 0f, cWood, 0.25f)
            tb.emit(StaticBucket.METAL_RUST, box, cx, t.baseY + t.height + 16f, cz, t.w + 6f, 8f, t.h + 6f, 0f, cGoldTrim, 0.2f)
            towerBatches.add(tb.upload(vboCollector))
        }

        // 4. Spatial 8x8 grid for containers, fences, rocks, trees, and bushes
        val propGrid = 8
        val propChunkSpan = GameConst.MAP / propGrid
        val builders = Array(propGrid * propGrid) { BatchBuilder() }
        fun cellFor(x: Float, z: Float): BatchBuilder {
            val cx = (x / propChunkSpan).toInt().coerceIn(0, propGrid - 1)
            val cz = (z / propChunkSpan).toInt().coerceIn(0, propGrid - 1)
            return builders[cz * propGrid + cx]
        }

        for (ct in engine.containers) {
            val sink = kotlin.math.max(16f, ct.baseY - ct.minGroundY + 20f)
            val totalH = ct.height + sink
            cellFor(ct.x, ct.y).emit(
                StaticBucket.METAL_RUST, box,
                ct.x, ct.baseY - sink + totalH * 0.5f, ct.y,
                ct.w, totalH, ct.h, 0f, ct.color, 0.72f,
            )
        }
        for (f in engine.fences) {
            val fcx = f.x + f.w * 0.5f; val fcz = f.y + f.h * 0.5f
            val b = cellFor(fcx, fcz)
            val gy = f.baseY
            b.emit(StaticBucket.WOOD, box, fcx, gy + f.tall * 0.42f, fcz, f.w, 5f, f.h, 0f, cStair, 0.55f)
            b.emit(StaticBucket.WOOD, box, fcx, gy + f.tall * 0.85f, fcz, f.w, 5f, f.h, 0f, cStair, 0.55f)
            if (f.w > f.h) {
                b.emit(StaticBucket.WOOD, box, f.x + 8f, gy + f.tall * 0.35f, fcz, 7f, f.tall + 12f, 7f, 0f, cWood, 0.55f)
                b.emit(StaticBucket.WOOD, box, f.x + f.w - 8f, gy + f.tall * 0.35f, fcz, 7f, f.tall + 12f, 7f, 0f, cWood, 0.55f)
            } else {
                b.emit(StaticBucket.WOOD, box, fcx, gy + f.tall * 0.35f, f.y + 8f, 7f, f.tall + 12f, 7f, 0f, cWood, 0.55f)
                b.emit(StaticBucket.WOOD, box, fcx, gy + f.tall * 0.35f, f.y + f.h - 8f, 7f, f.tall + 12f, 7f, 0f, cWood, 0.55f)
            }
        }
        for (r in engine.rocks) {
            val b = cellFor(r.x, r.y)
            val gy = r.baseY
            b.emit(StaticBucket.SHADOW, cyl, r.x, gy + 0.2f, r.y, r.r * 1.15f, 0.7f, r.r * 1.15f, 0f, cShadow, 0f)
            b.emit(StaticBucket.STUCCO, boulder, r.x, gy - 6f, r.y, r.r * 1.05f, r.h + 8f, r.r * 0.94f, r.x * 0.03f, cRock, 0.62f)
        }
        for (tr in engine.trees) {
            val b = cellFor(tr.x, tr.y)
            val gy = tr.baseY
            b.emit(StaticBucket.SHADOW, cyl, tr.x, gy + 0.35f, tr.y, tr.r * 1.15f, 0.6f, tr.r * 1.15f, 0f, cShadow, 0f)
            b.emit(StaticBucket.WOOD, trunk, tr.x, gy - 8f, tr.y, tr.r * 0.32f, tr.r * 1.55f + 8f, tr.r * 0.32f, tr.x * 0.02f, cTrunk, 0.70f)
            if (tr.pine) {
                b.emit(StaticBucket.FOLIAGE, pineCrown, tr.x, gy + tr.r * 0.95f, tr.y, tr.r * 1.36f, tr.r * 3.1f, tr.r * 1.36f, tr.x * 0.02f, cPine1, 0.58f)
                b.emit(StaticBucket.FOLIAGE, pineCrown, tr.x, gy + tr.r * 2.15f, tr.y, tr.r * 0.94f, tr.r * 2.1f, tr.r * 0.94f, tr.x * 0.02f + 0.52f, cPine2, 0.58f)
            } else {
                b.emit(StaticBucket.FOLIAGE, canopy, tr.x, gy + tr.r * 2.05f, tr.y, tr.r * 2.35f, tr.r * 1.65f, tr.r * 2.35f, tr.x * 0.03f, cOak, 0.64f)
            }
        }
        for (bsh in engine.bushes) {
            cellFor(bsh.x, bsh.y).emit(
                StaticBucket.FOLIAGE, canopy,
                bsh.x, bsh.baseY + bsh.r * 0.42f, bsh.y,
                bsh.r * 2.4f, bsh.r * 1.35f, bsh.r * 2.4f, bsh.x * 0.05f, cPine1, 0.60f,
            )
        }

        val propChunks = arrayOfNulls<StaticMeshSet>(propGrid * propGrid)
        for (ci in builders.indices) {
            if (!builders[ci].isEmpty()) {
                propChunks[ci] = builders[ci].upload(vboCollector)
            }
        }

        return StaticWorldCache(
            sig = sig,
            houses = houseBatches,
            huts = hutBatches,
            towers = towerBatches,
            propGrid = propGrid,
            propChunkSpan = propChunkSpan,
            propChunks = propChunks,
            allVbos = vboCollector.toIntArray(),
        )
    }

    private fun emitErangelWindow(
        b: BatchBuilder,
        box: FloatArray,
        cx: Float, cy: Float, cz: Float,
        width: Float, height: Float,
        alongX: Boolean, outDir: Float,
    ) {
        if (alongX) {
            b.emit(StaticBucket.IRON_GLASS, box, cx, cy, cz + outDir * 0.8f, width, height, 1.4f, 0f, cErangelGlass, 0f)
            b.emit(StaticBucket.WOOD, box, cx, cy + height * 0.5f, cz + outDir * 1.4f, width + 3.4f, 2.2f, 2.2f, 0f, cErangelIron, 0.25f)
            b.emit(StaticBucket.WOOD, box, cx, cy - height * 0.5f, cz + outDir * 1.4f, width + 3.4f, 2.2f, 2.2f, 0f, cErangelIron, 0.25f)
            b.emit(StaticBucket.WOOD, box, cx - width * 0.5f, cy, cz + outDir * 1.4f, 2.2f, height + 2.2f, 2.2f, 0f, cErangelIron, 0.25f)
            b.emit(StaticBucket.WOOD, box, cx + width * 0.5f, cy, cz + outDir * 1.4f, 2.2f, height + 2.2f, 2.2f, 0f, cErangelIron, 0.25f)
            b.emit(StaticBucket.STUCCO, box, cx, cy, cz + outDir * 1.7f, 1.6f, height, 1.4f, 0f, cErangelIron, 0.1f)
            b.emit(StaticBucket.STUCCO, box, cx, cy, cz + outDir * 1.7f, width, 1.5f, 1.4f, 0f, cErangelIron, 0.1f)
            b.emit(StaticBucket.STUCCO, box, cx, cy - height * 0.5f - 2.0f, cz + outDir * 3.0f, width + 7f, 3.0f, 5.4f, 0f, cErangelTrim, 0.45f)
            b.emit(StaticBucket.STUCCO, box, cx, cy + height * 0.5f + 1.9f, cz + outDir * 2.2f, width + 6f, 2.4f, 3.6f, 0f, cErangelTrim, 0.45f)
        } else {
            b.emit(StaticBucket.IRON_GLASS, box, cx + outDir * 0.8f, cy, cz, 1.4f, height, width, 0f, cErangelGlass, 0f)
            b.emit(StaticBucket.WOOD, box, cx + outDir * 1.4f, cy + height * 0.5f, cz, 2.2f, 2.2f, width + 3.4f, 0f, cErangelIron, 0.25f)
            b.emit(StaticBucket.WOOD, box, cx + outDir * 1.4f, cy - height * 0.5f, cz, 2.2f, 2.2f, width + 3.4f, 0f, cErangelIron, 0.25f)
            b.emit(StaticBucket.WOOD, box, cx + outDir * 1.4f, cy, cz - width * 0.5f, 2.2f, height + 2.2f, 2.2f, 0f, cErangelIron, 0.25f)
            b.emit(StaticBucket.WOOD, box, cx + outDir * 1.4f, cy, cz + width * 0.5f, 2.2f, height + 2.2f, 2.2f, 0f, cErangelIron, 0.25f)
            b.emit(StaticBucket.STUCCO, box, cx + outDir * 1.7f, cy, cz, 1.4f, height, 1.6f, 0f, cErangelIron, 0.1f)
            b.emit(StaticBucket.STUCCO, box, cx + outDir * 1.7f, cy, cz, 1.4f, 1.5f, width, 0f, cErangelIron, 0.1f)
            b.emit(StaticBucket.STUCCO, box, cx + outDir * 3.0f, cy - height * 0.5f - 2.0f, cz, 5.4f, 3.0f, width + 7f, 0f, cErangelTrim, 0.45f)
            b.emit(StaticBucket.STUCCO, box, cx + outDir * 2.2f, cy + height * 0.5f + 1.9f, cz, 3.6f, 2.4f, width + 6f, 0f, cErangelTrim, 0.45f)
        }
    }

    private fun emitErangelHouse(
        low: BatchBuilder,
        up: BatchBuilder,
        box: FloatArray,
        cyl: FloatArray,
        h: House,
        houseIndex: Int,
        fh: Float,
        rh: Float,
    ) {
        val mx = h.x + h.w * 0.5f
        val my = h.y + h.h * 0.5f
        val by = h.baseY
        val wallCol = cErangelWalls[houseIndex % cErangelWalls.size]
        val wt = h.wallT
        val lw = mx - h.doorW * 0.5f - h.x
        val rw = h.x + h.w - (mx + h.doorW * 0.5f)
        val gm = my - h.doorW * 0.45f
        val gx = my + h.doorW * 0.45f
        val rgFrontLen = gm - h.y
        val rgBackLen = h.y + h.h - gx
        val roofW = h.w - 72f
        val roofCx = h.x + (h.w - 78f) * 0.5f

        // 1. Concrete plinth & doorstep
        val retTop = by + 1.2f
        val retBot = min(by - 24f, h.minGroundY - 24f)
        val retH = retTop - retBot
        low.emit(StaticBucket.STUCCO, box, mx, (retTop + retBot) * 0.5f, my, h.w + 10f, retH, h.h + 10f, 0f, cErangelRoofDark, 0.58f)
        low.emit(StaticBucket.STUCCO, box, h.x + lw * 0.5f, by + 2.6f, h.y + wt * 0.5f - 2.2f, lw + 4f, 5.2f, wt + 4.4f, 0f, cErangelRoofDark, 0.56f)
        low.emit(StaticBucket.STUCCO, box, mx + h.doorW * 0.5f + rw * 0.5f, by + 2.6f, h.y + wt * 0.5f - 2.2f, rw + 4f, 5.2f, wt + 4.4f, 0f, cErangelRoofDark, 0.56f)
        low.emit(StaticBucket.STUCCO, box, mx, by + 2.6f, h.y + h.h - wt * 0.5f + 2.2f, h.w + 8f, 5.2f, wt + 4.4f, 0f, cErangelRoofDark, 0.56f)
        low.emit(StaticBucket.STUCCO, box, h.x + wt * 0.5f - 2.2f, by + 2.6f, my, wt + 4.4f, 5.2f, h.h + 8f, 0f, cErangelRoofDark, 0.56f)
        low.emit(StaticBucket.STUCCO, box, h.x + h.w - wt * 0.5f + 2.2f, by + 2.6f, h.y + rgFrontLen * 0.5f, wt + 4.4f, 5.2f, rgFrontLen + 4f, 0f, cErangelRoofDark, 0.56f)
        low.emit(StaticBucket.STUCCO, box, h.x + h.w - wt * 0.5f + 2.2f, by + 2.6f, gx + rgBackLen * 0.5f, wt + 4.4f, 5.2f, rgBackLen + 4f, 0f, cErangelRoofDark, 0.56f)

        val stepBot = min(by - 12f, h.stepGroundY - 10f)
        val step1H = (by + 4.4f) - stepBot
        val step2H = (by + 2.0f) - stepBot
        low.emit(StaticBucket.STUCCO, box, mx, stepBot + step1H * 0.5f, h.y - 10f, h.doorW + 18f, step1H, 20f, 0f, cErangelRoofDark, 0.52f)
        low.emit(StaticBucket.STUCCO, box, mx, stepBot + step2H * 0.5f, h.y - 22f, h.doorW + 24f, step2H, 8f, 0f, cErangelTrim, 0.45f)

        // 2. Ground floor stucco walls
        low.emit(StaticBucket.STUCCO, box, h.x + lw * 0.5f, by + fh * 0.5f, h.y + wt * 0.5f, lw, fh, wt, 0f, wallCol, 0.56f)
        low.emit(StaticBucket.STUCCO, box, mx + h.doorW * 0.5f + rw * 0.5f, by + fh * 0.5f, h.y + wt * 0.5f, rw, fh, wt, 0f, wallCol, 0.56f)
        low.emit(StaticBucket.STUCCO, box, mx, by + fh * 0.5f, h.y + h.h - wt * 0.5f, h.w, fh, wt, 0f, wallCol, 0.56f)
        low.emit(StaticBucket.STUCCO, box, h.x + wt * 0.5f, by + fh * 0.5f, my, wt, fh, h.h, 0f, wallCol, 0.56f)
        low.emit(StaticBucket.STUCCO, box, h.x + h.w - wt * 0.5f, by + fh * 0.5f, h.y + rgFrontLen * 0.5f, wt, fh, rgFrontLen, 0f, wallCol, 0.56f)
        low.emit(StaticBucket.STUCCO, box, h.x + h.w - wt * 0.5f, by + fh * 0.5f, gx + rgBackLen * 0.5f, wt, fh, rgBackLen, 0f, wallCol, 0.56f)

        val doorH = fh * 0.88f
        low.emit(StaticBucket.STUCCO, box, mx, by + fh * 0.94f + 2f, h.y + wt * 0.5f, h.doorW, fh - doorH - 4f, wt, 0f, wallCol, 0.56f)

        // Damp weathering skirts
        low.emit(StaticBucket.STUCCO, box, h.x + lw * 0.5f, by + 9.5f, h.y - 0.7f, lw, 9f, 1.4f, 0f, cErangelWeather, 0.62f)
        low.emit(StaticBucket.STUCCO, box, mx + h.doorW * 0.5f + rw * 0.5f, by + 9.5f, h.y - 0.7f, rw, 9f, 1.4f, 0f, cErangelWeather, 0.62f)
        low.emit(StaticBucket.STUCCO, box, mx, by + 9.5f, h.y + h.h + 0.7f, h.w, 9f, 1.4f, 0f, cErangelWeather, 0.62f)
        low.emit(StaticBucket.STUCCO, box, h.x - 0.7f, by + 9.5f, my, 1.4f, 9f, h.h, 0f, cErangelWeather, 0.62f)
        low.emit(StaticBucket.STUCCO, box, h.x + h.w + 0.7f, by + 9.5f, h.y + rgFrontLen * 0.5f, 1.4f, 9f, rgFrontLen, 0f, cErangelWeather, 0.62f)
        low.emit(StaticBucket.STUCCO, box, h.x + h.w + 0.7f, by + 9.5f, gx + rgBackLen * 0.5f, 1.4f, 9f, rgBackLen, 0f, cErangelWeather, 0.62f)

        // 3. Door frames & corrugated awning
        low.emit(StaticBucket.WOOD, box, mx - h.doorW * 0.5f - 2.2f, by + doorH * 0.5f, h.y + wt * 0.5f, 4.4f, doorH, wt + 6f, 0f, cWood, 0.35f)
        low.emit(StaticBucket.WOOD, box, mx + h.doorW * 0.5f + 2.2f, by + doorH * 0.5f, h.y + wt * 0.5f, 4.4f, doorH, wt + 6f, 0f, cWood, 0.35f)
        low.emit(StaticBucket.WOOD, box, mx, by + doorH + 3.0f, h.y + wt * 0.5f, h.doorW + 12f, 6.0f, wt + 8f, 0f, cWood, 0.35f)
        val sideDoorW = h.doorW * 0.9f
        low.emit(StaticBucket.WOOD, box, h.x + h.w - wt * 0.5f, by + doorH * 0.5f, gm - 2.2f, wt + 6f, doorH, 4.4f, 0f, cWood, 0.35f)
        low.emit(StaticBucket.WOOD, box, h.x + h.w - wt * 0.5f, by + doorH * 0.5f, gx + 2.2f, wt + 6f, doorH, 4.4f, 0f, cWood, 0.35f)
        low.emit(StaticBucket.WOOD, box, h.x + h.w - wt * 0.5f, by + doorH + 3.0f, my, wt + 8f, 6.0f, sideDoorW + 10f, 0f, cWood, 0.35f)

        val awnW = h.doorW + 30f
        low.emit(StaticBucket.METAL_RUST, box, mx, by + fh * 0.96f, h.y - 7f, awnW, 2.2f, 15f, 0f, cErangelRust, 0.80f)
        low.emit(StaticBucket.METAL_RUST, box, mx, by + fh * 0.92f, h.y - 20f, awnW, 2.2f, 15f, 0f, cErangelRust, 0.80f)
        low.emit(StaticBucket.METAL_RUST, box, mx, by + fh * 0.895f, h.y - 27.5f, awnW + 2f, 3.0f, 2.2f, 0f, cErangelIron, 0.40f)
        for (side in erangelSides) {
            val brX = mx + side * (h.doorW * 0.5f + 10f)
            low.emit(StaticBucket.STUCCO, box, brX, by + fh * 0.86f, h.y - 12f, 2.4f, 2.4f, 24f, 0f, cErangelIron, 0.20f)
            low.emit(StaticBucket.STUCCO, box, brX, by + fh * 0.80f, h.y - 4f, 2.4f, 11f, 2.4f, 0f, cErangelIron, 0.20f)
        }

        // 4. Ground floor windows
        val gfWinY = by + fh * 0.54f
        if (lw > 56f) emitErangelWindow(low, box, h.x + lw * 0.5f, gfWinY, h.y - 0.5f, 32f, 24f, true, -1f)
        if (rw > 56f) emitErangelWindow(low, box, mx + h.doorW * 0.5f + rw * 0.5f, gfWinY, h.y - 0.5f, 32f, 24f, true, -1f)
        emitErangelWindow(low, box, mx - h.w * 0.24f, gfWinY, h.y + h.h + 0.5f, 36f, 24f, true, 1f)
        emitErangelWindow(low, box, mx + h.w * 0.24f, gfWinY, h.y + h.h + 0.5f, 36f, 24f, true, 1f)
        emitErangelWindow(low, box, h.x - 0.5f, gfWinY, my - h.h * 0.23f, 34f, 24f, false, -1f)
        emitErangelWindow(low, box, h.x - 0.5f, gfWinY, my + h.h * 0.23f, 34f, 24f, false, -1f)
        if (rgFrontLen > 52f) emitErangelWindow(low, box, h.x + h.w + 0.5f, gfWinY, h.y + rgFrontLen * 0.5f, 30f, 24f, false, 1f)
        if (rgBackLen > 52f) emitErangelWindow(low, box, h.x + h.w + 0.5f, gfWinY, gx + rgBackLen * 0.5f, 30f, 24f, false, 1f)

        // Pillars & stairs
        for (pl in h.pillars) {
            low.emit(StaticBucket.STUCCO, box, pl.x + pl.w * 0.5f, by + fh * 0.47f, pl.y + pl.h * 0.5f, pl.w, fh * 0.94f, pl.h, 0f, cErangelTrim, 0.48f)
        }
        val stepLen = (h.stairY2 - h.stairY1) / 11f
        for (s in 0 until 11) {
            val sy = h.stairY1 + (s + 0.5f) * stepLen
            val sh = (s + 1) / 11f * fh
            low.emit(StaticBucket.WOOD, box, h.stairX, by + sh * 0.5f, sy, 52f, sh, stepLen + 1f, 0f, cStair, 0.48f)
        }
        low.emit(StaticBucket.STUCCO, box, h.stairX, by + fh - 1.5f, h.stairY2 + h.landingLen * 0.5f, 58f, 4f, h.landingLen, 0f, cErangelRoof, 0.40f)

        // 5. Lower corner pilasters (0..fh)
        low.emit(StaticBucket.STUCCO, box, h.x + 2f, by + fh * 0.5f, h.y + 2f, 14f, fh, 14f, 0f, cErangelTrim, 0.48f)
        low.emit(StaticBucket.STUCCO, box, h.x + h.w - 2f, by + fh * 0.5f, h.y + 2f, 14f, fh, 14f, 0f, cErangelTrim, 0.48f)
        low.emit(StaticBucket.STUCCO, box, h.x + 2f, by + fh * 0.5f, h.y + h.h - 2f, 14f, fh, 14f, 0f, cErangelTrim, 0.48f)
        low.emit(StaticBucket.STUCCO, box, h.x + h.w - 2f, by + fh * 0.5f, h.y + h.h - 2f, 14f, fh, 14f, 0f, cErangelTrim, 0.48f)

        // Upper floor: corner pilasters (fh..rh) + cornice + walls + windows + roof + water tank + bulkhead
        val upPilH = rh - fh
        up.emit(StaticBucket.STUCCO, box, h.x + 2f, by + fh + upPilH * 0.5f, h.y + 2f, 14f, upPilH, 14f, 0f, cErangelTrim, 0.48f)
        up.emit(StaticBucket.STUCCO, box, h.x + h.w - 2f, by + fh + upPilH * 0.5f, h.y + 2f, 14f, upPilH, 14f, 0f, cErangelTrim, 0.48f)
        up.emit(StaticBucket.STUCCO, box, h.x + 2f, by + fh + upPilH * 0.5f, h.y + h.h - 2f, 14f, upPilH, 14f, 0f, cErangelTrim, 0.48f)
        up.emit(StaticBucket.STUCCO, box, h.x + h.w - 2f, by + fh + upPilH * 0.5f, h.y + h.h - 2f, 14f, upPilH, 14f, 0f, cErangelTrim, 0.48f)

        up.emit(StaticBucket.STUCCO, box, mx, by + fh - 0.2f, my, h.w + 11f, 5.6f, h.h + 11f, 0f, cErangelTrim, 0.44f)
        up.emit(StaticBucket.STUCCO, box, mx, by + fh - 1.5f, my, h.w + 4f, 3.5f, h.h + 4f, 0f, cErangelRoof, 0.45f)

        up.emit(StaticBucket.STUCCO, box, mx, by + fh + fh * 0.5f, h.y + h.h - wt * 0.5f, h.w, fh, wt, 0f, wallCol, 0.56f)
        up.emit(StaticBucket.STUCCO, box, h.x + wt * 0.5f, by + fh + fh * 0.5f, my, wt, fh, h.h, 0f, wallCol, 0.56f)

        val ufWinY = by + fh + fh * 0.54f
        emitErangelWindow(up, box, mx - h.w * 0.24f, ufWinY, h.y + h.h + 0.5f, 36f, 24f, true, 1f)
        emitErangelWindow(up, box, mx + h.w * 0.24f, ufWinY, h.y + h.h + 0.5f, 36f, 24f, true, 1f)
        emitErangelWindow(up, box, h.x - 0.5f, ufWinY, my - h.h * 0.23f, 34f, 24f, false, -1f)
        emitErangelWindow(up, box, h.x - 0.5f, ufWinY, my + h.h * 0.23f, 34f, 24f, false, -1f)

        up.emit(StaticBucket.STUCCO, box, roofCx, by + rh - 1.5f, my, roofW, 4.8f, h.h + 10f, 0f, cErangelRoof, 0.55f)
        val parH = 17f
        val parY = by + rh + parH * 0.5f
        val capY = by + rh + parH + 1.6f
        up.emit(StaticBucket.STUCCO, box, roofCx, parY, h.y - 1f, roofW + 4f, parH, 7.5f, 0f, wallCol, 0.56f)
        up.emit(StaticBucket.STUCCO, box, roofCx, parY, h.y + h.h + 1f, roofW + 4f, parH, 7.5f, 0f, wallCol, 0.56f)
        up.emit(StaticBucket.STUCCO, box, h.x - 1f, parY, my, 7.5f, parH, h.h + 6f, 0f, wallCol, 0.56f)
        up.emit(StaticBucket.STUCCO, box, roofCx, capY, h.y - 1f, roofW + 8f, 3.2f, 10.5f, 0f, cErangelRoofDark, 0.52f)
        up.emit(StaticBucket.STUCCO, box, roofCx, capY, h.y + h.h + 1f, roofW + 8f, 3.2f, 10.5f, 0f, cErangelRoofDark, 0.52f)
        up.emit(StaticBucket.STUCCO, box, h.x - 1f, capY, my, 10.5f, 3.2f, h.h + 10f, 0f, cErangelRoofDark, 0.52f)

        val tkX = h.x + 42f
        val tkZ = h.y + h.h - 42f
        up.emit(StaticBucket.METAL_RUST, cyl, tkX, by + rh + 10f, tkZ, 14.5f, 28f, 14.5f, 0f, cErangelTank, 0.24f)
        up.emit(StaticBucket.STUCCO, box, tkX, by + rh + 5f, tkZ, 36f, 10f, 36f, 0f, cErangelRoofDark, 0.52f)
        up.emit(StaticBucket.STUCCO, cyl, tkX, by + rh + 24f, tkZ, 15.2f, 2.2f, 15.2f, 0f, cErangelIron, 0.20f)
        up.emit(StaticBucket.STUCCO, cyl, tkX, by + rh + 38f, tkZ, 6.2f, 3.6f, 6.2f, 0f, cErangelTankCap, 0.25f)

        val bhX = h.x + h.w - 42f
        val bhZ = h.y + h.h - 32f
        val bhH = 34f
        up.emit(StaticBucket.STUCCO, box, bhX, by + rh + bhH * 0.5f, h.y + h.h - 4f, 64f, bhH, 8f, 0f, wallCol, 0.55f)
        up.emit(StaticBucket.STUCCO, box, h.x + h.w - 4f, by + rh + bhH * 0.5f, bhZ, 8f, bhH, 60f, 0f, wallCol, 0.55f)
        up.emit(StaticBucket.STUCCO, box, h.x + h.w - 72f, by + rh + bhH * 0.5f, bhZ, 8f, bhH, 60f, 0f, wallCol, 0.55f)
        up.emit(StaticBucket.METAL_RUST, box, bhX, by + rh + bhH + 2.2f, bhZ - 4f, 76f, 3.4f, 70f, 0f, cErangelRust, 0.80f)
        up.emit(StaticBucket.STUCCO, box, bhX, by + rh + bhH + 4.4f, bhZ - 2f, 70f, 2.0f, 62f, 0f, cErangelRoofDark, 0.50f)
    }

    private fun emitRuralHut(b: BatchBuilder, box: FloatArray, hut: Hut, hutIndex: Int) {
        val mx = hut.x + hut.w * 0.5f
        val my = hut.y + hut.h * 0.5f
        val by = hut.baseY
        val wt = hut.wallT
        val hh = hut.height
        val isWood = hut.style == 1
        val wallCol = cHutWalls[hut.style % cHutWalls.size]
        val wallBucket = if (isWood) StaticBucket.WOOD else StaticBucket.STUCCO
        val wallTexMix = if (isWood) 0.72f else 0.58f
        val roofCol = if (hutIndex % 2 == 0) cErangelRust else cHutRoofTin

        val padBot = min(by - 28f, hut.minGroundY - 24f)
        val padTop = by + 2.0f
        val padH = padTop - padBot
        b.emit(StaticBucket.STUCCO, box, mx, (padTop + padBot) * 0.5f, my, hut.w + 22f, padH, hut.h + 22f, 0f, cHutPad, 0.62f)
        b.emit(StaticBucket.STUCCO, box, mx, by + 1.1f, my, hut.w + 10f, 2.2f, hut.h + 10f, 0f, cErangelRoofDark, 0.56f)

        val stepBot = min(by - 10f, hut.stepGroundY - 10f)
        val stepH = (by + 3.2f) - stepBot
        b.emit(StaticBucket.STUCCO, box, mx, stepBot + stepH * 0.5f, hut.y - 11f, hut.doorW + 14f, stepH, 12f, 0f, cErangelTrim, 0.50f)

        val lw = mx - hut.doorW * 0.5f - hut.x
        val rw = hut.x + hut.w - (mx + hut.doorW * 0.5f)
        val doorH = hh * 0.78f
        b.emit(wallBucket, box, hut.x + lw * 0.5f, by + hh * 0.5f, hut.y + wt * 0.5f, lw, hh, wt, 0f, wallCol, wallTexMix)
        b.emit(wallBucket, box, mx + hut.doorW * 0.5f + rw * 0.5f, by + hh * 0.5f, hut.y + wt * 0.5f, rw, hh, wt, 0f, wallCol, wallTexMix)
        b.emit(wallBucket, box, mx, by + doorH + (hh - doorH) * 0.5f, hut.y + wt * 0.5f, hut.doorW, hh - doorH, wt, 0f, wallCol, wallTexMix)

        b.emit(StaticBucket.WOOD, box, mx - hut.doorW * 0.5f - 1.5f, by + doorH * 0.5f, hut.y + wt * 0.5f, 3.2f, doorH, wt + 4f, 0f, cWood, 0.45f)
        b.emit(StaticBucket.WOOD, box, mx + hut.doorW * 0.5f + 1.5f, by + doorH * 0.5f, hut.y + wt * 0.5f, 3.2f, doorH, wt + 4f, 0f, cWood, 0.45f)
        b.emit(StaticBucket.WOOD, box, mx, by + doorH + 1.8f, hut.y + wt * 0.5f, hut.doorW + 7f, 3.6f, wt + 5f, 0f, cWood, 0.45f)

        b.emit(wallBucket, box, mx, by + hh * 0.5f, hut.y + hut.h - wt * 0.5f, hut.w, hh, wt, 0f, wallCol, wallTexMix)
        b.emit(wallBucket, box, hut.x + hut.w - wt * 0.5f, by + hh * 0.5f, my, wt, hh, hut.h, 0f, wallCol, wallTexMix)

        val winW = 36f
        val winBot = 18f
        val winTop = 40f
        val frontSeg = (my - winW * 0.5f) - hut.y
        val backSeg = (hut.y + hut.h) - (my + winW * 0.5f)
        b.emit(wallBucket, box, hut.x + wt * 0.5f, by + hh * 0.5f, hut.y + frontSeg * 0.5f, wt, hh, frontSeg, 0f, wallCol, wallTexMix)
        b.emit(wallBucket, box, hut.x + wt * 0.5f, by + hh * 0.5f, my + winW * 0.5f + backSeg * 0.5f, wt, hh, backSeg, 0f, wallCol, wallTexMix)
        b.emit(wallBucket, box, hut.x + wt * 0.5f, by + winBot * 0.5f, my, wt, winBot, winW, 0f, wallCol, wallTexMix)
        b.emit(wallBucket, box, hut.x + wt * 0.5f, by + winTop + (hh - winTop) * 0.5f, my, wt, hh - winTop, winW, 0f, wallCol, wallTexMix)

        b.emit(StaticBucket.WOOD, box, hut.x + wt * 0.5f - 1.5f, by + winBot - 0.8f, my, wt + 6f, 2.4f, winW + 6f, 0f, cWood, 0.45f)
        b.emit(StaticBucket.WOOD, box, hut.x + wt * 0.5f - 1.0f, by + winTop + 1.2f, my, wt + 4f, 2.6f, winW + 5f, 0f, cWood, 0.45f)
        b.emit(StaticBucket.STUCCO, box, hut.x + wt * 0.5f, by + (winBot + winTop) * 0.5f, my, 1.8f, winTop - winBot, 1.8f, 0f, cErangelIron, 0.20f)

        b.emit(StaticBucket.STUCCO, box, mx, by + 6f, hut.y + hut.h + 0.6f, hut.w, 8f, 1.2f, 0f, cErangelWeather, 0.60f)
        b.emit(StaticBucket.STUCCO, box, hut.x + hut.w + 0.6f, by + 6f, my, 1.2f, 8f, hut.h, 0f, cErangelWeather, 0.60f)

        val postH = hh + 3f
        for (sx in erangelSides) {
            for (sz in erangelSides) {
                val px = mx + sx * (hut.w * 0.5f - 2f)
                val pz = my + sz * (hut.h * 0.5f - 2f)
                b.emit(StaticBucket.WOOD, box, px, by + postH * 0.5f, pz, 8.5f, postH, 8.5f, 0f, cWood, 0.52f)
            }
        }

        val slope = 0.26f
        val cosS = cos(slope)
        val sinS = sin(slope)
        val eaveY = by + hh - 1f
        val overhangX = 18f
        val overhangZ = 18f
        val halfRunX = hut.w * 0.5f + overhangX
        val panelLen = halfRunX / cosS + 2f
        val panelOffsetX = halfRunX * 0.5f
        val panelOffsetY = eaveY + (halfRunX * 0.5f) * (sinS / cosS)
        val ridgeY = eaveY + halfRunX * (sinS / cosS)

        b.emit(wallBucket, box, mx, by + hh + 5.5f, hut.y + wt * 0.5f, hut.w * 0.65f, 11f, wt, 0f, wallCol, wallTexMix)
        b.emit(wallBucket, box, mx, by + hh + 5.5f, hut.y + hut.h - wt * 0.5f, hut.w * 0.65f, 11f, wt, 0f, wallCol, wallTexMix)

        b.emit(StaticBucket.METAL_RUST, box, mx - panelOffsetX, panelOffsetY, my, panelLen, 3.0f, hut.h + overhangZ * 2f, 0f, roofCol, 0.82f, pitchZ = slope)
        b.emit(StaticBucket.METAL_RUST, box, mx + panelOffsetX, panelOffsetY, my, panelLen, 3.0f, hut.h + overhangZ * 2f, 0f, roofCol, 0.82f, pitchZ = -slope)
        b.emit(StaticBucket.WOOD, box, mx, ridgeY + 1.5f, my, 8.5f, 4.2f, hut.h + overhangZ * 2f + 2f, 0f, cWood, 0.50f)
    }

    private fun pushV(out: FloatBuf, px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float) {
        out.add8(px, py, pz, nx, ny, nz, u, v)
    }

    private fun buildBoxData(uvScale: Float): FloatArray {
        val v = FloatBuf(36 * 8)
        val h = 0.5f
        fun quad(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, n: FloatArray) {
            val pts = arrayOf(a, b, c, a, c, d)
            val uvs = arrayOf(
                floatArrayOf(0f, 0f), floatArrayOf(uvScale, 0f), floatArrayOf(uvScale, uvScale),
                floatArrayOf(0f, 0f), floatArrayOf(uvScale, uvScale), floatArrayOf(0f, uvScale),
            )
            for (i in 0 until 6) {
                pushV(v, pts[i][0], pts[i][1], pts[i][2], n[0], n[1], n[2], uvs[i][0], uvs[i][1])
            }
        }
        quad(floatArrayOf(-h, -h, h), floatArrayOf(h, -h, h), floatArrayOf(h, h, h), floatArrayOf(-h, h, h), floatArrayOf(0f, 0f, 1f))
        quad(floatArrayOf(h, -h, -h), floatArrayOf(-h, -h, -h), floatArrayOf(-h, h, -h), floatArrayOf(h, h, -h), floatArrayOf(0f, 0f, -1f))
        quad(floatArrayOf(h, -h, h), floatArrayOf(h, -h, -h), floatArrayOf(h, h, -h), floatArrayOf(h, h, h), floatArrayOf(1f, 0f, 0f))
        quad(floatArrayOf(-h, -h, -h), floatArrayOf(-h, -h, h), floatArrayOf(-h, h, h), floatArrayOf(-h, h, -h), floatArrayOf(-1f, 0f, 0f))
        quad(floatArrayOf(-h, h, h), floatArrayOf(h, h, h), floatArrayOf(h, h, -h), floatArrayOf(-h, h, -h), floatArrayOf(0f, 1f, 0f))
        quad(floatArrayOf(-h, -h, -h), floatArrayOf(h, -h, -h), floatArrayOf(h, -h, h), floatArrayOf(-h, -h, h), floatArrayOf(0f, -1f, 0f))
        return v.toFloatArray()
    }

    private fun buildCylData(seg: Int, rb: Float, rt: Float, caps: Boolean, uRep: Float, centered: Boolean): FloatArray {
        val v = FloatBuf(seg * 12 * 8)
        val ny = rb - rt
        val nl = hypot(1f, ny)
        val y0 = if (centered) -0.5f else 0f
        val y1 = if (centered) 0.5f else 1f
        for (i in 0 until seg) {
            val a0 = i.toFloat() / seg * 6.2832f
            val a1 = (i + 1).toFloat() / seg * 6.2832f
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val u0 = i.toFloat() / seg * uRep
            val u1 = (i + 1).toFloat() / seg * uRep
            pushV(v, c1 * rb, y0, s1 * rb, c1 / nl, ny / nl, s1 / nl, u1, 0f)
            pushV(v, c0 * rb, y0, s0 * rb, c0 / nl, ny / nl, s0 / nl, u0, 0f)
            pushV(v, c0 * rt, y1, s0 * rt, c0 / nl, ny / nl, s0 / nl, u0, 1f)
            pushV(v, c1 * rb, y0, s1 * rb, c1 / nl, ny / nl, s1 / nl, u1, 0f)
            pushV(v, c0 * rt, y1, s0 * rt, c0 / nl, ny / nl, s0 / nl, u0, 1f)
            pushV(v, c1 * rt, y1, s1 * rt, c1 / nl, ny / nl, s1 / nl, u1, 1f)
            if (caps && rt > 0f) {
                pushV(v, 0f, y1, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
                pushV(v, c1 * rt, y1, s1 * rt, 0f, 1f, 0f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f)
                pushV(v, c0 * rt, y1, s0 * rt, 0f, 1f, 0f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f)
            }
            if (caps) {
                pushV(v, 0f, y0, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
                pushV(v, c0 * rb, y0, s0 * rb, 0f, -1f, 0f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f)
                pushV(v, c1 * rb, y0, s1 * rb, 0f, -1f, 0f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f)
            }
        }
        return v.toFloatArray()
    }

    private fun buildIcosphereTris(subdiv: Int): ArrayList<FloatArray> {
        val t = (1f + sqrt(5f)) * 0.5f
        val invL = 1f / sqrt(1f + t * t)
        val a = 1f * invL; val b = t * invL
        val basePts = arrayOf(
            floatArrayOf(-a, b, 0f), floatArrayOf(a, b, 0f), floatArrayOf(-a, -b, 0f), floatArrayOf(a, -b, 0f),
            floatArrayOf(0f, -a, b), floatArrayOf(0f, a, b), floatArrayOf(0f, -a, -b), floatArrayOf(0f, a, -b),
            floatArrayOf(b, 0f, -a), floatArrayOf(b, 0f, a), floatArrayOf(-b, 0f, -a), floatArrayOf(-b, 0f, a),
        )
        val baseIdx = intArrayOf(
            0, 11, 5, 0, 5, 1, 0, 1, 7, 0, 7, 10, 0, 10, 11,
            1, 5, 9, 5, 11, 4, 11, 10, 2, 10, 7, 6, 7, 1, 8,
            3, 9, 4, 3, 4, 2, 3, 2, 6, 3, 6, 8, 3, 8, 9,
            4, 9, 5, 2, 4, 11, 6, 2, 10, 8, 6, 7, 9, 8, 1,
        )
        var tris = ArrayList<FloatArray>(baseIdx.size / 3)
        for (i in baseIdx.indices step 3) {
            tris.add(
                floatArrayOf(
                    basePts[baseIdx[i]][0], basePts[baseIdx[i]][1], basePts[baseIdx[i]][2],
                    basePts[baseIdx[i + 1]][0], basePts[baseIdx[i + 1]][1], basePts[baseIdx[i + 1]][2],
                    basePts[baseIdx[i + 2]][0], basePts[baseIdx[i + 2]][1], basePts[baseIdx[i + 2]][2],
                ),
            )
        }
        fun normMid(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float): FloatArray {
            val mx = (ax + bx) * 0.5f; val my = (ay + by) * 0.5f; val mz = (az + bz) * 0.5f
            val ml = sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(0.0001f)
            return floatArrayOf(mx / ml, my / ml, mz / ml)
        }
        repeat(subdiv) {
            val next = ArrayList<FloatArray>(tris.size * 4)
            for (tri in tris) {
                val x0 = tri[0]; val y0 = tri[1]; val z0 = tri[2]
                val x1 = tri[3]; val y1 = tri[4]; val z1 = tri[5]
                val x2 = tri[6]; val y2 = tri[7]; val z2 = tri[8]
                val m01 = normMid(x0, y0, z0, x1, y1, z1)
                val m12 = normMid(x1, y1, z1, x2, y2, z2)
                val m20 = normMid(x2, y2, z2, x0, y0, z0)
                next.add(floatArrayOf(x0, y0, z0, m01[0], m01[1], m01[2], m20[0], m20[1], m20[2]))
                next.add(floatArrayOf(x1, y1, z1, m12[0], m12[1], m12[2], m01[0], m01[1], m01[2]))
                next.add(floatArrayOf(x2, y2, z2, m20[0], m20[1], m20[2], m12[0], m12[1], m12[2]))
                next.add(floatArrayOf(m01[0], m01[1], m01[2], m12[0], m12[1], m12[2], m20[0], m20[1], m20[2]))
            }
            tris = next
        }
        for (tri in tris) {
            val ux = tri[3] - tri[0]; val uy = tri[4] - tri[1]; val uz = tri[5] - tri[2]
            val vx = tri[6] - tri[0]; val vy = tri[7] - tri[1]; val vz = tri[8] - tri[2]
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            if (nx * tri[0] + ny * tri[1] + nz * tri[2] < 0f) {
                val tx = tri[3]; val ty = tri[4]; val tz = tri[5]
                tri[3] = tri[6]; tri[4] = tri[7]; tri[5] = tri[8]
                tri[6] = tx; tri[7] = ty; tri[8] = tz
            }
        }
        return tris
    }

    private fun buildBoulderData(): FloatArray {
        val tris = buildIcosphereTris(subdiv = 1)
        val v = FloatBuf(tris.size * 3 * 8)
        fun warp(dx: Float, dy: Float, dz: Float): FloatArray {
            val n1 = sin(dx * 3.5f + dy * 2.3f) * cos(dz * 3.1f - dx * 1.7f)
            val n2 = sin(dz * 6.8f - dy * 5.1f) * sin(dx * 6.1f + dz * 4.4f)
            val rad = 0.86f + 0.24f * abs(n1) + 0.10f * n2
            val px = dx * rad
            val pyRaw = (dy * rad).coerceAtLeast(-0.28f)
            val py = (pyRaw + 0.28f) / 1.38f
            val pz = dz * rad
            return floatArrayOf(px, py.coerceIn(0f, 1.05f), pz)
        }
        for (tri in tris) {
            val p0 = warp(tri[0], tri[1], tri[2])
            val p1 = warp(tri[3], tri[4], tri[5])
            val p2 = warp(tri[6], tri[7], tri[8])
            val ux = p1[0] - p0[0]; val uy = p1[1] - p0[1]; val uz = p1[2] - p0[2]
            val vx = p2[0] - p0[0]; val vy = p2[1] - p0[1]; val vz = p2[2] - p0[2]
            val fnx = uy * vz - uz * vy
            val fny = uz * vx - ux * vz
            val fnz = ux * vy - uy * vx
            val fl = sqrt(fnx * fnx + fny * fny + fnz * fnz).coerceAtLeast(0.0001f)
            val nx = fnx / fl; val ny = fny / fl; val nz = fnz / fl
            pushV(v, p0[0], p0[1], p0[2], nx, ny, nz, p0[0] * 0.5f + 0.5f, p0[2] * 0.5f + 0.5f)
            pushV(v, p1[0], p1[1], p1[2], nx, ny, nz, p1[0] * 0.5f + 0.5f, p1[2] * 0.5f + 0.5f)
            pushV(v, p2[0], p2[1], p2[2], nx, ny, nz, p2[0] * 0.5f + 0.5f, p2[2] * 0.5f + 0.5f)
        }
        return v.toFloatArray()
    }

    private fun buildCanopyData(): FloatArray {
        val tris = buildIcosphereTris(subdiv = 1)
        val lobes = arrayOf(
            floatArrayOf(0.00f, 0.08f, 0.00f, 0.42f),
            floatArrayOf(-0.22f, -0.02f, 0.16f, 0.34f),
            floatArrayOf(0.24f, 0.00f, 0.14f, 0.33f),
            floatArrayOf(0.08f, -0.04f, -0.24f, 0.34f),
            floatArrayOf(-0.14f, 0.14f, -0.14f, 0.31f),
        )
        val v = FloatBuf(lobes.size * tris.size * 3 * 8)
        for (lobe in lobes) {
            val ox = lobe[0]; val oy = lobe[1]; val oz = lobe[2]; val rad = lobe[3]
            for (tri in tris) {
                for (vi in 0 until 3) {
                    val dx = tri[vi * 3]; val dy = tri[vi * 3 + 1]; val dz = tri[vi * 3 + 2]
                    val bump = 1f + 0.12f * sin(dx * 5.2f + dz * 4.1f) * cos(dy * 4.7f)
                    val px = ox + dx * rad * bump
                    val py = oy + dy * rad * 0.88f * bump
                    val pz = oz + dz * rad * bump
                    var nx = dx; var ny = dy + 0.32f; var nz = dz
                    val nl = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
                    nx /= nl; ny /= nl; nz /= nl
                    pushV(v, px, py, pz, nx, ny, nz, dx * 0.5f + 0.5f, dz * 0.5f + 0.5f)
                }
            }
        }
        return v.toFloatArray()
    }

    private fun buildPineCrownData(seg: Int): FloatArray {
        val tiers = arrayOf(
            floatArrayOf(0.00f, 0.44f, 1.00f, 0.24f),
            floatArrayOf(0.28f, 0.72f, 0.78f, 0.18f),
            floatArrayOf(0.54f, 1.00f, 0.54f, 0.00f),
        )
        val v = FloatBuf(tiers.size * seg * 9 * 8)
        for (tier in tiers) {
            val y0 = tier[0]; val y1 = tier[1]; val rb = tier[2]; val rt = tier[3]
            val h = (y1 - y0).coerceAtLeast(0.01f)
            val nySlope = (rb - rt) / h
            for (i in 0 until seg) {
                val a0 = i.toFloat() / seg * 6.2831855f
                val a1 = (i + 1).toFloat() / seg * 6.2831855f
                val bough0 = if (i % 2 == 0) 1.08f else 0.80f
                val bough1 = if ((i + 1) % 2 == 0) 1.08f else 0.80f
                val r0 = rb * bough0; val r1 = rb * bough1
                val rt0 = rt * bough0; val rt1 = rt * bough1
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val nl0 = sqrt(c0 * c0 + nySlope * nySlope + s0 * s0).coerceAtLeast(0.001f)
                val nl1 = sqrt(c1 * c1 + nySlope * nySlope + s1 * s1).coerceAtLeast(0.001f)
                val u0 = i.toFloat() / seg; val u1 = (i + 1).toFloat() / seg

                pushV(v, c1 * r1, y0, s1 * r1, c1 / nl1, nySlope / nl1, s1 / nl1, u1, 0f)
                pushV(v, c0 * r0, y0, s0 * r0, c0 / nl0, nySlope / nl0, s0 / nl0, u0, 0f)
                pushV(v, c0 * rt0, y1, s0 * rt0, c0 / nl0, nySlope / nl0, s0 / nl0, u0, 1f)
                pushV(v, c1 * r1, y0, s1 * r1, c1 / nl1, nySlope / nl1, s1 / nl1, u1, 0f)
                pushV(v, c0 * rt0, y1, s0 * rt0, c0 / nl0, nySlope / nl0, s0 / nl0, u0, 1f)
                pushV(v, c1 * rt1, y1, s1 * rt1, c1 / nl1, nySlope / nl1, s1 / nl1, u1, 1f)

                pushV(v, 0f, y0 + 0.03f, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
                pushV(v, c0 * r0, y0, s0 * r0, 0f, -1f, 0f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f)
                pushV(v, c1 * r1, y0, s1 * r1, 0f, -1f, 0f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f)
            }
        }
        return v.toFloatArray()
    }

    private fun buildTrunkData(seg: Int): FloatArray {
        val v = FloatBuf(seg * 12 * 8)
        val rings = arrayOf(
            floatArrayOf(0.00f, 1.50f, 0.22f),
            floatArrayOf(0.28f, 1.00f, 0.06f),
            floatArrayOf(1.00f, 0.72f, 0.03f),
        )
        for (ri in 0 until rings.lastIndex) {
            val y0 = rings[ri][0]; val r0b = rings[ri][1]; val f0 = rings[ri][2]
            val y1 = rings[ri + 1][0]; val r1b = rings[ri + 1][1]; val f1 = rings[ri + 1][2]
            for (i in 0 until seg) {
                val a0 = i.toFloat() / seg * 6.2831855f
                val a1 = (i + 1).toFloat() / seg * 6.2831855f
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val rad0a = r0b * (1f + f0 * cos(a0 * 5f))
                val rad0b = r0b * (1f + f0 * cos(a1 * 5f))
                val rad1a = r1b * (1f + f1 * cos(a0 * 5f))
                val rad1b = r1b * (1f + f1 * cos(a1 * 5f))
                val ny = (r0b - r1b) * 0.35f
                val nl = hypot(1f, ny)
                val u0 = i.toFloat() / seg; val u1 = (i + 1).toFloat() / seg

                pushV(v, c1 * rad0b, y0, s1 * rad0b, c1 / nl, ny / nl, s1 / nl, u1, y0)
                pushV(v, c0 * rad0a, y0, s0 * rad0a, c0 / nl, ny / nl, s0 / nl, u0, y0)
                pushV(v, c0 * rad1a, y1, s0 * rad1a, c0 / nl, ny / nl, s0 / nl, u0, y1)
                pushV(v, c1 * rad0b, y0, s1 * rad0b, c1 / nl, ny / nl, s1 / nl, u1, y0)
                pushV(v, c0 * rad1a, y1, s0 * rad1a, c0 / nl, ny / nl, s0 / nl, u0, y1)
                pushV(v, c1 * rad1b, y1, s1 * rad1b, c1 / nl, ny / nl, s1 / nl, u1, y1)
            }
        }
        return v.toFloatArray()
    }
}
