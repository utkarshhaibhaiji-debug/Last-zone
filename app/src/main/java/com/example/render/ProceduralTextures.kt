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
class ProceduralTextures {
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

    init {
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
        stucco = makeTex(128) { buf, s ->
            val inv = 1f / s
            for (y in 0 until s) {
                val v = y * inv
                val seam = (y % 32 == 0)
                for (x in 0 until s) {
                    val u = x * inv
                    val mottle = PerlinNoise.tileableFbm(u, v, 4, 4, octaves = 4, gain = 0.54f)
                    val grit = PerlinNoise.tileable(u * 20f, v * 20f, 20, 20)
                    val base = 212f + mottle * 24f + grit * 12f + if (seam) -28f else 0f
                    putRgb(buf, base.toInt(), (base - 2f).toInt(), (base - 7f).toInt())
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
        asphalt = makeTex(128) { buf, s ->
            val inv = 1f / s
            for (y in 0 until s) {
                val v = y * inv
                for (x in 0 until s) {
                    val u = x * inv
                    val wear = PerlinNoise.tileableFbm(u, v, 4, 4, octaves = 3, gain = 0.52f)
                    val grain = PerlinNoise.tileable(u * 32f, v * 32f, 32, 32)
                    val speckle = (((x * 31 + y * 59 + ((x * y) and 63)) and 15) - 7) * 0.8f
                    val valF = 76f + wear * 22f + grain * 18f + speckle
                    val c = valF.toInt()
                    putRgb(buf, c, c, c + 4)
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
                    val cluster = PerlinNoise.tileableFbm(u, v, 5, 5, octaves = 4, gain = 0.55f)
                    val leaf = PerlinNoise.tileable(u * 20f, v * 20f, 20, 20)
                    val r = 114f + cluster * 42f + leaf * 22f
                    val g = 148f + cluster * 46f + leaf * 24f
                    val b = 90f + cluster * 28f + leaf * 14f
                    putRgb(buf, r.toInt(), g.toInt(), b.toInt())
                }
            }
        }
        bark = makeTex(64) { buf, s ->
            val inv = 1f / s
            for (y in 0 until s) {
                val v = y * inv
                for (x in 0 until s) {
                    val u = x * inv
                    val furrow = PerlinNoise.tileableFbm(u, v, 10, 3, octaves = 3, gain = 0.5f)
                    val c = (132f + furrow * 48f).toInt()
                    putRgb(buf, c, (c * 0.80f).toInt(), (c * 0.62f).toInt())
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
        // Seamless RGBA Perlin PBR roughness & micro-cavity map:
        // R = natural/terrain/grass roughness, G = stucco/asphalt/concrete roughness,
        // B = metal/paint wear roughness, A = micro-cavity AO factor
        roughMap = makeTex(128) { buf, s ->
            val inv = 1f / s
            for (y in 0 until s) {
                val v = y * inv
                for (x in 0 until s) {
                    val u = x * inv
                    val natN = PerlinNoise.tileableFbm(u, v, 4, 4, octaves = 4, gain = 0.55f)
                    val urbN = PerlinNoise.tileableFbm(u + 0.29f, v + 0.43f, 6, 6, octaves = 4, gain = 0.52f)
                    val metN = PerlinNoise.tileableFbm(u + 0.71f, v + 0.17f, 8, 3, octaves = 3, gain = 0.50f)
                    val cavN = PerlinNoise.tileableFbm(u + 0.11f, v + 0.83f, 10, 10, octaves = 3, gain = 0.52f)
                    val r = (152f + natN * 92f).toInt().coerceIn(28, 252)
                    val g = (146f + urbN * 88f).toInt().coerceIn(34, 248)
                    val b = (118f + metN * 82f).toInt().coerceIn(24, 236)
                    val a = (198f + cavN * 56f).toInt().coerceIn(110, 255)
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

                // 1. Patchy meadow grass albedo (deep clover green, olive tufts, dry straw flecks)
                val patchT = (macro * 0.5f + 0.5f).coerceIn(0f, 1f)
                val bladeStr = (fine * 0.65f + grit * 0.35f)
                val clover = if (mid > 0.24f) (mid - 0.24f) * 1.1f else 0f
                val dryStrand = if (mid < -0.20f && fine > 0.10f) 1f else 0f
                var gR = 72f + patchT * 42f + bladeStr * 22f + dryStrand * 44f - clover * 16f
                var gG = 114f + patchT * 36f + bladeStr * 26f + dryStrand * 24f + clover * 10f
                var gB = 46f + patchT * 18f + bladeStr * 12f + dryStrand * 10f - clover * 12f
                // Subtle dark root cavity micro-AO between clumps
                val rootAo = (0.76f + 0.24f * (fine * 0.5f + 0.5f).coerceIn(0f, 1f))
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

        terrainGrass = uploadRgbaMip(ts, grassBuf)
        terrainDirt = uploadRgbaMip(ts, dirtBuf)
        terrainRock = uploadRgbaMip(ts, rockBuf)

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
    }

    private fun putRgb(buf: ByteBuffer, r: Int, g: Int, b: Int) {
        buf.put(r.coerceIn(0, 255).toByte())
        buf.put(g.coerceIn(0, 255).toByte())
        buf.put(b.coerceIn(0, 255).toByte())
        buf.put(0xFF.toByte())
    }

    private fun makeTex(size: Int, fill: (ByteBuffer, Int) -> Unit): Int {
        val buf = ByteBuffer.allocateDirect(size * size * 4)
        fill(buf, size)
        return uploadRgbaMip(size, buf)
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
        return id
    }
}
