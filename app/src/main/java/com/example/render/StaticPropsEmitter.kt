package com.example.render

import com.example.game.GameConst
import com.example.game.GameEngine
import com.example.game.terrainHeight
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Emits grounded ambient compound and roadside props (crates, rusted barrels,
 * abandoned car wrecks, and highway electric utility poles with sagging cables)
 * directly into the existing 8x8 static prop chunk batch for zero extra draw calls.
 */
internal object StaticPropsEmitter {
    private val cCrateBase = floatArrayOf(0.56f, 0.42f, 0.25f)
    private val cCrateAlt = floatArrayOf(0.49f, 0.37f, 0.22f)
    private val cCrateBatten = floatArrayOf(0.32f, 0.23f, 0.14f)

    private val cBarrelRed = floatArrayOf(0.56f, 0.20f, 0.15f)
    private val cBarrelOlive = floatArrayOf(0.30f, 0.36f, 0.24f)
    private val cBarrelBlue = floatArrayOf(0.20f, 0.34f, 0.46f)
    private val cBarrelYellow = floatArrayOf(0.62f, 0.50f, 0.20f)
    private val cBarrelColors = arrayOf(cBarrelRed, cBarrelOlive, cBarrelBlue, cBarrelYellow)
    private val cSteelDark = floatArrayOf(0.16f, 0.16f, 0.17f)
    private val cRustDark = floatArrayOf(0.38f, 0.21f, 0.14f)

    private val cWreckBodies = arrayOf(
        floatArrayOf(0.44f, 0.32f, 0.24f),
        floatArrayOf(0.32f, 0.37f, 0.35f),
        floatArrayOf(0.42f, 0.39f, 0.30f),
        floatArrayOf(0.35f, 0.24f, 0.23f),
    )
    private val cWreckPrimer = floatArrayOf(0.46f, 0.44f, 0.40f)
    private val cTireRubber = floatArrayOf(0.11f, 0.11f, 0.12f)
    private val cCarGlass = floatArrayOf(0.09f, 0.12f, 0.15f)
    private val cShadow = floatArrayOf(0.05f, 0.08f, 0.06f)

    private val cPoleWood = floatArrayOf(0.36f, 0.28f, 0.20f)
    private val cPoleConc = floatArrayOf(0.50f, 0.49f, 0.46f)
    private val cInsulator = floatArrayOf(0.76f, 0.78f, 0.74f)
    private val cWire = floatArrayOf(0.10f, 0.10f, 0.11f)
    private val cTransformer = floatArrayOf(0.32f, 0.34f, 0.33f)

    fun emitCrate(
        b: StaticWorldBatcher.BatchBuilder,
        box: FloatArray,
        x: Float, y: Float, z: Float,
        size: Float,
        ry: Float,
        altTone: Boolean = false,
    ) {
        val h = size
        val col = if (altTone) cCrateAlt else cCrateBase
        val cy = y + h * 0.5f
        b.emit(StaticBucket.CRATE, box, x, cy, z, size, h, size, ry, col, 0.84f)
        // Corner trim & cross-slat band for silhouette depth
        val band = size + 1.1f
        b.emit(StaticBucket.WOOD, box, x, y + h * 0.14f, z, band, h * 0.14f, band, ry, cCrateBatten, 0.65f)
        b.emit(StaticBucket.WOOD, box, x, y + h * 0.86f, z, band, h * 0.14f, band, ry, cCrateBatten, 0.65f)
        b.emit(StaticBucket.WOOD, box, x, y + h + 0.5f, z, size * 0.96f, 1.0f, size * 0.96f, ry, cCrateBatten, 0.62f)
    }

