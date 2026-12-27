package com.example.render

import android.opengl.GLES20
import android.util.Log
import com.example.game.GameConst
import com.example.game.GameEngine
import com.example.game.GamePhase
import com.example.game.VehicleKind
import com.example.game.WEAPONS
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

class BattleGroundRenderer(private val engine: GameEngine) {
    private var viewW = 1
    private var viewH = 1
    private var lastNs = 0L
    private var initialized = false

    private var skyProg = 0
    private var worldProg = 0
    private var skyAP = 0
    private var skyUVp = 0
    private var skyUSun = 0

    private var aP = 0
    private var aN = 0
    private var aUV = 0
    private var uVp = 0
    private var uM = 0
    private var uCol = 0
    private var uEye = 0
    private var uSun = 0
    private var uAlpha = 0
    private var uTexMix = 0
    private var uSpec = 0
    private var uMetal = 0
    private var uRough = 0
    private var uCoat = 0
    private var uNMat = 0
    private var uZoneFx = 0
    private var uTime = 0
    private var uTex = 0

    private var tex: ProceduralTextures? = null
    private lateinit var meshBox: GpuMesh
    private lateinit var meshGnd: GpuMesh
    private lateinit var meshCyl: GpuMesh
    private lateinit var meshCylC: GpuMesh
    private lateinit var meshCone: GpuMesh
    private lateinit var meshWall: GpuMesh
    private lateinit var meshSky: GpuMesh

    private val modelMat = FloatArray(16)
    private val normalMat = FloatArray(9)
    private val projMat = FloatArray(16)
    private val viewMat = FloatArray(16)
    private val vpMat = FloatArray(16)
    private val skyViewMat = FloatArray(16)
    private val skyVpMat = FloatArray(16)

    private var camInit = false
    private val smoothEye = FloatArray(3)
    private val smoothTgt = FloatArray(3)
    private val rawEye = FloatArray(3)
    private val rawTgt = FloatArray(3)
    private var curFov = 58f
    private var lastVbo = -1
    private var lastTex = -1

    // Reusable color arrays to avoid GC churn per frame
    private val cOcean = floatArrayOf(0.14f, 0.42f, 0.62f)
    private val cGrass = floatArrayOf(0.42f, 0.56f, 0.29f)
    private val cConcrete = floatArrayOf(0.58f, 0.56f, 0.52f)
    private val cAsphalt = floatArrayOf(0.24f, 0.26f, 0.29f)
    private val cYellow = floatArrayOf(0.95f, 0.78f, 0.24f)
    private val cCloud = floatArrayOf(1.00f, 0.94f, 0.86f)
    private val cSnow = floatArrayOf(0.94f, 0.96f, 0.99f)
    private val cWood = floatArrayOf(0.28f, 0.22f, 0.17f)
    private val cGoldTrim = floatArrayOf(0.96f, 0.76f, 0.24f)
    private val cStair = floatArrayOf(0.50f, 0.36f, 0.22f)
    private val cShadow = floatArrayOf(0.05f, 0.08f, 0.06f)
    private val cRock = floatArrayOf(0.46f, 0.47f, 0.45f)
    private val cGlass = floatArrayOf(0.20f, 0.38f, 0.52f)
    private val cDark = floatArrayOf(0.10f, 0.10f, 0.11f)
    private val cTire = floatArrayOf(0.09f, 0.10f, 0.11f)
    private val cTrunk = floatArrayOf(0.40f, 0.27f, 0.16f)
    private val cPine1 = floatArrayOf(0.13f, 0.42f, 0.21f)
    private val cPine2 = floatArrayOf(0.18f, 0.52f, 0.26f)
    private val cOak = floatArrayOf(0.22f, 0.52f, 0.21f)
    private val cMed = floatArrayOf(0.18f, 0.88f, 0.45f)
    private val cAmmo = floatArrayOf(0.95f, 0.78f, 0.22f)
    private val cGear = floatArrayOf(0.24f, 0.62f, 0.98f)
    private val cPlane = floatArrayOf(0.56f, 0.60f, 0.64f)
    private val cDropRed = floatArrayOf(0.86f, 0.18f, 0.18f)
    private val cDropBlue = floatArrayOf(0.18f, 0.36f, 0.74f)
    private val cWhite = floatArrayOf(1f, 1f, 1f)
    private val cPants = floatArrayOf(0.18f, 0.21f, 0.23f)
    private val cVest = floatArrayOf(0.22f, 0.25f, 0.22f)
    private val cSkin = floatArrayOf(0.88f, 0.71f, 0.56f)
    private val cGunDark = floatArrayOf(0.12f, 0.13f, 0.15f)
    private val cGunBarrel = floatArrayOf(0.32f, 0.35f, 0.38f)
    private val cMuzzle = floatArrayOf(1.00f, 0.86f, 0.28f)
    private val cTracerSniper = floatArrayOf(1.00f, 0.96f, 0.78f)
    private val cTracer = floatArrayOf(1.00f, 0.90f, 0.42f)
    private val cZoneRed = floatArrayOf(0.98f, 0.22f, 0.24f)
    private val cZoneBlue = floatArrayOf(0.22f, 0.68f, 1.00f)
    private val cChrome = floatArrayOf(0.84f, 0.87f, 0.90f)
    private val cHeadlight = floatArrayOf(1.00f, 0.96f, 0.78f)
    private val cTaillight = floatArrayOf(0.96f, 0.14f, 0.16f)
    private val cSteel = floatArrayOf(0.28f, 0.31f, 0.35f)
    private val cSeat = floatArrayOf(0.14f, 0.14f, 0.16f)
    private val cEngine = floatArrayOf(0.36f, 0.34f, 0.32f)
    private val cRimGold = floatArrayOf(0.90f, 0.70f, 0.20f)
    private val cPlate = floatArrayOf(0.95f, 0.95f, 0.90f)
    private val cTempParticle = FloatArray(3)

    private val drawOps = object : SceneDrawOps {
        override fun draw(
            mesh: GpuMesh,
            x: Float, y: Float, z: Float,
            sx: Float, sy: Float, sz: Float,
            ry: Float,
            col: FloatArray,
            alpha: Float,
            textureId: Int,
            texMix: Float,
            spec: Float,
        ) {
            this@BattleGroundRenderer.draw(mesh, x, y, z, sx, sy, sz, ry, col, alpha, textureId, texMix, spec)
        }

        override fun drawLocal(
            mesh: GpuMesh,
            ox: Float, oz: Float, ang: Float,
            f: Float, r: Float, y: Float,
            sx: Float, sy: Float, sz: Float,
            col: FloatArray,
            alpha: Float,
            textureId: Int,
            texMix: Float,
            spec: Float,
        ) {
            this@BattleGroundRenderer.drawLocal(mesh, ox, oz, ang, f, r, y, sx, sy, sz, col, alpha, textureId, texMix, spec)
        }
    }

