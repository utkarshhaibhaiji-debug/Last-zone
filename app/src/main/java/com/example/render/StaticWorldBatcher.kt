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

internal class FloatBuf(initialCapacity: Int = 128) {
    var data: FloatArray = FloatArray(initialCapacity.coerceAtLeast(16))
        private set
    var size: Int = 0
        private set

    fun isEmpty(): Boolean = size == 0
    fun isNotEmpty(): Boolean = size > 0

    private fun ensure(extra: Int) {
        val need = size + extra
        if (need <= data.size) return
        var cap = data.size + (data.size ushr 1) + 64
        if (cap < need) cap = need
        data = data.copyOf(cap)
    }

    fun release() {
        data = FloatArray(0)
        size = 0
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
    STUCCO(metal = 0f, rough = 0.80f, coat = 0f, alpha = 1f),
    CONCRETE(metal = 0f, rough = 0.86f, coat = 0f, alpha = 1f),
    BRICK(metal = 0f, rough = 0.88f, coat = 0f, alpha = 1f),
    WOOD(metal = 0f, rough = 0.80f, coat = 0f, alpha = 1f),
    CRATE(metal = 0f, rough = 0.82f, coat = 0f, alpha = 1f),
    METAL_RUST(metal = 0.48f, rough = 0.50f, coat = 0.06f, alpha = 1f),
    IRON_GLASS(metal = 0.48f, rough = 0.24f, coat = 0.34f, alpha = 1f),
    FOLIAGE(metal = 0f, rough = 0.84f, coat = 0f, alpha = 1f),
    SHADOW(metal = 0f, rough = 0.90f, coat = 0f, alpha = 0.32f),
    ;

    fun textureId(tex: ProceduralTextures): Int = when (this) {
        STUCCO, IRON_GLASS, SHADOW -> tex.stucco
        CONCRETE -> tex.concrete
        BRICK -> tex.brick
        WOOD -> tex.bark
        CRATE -> tex.crateWood
        METAL_RUST -> tex.corrugatedMetal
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
    private val cTrunk = floatArrayOf(0.38f, 0.25f, 0.15f)
    private val cTrunkBirch = floatArrayOf(0.62f, 0.58f, 0.50f)
    private val cTrunkDead = floatArrayOf(0.36f, 0.33f, 0.28f)
    private val cPine1 = floatArrayOf(0.11f, 0.36f, 0.18f)
    private val cPine2 = floatArrayOf(0.17f, 0.48f, 0.23f)
    private val cPineTop = floatArrayOf(0.24f, 0.56f, 0.27f)
    private val cOak = floatArrayOf(0.21f, 0.50f, 0.20f)
    private val cOakDark = floatArrayOf(0.12f, 0.34f, 0.14f)
    private val cOakSun = floatArrayOf(0.30f, 0.58f, 0.22f)
    private val cAutumn1 = floatArrayOf(0.48f, 0.44f, 0.19f)
    private val cAutumn2 = floatArrayOf(0.58f, 0.42f, 0.18f)
    private val cBushDark = floatArrayOf(0.11f, 0.34f, 0.16f)
    private val cBushOlive = floatArrayOf(0.27f, 0.46f, 0.18f)
    private val cBushFlower = floatArrayOf(0.92f, 0.78f, 0.28f)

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

    private val cBrickBase = floatArrayOf(0.56f, 0.34f, 0.27f)
    private val cBrickDark = floatArrayOf(0.45f, 0.27f, 0.22f)
    private val cStainDark = floatArrayOf(0.24f, 0.23f, 0.20f)
    private val cDoorWood = floatArrayOf(0.36f, 0.25f, 0.16f)
    private val cAcBody = floatArrayOf(0.62f, 0.62f, 0.60f)

    internal class BatchBuilder {
        val lists = Array(StaticBucket.entries.size) { FloatBuf(128) }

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
                    buf.release()
                }
            }
            return StaticMeshSet(arr)
        }
    }

    fun build(engine: GameEngine, sig: Long): StaticWorldCache {
        val box = buildBoxData(1f)
        val cyl = buildCylData(seg = 10, rb = 1f, rt = 1f, caps = true, uRep = 1f, centered = false)
        val shadowDisc = buildDiscData(seg = 8)
        val trunk = buildTrunkData(seg = 6)
        val branch = buildBranchData(seg = 5)
        val pineBough = buildPineBoughData(seg = 9)
        val canopy = buildCanopyData()
        val fern = buildFernData()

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
            val deckY = t.baseY + t.height
            // Poured concrete tower shaft with brick lower base skirt
            tb.emit(StaticBucket.CONCRETE, box, cx, t.baseY - sink + totalH * 0.5f, cz, t.w, totalH, t.h, 0f, t.color, 0.58f)
            tb.emit(StaticBucket.BRICK, box, cx, t.baseY + 18f, cz, t.w + 3f, 36f, t.h + 3f, 0f, cBrickBase, 0.72f)
            // Concrete deck slab & corbels
            tb.emit(StaticBucket.CONCRETE, box, cx, deckY + 6f, cz, t.w + 22f, 12f, t.h + 22f, 0f, cErangelTrim, 0.65f)
            // Rusted railing perimeter & 4 steel canopy posts
            val rx = t.w * 0.5f + 8f
            val rz = t.h * 0.5f + 8f
            tb.emit(StaticBucket.METAL_RUST, box, cx, deckY + 24f, cz + rz, t.w + 18f, 3.2f, 3.2f, 0f, cErangelRust, 0.75f)
            tb.emit(StaticBucket.METAL_RUST, box, cx, deckY + 24f, cz - rz, t.w + 18f, 3.2f, 3.2f, 0f, cErangelRust, 0.75f)
            tb.emit(StaticBucket.METAL_RUST, box, cx + rx, deckY + 24f, cz, 3.2f, 3.2f, t.h + 18f, 0f, cErangelRust, 0.75f)
            tb.emit(StaticBucket.METAL_RUST, box, cx - rx, deckY + 24f, cz, 3.2f, 3.2f, t.h + 18f, 0f, cErangelRust, 0.75f)
            tb.emit(StaticBucket.IRON_GLASS, box, cx, deckY + 16f, cz, t.w + 8f, 7f, t.h + 8f, 0f, cGoldTrim, 0.2f)
            for (sx in erangelSides) {
                for (sz in erangelSides) {
                    tb.emit(StaticBucket.IRON_GLASS, box, cx + sx * rx, deckY + 46f, cz + sz * rz, 4.2f, 68f, 4.2f, 0f, cErangelIron, 0.25f)
                }
            }
            // Sloped corrugated rusted metal roof canopy
            tb.emit(StaticBucket.METAL_RUST, box, cx, deckY + 81f, cz, t.w + 34f, 4.0f, t.h + 34f, 0f, cErangelRust, 0.85f, pitchZ = 0.08f)
            // Vertical steel access ladder along the front face
            val ladZ = t.y - 3.5f
            tb.emit(StaticBucket.IRON_GLASS, box, cx - 10f, t.baseY + t.height * 0.5f, ladZ, 2.4f, t.height, 2.4f, 0f, cErangelIron, 0.25f)
            tb.emit(StaticBucket.IRON_GLASS, box, cx + 10f, t.baseY + t.height * 0.5f, ladZ, 2.4f, t.height, 2.4f, 0f, cErangelIron, 0.25f)
            var ryPos = t.baseY + 16f
            while (ryPos < deckY + 8f) {
                tb.emit(StaticBucket.IRON_GLASS, box, cx, ryPos, ladZ, 20f, 1.8f, 2.0f, 0f, cErangelIron, 0.25f)
                ryPos += 18f
            }
            towerBatches.add(tb.upload(vboCollector))
        }

        // 4. Spatial 8x8 grid for containers, fences, rocks, trees, and bushes
        val propGrid = 8
        val propChunkSpan = GameConst.MAP / propGrid
        val builders = arrayOfNulls<BatchBuilder>(propGrid * propGrid)
        fun cellFor(x: Float, z: Float): BatchBuilder {
            val cx = (x / propChunkSpan).toInt().coerceIn(0, propGrid - 1)
            val cz = (z / propChunkSpan).toInt().coerceIn(0, propGrid - 1)
            val idx = cz * propGrid + cx
            return builders[idx] ?: BatchBuilder().also { builders[idx] = it }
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
                b.emit(StaticBucket.CONCRETE, box, f.x + 8f, gy + f.tall * 0.35f, fcz, 8f, f.tall + 14f, 8f, 0f, cErangelTrim, 0.65f)
                b.emit(StaticBucket.CONCRETE, box, f.x + f.w - 8f, gy + f.tall * 0.35f, fcz, 8f, f.tall + 14f, 8f, 0f, cErangelTrim, 0.65f)
                b.emit(StaticBucket.METAL_RUST, box, f.x + 8f, gy + f.tall + 8f, fcz, 9.2f, 2.2f, 9.2f, 0f, cErangelRust, 0.72f)
                b.emit(StaticBucket.METAL_RUST, box, f.x + f.w - 8f, gy + f.tall + 8f, fcz, 9.2f, 2.2f, 9.2f, 0f, cErangelRust, 0.72f)
            } else {
                b.emit(StaticBucket.CONCRETE, box, fcx, gy + f.tall * 0.35f, f.y + 8f, 8f, f.tall + 14f, 8f, 0f, cErangelTrim, 0.65f)
                b.emit(StaticBucket.CONCRETE, box, fcx, gy + f.tall * 0.35f, f.y + f.h - 8f, 8f, f.tall + 14f, 8f, 0f, cErangelTrim, 0.65f)
                b.emit(StaticBucket.METAL_RUST, box, fcx, gy + f.tall + 8f, f.y + 8f, 9.2f, 2.2f, 9.2f, 0f, cErangelRust, 0.72f)
                b.emit(StaticBucket.METAL_RUST, box, fcx, gy + f.tall + 8f, f.y + f.h - 8f, 9.2f, 2.2f, 9.2f, 0f, cErangelRust, 0.72f)
            }
        }
        for (r in engine.rocks) {
            val b = cellFor(r.x, r.y)
            val gy = r.baseY
            b.emit(StaticBucket.SHADOW, shadowDisc, r.x, gy + 0.55f, r.y, r.r * 1.18f, 1f, r.r * 1.18f, 0f, cShadow, 0f)
        }
        val tmpCol = FloatArray(3)
        fun vary(base: FloatArray, seed: Float, spread: Float): FloatArray {
            val s1 = sin(seed * 12.9898f)
            val s2 = cos(seed * 7.233f)
            tmpCol[0] = (base[0] + s1 * spread).coerceIn(0.05f, 1f)
            tmpCol[1] = (base[1] + s2 * spread * 0.85f).coerceIn(0.05f, 1f)
            tmpCol[2] = (base[2] - s1 * spread * 0.4f).coerceIn(0.05f, 1f)
            return tmpCol
        }
        for (tr in engine.trees) {
            val b = cellFor(tr.x, tr.y)
            val gy = tr.baseY
            val ang = tr.leanAng
            val ca = cos(ang); val sa = sin(ang)
            val hs = tr.heightScale
            val r = tr.r
            val bendTop = tr.lean * r * 1.45f
            val tipX = tr.x + ca * bendTop
            val tipZ = tr.y - sa * bendTop
            val seed = tr.x * 0.017f + tr.y * 0.023f

            b.emit(StaticBucket.SHADOW, shadowDisc, tr.x, gy + 0.6f, tr.y, r * (if (tr.kind == 2) 0.72f else 1.28f), 1f, r * (if (tr.kind == 2) 0.72f else 1.28f), 0f, cShadow, 0f)
            when (tr.kind) {
                1 -> {
                    // Tall pine: bowed bark trunk + 5 drooping scalloped evergreen bough tiers + understory fern ring
                    val trH = r * 2.65f * hs + 10f
                    b.emit(StaticBucket.WOOD, trunk, tr.x, gy - 10f, tr.y, r * 0.23f, trH, r * 0.23f, ang, vary(cTrunk, seed, 0.04f), 0.86f)
                    val crownBase = gy + r * 0.78f * hs
                    val crownSpan = r * 2.95f * hs
                    b.emit(StaticBucket.FOLIAGE, pineBough, tr.x + ca * bendTop * 0.28f, crownBase, tr.y - sa * bendTop * 0.28f, r * 1.56f, crownSpan * 0.48f, r * 1.56f, ang, vary(cPine1, seed + 1f, 0.035f), 0.78f)
                    b.emit(StaticBucket.FOLIAGE, pineBough, tr.x + ca * bendTop * 0.46f, crownBase + crownSpan * 0.24f, tr.y - sa * bendTop * 0.46f, r * 1.32f, crownSpan * 0.44f, r * 1.32f, ang + 0.56f, vary(cPine1, seed + 2f, 0.04f), 0.78f)
                    b.emit(StaticBucket.FOLIAGE, pineBough, tr.x + ca * bendTop * 0.65f, crownBase + crownSpan * 0.47f, tr.y - sa * bendTop * 0.65f, r * 1.06f, crownSpan * 0.40f, r * 1.06f, ang + 1.24f, vary(cPine2, seed + 3f, 0.045f), 0.76f)
                    b.emit(StaticBucket.FOLIAGE, pineBough, tr.x + ca * bendTop * 0.82f, crownBase + crownSpan * 0.69f, tr.y - sa * bendTop * 0.82f, r * 0.78f, crownSpan * 0.36f, r * 0.78f, ang + 1.98f, vary(cPine2, seed + 4f, 0.045f), 0.74f)
                    b.emit(StaticBucket.FOLIAGE, pineBough, tipX, crownBase + crownSpan * 0.88f, tipZ, r * 0.48f, crownSpan * 0.34f, r * 0.48f, ang + 2.75f, vary(cPineTop, seed + 5f, 0.05f), 0.72f)
                    b.emit(StaticBucket.FOLIAGE, fern, tr.x + ca * r * 0.35f, gy - 0.5f, tr.y - sa * r * 0.35f, r * 0.58f, r * 0.40f, r * 0.58f, ang + 0.8f, vary(cBushDark, seed + 6f, 0.04f), 0.68f)
                    b.emit(StaticBucket.FOLIAGE, fern, tr.x - ca * r * 0.30f, gy - 0.5f, tr.y + sa * r * 0.38f, r * 0.48f, r * 0.34f, r * 0.48f, ang + 3.4f, vary(cPine1, seed + 7f, 0.04f), 0.68f)
                }
                2 -> {
                    // Dead weathered gnarled tree: bare bent trunk + crooked forked dead limbs & snapped stubs
                    val trH = r * 2.45f * hs + 10f
                    b.emit(StaticBucket.WOOD, trunk, tr.x, gy - 10f, tr.y, r * 0.28f, trH, r * 0.28f, ang, vary(cTrunkDead, seed, 0.04f), 0.92f)
                    val forkY = gy + trH * 0.50f
                    val forkX = tr.x + ca * bendTop * 0.55f
                    val forkZ = tr.y - sa * bendTop * 0.55f
                    // Primary crooked limb branches
                    b.emit(StaticBucket.WOOD, branch, forkX, forkY, forkZ, r * 0.14f, r * 1.65f, r * 0.14f, ang + 0.5f, cTrunkDead, 0.90f, pitchZ = 0.64f)
                    b.emit(StaticBucket.WOOD, branch, forkX, forkY + r * 0.32f, forkZ, r * 0.12f, r * 1.38f, r * 0.12f, ang + 2.4f, cTrunkDead, 0.90f, pitchZ = -0.58f)
                    b.emit(StaticBucket.WOOD, branch, tipX, gy + trH * 0.72f, tipZ, r * 0.10f, r * 1.05f, r * 0.10f, ang + 1.4f, cTrunkDead, 0.90f, pitchZ = 0.72f)
                    b.emit(StaticBucket.WOOD, branch, forkX, forkY + r * 0.14f, forkZ, r * 0.09f, r * 0.85f, r * 0.09f, ang + 4.1f, cTrunkDead, 0.90f, pitchZ = -0.78f)
                }
                else -> {
                    // Broadleaf oak (0) or warm olive/autumn birch (3): bent trunk + forked branches + layered foliage crown
                    val isBirch = tr.kind == 3
                    val trunkCol = if (isBirch) cTrunkBirch else cTrunk
                    val lowCol = if (isBirch) cBushOlive else cOakDark
                    val midCol = if (isBirch) cAutumn1 else cOak
                    val topCol = if (isBirch) cAutumn2 else cOakSun
                    val trH = r * (if (isBirch) 2.25f else 1.88f) * hs + 10f
                    b.emit(StaticBucket.WOOD, trunk, tr.x, gy - 10f, tr.y, r * (if (isBirch) 0.22f else 0.30f), trH, r * (if (isBirch) 0.22f else 0.30f), ang, vary(trunkCol, seed, 0.035f), 0.88f)
                    val forkY = gy + trH * 0.56f
                    val midX = tr.x + ca * bendTop * 0.65f
                    val midZ = tr.y - sa * bendTop * 0.65f
                    // Forked angled branches reaching into canopy clusters
                    b.emit(StaticBucket.WOOD, branch, midX, forkY, midZ, r * 0.13f, r * 1.15f, r * 0.13f, ang + 0.4f, trunkCol, 0.85f, pitchZ = 0.58f)
                    b.emit(StaticBucket.WOOD, branch, midX, forkY + r * 0.15f, midZ, r * 0.12f, r * 1.05f, r * 0.12f, ang + 2.8f, trunkCol, 0.85f, pitchZ = -0.52f)
                    // Layered asymmetric leaf clusters (darker shaded base, rich mid, warm sunlit top) + understory ferns
                    val cY = gy + trH * 0.86f
                    b.emit(StaticBucket.FOLIAGE, canopy, midX, cY - r * 0.24f, midZ, r * 2.28f, r * 1.14f, r * 2.18f, ang, vary(lowCol, seed + 1f, 0.045f), 0.80f)
                    b.emit(StaticBucket.FOLIAGE, canopy, tipX + ca * r * 0.72f, cY + r * 0.14f, tipZ - sa * r * 0.58f, r * 1.78f, r * 1.18f, r * 1.72f, ang + 0.9f, vary(midCol, seed + 2f, 0.055f), 0.80f)
                    b.emit(StaticBucket.FOLIAGE, canopy, tipX - ca * r * 0.68f, cY + r * 0.26f, tipZ + sa * r * 0.60f, r * 1.70f, r * 1.12f, r * 1.74f, ang + 2.2f, vary(midCol, seed + 3f, 0.055f), 0.80f)
                    b.emit(StaticBucket.FOLIAGE, canopy, tipX - sa * r * 0.62f, cY + r * 0.08f, tipZ - ca * r * 0.54f, r * 1.56f, r * 1.06f, r * 1.60f, ang + 3.4f, vary(lowCol, seed + 4f, 0.045f), 0.78f)
                    b.emit(StaticBucket.FOLIAGE, canopy, tipX + sa * r * 0.26f, cY + r * 0.76f, tipZ + ca * r * 0.20f, r * 1.68f, r * 1.24f, r * 1.64f, ang + 1.5f, vary(topCol, seed + 5f, 0.06f), 0.76f)
                    b.emit(StaticBucket.FOLIAGE, canopy, tipX + ca * r * 0.18f, cY + r * 0.92f, tipZ + sa * r * 0.34f, r * 1.16f, r * 0.84f, r * 1.18f, ang + 4.1f, vary(topCol, seed + 6f, 0.06f), 0.74f)
                    b.emit(StaticBucket.FOLIAGE, fern, tr.x + ca * r * 0.34f, gy - 0.5f, tr.y + sa * r * 0.28f, r * 0.54f, r * 0.38f, r * 0.54f, ang + 0.5f, vary(lowCol, seed + 7f, 0.045f), 0.68f)
                    b.emit(StaticBucket.FOLIAGE, fern, tr.x - ca * r * 0.36f, gy - 0.5f, tr.y - sa * r * 0.26f, r * 0.46f, r * 0.32f, r * 0.46f, ang + 2.9f, vary(midCol, seed + 8f, 0.045f), 0.68f)
                }
            }
        }
        for (bi in engine.bushes.indices) {
            val bsh = engine.bushes[bi]
            val cell = cellFor(bsh.x, bsh.y)
            val ang = bsh.x * 0.05f + bsh.y * 0.03f
            val ca = cos(ang); val sa = sin(ang)
            val r = bsh.r
            val gy = bsh.baseY
            val bSeed = bsh.x * 0.021f + bsh.y * 0.019f
            cell.emit(StaticBucket.SHADOW, shadowDisc, bsh.x, gy + 0.5f, bsh.y, r * 1.42f, 1f, r * 1.42f, 0f, cShadow, 0f)
            // Layered asymmetric shrub body + feathered fern collar (no boxy cube flowers)
            val topCol = when (bi % 4) {
                0 -> cPine2
                1 -> cOak
                2 -> cBushOlive
                else -> cOakSun
            }
            cell.emit(
                StaticBucket.FOLIAGE, canopy,
                bsh.x, gy + r * 0.28f, bsh.y,
                r * 2.52f, r * 1.24f, r * 2.42f, ang, vary(cBushDark, bSeed, 0.04f), 0.74f,
            )
            cell.emit(
                StaticBucket.FOLIAGE, canopy,
                bsh.x + ca * r * 0.44f, gy + r * 0.66f, bsh.y + sa * r * 0.42f,
                r * 1.88f, r * 1.16f, r * 1.80f, ang + 1.1f, vary(topCol, bSeed + 1f, 0.05f), 0.76f,
            )
            cell.emit(
                StaticBucket.FOLIAGE, canopy,
                bsh.x - ca * r * 0.40f, gy + r * 0.46f, bsh.y - sa * r * 0.34f,
                r * 1.58f, r * 0.96f, r * 1.62f, ang + 2.3f, vary(cPine1, bSeed + 2f, 0.045f), 0.70f,
            )
            cell.emit(
                StaticBucket.FOLIAGE, fern,
                bsh.x, gy - 0.5f, bsh.y,
                r * 1.38f, r * 0.92f, r * 1.38f, ang + 0.4f, vary(topCol, bSeed + 3f, 0.05f), 0.68f,
            )
            // Organic small blossom sprays on selected wild shrubs (angled thin petals, not cubes)
            if (bi % 4 == 0) {
                val fCol = if (bi % 8 == 0) cBushFlower else floatArrayOf(0.96f, 0.92f, 0.86f)
                cell.emit(
                    StaticBucket.STUCCO, canopy,
                    bsh.x + ca * r * 0.56f, gy + r * 0.94f, bsh.y + sa * r * 0.48f,
                    2.6f, 1.5f, 2.6f, ang, fCol, 0.10f,
                )
                cell.emit(
                    StaticBucket.STUCCO, canopy,
                    bsh.x - ca * r * 0.34f, gy + r * 0.80f, bsh.y + sa * r * 0.52f,
                    2.2f, 1.3f, 2.2f, ang + 1.1f, fCol, 0.10f,
                )
                cell.emit(
                    StaticBucket.STUCCO, canopy,
                    bsh.x + sa * r * 0.22f, gy + r * 1.02f, bsh.y - ca * r * 0.38f,
                    1.9f, 1.2f, 1.9f, ang + 2.4f, fCol, 0.10f,
                )
            }
        }

        // Scatter crates, oil barrels, wrecked cars, and highway electric utility poles
        StaticPropsEmitter.emitAmbientProps(engine, ::cellFor, box, cyl)

        val propChunks = arrayOfNulls<StaticMeshSet>(propGrid * propGrid)
        for (ci in builders.indices) {
            val cb = builders[ci]
            if (cb != null && !cb.isEmpty()) {
                propChunks[ci] = cb.upload(vboCollector)
            }
            builders[ci] = null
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
        securityBars: Boolean = false,
    ) {
        if (alongX) {
            b.emit(StaticBucket.IRON_GLASS, box, cx, cy, cz + outDir * 0.8f, width, height, 1.4f, 0f, cErangelGlass, 0f)
            b.emit(StaticBucket.WOOD, box, cx, cy + height * 0.5f, cz + outDir * 1.4f, width + 3.8f, 2.5f, 2.6f, 0f, cErangelIron, 0.28f)
            b.emit(StaticBucket.WOOD, box, cx, cy - height * 0.5f, cz + outDir * 1.4f, width + 3.8f, 2.5f, 2.6f, 0f, cErangelIron, 0.28f)
            b.emit(StaticBucket.WOOD, box, cx - width * 0.5f, cy, cz + outDir * 1.4f, 2.5f, height + 2.5f, 2.6f, 0f, cErangelIron, 0.28f)
            b.emit(StaticBucket.WOOD, box, cx + width * 0.5f, cy, cz + outDir * 1.4f, 2.5f, height + 2.5f, 2.6f, 0f, cErangelIron, 0.28f)
            b.emit(StaticBucket.METAL_RUST, box, cx, cy, cz + outDir * 1.7f, 1.6f, height, 1.4f, 0f, cErangelIron, 0.25f)
            b.emit(StaticBucket.METAL_RUST, box, cx, cy, cz + outDir * 1.7f, width, 1.5f, 1.4f, 0f, cErangelIron, 0.25f)
            if (securityBars) {
                for (bxOff in floatArrayOf(-0.30f, 0.30f)) {
                    b.emit(StaticBucket.IRON_GLASS, box, cx + width * bxOff, cy, cz + outDir * 2.5f, 1.2f, height, 1.2f, 0f, cErangelRust, 0.35f)
                }
            }
            b.emit(StaticBucket.CONCRETE, box, cx, cy - height * 0.5f - 2.0f, cz + outDir * 3.2f, width + 8f, 3.4f, 6.0f, 0f, cErangelTrim, 0.68f)
            b.emit(StaticBucket.CONCRETE, box, cx, cy + height * 0.5f + 2.0f, cz + outDir * 2.4f, width + 7f, 2.8f, 4.2f, 0f, cErangelTrim, 0.68f)
            // Vertical rain drip stain streak under window sill
            b.emit(StaticBucket.STUCCO, box, cx, cy - height * 0.5f - 10.5f, cz + outDir * 0.45f, width * 0.88f, 14f, 0.5f, 0f, cStainDark, 0.55f)
        } else {
            b.emit(StaticBucket.IRON_GLASS, box, cx + outDir * 0.8f, cy, cz, 1.4f, height, width, 0f, cErangelGlass, 0f)
            b.emit(StaticBucket.WOOD, box, cx + outDir * 1.4f, cy + height * 0.5f, cz, 2.6f, 2.5f, width + 3.8f, 0f, cErangelIron, 0.28f)
            b.emit(StaticBucket.WOOD, box, cx + outDir * 1.4f, cy - height * 0.5f, cz, 2.6f, 2.5f, width + 3.8f, 0f, cErangelIron, 0.28f)
            b.emit(StaticBucket.WOOD, box, cx + outDir * 1.4f, cy, cz - width * 0.5f, 2.6f, height + 2.5f, 2.5f, 0f, cErangelIron, 0.28f)
            b.emit(StaticBucket.WOOD, box, cx + outDir * 1.4f, cy, cz + width * 0.5f, 2.6f, height + 2.5f, 2.5f, 0f, cErangelIron, 0.28f)
            b.emit(StaticBucket.METAL_RUST, box, cx + outDir * 1.7f, cy, cz, 1.4f, height, 1.6f, 0f, cErangelIron, 0.25f)
            b.emit(StaticBucket.METAL_RUST, box, cx + outDir * 1.7f, cy, cz, 1.4f, 1.5f, width, 0f, cErangelIron, 0.25f)
            if (securityBars) {
                for (bzOff in floatArrayOf(-0.30f, 0.30f)) {
                    b.emit(StaticBucket.IRON_GLASS, box, cx + outDir * 2.5f, cy, cz + width * bzOff, 1.2f, height, 1.2f, 0f, cErangelRust, 0.35f)
                }
            }
            b.emit(StaticBucket.CONCRETE, box, cx + outDir * 3.2f, cy - height * 0.5f - 2.0f, cz, 6.0f, 3.4f, width + 8f, 0f, cErangelTrim, 0.68f)
            b.emit(StaticBucket.CONCRETE, box, cx + outDir * 2.4f, cy + height * 0.5f + 2.0f, cz, 4.2f, 2.8f, width + 7f, 0f, cErangelTrim, 0.68f)
            b.emit(StaticBucket.STUCCO, box, cx + outDir * 0.45f, cy - height * 0.5f - 10.5f, cz, 0.5f, 14f, width * 0.88f, 0f, cStainDark, 0.55f)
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
        val doorH = GameConst.DOOR_HEIGHT
        val winSill = GameConst.WINDOW_SILL
        val winH = GameConst.WINDOW_HEIGHT
        val stairWellW = 74f
        val roofW = h.w - stairWellW
        val roofCx = h.x + (h.w - stairWellW) * 0.5f

        // 1. Poured concrete plinth & doorstep
        val retTop = by + 1.2f
        val retBot = min(by - 24f, h.minGroundY - 24f)
        val retH = retTop - retBot
        low.emit(StaticBucket.CONCRETE, box, mx, (retTop + retBot) * 0.5f, my, h.w + 10f, retH, h.h + 10f, 0f, cErangelRoofDark, 0.72f)
        low.emit(StaticBucket.CONCRETE, box, h.x + lw * 0.5f, by + 2.6f, h.y + wt * 0.5f - 2.2f, lw + 4f, 5.2f, wt + 4.4f, 0f, cErangelRoofDark, 0.70f)
        low.emit(StaticBucket.CONCRETE, box, mx + h.doorW * 0.5f + rw * 0.5f, by + 2.6f, h.y + wt * 0.5f - 2.2f, rw + 4f, 5.2f, wt + 4.4f, 0f, cErangelRoofDark, 0.70f)
        low.emit(StaticBucket.CONCRETE, box, mx, by + 2.6f, h.y + h.h - wt * 0.5f + 2.2f, h.w + 8f, 5.2f, wt + 4.4f, 0f, cErangelRoofDark, 0.70f)
        low.emit(StaticBucket.CONCRETE, box, h.x + wt * 0.5f - 2.2f, by + 2.6f, my, wt + 4.4f, 5.2f, h.h + 8f, 0f, cErangelRoofDark, 0.70f)
        low.emit(StaticBucket.CONCRETE, box, h.x + h.w - wt * 0.5f + 2.2f, by + 2.6f, my, wt + 4.4f, 5.2f, h.h + 8f, 0f, cErangelRoofDark, 0.70f)

        val stepBot = min(by - 12f, h.stepGroundY - 10f)
        val step1H = (by + 4.4f) - stepBot
        val step2H = (by + 2.0f) - stepBot
        low.emit(StaticBucket.CONCRETE, box, mx, stepBot + step1H * 0.5f, h.y - 10f, h.doorW + 18f, step1H, 20f, 0f, cErangelRoofDark, 0.68f)
        low.emit(StaticBucket.CONCRETE, box, mx, stepBot + step2H * 0.5f, h.y - 22f, h.doorW + 24f, step2H, 8f, 0f, cErangelTrim, 0.62f)

        // 2. Ground floor chipped/stained stucco walls (only real front doorway has an opening)
        low.emit(StaticBucket.STUCCO, box, h.x + lw * 0.5f, by + fh * 0.5f, h.y + wt * 0.5f, lw, fh, wt, 0f, wallCol, 0.72f)
        low.emit(StaticBucket.STUCCO, box, mx + h.doorW * 0.5f + rw * 0.5f, by + fh * 0.5f, h.y + wt * 0.5f, rw, fh, wt, 0f, wallCol, 0.72f)
        low.emit(StaticBucket.STUCCO, box, mx, by + fh * 0.5f, h.y + h.h - wt * 0.5f, h.w, fh, wt, 0f, wallCol, 0.72f)
        low.emit(StaticBucket.STUCCO, box, h.x + wt * 0.5f, by + fh * 0.5f, my, wt, fh, h.h, 0f, wallCol, 0.72f)
        low.emit(StaticBucket.STUCCO, box, h.x + h.w - wt * 0.5f, by + fh * 0.5f, my, wt, fh, h.h, 0f, wallCol, 0.72f)

        val lintelH = (fh - doorH).coerceAtLeast(4f)
        low.emit(StaticBucket.STUCCO, box, mx, by + doorH + lintelH * 0.5f, h.y + wt * 0.5f, h.doorW, lintelH, wt, 0f, wallCol, 0.72f)

        // Weathered brick lower wainscot course + damp stain skirt
        val brickH = 22f
        val brickY = by + 5.2f + brickH * 0.5f
        low.emit(StaticBucket.BRICK, box, h.x + lw * 0.5f, brickY, h.y - 0.65f, lw, brickH, 1.3f, 0f, cBrickBase, 0.82f)
        low.emit(StaticBucket.BRICK, box, mx + h.doorW * 0.5f + rw * 0.5f, brickY, h.y - 0.65f, rw, brickH, 1.3f, 0f, cBrickBase, 0.82f)
        low.emit(StaticBucket.BRICK, box, mx, brickY, h.y + h.h + 0.65f, h.w, brickH, 1.3f, 0f, cBrickBase, 0.82f)
        low.emit(StaticBucket.BRICK, box, h.x - 0.65f, brickY, my, 1.3f, brickH, h.h, 0f, cBrickBase, 0.82f)
        low.emit(StaticBucket.BRICK, box, h.x + h.w + 0.65f, brickY, my, 1.3f, brickH, h.h, 0f, cBrickBase, 0.82f)

        // Exposed chipped-plaster brick patch accents
        low.emit(StaticBucket.BRICK, box, mx - h.w * 0.14f, by + fh * 0.70f, h.y + h.h + 0.5f, 26f, 16f, 0.9f, 0f, cBrickDark, 0.85f)
        low.emit(StaticBucket.BRICK, box, h.x - 0.5f, by + fh * 0.38f, my + h.h * 0.09f, 0.9f, 18f, 24f, 0f, cBrickDark, 0.85f)

        // Damp lower weathering skirts
        low.emit(StaticBucket.STUCCO, box, h.x + lw * 0.5f, by + 9.0f, h.y - 1.1f, lw, 8f, 1.1f, 0f, cErangelWeather, 0.66f)
        low.emit(StaticBucket.STUCCO, box, mx + h.doorW * 0.5f + rw * 0.5f, by + 9.0f, h.y - 1.1f, rw, 8f, 1.1f, 0f, cErangelWeather, 0.66f)
        low.emit(StaticBucket.STUCCO, box, mx, by + 9.0f, h.y + h.h + 1.1f, h.w, 8f, 1.1f, 0f, cErangelWeather, 0.66f)
        low.emit(StaticBucket.STUCCO, box, h.x - 1.1f, by + 9.0f, my, 1.1f, 8f, h.h, 0f, cErangelWeather, 0.66f)
        low.emit(StaticBucket.STUCCO, box, h.x + h.w + 1.1f, by + 9.0f, my, 1.1f, 8f, h.h, 0f, cErangelWeather, 0.66f)

        // 3. Front door frame (2.2 x 1.2 m), ajar weathered wood door panel & corrugated rusted awning
        low.emit(StaticBucket.WOOD, box, mx - h.doorW * 0.5f - 2.0f, by + doorH * 0.5f, h.y + wt * 0.5f, 4.0f, doorH, wt + 5f, 0f, cWood, 0.45f)
        low.emit(StaticBucket.WOOD, box, mx + h.doorW * 0.5f + 2.0f, by + doorH * 0.5f, h.y + wt * 0.5f, 4.0f, doorH, wt + 5f, 0f, cWood, 0.45f)
        low.emit(StaticBucket.WOOD, box, mx, by + doorH + 2.5f, h.y + wt * 0.5f, h.doorW + 10f, 5.0f, wt + 6f, 0f, cWood, 0.45f)
        // Ajar door slab pushed against inside jamb (keeps doorway fully open for players)
        val leafLen = (h.doorW * 0.90f).coerceAtLeast(22f)
        low.emit(StaticBucket.WOOD, box, mx - h.doorW * 0.46f, by + doorH * 0.48f, h.y + wt + leafLen * 0.5f, 2.8f, doorH * 0.94f, leafLen, 0.22f, cDoorWood, 0.62f)

        val awnW = h.doorW + 26f
        low.emit(StaticBucket.METAL_RUST, box, mx, by + doorH + 10f, h.y - 13f, awnW, 2.4f, 28f, 0f, cErangelRust, 0.88f, pitchZ = 0f)
        low.emit(StaticBucket.METAL_RUST, box, mx, by + doorH + 7.5f, h.y - 26f, awnW + 2f, 3.2f, 2.4f, 0f, cErangelIron, 0.45f)
        for (side in erangelSides) {
            val brX = mx + side * (h.doorW * 0.5f + 8f)
            low.emit(StaticBucket.IRON_GLASS, box, brX, by + doorH + 4f, h.y - 12f, 2.2f, 2.2f, 24f, 0f, cErangelIron, 0.25f)
            low.emit(StaticBucket.IRON_GLASS, box, brX, by + doorH - 1f, h.y - 4f, 2.2f, 10f, 2.2f, 0f, cErangelIron, 0.25f)
        }

        // 4. Ground floor windows (1.0 m sill, 1.2 m tall) with security bars & rain stains
        val gfWinY = by + winSill + winH * 0.5f
        if (lw > 52f) emitErangelWindow(low, box, h.x + lw * 0.5f, gfWinY, h.y - 0.5f, 32f, winH, true, -1f, securityBars = true)
        if (rw > 52f) emitErangelWindow(low, box, mx + h.doorW * 0.5f + rw * 0.5f, gfWinY, h.y - 0.5f, 32f, winH, true, -1f, securityBars = true)
        emitErangelWindow(low, box, mx - h.w * 0.24f, gfWinY, h.y + h.h + 0.5f, 36f, winH, true, 1f, securityBars = true)
        emitErangelWindow(low, box, mx + h.w * 0.24f, gfWinY, h.y + h.h + 0.5f, 36f, winH, true, 1f, securityBars = true)
        emitErangelWindow(low, box, h.x - 0.5f, gfWinY, my - h.h * 0.23f, 34f, winH, false, -1f, securityBars = true)
        emitErangelWindow(low, box, h.x - 0.5f, gfWinY, my + h.h * 0.23f, 34f, winH, false, -1f, securityBars = true)
        emitErangelWindow(low, box, h.x + h.w + 0.5f, gfWinY, my - h.h * 0.23f, 32f, winH, false, 1f, securityBars = true)
        emitErangelWindow(low, box, h.x + h.w + 0.5f, gfWinY, my + h.h * 0.23f, 32f, winH, false, 1f, securityBars = true)

        // Pillars & stairs
        for (pl in h.pillars) {
            low.emit(StaticBucket.CONCRETE, box, pl.x + pl.w * 0.5f, by + fh * 0.47f, pl.y + pl.h * 0.5f, pl.w, fh * 0.94f, pl.h, 0f, cErangelTrim, 0.65f)
        }
        val stepLen = (h.stairY2 - h.stairY1) / 11f
        for (s in 0 until 11) {
            val sy = h.stairY1 + (s + 0.5f) * stepLen
            val sh = (s + 1) / 11f * fh
            low.emit(StaticBucket.WOOD, box, h.stairX, by + sh * 0.5f, sy, 52f, sh, stepLen + 1f, 0f, cStair, 0.55f)
        }
        low.emit(StaticBucket.CONCRETE, box, h.stairX, by + fh - 1.5f, h.stairY2 + h.landingLen * 0.5f, 58f, 4f, h.landingLen, 0f, cErangelRoof, 0.62f)

        // 5. Lower corner concrete pilasters (0..fh)
        low.emit(StaticBucket.CONCRETE, box, h.x + 2f, by + fh * 0.5f, h.y + 2f, 14f, fh, 14f, 0f, cErangelTrim, 0.68f)
        low.emit(StaticBucket.CONCRETE, box, h.x + h.w - 2f, by + fh * 0.5f, h.y + 2f, 14f, fh, 14f, 0f, cErangelTrim, 0.68f)
        low.emit(StaticBucket.CONCRETE, box, h.x + 2f, by + fh * 0.5f, h.y + h.h - 2f, 14f, fh, 14f, 0f, cErangelTrim, 0.68f)
        low.emit(StaticBucket.CONCRETE, box, h.x + h.w - 2f, by + fh * 0.5f, h.y + h.h - 2f, 14f, fh, 14f, 0f, cErangelTrim, 0.68f)

        // 6. Vertical rusted rainwater drainpipe on back-west corner + lower splash block
        val dpX = h.x - 3.6f
        val dpZ = h.y + h.h - 10f
        low.emit(StaticBucket.METAL_RUST, cyl, dpX, by + 2f, dpZ, 2.4f, fh, 2.4f, 0f, cErangelRust, 0.78f)
        low.emit(StaticBucket.CONCRETE, box, dpX - 2f, by + 2f, dpZ, 12f, 3.6f, 10f, 0f, cErangelRoofDark, 0.72f)
        low.emit(StaticBucket.IRON_GLASS, box, dpX + 1.5f, by + fh * 0.35f, dpZ, 4.2f, 2.2f, 5.2f, 0f, cErangelIron, 0.30f)
        low.emit(StaticBucket.IRON_GLASS, box, dpX + 1.5f, by + fh * 0.75f, dpZ, 4.2f, 2.2f, 5.2f, 0f, cErangelIron, 0.30f)

        // Upper floor: pilasters, cornice, floor slab (open over stairwell), all 4 solid walls & 1.0m sill windows
        val upPilH = rh - fh
        up.emit(StaticBucket.CONCRETE, box, h.x + 2f, by + fh + upPilH * 0.5f, h.y + 2f, 14f, upPilH, 14f, 0f, cErangelTrim, 0.68f)
        up.emit(StaticBucket.CONCRETE, box, h.x + h.w - 2f, by + fh + upPilH * 0.5f, h.y + 2f, 14f, upPilH, 14f, 0f, cErangelTrim, 0.68f)
        up.emit(StaticBucket.CONCRETE, box, h.x + 2f, by + fh + upPilH * 0.5f, h.y + h.h - 2f, 14f, upPilH, 14f, 0f, cErangelTrim, 0.68f)
        up.emit(StaticBucket.CONCRETE, box, h.x + h.w - 2f, by + fh + upPilH * 0.5f, h.y + h.h - 2f, 14f, upPilH, 14f, 0f, cErangelTrim, 0.68f)

        // Exterior mid-floor cornice trim & interior floor slab leaving stairwell opening clear
        up.emit(StaticBucket.CONCRETE, box, mx, by + fh - 0.2f, h.y - 2f, h.w + 12f, 6.0f, 8f, 0f, cErangelTrim, 0.66f)
        up.emit(StaticBucket.CONCRETE, box, mx, by + fh - 0.2f, h.y + h.h + 2f, h.w + 12f, 6.0f, 8f, 0f, cErangelTrim, 0.66f)
        up.emit(StaticBucket.CONCRETE, box, h.x - 2f, by + fh - 0.2f, my, 8f, 6.0f, h.h + 12f, 0f, cErangelTrim, 0.66f)
        up.emit(StaticBucket.CONCRETE, box, h.x + h.w + 2f, by + fh - 0.2f, my, 8f, 6.0f, h.h + 12f, 0f, cErangelTrim, 0.66f)
        up.emit(StaticBucket.CONCRETE, box, roofCx, by + fh - 1.5f, my, roofW, 3.6f, h.h + 4f, 0f, cErangelRoof, 0.66f)
        val frontEntrySlabLen = (h.stairY1 - h.y).coerceAtLeast(12f)
        up.emit(StaticBucket.CONCRETE, box, h.x + h.w - stairWellW * 0.5f, by + fh - 1.5f, h.y + frontEntrySlabLen * 0.5f, stairWellW, 3.6f, frontEntrySlabLen, 0f, cErangelRoof, 0.66f)

        // All 4 upper-floor exterior walls solid
        up.emit(StaticBucket.STUCCO, box, mx, by + fh + fh * 0.5f, h.y + wt * 0.5f, h.w, fh, wt, 0f, wallCol, 0.72f)
        up.emit(StaticBucket.STUCCO, box, mx, by + fh + fh * 0.5f, h.y + h.h - wt * 0.5f, h.w, fh, wt, 0f, wallCol, 0.72f)
        up.emit(StaticBucket.STUCCO, box, h.x + wt * 0.5f, by + fh + fh * 0.5f, my, wt, fh, h.h, 0f, wallCol, 0.72f)
        up.emit(StaticBucket.STUCCO, box, h.x + h.w - wt * 0.5f, by + fh + fh * 0.5f, my, wt, fh, h.h, 0f, wallCol, 0.72f)
        // Upper chipped-brick accent patch
        up.emit(StaticBucket.BRICK, box, h.x - 0.5f, by + fh + fh * 0.26f, my - h.h * 0.04f, 0.9f, 15f, 22f, 0f, cBrickDark, 0.85f)

        val ufWinY = by + fh + winSill + winH * 0.5f
        emitErangelWindow(up, box, mx - h.w * 0.24f, ufWinY, h.y - 0.5f, 34f, winH, true, -1f)
        emitErangelWindow(up, box, mx + h.w * 0.24f, ufWinY, h.y - 0.5f, 34f, winH, true, -1f)
        emitErangelWindow(up, box, mx - h.w * 0.24f, ufWinY, h.y + h.h + 0.5f, 36f, winH, true, 1f)
        emitErangelWindow(up, box, mx + h.w * 0.24f, ufWinY, h.y + h.h + 0.5f, 36f, winH, true, 1f)
        emitErangelWindow(up, box, h.x - 0.5f, ufWinY, my - h.h * 0.23f, 34f, winH, false, -1f)
        emitErangelWindow(up, box, h.x - 0.5f, ufWinY, my + h.h * 0.23f, 34f, winH, false, -1f)
        emitErangelWindow(up, box, h.x + h.w + 0.5f, ufWinY, my - h.h * 0.23f, 32f, winH, false, 1f)
        emitErangelWindow(up, box, h.x + h.w + 0.5f, ufWinY, my + h.h * 0.23f, 32f, winH, false, 1f)

        // Projecting upper-floor balcony with concrete corbel brackets & rusted iron railing
        val balSide = if (houseIndex % 2 == 0) -1f else 1f
        val balW = 86f
        val balD = 20f
        val balCx = mx + balSide * h.w * 0.20f
        val balCz = h.y + h.h + balD * 0.5f
        val balFloorY = by + fh + 0.5f
        up.emit(StaticBucket.CONCRETE, box, balCx, balFloorY, balCz, balW, 4.6f, balD, 0f, cErangelTrim, 0.72f)
        for (bs in erangelSides) {
            up.emit(StaticBucket.CONCRETE, box, balCx + bs * (balW * 0.36f), balFloorY - 5.5f, h.y + h.h + 7f, 5.2f, 8.5f, 14f, 0f, cErangelRoofDark, 0.70f)
        }
        // Balcony rusted tubular railing & balusters
        val railTopY = balFloorY + 26f
        val railOutZ = h.y + h.h + balD - 1.4f
        up.emit(StaticBucket.METAL_RUST, box, balCx, railTopY, railOutZ, balW, 2.4f, 2.4f, 0f, cErangelRust, 0.78f)
        up.emit(StaticBucket.METAL_RUST, box, balCx - balW * 0.5f + 1.2f, railTopY, balCz, 2.4f, 2.4f, balD, 0f, cErangelRust, 0.78f)
        up.emit(StaticBucket.METAL_RUST, box, balCx + balW * 0.5f - 1.2f, railTopY, balCz, 2.4f, 2.4f, balD, 0f, cErangelRust, 0.78f)
        for (bi in -3..3) {
            up.emit(StaticBucket.IRON_GLASS, box, balCx + bi * (balW * 0.145f), balFloorY + 13.5f, railOutZ, 1.8f, 24f, 1.8f, 0f, cErangelIron, 0.35f)
        }
        up.emit(StaticBucket.IRON_GLASS, box, balCx - balW * 0.5f + 1.2f, balFloorY + 13.5f, h.y + h.h + balD * 0.5f, 1.8f, 24f, 1.8f, 0f, cErangelIron, 0.35f)
        up.emit(StaticBucket.IRON_GLASS, box, balCx + balW * 0.5f - 1.2f, balFloorY + 13.5f, h.y + h.h + balD * 0.5f, 1.8f, 24f, 1.8f, 0f, cErangelIron, 0.35f)

        // Upper drainpipe continuation + rooftop hopper & scupper spouts
        up.emit(StaticBucket.METAL_RUST, cyl, dpX, by + fh, dpZ, 2.4f, rh - fh + 4f, 2.4f, 0f, cErangelRust, 0.78f)
        up.emit(StaticBucket.IRON_GLASS, box, dpX + 1.5f, by + fh + fh * 0.55f, dpZ, 4.2f, 2.2f, 5.2f, 0f, cErangelIron, 0.30f)
        up.emit(StaticBucket.METAL_RUST, box, dpX - 2.2f, by + rh + 2f, dpZ, 7.2f, 4.0f, 4.2f, 0f, cErangelRust, 0.80f)

        // Exterior AC condenser box mounted on west upper wall with conduit pipe
        val acX = h.x - 6.8f
        val acY = by + fh + fh * 0.32f
        val acZ = my + h.h * 0.04f
        up.emit(StaticBucket.METAL_RUST, box, acX, acY, acZ, 12f, 16f, 22f, 0f, cAcBody, 0.45f)
        up.emit(StaticBucket.IRON_GLASS, box, acX - 6.1f, acY, acZ - 2.5f, 0.8f, 12f, 12f, 0f, cErangelIron, 0.25f)
        up.emit(StaticBucket.IRON_GLASS, box, acX + 4f, acY - 8.5f, acZ - 7f, 8f, 1.8f, 2.2f, 0f, cErangelIron, 0.30f)
        up.emit(StaticBucket.IRON_GLASS, box, acX + 4f, acY - 8.5f, acZ + 7f, 8f, 1.8f, 2.2f, 0f, cErangelIron, 0.30f)

        // Roof slab, parapet, concrete coping caps & rainwater scuppers
        up.emit(StaticBucket.CONCRETE, box, roofCx, by + rh - 1.5f, my, roofW, 4.8f, h.h + 10f, 0f, cErangelRoof, 0.72f)
        val parH = 17f
        val parY = by + rh + parH * 0.5f
        val capY = by + rh + parH + 1.6f
        up.emit(StaticBucket.STUCCO, box, roofCx, parY, h.y - 1f, roofW + 4f, parH, 7.5f, 0f, wallCol, 0.72f)
        up.emit(StaticBucket.STUCCO, box, roofCx, parY, h.y + h.h + 1f, roofW + 4f, parH, 7.5f, 0f, wallCol, 0.72f)
        up.emit(StaticBucket.STUCCO, box, h.x - 1f, parY, my, 7.5f, parH, h.h + 6f, 0f, wallCol, 0.72f)
        up.emit(StaticBucket.CONCRETE, box, roofCx, capY, h.y - 1f, roofW + 8f, 3.2f, 10.5f, 0f, cErangelRoofDark, 0.72f)
        up.emit(StaticBucket.CONCRETE, box, roofCx, capY, h.y + h.h + 1f, roofW + 8f, 3.2f, 10.5f, 0f, cErangelRoofDark, 0.72f)
        up.emit(StaticBucket.CONCRETE, box, h.x - 1f, capY, my, 10.5f, 3.2f, h.h + 10f, 0f, cErangelRoofDark, 0.72f)

        // Rooftop water tank + supply pipe down into slab
        val tkX = h.x + 42f
        val tkZ = h.y + h.h - 42f
        up.emit(StaticBucket.METAL_RUST, cyl, tkX, by + rh + 10f, tkZ, 14.5f, 28f, 14.5f, 0f, cErangelTank, 0.28f)
        up.emit(StaticBucket.CONCRETE, box, tkX, by + rh + 5f, tkZ, 36f, 10f, 36f, 0f, cErangelRoofDark, 0.70f)
        up.emit(StaticBucket.IRON_GLASS, cyl, tkX, by + rh + 24f, tkZ, 15.2f, 2.2f, 15.2f, 0f, cErangelIron, 0.20f)
        up.emit(StaticBucket.IRON_GLASS, cyl, tkX, by + rh + 38f, tkZ, 6.2f, 3.6f, 6.2f, 0f, cErangelTankCap, 0.25f)
        up.emit(StaticBucket.METAL_RUST, cyl, tkX + 14.5f, by + rh, tkZ, 1.8f, 16f, 1.8f, 0f, cErangelRust, 0.75f)
        up.emit(StaticBucket.METAL_RUST, box, tkX + 24f, by + rh + 2f, tkZ, 20f, 2.6f, 2.6f, 0f, cErangelRust, 0.75f)

        // Rooftop stair bulkhead hood with corrugated rusted metal lid
        val bhX = h.x + h.w - 42f
        val bhZ = h.y + h.h - 32f
        val bhH = 34f
        up.emit(StaticBucket.STUCCO, box, bhX, by + rh + bhH * 0.5f, h.y + h.h - 4f, 64f, bhH, 8f, 0f, wallCol, 0.72f)
        up.emit(StaticBucket.STUCCO, box, h.x + h.w - 4f, by + rh + bhH * 0.5f, bhZ, 8f, bhH, 60f, 0f, wallCol, 0.72f)
        up.emit(StaticBucket.STUCCO, box, h.x + h.w - 72f, by + rh + bhH * 0.5f, bhZ, 8f, bhH, 60f, 0f, wallCol, 0.72f)
        up.emit(StaticBucket.METAL_RUST, box, bhX, by + rh + bhH + 2.2f, bhZ - 4f, 76f, 3.4f, 70f, 0f, cErangelRust, 0.88f)
        up.emit(StaticBucket.CONCRETE, box, bhX, by + rh + bhH + 4.4f, bhZ - 2f, 70f, 2.0f, 62f, 0f, cErangelRoofDark, 0.68f)
    }

    private fun emitRuralHut(b: BatchBuilder, box: FloatArray, hut: Hut, hutIndex: Int) {
        val mx = hut.x + hut.w * 0.5f
        val my = hut.y + hut.h * 0.5f
        val by = hut.baseY
        val wt = hut.wallT
        val hh = hut.height
        val isWood = hut.style == 1
        val isBrick = hut.style == 2 || (hut.style == 0 && hutIndex % 2 == 1)
        val wallCol = when {
            isBrick -> cBrickBase
            isWood -> cHutWood
            else -> cHutWalls[hut.style % cHutWalls.size]
        }
        val wallBucket = when {
            isBrick -> StaticBucket.BRICK
            isWood -> StaticBucket.WOOD
            else -> StaticBucket.STUCCO
        }
        val wallTexMix = when {
            isBrick -> 0.86f
            isWood -> 0.78f
            else -> 0.72f
        }
        val roofCol = if (hutIndex % 2 == 0) cErangelRust else cHutRoofTin

        val padBot = min(by - 28f, hut.minGroundY - 24f)
        val padTop = by + 2.0f
        val padH = padTop - padBot
        b.emit(StaticBucket.CONCRETE, box, mx, (padTop + padBot) * 0.5f, my, hut.w + 22f, padH, hut.h + 22f, 0f, cHutPad, 0.72f)
        b.emit(StaticBucket.CONCRETE, box, mx, by + 1.1f, my, hut.w + 10f, 2.2f, hut.h + 10f, 0f, cErangelRoofDark, 0.70f)

        val stepBot = min(by - 10f, hut.stepGroundY - 10f)
        val stepH = (by + 3.2f) - stepBot
        b.emit(StaticBucket.CONCRETE, box, mx, stepBot + stepH * 0.5f, hut.y - 11f, hut.doorW + 14f, stepH, 12f, 0f, cErangelTrim, 0.65f)

        val lw = mx - hut.doorW * 0.5f - hut.x
        val rw = hut.x + hut.w - (mx + hut.doorW * 0.5f)
        val doorH = GameConst.DOOR_HEIGHT.coerceAtMost(hh - 6f)
        b.emit(wallBucket, box, hut.x + lw * 0.5f, by + hh * 0.5f, hut.y + wt * 0.5f, lw, hh, wt, 0f, wallCol, wallTexMix)
        b.emit(wallBucket, box, mx + hut.doorW * 0.5f + rw * 0.5f, by + hh * 0.5f, hut.y + wt * 0.5f, rw, hh, wt, 0f, wallCol, wallTexMix)
        b.emit(wallBucket, box, mx, by + doorH + (hh - doorH) * 0.5f, hut.y + wt * 0.5f, hut.doorW, hh - doorH, wt, 0f, wallCol, wallTexMix)

        b.emit(StaticBucket.WOOD, box, mx - hut.doorW * 0.5f - 1.5f, by + doorH * 0.5f, hut.y + wt * 0.5f, 3.2f, doorH, wt + 4f, 0f, cWood, 0.45f)
        b.emit(StaticBucket.WOOD, box, mx + hut.doorW * 0.5f + 1.5f, by + doorH * 0.5f, hut.y + wt * 0.5f, 3.2f, doorH, wt + 4f, 0f, cWood, 0.45f)
        b.emit(StaticBucket.WOOD, box, mx, by + doorH + 1.8f, hut.y + wt * 0.5f, hut.doorW + 7f, 3.6f, wt + 5f, 0f, cWood, 0.45f)
        // Propped-open weathered wooden door leaf flush along outer hinge
        val hutLeafW = (hut.doorW * 0.88f).coerceAtLeast(22f)
        b.emit(StaticBucket.WOOD, box, mx - hut.doorW * 0.46f, by + doorH * 0.48f, hut.y + wt + hutLeafW * 0.5f, 2.6f, doorH * 0.94f, hutLeafW, 0.22f, cDoorWood, 0.65f)

        b.emit(wallBucket, box, mx, by + hh * 0.5f, hut.y + hut.h - wt * 0.5f, hut.w, hh, wt, 0f, wallCol, wallTexMix)
        b.emit(wallBucket, box, hut.x + hut.w - wt * 0.5f, by + hh * 0.5f, my, wt, hh, hut.h, 0f, wallCol, wallTexMix)

        val winW = 34f
        val winBot = GameConst.WINDOW_SILL
        val winTop = winBot + GameConst.WINDOW_HEIGHT
        val frontSeg = (my - winW * 0.5f) - hut.y
        val backSeg = (hut.y + hut.h) - (my + winW * 0.5f)
        b.emit(wallBucket, box, hut.x + wt * 0.5f, by + hh * 0.5f, hut.y + frontSeg * 0.5f, wt, hh, frontSeg, 0f, wallCol, wallTexMix)
        b.emit(wallBucket, box, hut.x + wt * 0.5f, by + hh * 0.5f, my + winW * 0.5f + backSeg * 0.5f, wt, hh, backSeg, 0f, wallCol, wallTexMix)
        b.emit(wallBucket, box, hut.x + wt * 0.5f, by + winBot * 0.5f, my, wt, winBot, winW, 0f, wallCol, wallTexMix)
        b.emit(wallBucket, box, hut.x + wt * 0.5f, by + winTop + (hh - winTop) * 0.5f, my, wt, hh - winTop, winW, 0f, wallCol, wallTexMix)

        b.emit(StaticBucket.WOOD, box, hut.x + wt * 0.5f - 1.5f, by + winBot - 0.8f, my, wt + 6f, 2.4f, winW + 6f, 0f, cWood, 0.45f)
        b.emit(StaticBucket.WOOD, box, hut.x + wt * 0.5f - 1.0f, by + winTop + 1.2f, my, wt + 4f, 2.6f, winW + 5f, 0f, cWood, 0.45f)
        b.emit(StaticBucket.STUCCO, box, hut.x + wt * 0.5f, by + (winBot + winTop) * 0.5f, my, 1.8f, winTop - winBot, 1.8f, 0f, cErangelIron, 0.20f)

        b.emit(StaticBucket.STUCCO, box, mx, by + 6f, hut.y + hut.h + 0.6f, hut.w, 8f, 1.2f, 0f, cErangelWeather, 0.66f)
        b.emit(StaticBucket.STUCCO, box, hut.x + hut.w + 0.6f, by + 6f, my, 1.2f, 8f, hut.h, 0f, cErangelWeather, 0.66f)
        // Exterior corner rusted drainpipe & sill drip stain
        b.emit(StaticBucket.STUCCO, box, hut.x - 0.45f, by + winBot - 6.0f, my, 0.5f, 11f, winW * 0.9f, 0f, cStainDark, 0.58f)
        b.emit(StaticBucket.METAL_RUST, box, hut.x - 3.0f, by + hh * 0.5f, hut.y + hut.h - 4f, 2.8f, hh, 2.8f, 0f, cErangelRust, 0.80f)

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

        b.emit(StaticBucket.METAL_RUST, box, mx - panelOffsetX, panelOffsetY, my, panelLen, 3.0f, hut.h + overhangZ * 2f, 0f, roofCol, 0.88f, pitchZ = slope)
        b.emit(StaticBucket.METAL_RUST, box, mx + panelOffsetX, panelOffsetY, my, panelLen, 3.0f, hut.h + overhangZ * 2f, 0f, roofCol, 0.88f, pitchZ = -slope)
        b.emit(StaticBucket.WOOD, box, mx, ridgeY + 1.5f, my, 8.5f, 4.2f, hut.h + overhangZ * 2f + 2f, 0f, cWood, 0.55f)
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

    private fun buildDiscData(seg: Int): FloatArray {
        val v = FloatBuf(seg * 3 * 8)
        for (i in 0 until seg) {
            val a0 = i.toFloat() / seg * 6.2831855f
            val a1 = (i + 1).toFloat() / seg * 6.2831855f
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            pushV(v, 0f, 0f, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
            pushV(v, c1, 0f, s1, 0f, 1f, 0f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f)
            pushV(v, c0, 0f, s0, 0f, 1f, 0f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f)
        }
        return v.toFloatArray()
    }

    private fun buildCanopyData(): FloatArray {
        // Sculpted subdivided organic leaf-cluster mesh (80 tris) with multi-lobe silhouette
        // and upward-biased sunlit crown normals for rich rounded trees & shrubs.
        val tris = buildIcosphereTris(subdiv = 1)
        val v = FloatBuf(tris.size * 3 * 8)
        val rad = 0.54f
        for (tri in tris) {
            for (vi in 0 until 3) {
                val dx = tri[vi * 3]; val dy = tri[vi * 3 + 1]; val dz = tri[vi * 3 + 2]
                val lobe = 1f + 0.15f * sin(dx * 5.2f + dz * 4.1f) * cos(dy * 4.6f) +
                    0.07f * cos(dx * 9.4f - dz * 8.2f + dy * 5.8f)
                val px = dx * rad * lobe
                val py = dy * rad * 0.78f * lobe
                val pz = dz * rad * lobe
                var nx = dx * 0.86f; var ny = dy + 0.44f; var nz = dz * 0.86f
                val nl = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
                nx /= nl; ny /= nl; nz /= nl
                pushV(v, px, py, pz, nx, ny, nz, dx * 0.75f + 0.5f, dz * 0.75f + 0.5f)
            }
        }
        return v.toFloatArray()
    }

    private fun buildFernData(): FloatArray {
        // 5-frond arching wild fern rosette (30 verts, 10 tris) grounded around tree bases & bushes
        val fronds = 5
        val v = FloatBuf(fronds * 6 * 8)
        for (i in 0 until fronds) {
            val ang = i * (6.2831855f / fronds) + (i % 2) * 0.18f
            val ca = cos(ang); val sa = sin(ang)
            val rx = -sa; val rz = ca
            val reach = if (i % 2 == 0) 1.0f else 0.82f
            val lift = if (i % 2 == 0) 0.72f else 0.88f
            val hw = 0.24f
            // Lower rising frond segment
            pushV(v, -rx * hw * 0.65f, 0f, -rz * hw * 0.65f, ca * 0.2f, 0.96f, sa * 0.2f, 0f, 0f)
            pushV(v, rx * hw * 0.65f, 0f, rz * hw * 0.65f, ca * 0.2f, 0.96f, sa * 0.2f, 1f, 0f)
            pushV(v, ca * reach * 0.56f, lift * 0.76f, sa * reach * 0.56f, ca * 0.15f, 0.98f, sa * 0.15f, 0.5f, 0.55f)
            // Outer arching frond tip dropping gracefully outward
            pushV(v, ca * reach * 0.44f - rx * hw * 0.72f, lift * 0.68f, sa * reach * 0.44f - rz * hw * 0.72f, ca * 0.3f, 0.92f, sa * 0.3f, 0.15f, 0.48f)
            pushV(v, ca * reach * 0.44f + rx * hw * 0.72f, lift * 0.68f, sa * reach * 0.44f + rz * hw * 0.72f, ca * 0.3f, 0.92f, sa * 0.3f, 0.85f, 0.48f)
            pushV(v, ca * reach * 1.12f, lift * 0.30f, sa * reach * 1.12f, ca * 0.42f, 0.86f, sa * 0.42f, 0.5f, 1.0f)
        }
        return v.toFloatArray()
    }

    private fun buildBranchData(seg: Int): FloatArray {
        val v = FloatBuf(seg * 6 * 8)
        val rb = 1.0f; val rt = 0.42f
        val ny = (rb - rt) * 0.6f
        val nl = hypot(1f, ny)
        for (i in 0 until seg) {
            val a0 = i.toFloat() / seg * 6.2831855f
            val a1 = (i + 1).toFloat() / seg * 6.2831855f
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val u0 = i.toFloat() / seg; val u1 = (i + 1).toFloat() / seg
            pushV(v, c1 * rb, 0f, s1 * rb, c1 / nl, ny / nl, s1 / nl, u1, 0f)
            pushV(v, c0 * rb, 0f, s0 * rb, c0 / nl, ny / nl, s0 / nl, u0, 0f)
            pushV(v, c0 * rt, 1f, s0 * rt, c0 / nl, ny / nl, s0 / nl, u0, 1.5f)
            pushV(v, c1 * rb, 0f, s1 * rb, c1 / nl, ny / nl, s1 / nl, u1, 0f)
            pushV(v, c0 * rt, 1f, s0 * rt, c0 / nl, ny / nl, s0 / nl, u0, 1.5f)
            pushV(v, c1 * rt, 1f, s1 * rt, c1 / nl, ny / nl, s1 / nl, u1, 1.5f)
        }
        return v.toFloatArray()
    }

    private fun buildPineBoughData(seg: Int): FloatArray {
        // Drooping two-tier scalloped evergreen bough skirt for fuller natural pines
        val v = FloatBuf(seg * 9 * 8)
        val rb = 1.0f; val rt = 0.08f
        val nySlope = rb - rt + 0.16f
        for (i in 0 until seg) {
            val a0 = i.toFloat() / seg * 6.2831855f
            val a1 = (i + 1).toFloat() / seg * 6.2831855f
            val bough0 = if (i % 2 == 0) 1.14f else 0.72f
            val bough1 = if ((i + 1) % 2 == 0) 1.14f else 0.72f
            val droop0 = if (i % 2 == 0) -0.14f else 0.06f
            val droop1 = if ((i + 1) % 2 == 0) -0.14f else 0.06f
            val r0 = rb * bough0; val r1 = rb * bough1
            val rt0 = rt * bough0; val rt1 = rt * bough1
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val nl0 = sqrt(c0 * c0 + nySlope * nySlope + s0 * s0).coerceAtLeast(0.001f)
            val nl1 = sqrt(c1 * c1 + nySlope * nySlope + s1 * s1).coerceAtLeast(0.001f)
            val u0 = (i.toFloat() / seg) * 2f; val u1 = ((i + 1).toFloat() / seg) * 2f

            pushV(v, c1 * r1, droop1, s1 * r1, c1 / nl1, nySlope / nl1, s1 / nl1, u1, 0f)
            pushV(v, c0 * r0, droop0, s0 * r0, c0 / nl0, nySlope / nl0, s0 / nl0, u0, 0f)
            pushV(v, c0 * rt0, 1f, s0 * rt0, c0 / nl0, nySlope / nl0, s0 / nl0, u0, 1f)
            pushV(v, c1 * r1, droop1, s1 * r1, c1 / nl1, nySlope / nl1, s1 / nl1, u1, 0f)
            pushV(v, c0 * rt0, 1f, s0 * rt0, c0 / nl0, nySlope / nl0, s0 / nl0, u0, 1f)
            pushV(v, c1 * rt1, 1f, s1 * rt1, c1 / nl1, nySlope / nl1, s1 / nl1, u1, 1f)

            pushV(v, 0f, 0.06f, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
            pushV(v, c0 * r0, droop0, s0 * r0, 0f, -1f, 0f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f)
            pushV(v, c1 * r1, droop1, s1 * r1, 0f, -1f, 0f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f)
        }
        return v.toFloatArray()
    }

    private fun buildTrunkData(seg: Int): FloatArray {
        val v = FloatBuf(seg * 24 * 8)
        // Curved organic bent trunk with flared root buttresses and bark UV tiling
        val rings = arrayOf(
            floatArrayOf(0.00f, 1.62f, 0.28f, 0.00f, 0.00f),
            floatArrayOf(0.22f, 1.04f, 0.09f, 0.14f, 0.05f),
            floatArrayOf(0.50f, 0.86f, 0.05f, 0.42f, -0.04f),
            floatArrayOf(0.76f, 0.72f, 0.04f, 0.34f, 0.12f),
            floatArrayOf(1.00f, 0.56f, 0.03f, 0.52f, 0.08f),
        )
        for (ri in 0 until rings.lastIndex) {
            val y0 = rings[ri][0]; val r0b = rings[ri][1]; val f0 = rings[ri][2]
            val ox0 = rings[ri][3]; val oz0 = rings[ri][4]
            val y1 = rings[ri + 1][0]; val r1b = rings[ri + 1][1]; val f1 = rings[ri + 1][2]
            val ox1 = rings[ri + 1][3]; val oz1 = rings[ri + 1][4]
            for (i in 0 until seg) {
                val a0 = i.toFloat() / seg * 6.2831855f
                val a1 = (i + 1).toFloat() / seg * 6.2831855f
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val rad0a = r0b * (1f + f0 * cos(a0 * 5f))
                val rad0b = r0b * (1f + f0 * cos(a1 * 5f))
                val rad1a = r1b * (1f + f1 * cos(a0 * 5f))
                val rad1b = r1b * (1f + f1 * cos(a1 * 5f))
                val ny = (r0b - r1b) * 0.42f
                val nl = hypot(1f, ny)
                val u0 = i.toFloat() / seg * 2f; val u1 = (i + 1).toFloat() / seg * 2f
                val v0 = y0 * 2.5f; val v1 = y1 * 2.5f

                pushV(v, ox0 + c1 * rad0b, y0, oz0 + s1 * rad0b, c1 / nl, ny / nl, s1 / nl, u1, v0)
                pushV(v, ox0 + c0 * rad0a, y0, oz0 + s0 * rad0a, c0 / nl, ny / nl, s0 / nl, u0, v0)
                pushV(v, ox1 + c0 * rad1a, y1, oz1 + s0 * rad1a, c0 / nl, ny / nl, s0 / nl, u0, v1)
                pushV(v, ox0 + c1 * rad0b, y0, oz0 + s1 * rad0b, c1 / nl, ny / nl, s1 / nl, u1, v0)
                pushV(v, ox1 + c0 * rad1a, y1, oz1 + s0 * rad1a, c0 / nl, ny / nl, s0 / nl, u0, v1)
                pushV(v, ox1 + c1 * rad1b, y1, oz1 + s1 * rad1b, c1 / nl, ny / nl, s1 / nl, u1, v1)
            }
        }
        return v.toFloatArray()
    }
}