    fun emitBarrel(
        b: StaticWorldBatcher.BatchBuilder,
        cyl: FloatArray,
        x: Float, y: Float, z: Float,
        radius: Float = 8.4f,
        height: Float = 26f,
        colorIdx: Int = 0,
    ) {
        val col = cBarrelColors[colorIdx % cBarrelColors.size]
        b.emit(StaticBucket.SHADOW, cyl, x, y + 0.25f, z, radius * 1.25f, 0.5f, radius * 1.25f, 0f, cShadow, 0f)
        b.emit(StaticBucket.METAL_RUST, cyl, x, y - 0.5f, z, radius, height + 0.5f, radius, colorIdx * 0.7f, col, 0.55f)
        // Rolling steel chime ribs
        b.emit(StaticBucket.IRON_GLASS, cyl, x, y + height * 0.32f, z, radius * 1.07f, 1.8f, radius * 1.07f, 0f, cSteelDark, 0.18f)
        b.emit(StaticBucket.IRON_GLASS, cyl, x, y + height * 0.68f, z, radius * 1.07f, 1.8f, radius * 1.07f, 0f, cSteelDark, 0.18f)
        // Top rim cap
        b.emit(StaticBucket.IRON_GLASS, cyl, x, y + height - 0.6f, z, radius * 0.92f, 1.2f, radius * 0.92f, 0f, cRustDark, 0.22f)
    }

    fun emitWreckedCar(
        b: StaticWorldBatcher.BatchBuilder,
        box: FloatArray,
        cyl: FloatArray,
        x: Float, y: Float, z: Float,
        ry: Float,
        variant: Int,
    ) {
        val ca = cos(ry)
        val sa = sin(ry)
        fun lx(dx: Float, dz: Float): Float = x + ca * dx + sa * dz
        fun lz(dx: Float, dz: Float): Float = z - sa * dx + ca * dz

        val bodyCol = cWreckBodies[variant % cWreckBodies.size]
        val hoodCol = if (variant % 2 == 0) cRustDark else cWreckPrimer
        val tilt = if (variant % 2 == 0) 0.03f else -0.025f

        // Ground shadow patch
        b.emit(StaticBucket.SHADOW, cyl, x, y + 0.3f, z, 36f, 0.6f, 70f, ry, cShadow, 0f)

        // Lower chassis sill & rusted underbody
        b.emit(StaticBucket.METAL_RUST, box, x, y + 11f, z, 42f, 11f, 96f, ry, cRustDark, 0.72f, pitchZ = tilt)
        // Main body beltline
        b.emit(StaticBucket.STUCCO, box, x, y + 20f, z, 44f, 13f, 98f, ry, bodyCol, 0.68f, pitchZ = tilt)
        // Faded/rusted hood & trunk panels
        b.emit(StaticBucket.METAL_RUST, box, lx(0f, 30f), y + 25.5f, lz(0f, 30f), 41f, 4f, 32f, ry, hoodCol, 0.78f, pitchZ = tilt)
        b.emit(StaticBucket.METAL_RUST, box, lx(0f, -34f), y + 25.0f, lz(0f, -34f), 41f, 4f, 24f, ry, hoodCol, 0.74f, pitchZ = tilt)

        // Cabin dark broken glass core + rusted roof cap + A/B/C pillars
        b.emit(StaticBucket.IRON_GLASS, box, lx(0f, -4f), y + 32f, lz(0f, -4f), 36f, 15f, 46f, ry, cCarGlass, 0.05f, pitchZ = tilt)
        b.emit(StaticBucket.STUCCO, box, lx(0f, -5f), y + 40.5f, lz(0f, -5f), 38f, 3.8f, 44f, ry, bodyCol, 0.70f, pitchZ = tilt)
        val pxOff = 18.2f
        val pzOffs = floatArrayOf(18f, -4f, -26f)
        for (sx in floatArrayOf(-1f, 1f)) {
            for (pz in pzOffs) {
                b.emit(StaticBucket.METAL_RUST, box, lx(sx * pxOff, pz), y + 32.5f, lz(sx * pxOff, pz), 3.4f, 15f, 4.2f, ry, cRustDark, 0.76f)
            }
        }

        // Crooked rusted front & rear bumpers
        b.emit(StaticBucket.IRON_GLASS, box, lx(0f, 50f), y + 10.5f, lz(0f, 50f), 44f, 5.2f, 4.8f, ry + 0.07f, cSteelDark, 0.35f)
        b.emit(StaticBucket.IRON_GLASS, box, lx(0f, -50f), y + 11.2f, lz(0f, -50f), 43f, 5.0f, 4.6f, ry - 0.04f, cSteelDark, 0.35f)

        // 4 deflated rubber wheels sunk slightly into dirt
        for (sx in floatArrayOf(-1f, 1f)) {
            for (sz in floatArrayOf(-30f, 30f)) {
                val wx = lx(sx * 22.5f, sz)
                val wz = lz(sx * 22.5f, sz)
                val wg = terrainHeight(wx, wz)
                b.emit(StaticBucket.STUCCO, box, wx, wg + 7.2f, wz, 7.2f, 15.2f, 16.5f, ry, cTireRubber, 0.30f)
                b.emit(StaticBucket.METAL_RUST, box, lx(sx * 26.2f, sz), wg + 7.2f, lz(sx * 26.2f, sz), 1.6f, 7.5f, 7.5f, ry, cRustDark, 0.65f)
            }
        }
    }

