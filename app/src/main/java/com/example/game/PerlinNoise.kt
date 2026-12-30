package com.example.game

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Deterministic, zero-allocation 2D gradient Perlin noise and fractional Brownian motion (fBM)
 * shared by terrain physics, GI lightmap generation, grass scattering, and procedural textures.
 * Supports both continuous world coordinates and seamlessly wrapping tileable noise.
 */
object PerlinNoise {
    private val perm = IntArray(512)
    private val gradX = FloatArray(16)
    private val gradY = FloatArray(16)

    init {
        // Seeded Fisher-Yates shuffle for deterministic island layout across every session
        val base = IntArray(256) { it }
        var state = 0x5EED_4A91.toInt()
        for (i in 255 downTo 1) {
            state = state * 1664525 + 1013904223
            val j = ((state ushr 1) % (i + 1))
            val tmp = base[i]
            base[i] = base[j]
            base[j] = tmp
        }
        for (i in 0 until 512) {
            perm[i] = base[i and 255]
        }
        // 16 evenly distributed unit gradients remove diagonal/axis bias
        for (i in 0 until 16) {
            val a = i * 0.3926991f // 2*PI / 16
            gradX[i] = cos(a)
            gradY[i] = sin(a)
        }
    }

    private fun fade(t: Float): Float = t * t * t * (t * (t * 6f - 15f) + 10f)

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun grad(hash: Int, dx: Float, dy: Float): Float {
        val g = hash and 15
        return gradX[g] * dx + gradY[g] * dy
    }

    private fun wrapMod(v: Int, period: Int): Int {
        val m = v % period
        return if (m < 0) m + period else m
    }

    /** Continuous 2D Perlin gradient noise roughly in [-1, 1]. */
    fun noise(x: Float, y: Float): Float {
        val fx = floor(x)
        val fy = floor(y)
        val ix = fx.toInt() and 255
        val iy = fy.toInt() and 255
        val dx = x - fx
        val dy = y - fy
        val u = fade(dx)
        val v = fade(dy)

        val aa = perm[perm[ix] + iy]
        val ab = perm[perm[ix] + iy + 1]
        val ba = perm[perm[ix + 1] + iy]
        val bb = perm[perm[ix + 1] + iy + 1]

        val x1 = lerp(grad(aa, dx, dy), grad(ba, dx - 1f, dy), u)
        val x2 = lerp(grad(ab, dx, dy - 1f), grad(bb, dx - 1f, dy - 1f), u)
        return lerp(x1, x2, v)
    }

    /** Seamlessly tiling periodic 2D Perlin noise for repeating procedural textures. */
    fun tileable(x: Float, y: Float, periodX: Int, periodY: Int): Float {
        val fx = floor(x)
        val fy = floor(y)
        val px = periodX.coerceAtLeast(1)
        val py = periodY.coerceAtLeast(1)
        val ix0 = wrapMod(fx.toInt(), px) and 255
        val iy0 = wrapMod(fy.toInt(), py) and 255
        val ix1 = wrapMod(fx.toInt() + 1, px) and 255
        val iy1 = wrapMod(fy.toInt() + 1, py) and 255
        val dx = x - fx
        val dy = y - fy
        val u = fade(dx)
        val v = fade(dy)

        val aa = perm[perm[ix0] + iy0]
        val ab = perm[perm[ix0] + iy1]
        val ba = perm[perm[ix1] + iy0]
        val bb = perm[perm[ix1] + iy1]

        val x1 = lerp(grad(aa, dx, dy), grad(ba, dx - 1f, dy), u)
        val x2 = lerp(grad(ab, dx, dy - 1f), grad(bb, dx - 1f, dy - 1f), u)
        return lerp(x1, x2, v)
    }

