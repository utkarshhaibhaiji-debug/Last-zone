package com.example.render

import android.opengl.GLES20
import com.example.game.PerlinNoise
import java.nio.ByteBuffer
import kotlin.math.sin

/**
 * Generates crisp seamless procedural textures directly into RGBA byte buffers
 * driven by periodic 2D Perlin fBM noise so terrain, plaster, asphalt, camo,
 * foliage, and wood surfaces look organic with zero tile seams.
 */
class ProceduralTextures(
    onProgress: (Float, String) -> Unit = { _, _ -> },
) {
    val grass: Int
    val stucco: Int
    val container: Int
    val asphalt: Int
    val camo: Int
    val foliage: Int
    val bark: Int
    val metalPaint: Int
    val brushedMetal: Int
    val tireTread: Int
    val crateWood: Int
    val grilleMesh: Int
    val roughMap: Int
    val terrainGrass: Int
    val terrainDirt: Int
    val terrainRock: Int
    val terrainNormRough: Int
    val roadNormRough: Int
    val concrete: Int
    val brick: Int
    val corrugatedMetal: Int
    private val maxAnisotropy: Float

    init {
        maxAnisotropy = queryMaxAnisotropy()
        onProgress(0.20f, "Baking ground & surface textures...")
        grass = makeTex(128) { buf, s ->
            val inv = 1f / s
            for (y in 0 until s) {
                val v = y * inv
                for (x in 0 until s) {
                    val u = x * inv
                    val patch = PerlinNoise.tileableFbm(u, v, 4, 4, octaves = 4, gain = 0.52f)
                    val dry = PerlinNoise.tileableFbm(u + 0.37f, v + 0.61f, 3, 3, octaves = 3, gain = 0.5f)
                    val blade = PerlinNoise.tileable(u * 24f, v * 24f, 24, 24)
                    val d = (dry * 0.5f + 0.5f).coerceIn(0f, 1f)
                    val r = 98f + d * 48f + patch * 24f + blade * 16f
                    val g = 132f + d * 22f + patch * 30f + blade * 20f
                    val b = 68f + d * 22f + patch * 16f + blade * 10f
                    putRgb(buf, r.toInt(), g.toInt(), b.toInt())
                }
            }
        }
        stucco = makeTex(256) { buf, s ->
            val inv = 1f / s
            for (y in 0 until s) {
                val v = y * inv
                val dampBand = if (v > 0.72f) ((v - 0.72f) / 0.28f) else 0f
                for (x in 0 until s) {
                    val u = x * inv
                    val mottle = PerlinNoise.tileableFbm(u, v, 4, 4, octaves = 4, gain = 0.54f)
                    val chip = PerlinNoise.tileableFbm(u + 0.31f, v + 0.57f, 6, 6, octaves = 3, gain = 0.55f)
                    val streak = PerlinNoise.tileableFbm(u, v * 0.35f, 10, 2, octaves = 3, gain = 0.52f)
                    val grit = PerlinNoise.tileable(u * 28f, v * 28f, 28, 28)
                    val rainStain = ((streak * 0.5f + 0.5f) - 0.55f).coerceAtLeast(0f) * 2.0f * (1f - v * 0.35f)
                    var r = 216f + mottle * 24f + grit * 10f
                    var g = 212f + mottle * 22f + grit * 9f
                    var b = 204f + mottle * 20f + grit * 8f
                    // Chipped paint exposing darker grey raw plaster underneath
                    if (chip > 0.30f) {
                        val ct = ((chip - 0.30f) / 0.24f).coerceIn(0f, 1f)
                        r = r * (1f - ct) + 128f * ct
                        g = g * (1f - ct) + 124f * ct
                        b = b * (1f - ct) + 116f * ct
                    }
                    // Rain streaks and lower damp grime staining
                    val stain = (rainStain * 0.28f + dampBand * (0.28f + 0.22f * (mottle * 0.5f + 0.5f))).coerceIn(0f, 0.58f)
                    r *= (1f - stain * 0.72f)
                    g *= (1f - stain * 0.68f)
                    b *= (1f - stain * 0.78f)
                    putRgb(buf, r.toInt(), g.toInt(), b.toInt())
                }
            }
        }
        container = makeTex(64) { buf, s ->
            val inv = 1f / s
            for (y in 0 until s) {
                val v = y * inv
                for (x in 0 until s) {
                    val u = x * inv
                    val m = x % 6
                    val rib = when {
                        m < 2 -> 168f
                        m < 4 -> 240f
                        else -> 212f
                    }
                    val wear = PerlinNoise.tileableFbm(u, v, 3, 3, octaves = 3, gain = 0.5f) * 18f
                    val c = (rib + wear).toInt()
                    putRgb(buf, c, c, c + 2)
                }
            }
        }
        onProgress(0.28f, "Baking road & asphalt textures...")
        asphalt = makeTex(256) { buf, s ->
            val inv = 1f / s
            val nPts = 7
            val px = FloatArray(nPts * nPts)
            val py = FloatArray(nPts * nPts)
            for (i in px.indices) {
                var h = i * 374761393 + 668265263
                h = (h xor (h ushr 13)) * 1274126177
                val r1 = ((h xor (h ushr 16)) and 0x7FFF) / 32767f
                h = (h xor (h ushr 13)) * 2246822519.toInt()
                val r2 = ((h xor (h ushr 16)) and 0x7FFF) / 32767f
                px[i] = (i % nPts) + 0.16f + r1 * 0.68f
                py[i] = (i / nPts) + 0.16f + r2 * 0.68f
            }
            for (y in 0 until s) {
                val v = y * inv
                for (x in 0 until s) {
                    val u = x * inv
                    val wear = PerlinNoise.tileableFbm(u, v, 4, 4, octaves = 4, gain = 0.52f)
                    val grain = PerlinNoise.tileable(u * 36f, v * 36f, 36, 36)
                    val patch = PerlinNoise.tileableFbm(u + 0.43f, v + 0.17f, 3, 3, octaves = 2, gain = 0.5f)
                    val speckle = (((x * 31 + y * 59 + ((x * y) and 63)) and 15) - 7) * 1.15f

                    val fx = u * nPts; val fy = v * nPts
                    val ix = fx.toInt(); val iy = fy.toInt()
                    var f1 = 9f; var f2 = 9f
                    for (oy in -1..1) {
                        val ny = (iy + oy + nPts) % nPts
                        val offY = (iy + oy) - ny
                        for (ox in -1..1) {
                            val nx = (ix + ox + nPts) % nPts
                            val offX = (ix + ox) - nx
                            val idx = ny * nPts + nx
                            val dx = (px[idx] + offX) - fx
                            val dy = (py[idx] + offY) - fy
                            val d = kotlin.math.sqrt(dx * dx + dy * dy)
                            if (d < f1) { f2 = f1; f1 = d } else if (d < f2) { f2 = d }
                        }
                    }
                    val crack = (1f - ((f2 - f1) / 0.068f).coerceIn(0f, 1f)) * (0.35f + 0.65f * (wear * 0.5f + 0.5f))
                    val coldPatch = if (patch > 0.28f) ((patch - 0.28f) / 0.22f).coerceIn(0f, 1f) * 0.34f else 0f
                    var valF = 58f + wear * 14f + grain * 13f + speckle
                    valF *= (1f - coldPatch)
                    valF *= (1f - crack * 0.56f)
                    val c = valF.toInt().coerceIn(24, 98)
                    putRgb(buf, c, c, c)
                }
            }
        }
        camo = makeTex(128) { buf, s ->
            val cols = arrayOf(
                intArrayOf(86, 102, 82),
                intArrayOf(62, 68, 60),
                intArrayOf(168, 158, 132),
                intArrayOf(112, 122, 106),
            )
            val inv = 1f / s
            for (y in 0 until s) {
                val v = y * inv
                for (x in 0 until s) {
                    val u = x * inv
                    val warp = PerlinNoise.tileable(u * 3f + 0.5f, v * 3f + 0.2f, 3, 3) * 0.14f
                    val n = PerlinNoise.tileableFbm(u + warp, v - warp, 3, 3, octaves = 3, gain = 0.5f)
                    val idx = when {
                        n < -0.22f -> 1
                        n < 0.04f -> 0
                        n < 0.26f -> 3
                        else -> 2
                    }
                    val c = cols[idx]
                    putRgb(buf, c[0], c[1], c[2])
                }
            }
        }
        foliage = makeTex(128) { buf, s ->
            val inv = 1f / s
            for (y in 0 until s) {
                val v = y * inv
                for (x in 0 until s) {
                    val u = x * inv
                    val canopy = PerlinNoise.tileableFbm(u, v, 4, 4, octaves = 3, gain = 0.56f)
                    val clump = PerlinNoise.tileableFbm(u + 0.31f, v + 0.17f, 10, 10, octaves = 3, gain = 0.58f)
                    val leaf = PerlinNoise.tileableFbm(u + 0.19f, v + 0.43f, 22, 22, octaves = 2, gain = 0.54f)
                    val blade = kotlin.math.abs(kotlin.math.sin((u * 18f + leaf * 1.4f + v * 6f) * 3.1415927f))
                    val micro = PerlinNoise.tileable(u * 32f, v * 32f, 32, 32)
                    // Deep dark occlusion gaps between leaf clusters vs bright sunlit upper tips
                    val pocket = ((0.22f - (canopy * 0.55f + clump * 0.45f)).coerceAtLeast(0f) * 2.6f).coerceIn(0f, 0.56f)
                    val highlight = ((clump * 0.45f + leaf * 0.55f) - 0.18f).coerceAtLeast(0f) * 1.55f
                    val vein = (blade - 0.5f) * 16f
                    val r = (106f + canopy * 34f + clump * 28f + leaf * 24f + highlight * 42f + vein * 0.65f + micro * 9f) * (1f - pocket)
                    val g = (154f + canopy * 46f + clump * 38f + leaf * 30f + highlight * 38f + vein + micro * 11f) * (1f - pocket * 0.88f)
                    val b = (78f + canopy * 22f + clump * 16f + leaf * 14f + highlight * 14f + vein * 0.35f + micro * 7f) * (1f - pocket)
                    putRgb(buf, r.toInt(), g.toInt(), b.toInt())
                }
            }
        }
        bark = makeTex(128) { buf, s ->
            val inv = 1f / s
            for (y in 0 until s) {
                val v = y * inv
                for (x in 0 until s) {
                    val u = x * inv
                    val ridge = PerlinNoise.tileableFbm(u, v * 0.5f, 12, 3, octaves = 4, gain = 0.55f)
                    val crack = kotlin.math.sin((u * 14f + ridge * 0.85f) * 6.2831855f)
                    val grain = PerlinNoise.tileable(u * 24f, v * 12f, 24, 12)
                    val moss = ((PerlinNoise.tileableFbm(u + 0.41f, v + 0.17f, 4, 4, octaves = 3, gain = 0.5f) - 0.24f) * 2.2f).coerceIn(0f, 0.45f)
                    val base = 126f + ridge * 42f + crack * 20f + grain * 10f
                    val r = base * (1f - moss * 0.42f) + 64f * moss
                    val g = base * 0.79f * (1f - moss * 0.12f) + 98f * moss
                    val b = base * 0.61f * (1f - moss * 0.35f) + 52f * moss
                    putRgb(buf, r.toInt(), g.toInt(), b.toInt())
                }
            }
        }
        // Fine metallic automotive clearcoat flake shimmer
        metalPaint = makeTex(64) { buf, s ->
            for (y in 0 until s) {
                for (x in 0 until s) {
                    val h = ((x * 73 + y * 139 + (x * y * 17)) and 0xFF)
                    val flake = if ((h and 31) == 0) 255 else 218 + (h % 26)
                    val panel = if (y == 0 || y == 63) -22 else 0
                    val v = (flake + panel).coerceIn(170, 255)
                    putRgb(buf, v, v, (v + 3).coerceIn(0, 255))
                }
            }
        }
        // Directional brushed stainless steel / aluminum
        brushedMetal = makeTex(64) { buf, s ->
            for (y in 0 until s) {
                val streak = ((y * 53 + (y xor 11) * 29) and 31) - 16
                for (x in 0 until s) {
                    val micro = (((x * 19 + y * 7) and 7) - 4)
                    val v = (206 + streak + micro).coerceIn(145, 248)
                    putRgb(buf, v - 2, v, (v + 5).coerceIn(0, 255))
                }
            }
        }
        // Deep molded rubber tire tread ribs
        tireTread = makeTex(64) { buf, s ->
            for (y in 0 until s) {
                for (x in 0 until s) {
                    val chevron = ((x + (if (y < s / 2) y else s - y)) % 8)
                    val groove = chevron < 2 || y % 16 == 0
                    val noise = (((x * 37 + y * 61) and 15) - 7)
                    val v = if (groove) 105 + noise else 178 + noise
                    putRgb(buf, v, v, v + 4)
                }
            }
        }
        // Slatted wooden cargo crate planks with Perlin wood grain & seams
        crateWood = makeTex(64) { buf, s ->
            val inv = 1f / s
            for (y in 0 until s) {
                val v = y * inv
                val seam = (y % 16 == 0) || (y % 16 == 1)
                for (x in 0 until s) {
                    val u = x * inv
                    val border = x < 3 || x > s - 4 || y < 3 || y > s - 4
                    val grain = (PerlinNoise.tileableFbm(u, v, 3, 12, octaves = 3, gain = 0.5f) * 22f +
                        sin(y * 0.4f) * 3f).toInt()
                    val nail = ((y % 16 == 8) && (x == 6 || x == s - 7))
                    when {
                        nail -> putRgb(buf, 88, 92, 98)
                        seam -> putRgb(buf, 78, 52, 32)
                        border -> putRgb(buf, 174, 128, 82)
                        else -> putRgb(buf, 196 + grain, 150 + grain, 98 + grain)
                    }
                }
            }
        }
        // Crisp radiator grille honeycomb/slat mesh
        grilleMesh = makeTex(64) { buf, s ->
            for (y in 0 until s) {
                val slat = (y % 8 < 3)
                for (x in 0 until s) {
                    val rib = (x % 12 < 2)
                    val v = if (slat || rib) 195 else 54
                    putRgb(buf, v, v, v + 6)
                }
            }
        }
        // Seamless 256x256 RGBA procedural PBR roughness & micro-cavity map:
        // R = natural/terrain/grass/mud roughness, G = stucco/asphalt/concrete roughness (with Worley crazing),
        // B = metal/paint wear roughness (scuffs + chipped primer), A = micro-cavity AO factor
        roughMap = makeTex(256, compress = false) { buf, s ->
            val inv = 1f / s
            for (y in 0 until s) {
                val v = y * inv
                for (x in 0 until s) {
                    val u = x * inv
                    val natN = PerlinNoise.tileableFbm(u, v, 4, 4, octaves = 4, gain = 0.56f)
                    val natTurb = PerlinNoise.turbulence(u * 6f, v * 6f, octaves = 3)
                    val urbN = PerlinNoise.tileableFbm(u + 0.29f, v + 0.43f, 6, 6, octaves = 4, gain = 0.54f)
                    val cracks = (1f - (PerlinNoise.worleyF2MinusF1(u, v, period = 7) / 0.11f).coerceIn(0f, 1f))
                    val metScuff = PerlinNoise.tileableFbm(u + 0.71f, v + 0.17f, 10, 3, octaves = 4, gain = 0.52f)
                    val chip = PerlinNoise.warpedFbm(u * 4f + 1.3f, v * 4f - 0.7f, octaves = 3, warpAmp = 0.45f)
                    val cavN = PerlinNoise.tileableFbm(u + 0.11f, v + 0.83f, 12, 12, octaves = 3, gain = 0.52f)
                    val chipMask = ((chip - 0.26f) / 0.24f).coerceIn(0f, 1f)
                    val r = (146f + natN * 78f + (natTurb - 0.4f) * 52f).toInt().coerceIn(32, 252)
                    val g = (142f + urbN * 74f + cracks * 46f).toInt().coerceIn(38, 250)
                    val b = (104f + metScuff * 66f + chipMask * 68f).toInt().coerceIn(22, 242)
                    val a = (206f + cavN * 48f - cracks * 64f - chipMask * 22f).toInt().coerceIn(96, 255)
                    buf.put(r.toByte())
                    buf.put(g.toByte())
                    buf.put(b.toByte())
                    buf.put(a.toByte())
                }
            }
        }

        // High-detail seamless 256x256 PBR terrain texture set (albedo + aligned normal/roughness/AO)
        val ts = 256
        val invT = 1f / ts
        val tn = ts * ts
        val crackGrid = 8
        val pebbleGrid = 12
        val crackPtsX = FloatArray(crackGrid * crackGrid)
        val crackPtsY = FloatArray(crackGrid * crackGrid)
        val pebPtsX = FloatArray(pebbleGrid * pebbleGrid)
        val pebPtsY = FloatArray(pebbleGrid * pebbleGrid)
        val pebTone = FloatArray(pebbleGrid * pebbleGrid)

        fun hash01(seed: Int): Float {
            var h = seed
            h = (h xor (h ushr 16)) * 0x45d9f3b
            h = (h xor (h ushr 16)) * 0x45d9f3b
            h = h xor (h ushr 16)
            return (h and 0x7FFFFF).toFloat() / 8388607f
        }

        for (cy in 0 until crackGrid) {
            for (cx in 0 until crackGrid) {
                val i = cy * crackGrid + cx
                crackPtsX[i] = cx + 0.16f + hash01(i * 31 + 7) * 0.68f
                crackPtsY[i] = cy + 0.16f + hash01(i * 31 + 19) * 0.68f
            }
        }
        for (cy in 0 until pebbleGrid) {
            for (cx in 0 until pebbleGrid) {
                val i = cy * pebbleGrid + cx
                pebPtsX[i] = cx + 0.18f + hash01(i * 53 + 11) * 0.64f
                pebPtsY[i] = cy + 0.18f + hash01(i * 53 + 29) * 0.64f
                pebTone[i] = 0.72f + hash01(i * 53 + 47) * 0.56f
            }
        }

        val hMap = FloatArray(tn)
        val rMap = FloatArray(tn)
        val grassBuf = ByteBuffer.allocateDirect(tn * 4)
        val dirtBuf = ByteBuffer.allocateDirect(tn * 4)
        val rockBuf = ByteBuffer.allocateDirect(tn * 4)

        for (y in 0 until ts) {
            val v = y * invT
            val row = y * ts
            for (x in 0 until ts) {
                val u = x * invT
                val idx = row + x

                val macro = PerlinNoise.tileableFbm(u, v, 4, 4, octaves = 3, gain = 0.52f)
                val mid = PerlinNoise.tileableFbm(u + 0.41f, v + 0.19f, 8, 8, octaves = 3, gain = 0.50f)
                val fine = PerlinNoise.tileable(u * 24f, v * 24f, 24, 24)
                val grit = (hash01(idx * 17 + 3) - 0.5f) * 2f

                // Fast wrapped Voronoi crack fissure distance (f2 - f1)
                val fxC = u * crackGrid
                val fyC = v * crackGrid
                val icx = fxC.toInt()
                val icy = fyC.toInt()
                var f1C = 9f
                var f2C = 9f
                for (oy in -1..1) {
                    val ny = (icy + oy + crackGrid) % crackGrid
                    val offY = (icy + oy) - ny
                    for (ox in -1..1) {
                        val nx = (icx + ox + crackGrid) % crackGrid
                        val offX = (icx + ox) - nx
                        val pi = ny * crackGrid + nx
                        val dx = (crackPtsX[pi] + offX) - fxC
                        val dy = (crackPtsY[pi] + offY) - fyC
                        val d = kotlin.math.sqrt(dx * dx + dy * dy)
                        if (d < f1C) {
                            f2C = f1C
                            f1C = d
                        } else if (d < f2C) {
                            f2C = d
                        }
                    }
                }
                val edgeCrack = (f2C - f1C).coerceIn(0f, 1f)
                val crackMask = (1f - (edgeCrack / 0.085f).coerceIn(0f, 1f)) * (0.45f + 0.55f * (macro * 0.5f + 0.5f).coerceIn(0f, 1f))

                // Fast wrapped Voronoi rounded pebbles for gravel & soil grit
                val fxP = u * pebbleGrid
                val fyP = v * pebbleGrid
                val ipx = fxP.toInt()
                val ipy = fyP.toInt()
                var f1P = 9f
                var bestTone = 1f
                for (oy in -1..1) {
                    val ny = (ipy + oy + pebbleGrid) % pebbleGrid
                    val offY = (ipy + oy) - ny
                    for (ox in -1..1) {
                        val nx = (ipx + ox + pebbleGrid) % pebbleGrid
                        val offX = (ipx + ox) - nx
                        val pi = ny * pebbleGrid + nx
                        val dx = (pebPtsX[pi] + offX) - fxP
                        val dy = (pebPtsY[pi] + offY) - fyP
                        val d = kotlin.math.sqrt(dx * dx + dy * dy)
                        if (d < f1P) {
                            f1P = d
                            bestTone = pebTone[pi]
                        }
                    }
                }
                val pebbleDome = (1f - (f1P / 0.44f).coerceIn(0f, 1f)).let { it * (2f - it) }

                // 1. Small, even, natural grass turf (no large blotches that repeat as a tile grid)
                val turfA = PerlinNoise.tileableFbm(u + 0.13f, v + 0.29f, 16, 16, octaves = 3, gain = 0.48f)
                val turfB = PerlinNoise.tileable(u * 40f + 0.37f, v * 40f + 0.11f, 40, 40)
                // Fine criss-crossing directional blade strokes
                val blade1 = PerlinNoise.tileable(u * 48f + v * 12f, v * 16f, 48, 16)
                val blade2 = PerlinNoise.tileable(u * 16f, v * 48f - u * 12f, 16, 48)
                val bladeStr = (blade1 * 0.42f + blade2 * 0.38f + turfB * 0.20f)
                val clover = if (turfA > 0.22f && grit > 0.15f) (turfA - 0.22f) * 0.85f else 0f
                val dryStrand = if (turfB < -0.24f && grit > 0.32f) 1f else 0f
                var gR = 90f + turfA * 11f + bladeStr * 15f + grit * 9f + dryStrand * 30f - clover * 10f
                var gG = 126f + turfA * 13f + bladeStr * 18f + grit * 10f + dryStrand * 17f + clover * 8f
                var gB = 56f + turfA * 7f + bladeStr * 9f + grit * 5f + dryStrand * 6f - clover * 8f
                // Subtle fine root cavity micro-AO without large dark patches
                val rootAo = (0.87f + 0.13f * (bladeStr * 0.5f + 0.5f).coerceIn(0f, 1f))
                gR *= rootAo; gG *= rootAo; gB *= rootAo
                putRgb(grassBuf, gR.toInt(), gG.toInt(), gB.toInt())

                // 2. Earthy dirt + dry mud cracks + occasional tiny dry-leaf & pebble flecks
                val soilVar = (macro * 0.55f + mid * 0.45f)
                val leafFleck = if (pebbleDome > 0.72f && bestTone > 1.12f && macro > -0.08f) 0.55f else 0f
                val smallPebble = if (pebbleDome > 0.60f && bestTone < 0.88f) 0.45f else 0f
                var dR = 136f + soilVar * 32f + fine * 14f + grit * 8f
                var dG = 104f + soilVar * 26f + fine * 11f + grit * 6f
                var dB = 72f + soilVar * 18f + fine * 8f + grit * 5f
                if (leafFleck > 0f) {
                    dR = dR * (1f - leafFleck) + 168f * leafFleck
                    dG = dG * (1f - leafFleck) + 114f * leafFleck
                    dB = dB * (1f - leafFleck) + 54f * leafFleck
                }
                if (smallPebble > 0f) {
                    val pv = 148f * bestTone
                    dR = dR * (1f - smallPebble) + pv * smallPebble
                    dG = dG * (1f - smallPebble) + (pv - 4f) * smallPebble
                    dB = dB * (1f - smallPebble) + (pv - 10f) * smallPebble
                }
                // Darken cracked soil fissures sharply
                val crackDark = 1f - crackMask * 0.62f
                dR *= crackDark; dG *= crackDark; dB *= crackDark
                putRgb(dirtBuf, dR.toInt(), dG.toInt(), dB.toInt())

                // 3. Gravel, pebbles & crushed stone albedo
                val baseStone = (118f + macro * 28f + mid * 18f + fine * 14f + grit * 9f) * bestTone
                val creviceDark = 0.56f + 0.44f * pebbleDome
                val warmShift = (bestTone - 0.96f) * 26f
                val rR = (baseStone + warmShift * 0.8f) * creviceDark
                val rG = (baseStone + warmShift * 0.3f - 1f) * creviceDark
                val rB = (baseStone - warmShift * 0.5f - 5f) * creviceDark
                putRgb(rockBuf, rR.toInt(), rG.toInt(), rB.toInt())

                // Combined physical height & roughness map (aligned cracks, pebbles & clods)
                val h = (0.48f + macro * 0.16f + mid * 0.12f + fine * 0.08f + pebbleDome * 0.28f - crackMask * 0.40f + grit * 0.03f)
                    .coerceIn(0f, 1f)
                hMap[idx] = h
                val rough = (0.86f - pebbleDome * 0.24f + crackMask * 0.12f + macro * 0.08f - grit * 0.03f)
                    .coerceIn(0.36f, 0.98f)
                rMap[idx] = rough
            }
        }

        terrainGrass = uploadRgb565Mip(ts, grassBuf)
        terrainDirt = uploadRgb565Mip(ts, dirtBuf)
        terrainRock = uploadRgb565Mip(ts, rockBuf)
        onProgress(0.46f, "Generating terrain normal maps...")

        // Sobel tangent-space normal map + B=roughness + A=height/cavity AO
        val normBuf = ByteBuffer.allocateDirect(tn * 4)
        val nStrength = 4.2f
        for (y in 0 until ts) {
            val ym = ((y - 1 + ts) % ts) * ts
            val y0 = y * ts
            val yp = ((y + 1) % ts) * ts
            for (x in 0 until ts) {
                val xm = (x - 1 + ts) % ts
                val xp = (x + 1) % ts
                val hL = hMap[y0 + xm]
                val hR = hMap[y0 + xp]
                val hD = hMap[ym + x]
                val hU = hMap[yp + x]
                val hDL = hMap[ym + xm]; val hDR = hMap[ym + xp]
                val hUL = hMap[yp + xm]; val hUR = hMap[yp + xp]
                val dx = ((hR - hL) * 2f + (hUR - hUL) + (hDR - hDL)) * nStrength
                val dy = ((hU - hD) * 2f + (hUR - hDR) + (hUL - hDL)) * nStrength
                var nx = -dx
                var ny = -dy
                var nz = 1f
                val nl = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
                nx /= nl; ny /= nl; nz /= nl
                val idx = y0 + x
                normBuf.put(((nx * 0.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte())
                normBuf.put(((ny * 0.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte())
                normBuf.put((rMap[idx] * 255f).toInt().coerceIn(0, 255).toByte())
                normBuf.put((hMap[idx] * 255f).toInt().coerceIn(0, 255).toByte())
            }
        }
        terrainNormRough = uploadRgbaMip(ts, normBuf)

        // Seamless 256x256 asphalt road normal (RG), physical roughness (B), cavity AO (A)
        val roadH = FloatArray(tn)
        val roadR = FloatArray(tn)
        val roadGrid = 7
        val rpx = FloatArray(roadGrid * roadGrid)
        val rpy = FloatArray(roadGrid * roadGrid)
        for (i in rpx.indices) {
            rpx[i] = (i % roadGrid) + 0.16f + hash01(i * 41 + 13) * 0.68f
            rpy[i] = (i / roadGrid) + 0.16f + hash01(i * 41 + 29) * 0.68f
        }
        for (y in 0 until ts) {
            val v = y * invT
            val row = y * ts
            for (x in 0 until ts) {
                val u = x * invT
                val idx = row + x
                val wear = PerlinNoise.tileableFbm(u, v, 4, 4, octaves = 4, gain = 0.52f)
                val grain = PerlinNoise.tileable(u * 36f, v * 36f, 36, 36)
                val micro = (hash01(idx * 23 + 11) - 0.5f) * 2f

                val fx = u * roadGrid; val fy = v * roadGrid
                val ix = fx.toInt(); val iy = fy.toInt()
                var f1 = 9f; var f2 = 9f
                for (oy in -1..1) {
                    val ny = (iy + oy + roadGrid) % roadGrid
                    val offY = (iy + oy) - ny
                    for (ox in -1..1) {
                        val nx = (ix + ox + roadGrid) % roadGrid
                        val offX = (ix + ox) - nx
                        val pi = ny * roadGrid + nx
                        val dx = (rpx[pi] + offX) - fx
                        val dy = (rpy[pi] + offY) - fy
                        val d = kotlin.math.sqrt(dx * dx + dy * dy)
                        if (d < f1) { f2 = f1; f1 = d } else if (d < f2) { f2 = d }
                    }
                }
                val crack = (1f - ((f2 - f1) / 0.068f).coerceIn(0f, 1f)) * (0.35f + 0.65f * (wear * 0.5f + 0.5f))
                val h = (0.56f + wear * 0.14f + grain * 0.16f + micro * 0.06f - crack * 0.46f).coerceIn(0f, 1f)
                roadH[idx] = h
                roadR[idx] = (0.91f + wear * 0.04f - grain * 0.03f + crack * 0.04f).coerceIn(0.86f, 0.99f)
            }
        }
        val roadNormBuf = ByteBuffer.allocateDirect(tn * 4)
        for (y in 0 until ts) {
            val ym = ((y - 1 + ts) % ts) * ts
            val y0 = y * ts
            val yp = ((y + 1) % ts) * ts
            for (x in 0 until ts) {
                val xm = (x - 1 + ts) % ts
                val xp = (x + 1) % ts
                val dx = ((roadH[y0 + xp] - roadH[y0 + xm]) * 2f + (roadH[yp + xp] - roadH[yp + xm]) + (roadH[ym + xp] - roadH[ym + xm])) * 3.8f
                val dy = ((roadH[yp + x] - roadH[ym + x]) * 2f + (roadH[yp + xp] - roadH[ym + xp]) + (roadH[yp + xm] - roadH[ym + xm])) * 3.8f
                var nx = -dx; var ny = -dy; var nz = 1f
                val nl = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
                nx /= nl; ny /= nl; nz /= nl
                val idx = y0 + x
                roadNormBuf.put(((nx * 0.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte())
                roadNormBuf.put(((ny * 0.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte())
                roadNormBuf.put((roadR[idx] * 255f).toInt().coerceIn(0, 255).toByte())
                roadNormBuf.put((roadH[idx] * 255f).toInt().coerceIn(0, 255).toByte())
            }
        }
        roadNormRough = uploadRgbaMip(ts, roadNormBuf)

        // Weathered poured concrete with expansion joints, aggregate grit, water stains & grime
        concrete = makeTex(256) { buf, s ->
            val inv = 1f / s
            for (y in 0 until s) {
                val v = y * inv
                val hJoint = (y % 64 < 2)
                for (x in 0 until s) {
                    val u = x * inv
                    val vJoint = (x % 128 < 2)
                    val mottle = PerlinNoise.tileableFbm(u, v, 5, 5, octaves = 4, gain = 0.54f)
                    val fine = PerlinNoise.tileable(u * 28f, v * 28f, 28, 28)
                    val stain = PerlinNoise.tileableFbm(u + 0.17f, v * 0.5f, 8, 2, octaves = 3, gain = 0.52f)
                    val base = 178f + mottle * 28f + fine * 14f - ((stain - 0.10f).coerceAtLeast(0f) * 52f)
                    val jointDark = if (hJoint || vJoint) 0.62f else 1f
                    val r = base * jointDark
                    val g = (base - 2f) * jointDark
                    val b = (base - 6f) * jointDark
                    putRgb(buf, r.toInt(), g.toInt(), b.toInt())
                }
            }
        }

        // Weathered masonry brick wall with recessed sandy mortar, varied brick tones & soot staining
        brick = makeTex(256) { buf, s ->
            val inv = 1f / s
            val rows = 8
            val cols = 4
            val rowH = s / rows
            val colW = s / cols
            for (y in 0 until s) {
                val v = y * inv
                val rIdx = y / rowH
                val ry = y % rowH
                val hMortar = ry < 3 || ry == rowH - 1
                val shift = if (rIdx and 1 == 1) colW / 2 else 0
                for (x in 0 until s) {
                    val u = x * inv
                    val sx = (x + shift) % s
                    val cIdx = sx / colW
                    val rx = sx % colW
                    val vMortar = rx < 3 || rx == colW - 1
                    val grime = PerlinNoise.tileableFbm(u, v, 4, 4, octaves = 3, gain = 0.52f)
                    val grain = PerlinNoise.tileable(u * 32f, v * 32f, 32, 32)
                    if (hMortar || vMortar) {
                        val m = 152f + grime * 22f + grain * 10f
                        putRgb(buf, m.toInt(), (m - 6f).toInt(), (m - 16f).toInt())
                    } else {
                        val id = rIdx * 17 + cIdx * 31
                        val tone = 0.78f + hash01(id + 7) * 0.42f
                        val warm = (hash01(id + 19) - 0.5f) * 32f
                        val damp = ((grime - 0.12f).coerceAtLeast(0f) * 0.45f)
                        val r = (168f * tone + warm + grain * 14f) * (1f - damp)
                        val g = (88f * tone + warm * 0.3f + grain * 10f) * (1f - damp)
                        val b = (66f * tone - warm * 0.2f + grain * 8f) * (1f - damp)
                        putRgb(buf, r.toInt(), g.toInt(), b.toInt())
                    }
                }
            }
        }

        // Ribbed corrugated sheet metal with realistic rust streaks, oxidation & bolt rivets
        corrugatedMetal = makeTex(128) { buf, s ->
            val inv = 1f / s
            for (y in 0 until s) {
                val v = y * inv
                val seam = (y % 64 < 2)
                for (x in 0 until s) {
                    val u = x * inv
                    val wave = kotlin.math.sin(u * 6.2831855f * 16f)
                    val ribLight = 186f + wave * 42f
                    val rustN = PerlinNoise.tileableFbm(u + 0.23f, v * 0.65f, 4, 3, octaves = 4, gain = 0.56f)
                    val rustMask = ((rustN - 0.08f) / 0.36f).coerceIn(0f, 1f)
                    val grit = PerlinNoise.tileable(u * 24f, v * 24f, 24, 24) * 14f
                    val rivet = (y % 64 == 6 || y % 64 == 58) && (x % 16 == 4)
                    var r = ribLight + grit
                    var g = ribLight + grit
                    var b = ribLight + 6f + grit
                    if (rustMask > 0f) {
                        val rR = (138f + wave * 18f)
                        val rG = (66f + wave * 10f)
                        val rB = (36f + wave * 6f)
                        r = r * (1f - rustMask) + rR * rustMask
                        g = g * (1f - rustMask) + rG * rustMask
                        b = b * (1f - rustMask) + rB * rustMask
                    }
                    if (seam) { r *= 0.55f; g *= 0.55f; b *= 0.55f }
                    if (rivet) { r *= 0.72f; g *= 0.70f; b *= 0.68f }
                    putRgb(buf, r.toInt(), g.toInt(), b.toInt())
                }
            }
        }
        onProgress(0.58f, "Textures ready")
    }

    private fun putRgb(buf: ByteBuffer, r: Int, g: Int, b: Int) {
        buf.put(r.coerceIn(0, 255).toByte())
        buf.put(g.coerceIn(0, 255).toByte())
        buf.put(b.coerceIn(0, 255).toByte())
        buf.put(0xFF.toByte())
    }

    private fun makeTex(size: Int, compress: Boolean = true, fill: (ByteBuffer, Int) -> Unit): Int {
        val buf = ByteBuffer.allocateDirect(size * size * 4)
        fill(buf, size)
        return if (compress) uploadRgb565Mip(size, buf) else uploadRgbaMip(size, buf)
    }

    /**
     * Core OpenGL ES 2.0 RGB565 texture compression: halves VRAM and sampling bandwidth
     * across 100% of Android devices with zero extension risk or black-screen failures.
     */
    private fun uploadRgb565Mip(size: Int, rgbaBuf: ByteBuffer): Int {
        val pixels = size * size
        val packed = ByteBuffer.allocateDirect(pixels * 2).order(java.nio.ByteOrder.nativeOrder())
        val shorts = packed.asShortBuffer()
        for (i in 0 until pixels) {
            val base = i * 4
            val r = (rgbaBuf.get(base).toInt() and 0xFF) ushr 3
            val g = (rgbaBuf.get(base + 1).toInt() and 0xFF) ushr 2
            val b = (rgbaBuf.get(base + 2).toInt() and 0xFF) ushr 3
            shorts.put(((r shl 11) or (g shl 5) or b).toShort())
        }
        packed.position(0)
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 2)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGB,
            size, size, 0, GLES20.GL_RGB, GLES20.GL_UNSIGNED_SHORT_5_6_5, packed,
        )
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        if (maxAnisotropy > 1f) {
            GLES20.glTexParameterf(GLES20.GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT, maxAnisotropy)
        }
        return id
    }

    private fun uploadRgbaMip(size: Int, buf: ByteBuffer): Int {
        buf.position(0)
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
            size, size, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf,
        )
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        if (maxAnisotropy > 1f) {
            GLES20.glTexParameterf(GLES20.GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT, maxAnisotropy)
        }
        return id
    }

    private fun queryMaxAnisotropy(): Float = try {
        val exts = GLES20.glGetString(GLES20.GL_EXTENSIONS).orEmpty()
        if (exts.contains("GL_EXT_texture_filter_anisotropic")) {
            val out = FloatArray(1)
            GLES20.glGetFloatv(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT, out, 0)
            out[0].coerceIn(1f, 4f)
        } else {
            1f
        }
    } catch (_: Throwable) {
        1f
    }

    companion object {
        private const val GL_TEXTURE_MAX_ANISOTROPY_EXT = 0x84FE
        private const val GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT = 0x84FF
    }
}
