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
