package com.example.render

import android.opengl.GLES20
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates crisp procedural textures directly into RGBA byte buffers
 * (no Bitmap/Canvas overhead) so GL initialization completes in <2ms
 * even on software emulators.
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

    init {
        grass = makeTex(64) { buf, s ->
            val cols = arrayOf(
                intArrayOf(108, 136, 74),
                intArrayOf(136, 160, 92),
                intArrayOf(148, 152, 88),
                intArrayOf(94, 122, 68),
                intArrayOf(156, 142, 98),
            )
            for (y in 0 until s) {
                for (x in 0 until s) {
                    val h = ((x * 37 + y * 53 + (x xor y) * 13) and 0xFF)
                    val c = cols[h % 5]
                    val j = (h and 15) - 8
                    putRgb(buf, c[0] + j, c[1] + j, c[2] + j)
                }
            }
        }
        stucco = makeTex(64) { buf, s ->
            for (y in 0 until s) {
                val seam = (y % 16 == 0)
                for (x in 0 until s) {
                    val v = if (((x / 7 + y / 5) and 1) == 0) 208 else 224
                    val noise = (((x * 29 + y * 41) and 15) - 8)
                    val b = if (seam) v - 28 else v + noise
                    putRgb(buf, b, b - 2, b - 6)
                }
            }
        }
        container = makeTex(64) { buf, s ->
            for (y in 0 until s) {
                for (x in 0 until s) {
                    val m = x % 6
                    val v = when {
                        m < 2 -> 168
                        m < 4 -> 240
                        else -> 212
                    }
                    putRgb(buf, v, v, v + 2)
                }
            }
        }
        asphalt = makeTex(64) { buf, s ->
            for (y in 0 until s) {
                for (x in 0 until s) {
                    val h = (x * 31 + y * 59 + ((x * y) and 63)) and 0xFF
                    val v = 58 + (h % 44)
                    putRgb(buf, v, v, v + 3)
                }
            }
        }
        camo = makeTex(64) { buf, s ->
            val cols = arrayOf(
                intArrayOf(86, 102, 82),
                intArrayOf(62, 68, 60),
                intArrayOf(168, 158, 132),
                intArrayOf(112, 122, 106),
            )
            for (y in 0 until s) {
                for (x in 0 until s) {
                    val wx = x * 0.19f
                    val wy = y * 0.19f
                    val n = sin(wx + cos(wy * 1.2f)) + cos(wy - sin(wx * 0.9f))
                    val idx = when {
                        n < -0.6f -> 1
                        n < 0.15f -> 0
                        n < 0.8f -> 3
                        else -> 2
                    }
                    val c = cols[idx]
                    putRgb(buf, c[0], c[1], c[2])
                }
            }
        }
        foliage = makeTex(64) { buf, s ->
            val cols = arrayOf(
                intArrayOf(88, 120, 74),
                intArrayOf(162, 192, 128),
                intArrayOf(112, 146, 92),
            )
            for (y in 0 until s) {
                for (x in 0 until s) {
                    val h = ((x * 43 + y * 29 + (x * 3 xor y * 5)) and 0xFF)
                    val c = cols[h % 3]
                    val j = (h and 15) - 7
                    putRgb(buf, c[0] + j, c[1] + j, c[2] + j)
                }
            }
        }
        bark = makeTex(32) { buf, s ->
            for (y in 0 until s) {
                for (x in 0 until s) {
                    val stripe = (x * 7 + (y and 3)) % 55
                    val v = 112 + stripe
                    putRgb(buf, v, (v * 0.82f).toInt(), (v * 0.65f).toInt())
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
        // Slatted wooden cargo crate planks with grain & seams
        crateWood = makeTex(64) { buf, s ->
            for (y in 0 until s) {
                val seam = (y % 16 == 0) || (y % 16 == 1)
                for (x in 0 until s) {
                    val border = x < 3 || x > s - 4 || y < 3 || y > s - 4
                    val grain = ((x * 5 + sin(y * 0.4f) * 6f).toInt() and 15) - 8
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