    /** Multi-octave fractional Brownian motion (fBM) normalized roughly to [-1, 1]. */
    fun fbm(
        x: Float,
        y: Float,
        octaves: Int = 5,
        lacunarity: Float = 2.04f,
        gain: Float = 0.50f,
    ): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var norm = 0f
        for (i in 0 until octaves) {
            sum += noise(x * freq + i * 17.3f, y * freq - i * 11.7f) * amp
            norm += amp
            freq *= lacunarity
            amp *= gain
        }
        return if (norm > 0f) sum / norm else 0f
    }

    /** Ridged multifractal Perlin noise in [0, 1] for crisp natural crests and saddles. */
    fun ridged(
        x: Float,
        y: Float,
        octaves: Int = 3,
        lacunarity: Float = 2.12f,
        gain: Float = 0.46f,
    ): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var norm = 0f
        for (i in 0 until octaves) {
            val n = 1f - abs(noise(x * freq - i * 9.1f, y * freq + i * 14.6f))
            sum += (n * n) * amp
            norm += amp
            freq *= lacunarity
            amp *= gain
        }
        return if (norm > 0f) (sum / norm).coerceIn(0f, 1f) else 0f
    }

    /** Seamlessly tiling multi-octave fBM for repeating textures in roughly [-1, 1]. */
    fun tileableFbm(
        u: Float,
        v: Float,
        basePeriodX: Int,
        basePeriodY: Int = basePeriodX,
        octaves: Int = 4,
        gain: Float = 0.5f,
    ): Float {
        var sum = 0f
        var amp = 0.5f
        var norm = 0f
        var px = basePeriodX
        var py = basePeriodY
        for (i in 0 until octaves) {
            sum += tileable(u * px, v * py, px, py) * amp
            norm += amp
            px *= 2
            py *= 2
            amp *= gain
        }
        return if (norm > 0f) sum / norm else 0f
    }

    /** Domain-warped multi-octave fBM for organic weathering, dust, and paint wear. */
    fun warpedFbm(
        x: Float,
        y: Float,
        octaves: Int = 4,
        warpAmp: Float = 0.65f,
        gain: Float = 0.52f,
    ): Float {
        val wx = noise(x + 5.2f, y + 1.3f) * warpAmp
        val wy = noise(x - 1.7f, y + 9.4f) * warpAmp
        return fbm(x + wx, y + wy, octaves = octaves, gain = gain)
    }

    /** Absolute-value turbulence / billow noise in [0, 1] for rocky roughness and rust streaks. */
    fun turbulence(
        x: Float,
        y: Float,
        octaves: Int = 4,
        lacunarity: Float = 2.08f,
        gain: Float = 0.50f,
    ): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var norm = 0f
        for (i in 0 until octaves) {
            sum += abs(noise(x * freq + i * 13.7f, y * freq - i * 7.9f)) * amp
            norm += amp
            freq *= lacunarity
            amp *= gain
        }
        return if (norm > 0f) (sum / norm).coerceIn(0f, 1f) else 0f
    }

    /** Seamlessly tiling Worley/Voronoi edge distance (F2 - F1) in [0, 1] for cracks & cells. */
    fun worleyF2MinusF1(u: Float, v: Float, period: Int = 6): Float {
        val p = period.coerceAtLeast(1)
        val fx = u * p
        val fy = v * p
        val ix = floor(fx).toInt()
        val iy = floor(fy).toInt()
        var f1 = 9f
        var f2 = 9f
        for (oy in -1..1) {
            val cy = wrapMod(iy + oy, p)
            val offY = (iy + oy) - cy
            for (ox in -1..1) {
                val cx = wrapMod(ix + ox, p)
                val offX = (ix + ox) - cx
                val h = perm[(perm[cx and 255] + (cy and 255)) and 255]
                val h2 = perm[(h + 73) and 255]
                val jx = 0.14f + (h / 255f) * 0.72f
                val jy = 0.14f + (h2 / 255f) * 0.72f
                val dx = (cx + offX + jx) - fx
                val dy = (cy + offY + jy) - fy
                val d = kotlin.math.sqrt(dx * dx + dy * dy)
                if (d < f1) {
                    f2 = f1
                    f1 = d
                } else if (d < f2) {
                    f2 = d
                }
            }
        }
        return (f2 - f1).coerceIn(0f, 1f)
    }
}