    private val vehicleOps = object : VehicleDrawOps {
        override fun drawPart(
            mesh: GpuMesh,
            ox: Float, oz: Float, ang: Float,
            f: Float, r: Float, y: Float,
            sx: Float, sy: Float, sz: Float,
            col: FloatArray,
            textureId: Int,
            mat: PbrMat,
            pitchZ: Float,
            rollX: Float,
            yawY: Float,
            spinY: Float,
        ) {
            this@BattleGroundRenderer.drawPbrLocal(
                mesh, ox, oz, ang, f, r, y, sx, sy, sz,
                col, mat.alpha, textureId, mat.texMix,
                mat.metal, mat.rough, mat.coat,
                pitchZ, rollX, yawY, spinY,
            )
        }

        override fun drawGroundShadow(
            ox: Float, oz: Float, ang: Float,
            rx: Float, rz: Float,
            alpha: Float,
            textureId: Int,
        ) {
            draw(meshCyl, ox, 0.45f, oz, rx, 0.6f, rz, -ang, cShadow, alpha, textureId, 0f, 0f)
        }
    }

    private val boneRig = BoneRig { mesh, model, normal, col, textureId, mat ->
        GLES20.glUniformMatrix4fv(uM, 1, false, model, 0)
        GLES20.glUniformMatrix3fv(uNMat, 1, false, normal, 0)
        GLES20.glUniform3f(uCol, col[0], col[1], col[2])
        GLES20.glUniform1f(uAlpha, mat.alpha)
        GLES20.glUniform1f(uTexMix, mat.texMix)
        GLES20.glUniform1f(uSpec, 1f - mat.rough)
        GLES20.glUniform1f(uMetal, mat.metal)
        GLES20.glUniform1f(uRough, mat.rough)
        GLES20.glUniform1f(uCoat, mat.coat)
        bindAndDraw(mesh, textureId)
    }

    fun initGl(): Boolean {
        return try {
            initialized = false
            GLES20.glClearColor(0.04f, 0.07f, 0.06f, 1f)
            skyProg = linkProgram(SKY_VS, SKY_FS)
            worldProg = linkProgram(WORLD_VS, WORLD_FS)

            skyAP = GLES20.glGetAttribLocation(skyProg, "p")
            skyUVp = GLES20.glGetUniformLocation(skyProg, "vp")
            skyUSun = GLES20.glGetUniformLocation(skyProg, "sun")

            aP = GLES20.glGetAttribLocation(worldProg, "p")
            aN = GLES20.glGetAttribLocation(worldProg, "n")
            aUV = GLES20.glGetAttribLocation(worldProg, "uv")
            uVp = GLES20.glGetUniformLocation(worldProg, "vp")
            uM = GLES20.glGetUniformLocation(worldProg, "m")
            uNMat = GLES20.glGetUniformLocation(worldProg, "nMat")
            uCol = GLES20.glGetUniformLocation(worldProg, "col")
            uEye = GLES20.glGetUniformLocation(worldProg, "eye")
            uSun = GLES20.glGetUniformLocation(worldProg, "sun")
            uAlpha = GLES20.glGetUniformLocation(worldProg, "alpha")
            uTexMix = GLES20.glGetUniformLocation(worldProg, "texMix")
            uSpec = GLES20.glGetUniformLocation(worldProg, "spec")
            uMetal = GLES20.glGetUniformLocation(worldProg, "uMetal")
            uRough = GLES20.glGetUniformLocation(worldProg, "uRough")
            uCoat = GLES20.glGetUniformLocation(worldProg, "uCoat")
            uZoneFx = GLES20.glGetUniformLocation(worldProg, "zoneFx")
            uTime = GLES20.glGetUniformLocation(worldProg, "uTime")
            uTex = GLES20.glGetUniformLocation(worldProg, "tex")

            tex = ProceduralTextures()
            meshBox = makeBox(1f)
            meshGnd = makeBox(88f)
            meshCyl = makeCyl(12, 1f, 1f, true, 1f, centered = false)
            meshCylC = makeCyl(20, 0.5f, 0.5f, true, 2f, centered = true)
            meshCone = makeCyl(10, 1f, 0f, true, 1f, centered = false)
            meshWall = makeCyl(48, 1f, 1f, false, 6f, centered = false)
            meshSky = makeSky()
            lastNs = System.nanoTime()
            initialized = true
            true
        } catch (t: Throwable) {
            Log.e(TAG, "GL init failed", t)
            initialized = false
            false
        }
    }

    fun onResize(width: Int, height: Int) {
        viewW = max(1, width)
        viewH = max(1, height)
    }

