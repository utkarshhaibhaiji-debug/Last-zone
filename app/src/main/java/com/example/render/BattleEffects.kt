package com.example.render

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Lightweight OpenGL ES 2.0 atmospheric visual effects:
 *  - Soft radial puff texture for realistic dust, footstep puffs, smoke, and explosions
 *  - Additive sky god rays + gentle sun bloom (strictly in upper sky near sun, never around player)
 *  - Subtle ambient sunlit dust motes
 */
internal class BattleEffects {
    var softPuffTex = 0
        private set
    private var godRayProg = 0
    private var grAP = -1
    private var grUSunUv = -1
    private var grUStrength = -1
    private var grUTime = -1
    private var quadVbo = 0

    fun init(linkProgram: (String, String) -> Int) {
        softPuffTex = createSoftPuffTexture()
        try {
            godRayProg = linkProgram(GODRAY_VS, GODRAY_FS)
            grAP = GLES20.glGetAttribLocation(godRayProg, "p")
            grUSunUv = GLES20.glGetUniformLocation(godRayProg, "uSunUv")
            grUStrength = GLES20.glGetUniformLocation(godRayProg, "uStrength")
            grUTime = GLES20.glGetUniformLocation(godRayProg, "uTime")

            val verts = floatArrayOf(
                -1f, -1f,
                 1f, -1f,
                -1f,  1f,
                -1f,  1f,
                 1f, -1f,
                 1f,  1f,
            )
            val bb = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            bb.put(verts).position(0)
            val vbos = IntArray(1)
            GLES20.glGenBuffers(1, vbos, 0)
            quadVbo = vbos[0]
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVbo)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, verts.size * 4, bb, GLES20.GL_STATIC_DRAW)
        } catch (_: Throwable) {
            godRayProg = 0
        }
    }

    private fun createSoftPuffTexture(): Int {
        val s = 64
        val buf = ByteBuffer.allocateDirect(s * s * 4)
        for (y in 0 until s) {
            val v = (y.toFloat() / (s - 1)) * 2f - 1f
            for (x in 0 until s) {
                val u = (x.toFloat() / (s - 1)) * 2f - 1f
                val d = hypot(u, v).coerceIn(0f, 1.4f)
                val falloff = max(0f, 1f - d)
                val softA = falloff * falloff * (3f - 2f * falloff)
                val wisp = 0.86f + 0.14f * sin(u * 5.2f + v * 3.7f)
                val a = (softA * wisp * 255f).toInt().coerceIn(0, 255)
                buf.put(0xFF.toByte())
                buf.put(0xFF.toByte())
                buf.put(0xFF.toByte())
                buf.put(a.toByte())
            }
        }
        buf.position(0)
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, s, s, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return id
    }

    /**
     * Renders soft additive sky god-rays + gentle warm atmospheric sun bloom strictly when
     * the camera looks toward the sun in the upper sky (never creates a bright circle on
     * the ground or around the player, and never darkens the edges).
     */
    fun drawSkyGodRays(
        skyVpMat: FloatArray,
        sunX: Float, sunY: Float, sunZ: Float,
        camFx: Float, camFy: Float, camFz: Float,
        worldT: Float,
        strengthMult: Float,
    ) {
        if (godRayProg == 0 || quadVbo == 0 || strengthMult <= 0.01f) return
        val sunLen = hypot(hypot(sunX, sunY), sunZ).coerceAtLeast(0.001f)
        val sx = sunX / sunLen; val sy = sunY / sunLen; val sz = sunZ / sunLen
        val dot = sx * camFx + sy * camFy + sz * camFz
        if (dot <= 0.25f) return

        // Project sun direction onto NDC using skyVpMat (zero translation)
        val cx = skyVpMat[0] * sx + skyVpMat[4] * sy + skyVpMat[8] * sz + skyVpMat[12]
        val cy = skyVpMat[1] * sx + skyVpMat[5] * sy + skyVpMat[9] * sz + skyVpMat[13]
        val cw = skyVpMat[3] * sx + skyVpMat[7] * sy + skyVpMat[11] * sz + skyVpMat[15]
        if (cw <= 0.05f) return
        val uvX = (cx / cw) * 0.5f + 0.5f
        val uvY = (cy / cw) * 0.5f + 0.5f
        // Fade cleanly if sun sits low or offscreen so ground stays totally even
        if (uvY < 0.36f || uvX < -0.35f || uvX > 1.35f || uvY > 1.45f) return

        val heightFade = ((uvY - 0.36f) / 0.28f).coerceIn(0f, 1f)
        val alignFade = ((dot - 0.25f) / 0.65f).coerceIn(0f, 1f)
        val strength = alignFade * alignFade * heightFade * 0.30f * strengthMult
        if (strength < 0.006f) return

        GLES20.glUseProgram(godRayProg)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quadVbo)
        if (grAP >= 0) {
            GLES20.glEnableVertexAttribArray(grAP)
            GLES20.glVertexAttribPointer(grAP, 2, GLES20.GL_FLOAT, false, 8, 0)
        }
        GLES20.glUniform2f(grUSunUv, uvX, uvY)
        GLES20.glUniform1f(grUStrength, strength)
        GLES20.glUniform1f(grUTime, worldT)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)

        if (grAP >= 0) GLES20.glDisableVertexAttribArray(grAP)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    companion object {
        internal const val GODRAY_VS =
            "attribute vec2 p;varying vec2 vUv;void main(){vUv=p*0.5+0.5;gl_Position=vec4(p,0.0,1.0);}"

        internal const val GODRAY_FS =
            "precision mediump float;varying vec2 vUv;" +
            "uniform vec2 uSunUv;uniform float uStrength,uTime;" +
            "void main(){" +
            // Strictly upper-screen sky shafts; fades completely before reaching the horizon/ground
            "float skyMask=smoothstep(0.28,0.68,vUv.y);" +
            "vec2 dv=vUv-uSunUv;float dist=length(dv);" +
            "float ang=atan(dv.y,dv.x);" +
            "float ray1=sin(ang*8.0+uTime*0.16)*0.5+0.5;" +
            "float ray2=cos(ang*14.0-uTime*0.10)*0.5+0.5;" +
            "float ray3=sin(ang*21.0+uTime*0.07)*0.5+0.5;" +
            "float shafts=pow(ray1*0.50+ray2*0.32+ray3*0.18,1.35);" +
            "float bloom=exp(-dist*3.2)*0.62;" +
            "float halo=exp(-dist*1.45)*0.24;" +
            "float glow=exp(-dist*1.75)*shafts*0.65;" +
            "float a=clamp((bloom+halo+glow)*skyMask*uStrength,0.0,0.34);" +
            "vec3 col=mix(vec3(1.0,0.88,0.68),vec3(1.0,0.97,0.88),exp(-dist*4.5));" +
            "gl_FragColor=vec4(col,a);}"
    }
}