    fun emitUtilityPole(
        b: StaticWorldBatcher.BatchBuilder,
        box: FloatArray,
        cyl: FloatArray,
        x: Float, y: Float, z: Float,
        alongX: Boolean,
        hasTransformer: Boolean,
    ) {
        val ry = if (alongX) 1.5707964f else 0f
        val poleH = 166f
        // Grounded concrete footing collar
        b.emit(StaticBucket.CONCRETE, cyl, x, y - 16f, z, 8.2f, 26f, 8.2f, 0f, cPoleConc, 0.72f)
        b.emit(StaticBucket.SHADOW, cyl, x, y + 0.3f, z, 11f, 0.6f, 11f, 0f, cShadow, 0f)
        // Main weathered pole shaft
        b.emit(StaticBucket.WOOD, cyl, x, y - 4f, z, 4.4f, poleH + 4f, 4.4f, 0f, cPoleWood, 0.78f)
        // Crossarm perpendicular to highway direction (along local X so pitchZ brace struts align)
        val armY = y + poleH - 16f
        b.emit(StaticBucket.WOOD, box, x, armY, z, 58f, 6.0f, 6.0f, ry, cPoleWood, 0.76f)
        // Two angled steel crossarm brace struts
        val ca = cos(ry); val sa = sin(ry)
        for (side in floatArrayOf(-1f, 1f)) {
            val sx = x + ca * side * 12f
            val sz = z - sa * side * 12f
            b.emit(StaticBucket.METAL_RUST, box, sx, armY - 9f, sz, 2.0f, 19f, 2.0f, ry, cRustDark, 0.62f, pitchZ = -side * 0.62f)
        }
        // 3 ceramic insulators seated on crossarm
        for (side in floatArrayOf(-24f, 0f, 24f)) {
            val ix = x + ca * side
            val iz = z - sa * side
            b.emit(StaticBucket.CONCRETE, cyl, ix, armY + 3f, iz, 2.4f, 5.2f, 2.4f, 0f, cInsulator, 0.25f)
        }
        // Pole-mounted cylindrical transformer on selected poles
        if (hasTransformer) {
            val tx = x + ca * 12f
            val tz = z - sa * 12f
            b.emit(StaticBucket.METAL_RUST, cyl, tx, armY - 40f, tz, 9.2f, 24f, 9.2f, 0f, cTransformer, 0.62f)
            b.emit(StaticBucket.IRON_GLASS, box, x + ca * 6f, armY - 28f, z - sa * 6f, 10f, 3f, 4f, ry, cSteelDark, 0.30f)
        }
    }

