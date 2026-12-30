package com.example.render

import android.opengl.GLES20
import android.opengl.Matrix
import android.util.Log
import com.example.game.GraphicsQuality
import com.example.game.terrainHeight
import kotlin.math.floor
import kotlin.math.hypot

/**
 * Core OpenGL ES 2.0 2-cascade RGBA-packed depth shadow map system (no extensions needed).
 *
 * Uses standard GL_RGBA color attachments + GL_DEPTH_COMPONENT16 renderbuffers so it works
 * across mid-range Android phones with zero black-screen risk. If FBO creation or shader
 * compilation fails on any device, it cleanly disables itself and binds a 1x1 white
 * unoccluded fallback texture so shaders seamlessly rely on baked giTex shadows and AO.
 */
internal class ShadowCascadeSystem {
    var ready = false
        private set

    var nearTex = 0
        private set
    var farTex = 0
        private set
    private var whiteFallbackTex = 0

    private var nearFbo = 0
    private var nearRb = 0
    private var farFbo = 0
    private var farRb = 0
    private val nearRes = 512
    private val farRes = 512

    private var shadowProg = 0
    private var sAP = -1
    private var sUMvp = -1

    val nearVp = FloatArray(16)
    val farVp = FloatArray(16)
    private val lightView = FloatArray(16)
    private val lightProj = FloatArray(16)
    private val mvpTmp = FloatArray(16)
    private val castMvpTmp = FloatArray(16)

    private var lastShadowQuality: GraphicsQuality? = null
    private var lastNearSnapX = Float.NaN
    private var lastNearSnapZ = 0f
    private var lastFarSnapX = Float.NaN
    private var lastFarSnapZ = 0f
    private var shadowFrame = 0

    // Exposed active cascade flags (1f = active, 0f = fallback)
    var nearActive = 0f
        private set
    var farActive = 0f
        private set

    fun activeNearTex(): Int = if (nearActive > 0.5f && nearTex != 0) nearTex else whiteFallbackTex
    fun activeFarTex(): Int = if (farActive > 0.5f && farTex != 0) farTex else whiteFallbackTex