    fun drawFrame() {
        if (!initialized) return
        val textures = tex ?: return
        val now = System.nanoTime()
        val dt = if (lastNs == 0L) 0.016f else ((now - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastNs = now

        engine.step(dt)

        GLES20.glViewport(0, 0, viewW, viewH)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        synchronized(engine.lock) {
            renderScene(textures)
        }
    }

    private fun renderScene(tex: ProceduralTextures) {
        val p = engine.player ?: return
        val isLob = engine.phase == GamePhase.LOBBY
        val hideSelf = !isLob && (engine.scoped || engine.config.fpp || p.vehicle != null)
        val baseFov = when {
            isLob -> 54f
            engine.scoped -> p.currentWeapon().scopeFov
            engine.sprinting -> 66f
            p.vehicle != null -> 64f
            else -> 58f
        }
        val tFov = (baseFov + if (isLob) 0f else engine.fovPunch).coerceIn(14f, 76f)
        curFov += (tFov - curFov) * 0.22f
        setPerspective(projMat, curFov * 0.017453f, viewW.toFloat() / max(1, viewH), 2f, 9600f)

        val worldT = engine.worldT
        val eye: FloatArray
        val tgt: FloatArray
        if (isLob) {
            val oa = worldT * 0.14f
            val cxLob = GameConst.ROAD_BIKRAMGANJ_X - 600f
            val cyLob = GameConst.ROAD_EW_Y
            rawEye[0] = cxLob + cos(oa) * 900f
            rawEye[1] = 280f + sin(worldT * 0.3f) * 24f
            rawEye[2] = cyLob + sin(oa) * 900f
            rawTgt[0] = cxLob; rawTgt[1] = 56f; rawTgt[2] = cyLob
            camInit = false
            eye = rawEye; tgt = rawTgt
        } else {
            val a = p.ang
            val fx = cos(a); val fz = sin(a)
            val rx = -fz; val rz = fx
            val sh = if (engine.shake > 0.2f) sin(worldT * 90f) * engine.shake else 0f
            val cb = when {
                p.vehicle != null -> 205f
                engine.scoped -> -8f
                engine.config.fpp -> -6f
                else -> 136f
            }
            val cr = if (hideSelf) 0f else 19f
            val crouchDrop = if (p.crouch) 11f else 0f
            val cy = (if (p.vehicle != null) 94f else if (hideSelf) 35f else 70f) + p.py - crouchDrop
            rawEye[0] = p.x - fx * cb + rx * cr + sh
            rawEye[1] = cy
            rawEye[2] = p.y - fz * cb + rz * cr + sh
            rawTgt[0] = p.x + fx * 200f + rx * cr
            rawTgt[1] = (if (hideSelf) 33f else 28f) + p.py - crouchDrop + sin(p.pitch) * 185f
            rawTgt[2] = p.y + fz * 200f + rz * cr
            if (!camInit) {
                smoothEye[0] = rawEye[0]; smoothEye[1] = rawEye[1]; smoothEye[2] = rawEye[2]
                smoothTgt[0] = rawTgt[0]; smoothTgt[1] = rawTgt[1]; smoothTgt[2] = rawTgt[2]
                camInit = true
            } else {
                val ck = if (p.vehicle != null) 0.22f else 0.62f
                for (ci in 0..2) {
                    smoothEye[ci] += (rawEye[ci] - smoothEye[ci]) * ck
                    smoothTgt[ci] += (rawTgt[ci] - smoothTgt[ci]) * ck
                }
            }
            eye = smoothEye; tgt = smoothTgt
        }

        // Camera forward unit vector in XZ for cheap behind-camera frustum culling
        var camFx = tgt[0] - eye[0]
        var camFz = tgt[2] - eye[2]
        val camFl = hypot(camFx, camFz).let { if (it < 0.001f) 1f else it }
        camFx /= camFl; camFz /= camFl

        // Sky dome
        GLES20.glUseProgram(skyProg)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(false)
        setLookAt(skyViewMat, 0f, 0f, 0f, tgt[0] - eye[0], tgt[1] - eye[1], tgt[2] - eye[2])
        mulMat(skyVpMat, projMat, skyViewMat)
        GLES20.glUniformMatrix4fv(skyUVp, 1, false, skyVpMat, 0)
        GLES20.glUniform3f(skyUSun, 0.58f, 0.56f, 0.58f)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, meshSky.vbo)
        GLES20.glEnableVertexAttribArray(skyAP)
        GLES20.glVertexAttribPointer(skyAP, 3, GLES20.GL_FLOAT, false, 32, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, meshSky.vertexCount)
        GLES20.glDisableVertexAttribArray(skyAP)

        // World pass
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        setLookAt(viewMat, eye[0], eye[1], eye[2], tgt[0], tgt[1], tgt[2])
        mulMat(vpMat, projMat, viewMat)
        System.arraycopy(vpMat, 0, engine.lastVp, 0, 16)

        GLES20.glUseProgram(worldProg)
        GLES20.glEnableVertexAttribArray(aP)
        GLES20.glEnableVertexAttribArray(aN)
        GLES20.glEnableVertexAttribArray(aUV)
        GLES20.glUniformMatrix4fv(uVp, 1, false, vpMat, 0)
        GLES20.glUniform3f(uEye, eye[0], eye[1], eye[2])
        GLES20.glUniform3f(uSun, 0.58f, 0.56f, 0.58f)
        GLES20.glUniform1f(uTime, worldT)
        GLES20.glUniform1f(uZoneFx, 0f)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(uTex, 0)
        lastVbo = -1
        lastTex = -1

        val mid = GameConst.HALF_MAP
        val map = GameConst.MAP
        val roadY = GameConst.ROAD_EW_Y
        val gorX = GameConst.ROAD_GORARI_X
        val bikX = GameConst.ROAD_BIKRAMGANJ_X

        // Ocean, terrain, main E-W highway (Gorari <-> Bikramganj), N-S town roads & junctions
        draw(meshBox, mid, -8f, mid, 42000f, 1f, 42000f, 0f, cOcean, 1f, tex.asphalt, 0.08f, 0.35f)
        draw(meshGnd, mid, -1.5f, mid, map + 600f, 3f, map + 600f, 0f, cGrass, 1f, tex.grass, 0.85f, 0f)
        // Main East-West highway linking Gorari and Bikramganj
        draw(meshBox, mid, 0.15f, roadY, map, 0.3f, 154f, 0f, cConcrete, 1f, tex.stucco, 0.3f, 0f)
        draw(meshBox, mid, 0.35f, roadY, map, 0.4f, 130f, 0f, cAsphalt, 1f, tex.asphalt, 0.72f, 0.08f)
        // Bikramganj major North-South highway + roundabout
        draw(meshBox, bikX, 0.15f, mid, 154f, 0.3f, map, 0f, cConcrete, 1f, tex.stucco, 0.3f, 0f)
        draw(meshBox, bikX, 0.35f, mid, 130f, 0.4f, map, 0f, cAsphalt, 1f, tex.asphalt, 0.72f, 0.08f)
        draw(meshCyl, bikX, 0.4f, roadY, 160f, 0.3f, 160f, 0f, cAsphalt, 1f, tex.asphalt, 0.65f, 0.08f)
        draw(meshCyl, bikX, 0.5f, roadY, 52f, 0.3f, 52f, 0f, cYellow, 0.85f, tex.stucco, 0.1f, 0f)
        // Gorari local North-South road + smaller town square crossing
        draw(meshBox, gorX, 0.15f, mid, 126f, 0.3f, map, 0f, cConcrete, 1f, tex.stucco, 0.3f, 0f)
        draw(meshBox, gorX, 0.34f, mid, 104f, 0.4f, map, 0f, cAsphalt, 1f, tex.asphalt, 0.72f, 0.08f)
        draw(meshCyl, gorX, 0.4f, roadY, 118f, 0.3f, 118f, 0f, cAsphalt, 1f, tex.asphalt, 0.65f, 0.08f)
        draw(meshCyl, gorX, 0.5f, roadY, 34f, 0.3f, 34f, 0f, cYellow, 0.85f, tex.stucco, 0.1f, 0f)

        val ex = eye[0]; val ez = eye[2]
        fun visible(x: Float, y: Float, maxD: Float, pad: Float = 180f): Boolean {
            val dx = x - ex; val dz = y - ez
            val d2 = dx * dx + dz * dz
            if (d2 > maxD * maxD) return false
            if (d2 > pad * pad) {
                val dot = dx * camFx + dz * camFz
                if (dot < -pad) return false
            }
            return true
        }

        var d = 220f
        while (d < map - 200f) {
            if (abs(d - bikX) > 165f && abs(d - gorX) > 125f && visible(d, roadY, 2100f, 80f)) {
                draw(meshBox, d, 0.62f, roadY, 44f, 0.2f, 5f, 0f, cYellow, 0.92f, tex.stucco, 0f, 0f)
            }
            if (abs(d - roadY) > 165f && visible(bikX, d, 2100f, 80f)) {
                draw(meshBox, bikX, 0.62f, d, 5f, 0.2f, 44f, 0f, cYellow, 0.92f, tex.stucco, 0f, 0f)
            }
            if (abs(d - roadY) > 125f && visible(gorX, d, 1900f, 80f)) {
                draw(meshBox, gorX, 0.62f, d, 4f, 0.2f, 38f, 0f, cYellow, 0.86f, tex.stucco, 0f, 0f)
            }
            d += 115f
        }

        // Drifting clouds
        val cd = (worldT * 14f) % map
        for (i in 0 until 28) {
            val cx = ((i * 787f + cd) % (map + 1800f)) - 900f
            val cy = 620f + (i % 3) * 76f
            val cz = (i * 1213f) % map
            if (visible(cx, cz, 6500f, 520f)) {
                draw(meshBox, cx, cy, cz, 420f, 22f, 195f, 0.2f, cCloud, 0.40f, tex.stucco, 0f, 0f)
            }
        }

        for (m in engine.mountains) {
            if (visible(m.x, m.y, 8800f, 920f)) {
                draw(meshCone, m.x, -4f, m.y, m.rad, m.h, m.rad, 0f, m.color, 1f, tex.stucco, 0.35f, 0f)
                draw(meshCone, m.x, m.h * 0.7f, m.y, m.rad * 0.31f, m.h * 0.3f, m.rad * 0.31f, 0f, cSnow, 1f, tex.stucco, 0.12f, 0.12f)
            }
        }
        for (t in engine.towers) {
            val cx = t.x + t.w * 0.5f; val cz = t.y + t.h * 0.5f
            if (visible(cx, cz, 4200f, 280f)) {
                draw(meshBox, cx, t.height * 0.5f, cz, t.w, t.height, t.h, 0f, t.color, 1f, tex.stucco, 0.45f, 0.08f)
                draw(meshBox, cx, t.height + 6f, cz, t.w + 18f, 12f, t.h + 18f, 0f, cWood, 1f, tex.stucco, 0.25f, 0f)
                draw(meshBox, cx, t.height + 16f, cz, t.w + 6f, 8f, t.h + 6f, 0f, cGoldTrim, 1f, tex.container, 0.2f, 0.2f)
            }
        }
        for (ct in engine.containers) {
            if (visible(ct.x, ct.y, 2800f, 180f)) {
                draw(meshBox, ct.x, ct.height * 0.5f, ct.y, ct.w, ct.height, ct.h, 0f, ct.color, 1f, tex.container, 0.72f, 0.28f)
            }
        }

        val fh = GameConst.FLOOR_HEIGHT
        val rh = GameConst.ROOF_HEIGHT
        for (h in engine.houses) {
            val mx = h.x + h.w * 0.5f; val my = h.y + h.h * 0.5f
            if (!visible(mx, my, 3600f, 420f)) continue
            val inside = !isLob && p.x >= h.x && p.x <= h.x + h.w && p.y >= h.y && p.y <= h.y + h.h
            val hideUp = inside && p.py < fh - 8f
            val lw = mx - h.doorW * 0.5f - h.x
            val rw = h.x + h.w - (mx + h.doorW * 0.5f)
            draw(meshBox, mx, 0.6f, my, h.w + 8f, 1.2f, h.h + 8f, 0f, cConcrete, 1f, tex.stucco, 0.4f, 0f)
            draw(meshBox, h.x + lw * 0.5f, fh * 0.5f, h.y + h.wallT * 0.5f, lw, fh, h.wallT, 0f, h.wallColor, 1f, tex.stucco, 0.48f, 0f)
            draw(meshBox, mx + h.doorW * 0.5f + rw * 0.5f, fh * 0.5f, h.y + h.wallT * 0.5f, rw, fh, h.wallT, 0f, h.wallColor, 1f, tex.stucco, 0.48f, 0f)
            draw(meshBox, mx, fh * 0.5f, h.y + h.h - h.wallT * 0.5f, h.w, fh, h.wallT, 0f, h.wallColor, 1f, tex.stucco, 0.48f, 0f)
            draw(meshBox, h.x + h.wallT * 0.5f, fh * 0.5f, my, h.wallT, fh, h.h, 0f, h.wallColor, 1f, tex.stucco, 0.48f, 0f)
            val gm = my - h.doorW * 0.45f; val gx = my + h.doorW * 0.45f
            draw(meshBox, h.x + h.w - h.wallT * 0.5f, fh * 0.5f, h.y + (gm - h.y) * 0.5f, h.wallT, fh, gm - h.y, 0f, h.wallColor, 1f, tex.stucco, 0.48f, 0f)
            draw(meshBox, h.x + h.w - h.wallT * 0.5f, fh * 0.5f, gx + (h.y + h.h - gx) * 0.5f, h.wallT, fh, h.y + h.h - gx, 0f, h.wallColor, 1f, tex.stucco, 0.48f, 0f)
            draw(meshBox, mx, fh * 0.91f, h.y + h.wallT * 0.5f, h.doorW + 12f, 8f, h.wallT + 6f, 0f, cWood, 1f, tex.bark, 0.3f, 0f)
            for (pl in h.pillars) {
                draw(meshBox, pl.x + pl.w * 0.5f, fh * 0.47f, pl.y + pl.h * 0.5f, pl.w, fh * 0.94f, pl.h, 0f, cConcrete, 1f, tex.stucco, 0.4f, 0f)
            }
            val stepLen = (h.stairY2 - h.stairY1) / 11f
            for (s in 0 until 11) {
                val sy = h.stairY1 + (s + 0.5f) * stepLen
                val sh = (s + 1) / 11f * fh
                draw(meshBox, h.stairX, sh * 0.5f, sy, 52f, sh, stepLen + 1f, 0f, cStair, 1f, tex.bark, 0.45f, 0f)
            }
            draw(meshBox, h.stairX, fh - 1.5f, h.stairY2 + h.landingLen * 0.5f, 58f, 4f, h.landingLen, 0f, cConcrete, 1f, tex.stucco, 0.3f, 0f)
            if (!hideUp) {
                draw(meshBox, mx, fh - 1.5f, my, h.w + 4f, 3.5f, h.h + 4f, 0f, cConcrete, 1f, tex.stucco, 0.35f, 0f)
                draw(meshBox, mx, fh + fh * 0.5f, h.y + h.h - h.wallT * 0.5f, h.w, fh, h.wallT, 0f, h.wallColor, 1f, tex.stucco, 0.48f, 0f)
                draw(meshBox, h.x + h.wallT * 0.5f, fh + fh * 0.5f, my, h.wallT, fh, h.h, 0f, h.wallColor, 1f, tex.stucco, 0.48f, 0f)
                draw(meshBox, h.x + (h.w - 78f) * 0.5f, rh - 1.5f, my, h.w - 72f, 4.5f, h.h + 12f, 0f, h.roofColor, 1f, tex.stucco, 0.45f, 0.08f)
                draw(meshBox, mx, rh + 11f, h.y, h.w + 10f, 3f, 3.2f, 0f, cGoldTrim, 1f, tex.container, 0.1f, 0.3f)
                draw(meshBox, mx, rh + 11f, h.y + h.h, h.w + 10f, 3f, 3.2f, 0f, cGoldTrim, 1f, tex.container, 0.1f, 0.3f)
                draw(meshBox, h.x, rh + 11f, my, 3.2f, 3f, h.h + 2f, 0f, cGoldTrim, 1f, tex.container, 0.1f, 0.3f)
            }
        }

        for (r in engine.rocks) {
            if (visible(r.x, r.y, 1650f, 90f)) {
                draw(meshCyl, r.x, 0.2f, r.y, r.r * 1.15f, 0.7f, r.r * 1.15f, 0f, cShadow, 0.38f, tex.stucco, 0f, 0f)
                draw(meshCone, r.x, 0f, r.y, r.r, r.h, r.r * 0.88f, r.x * 0.02f, cRock, 1f, tex.stucco, 0.55f, 0.08f)
            }
        }
        for (f in engine.fences) {
            if (visible(f.x + f.w * 0.5f, f.y + f.h * 0.5f, 1450f, 140f)) {
                draw(meshBox, f.x + f.w * 0.5f, f.tall * 0.42f, f.y + f.h * 0.5f, f.w, 5f, f.h, 0f, cStair, 1f, tex.bark, 0.55f, 0f)
                draw(meshBox, f.x + f.w * 0.5f, f.tall * 0.85f, f.y + f.h * 0.5f, f.w, 5f, f.h, 0f, cStair, 1f, tex.bark, 0.55f, 0f)
            }
        }
        for (v in engine.vehicles) {
            if (!visible(v.x, v.y, 1800f, 120f)) continue
            when (v.kind) {
                VehicleKind.MARUTI -> VehicleDrawers.drawMarutiSuzuki(vehicleOps, meshBox, meshCylC, tex, v)
                VehicleKind.XL100 -> VehicleDrawers.drawTvsXl100Cargo(vehicleOps, meshBox, meshCylC, tex, v)
                VehicleKind.BUGGY -> VehicleDrawers.drawBuggy(vehicleOps, meshBox, meshCylC, tex, v)
            }
        }
        for (tr in engine.trees) {
            if (!visible(tr.x, tr.y, 1650f, 100f)) continue
            draw(meshCyl, tr.x, 0.35f, tr.y, tr.r * 1.1f, 0.6f, tr.r * 1.1f, 0f, cShadow, 0.32f, tex.stucco, 0f, 0f)
            draw(meshCyl, tr.x, 0f, tr.y, tr.r * 0.3f, tr.r * 1.45f, tr.r * 0.3f, 0f, cTrunk, 1f, tex.bark, 0.65f, 0f)
            if (tr.pine) {
                draw(meshCone, tr.x, tr.r, tr.y, tr.r * 1.28f, tr.r * 3f, tr.r * 1.28f, 0f, cPine1, 1f, tex.foliage, 0.55f, 0f)
                draw(meshCone, tr.x, tr.r * 2f, tr.y, tr.r * 0.9f, tr.r * 2.2f, tr.r * 0.9f, 0.5f, cPine2, 1f, tex.foliage, 0.55f, 0f)
            } else {
                draw(meshBox, tr.x, tr.r * 1.95f, tr.y, tr.r * 1.9f, tr.r * 1.35f, tr.r * 1.9f, tr.x * 0.03f, cOak, 1f, tex.foliage, 0.6f, 0f)
            }
        }
        for (bsh in engine.bushes) {
            if (visible(bsh.x, bsh.y, 980f, 60f)) {
                draw(meshCone, bsh.x, 0f, bsh.y, bsh.r * 1.25f, bsh.r * 1.15f, bsh.r * 1.25f, 0f, cPine1, 1f, tex.foliage, 0.55f, 0f)
            }
        }
        for (it in engine.pickups) {
            if (!visible(it.x, it.y, 1250f, 60f)) continue
            val isW = it.type.startsWith("w")
            val by = it.z + 5f + sin(worldT * 3f + it.x * 0.1f) * 1.8f
            val col = when {
                isW -> WEAPONS[it.type.substring(1).toInt()].color
                it.type == "med" -> cMed
                it.type == "am" -> cAmmo
                else -> cGear
            }
            if (isW) {
                ModelDrawers.drawWeaponWorld(
                    ops = drawOps,
                    meshBox = meshBox,
                    tex = tex,
                    ox = it.x,
                    oz = it.y,
                    ang = worldT * 1.6f,
                    baseF = 0f,
                    baseR = 0f,
                    baseY = by + 2f,
                    weaponId = it.type.substring(1).toInt(),
                    scale = 0.72f,
                    muzzleFlash = false,
                )
            } else {
                drawLocal(
                    meshBox, it.x, it.y, worldT * 1.6f, 0f, 0f, by,
                    14f, 9f, 12f,
                    col, 1f, tex.container, 0.12f, 0.5f,
                )
            }
            if (it.rare) {
                GLES20.glDepthMask(false)
                draw(meshCyl, it.x, it.z, it.y, 4.5f, 65f, 4.5f, 0f, col, 0.22f, tex.stucco, 0f, 0f)
                GLES20.glDepthMask(true)
            }
        }
        val plane = engine.plane
        if (plane.active) {
            drawLocal(meshBox, plane.x, plane.y, plane.ang, 0f, 0f, plane.z, 130f, 22f, 24f, cPlane, 1f, tex.container, 0.3f, 0.45f)
            drawLocal(meshBox, plane.x, plane.y, plane.ang, 8f, 0f, plane.z + 2f, 32f, 5f, 190f, cPlane, 1f, tex.container, 0.2f, 0.4f)
        }
        for (sd in engine.drops) {
            drawLocal(meshBox, sd.x, sd.y, 0f, 0f, 0f, sd.z + 14f, 28f, 28f, 28f, cDropRed, 1f, tex.container, 0.5f, 0.3f)
            drawLocal(meshBox, sd.x, sd.y, 0f, 0f, 0f, sd.z + 28f, 30f, 6f, 30f, cDropBlue, 1f, tex.container, 0.4f, 0.3f)
            if (!sd.landed) {
                draw(meshCone, sd.x, sd.z + 44f, sd.y, 38f, 24f, 38f, 0f, cWhite, 0.92f, tex.camo, 0.1f, 0f)
            } else if (!sd.opened) {
                GLES20.glDepthMask(false)
                draw(meshCyl, sd.x, 0f, sd.y, 8f, 260f, 8f, 0f, cDropRed, 0.18f, tex.stucco, 0f, 0f)
                GLES20.glDepthMask(true)
            }
        }
        for (q in engine.players) {
            if (q.dead || (q.isPlayer && hideSelf) || !visible(q.x, q.y, 1950f, 80f)) continue
            ModelDrawers.drawCombatantSkeleton(drawOps, boneRig, meshBox, meshCylC, meshCyl, tex, q, worldT)
        }
        for (bu in engine.bullets) {
            draw(
                meshBox, bu.x, bu.z, bu.y,
                if (bu.sniper) 42f else 22f, 2.4f, 2.4f, -atan2(bu.vy, bu.vx),
                if (bu.sniper) cTracerSniper else cTracer, 0.95f, tex.stucco, 0f, 0.5f,
            )
        }
        for (gr in engine.grenades) {
            draw(meshCyl, gr.x, gr.z - 4f, gr.y, 4.5f, 8f, 4.5f, 0f, cVest, 1f, tex.camo, 0.2f, 0.2f)
        }
        for (pt in engine.particles) {
            cTempParticle[0] = pt.r; cTempParticle[1] = pt.g; cTempParticle[2] = pt.b
            draw(meshBox, pt.x, pt.z, pt.y, pt.size, pt.size, pt.size, worldT * 2f, cTempParticle, (pt.life / pt.maxLife) * 0.85f, tex.stucco, 0f, 0f)
        }

        // Electric storm zone wall
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glUniform1f(uZoneFx, 1f)
        val z = engine.zone
        draw(meshWall, z.x, 0f, z.y, z.r, 360f, z.r, 0f, if (z.shrinking) cZoneRed else cZoneBlue, 0.34f, tex.stucco, 0f, 0f)
        GLES20.glUniform1f(uZoneFx, 0f)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(true)

        // First-person weapon viewmodel drawn after depth clear so it never clips into walls
        if (!isLob && engine.config.fpp && !engine.scoped && p.vehicle == null && !p.dead) {
            GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
            ModelDrawers.drawFppViewmodel(
                ops = drawOps,
                meshBox = meshBox,
                tex = tex,
                eyeX = eye[0],
                eyeY = eye[1],
                eyeZ = eye[2],
                ang = p.ang,
                pitch = p.pitch,
                stepPhase = p.stepPhase,
                weaponId = p.currentWeapon().id,
                muzzleFlash = p.muzzleFlash > 0f,
                fovPunch = engine.fovPunch,
            )
        }
    }

    private fun draw(
        mesh: GpuMesh,
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        ry: Float,
        col: FloatArray,
        alpha: Float,
        textureId: Int,
        texMix: Float,
        spec: Float,
    ) {
        val c = cos(ry); val s = sin(ry)
        modelMat[0] = c * sx; modelMat[1] = 0f; modelMat[2] = -s * sx; modelMat[3] = 0f
        modelMat[4] = 0f; modelMat[5] = sy; modelMat[6] = 0f; modelMat[7] = 0f
        modelMat[8] = s * sz; modelMat[9] = 0f; modelMat[10] = c * sz; modelMat[11] = 0f
        modelMat[12] = x; modelMat[13] = y; modelMat[14] = z; modelMat[15] = 1f

        val isx = 1f / (if (abs(sx) < 0.001f) 0.001f else sx)
        val isy = 1f / (if (abs(sy) < 0.001f) 0.001f else sy)
        val isz = 1f / (if (abs(sz) < 0.001f) 0.001f else sz)
        normalMat[0] = c * isx; normalMat[1] = 0f; normalMat[2] = -s * isx
        normalMat[3] = 0f; normalMat[4] = isy; normalMat[5] = 0f
        normalMat[6] = s * isz; normalMat[7] = 0f; normalMat[8] = c * isz

        // Map legacy spec scalar smoothly into PBR roughness/metalness for non-vehicle world props & guns
        val pbrMetal = if (spec >= 0.58f) (spec - 0.35f).coerceIn(0f, 0.9f) else 0f
        val pbrRough = (0.90f - spec * 0.72f).coerceIn(0.14f, 0.92f)
        val pbrCoat = if (spec >= 0.78f) 0.35f else 0f

        GLES20.glUniformMatrix4fv(uM, 1, false, modelMat, 0)
        GLES20.glUniformMatrix3fv(uNMat, 1, false, normalMat, 0)
        GLES20.glUniform3f(uCol, col[0], col[1], col[2])
        GLES20.glUniform1f(uAlpha, alpha)
        GLES20.glUniform1f(uTexMix, texMix)
        GLES20.glUniform1f(uSpec, spec)
        GLES20.glUniform1f(uMetal, pbrMetal)
        GLES20.glUniform1f(uRough, pbrRough)
        GLES20.glUniform1f(uCoat, pbrCoat)

        bindAndDraw(mesh, textureId)
    }

    private fun drawPbrLocal(
        mesh: GpuMesh,
        ox: Float, oz: Float, ang: Float,
        f: Float, r: Float, y: Float,
        sx: Float, sy: Float, sz: Float,
        col: FloatArray,
        alpha: Float,
        textureId: Int,
        texMix: Float,
        metal: Float,
        rough: Float,
        coat: Float,
        pitchZ: Float,
        rollX: Float,
        yawY: Float,
        spinY: Float,
    ) {
        // World origin of local part in vehicle heading space (X = forward, Y = up, Z = right)
        val ca = cos(ang); val sa = sin(ang)
        val tx = ox + ca * f - sa * r
        val tz = oz + sa * f + ca * r

        // Rotation order: R_heading(-ang) * R_steerY(yawY) * R_rollX(rollX) * R_pitchZ(pitchZ) * R_spinY(spinY)
        val cy = cos(-ang + yawY); val sy1 = sin(-ang + yawY)
        val cx = cos(rollX); val sx1 = sin(rollX)
        val cz = cos(pitchZ); val sz1 = sin(pitchZ)
        val csp = cos(spinY); val ssp = sin(spinY)

        // Step 1: A = R_rollX * R_pitchZ
        val a00 = cz; val a01 = -sz1; val a02 = 0f
        val a10 = cx * sz1; val a11 = cx * cz; val a12 = -sx1
        val a20 = sx1 * sz1; val a21 = sx1 * cz; val a22 = cx

        // Step 2: B = R_heading_steerY * A
        val b00 = cy * a00 + sy1 * a20; val b01 = cy * a01 + sy1 * a21; val b02 = cy * a02 + sy1 * a22
        val b10 = a10; val b11 = a11; val b12 = a12
        val b20 = -sy1 * a00 + cy * a20; val b21 = -sy1 * a01 + cy * a21; val b22 = -sy1 * a02 + cy * a22

        // Step 3: R = B * R_spinY
        val r00 = b00 * csp - b02 * ssp; val r01 = b01; val r02 = b00 * ssp + b02 * csp
        val r10 = b10 * csp - b12 * ssp; val r11 = b11; val r12 = b10 * ssp + b12 * csp
        val r20 = b20 * csp - b22 * ssp; val r21 = b21; val r22 = b20 * ssp + b22 * csp

        modelMat[0] = r00 * sx; modelMat[1] = r10 * sx; modelMat[2] = r20 * sx; modelMat[3] = 0f
        modelMat[4] = r01 * sy; modelMat[5] = r11 * sy; modelMat[6] = r21 * sy; modelMat[7] = 0f
        modelMat[8] = r02 * sz; modelMat[9] = r12 * sz; modelMat[10] = r22 * sz; modelMat[11] = 0f
        modelMat[12] = tx; modelMat[13] = y; modelMat[14] = tz; modelMat[15] = 1f

        val isx = 1f / (if (abs(sx) < 0.001f) 0.001f else sx)
        val isy = 1f / (if (abs(sy) < 0.001f) 0.001f else sy)
        val isz = 1f / (if (abs(sz) < 0.001f) 0.001f else sz)
        normalMat[0] = r00 * isx; normalMat[1] = r10 * isx; normalMat[2] = r20 * isx
        normalMat[3] = r01 * isy; normalMat[4] = r11 * isy; normalMat[5] = r21 * isy
        normalMat[6] = r02 * isz; normalMat[7] = r12 * isz; normalMat[8] = r22 * isz

        GLES20.glUniformMatrix4fv(uM, 1, false, modelMat, 0)
        GLES20.glUniformMatrix3fv(uNMat, 1, false, normalMat, 0)
        GLES20.glUniform3f(uCol, col[0], col[1], col[2])
        GLES20.glUniform1f(uAlpha, alpha)
        GLES20.glUniform1f(uTexMix, texMix)
        GLES20.glUniform1f(uSpec, 1f - rough)
        GLES20.glUniform1f(uMetal, metal)
        GLES20.glUniform1f(uRough, rough)
        GLES20.glUniform1f(uCoat, coat)

        bindAndDraw(mesh, textureId)
    }

    private fun bindAndDraw(mesh: GpuMesh, textureId: Int) {
        if (lastTex != textureId) {
            lastTex = textureId
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        }
        if (lastVbo != mesh.vbo) {
            lastVbo = mesh.vbo
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, mesh.vbo)
            GLES20.glVertexAttribPointer(aP, 3, GLES20.GL_FLOAT, false, 32, 0)
            GLES20.glVertexAttribPointer(aN, 3, GLES20.GL_FLOAT, false, 32, 12)
            GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, 32, 24)
        }
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
    }

    private fun drawLocal(
        mesh: GpuMesh,
        ox: Float, oz: Float, ang: Float,
        f: Float, r: Float, y: Float,
        sx: Float, sy: Float, sz: Float,
        col: FloatArray,
        alpha: Float,
        textureId: Int,
        texMix: Float,
        spec: Float,
    ) {
        val c = cos(ang); val s = sin(ang)
        draw(mesh, ox + c * f - s * r, y, oz + s * f + c * r, sx, sy, sz, -ang, col, alpha, textureId, texMix, spec)
    }

    private fun setPerspective(m: FloatArray, fovRad: Float, aspect: Float, near: Float, far: Float) {
        val t = 1f / tan(fovRad * 0.5f)
        m.fill(0f)
        m[0] = t / aspect
        m[5] = t
        m[10] = (far + near) / (near - far)
        m[11] = -1f
        m[14] = 2f * far * near / (near - far)
    }

    private fun setLookAt(m: FloatArray, ex: Float, ey: Float, ez: Float, tx: Float, ty: Float, tz: Float) {
        var zx = ex - tx; var zy = ey - ty; var zz = ez - tz
        val zl = sqrt(zx * zx + zy * zy + zz * zz).let { if (it == 0f) 1f else it }
        zx /= zl; zy /= zl; zz /= zl
        var xx = zz; var xz = -zx
        val xl = hypot(xx, xz).let { if (it == 0f) 1f else it }
        xx /= xl; xz /= xl
        var yx = zy * xz; var yy = zz * xx - zx * xz; var yz = -zy * xx
        val yl = sqrt(yx * yx + yy * yy + yz * yz).let { if (it == 0f) 1f else it }
        yx /= yl; yy /= yl; yz /= yl
        m[0] = xx; m[1] = yx; m[2] = zx; m[3] = 0f
        m[4] = 0f; m[5] = yy; m[6] = zy; m[7] = 0f
        m[8] = xz; m[9] = yz; m[10] = zz; m[11] = 0f
        m[12] = -(xx * ex + xz * ez)
        m[13] = -(yx * ex + yy * ey + yz * ez)
        m[14] = -(zx * ex + zy * ey + zz * ez)
        m[15] = 1f
    }

    private fun mulMat(out: FloatArray, a: FloatArray, b: FloatArray) {
        for (i in 0..3) {
            for (j in 0..3) {
                out[j * 4 + i] =
                    a[i] * b[j * 4] +
                    a[4 + i] * b[j * 4 + 1] +
                    a[8 + i] * b[j * 4 + 2] +
                    a[12 + i] * b[j * 4 + 3]
            }
        }
    }

    private fun linkProgram(vs: String, fs: String): Int {
        val vShader = compileShader(GLES20.GL_VERTEX_SHADER, vs)
        val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fs)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vShader)
        GLES20.glAttachShader(prog, fShader)
        GLES20.glLinkProgram(prog)
        val status = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(prog)
            GLES20.glDeleteProgram(prog)
            throw IllegalStateException("GL link error: $log")
        }
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src)
        GLES20.glCompileShader(s)
        val status = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(s)
            GLES20.glDeleteShader(s)
            throw IllegalStateException("GL shader error: $log")
        }
        return s
    }

    private fun uploadMesh(data: FloatArray): GpuMesh {
        val bb: FloatBuffer = ByteBuffer
            .allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data)
        bb.position(0)
        val vbos = IntArray(1)
        GLES20.glGenBuffers(1, vbos, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbos[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, bb, GLES20.GL_STATIC_DRAW)
        return GpuMesh(vbos[0], data.size / 8)
    }

    private fun makeBox(uvScale: Float): GpuMesh {
        val v = ArrayList<Float>(36 * 8)
        val h = 0.5f
        fun quad(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, n: FloatArray) {
            val pts = arrayOf(a, b, c, a, c, d)
            val uvs = arrayOf(
                floatArrayOf(0f, 0f), floatArrayOf(uvScale, 0f), floatArrayOf(uvScale, uvScale),
                floatArrayOf(0f, 0f), floatArrayOf(uvScale, uvScale), floatArrayOf(0f, uvScale),
            )
            for (i in 0 until 6) {
                v.add(pts[i][0]); v.add(pts[i][1]); v.add(pts[i][2])
                v.add(n[0]); v.add(n[1]); v.add(n[2])
                v.add(uvs[i][0]); v.add(uvs[i][1])
            }
        }
        quad(floatArrayOf(-h, -h, h), floatArrayOf(h, -h, h), floatArrayOf(h, h, h), floatArrayOf(-h, h, h), floatArrayOf(0f, 0f, 1f))
        quad(floatArrayOf(h, -h, -h), floatArrayOf(-h, -h, -h), floatArrayOf(-h, h, -h), floatArrayOf(h, h, -h), floatArrayOf(0f, 0f, -1f))
        quad(floatArrayOf(h, -h, h), floatArrayOf(h, -h, -h), floatArrayOf(h, h, -h), floatArrayOf(h, h, h), floatArrayOf(1f, 0f, 0f))
        quad(floatArrayOf(-h, -h, -h), floatArrayOf(-h, -h, h), floatArrayOf(-h, h, h), floatArrayOf(-h, h, -h), floatArrayOf(-1f, 0f, 0f))
        quad(floatArrayOf(-h, h, h), floatArrayOf(h, h, h), floatArrayOf(h, h, -h), floatArrayOf(-h, h, -h), floatArrayOf(0f, 1f, 0f))
        quad(floatArrayOf(-h, -h, -h), floatArrayOf(h, -h, -h), floatArrayOf(h, -h, h), floatArrayOf(-h, -h, h), floatArrayOf(0f, -1f, 0f))
        return uploadMesh(v.toFloatArray())
    }

    private fun makeCyl(seg: Int, rb: Float, rt: Float, caps: Boolean, uRep: Float, centered: Boolean = false): GpuMesh {
        val v = ArrayList<Float>()
        val ny = rb - rt
        val nl = hypot(1f, ny)
        val y0 = if (centered) -0.5f else 0f
        val y1 = if (centered) 0.5f else 1f
        fun push(x: Float, y: Float, z: Float, nx: Float, ny2: Float, nz: Float, u: Float, w: Float) {
            v.add(x); v.add(y); v.add(z); v.add(nx); v.add(ny2); v.add(nz); v.add(u); v.add(w)
        }
        for (i in 0 until seg) {
            val a0 = i.toFloat() / seg * 6.2832f
            val a1 = (i + 1).toFloat() / seg * 6.2832f
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val u0 = i.toFloat() / seg * uRep
            val u1 = (i + 1).toFloat() / seg * uRep
            val p0 = floatArrayOf(c1 * rb, y0, s1 * rb, c1 / nl, ny / nl, s1 / nl, u1, 0f)
            val p1 = floatArrayOf(c0 * rb, y0, s0 * rb, c0 / nl, ny / nl, s0 / nl, u0, 0f)
            val p2 = floatArrayOf(c0 * rt, y1, s0 * rt, c0 / nl, ny / nl, s0 / nl, u0, 1f)
            val p3 = floatArrayOf(c1 * rt, y1, s1 * rt, c1 / nl, ny / nl, s1 / nl, u1, 1f)
            val verts = arrayOf(p0, p1, p2, p0, p2, p3)
            for (arr in verts) {
                for (f in arr) v.add(f)
            }
            if (caps && rt > 0f) {
                push(0f, y1, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
                push(c1 * rt, y1, s1 * rt, 0f, 1f, 0f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f)
                push(c0 * rt, y1, s0 * rt, 0f, 1f, 0f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f)
            }
            if (caps) {
                push(0f, y0, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
                push(c0 * rb, y0, s0 * rb, 0f, -1f, 0f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f)
                push(c1 * rb, y0, s1 * rb, 0f, -1f, 0f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f)
            }
        }
        return uploadMesh(v.toFloatArray())
    }

    private fun makeSky(): GpuMesh {
        val v = ArrayList<Float>()
        val st = 10
        val sl = 20
        for (i in 0 until st) {
            val p0 = i.toFloat() / st * 1.72f - 0.08f
            val p1 = (i + 1).toFloat() / st * 1.72f - 0.08f
            val y0 = sin(p0); val r0 = cos(p0)
            val y1 = sin(p1); val r1 = cos(p1)
            for (j in 0 until sl) {
                val t0 = j.toFloat() / sl * 6.2832f
                val t1 = (j + 1).toFloat() / sl * 6.2832f
                val a = floatArrayOf(cos(t0) * r0, y0, sin(t0) * r0)
                val b = floatArrayOf(cos(t1) * r0, y0, sin(t1) * r0)
                val c = floatArrayOf(cos(t0) * r1, y1, sin(t0) * r1)
                val d = floatArrayOf(cos(t1) * r1, y1, sin(t1) * r1)
                val tris = arrayOf(a, c, d, a, d, b)
                for (pt in tris) {
                    v.add(pt[0]); v.add(pt[1]); v.add(pt[2])
                    v.add(0f); v.add(1f); v.add(0f)
                    v.add(0f); v.add(0f)
                }
            }
        }
        return uploadMesh(v.toFloatArray())
    }

    companion object {
        private const val TAG = "BattleGroundRenderer"

        private const val SKY_VS =
            "attribute vec3 p;uniform mat4 vp;varying vec3 vDir;" +
            "void main(){vDir=p;gl_Position=vp*vec4(p*100.,1.);}"

        private const val SKY_FS =
            "precision mediump float;varying vec3 vDir;uniform vec3 sun;" +
            "void main(){vec3 d=normalize(vDir);vec3 L=normalize(sun);float h=clamp(d.y,0.,1.);" +
            "vec3 hor=vec3(.95,.80,.66);vec3 mid=vec3(.42,.68,.92);vec3 zen=vec3(.14,.34,.68);" +
            "vec3 sky=mix(hor,mid,smoothstep(0.,.32,h));sky=mix(sky,zen,smoothstep(.28,.92,h));" +
            "float sd=max(dot(d,L),0.);" +
            "sky+=vec3(1.,.84,.56)*pow(sd,12.)*.35+vec3(1.,.96,.88)*smoothstep(.9965,.9985,sd)*1.4;" +
            "gl_FragColor=vec4(sky,1.);}"

        private const val WORLD_VS =
            "attribute vec3 p,n;attribute vec2 uv;uniform mat4 vp,m;uniform mat3 nMat;varying vec3 vn,vw;varying vec2 vuv;" +
            "void main(){vec4 w=m*vec4(p,1.0);vw=w.xyz;vn=nMat*n;vuv=uv;gl_Position=vp*w;}"

        private const val WORLD_FS =
            "precision mediump float;varying vec3 vn,vw;varying vec2 vuv;" +
            "uniform vec3 col,eye,sun;uniform float alpha,texMix,spec,uMetal,uRough,uCoat,zoneFx,uTime;uniform sampler2D tex;" +
            "vec3 envSky(vec3 R,vec3 L,float r){" +
            "float h=clamp(R.y,0.0,1.0);" +
            "vec3 hor=vec3(0.95,0.80,0.66);vec3 mid=vec3(0.42,0.68,0.92);vec3 zen=vec3(0.14,0.34,0.68);" +
            "vec3 sky=mix(hor,mid,smoothstep(0.0,0.32,h));sky=mix(sky,zen,smoothstep(0.28,0.92,h));" +
            "float sd=max(dot(R,L),0.0);" +
            "sky+=vec3(1.0,0.92,0.74)*pow(max(sd,0.001),mix(48.0,5.0,r))*mix(1.35,0.22,r);" +
            "vec3 gnd=mix(vec3(0.46,0.42,0.30),hor*0.65,smoothstep(-0.35,0.05,R.y));" +
            "vec3 env=mix(gnd,sky,smoothstep(-0.08,0.10,R.y));" +
            "vec3 avg=vec3(0.50,0.56,0.60);" +
            "return mix(env,avg,r*0.65);}" +
            "void main(){" +
            "if(zoneFx>0.5){" +
            "float w=sin(vuv.x*28.0+uTime*2.2)*0.5+0.5;" +
            "float s=sin(vw.y*0.14-uTime*4.5)*0.5+0.5;" +
            "float bg=pow(clamp(1.0-vuv.y,0.0,1.0)+0.001,3.0)*0.55;" +
            "float a=clamp(alpha*(0.45+0.35*s+0.25*w)+bg,0.10,0.88);" +
            "vec3 z=mix(col,vec3(0.95,0.98,1.0),bg*0.65+w*0.18);" +
            "gl_FragColor=vec4(z,a);return;}" +
            "vec3 albedo=col;vec3 tc=texture2D(tex,vuv).rgb;albedo=mix(albedo,albedo*(tc*1.38),texMix);" +
            "float nLen=max(length(vn),0.0001);vec3 N=vn/nLen;" +
            "vec3 L=normalize(sun);vec3 vd=eye-vw;float vLen=max(length(vd),0.0001);vec3 V=vd/vLen;" +
            "vec3 H=normalize(L+V+vec3(0.0001));" +
            "float NdotL=max(dot(N,L),0.0);float NdotV=max(dot(N,V),0.001);float NdotH=max(dot(N,H),0.0);float VdotH=max(dot(V,H),0.0);" +
            "float r=clamp(uRough,0.05,0.98);float a=r*r;float a2=a*a;" +
            "float denom=NdotH*NdotH*(a2-1.0)+1.0;" +
            "float D=a2/(3.14159*denom*denom+0.0001);" +
            "float k=(r+1.0)*(r+1.0)*0.125;" +
            "float G=(NdotV/(NdotV*(1.0-k)+k))*(NdotL/(NdotL*(1.0-k)+k));" +
            "vec3 F0=mix(vec3(0.04),albedo,uMetal);" +
            "float fresPow=pow(max(1.0-VdotH,0.001),5.0);" +
            "vec3 F=F0+(1.0-F0)*fresPow;" +
            "vec3 specBrdf=(D*G*F)/(4.0*NdotV*NdotL+0.001);" +
            "vec3 kD=(vec3(1.0)-F)*(1.0-uMetal);" +
            "vec3 sunCol=vec3(1.38,1.20,0.98);" +
            "float hemi=N.y*0.5+0.5;" +
            "vec3 irr=mix(vec3(0.46,0.42,0.30),vec3(0.58,0.74,0.96),hemi)*0.82;" +
            "vec3 R=reflect(-V,N);" +
            "float nvPow=pow(max(1.0-NdotV,0.001),5.0);" +
            "vec3 envF=F0+(max(vec3(1.0-r),F0)-F0)*nvPow;" +
            "vec3 ibl=envSky(R,L,r)*envF*(1.0-r*0.35);" +
            "vec3 lit=kD*albedo*(irr+sunCol*NdotL*0.86)+specBrdf*sunCol*NdotL*0.95+ibl;" +
            "if(uCoat>0.01){" +
            "float ca=0.0049;float cDen=NdotH*NdotH*(ca-1.0)+1.0;" +
            "float cD=ca/(3.14159*cDen*cDen+0.0001);" +
            "float cF=0.04+0.96*nvPow;" +
            "vec3 coatSpec=vec3(cD*0.32*cF)*sunCol*NdotL+envSky(R,L,0.06)*cF*0.85;" +
            "lit=mix(lit,lit*0.94,uCoat*0.35)+coatSpec*uCoat;}" +
            "float fog=clamp((vLen-2200.0)/6200.0,0.0,0.90);" +
            "lit=mix(lit,vec3(0.76,0.80,0.84),fog);" +
            "gl_FragColor=vec4(lit,alpha);}"
    }
}