    private fun emitSaggingWire(
        b: StaticWorldBatcher.BatchBuilder,
        box: FloatArray,
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        sag: Float,
    ) {
        val segs = 3
        val dx = x1 - x0
        val dz = z1 - z0
        val ry = -atan2(dz, dx)
        for (s in 0 until segs) {
            val t0 = s.toFloat() / segs
            val t1 = (s + 1).toFloat() / segs
            val tm = (t0 + t1) * 0.5f
            val px = x0 + dx * tm
            val pz = z0 + dz * tm
            val s0 = 4f * t0 * (1f - t0) * sag
            val s1 = 4f * t1 * (1f - t1) * sag
            val sy0 = y0 + (y1 - y0) * t0 - s0
            val sy1 = y0 + (y1 - y0) * t1 - s1
            val segLen = hypot((dx / segs), (dz / segs)) + 2f
            val slope = atan2(sy1 - sy0, segLen)
            b.emit(StaticBucket.IRON_GLASS, box, px, (sy0 + sy1) * 0.5f, pz, segLen, 1.3f, 1.3f, ry, cWire, 0.1f, pitchZ = slope)
        }
    }

    fun emitAmbientProps(
        engine: GameEngine,
        cellFor: (Float, Float) -> StaticWorldBatcher.BatchBuilder,
        box: FloatArray,
        cyl: FloatArray,
    ) {
        val map = GameConst.MAP
        val roadY = GameConst.ROAD_EW_Y
        val bikX = GameConst.ROAD_BIKRAMGANJ_X
        val gorX = GameConst.ROAD_GORARI_X

        fun isClearOfWorld(x: Float, z: Float, pad: Float, avoidRoads: Boolean = true): Boolean {
            if (x < 260f || x > map - 260f || z < 260f || z > map - 260f) return false
            if (avoidRoads) {
                if (abs(z - roadY) < 92f + pad) return false
                if (abs(x - bikX) < 92f + pad) return false
                if (abs(x - gorX) < 76f + pad) return false
                if (hypot(x - bikX, z - roadY) < 192f + pad) return false
                if (hypot(x - gorX, z - roadY) < 152f + pad) return false
            }
            for (h in engine.houses) {
                // Keep wide clearance near front (y) and right (x + w) doors
                val frontPad = pad + 26f
                if (x > h.x - pad && x < h.x + h.w + frontPad && z > h.y - frontPad && z < h.y + h.h + pad) {
                    return false
                }
            }
            for (hut in engine.huts) {
                if (x > hut.x - pad && x < hut.x + hut.w + pad && z > hut.y - (pad + 22f) && z < hut.y + hut.h + pad) {
                    return false
                }
            }
            for (t in engine.towers) {
                if (x > t.x - pad && x < t.x + t.w + pad && z > t.y - pad && z < t.y + t.h + pad) return false
            }
            for (ct in engine.containers) {
                if (abs(x - ct.x) < ct.w * 0.5f + pad && abs(z - ct.y) < ct.h * 0.5f + pad) return false
            }
            return true
        }

        val colOut = engine.propColliders
        colOut.clear()

        // 1. Crates & oil barrels tucked beside houses (back & west edges, never blocking doors)
        for (hi in engine.houses.indices) {
            val h = engine.houses[hi]
            val bx = h.x - 24f
            val bz = h.y + h.h - 46f
            if (isClearOfWorld(bx, bz, 12f)) {
                val cell = cellFor(bx, bz)
                val gy = terrainHeight(bx, bz)
                emitCrate(cell, box, bx, gy, bz, 22f, 0.14f * (hi % 4))
                emitCrate(cell, box, bx + 2f, gy + 22f, bz - 1f, 17f, 0.42f, altTone = true)
                colOut.add(com.example.game.SolidPropCircle(bx, bz, 13f, 39f, gy))
                val barX = bx - 4f
                val barZ = bz - 28f
                if (isClearOfWorld(barX, barZ, 8f)) {
                    val bGy1 = terrainHeight(barX, barZ)
                    val bGy2 = terrainHeight(barX + 16f, barZ - 8f)
                    emitBarrel(cell, cyl, barX, bGy1, barZ, colorIdx = hi)
                    emitBarrel(cell, cyl, barX + 16f, bGy2, barZ - 8f, radius = 7.8f, height = 24f, colorIdx = hi + 1)
                    colOut.add(com.example.game.SolidPropCircle(barX, barZ, 9.0f, 26f, bGy1))
                    colOut.add(com.example.game.SolidPropCircle(barX + 16f, barZ - 8f, 8.4f, 24f, bGy2))
                }
            }
            // Alternate rear crate cluster on far back-right corner
            if (hi % 2 == 0) {
                val cx = h.x + h.w - 40f
                val cz = h.y + h.h + 26f
                if (isClearOfWorld(cx, cz, 12f)) {
                    val cell = cellFor(cx, cz)
                    val gy = terrainHeight(cx, cz)
                    val bGy = terrainHeight(cx + 26f, cz + 2f)
                    emitCrate(cell, box, cx, gy, cz, 20f, -0.18f, altTone = true)
                    emitBarrel(cell, cyl, cx + 26f, bGy, cz + 2f, colorIdx = hi + 2)
                    colOut.add(com.example.game.SolidPropCircle(cx, cz, 11.5f, 21f, gy))
                    colOut.add(com.example.game.SolidPropCircle(cx + 26f, cz + 2f, 9.0f, 26f, bGy))
                }
            }
        }

        // 2. Rural hut supply clusters (crates + weathered barrels)
        for (hi in engine.huts.indices) {
            val hut = engine.huts[hi]
            val sx = hut.x + hut.w + 22f
            val sz = hut.y + hut.h * 0.55f
            if (isClearOfWorld(sx, sz, 10f)) {
                val cell = cellFor(sx, sz)
                val gy = terrainHeight(sx, sz)
                emitCrate(cell, box, sx, gy, sz, 18f, 0.25f * (hi % 3), altTone = hi % 2 == 0)
                colOut.add(com.example.game.SolidPropCircle(sx, sz, 10.5f, 19f, gy))
                if (hi % 2 == 0) {
                    val bGy = terrainHeight(sx + 2f, sz + 22f)
                    emitBarrel(cell, cyl, sx + 2f, bGy, sz + 22f, radius = 7.6f, height = 23f, colorIdx = hi)
                    colOut.add(com.example.game.SolidPropCircle(sx + 2f, sz + 22f, 8.2f, 23f, bGy))
                }
            }
        }

        // 3. Container yard barrels & crates
        for (ci in engine.containers.indices) {
            val ct = engine.containers[ci]
            val ox = ct.x + ct.w * 0.5f + 22f
            val oz = ct.y - ct.h * 0.2f
            if (isClearOfWorld(ox, oz, 10f)) {
                val cell = cellFor(ox, oz)
                val gy = terrainHeight(ox, oz)
                val cGy = terrainHeight(ox + 2f, oz + 24f)
                emitBarrel(cell, cyl, ox, gy, oz, colorIdx = ci)
                emitCrate(cell, box, ox + 2f, cGy, oz + 24f, 21f, 0.1f * ci)
                colOut.add(com.example.game.SolidPropCircle(ox, oz, 9.0f, 26f, gy))
                colOut.add(com.example.game.SolidPropCircle(ox + 2f, oz + 24f, 12.2f, 22f, cGy))
            }
        }

        // 4. Abandoned rusted wrecked cars tucked in safe roadside pull-offs & town yards
        val wreckSpots = arrayOf(
            floatArrayOf(gorX + 128f, roadY - 128f, 0.35f),
            floatArrayOf(gorX - 134f, roadY + 132f, -1.25f),
            floatArrayOf(bikX - 152f, roadY - 138f, 1.48f),
            floatArrayOf(bikX + 148f, roadY + 140f, -0.22f),
            floatArrayOf(5320f, roadY + 142f, 0.14f),
            floatArrayOf(6180f, roadY - 146f, 2.86f),
            floatArrayOf(2150f, roadY + 142f, -0.18f),
            floatArrayOf(9960f, roadY - 142f, 3.02f),
            floatArrayOf(bikX + 146f, 4380f, 1.38f),
            floatArrayOf(bikX - 144f, 8480f, -1.72f),
            floatArrayOf(gorX + 128f, 4620f, 1.78f),
        )
        for (wi in wreckSpots.indices) {
            val sp = wreckSpots[wi]
            val wx = sp[0]; val wz = sp[1]; val wry = sp[2]
            if (isClearOfWorld(wx, wz, 34f, avoidRoads = true)) {
                val gy = terrainHeight(wx, wz)
                emitWreckedCar(cellFor(wx, wz), box, cyl, wx, gy, wz, wry, wi)
                val sa = sin(wry); val ca = cos(wry)
                colOut.add(com.example.game.SolidPropCircle(wx + sa * 24f, wz + ca * 24f, 23f, 44f, gy))
                colOut.add(com.example.game.SolidPropCircle(wx - sa * 24f, wz - ca * 24f, 23f, 44f, gy))
            }
        }

        // 5. Roadside electric utility poles along main E-W and N-S highways with sagging power wires
        fun placePoleLine(alongX: Boolean, fixedCoord: Float, sideOff: Float, start: Float, end: Float, step: Float) {
            var prevValid = false
            var pxPrev = 0f; var pyPrev = 0f; var pzPrev = 0f
            var pos = start
            var idx = 0
            while (pos <= end) {
                val x = if (alongX) pos else fixedCoord + sideOff
                val z = if (alongX) fixedCoord + sideOff else pos
                val nearBik = hypot(x - bikX, z - roadY) < 250f
                val nearGor = hypot(x - gorX, z - roadY) < 210f
                val valid = !nearBik && !nearGor && isClearOfWorld(x, z, 12f, avoidRoads = false)
                if (valid) {
                    val gy = terrainHeight(x, z)
                    val cell = cellFor(x, z)
                    emitUtilityPole(cell, box, cyl, x, gy, z, alongX, hasTransformer = (idx % 6 == 2))
                    // Register solid pole collider so neither characters nor vehicles can pass through rods/poles
                    colOut.add(com.example.game.SolidPropCircle(x, z, 8.6f, 166f, gy))
                    val wireY = gy + 154f
                    if (prevValid && hypot(x - pxPrev, z - pzPrev) < step * 1.25f) {
                        val sa = if (alongX) 0f else 1f
                        val ca = if (alongX) 1f else 0f
                        for (wOff in floatArrayOf(-24f, 0f, 24f)) {
                            val wx0 = pxPrev + sa * wOff; val wz0 = pzPrev + ca * wOff
                            val wx1 = x + sa * wOff; val wz1 = z + ca * wOff
                            emitSaggingWire(cellFor((wx0 + wx1) * 0.5f, (wz0 + wz1) * 0.5f), box, wx0, pyPrev, wz0, wx1, wireY, wz1, sag = 15f)
                        }
                    }
                    prevValid = true
                    pxPrev = x; pyPrev = wireY; pzPrev = z
                } else {
                    prevValid = false
                }
                pos += step
                idx++
            }
        }

        val poleStart = 520f
        val poleEnd = min(map - 520f, 12280f)
        placePoleLine(alongX = true, fixedCoord = roadY, sideOff = -98f, start = poleStart, end = poleEnd, step = 460f)
        placePoleLine(alongX = false, fixedCoord = bikX, sideOff = 98f, start = poleStart, end = poleEnd, step = 480f)
        placePoleLine(alongX = false, fixedCoord = gorX, sideOff = -84f, start = poleStart, end = poleEnd, step = 500f)
    }
}