    fun init(linkProgram: (String, String) -> Int) {
        ready = false
        nearActive = 0f
        farActive = 0f
        try {
            // Always create 1x1 white fallback texture so shaders never sample an unbound sampler
            val wt = IntArray(1)
            GLES20.glGenTextures(1, wt, 0)
            whiteFallbackTex = wt[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, whiteFallbackTex)
            val whitePixel = java.nio.ByteBuffer.allocateDirect(4).apply {
                put(0xFF.toByte()); put(0xFF.toByte()); put(0xFF.toByte()); put(0xFF.toByte())
                position(0)
            }
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 1, 1, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, whitePixel,
            )
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            shadowProg = linkProgram(SHADOW_VS, SHADOW_FS)
            sAP = GLES20.glGetAttribLocation(shadowProg, "p")
            sUMvp = GLES20.glGetUniformLocation(shadowProg, "uMvp")

            val near = createCascadeFbo(nearRes)
            val far = createCascadeFbo(farRes)
            if (near == null || far == null) {
                Log.w(TAG, "Shadow FBO incomplete; falling back to baked giTex shadows")
                cleanupFbos()
                return
            }
            nearFbo = near[0]; nearTex = near[1]; nearRb = near[2]
            farFbo = far[0]; farTex = far[1]; farRb = far[2]
            ready = true
        } catch (t: Throwable) {
            Log.w(TAG, "ShadowCascadeSystem init failed; falling back to baked shadows", t)
            cleanupFbos()
            ready = false
        } finally {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, 0)
        }
    }

    private fun createCascadeFbo(res: Int): IntArray? {
        val fbos = IntArray(1)
        val texs = IntArray(1)
        val rbs = IntArray(1)
        GLES20.glGenFramebuffers(1, fbos, 0)
        GLES20.glGenTextures(1, texs, 0)
        GLES20.glGenRenderbuffers(1, rbs, 0)

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texs[0])
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, res, res, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null,
        )
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, rbs[0])
        GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, res, res)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbos[0])
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D, texs[0], 0,
        )
        GLES20.glFramebufferRenderbuffer(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT,
            GLES20.GL_RENDERBUFFER, rbs[0],
        )
        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            GLES20.glDeleteFramebuffers(1, fbos, 0)
            GLES20.glDeleteTextures(1, texs, 0)
            GLES20.glDeleteRenderbuffers(1, rbs, 0)
            return null
        }
        return intArrayOf(fbos[0], texs[0], rbs[0])
    }

    private fun cleanupFbos() {
        if (nearFbo != 0) GLES20.glDeleteFramebuffers(1, intArrayOf(nearFbo), 0)
        if (nearTex != 0) GLES20.glDeleteTextures(1, intArrayOf(nearTex), 0)
        if (nearRb != 0) GLES20.glDeleteRenderbuffers(1, intArrayOf(nearRb), 0)
        if (farFbo != 0) GLES20.glDeleteFramebuffers(1, intArrayOf(farFbo), 0)
        if (farTex != 0) GLES20.glDeleteTextures(1, intArrayOf(farTex), 0)
        if (farRb != 0) GLES20.glDeleteRenderbuffers(1, intArrayOf(farRb), 0)
        nearFbo = 0; nearTex = 0; nearRb = 0
        farFbo = 0; farTex = 0; farRb = 0
    }

    fun renderCascades(
        quality: GraphicsQuality,
        eyeX: Float, eyeY: Float, eyeZ: Float,
        camFx: Float, camFz: Float,
        sunX: Float, sunY: Float, sunZ: Float,
        viewW: Int, viewH: Int,
        playerMoving: Boolean = false,
        drawCasters: (cx: Float, cz: Float, halfExtent: Float, vpMat: FloatArray, drawMesh: (GpuMesh, FloatArray?) -> Unit) -> Unit,
    ) {
        if (!ready || quality == GraphicsQuality.LOW) {
            nearActive = 0f
            farActive = 0f
            lastShadowQuality = quality
            return
        }
        shadowFrame++
        val qualityChanged = lastShadowQuality != quality
        lastShadowQuality = quality

        val nearHalf = 420f
        val nearCenterX = eyeX + camFx * 190f
        val nearCenterZ = eyeZ + camFz * 190f
        val nearTexel = (nearHalf * 2f) / nearRes
        val nearSnapX = floor(nearCenterX / nearTexel) * nearTexel
        val nearSnapZ = floor(nearCenterZ / nearTexel) * nearTexel
        val nearMove = if (lastNearSnapX.isNaN()) Float.MAX_VALUE else hypot(nearSnapX - lastNearSnapX, nearSnapZ - lastNearSnapZ)
        val needNear = qualityChanged || lastNearSnapX.isNaN() || if (playerMoving) {
            nearMove >= 30f || (shadowFrame % 3 == 0 && nearMove >= 4f)
        } else {
            nearMove >= 2f
        }

        val farHalf = 960f
        val farCenterX = eyeX + camFx * 440f
        val farCenterZ = eyeZ + camFz * 440f
        val farTexel = (farHalf * 2f) / farRes
        val farSnapX = floor(farCenterX / farTexel) * farTexel
        val farSnapZ = floor(farCenterZ / farTexel) * farTexel
        val farMove = if (lastFarSnapX.isNaN()) Float.MAX_VALUE else hypot(farSnapX - lastFarSnapX, farSnapZ - lastFarSnapZ)
        val needFar = quality == GraphicsQuality.HIGH && (
            qualityChanged || lastFarSnapX.isNaN() || if (playerMoving) {
                farMove >= 72f || (shadowFrame % 4 == 0 && farMove >= 12f)
            } else {
                farMove >= 6f
            }
        )

        nearActive = 1f
        farActive = if (quality == GraphicsQuality.HIGH) 1f else 0f
        if (!needNear && !needFar) return

        val sunLen = hypot(hypot(sunX, sunY), sunZ).coerceAtLeast(0.001f)
        val sx = sunX / sunLen; val sy = sunY / sunLen; val sz = sunZ / sunLen

        GLES20.glUseProgram(shadowProg)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(true)
        GLES20.glDepthFunc(GLES20.GL_LESS)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        if (sAP >= 0) GLES20.glEnableVertexAttribArray(sAP)

        val drawMesh: (GpuMesh, FloatArray?) -> Unit = { mesh, modelMat ->
            if (modelMat == null) {
                GLES20.glUniformMatrix4fv(sUMvp, 1, false, mvpTmp, 0)
            } else {
                Matrix.multiplyMM(castMvpTmp, 0, mvpTmp, 0, modelMat, 0)
                GLES20.glUniformMatrix4fv(sUMvp, 1, false, castMvpTmp, 0)
            }
            val stride = if (mesh.hasVertColor) 48 else 32
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, mesh.vbo)
            if (sAP >= 0) GLES20.glVertexAttribPointer(sAP, 3, GLES20.GL_FLOAT, false, stride, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
        }

        if (needNear) {
            renderSingleCascade(
                fbo = nearFbo, res = nearRes,
                centerX = nearCenterX,
                centerZ = nearCenterZ,
                halfExtent = nearHalf,
                sx = sx, sy = sy, sz = sz,
                outVp = nearVp,
                drawCasters = drawCasters,
                drawMesh = drawMesh,
            )
            lastNearSnapX = nearSnapX
            lastNearSnapZ = nearSnapZ
        }

        if (needFar) {
            renderSingleCascade(
                fbo = farFbo, res = farRes,
                centerX = farCenterX,
                centerZ = farCenterZ,
                halfExtent = farHalf,
                sx = sx, sy = sy, sz = sz,
                outVp = farVp,
                drawCasters = drawCasters,
                drawMesh = drawMesh,
            )
            lastFarSnapX = farSnapX
            lastFarSnapZ = farSnapZ
        }

        if (sAP >= 0) GLES20.glDisableVertexAttribArray(sAP)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, viewW, viewH)
        GLES20.glClearColor(0.76f, 0.87f, 0.95f, 1f)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
    }

    private fun renderSingleCascade(
        fbo: Int,
        res: Int,
        centerX: Float,
        centerZ: Float,
        halfExtent: Float,
        sx: Float, sy: Float, sz: Float,
        outVp: FloatArray,
        drawCasters: (cx: Float, cz: Float, halfExtent: Float, vpMat: FloatArray, drawMesh: (GpuMesh, FloatArray?) -> Unit) -> Unit,
        drawMesh: (GpuMesh, FloatArray?) -> Unit,
    ) {
        // Snap center to shadow texel grid so shadows stay rock-solid while moving
        val texelWorld = (halfExtent * 2f) / res
        val snapX = floor(centerX / texelWorld) * texelWorld
        val snapZ = floor(centerZ / texelWorld) * texelWorld
        val snapY = terrainHeight(snapX, snapZ) + 40f

        Matrix.setLookAtM(
            lightView, 0,
            snapX + sx * 900f, snapY + sy * 900f, snapZ + sz * 900f,
            snapX, snapY, snapZ,
            0f, 1f, 0f,
        )
        Matrix.orthoM(lightProj, 0, -halfExtent, halfExtent, -halfExtent, halfExtent, 220f, 1620f)
        Matrix.multiplyMM(outVp, 0, lightProj, 0, lightView, 0)
        System.arraycopy(outVp, 0, mvpTmp, 0, 16)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glViewport(0, 0, res, res)
        // Clear to 1.0 (unoccluded far depth) so outside regions never darken
        GLES20.glClearColor(1f, 1f, 1f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        drawCasters(snapX, snapZ, halfExtent + 180f, outVp, drawMesh)
    }

    companion object {
        private const val TAG = "ShadowCascadeSystem"

        internal const val SHADOW_VS =
            "attribute vec3 p;uniform mat4 uMvp;varying float vDepth;" +
            "void main(){vec4 c=uMvp*vec4(p,1.0);vDepth=c.z*0.5+0.5;gl_Position=c;}"

        internal const val SHADOW_FS =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n" +
            "varying float vDepth;" +
            "void main(){" +
            "float d=clamp(vDepth,0.0,1.0);" +
            "float s=d*255.0;float hi=floor(s)/255.0;float lo=s-floor(s);" +
            "gl_FragColor=vec4(hi,lo,1.0,1.0);}"
    }
}
