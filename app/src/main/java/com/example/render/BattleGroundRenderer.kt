package com.example.render

import android.content.res.AssetManager
import android.opengl.GLES20
import android.util.Log
import com.example.game.Combatant
import com.example.game.GameConst
import com.example.game.GameEngine
import com.example.game.GamePhase
import com.example.game.GraphicsQuality
import com.example.game.PerlinNoise
import com.example.game.VehicleKind
import com.example.game.WEAPONS
import com.example.game.terrainHeight
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

class BattleGroundRenderer(
    private val engine: GameEngine,
    private val assets: AssetManager? = null,
) {
    private var viewW = 1
    private var viewH = 1
    private var lastNs = 0L
    private var initialized = false

    private var skyProg = 0
    private var worldProg = 0
    private var terrainProg = 0
    private var roadProg = 0
    private var skyAP = 0
    private var skyUVp = 0
    private var skyUSun = 0

    private var tAP = -1
    private var tAN = -1
    private var tUVp = -1
    private var tUVsEye = -1
    private var tUMapSize = -1
    private var tUSun = -1
    private var tUTime = -1
    private var tUTexGrass = -1
    private var tUGiTex = -1
    private var tUTexDirt = -1
    private var tUTexRock = -1
    private var tUTexNormRough = -1
    private var tUTexCtrl = -1

    private var rAP = -1
    private var rAN = -1
    private var rAUV = -1
    private var rAVCol = -1
    private var rUVp = -1
    private var rUVsEye = -1
    private var rUMapSize = -1
    private var rUSun = -1
    private var rUAsphalt = -1
    private var rUNorm = -1
    private var rUDirt = -1
    private var rUGiTex = -1

    private var aP = 0
    private var aN = 0
    private var aUV = 0
    private var aVCol = 0
    private var aBone = 0
    private var aWeight = 0
    private var uVp = 0
    private var uM = 0
    private var uCol = 0
    private var uVsEye = 0
    private var uSun = 0
    private var uAlpha = 0
    private var uTexMix = 0
    private var uSpec = 0
    private var uMetal = 0
    private var uRough = 0
    private var uCoat = 0
    private var uMatFx = 0
    private var uNMat = 0
    private var uZoneFx = 0
    private var uTime = 0
    private var uVsTime = 0
    private var uTex = 0
    private var uGiTex = 0
    private var uRoughTex = 0
    private var uWaveMode = 0
    private var uVsWaveMode = 0
    private var uVsSkinMode = 0
    private var uVsPlayerPos = -1
    private var uDqR = 0
    private var uDqD = 0
    private var uMapSize = 0
    private var giTexId = 0
    private var terrainCtrlTexId = 0
    private var terrainCtrlBytes: ByteArray? = null
    private var terrainCtrlRes = 256
    private var lastGiSig = -1L
    private var lastDt = 0.016f

    private var skyUTime = -1
    private var tUShadowNear = -1
    private var tUShadowFar = -1
    private var tUNearVp = -1
    private var tUFarVp = -1
    private var tUShadowActive = -1
    private var rUShadowNear = -1
    private var rUShadowFar = -1
    private var rUNearVp = -1
    private var rUFarVp = -1
    private var rUShadowActive = -1
    private var uShadowNear = -1
    private var uShadowFar = -1
    private var uNearVp = -1
    private var uFarVp = -1
    private var uShadowActive = -1

    private val shadows = ShadowCascadeSystem()
    private val effects = BattleEffects()
    private lateinit var planeMeshes: PlaneMeshes
    private val shadowModelTmp = FloatArray(16)

    // Lower golden-hour sun angle for long, dramatic, readable shadows
    private val sunX = 0.54f
    private val sunY = 0.58f
    private val sunZ = 0.61f

    private var tex: ProceduralTextures? = null
    private lateinit var meshBox: GpuMesh
    private lateinit var meshChamfer: GpuMesh
    private lateinit var meshSphere: GpuMesh
    private lateinit var meshDome: GpuMesh
    private lateinit var meshCapsule: GpuMesh
    private lateinit var meshCloud: GpuMesh
    private lateinit var meshParachute: GpuMesh
    private lateinit var charProps: CharacterPropMeshes
    private lateinit var chunkedTerrain: ChunkedTerrain
    private lateinit var sculptedMeshes: SculptedWorldMeshes
    private val rockColors = arrayOf(
        floatArrayOf(0.56f, 0.55f, 0.52f),
        floatArrayOf(0.60f, 0.56f, 0.50f),
        floatArrayOf(0.50f, 0.52f, 0.54f),
    )
    private var lastCamFx = 0f
    private var lastCamFz = 1f
    private lateinit var meshOcean: GpuMesh
    private lateinit var meshCyl: GpuMesh
    private lateinit var meshCylC: GpuMesh
    private lateinit var meshWheel: GpuMesh
    private lateinit var meshCone: GpuMesh
    private lateinit var meshWall: GpuMesh
    private lateinit var meshSky: GpuMesh
    private lateinit var meshRoadConcrete: GpuMesh
    private lateinit var meshRoadAsphalt: GpuMesh
    private lateinit var meshRoadLines: GpuMesh
    private var staticCache: StaticWorldCache? = null

    private val grassGrid = 10
    private val grassChunkSpan = GameConst.MAP / grassGrid
    private val grassChunks = Array<GpuMesh?>(grassGrid * grassGrid) { null }
    private val grassCloseChunks = Array<GpuMesh?>(grassGrid * grassGrid) { null }
    private val flowerChunks = Array<GpuMesh?>(grassGrid * grassGrid) { null }
    private val pebbleChunks = Array<GpuMesh?>(grassGrid * grassGrid) { null }
    private val leafChunks = Array<GpuMesh?>(grassGrid * grassGrid) { null }

    private val modelMat = FloatArray(16)
    private val normalMat = FloatArray(9)
    private val identityMat4 = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f,
    )
    private val identityMat3 = floatArrayOf(
        1f, 0f, 0f,
        0f, 1f, 0f,
        0f, 0f, 1f,
    )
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
    private var lastHasVCol = -1

    // Reusable color arrays to avoid GC churn per frame
    private val cOcean = floatArrayOf(0.14f, 0.42f, 0.62f)
    private val cGrass = floatArrayOf(0.36f, 0.48f, 0.24f)
    private val cGrassLush = floatArrayOf(0.32f, 0.56f, 0.21f)
    private val cGrassDry = floatArrayOf(0.62f, 0.56f, 0.26f)
    private val cPebble = floatArrayOf(0.84f, 0.81f, 0.76f)
    private val cDryLeaf = floatArrayOf(0.68f, 0.44f, 0.21f)
    private val cConcrete = floatArrayOf(0.58f, 0.56f, 0.52f)
    private val cAsphalt = floatArrayOf(0.24f, 0.26f, 0.29f)
    private val cYellow = floatArrayOf(0.95f, 0.78f, 0.24f)
    private val cCloud = floatArrayOf(0.99f, 0.99f, 1.00f)
    private val cSnow = floatArrayOf(0.94f, 0.96f, 0.99f)
    private val cTire = floatArrayOf(0.09f, 0.10f, 0.11f)
    private val cShadow = floatArrayOf(0.08f, 0.07f, 0.06f)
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
    private val cMuzzleHot = floatArrayOf(1.00f, 0.96f, 0.72f)
    private val cTracerSniper = floatArrayOf(1.00f, 0.96f, 0.72f)
    private val cTracerRifle = floatArrayOf(1.00f, 0.78f, 0.30f)
    private val cTracerSmg = floatArrayOf(0.58f, 0.92f, 1.00f)
    private val cTracerShotgun = floatArrayOf(1.00f, 0.56f, 0.20f)
    private val cTracer = floatArrayOf(1.00f, 0.90f, 0.42f)
    private val cShellRed = floatArrayOf(0.84f, 0.16f, 0.14f)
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
    private val visibleRarePickups = ArrayList<com.example.game.Pickup>(32)
    private val fadedPoles = ArrayList<com.example.game.UtilityPole>(16)
    private val cPoleWood = floatArrayOf(0.36f, 0.28f, 0.20f)
    private val cPoleConc = floatArrayOf(0.50f, 0.49f, 0.46f)
    private val cInsulator = floatArrayOf(0.76f, 0.78f, 0.74f)
    private val cTransformer = floatArrayOf(0.32f, 0.34f, 0.33f)
    private val cRustDark = floatArrayOf(0.38f, 0.21f, 0.14f)
    private val cAmmoOlive = floatArrayOf(0.24f, 0.31f, 0.16f)
    private val cAmmoOliveDark = floatArrayOf(0.18f, 0.24f, 0.12f)
    private val cBrass = floatArrayOf(0.88f, 0.72f, 0.24f)
    private val cCopperTip = floatArrayOf(0.78f, 0.42f, 0.18f)
    private var vehicleGroundY = 0f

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

    private val skel = DualQuatSkeleton()
    private val charPose = CharacterPose()
    private val animStateMachine = AnimStateMachine()
    private val clothSim = ClothSimulator(GameConst.NUM_PLAYERS + 4)
    private var clothReady = false
    private val clothIdentityMat = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f,
    )
    private val clothIdentityNMat = floatArrayOf(
        1f, 0f, 0f,
        0f, 1f, 0f,
        0f, 0f, 1f,
    )
    private lateinit var characterLods: SkinnedCharacterMeshes.LodSet
    private val glbPlayer = GlbCharacterRenderer()
    private var activeSkinPlayer: Combatant? = null
    private val skinModelMat = FloatArray(16)
    private val skinNormalMat = FloatArray(9)

    private val playerVehicleChassisMat = FloatArray(16)
    private var hasPlayerVehicleChassisMat = false

    private val rigDrawFn = MatrixDrawFn { mesh, model, normal, col, textureId, mat ->
        GLES20.glUniformMatrix4fv(uM, 1, false, model, 0)
        GLES20.glUniformMatrix3fv(uNMat, 1, false, normal, 0)
        GLES20.glUniform3f(uCol, col[0], col[1], col[2])
        GLES20.glUniform1f(uAlpha, mat.alpha)
        GLES20.glUniform1f(uTexMix, mat.texMix)
        GLES20.glUniform1f(uSpec, 1f - mat.rough)
        GLES20.glUniform1f(uMetal, mat.metal)
        GLES20.glUniform1f(uRough, mat.rough)
        GLES20.glUniform1f(uCoat, mat.coat)
        GLES20.glUniform3f(uMatFx, mat.sss, mat.aniso, mat.rim)
        val translucent = mat.alpha < 0.96f
        if (translucent) GLES20.glDepthMask(false)
        bindAndDraw(mesh, textureId)
        if (translucent) GLES20.glDepthMask(true)
    }
    private val boneRig = BoneRig(rigDrawFn)
    private val vehicleRig = BoneRig(rigDrawFn)

    private val drawSkinnedLodFn: (CharacterMeshLod, FloatArray, FloatArray, FloatArray, PbrMat, PbrMat, PbrMat) -> Unit = { lod, colBody, colPants, colSkin, matBody, matPants, matSkin ->
        val pl = activeSkinPlayer
        val textures = tex
        if (pl != null && textures != null) {
            val c = cos(-pl.ang)
            val s = sin(-pl.ang)
            skinModelMat[0] = c; skinModelMat[1] = 0f; skinModelMat[2] = -s; skinModelMat[3] = 0f
            skinModelMat[4] = 0f; skinModelMat[5] = 1f; skinModelMat[6] = 0f; skinModelMat[7] = 0f
            skinModelMat[8] = s; skinModelMat[9] = 0f; skinModelMat[10] = c; skinModelMat[11] = 0f
            skinModelMat[12] = pl.x; skinModelMat[13] = pl.py; skinModelMat[14] = pl.y; skinModelMat[15] = 1f
            skinNormalMat[0] = c; skinNormalMat[1] = 0f; skinNormalMat[2] = -s
            skinNormalMat[3] = 0f; skinNormalMat[4] = 1f; skinNormalMat[5] = 0f
            skinNormalMat[6] = s; skinNormalMat[7] = 0f; skinNormalMat[8] = c

            GLES20.glUniformMatrix4fv(uM, 1, false, skinModelMat, 0)
            GLES20.glUniformMatrix3fv(uNMat, 1, false, skinNormalMat, 0)
            GLES20.glUniform1f(uVsSkinMode, 1f)
            if (uDqR >= 0) GLES20.glUniform4fv(uDqR, SkeletonBones.COUNT, skel.skinReal, 0)
            if (uDqD >= 0) GLES20.glUniform4fv(uDqD, SkeletonBones.COUNT, skel.skinDual, 0)
            if (aBone >= 0) GLES20.glEnableVertexAttribArray(aBone)
            if (aWeight >= 0) GLES20.glEnableVertexAttribArray(aWeight)
            if (lastHasVCol != 0) {
                if (aVCol >= 0) {
                    GLES20.glDisableVertexAttribArray(aVCol)
                    GLES20.glVertexAttrib4f(aVCol, 1f, 1f, 1f, 1f)
                }
                lastHasVCol = 0
            }

            fun drawPartSkinned(sMesh: SkinnedMesh, col: FloatArray, texId: Int, mat: PbrMat) {
                if (sMesh.vertexCount <= 0) return
                if (lastTex != texId) {
                    lastTex = texId
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
                }
                GLES20.glUniform3f(uCol, col[0], col[1], col[2])
                GLES20.glUniform1f(uAlpha, mat.alpha)
                GLES20.glUniform1f(uTexMix, mat.texMix)
                GLES20.glUniform1f(uSpec, 1f - mat.rough)
                GLES20.glUniform1f(uMetal, mat.metal)
                GLES20.glUniform1f(uRough, mat.rough)
                GLES20.glUniform1f(uCoat, mat.coat)
                GLES20.glUniform3f(uMatFx, mat.sss, mat.aniso, mat.rim)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, sMesh.vbo)
                if (aP >= 0) GLES20.glVertexAttribPointer(aP, 3, GLES20.GL_FLOAT, false, 48, 0)
                if (aN >= 0) GLES20.glVertexAttribPointer(aN, 3, GLES20.GL_FLOAT, false, 48, 12)
                if (aUV >= 0) GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, 48, 24)
                if (aBone >= 0) GLES20.glVertexAttribPointer(aBone, 2, GLES20.GL_FLOAT, false, 48, 32)
                if (aWeight >= 0) GLES20.glVertexAttribPointer(aWeight, 2, GLES20.GL_FLOAT, false, 48, 40)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, sMesh.vertexCount)
            }

            drawPartSkinned(lod.torsoJacket, colBody, textures.camo, matBody)
            drawPartSkinned(lod.pantsAndBoots, colPants, textures.camo, matPants)
            drawPartSkinned(lod.skinParts, colSkin, textures.stucco, matSkin)

            if (aBone >= 0) {
                GLES20.glDisableVertexAttribArray(aBone)
                GLES20.glVertexAttrib2f(aBone, 0f, 0f)
            }
            if (aWeight >= 0) {
                GLES20.glDisableVertexAttribArray(aWeight)
                GLES20.glVertexAttrib2f(aWeight, 1f, 0f)
            }
            GLES20.glUniform1f(uVsSkinMode, 0f)
            lastVbo = -1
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
            // Draw every vehicle part inside the slope-aligned, suspension-bounced rigid chassis frame
            vehicleRig.push()
            vehicleRig.translate(f, y, r)
            if (yawY != 0f) vehicleRig.rotateY(yawY)
            if (rollX != 0f) vehicleRig.rotateX(rollX)
            if (pitchZ != 0f) vehicleRig.rotateZ(pitchZ)
            if (spinY != 0f) vehicleRig.rotateY(spinY)
            vehicleRig.draw(mesh, 0f, 0f, 0f, sx, sy, sz, col, textureId, mat)
            vehicleRig.pop()
        }

        override fun drawGroundShadow(
            ox: Float, oz: Float, ang: Float,
            rx: Float, rz: Float,
            alpha: Float,
            textureId: Int,
        ) {
            draw(meshCyl, ox, vehicleGroundY + 0.45f, oz, rx, 0.6f, rz, -ang, cShadow, alpha, textureId, 0f, 0f)
        }
    }

    fun initGl(): Boolean {
        return try {
            initialized = false
            engine.updateLoadingProgress(0.08f, "Compiling shaders...")
            GLES20.glClearColor(0.76f, 0.87f, 0.95f, 1f)
            skyProg = try {
                linkProgram(SKY_VS, SKY_FS)
            } catch (t: Throwable) {
                Log.e(TAG, "Primary sky shader failed, falling back to simple gradient sky", t)
                linkProgram(SKY_SIMPLE_VS, SKY_SIMPLE_FS)
            }
            worldProg = try {
                linkProgram(WORLD_VS, WORLD_FS)
            } catch (t: Throwable) {
                Log.e(TAG, "Primary world shader failed, falling back to simple shader", t)
                linkProgram(WORLD_SIMPLE_VS, WORLD_SIMPLE_FS)
            }
            terrainProg = try {
                linkProgram(TERRAIN_VS, TERRAIN_FS)
            } catch (t: Throwable) {
                Log.e(TAG, "Terrain PBR shader failed, falling back to worldProg", t)
                0
            }
            if (terrainProg != 0) {
                tAP = GLES20.glGetAttribLocation(terrainProg, "p")
                tAN = GLES20.glGetAttribLocation(terrainProg, "n")
                tUVp = GLES20.glGetUniformLocation(terrainProg, "vp")
                tUVsEye = GLES20.glGetUniformLocation(terrainProg, "uVsEye")
                tUMapSize = GLES20.glGetUniformLocation(terrainProg, "uMapSize")
                tUSun = GLES20.glGetUniformLocation(terrainProg, "sun")
                tUTime = GLES20.glGetUniformLocation(terrainProg, "uTime")
                tUTexGrass = GLES20.glGetUniformLocation(terrainProg, "uTexGrass")
                tUGiTex = GLES20.glGetUniformLocation(terrainProg, "uGiTex")
                tUTexDirt = GLES20.glGetUniformLocation(terrainProg, "uTexDirt")
                tUTexRock = GLES20.glGetUniformLocation(terrainProg, "uTexRock")
                tUTexNormRough = GLES20.glGetUniformLocation(terrainProg, "uTexNormRough")
                tUTexCtrl = GLES20.glGetUniformLocation(terrainProg, "uTexCtrl")
                tUShadowNear = GLES20.glGetUniformLocation(terrainProg, "uShadowNear")
                tUShadowFar = GLES20.glGetUniformLocation(terrainProg, "uShadowFar")
                tUNearVp = GLES20.glGetUniformLocation(terrainProg, "uNearVp")
                tUFarVp = GLES20.glGetUniformLocation(terrainProg, "uFarVp")
                tUShadowActive = GLES20.glGetUniformLocation(terrainProg, "uShadowActive")
            }
            roadProg = try {
                linkProgram(ROAD_VS, ROAD_FS)
            } catch (t: Throwable) {
                Log.e(TAG, "Road PBR shader failed, falling back to worldProg", t)
                0
            }
            if (roadProg != 0) {
                rAP = GLES20.glGetAttribLocation(roadProg, "p")
                rAN = GLES20.glGetAttribLocation(roadProg, "n")
                rAUV = GLES20.glGetAttribLocation(roadProg, "uv")
                rAVCol = GLES20.glGetAttribLocation(roadProg, "aVCol")
                rUVp = GLES20.glGetUniformLocation(roadProg, "vp")
                rUVsEye = GLES20.glGetUniformLocation(roadProg, "uVsEye")
                rUMapSize = GLES20.glGetUniformLocation(roadProg, "uMapSize")
                rUSun = GLES20.glGetUniformLocation(roadProg, "sun")
                rUAsphalt = GLES20.glGetUniformLocation(roadProg, "uAsphaltTex")
                rUNorm = GLES20.glGetUniformLocation(roadProg, "uRoadNorm")
                rUDirt = GLES20.glGetUniformLocation(roadProg, "uDirtTex")
                rUGiTex = GLES20.glGetUniformLocation(roadProg, "uGiTex")
                rUShadowNear = GLES20.glGetUniformLocation(roadProg, "uShadowNear")
                rUShadowFar = GLES20.glGetUniformLocation(roadProg, "uShadowFar")
                rUNearVp = GLES20.glGetUniformLocation(roadProg, "uNearVp")
                rUFarVp = GLES20.glGetUniformLocation(roadProg, "uFarVp")
                rUShadowActive = GLES20.glGetUniformLocation(roadProg, "uShadowActive")
            }

            skyAP = GLES20.glGetAttribLocation(skyProg, "p")
            skyUVp = GLES20.glGetUniformLocation(skyProg, "vp")
            skyUSun = GLES20.glGetUniformLocation(skyProg, "sun")
            skyUTime = GLES20.glGetUniformLocation(skyProg, "uTime")

            aP = GLES20.glGetAttribLocation(worldProg, "p")
            aN = GLES20.glGetAttribLocation(worldProg, "n")
            aUV = GLES20.glGetAttribLocation(worldProg, "uv")
            aVCol = GLES20.glGetAttribLocation(worldProg, "aVCol")
            aBone = GLES20.glGetAttribLocation(worldProg, "aBone")
            aWeight = GLES20.glGetAttribLocation(worldProg, "aWeight")
            uVp = GLES20.glGetUniformLocation(worldProg, "vp")
            uM = GLES20.glGetUniformLocation(worldProg, "m")
            uNMat = GLES20.glGetUniformLocation(worldProg, "nMat")
            uCol = GLES20.glGetUniformLocation(worldProg, "col")
            uVsEye = GLES20.glGetUniformLocation(worldProg, "uVsEye")
            uSun = GLES20.glGetUniformLocation(worldProg, "sun")
            uAlpha = GLES20.glGetUniformLocation(worldProg, "alpha")
            uTexMix = GLES20.glGetUniformLocation(worldProg, "texMix")
            uSpec = GLES20.glGetUniformLocation(worldProg, "spec")
            uMetal = GLES20.glGetUniformLocation(worldProg, "uMetal")
            uRough = GLES20.glGetUniformLocation(worldProg, "uRough")
            uCoat = GLES20.glGetUniformLocation(worldProg, "uCoat")
            uMatFx = GLES20.glGetUniformLocation(worldProg, "uMatFx")
            uZoneFx = GLES20.glGetUniformLocation(worldProg, "zoneFx")
            uTime = GLES20.glGetUniformLocation(worldProg, "uTime")
            uVsTime = GLES20.glGetUniformLocation(worldProg, "uVsTime")
            uTex = GLES20.glGetUniformLocation(worldProg, "tex")
            uGiTex = GLES20.glGetUniformLocation(worldProg, "giTex")
            uRoughTex = GLES20.glGetUniformLocation(worldProg, "uRoughTex")
            uWaveMode = GLES20.glGetUniformLocation(worldProg, "uWaveMode")
            uVsWaveMode = GLES20.glGetUniformLocation(worldProg, "uVsWaveMode")
            uVsSkinMode = GLES20.glGetUniformLocation(worldProg, "uVsSkinMode")
            uVsPlayerPos = GLES20.glGetUniformLocation(worldProg, "uVsPlayerPos")
            uDqR = GLES20.glGetUniformLocation(worldProg, "uDqR[0]").let {
                if (it >= 0) it else GLES20.glGetUniformLocation(worldProg, "uDqR")
            }
            uDqD = GLES20.glGetUniformLocation(worldProg, "uDqD[0]").let {
                if (it >= 0) it else GLES20.glGetUniformLocation(worldProg, "uDqD")
            }
            uMapSize = GLES20.glGetUniformLocation(worldProg, "uMapSize")
            uShadowNear = GLES20.glGetUniformLocation(worldProg, "uShadowNear")
            uShadowFar = GLES20.glGetUniformLocation(worldProg, "uShadowFar")
            uNearVp = GLES20.glGetUniformLocation(worldProg, "uNearVp")
            uFarVp = GLES20.glGetUniformLocation(worldProg, "uFarVp")
            uShadowActive = GLES20.glGetUniformLocation(worldProg, "uShadowActive")
            shadows.init(::linkProgram)
            effects.init(::linkProgram)

            val giIds = IntArray(2)
            GLES20.glGenTextures(2, giIds, 0)
            giTexId = giIds[0]
            terrainCtrlTexId = giIds[1]
            for (tid in giIds) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tid)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            }
            lastGiSig = -1L
            staticCache = null

            tex = ProceduralTextures { prog, label ->
                engine.updateLoadingProgress(prog, label)
            }
            engine.updateLoadingProgress(0.62f, "Building terrain & sculpted props...")
            meshBox = makeBox(1f)
            meshChamfer = makeChamferBoxMesh(bevel = 0.16f)
            meshSphere = makeSphereMesh(rings = 8, slices = 12)
            meshDome = makeDomeMesh(rings = 6, slices = 12)
            meshCapsule = makeCapsuleMesh(hemiRings = 3, slices = 10)
            meshCloud = makeCloudMesh()
            meshParachute = makeParachuteMesh()
            charProps = CharacterPropMeshes(
                chamferBox = meshChamfer,
                sphere = meshSphere,
                dome = meshDome,
                capsule = meshCapsule,
            )
            chunkedTerrain = HighPolySculpt.buildChunkedTerrain()
            sculptedMeshes = HighPolySculpt.buildSculptedMeshes(::uploadColoredMesh)
            engine.updateLoadingProgress(0.74f, "Building roads, aircraft & characters...")
            meshOcean = makeOceanMesh(seg = 40)
            meshCyl = makeCyl(12, 1f, 1f, true, 1f, centered = false)
            meshCylC = makeCyl(14, 0.5f, 0.5f, true, 2f, centered = true)
            meshWheel = makeWheelMesh(seg = 14, radius = 0.5f, width = 1f, uRep = 2f)
            meshCone = makeCyl(10, 1f, 0f, true, 1f, centered = false)
            meshWall = makeCyl(48, 1f, 1f, false, 6f, centered = false)
            meshSky = makeSky()
            meshRoadConcrete = makeRoadConcreteMesh()
            meshRoadAsphalt = makeRoadAsphaltMesh()
            meshRoadLines = makeRoadLinesMesh()
            planeMeshes = PlaneDrawer.createMeshes(::uploadMesh)
            characterLods = SkinnedCharacterMeshes.createAll()
            glbPlayer.loadFromAssets(assets, GlbCharacterRenderer.ASSET_PATH)
            clothReady = try {
                clothSim.initGl()
                clothSim.dynamicVbo != 0
            } catch (_: Throwable) {
                false
            }
            synchronized(engine.lock) {
                engine.updateLoadingProgress(0.84f, "Generating foliage & ground detail...")
                rebuildGiTextureIfNeeded()
                makeGrassChunks()
                makeGroundDetailChunks()
                engine.updateLoadingProgress(0.93f, "Batching buildings & scenery...")
                rebuildStaticWorldIfNeeded()
            }
            lastNs = System.nanoTime()
            initialized = true
            engine.updateLoadingProgress(0.98f, "Rendering first frame...")
            true
        } catch (t: Throwable) {
            Log.e(TAG, "GL init failed", t)
            initialized = false
            engine.updateLoadingProgress(1f, "Ready", ready = true)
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
        lastDt = dt

        engine.step(dt)

        GLES20.glViewport(0, 0, viewW, viewH)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        synchronized(engine.lock) {
            renderScene(textures)
        }
        if (!engine.loadingState.isReady) {
            engine.updateLoadingProgress(1f, "Ready", ready = true)
        }
    }

    private fun renderScene(tex: ProceduralTextures) {
        val p = engine.player ?: return
        val isLob = engine.phase == GamePhase.LOBBY
        val freeCam = !isLob && engine.freeCamEnabled
        val hideSelf = !isLob && !freeCam && (engine.scoped || (engine.config.fpp && !p.parachuting) || p.inPlane)
        val baseFov = when {
            isLob -> 54f
            freeCam -> 64f
            p.inPlane -> 68f
            p.parachuting -> if (p.parachuteOpen) 62f else 70f + p.diveBlend * 8f
            engine.scoped -> p.currentWeapon().scopeFov
            engine.sprinting -> 66f
            p.vehicle != null -> 64f
            else -> 58f
        }
        val tFov = (baseFov + if (isLob || freeCam) 0f else engine.fovPunch).coerceIn(14f, 80f)
        curFov += (tFov - curFov) * 0.22f
        val nearPlane = when {
            p.inPlane || p.parachuting -> 16f
            freeCam -> 6f
            else -> 3f
        }
        val farPlane = when {
            freeCam -> 12500f
            p.inPlane || p.parachuting -> 16000f
            else -> 9600f
        }
        setPerspective(projMat, curFov * 0.017453f, viewW.toFloat() / max(1, viewH), nearPlane, farPlane)

        val worldT = engine.worldT
        val eye: FloatArray
        val tgt: FloatArray
        if (isLob) {
            val oa = worldT * 0.14f
            val cxLob = GameConst.ROAD_BIKRAMGANJ_X - 600f
            val cyLob = GameConst.ROAD_EW_Y
            val baseTgtY = terrainHeight(cxLob, cyLob)
            val exLob = cxLob + cos(oa) * 900f
            val ezLob = cyLob + sin(oa) * 900f
            rawEye[0] = exLob
            rawEye[1] = max(terrainHeight(exLob, ezLob) + 120f, baseTgtY + 260f) + sin(worldT * 0.3f) * 24f
            rawEye[2] = ezLob
            rawTgt[0] = cxLob; rawTgt[1] = baseTgtY + 48f; rawTgt[2] = cyLob
            camInit = false
            eye = rawEye; tgt = rawTgt
        } else if (freeCam) {
            val cosP = cos(engine.freeCamPitch)
            val fx = cos(engine.freeCamAng) * cosP
            val fy = sin(engine.freeCamPitch)
            val fz = sin(engine.freeCamAng) * cosP
            rawEye[0] = engine.freeCamX
            rawEye[1] = engine.freeCamY
            rawEye[2] = engine.freeCamZ
            rawTgt[0] = engine.freeCamX + fx * 220f
            rawTgt[1] = engine.freeCamY + fy * 220f
            rawTgt[2] = engine.freeCamZ + fz * 220f
            if (!camInit) {
                smoothEye[0] = rawEye[0]; smoothEye[1] = rawEye[1]; smoothEye[2] = rawEye[2]
                smoothTgt[0] = rawTgt[0]; smoothTgt[1] = rawTgt[1]; smoothTgt[2] = rawTgt[2]
                camInit = true
            } else {
                val ck = 0.72f
                for (ci in 0..2) {
                    smoothEye[ci] += (rawEye[ci] - smoothEye[ci]) * ck
                    smoothTgt[ci] += (rawTgt[ci] - smoothTgt[ci]) * ck
                }
            }
            eye = smoothEye; tgt = smoothTgt
        } else if (p.inPlane && engine.plane.active) {
            val pln = engine.plane
            val fx = cos(p.ang); val fz = sin(p.ang)
            val cosP = cos(p.pitch)
            val cb = 320f
            rawEye[0] = pln.x - fx * cb * cosP
            rawEye[1] = max(terrainHeight(rawEye[0], pln.y - fz * cb * cosP) + 40f, pln.z + 115f - sin(p.pitch) * 180f)
            rawEye[2] = pln.y - fz * cb * cosP
            rawTgt[0] = pln.x + fx * 190f
            rawTgt[1] = pln.z - 28f + sin(p.pitch) * 320f
            rawTgt[2] = pln.y + fz * 190f
            if (!camInit) {
                smoothEye[0] = rawEye[0]; smoothEye[1] = rawEye[1]; smoothEye[2] = rawEye[2]
                smoothTgt[0] = rawTgt[0]; smoothTgt[1] = rawTgt[1]; smoothTgt[2] = rawTgt[2]
                camInit = true
            } else {
                val ck = 0.28f
                for (ci in 0..2) {
                    smoothEye[ci] += (rawEye[ci] - smoothEye[ci]) * ck
                    smoothTgt[ci] += (rawTgt[ci] - smoothTgt[ci]) * ck
                }
            }
            eye = smoothEye; tgt = smoothTgt
        } else {
            val a = p.ang
            val fx = cos(a); val fz = sin(a)
            val rx = -fz; val rz = fx
            val sh = if (engine.shake > 0.2f) sin(worldT * 90f) * engine.shake else 0f
            val onMuleTpp = p.vehicle?.kind == VehicleKind.MULE && !engine.config.fpp
            val cb = when {
                p.parachuting && p.parachuteOpen -> 196f
                p.parachuting -> 134f - sin(p.pitch) * 32f
                onMuleTpp -> 158f
                p.vehicle != null -> 192f
                engine.scoped -> -8f
                engine.config.fpp -> -6f
                else -> 134f
            }
            val cr = when {
                onMuleTpp -> 0f
                hideSelf || p.parachuting -> 0f
                p.vehicle != null -> 10f
                else -> 28f
            }
            val tgtSide = when {
                onMuleTpp -> 0f
                hideSelf || p.parachuting -> 0f
                p.vehicle != null -> 8f
                else -> 21f
            }
            val crouchDrop = if (p.crouch) 11f else if (p.landingRollT > 0f) sin((p.landingRollT / 0.42f).coerceIn(0f, 1f) * 3.1415927f) * 9f else 0f
            val cy = when {
                p.parachuting && p.parachuteOpen -> p.py + 62f - sin(p.pitch) * 86f
                p.parachuting -> p.py + 52f + p.diveBlend * 28f - sin(p.pitch) * 92f
                onMuleTpp -> 76f + p.py
                p.vehicle != null -> 86f + p.py - crouchDrop
                hideSelf -> 35f + p.py - crouchDrop
                else -> 72f + p.py - crouchDrop
            }
            var camBlocked = false
            rawEye[0] = p.x - fx * cb + rx * cr + sh
            rawEye[1] = cy
            rawEye[2] = p.y - fz * cb + rz * cr + sh
            if (p.vehicle != null) {
                val ox = p.x
                val oy = p.py + 22f
                val oz = p.y
                var tMin = 1.0f
                fun clipBox(bx: Float, byMin: Float, bz: Float, bw: Float, bh: Float, bd: Float) {
                    val dx = rawEye[0] - ox
                    val dy = rawEye[1] - oy
                    val dz = rawEye[2] - oz
                    var t0 = 0f
                    var t1 = tMin
                    fun slab(o: Float, d: Float, mn: Float, mx: Float): Boolean {
                        if (abs(d) < 0.0001f) return o in mn..mx
                        var inv0 = (mn - o) / d
                        var inv1 = (mx - o) / d
                        if (inv0 > inv1) { val tmp = inv0; inv0 = inv1; inv1 = tmp }
                        t0 = max(t0, inv0)
                        t1 = min(t1, inv1)
                        return t0 <= t1
                    }
                    if (!slab(ox, dx, bx, bx + bw)) return
                    if (!slab(oy, dy, byMin, byMin + bh)) return
                    if (!slab(oz, dz, bz, bz + bd)) return
                    if (t0 in 0.14f..tMin) {
                        tMin = t0
                    }
                }
                for (h in engine.houses) {
                    if (abs(h.x + h.w * 0.5f - ox) < 360f && abs(h.y + h.h * 0.5f - oz) < 360f) {
                        clipBox(h.x - 4f, h.baseY, h.y - 4f, h.w + 8f, GameConst.ROOF_HEIGHT, h.h + 8f)
                    }
                }
                for (hut in engine.huts) {
                    if (abs(hut.x + hut.w * 0.5f - ox) < 220f && abs(hut.y + hut.h * 0.5f - oz) < 220f) {
                        clipBox(hut.x - 4f, hut.baseY, hut.y - 4f, hut.w + 8f, hut.height, hut.h + 8f)
                    }
                }
                for (t in engine.towers) {
                    if (abs(t.x + t.w * 0.5f - ox) < 200f && abs(t.y + t.h * 0.5f - oz) < 200f) {
                        clipBox(t.x - 4f, t.baseY, t.y - 4f, t.w + 8f, t.height, t.h + 8f)
                    }
                }
                for (c in engine.containers) {
                    if (abs(c.x - ox) < 160f && abs(c.y - oz) < 160f) {
                        clipBox(c.x - c.w * 0.5f - 4f, c.baseY, c.y - c.h * 0.5f - 4f, c.w + 8f, c.height, c.h + 8f)
                    }
                }
                if (tMin < 0.99f) {
                    val pullT = (tMin - 0.06f).coerceIn(0.24f, 0.98f)
                    rawEye[0] = ox + (rawEye[0] - ox) * pullT
                    rawEye[1] = oy + (rawEye[1] - oy) * pullT
                    rawEye[2] = oz + (rawEye[2] - oz) * pullT
                    camBlocked = true
                }
            }
            val eyeGround = terrainHeight(rawEye[0], rawEye[2])
            rawEye[1] = max(rawEye[1], eyeGround + 16f)
            rawTgt[0] = p.x + fx * (if (p.parachuting) 230f else 200f) + rx * tgtSide
            rawTgt[1] = when {
                p.parachuting && p.parachuteOpen -> p.py + 18f + sin(p.pitch) * 215f
                p.parachuting -> p.py + 12f + sin(p.pitch) * 235f
                onMuleTpp -> 28f + p.py + sin(p.pitch) * 185f
                hideSelf -> 33f + p.py - crouchDrop + sin(p.pitch) * 185f
                else -> 28f + p.py - crouchDrop + sin(p.pitch) * 185f
            }
            rawTgt[2] = p.y + fz * (if (p.parachuting) 230f else 200f) + rz * tgtSide
            if (!camInit) {
                smoothEye[0] = rawEye[0]; smoothEye[1] = rawEye[1]; smoothEye[2] = rawEye[2]
                smoothTgt[0] = rawTgt[0]; smoothTgt[1] = rawTgt[1]; smoothTgt[2] = rawTgt[2]
                camInit = true
            } else {
                val ck = when {
                    p.parachuting -> 0.24f
                    p.vehicle != null && camBlocked -> 0.56f
                    p.vehicle != null -> 0.26f
                    else -> 0.62f
                }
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

        // World opaque pass (sky dome renders afterwards at far plane for hardware Early-Z savings)
        GLES20.glDepthMask(true)
        GLES20.glDepthFunc(GLES20.GL_LESS)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        setLookAt(viewMat, eye[0], eye[1], eye[2], tgt[0], tgt[1], tgt[2])
        mulMat(vpMat, projMat, viewMat)
        System.arraycopy(vpMat, 0, engine.lastVp, 0, 16)

        rebuildGiTextureIfNeeded()
        val worldStatic = rebuildStaticWorldIfNeeded()
        val gfxQuality = engine.config.graphicsQuality
        val playerMoving = !isLob && !freeCam && (p.moveBlend > 0.14f || p.vehicle != null)

        // Render cascaded RGBA-depth shadow maps (MEDIUM: near cascade, HIGH: near + far, LOW: disabled)
        shadows.renderCascades(
            quality = gfxQuality,
            eyeX = eye[0], eyeY = eye[1], eyeZ = eye[2],
            camFx = camFx, camFz = camFz,
            sunX = sunX, sunY = sunY, sunZ = sunZ,
            viewW = viewW, viewH = viewH,
            playerMoving = playerMoving,
        ) { cx, cz, halfExt, _, drawMesh ->
            fun inCascade(x: Float, z: Float, pad: Float): Boolean =
                abs(x - cx) <= halfExt + pad && abs(z - cz) <= halfExt + pad

            val isFarCascade = halfExt > 600f
            val hCount = min(engine.houses.size, worldStatic.houses.size)
            for (hi in 0 until hCount) {
                val h = engine.houses[hi]
                if (!inCascade(h.x + h.w * 0.5f, h.y + h.h * 0.5f, 360f)) continue
                val set = worldStatic.houses[hi]
                set.lower.buckets[StaticBucket.STUCCO.ordinal]?.let { drawMesh(it, null) }
                set.lower.buckets[StaticBucket.CONCRETE.ordinal]?.let { drawMesh(it, null) }
                set.lower.buckets[StaticBucket.BRICK.ordinal]?.let { drawMesh(it, null) }
                set.upper.buckets[StaticBucket.STUCCO.ordinal]?.let { drawMesh(it, null) }
                set.upper.buckets[StaticBucket.CONCRETE.ordinal]?.let { drawMesh(it, null) }
            }
            if (!isFarCascade) {
                val htCount = min(engine.huts.size, worldStatic.huts.size)
                for (hi in 0 until htCount) {
                    val hut = engine.huts[hi]
                    if (!inCascade(hut.x + hut.w * 0.5f, hut.y + hut.h * 0.5f, 180f)) continue
                    val s = worldStatic.huts[hi]
                    s.buckets[StaticBucket.STUCCO.ordinal]?.let { drawMesh(it, null) }
                    s.buckets[StaticBucket.WOOD.ordinal]?.let { drawMesh(it, null) }
                    s.buckets[StaticBucket.METAL_RUST.ordinal]?.let { drawMesh(it, null) }
                }
            }
            val tCount = min(engine.towers.size, worldStatic.towers.size)
            for (ti in 0 until tCount) {
                val t = engine.towers[ti]
                if (!inCascade(t.x + t.w * 0.5f, t.y + t.h * 0.5f, 180f)) continue
                val s = worldStatic.towers[ti]
                s.buckets[StaticBucket.CONCRETE.ordinal]?.let { drawMesh(it, null) }
                s.buckets[StaticBucket.METAL_RUST.ordinal]?.let { drawMesh(it, null) }
            }
            // Cast crisp tree/foliage shadows inside the active cascade (bounded to intersecting chunks)
            if (gfxQuality != GraphicsQuality.LOW) {
                val pg = worldStatic.propGrid
                val ps = worldStatic.propChunkSpan
                val sReach = halfExt + ps * 0.55f
                val sMinCx = ((cx - sReach) / ps).toInt().coerceIn(0, pg - 1)
                val sMaxCx = ((cx + sReach) / ps).toInt().coerceIn(0, pg - 1)
                val sMinCz = ((cz - sReach) / ps).toInt().coerceIn(0, pg - 1)
                val sMaxCz = ((cz + sReach) / ps).toInt().coerceIn(0, pg - 1)
                for (czI in sMinCz..sMaxCz) {
                    for (cxI in sMinCx..sMaxCx) {
                        val s = worldStatic.propChunks[czI * pg + cxI] ?: continue
                        s.buckets[StaticBucket.WOOD.ordinal]?.let { drawMesh(it, null) }
                        s.buckets[StaticBucket.FOLIAGE.ordinal]?.let { drawMesh(it, null) }
                        if (gfxQuality == GraphicsQuality.HIGH && !isFarCascade) {
                            s.buckets[StaticBucket.CONCRETE.ordinal]?.let { drawMesh(it, null) }
                            s.buckets[StaticBucket.CRATE.ordinal]?.let { drawMesh(it, null) }
                        }
                    }
                }
            }
            for (v in engine.vehicles) {
                if (!inCascade(v.x, v.y, 90f)) continue
                val gy = if (v.cachedTerrainInit) v.cachedGroundY else terrainHeight(v.x, v.y)
                val ca = cos(-v.ang); val sa = sin(-v.ang)
                val sx = v.kind.length; val sy = 30f; val sz = v.kind.width
                shadowModelTmp[0] = ca * sx; shadowModelTmp[1] = 0f; shadowModelTmp[2] = -sa * sx; shadowModelTmp[3] = 0f
                shadowModelTmp[4] = 0f; shadowModelTmp[5] = sy; shadowModelTmp[6] = 0f; shadowModelTmp[7] = 0f
                shadowModelTmp[8] = sa * sz; shadowModelTmp[9] = 0f; shadowModelTmp[10] = ca * sz; shadowModelTmp[11] = 0f
                shadowModelTmp[12] = v.x; shadowModelTmp[13] = gy + 16f; shadowModelTmp[14] = v.y; shadowModelTmp[15] = 1f
                drawMesh(meshBox, shadowModelTmp)
            }
        }

        lastCamFx = camFx
        lastCamFz = camFz
        // Draw terrain with dedicated anti-tiling multi-biome PBR + normal + puddle + shadow shader
        if (terrainProg != 0 && terrainCtrlTexId != 0) {
            drawTerrain(tex, eye, worldT, gfxQuality)
        }
        // Draw weathered cracked asphalt roads with potholes, tire tracks, patches & dirt edges
        if (roadProg != 0) {
            drawRoad(tex, eye)
        }

        GLES20.glUseProgram(worldProg)
        if (aP >= 0) GLES20.glEnableVertexAttribArray(aP)
        if (aN >= 0) GLES20.glEnableVertexAttribArray(aN)
        if (aUV >= 0) GLES20.glEnableVertexAttribArray(aUV)
        if (aBone >= 0) {
            GLES20.glDisableVertexAttribArray(aBone)
            GLES20.glVertexAttrib2f(aBone, 0f, 0f)
        }
        if (aWeight >= 0) {
            GLES20.glDisableVertexAttribArray(aWeight)
            GLES20.glVertexAttrib2f(aWeight, 1f, 0f)
        }
        GLES20.glUniformMatrix4fv(uVp, 1, false, vpMat, 0)
        GLES20.glUniform3f(uVsEye, eye[0], eye[1], eye[2])
        GLES20.glUniform3f(uSun, sunX, sunY, sunZ)
        GLES20.glUniform1f(uTime, worldT)
        GLES20.glUniform1f(uVsTime, worldT)
        GLES20.glUniform1f(uZoneFx, 0f)
        GLES20.glUniform1f(uVsSkinMode, 0f)
        if (uVsPlayerPos >= 0) {
            if (!isLob && !freeCam && !p.dead) {
                GLES20.glUniform3f(uVsPlayerPos, p.x, p.py, p.y)
            } else {
                GLES20.glUniform3f(uVsPlayerPos, p.x, p.py - 1000f, p.y)
            }
        }
        GLES20.glUniform3f(uMatFx, 0f, 0f, 0f)
        GLES20.glUniform1f(uMapSize, GameConst.MAP)
        setWaveMode(0f)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, giTexId)
        GLES20.glUniform1i(uGiTex, 1)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex.roughMap)
        GLES20.glUniform1i(uRoughTex, 2)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadows.activeNearTex())
        if (uShadowNear >= 0) GLES20.glUniform1i(uShadowNear, 3)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadows.activeFarTex())
        if (uShadowFar >= 0) GLES20.glUniform1i(uShadowFar, 4)
        if (uNearVp >= 0) GLES20.glUniformMatrix4fv(uNearVp, 1, false, shadows.nearVp, 0)
        if (uFarVp >= 0) GLES20.glUniformMatrix4fv(uFarVp, 1, false, shadows.farVp, 0)
        if (uShadowActive >= 0) GLES20.glUniform2f(uShadowActive, shadows.nearActive, shadows.farActive)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(uTex, 0)
        lastVbo = -1
        lastTex = -1
        lastHasVCol = -1

        val map = GameConst.MAP

        // Fallback terrain draw if dedicated PBR terrain shader failed to compile
        if (terrainProg == 0 || terrainCtrlTexId == 0) {
            drawTerrainFallback(tex, eye)
        }
        // Draw highways BEFORE the ocean mesh so GPU early-Z skips hidden underwater fragments
        if (roadProg == 0) {
            draw(meshRoadConcrete, 0f, 0f, 0f, 1f, 1f, 1f, 0f, cAsphalt, 1f, tex.asphalt, 0.72f, 0.24f)
            draw(meshRoadLines, 0f, 0f, 0f, 1f, 1f, 1f, 0f, cYellow, 0.90f, tex.stucco, 0.05f, 0.05f)
        }
        setWaveMode(1f)
        draw(meshOcean, 0f, -14f, 0f, 1f, 1f, 1f, 0f, cOcean, 1f, tex.asphalt, 0.04f, 0.90f)
        setWaveMode(0f)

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

        val mountainVars = sculptedMeshes.mountainVariants
        for (mi in engine.mountains.indices) {
            val m = engine.mountains[mi]
            if (visible(m.x, m.y, 7800f, 1020f)) {
                val mMesh = mountainVars[mi % mountainVars.size]
                val yaw = (mi * 1.17f) % 6.2831855f
                draw(mMesh, m.x, -8f, m.y, m.rad, m.h, m.rad, yaw, m.color, 1f, tex.terrainRock, 0.56f, 0.14f)
            }
        }

        // Batched static world architecture & foliage
        beginStaticBatchPass()
        val towerCount = min(engine.towers.size, worldStatic.towers.size)
        for (ti in 0 until towerCount) {
            val t = engine.towers[ti]
            val cx = t.x + t.w * 0.5f; val cz = t.y + t.h * 0.5f
            if (visible(cx, cz, 3400f, 280f)) {
                drawStaticMeshSet(worldStatic.towers[ti], tex)
            }
        }

        val fh = GameConst.FLOOR_HEIGHT
        val houseCount = min(engine.houses.size, worldStatic.houses.size)
        for (hi in 0 until houseCount) {
            val h = engine.houses[hi]
            val mx = h.x + h.w * 0.5f; val my = h.y + h.h * 0.5f
            if (!visible(mx, my, 2500f, 420f)) continue
            val camCheckX = if (freeCam) eye[0] else p.x
            val camCheckZ = if (freeCam) eye[2] else p.y
            val camCheckY = if (freeCam) eye[1] else p.py
            val inside = !isLob && camCheckX >= h.x && camCheckX <= h.x + h.w && camCheckZ >= h.y && camCheckZ <= h.y + h.h
            val hideUp = inside && camCheckY < h.baseY + fh - 8f
            val batch = worldStatic.houses[hi]
            drawStaticMeshSet(batch.lower, tex)
            if (!hideUp) {
                drawStaticMeshSet(batch.upper, tex)
            }
        }

        val hutCount = min(engine.huts.size, worldStatic.huts.size)
        for (hi in 0 until hutCount) {
            val hut = engine.huts[hi]
            val mx = hut.x + hut.w * 0.5f; val my = hut.y + hut.h * 0.5f
            if (visible(mx, my, 2100f, 220f)) {
                drawStaticMeshSet(worldStatic.huts[hi], tex)
            }
        }

        val pGrid = worldStatic.propGrid
        val pSpan = worldStatic.propChunkSpan
        val pHalf = pSpan * 0.5f
        val propMaxD = when (gfxQuality) {
            GraphicsQuality.LOW -> 1300f
            GraphicsQuality.MEDIUM -> 1850f
            GraphicsQuality.HIGH -> 2400f
        }
        val pReach = propMaxD + pHalf + 220f
        val pMinCx = ((ex - pReach) / pSpan).toInt().coerceIn(0, pGrid - 1)
        val pMaxCx = ((ex + pReach) / pSpan).toInt().coerceIn(0, pGrid - 1)
        val pMinCz = ((ez - pReach) / pSpan).toInt().coerceIn(0, pGrid - 1)
        val pMaxCz = ((ez + pReach) / pSpan).toInt().coerceIn(0, pGrid - 1)
        for (czIdx in pMinCz..pMaxCz) {
            val chunkCz = (czIdx + 0.5f) * pSpan
            for (cxIdx in pMinCx..pMaxCx) {
                val chunkCx = (cxIdx + 0.5f) * pSpan
                if (!visible(chunkCx, chunkCz, propMaxD, pHalf + 220f)) continue
                val set = worldStatic.propChunks[czIdx * pGrid + cxIdx] ?: continue
                drawStaticMeshSet(set, tex)
            }
        }

        // Dynamic highway utility poles (drawn opaque normally, faded out transparently when between driving camera and car)
        fadedPoles.clear()
        val drivingCameraFade = !isLob && !freeCam && p.vehicle != null
        val segDx = p.x - ex
        val segDz = p.y - ez
        val segLenSq = segDx * segDx + segDz * segDz
        for (pi in engine.utilityPoles.indices) {
            val pole = engine.utilityPoles[pi]
            if (!visible(pole.x, pole.z, propMaxD, 80f)) continue
            var occludesView = false
            if (drivingCameraFade && segLenSq > 1f) {
                val tProj = ((pole.x - ex) * segDx + (pole.z - ez) * segDz) / segLenSq
                if (tProj in -0.05f..1.05f) {
                    val closestX = ex + segDx * tProj
                    val closestZ = ez + segDz * tProj
                    val perpSq = (pole.x - closestX) * (pole.x - closestX) + (pole.z - closestZ) * (pole.z - closestZ)
                    if (perpSq < 40f * 40f) occludesView = true
                }
                if (!occludesView) {
                    val camDistSq = (pole.x - ex) * (pole.x - ex) + (pole.z - ez) * (pole.z - ez)
                    if (camDistSq < 56f * 56f) occludesView = true
                }
            }
            if (occludesView) {
                fadedPoles.add(pole)
            } else {
                drawUtilityPole(pole, 1f, tex)
            }
        }

        // High-poly sculpted boulders with 3-tier distance LOD & frustum culling
        val rockLod0D2 = when (gfxQuality) {
            GraphicsQuality.LOW -> 0f
            GraphicsQuality.MEDIUM -> 920f * 920f
            GraphicsQuality.HIGH -> 1350f * 1350f
        }
        val rockLod1D2 = when (gfxQuality) {
            GraphicsQuality.LOW -> 920f * 920f
            GraphicsQuality.MEDIUM -> 1650f * 1650f
            GraphicsQuality.HIGH -> 2150f * 2150f
        }
        for (ri in engine.rocks.indices) {
            val r = engine.rocks[ri]
            if (!visible(r.x, r.y, propMaxD + 260f, r.r + 120f)) continue
            val dx = r.x - ex; val dz = r.y - ez
            val d2 = dx * dx + dz * dz
            val variant = ri % 3
            val rMesh = when {
                d2 < rockLod0D2 -> sculptedMeshes.rockLod0[variant]
                d2 < rockLod1D2 -> sculptedMeshes.rockLod1[variant]
                else -> sculptedMeshes.rockLod2[variant]
            }
            val rCol = rockColors[(ri * 7) % rockColors.size]
            draw(rMesh, r.x, r.baseY - 6f, r.y, r.r * 1.08f, r.h + 9f, r.r * 0.96f, r.x * 0.03f + ri * 0.9f, rCol, 1f, tex.terrainRock, 0.72f, 0.22f)
        }

        // Dense chunked 3D grass tufts & wildflowers with grid-bounded culling + reduced load while moving
        val grassMaxD = when (gfxQuality) {
            GraphicsQuality.LOW -> if (playerMoving) 680f else 760f
            GraphicsQuality.MEDIUM -> if (playerMoving) 1120f else 1300f
            GraphicsQuality.HIGH -> 1650f
        }
        val grassCloseD = when (gfxQuality) {
            GraphicsQuality.LOW -> 0f
            GraphicsQuality.MEDIUM -> if (playerMoving) 540f else 720f
            GraphicsQuality.HIGH -> if (playerMoving) 820f else 980f
        }
        val detailMaxD = when (gfxQuality) {
            GraphicsQuality.LOW -> if (playerMoving) 240f else 320f
            GraphicsQuality.MEDIUM -> if (playerMoving) 560f else 780f
            GraphicsQuality.HIGH -> if (playerMoving) 860f else 1040f
        }
        val halfChunk = grassChunkSpan * 0.5f
        val gReach = grassMaxD + halfChunk + 200f
        val gMinCx = ((ex - gReach) / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
        val gMaxCx = ((ex + gReach) / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
        val gMinCz = ((ez - gReach) / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
        val gMaxCz = ((ez + gReach) / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)

        setWaveMode(2f)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        for (czIdx in gMinCz..gMaxCz) {
            val chunkCz = (czIdx + 0.5f) * grassChunkSpan
            for (cxIdx in gMinCx..gMaxCx) {
                val chunkCx = (cxIdx + 0.5f) * grassChunkSpan
                if (!visible(chunkCx, chunkCz, grassMaxD, halfChunk + 200f)) continue
                val ci = czIdx * grassGrid + cxIdx
                val mainGrass = grassChunks[ci]
                if (mainGrass != null) {
                    draw(mainGrass, 0f, 0f, 0f, 1f, 1f, 1f, 0f, cWhite, 1f, tex.foliage, 0.28f, 0.04f)
                }
                if (grassCloseD > 0f && visible(chunkCx, chunkCz, grassCloseD, halfChunk + 180f)) {
                    val closeGrass = grassCloseChunks[ci]
                    if (closeGrass != null) {
                        draw(closeGrass, 0f, 0f, 0f, 1f, 1f, 1f, 0f, cWhite, 1f, tex.foliage, 0.28f, 0.04f)
                    }
                }
                if (gfxQuality != GraphicsQuality.LOW && visible(chunkCx, chunkCz, 900f, halfChunk + 180f)) {
                    val flowers = flowerChunks[ci]
                    if (flowers != null) {
                        draw(flowers, 0f, 0f, 0f, 1f, 1f, 1f, 0f, cWhite, 1f, tex.foliage, 0.14f, 0.05f)
                    }
                }
            }
        }
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        setWaveMode(0f)

        // Close-range chunked 3D pebbles & small stones grounded in dirt/gravel patches (bounded grid)
        val dReach = detailMaxD + halfChunk + 140f
        val dMinCx = ((ex - dReach) / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
        val dMaxCx = ((ex + dReach) / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
        val dMinCz = ((ez - dReach) / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
        val dMaxCz = ((ez + dReach) / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
        for (czIdx in dMinCz..dMaxCz) {
            val chunkCz = (czIdx + 0.5f) * grassChunkSpan
            for (cxIdx in dMinCx..dMaxCx) {
                val chunkCx = (cxIdx + 0.5f) * grassChunkSpan
                if (!visible(chunkCx, chunkCz, detailMaxD, halfChunk + 140f)) continue
                val pebMesh = pebbleChunks[czIdx * grassGrid + cxIdx] ?: continue
                draw(pebMesh, 0f, 0f, 0f, 1f, 1f, 1f, 0f, cPebble, 1f, tex.terrainRock, 0.88f, 0.22f)
            }
        }

        // Close-range chunked dry fallen leaves around trees, bushes, and dry meadows (bounded grid)
        if (gfxQuality != GraphicsQuality.LOW) {
            GLES20.glDisable(GLES20.GL_CULL_FACE)
            for (czIdx in dMinCz..dMaxCz) {
                val chunkCz = (czIdx + 0.5f) * grassChunkSpan
                for (cxIdx in dMinCx..dMaxCx) {
                    val chunkCx = (cxIdx + 0.5f) * grassChunkSpan
                    if (!visible(chunkCx, chunkCz, detailMaxD * 0.88f, halfChunk + 120f)) continue
                    val leafMesh = leafChunks[czIdx * grassGrid + cxIdx] ?: continue
                    draw(leafMesh, 0f, 0f, 0f, 1f, 1f, 1f, 0f, cDryLeaf, 1f, tex.terrainDirt, 0.65f, 0.06f)
                }
            }
            GLES20.glEnable(GLES20.GL_CULL_FACE)
        }

        hasPlayerVehicleChassisMat = false
        for (v in engine.vehicles) {
            if (!visible(v.x, v.y, 1600f, 120f)) continue
            if (!v.cachedTerrainInit ||
                abs(v.x - v.cachedTerrainX) > 1.5f ||
                abs(v.y - v.cachedTerrainY) > 1.5f ||
                abs(v.ang - v.cachedTerrainAng) > 0.03f
            ) {
                val ca = cos(v.ang); val sa = sin(v.ang)
                val gy = terrainHeight(v.x, v.y)
                val hf = terrainHeight(v.x + ca * 26f, v.y + sa * 26f)
                val hb = terrainHeight(v.x - ca * 26f, v.y - sa * 26f)
                val hr = terrainHeight(v.x - sa * 16f, v.y + ca * 16f)
                val hl = terrainHeight(v.x + sa * 16f, v.y - ca * 16f)
                v.cachedGroundY = gy
                v.cachedSlopePitch = atan2(hf - hb, 52f).coerceIn(-0.52f, 0.52f)
                v.cachedSlopeRoll = atan2(hl - hr, 32f).coerceIn(-0.52f, 0.52f)
                v.cachedTerrainX = v.x
                v.cachedTerrainY = v.y
                v.cachedTerrainAng = v.ang
                v.cachedTerrainInit = true
            }
            vehicleGroundY = v.cachedGroundY
            val vDx = v.x - ex
            val vDz = v.y - ez
            val simpleLod = (vDx * vDx + vDz * vDz) > 550f * 550f
            val suspBounce = v.suspHeave
            vehicleRig.resetRoot(v.x, vehicleGroundY + v.suspHeave, v.y, v.ang)
            vehicleRig.rotateX(v.cachedSlopeRoll + v.suspRoll)
            vehicleRig.rotateZ(v.cachedSlopePitch + v.suspPitch)
            if (v.driver?.isPlayer == true) {
                vehicleRig.getCurrentMatrix(playerVehicleChassisMat)
                hasPlayerVehicleChassisMat = true
            }
            when (v.kind) {
                VehicleKind.KORA -> VehicleDrawers.drawKoraHatch(
                    vehicleOps, meshBox, meshCylC, meshWheel, tex, v,
                    simpleLod = simpleLod, chamfer = meshChamfer, capsule = meshCapsule, suspBounce = suspBounce,
                )
                VehicleKind.MULE -> VehicleDrawers.drawMuleCargoMoped(
                    vehicleOps, meshBox, meshCylC, meshWheel, tex, v,
                    simpleLod = simpleLod, chamfer = meshChamfer, capsule = meshCapsule, suspBounce = suspBounce,
                    rig = vehicleRig,
                    showRider = VehicleDrawers.shouldShowMuleRider(
                        hasDriver = v.driver != null,
                        driverIsPlayer = v.driver?.isPlayer == true,
                        isLobby = isLob,
                        freeCam = freeCam,
                        fpp = engine.config.fpp,
                    ) && !(v.driver?.isPlayer == true),
                )
                VehicleKind.BUGGY -> VehicleDrawers.drawBuggy(
                    vehicleOps, meshBox, meshCylC, meshWheel, tex, v,
                    simpleLod = simpleLod, chamfer = meshChamfer, capsule = meshCapsule, suspBounce = suspBounce,
                )
            }
        }

        visibleRarePickups.clear()
        for (it in engine.pickups) {
            if (!visible(it.x, it.y, 540f, 60f)) continue
            val isW = it.type.startsWith("w")
            val by = it.z + 5f + sin(worldT * 2.4f + it.x * 0.1f) * 1.4f
            val dx = it.x - ex; val dz = it.y - ez
            val distSq = dx * dx + dz * dz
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
                    ang = worldT * 1.25f,
                    baseF = 0f,
                    baseR = 0f,
                    baseY = by + 2f,
                    weaponId = it.type.substring(1).toInt(),
                    scale = 0.72f,
                    muzzleFlash = false,
                    compact = distSq > 200f * 200f,
                )
            } else if (it.type == "am") {
                val spinAng = worldT * 0.95f
                // Olive-drab steel ammo can with hinged lid, carry handle, caliber stripe & visible brass cartridges
                drawLocal(meshChamfer, it.x, it.y, spinAng, 0f, -1.4f, by, 11.8f, 7.6f, 6.8f, cAmmoOlive, 1f, tex.container, 0.35f, 0.45f)
                drawLocal(meshBox, it.x, it.y, spinAng, 0f, -1.4f, by + 4.0f, 12.6f, 1.5f, 7.4f, cAmmoOliveDark, 1f, tex.container, 0.25f, 0.50f)
                drawLocal(meshBox, it.x, it.y, spinAng, 0f, -1.4f, by + 0.6f, 12.1f, 1.9f, 7.1f, cAmmo, 1f, tex.stucco, 0.08f, 0.30f)
                drawLocal(meshBox, it.x, it.y, spinAng, 0f, -1.4f, by + 5.2f, 5.2f, 1.1f, 1.3f, cGunBarrel, 1f, tex.container, 0.2f, 0.72f)
                drawLocal(meshBox, it.x, it.y, spinAng, 6.1f, -1.4f, by + 1.4f, 0.9f, 3.2f, 2.2f, cGunBarrel, 1f, tex.container, 0.2f, 0.72f)
                if (distSq < 320f * 320f) {
                    for (ci in -1..1) {
                        val cOff = ci * 3.1f
                        drawLocal(meshCylC, it.x, it.y, spinAng, cOff, 4.4f, by - 0.8f, 2.2f, 5.2f, 2.2f, cBrass, 1f, tex.container, 0.1f, 0.82f)
                        drawLocal(meshCone, it.x, it.y, spinAng, cOff, 4.4f, by + 1.8f, 1.05f, 2.5f, 1.05f, cCopperTip, 1f, tex.container, 0.1f, 0.78f)
                    }
                }
            } else if (it.type == "med") {
                val spinAng = worldT * 1.15f
                drawLocal(meshChamfer, it.x, it.y, spinAng, 0f, 0f, by, 13f, 8f, 10f, cWhite, 1f, tex.stucco, 0.12f, 0.45f)
                drawLocal(meshBox, it.x, it.y, spinAng, 0f, 0f, by + 4.3f, 6.2f, 1.0f, 2.1f, cMed, 1f, tex.stucco, 0.05f, 0.35f)
                drawLocal(meshBox, it.x, it.y, spinAng, 0f, 0f, by + 4.3f, 2.1f, 1.0f, 6.2f, cMed, 1f, tex.stucco, 0.05f, 0.35f)
            } else {
                drawLocal(
                    meshChamfer, it.x, it.y, worldT * 1.25f, 0f, 0f, by,
                    13.5f, 8.8f, 11.5f,
                    col, 1f, tex.container, 0.18f, 0.5f,
                )
            }
            if (it.rare) {
                visibleRarePickups.add(it)
            }
        }

        val plane = engine.plane
        if (plane.active) {
            PlaneDrawer.drawCargoPlane(
                rig = vehicleRig,
                planeMeshes = planeMeshes,
                meshBox = meshBox,
                meshCyl = meshCylC,
                meshWheel = meshWheel,
                meshSphere = meshSphere,
                meshCapsule = meshCapsule,
                tex = tex,
                plane = plane,
                worldT = worldT,
            )
        }
        for (sd in engine.drops) {
            drawLocal(meshChamfer, sd.x, sd.y, 0f, 0f, 0f, sd.z + 14f, 28f, 28f, 28f, cDropRed, 1f, tex.container, 0.5f, 0.3f)
            drawLocal(meshChamfer, sd.x, sd.y, 0f, 0f, 0f, sd.z + 28f, 30f, 6f, 30f, cDropBlue, 1f, tex.container, 0.4f, 0.3f)
            if (!sd.landed) {
                GLES20.glDisable(GLES20.GL_CULL_FACE)
                draw(meshParachute, sd.x, sd.z + 28f, sd.y, 42f, 38f, 42f, 0f, cWhite, 0.94f, tex.camo, 0.12f, 0f)
                GLES20.glEnable(GLES20.GL_CULL_FACE)
            }
        }

        val lod0DistSq = when (gfxQuality) {
            GraphicsQuality.LOW -> 210f * 210f
            GraphicsQuality.MEDIUM -> 360f * 360f
            GraphicsQuality.HIGH -> 480f * 480f
        }
        val lod1DistSq = when (gfxQuality) {
            GraphicsQuality.LOW -> 520f * 520f
            GraphicsQuality.MEDIUM -> 820f * 820f
            GraphicsQuality.HIGH -> 1040f * 1040f
        }
        var clothDrawnCount = 0
        val maxClothPerFrame = when (gfxQuality) {
            GraphicsQuality.LOW -> 0
            GraphicsQuality.MEDIUM -> 4
            GraphicsQuality.HIGH -> 6
        }

        val clothMaxDistSq = when (gfxQuality) {
            GraphicsQuality.LOW -> 0f
            GraphicsQuality.MEDIUM -> 250f * 250f
            GraphicsQuality.HIGH -> 350f * 350f
        }
        for (q in engine.players) {
            if ((q.dead && q.deathStayT <= 0f) || (q.isPlayer && hideSelf) || (!q.isPlayer && q.vehicle?.kind == VehicleKind.MULE) || !visible(q.x, q.y, 1450f, 80f)) continue
            val dxP = q.x - ex
            val dzP = q.y - ez
            val distSq = dxP * dxP + dzP * dzP
            val lodLevel = when {
                distSq < lod0DistSq -> 0
                distSq < lod1DistSq -> 1
                else -> 2
            }
            val groundPitch: Float
            val groundRoll: Float
            val footDyL: Float
            val footPitchL: Float
            val footRollL: Float
            val footDyR: Float
            val footPitchR: Float
            val footRollR: Float
            val charGroundY = if (lodLevel >= 2 && !q.parachuting) q.py else terrainHeight(q.x, q.y)
            if (distSq < lod1DistSq && q.airBlend <= 0.15f && !q.dead) {
                val ca = cos(q.ang); val sa = sin(q.ang)
                val rx = -sa; val rz = ca
                if (!q.cachedSlopeInit ||
                    abs(q.x - q.cachedSlopeX) > 1.5f ||
                    abs(q.y - q.cachedSlopeY) > 1.5f ||
                    abs(q.ang - q.cachedSlopeAng) > 0.04f
                ) {
                    if (abs(q.py - charGroundY) < 14f) {
                        val hf = terrainHeight(q.x + ca * 10f, q.y + sa * 10f)
                        val hb = terrainHeight(q.x - ca * 10f, q.y - sa * 10f)
                        val hl = terrainHeight(q.x - rx * 7f, q.y - rz * 7f)
                        val hr = terrainHeight(q.x + rx * 7f, q.y + rz * 7f)
                        q.cachedGroundPitch = atan2(hf - hb, 20f).coerceIn(-0.48f, 0.48f)
                        q.cachedGroundRoll = atan2(hl - hr, 14f).coerceIn(-0.36f, 0.36f)
                    } else {
                        q.cachedGroundPitch = 0f
                        q.cachedGroundRoll = 0f
                    }
                    q.cachedSlopeX = q.x
                    q.cachedSlopeY = q.y
                    q.cachedSlopeAng = q.ang
                    q.cachedSlopeInit = true
                }
                groundPitch = q.cachedGroundPitch
                groundRoll = q.cachedGroundRoll
                if (lodLevel == 0 && (q.moveBlend > 0.02f || abs(groundPitch) > 0.04f || abs(groundRoll) > 0.04f)) {
                    val strideL = sin(q.stepPhase) * 8.4f * q.moveBlend
                    val strideR = sin(q.stepPhase + 3.1415927f) * 8.4f * q.moveBlend
                    val flX = q.x + ca * strideL - rx * 4.0f
                    val flZ = q.y + sa * strideL - rz * 4.0f
                    val frX = q.x + ca * strideR + rx * 4.0f
                    val frZ = q.y + sa * strideR + rz * 4.0f
                    footDyL = terrainHeight(flX, flZ) - q.py
                    footDyR = terrainHeight(frX, frZ) - q.py
                    if (q.sprintBlend < 0.35f && q.moveBlend < 0.65f && gfxQuality != GraphicsQuality.LOW) {
                        footPitchL = atan2(
                            terrainHeight(flX + ca * 4.5f, flZ + sa * 4.5f) - terrainHeight(flX - ca * 4.5f, flZ - sa * 4.5f),
                            9f,
                        )
                        footRollL = atan2(
                            terrainHeight(flX - rx * 2.5f, flZ - rz * 2.5f) - terrainHeight(flX + rx * 2.5f, flZ + rz * 2.5f),
                            5f,
                        )
                        footPitchR = atan2(
                            terrainHeight(frX + ca * 4.5f, frZ + sa * 4.5f) - terrainHeight(frX - ca * 4.5f, frZ - sa * 4.5f),
                            9f,
                        )
                        footRollR = atan2(
                            terrainHeight(frX - rx * 2.5f, frZ - rz * 2.5f) - terrainHeight(frX + rx * 2.5f, frZ + rz * 2.5f),
                            5f,
                        )
                    } else {
                        footPitchL = groundPitch * 0.5f
                        footPitchR = groundPitch * 0.5f
                        footRollL = groundRoll * 0.5f
                        footRollR = groundRoll * 0.5f
                    }
                } else {
                    footDyL = 0f; footPitchL = 0f; footRollL = 0f
                    footDyR = 0f; footPitchR = 0f; footRollR = 0f
                }
            } else {
                groundPitch = 0f
                groundRoll = 0f
                footDyL = 0f
                footPitchL = 0f
                footRollL = 0f
                footDyR = 0f
                footPitchR = 0f
                footRollR = 0f
            }
            if (q.isPlayer) {
                if (glbPlayer.isLoaded) {
                    lastVbo = -1
                    lastTex = -1
                    lastHasVCol = 0
                    glbPlayer.updateAndDraw(
                        q = q,
                        dt = lastDt,
                        groundY = charGroundY,
                        vehicleChassisMat = if (q.vehicle != null && hasPlayerVehicleChassisMat) playerVehicleChassisMat else null,
                        rig = boneRig,
                        props = charProps,
                        tex = tex,
                        softShadowTex = effects.softPuffTex,
                        uM = uM,
                        uNMat = uNMat,
                        uCol = uCol,
                        uAlpha = uAlpha,
                        uTexMix = uTexMix,
                        uSpec = uSpec,
                        uMetal = uMetal,
                        uRough = uRough,
                        uCoat = uCoat,
                        uMatFx = uMatFx,
                        uVsSkinMode = uVsSkinMode,
                        aP = aP,
                        aN = aN,
                        aUV = aUV,
                        aBone = aBone,
                        aWeight = aWeight,
                        aVCol = aVCol,
                    )
                    lastVbo = -1
                    lastTex = -1
                    lastHasVCol = 0
                }
                if (!q.dead && q.parachuting && (q.parachuteOpen || q.chuteOpenBlend > 0.04f)) {
                    val cb = q.chuteOpenBlend.coerceIn(0.08f, 1f)
                    val openS = cb * cb * (3f - 2f * cb)
                    GLES20.glDisable(GLES20.GL_CULL_FACE)
                    draw(
                        meshParachute,
                        q.x, q.py + 54f, q.y,
                        31f * (0.28f + 0.72f * openS),
                        28f * (0.45f + 0.55f * openS),
                        31f * (0.28f + 0.72f * openS),
                        -q.ang, cWhite, 0.96f, tex.camo, 0.14f, 0f,
                    )
                    GLES20.glEnable(GLES20.GL_CULL_FACE)
                }
                // Never draw the old procedural character for the player
                continue
            }
            animStateMachine.evaluate(
                q = q,
                worldT = worldT,
                dt = lastDt,
                groundPitch = groundPitch,
                groundRoll = groundRoll,
                footDyL = footDyL,
                footPitchL = footPitchL,
                footRollL = footRollL,
                footDyR = footDyR,
                footPitchR = footPitchR,
                footRollR = footRollR,
                outPose = charPose,
                outSkel = skel,
            )
            activeSkinPlayer = q
            ModelDrawers.drawCombatantLod(
                lodLevel = lodLevel,
                ops = drawOps,
                rig = boneRig,
                skel = skel,
                pose = charPose,
                lods = characterLods,
                meshBox = meshBox,
                meshCylC = meshCylC,
                meshCylBase = meshCyl,
                props = charProps,
                tex = tex,
                q = q,
                worldT = worldT,
                dt = lastDt,
                drawSkinnedLod = drawSkinnedLodFn,
                groundY = charGroundY,
                softShadowTex = effects.softPuffTex,
            )
            // Dynamic Verlet waist hem & scarf ribbons swaying with movement and wind for closest LOD0 combatants
            if (clothReady && lodLevel == 0 && !q.dead && distSq < clothMaxDistSq && clothDrawnCount < maxClothPerFrame) {
                clothDrawnCount++
                try {
                    clothSim.stepForCombatant(q, skel, worldT, lastDt, fullDetail = true)
                    GLES20.glUniform1f(uVsSkinMode, 0f)
                    GLES20.glUniformMatrix4fv(uM, 1, false, clothIdentityMat, 0)
                    GLES20.glUniformMatrix3fv(uNMat, 1, false, clothIdentityNMat, 0)
                    GLES20.glUniform1f(uAlpha, 1f)
                    GLES20.glUniform1f(uTexMix, 0.24f)
                    GLES20.glUniform1f(uSpec, 0.16f)
                    GLES20.glUniform1f(uMetal, 0f)
                    GLES20.glUniform1f(uRough, 0.82f)
                    GLES20.glUniform1f(uCoat, 0f)
                    GLES20.glUniform3f(uMatFx, 0.25f, 0.72f, 0.65f)
                    if (lastTex != tex.camo) {
                        lastTex = tex.camo
                        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex.camo)
                    }
                    if (lastHasVCol != 0) {
                        if (aVCol >= 0) {
                            GLES20.glDisableVertexAttribArray(aVCol)
                            GLES20.glVertexAttrib4f(aVCol, 1f, 1f, 1f, 1f)
                        }
                        lastHasVCol = 0
                    }
                    if (aBone >= 0) GLES20.glDisableVertexAttribArray(aBone)
                    if (aWeight >= 0) GLES20.glDisableVertexAttribArray(aWeight)
                    GLES20.glDisable(GLES20.GL_CULL_FACE)

                    val scarfVerts = clothSim.uploadScarfRibbons(q.id)
                    if (scarfVerts > 0) {
                        val sc = q.accentColor
                        GLES20.glUniform3f(uCol, sc[0], sc[1], sc[2])
                        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, clothSim.dynamicVbo)
                        if (aP >= 0) GLES20.glVertexAttribPointer(aP, 3, GLES20.GL_FLOAT, false, 32, 0)
                        if (aN >= 0) GLES20.glVertexAttribPointer(aN, 3, GLES20.GL_FLOAT, false, 32, 12)
                        if (aUV >= 0) GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, 32, 24)
                        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, scarfVerts)
                    }

                    val hemVerts = clothSim.uploadHemOnly(q.id)
                    if (hemVerts > 0) {
                        val hc = q.vestColor
                        GLES20.glUniform3f(uCol, hc[0], hc[1], hc[2])
                        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, clothSim.dynamicVbo)
                        if (aP >= 0) GLES20.glVertexAttribPointer(aP, 3, GLES20.GL_FLOAT, false, 32, 0)
                        if (aN >= 0) GLES20.glVertexAttribPointer(aN, 3, GLES20.GL_FLOAT, false, 32, 12)
                        if (aUV >= 0) GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, 32, 24)
                        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, hemVerts)
                    }
                } catch (_: Throwable) {
                    clothReady = false
                } finally {
                    GLES20.glEnable(GLES20.GL_CULL_FACE)
                    GLES20.glUniform1f(uVsSkinMode, 0f)
                    lastVbo = -1
                }
            }
            if (!q.dead && q.parachuting && (q.parachuteOpen || q.chuteOpenBlend > 0.04f)) {
                val cb = q.chuteOpenBlend.coerceIn(0.08f, 1f)
                val openS = cb * cb * (3f - 2f * cb)
                GLES20.glDisable(GLES20.GL_CULL_FACE)
                draw(
                    meshParachute,
                    q.x, q.py + 48f, q.y,
                    31f * (0.28f + 0.72f * openS),
                    28f * (0.45f + 0.55f * openS),
                    31f * (0.28f + 0.72f * openS),
                    -q.ang, cWhite, 0.96f, tex.camo, 0.14f, 0f,
                )
                GLES20.glEnable(GLES20.GL_CULL_FACE)
            }
        }
        activeSkinPlayer = null

        // Sky dome rendered AFTER opaque world geometry at far plane (z=w) so Early-Z skips occluded sky pixels
        GLES20.glUseProgram(skyProg)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(false)
        setLookAt(skyViewMat, 0f, 0f, 0f, tgt[0] - eye[0], tgt[1] - eye[1], tgt[2] - eye[2])
        mulMat(skyVpMat, projMat, skyViewMat)
        GLES20.glUniformMatrix4fv(skyUVp, 1, false, skyVpMat, 0)
        GLES20.glUniform3f(skyUSun, sunX, sunY, sunZ)
        if (skyUTime >= 0) GLES20.glUniform1f(skyUTime, worldT)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, meshSky.vbo)
        if (skyAP >= 0) {
            GLES20.glEnableVertexAttribArray(skyAP)
            GLES20.glVertexAttribPointer(skyAP, 3, GLES20.GL_FLOAT, false, 32, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, meshSky.vertexCount)
            GLES20.glDisableVertexAttribArray(skyAP)
        }

        // Restore world program for clouds, transparent beams, bullets, particles, zone, and FPP viewmodel
        GLES20.glDepthFunc(GLES20.GL_LESS)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glUseProgram(worldProg)
        if (aP >= 0) GLES20.glEnableVertexAttribArray(aP)
        if (aN >= 0) GLES20.glEnableVertexAttribArray(aN)
        if (aUV >= 0) GLES20.glEnableVertexAttribArray(aUV)
        lastVbo = -1
        lastHasVCol = -1
        GLES20.glUniform3f(uMatFx, 0f, 0f, 0f)

        // Drifting procedural cumulus clouds (drawn after sky dome with depth write off)
        GLES20.glDepthMask(false)
        val cd = (worldT * 14f) % map
        for (i in 0 until 20) {
            val cx = ((i * 787f + cd) % (map + 1800f)) - 900f
            val cy = 620f + (i % 3) * 76f
            val cz = (i * 1213f) % map
            if (visible(cx, cz, 4800f, 520f)) {
                draw(meshCloud, cx, cy, cz, 440f, 92f, 235f, (i % 7) * 0.45f, cCloud, 0.82f, tex.stucco, 0f, 0f)
            }
        }
        for (i in visibleRarePickups.indices) {
            val it = visibleRarePickups[i]
            val col = when {
                it.type.startsWith("w") -> WEAPONS[it.type.substring(1).toInt()].color
                it.type == "med" -> cMed
                it.type == "am" -> cAmmo
                else -> cGear
            }
            draw(meshCyl, it.x, it.z, it.y, 4.5f, 65f, 4.5f, 0f, col, 0.22f, tex.stucco, 0f, 0f)
        }
        for (sd in engine.drops) {
            if (sd.landed && !sd.opened) {
                draw(meshCyl, sd.x, sd.z, sd.y, 8f, 260f, 8f, 0f, cDropRed, 0.18f, tex.stucco, 0f, 0f)
            }
        }
        // Projected landing target ring on the ground/roof while parachuting so players can aim landings
        if (!isLob && !freeCam && p.parachuting) {
            val ltx = p.landTargetX
            val ltz = p.landTargetY
            val ltGround = engine.floorAt(ltx, ltz, terrainHeight(ltx, ltz) + 220f)
            val pulse = 1f + sin(worldT * 5.2f) * 0.14f
            cTempParticle[0] = if (p.parachuteOpen) 0.16f else 1.00f
            cTempParticle[1] = if (p.parachuteOpen) 0.92f else 0.76f
            cTempParticle[2] = if (p.parachuteOpen) 1.00f else 0.18f
            GLES20.glDisable(GLES20.GL_CULL_FACE)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
            draw(meshWall, ltx, ltGround + 2f, ltz, 26f * pulse, 28f, 26f * pulse, 0f, cTempParticle, 0.56f, tex.stucco, 0f, 0f)
            draw(meshCyl, ltx, ltGround + 2f, ltz, 6f, 110f, 6f, 0f, cTempParticle, 0.28f, tex.stucco, 0f, 0f)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glEnable(GLES20.GL_CULL_FACE)
        }
        // Utility poles blocking the driving camera-to-car sightline fade semi-transparently
        for (i in fadedPoles.indices) {
            drawUtilityPole(fadedPoles[i], 0.18f, tex)
        }
        GLES20.glDepthMask(true)

        // Ejected spinning empty shell casings (brass, red shotgun hulls, heavy sniper brass)
        for (sh in engine.shells) {
            val fade = (sh.life / sh.maxLife).coerceIn(0f, 1f)
            val alpha = if (fade < 0.25f) fade * 4f else 1f
            val (len, rad, col) = when (sh.kind) {
                1 -> Triple(4.2f, 1.3f, cShellRed)
                2 -> Triple(4.6f, 1.05f, cBrass)
                else -> Triple(2.8f, 0.78f, cBrass)
            }
            drawYawPitch(meshCapsule, sh.x, sh.z, sh.y, len, rad, rad, sh.rotY, sh.rotX, col, alpha, tex.brushedMetal, 0.2f, 0.85f)
        }
        for (gr in engine.grenades) {
            draw(meshCapsule, gr.x, gr.z - 2f, gr.y, 5.2f, 8.0f, 5.2f, 0f, cVest, 1f, tex.camo, 0.2f, 0.2f)
        }
        // Soft textured particles (smoke, dust, footstep puffs, contrails) + crisp additive sparks
        GLES20.glDepthMask(false)
        for (pt in engine.particles) {
            val tLife = (pt.life / pt.maxLife).coerceIn(0f, 1f)
            val sz = pt.size + pt.grow * (1f - tLife)
            cTempParticle[0] = pt.r; cTempParticle[1] = pt.g; cTempParticle[2] = pt.b
            if (pt.soft && effects.softPuffTex != 0) {
                draw(meshSphere, pt.x, pt.z, pt.y, sz, sz * 0.86f, sz, worldT * 1.4f, cTempParticle, tLife * 0.72f, effects.softPuffTex, 0.92f, 0f)
            } else {
                draw(meshCapsule, pt.x, pt.z, pt.y, sz * 1.7f, sz * 0.55f, sz * 0.55f, worldT * 3f, cTempParticle, tLife * 0.95f, tex.stucco, 0f, 0.3f)
            }
        }

        // Pitch + yaw aligned additive bullet tracers (color & length tuned per weapon)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
        for (bu in engine.bullets) {
            val yaw = -atan2(bu.vy, bu.vx)
            val hSpd = hypot(bu.vx, bu.vy).coerceAtLeast(1e-3f)
            val pitch = atan2(bu.vz, hSpd)
            val tLen: Float
            val tThick: Float
            val tCol: FloatArray
            when (bu.weaponId) {
                4 -> { tLen = 58f; tThick = 2.8f; tCol = cTracerSniper }
                3 -> { tLen = 34f; tThick = 2.2f; tCol = cTracerRifle }
                1 -> { tLen = 24f; tThick = 1.9f; tCol = cTracerSmg }
                2 -> { tLen = 18f; tThick = 1.8f; tCol = cTracerShotgun }
                else -> { tLen = 20f; tThick = 1.9f; tCol = cTracer }
            }
            // Place tracer tail behind current bullet tip along velocity direction
            val cx = (bu.x + bu.prevX) * 0.5f
            val cy = (bu.y + bu.prevY) * 0.5f
            val cz = (bu.z + bu.prevZ) * 0.5f
            drawYawPitch(meshCapsule, cx, cz, cy, tLen, tThick, tThick, yaw, pitch, tCol, 0.92f, tex.stucco, 0f, 0f)
            drawYawPitch(meshCapsule, bu.x, bu.z, bu.y, tLen * 0.38f, tThick * 0.65f, tThick * 0.65f, yaw, pitch, cWhite, 0.95f, tex.stucco, 0f, 0f)
        }

        // Multi-fin 3D additive muzzle flash anchored directly to the weapon barrel tip
        for (q in engine.players) {
            if (q.dead || q.muzzleFlash <= 0f || (q.isPlayer && hideSelf) || !visible(q.x, q.y, 1200f, 40f)) continue
            val mx: Float
            val my: Float
            val mz: Float
            if (q.isPlayer && glbPlayer.hasLastMuzzleWorldPos) {
                mx = glbPlayer.lastMuzzleWorldPos[0]
                my = glbPlayer.lastMuzzleWorldPos[1]
                mz = glbPlayer.lastMuzzleWorldPos[2]
            } else {
                val ca = cos(q.ang); val sa = sin(q.ang)
                val rx = -sa; val rz = ca
                mx = q.x + ca * 30f + rx * 6f
                mz = q.y + sa * 30f + rz * 6f
                my = q.py + (if (q.crouch) 26f else 36f)
            }
            val wid = q.currentWeapon().id
            val wScale = when (wid) { 4 -> 1.55f; 2 -> 1.45f; 3 -> 1.15f; 1 -> 0.85f; else -> 0.80f }
            val ms = (7f + (q.muzzleFlash * 72f).coerceAtMost(15f)) * wScale
            val flashCol = if (wid == 4 || wid == 0) cMuzzleHot else cMuzzle
            drawYawPitch(meshCapsule, mx, my, mz, ms * 1.65f, ms * 0.32f, ms * 0.32f, -q.ang, q.pitch, flashCol, 0.94f, tex.stucco, 0f, 0f)
            drawYawPitch(meshCapsule, mx, my, mz, ms * 0.34f, ms * 1.15f, ms * 0.32f, -q.ang, q.pitch, cMuzzle, 0.86f, tex.stucco, 0f, 0f)
            draw(meshSphere, mx, my, mz, ms * 0.54f, ms * 0.54f, ms * 0.54f, worldT * 5f, cWhite, 0.88f, effects.softPuffTex.takeIf { it != 0 } ?: tex.stucco, 0.6f, 0f)
        }

        // Subtle sunlit ambient dust motes floating lazily in air (Medium/High only)
        if (gfxQuality != GraphicsQuality.LOW && effects.softPuffTex != 0) {
            val moteCount = if (gfxQuality == GraphicsQuality.HIGH) 20 else 10
            for (mi in 0 until moteCount) {
                val seed = mi * 17.3f
                val mx = eye[0] + sin(seed + worldT * 0.14f) * 240f + cos(seed * 1.7f) * 140f
                val mz = eye[2] + cos(seed * 0.9f + worldT * 0.12f) * 240f + sin(seed * 1.3f) * 140f
                val my = eye[1] - 30f + ((sin(seed * 2.1f + worldT * 0.25f) * 0.5f + 0.5f) * 120f)
                cTempParticle[0] = 1.0f; cTempParticle[1] = 0.96f; cTempParticle[2] = 0.84f
                draw(meshSphere, mx, my, mz, 2.2f, 2.2f, 2.2f, worldT, cTempParticle, 0.26f, effects.softPuffTex, 0.95f, 0f)
            }
        }
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        // Stylized tactical storm energy barrier (clearly visible up close, fades softly before horizon)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glUniform1f(uZoneFx, 1f)
        val z = engine.zone
        val zCol = if (z.shrinking) cZoneRed else cZoneBlue
        draw(meshWall, z.x, -16f, z.y, z.r, 420f, z.r, 0f, zCol, 0.52f, tex.stucco, 0f, 0f)
        GLES20.glUniform1f(uZoneFx, 0f)
        if (gfxQuality != GraphicsQuality.LOW && effects.softPuffTex != 0) {
            val baseAng = atan2(eye[2] - z.y, eye[0] - z.x)
            val stormPuffs = if (gfxQuality == GraphicsQuality.HIGH) 14 else 7
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
            for (si in 0 until stormPuffs) {
                val sa = baseAng + (si - stormPuffs * 0.5f) * 0.085f + sin(worldT * 0.5f + si) * 0.03f
                val sx = z.x + cos(sa) * z.r
                val sz = z.y + sin(sa) * z.r
                val dxW = sx - eye[0]; val dzW = sz - eye[2]
                if (dxW * dxW + dzW * dzW > 2400f * 2400f) continue
                val sy = terrainHeight(sx, sz) + ((worldT * 42f + si * 55f) % 180f)
                cTempParticle[0] = if (z.shrinking) 0.96f else 0.24f
                cTempParticle[1] = if (z.shrinking) 0.34f else 0.74f
                cTempParticle[2] = if (z.shrinking) 0.38f else 0.98f
                draw(meshSphere, sx, sy, sz, 28f, 38f, 28f, worldT, cTempParticle, 0.22f, effects.softPuffTex, 0.95f, 0f)
            }
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        }
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(true)

        // Soft upper-sky god rays & warm atmospheric sun bloom (strictly masked to sky, never around player)
        val godRayStrength = when (gfxQuality) {
            GraphicsQuality.LOW -> 0f
            GraphicsQuality.MEDIUM -> 0.65f
            GraphicsQuality.HIGH -> 1.0f
        }
        if (godRayStrength > 0f) {
            var cfx = tgt[0] - eye[0]; var cfy = tgt[1] - eye[1]; var cfz = tgt[2] - eye[2]
            val cfl = sqrt(cfx * cfx + cfy * cfy + cfz * cfz).coerceAtLeast(0.001f)
            effects.drawSkyGodRays(skyVpMat, sunX, sunY, sunZ, cfx / cfl, cfy / cfl, cfz / cfl, worldT, godRayStrength)
            GLES20.glUseProgram(worldProg)
            if (aP >= 0) GLES20.glEnableVertexAttribArray(aP)
            if (aN >= 0) GLES20.glEnableVertexAttribArray(aN)
            if (aUV >= 0) GLES20.glEnableVertexAttribArray(aUV)
            lastVbo = -1
            lastHasVCol = -1
        }

        // First-person weapon viewmodel drawn after depth clear so it never clips into walls
        if (!isLob && engine.config.fpp && !engine.scoped && p.vehicle == null && !p.inPlane && !p.parachuting && !p.dead) {
            GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
            val cw = p.currentWeapon()
            val fppReload = if (p.reloadMsLeft > 0f) {
                sin(((1f - p.reloadMsLeft / max(1f, cw.reloadMs)).coerceIn(0f, 1f)) * 3.1415927f)
            } else 0f
            ModelDrawers.drawFppViewmodel(
                ops = drawOps,
                rig = boneRig,
                props = charProps,
                tex = tex,
                eyeX = eye[0],
                eyeY = eye[1],
                eyeZ = eye[2],
                ang = p.ang,
                pitch = p.pitch,
                stepPhase = p.stepPhase,
                weaponId = cw.id,
                bodyColor = p.bodyColor,
                muzzleFlash = p.muzzleFlash > 0f,
                fovPunch = engine.fovPunch,
                equipAnim = p.equipAnim,
                reloadCurve = fppReload,
                recoilAnim = p.recoilAnim,
            )
        }
    }

    private fun rebuildStaticWorldIfNeeded(): StaticWorldCache {
        val sig = computeGiSig()
        val cur = staticCache
        if (cur != null && cur.sig == sig) return cur
        cur?.dispose()
        val rebuilt = StaticWorldBatcher.build(engine, sig)
        staticCache = rebuilt
        lastVbo = -1
        return rebuilt
    }

    private fun beginStaticBatchPass() {
        GLES20.glUniformMatrix4fv(uM, 1, false, identityMat4, 0)
        GLES20.glUniformMatrix3fv(uNMat, 1, false, identityMat3, 0)
        GLES20.glUniform3f(uCol, 1f, 1f, 1f)
        GLES20.glUniform1f(uTexMix, 1f)
        GLES20.glUniform3f(uMatFx, 0f, 0f, 0f)
    }

    private fun drawStaticMeshSet(set: StaticMeshSet, textures: ProceduralTextures) {
        val entries = StaticBucket.entries
        for (bi in entries.indices) {
            val mesh = set.buckets[bi] ?: continue
            val bucket = entries[bi]
            val isShadow = bucket == StaticBucket.SHADOW
            val isFoliage = bucket == StaticBucket.FOLIAGE
            if (isShadow) GLES20.glDepthMask(false)
            if (isFoliage) setWaveMode(3f)
            GLES20.glUniform1f(uAlpha, bucket.alpha)
            GLES20.glUniform1f(uSpec, 1f - bucket.rough)
            GLES20.glUniform1f(uMetal, bucket.metal)
            GLES20.glUniform1f(uRough, bucket.rough)
            GLES20.glUniform1f(uCoat, bucket.coat)
            bindAndDraw(mesh, bucket.textureId(textures))
            if (isFoliage) setWaveMode(0f)
            if (isShadow) GLES20.glDepthMask(true)
        }
    }

    private fun setWaveMode(mode: Float) {
        GLES20.glUniform1f(uWaveMode, mode)
        GLES20.glUniform1f(uVsWaveMode, mode)
    }

    private fun drawUtilityPole(pole: com.example.game.UtilityPole, alpha: Float, textures: ProceduralTextures) {
        val ry = if (pole.alongX) 1.5707964f else 0f
        val poleH = 166f
        val ca = cos(ry)
        val sa = sin(ry)
        val armY = pole.y + poleH - 16f
        // Grounded concrete footing collar
        draw(meshCyl, pole.x, pole.y - 16f, pole.z, 8.2f, 26f, 8.2f, 0f, cPoleConc, alpha, textures.concrete, 0.72f, 0.10f)
        // Main pole shaft
        draw(meshCyl, pole.x, pole.y - 4f, pole.z, 4.4f, poleH + 4f, 4.4f, 0f, cPoleWood, alpha, textures.bark, 0.78f, 0.08f)
        // Crossarm & steel saddle bracket
        draw(meshBox, pole.x, armY, pole.z, 58f, 6.0f, 6.0f, ry, cPoleWood, alpha, textures.bark, 0.76f, 0.08f)
        draw(meshBox, pole.x, armY - 4.5f, pole.z, 18f, 3.2f, 7.2f, ry, cRustDark, alpha, textures.container, 0.62f, 0.30f)
        // 3 ceramic insulators
        for (side in floatArrayOf(-24f, 0f, 24f)) {
            draw(meshCyl, pole.x + ca * side, armY + 3f, pole.z - sa * side, 2.4f, 5.2f, 2.4f, 0f, cInsulator, alpha, textures.concrete, 0.25f, 0.55f)
        }
        // Optional transformer
        if (pole.hasTransformer) {
            draw(meshCyl, pole.x + ca * 12f, armY - 40f, pole.z - sa * 12f, 9.2f, 24f, 9.2f, 0f, cTransformer, alpha, textures.container, 0.62f, 0.30f)
            draw(meshBox, pole.x + ca * 6f, armY - 28f, pole.z - sa * 6f, 10f, 3f, 4f, ry, cSteel, alpha, textures.container, 0.30f, 0.50f)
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
        val c = cos(ry)
        val s = sin(ry)
        modelMat[0] = c * sx; modelMat[1] = 0f; modelMat[2] = -s * sx; modelMat[3] = 0f
        modelMat[4] = 0f; modelMat[5] = sy; modelMat[6] = 0f; modelMat[7] = 0f
        modelMat[8] = s * sz; modelMat[9] = 0f; modelMat[10] = c * sz; modelMat[11] = 0f
        modelMat[12] = x; modelMat[13] = y; modelMat[14] = z; modelMat[15] = 1f

        val isx = if (abs(sx) < 0.0001f) 1f else 1f / sx
        val isy = if (abs(sy) < 0.0001f) 1f else 1f / sy
        val isz = if (abs(sz) < 0.0001f) 1f else 1f / sz
        normalMat[0] = c * isx; normalMat[1] = 0f; normalMat[2] = -s * isx
        normalMat[3] = 0f; normalMat[4] = isy; normalMat[5] = 0f
        normalMat[6] = s * isz; normalMat[7] = 0f; normalMat[8] = c * isz

        val rough = (1f - spec).coerceIn(0.10f, 0.98f)
        GLES20.glUniformMatrix4fv(uM, 1, false, modelMat, 0)
        GLES20.glUniformMatrix3fv(uNMat, 1, false, normalMat, 0)
        GLES20.glUniform3f(uCol, col[0], col[1], col[2])
        GLES20.glUniform1f(uAlpha, alpha)
        GLES20.glUniform1f(uTexMix, texMix)
        GLES20.glUniform1f(uSpec, spec)
        GLES20.glUniform1f(uMetal, 0f)
        GLES20.glUniform1f(uRough, rough)
        GLES20.glUniform1f(uCoat, 0f)
        GLES20.glUniform3f(uMatFx, 0f, 0f, 0f)
        bindAndDraw(mesh, textureId)
    }

    /** Zero-allocation yaw+pitch rotated draw (used for 3D bullet tracers, muzzle flares, and tumbling shells). */
    private fun drawYawPitch(
        mesh: GpuMesh,
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        ry: Float,
        rz: Float,
        col: FloatArray,
        alpha: Float,
        textureId: Int,
        texMix: Float,
        spec: Float,
    ) {
        val cy = cos(ry); val syr = sin(ry)
        val cp = cos(rz); val sp = sin(rz)
        // Column-major R_y(ry) * R_z(rz) * S(sx, sy, sz)
        val r00 = cy * cp; val r01 = -cy * sp; val r02 = syr
        val r10 = sp; val r11 = cp; val r12 = 0f
        val r20 = -syr * cp; val r21 = syr * sp; val r22 = cy
        modelMat[0] = r00 * sx; modelMat[1] = r10 * sx; modelMat[2] = r20 * sx; modelMat[3] = 0f
        modelMat[4] = r01 * sy; modelMat[5] = r11 * sy; modelMat[6] = r21 * sy; modelMat[7] = 0f
        modelMat[8] = r02 * sz; modelMat[9] = r12 * sz; modelMat[10] = r22 * sz; modelMat[11] = 0f
        modelMat[12] = x; modelMat[13] = y; modelMat[14] = z; modelMat[15] = 1f
        val isx = if (abs(sx) < 0.0001f) 1f else 1f / sx
        val isy = if (abs(sy) < 0.0001f) 1f else 1f / sy
        val isz = if (abs(sz) < 0.0001f) 1f else 1f / sz
        normalMat[0] = r00 * isx; normalMat[1] = r10 * isx; normalMat[2] = r20 * isx
        normalMat[3] = r01 * isy; normalMat[4] = r11 * isy; normalMat[5] = r21 * isy
        normalMat[6] = r02 * isz; normalMat[7] = r12 * isz; normalMat[8] = r22 * isz
        val rough = (1f - spec).coerceIn(0.10f, 0.98f)
        GLES20.glUniformMatrix4fv(uM, 1, false, modelMat, 0)
        GLES20.glUniformMatrix3fv(uNMat, 1, false, normalMat, 0)
        GLES20.glUniform3f(uCol, col[0], col[1], col[2])
        GLES20.glUniform1f(uAlpha, alpha)
        GLES20.glUniform1f(uTexMix, texMix)
        GLES20.glUniform1f(uSpec, spec)
        GLES20.glUniform1f(uMetal, if (col === cBrass) 0.85f else 0f)
        GLES20.glUniform1f(uRough, rough)
        GLES20.glUniform1f(uCoat, 0f)
        GLES20.glUniform3f(uMatFx, 0f, 0f, 0f)
        bindAndDraw(mesh, textureId)
    }

    private fun bindAndDraw(mesh: GpuMesh, textureId: Int) {
        if (lastTex != textureId) {
            lastTex = textureId
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        }
        val useVCol = if (mesh.hasVertColor && aVCol >= 0) 1 else 0
        if (lastHasVCol != useVCol) {
            lastHasVCol = useVCol
            if (aVCol >= 0) {
                if (useVCol == 1) {
                    GLES20.glEnableVertexAttribArray(aVCol)
                } else {
                    GLES20.glDisableVertexAttribArray(aVCol)
                    GLES20.glVertexAttrib4f(aVCol, 1f, 1f, 1f, 1f)
                }
            }
        }
        if (lastVbo != mesh.vbo) {
            lastVbo = mesh.vbo
            val stride = if (mesh.hasVertColor) 48 else 32
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, mesh.vbo)
            if (aP >= 0) GLES20.glVertexAttribPointer(aP, 3, GLES20.GL_FLOAT, false, stride, 0)
            if (aN >= 0) GLES20.glVertexAttribPointer(aN, 3, GLES20.GL_FLOAT, false, stride, 12)
            if (aUV >= 0) GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, stride, 24)
            if (mesh.hasVertColor && aVCol >= 0) {
                GLES20.glVertexAttribPointer(aVCol, 4, GLES20.GL_FLOAT, false, 48, 32)
            }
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
        val fShader = try {
            compileShader(GLES20.GL_FRAGMENT_SHADER, fs)
        } catch (t: Throwable) {
            GLES20.glDeleteShader(vShader)
            throw t
        }
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vShader)
        GLES20.glAttachShader(prog, fShader)
        GLES20.glLinkProgram(prog)
        val status = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
        GLES20.glDetachShader(prog, vShader)
        GLES20.glDetachShader(prog, fShader)
        GLES20.glDeleteShader(vShader)
        GLES20.glDeleteShader(fShader)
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

    private fun uploadMesh(data: FloatArray, count: Int = data.size): GpuMesh {
        val bb: FloatBuffer = ByteBuffer
            .allocateDirect(count * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data, 0, count)
        bb.position(0)
        val vbos = IntArray(1)
        GLES20.glGenBuffers(1, vbos, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbos[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, count * 4, bb, GLES20.GL_STATIC_DRAW)
        return GpuMesh(vbos[0], count / 8)
    }

    private fun uploadMesh(buf: FloatBuf): GpuMesh = uploadMesh(buf.data, buf.size)

    private fun uploadColoredMesh(data: FloatArray, count: Int = data.size): GpuMesh {
        val bb: FloatBuffer = ByteBuffer
            .allocateDirect(count * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data, 0, count)
        bb.position(0)
        val vbos = IntArray(1)
        GLES20.glGenBuffers(1, vbos, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbos[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, count * 4, bb, GLES20.GL_STATIC_DRAW)
        return GpuMesh(vbos[0], count / 12, hasVertColor = true)
    }

    private fun uploadColoredMesh(buf: FloatBuf): GpuMesh = uploadColoredMesh(buf.data, buf.size)

    private fun makeBox(uvScale: Float): GpuMesh {
        val v = FloatBuf(36 * 8)
        val h = 0.5f
        fun quad(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, n: FloatArray) {
            val pts = arrayOf(a, b, c, a, c, d)
            val uvs = arrayOf(
                floatArrayOf(0f, 0f), floatArrayOf(uvScale, 0f), floatArrayOf(uvScale, uvScale),
                floatArrayOf(0f, 0f), floatArrayOf(uvScale, uvScale), floatArrayOf(0f, uvScale),
            )
            for (i in 0 until 6) {
                v.add8(pts[i][0], pts[i][1], pts[i][2], n[0], n[1], n[2], uvs[i][0], uvs[i][1])
            }
        }
        quad(floatArrayOf(-h, -h, h), floatArrayOf(h, -h, h), floatArrayOf(h, h, h), floatArrayOf(-h, h, h), floatArrayOf(0f, 0f, 1f))
        quad(floatArrayOf(h, -h, -h), floatArrayOf(-h, -h, -h), floatArrayOf(-h, h, -h), floatArrayOf(h, h, -h), floatArrayOf(0f, 0f, -1f))
        quad(floatArrayOf(h, -h, h), floatArrayOf(h, -h, -h), floatArrayOf(h, h, -h), floatArrayOf(h, h, h), floatArrayOf(1f, 0f, 0f))
        quad(floatArrayOf(-h, -h, -h), floatArrayOf(-h, -h, h), floatArrayOf(-h, h, h), floatArrayOf(-h, h, -h), floatArrayOf(-1f, 0f, 0f))
        quad(floatArrayOf(-h, h, h), floatArrayOf(h, h, h), floatArrayOf(h, h, -h), floatArrayOf(-h, h, -h), floatArrayOf(0f, 1f, 0f))
        quad(floatArrayOf(-h, -h, -h), floatArrayOf(h, -h, -h), floatArrayOf(h, -h, h), floatArrayOf(-h, -h, h), floatArrayOf(0f, -1f, 0f))
        return uploadMesh(v)
    }

    /**
     * Generates a static subdivided heightmapped terrain mesh with smooth vertex normals
     * driven by the shared terrainHeight(x, z) function so hills, valleys, roads, and towns
     * shade smoothly in OpenGL ES 2.0 without any per-frame CPU overhead.
     */
    private fun makeTerrainMesh(seg: Int): GpuMesh {
        val margin = 320f
        val minX = -margin
        val minZ = -margin
        val span = GameConst.MAP + margin * 2f
        val step = span / seg
        val stride = seg + 1
        val heights = FloatArray(stride * stride)
        val norms = FloatArray(stride * stride * 3)
        val uvRep = 96f

        for (iz in 0..seg) {
            val z = minZ + iz * step
            val isEdgeZ = iz == 0 || iz == seg
            for (ix in 0..seg) {
                val x = minX + ix * step
                val isEdgeX = ix == 0 || ix == seg
                heights[iz * stride + ix] = if (isEdgeX || isEdgeZ) -14f else terrainHeight(x, z)
            }
        }
        val eps = 36f
        for (iz in 0..seg) {
            val z = minZ + iz * step
            for (ix in 0..seg) {
                val x = minX + ix * step
                val hl = terrainHeight(x - eps, z)
                val hr = terrainHeight(x + eps, z)
                val hd = terrainHeight(x, z - eps)
                val hu = terrainHeight(x, z + eps)
                var nx = hl - hr
                var ny = 2f * eps
                var nz = hd - hu
                val len = sqrt(nx * nx + ny * ny + nz * nz).let { if (it < 0.0001f) 1f else it }
                nx /= len; ny /= len; nz /= len
                val ni = (iz * stride + ix) * 3
                norms[ni] = nx; norms[ni + 1] = ny; norms[ni + 2] = nz
            }
        }

        val data = FloatArray(seg * seg * 6 * 8)
        var ptr = 0
        fun put(ix: Int, iz: Int) {
            val x = minX + ix * step
            val z = minZ + iz * step
            val idx = iz * stride + ix
            val ni = idx * 3
            data[ptr++] = x
            data[ptr++] = heights[idx]
            data[ptr++] = z
            data[ptr++] = norms[ni]
            data[ptr++] = norms[ni + 1]
            data[ptr++] = norms[ni + 2]
            data[ptr++] = (ix.toFloat() / seg) * uvRep
            data[ptr++] = (iz.toFloat() / seg) * uvRep
        }
        for (iz in 0 until seg) {
            for (ix in 0 until seg) {
                // CCW upward-facing triangles (+Y normal)
                put(ix, iz)
                put(ix, iz + 1)
                put(ix + 1, iz)
                put(ix, iz + 1)
                put(ix + 1, iz + 1)
                put(ix + 1, iz)
            }
        }
        return uploadMesh(data)
    }

    private fun terrainNormal(x: Float, z: Float, eps: Float = 22f, out: FloatArray) {
        val hl = terrainHeight(x - eps, z)
        val hr = terrainHeight(x + eps, z)
        val hd = terrainHeight(x, z - eps)
        val hu = terrainHeight(x, z + eps)
        var nx = hl - hr
        var ny = 2f * eps
        var nz = hd - hu
        val len = sqrt(nx * nx + ny * ny + nz * nz).let { if (it < 0.0001f) 1f else it }
        out[0] = nx / len; out[1] = ny / len; out[2] = nz / len
    }

    private fun pushTerrainVert(v: FloatBuf, x: Float, z: Float, yOff: Float, u: Float, w: Float, nTmp: FloatArray) {
        terrainNormal(x, z, 36f, nTmp)
        v.add8(x, terrainHeight(x, z) + yOff, z, nTmp[0], nTmp[1], nTmp[2], u, w)
    }

    private fun addRoadStripX(
        v: FloatBuf,
        zCenter: Float,
        halfW: Float,
        yOff: Float,
        x0: Float,
        x1: Float,
        step: Float,
        uvScale: Float,
        acrossSegs: Int,
        nTmp: FloatArray,
    ) {
        var x = x0
        while (x < x1) {
            val nx = min(x + step, x1)
            val u0 = x * uvScale
            val u1 = nx * uvScale
            for (s in 0 until acrossSegs) {
                val f0 = s.toFloat() / acrossSegs
                val f1 = (s + 1).toFloat() / acrossSegs
                val za = zCenter - halfW + f0 * halfW * 2f
                val zb = zCenter - halfW + f1 * halfW * 2f
                val v0 = za * uvScale
                val v1 = zb * uvScale
                // CCW upward (+Y normal)
                pushTerrainVert(v, x, za, yOff, u0, v0, nTmp)
                pushTerrainVert(v, x, zb, yOff, u0, v1, nTmp)
                pushTerrainVert(v, nx, za, yOff, u1, v0, nTmp)
                pushTerrainVert(v, x, zb, yOff, u0, v1, nTmp)
                pushTerrainVert(v, nx, zb, yOff, u1, v1, nTmp)
                pushTerrainVert(v, nx, za, yOff, u1, v0, nTmp)
            }
            x = nx
        }
    }

    private fun addRoadStripZ(
        v: FloatBuf,
        xCenter: Float,
        halfW: Float,
        yOff: Float,
        z0: Float,
        z1: Float,
        step: Float,
        uvScale: Float,
        acrossSegs: Int,
        nTmp: FloatArray,
    ) {
        var z = z0
        while (z < z1) {
            val nz = min(z + step, z1)
            val v0 = z * uvScale
            val v1 = nz * uvScale
            for (s in 0 until acrossSegs) {
                val f0 = s.toFloat() / acrossSegs
                val f1 = (s + 1).toFloat() / acrossSegs
                val xa = xCenter - halfW + f0 * halfW * 2f
                val xb = xCenter - halfW + f1 * halfW * 2f
                val u0 = xa * uvScale
                val u1 = xb * uvScale
                pushTerrainVert(v, xa, z, yOff, u0, v0, nTmp)
                pushTerrainVert(v, xa, nz, yOff, u0, v1, nTmp)
                pushTerrainVert(v, xb, z, yOff, u1, v0, nTmp)
                pushTerrainVert(v, xa, nz, yOff, u0, v1, nTmp)
                pushTerrainVert(v, xb, nz, yOff, u1, v1, nTmp)
                pushTerrainVert(v, xb, z, yOff, u1, v0, nTmp)
            }
            z = nz
        }
    }

    private fun addTerrainDisc(
        v: FloatBuf,
        cx: Float,
        cz: Float,
        radius: Float,
        yOff: Float,
        rings: Int,
        segs: Int,
        uvScale: Float,
        nTmp: FloatArray,
    ) {
        for (ri in 0 until rings) {
            val r0 = radius * (ri.toFloat() / rings)
            val r1 = radius * ((ri + 1).toFloat() / rings)
            for (si in 0 until segs) {
                val a0 = si.toFloat() / segs * 6.2831855f
                val a1 = (si + 1).toFloat() / segs * 6.2831855f
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val p0x = cx + c0 * r0; val p0z = cz + s0 * r0
                val p1x = cx + c1 * r0; val p1z = cz + s1 * r0
                val p2x = cx + c1 * r1; val p2z = cz + s1 * r1
                val p3x = cx + c0 * r1; val p3z = cz + s0 * r1
                if (ri == 0) {
                    pushTerrainVert(v, cx, cz, yOff, cx * uvScale, cz * uvScale, nTmp)
                    pushTerrainVert(v, p2x, p2z, yOff, p2x * uvScale, p2z * uvScale, nTmp)
                    pushTerrainVert(v, p3x, p3z, yOff, p3x * uvScale, p3z * uvScale, nTmp)
                } else {
                    pushTerrainVert(v, p0x, p0z, yOff, p0x * uvScale, p0z * uvScale, nTmp)
                    pushTerrainVert(v, p1x, p1z, yOff, p1x * uvScale, p1z * uvScale, nTmp)
                    pushTerrainVert(v, p2x, p2z, yOff, p2x * uvScale, p2z * uvScale, nTmp)
                    pushTerrainVert(v, p0x, p0z, yOff, p0x * uvScale, p0z * uvScale, nTmp)
                    pushTerrainVert(v, p2x, p2z, yOff, p2x * uvScale, p2z * uvScale, nTmp)
                    pushTerrainVert(v, p3x, p3z, yOff, p3x * uvScale, p3z * uvScale, nTmp)
                }
            }
        }
    }

    private fun makeRoadConcreteMesh(): GpuMesh {
        val v = FloatBuf(10000 * 8)
        val nTmp = FloatArray(3)
        val map = GameConst.MAP
        val roadY = GameConst.ROAD_EW_Y
        val bikX = GameConst.ROAD_BIKRAMGANJ_X
        val gorX = GameConst.ROAD_GORARI_X
        val yOff = 1.3f
        val uv = 0.008f
        addRoadStripX(v, roadY, 77f, yOff, 220f, map - 220f, 96f, uv, 2, nTmp)
        addRoadStripZ(v, bikX, 77f, yOff, 220f, map - 220f, 96f, uv, 2, nTmp)
        addRoadStripZ(v, gorX, 63f, yOff, 220f, map - 220f, 96f, uv, 2, nTmp)
        return uploadMesh(v)
    }

    private fun pushRoadVert(
        v: FloatBuf,
        x: Float,
        z: Float,
        yOff: Float,
        across01: Float,
        alongCoord: Float,
        isRoundabout: Float,
        edgeJitter: Float,
        nTmp: FloatArray,
    ) {
        terrainNormal(x, z, 36f, nTmp)
        v.add12(
            x, terrainHeight(x, z) + yOff, z,
            nTmp[0], nTmp[1], nTmp[2],
            across01, alongCoord * 0.004f,
            isRoundabout, edgeJitter, 0f, 1f,
        )
    }

    private fun makeRoadAsphaltMesh(): GpuMesh {
        val v = FloatBuf(28000 * 12)
        val nTmp = FloatArray(3)
        val map = GameConst.MAP
        val roadY = GameConst.ROAD_EW_Y
        val bikX = GameConst.ROAD_BIKRAMGANJ_X
        val gorX = GameConst.ROAD_GORARI_X
        val yOff = 2.0f

        fun addWornStripX(zc: Float, halfW: Float, x0: Float, x1: Float, step: Float, acrossSegs: Int) {
            var x = x0
            while (x < x1) {
                val nx = min(x + step, x1)
                for (s in 0 until acrossSegs) {
                    val f0 = s.toFloat() / acrossSegs
                    val f1 = (s + 1).toFloat() / acrossSegs
                    // Uneven serrated edge displacement where asphalt meets dirt/grass
                    val j0L = PerlinNoise.fbm(x * 0.009f + 1.3f, zc * 0.004f, octaves = 2)
                    val j0R = PerlinNoise.fbm(nx * 0.009f + 1.3f, zc * 0.004f, octaves = 2)
                    val j1L = PerlinNoise.fbm(x * 0.009f + 8.7f, zc * 0.004f + 4.1f, octaves = 2)
                    val j1R = PerlinNoise.fbm(nx * 0.009f + 8.7f, zc * 0.004f + 4.1f, octaves = 2)
                    val edgeA0 = if (s == 0) j0L * 11.5f else 0f
                    val edgeA1 = if (s == 0) j0R * 11.5f else 0f
                    val edgeB0 = if (s + 1 == acrossSegs) j1L * 11.5f else 0f
                    val edgeB1 = if (s + 1 == acrossSegs) j1R * 11.5f else 0f
                    val za0 = zc - halfW + f0 * halfW * 2f + edgeA0
                    val za1 = zc - halfW + f0 * halfW * 2f + edgeA1
                    val zb0 = zc - halfW + f1 * halfW * 2f + edgeB0
                    val zb1 = zc - halfW + f1 * halfW * 2f + edgeB1
                    val yDipA = if (s == 0) -0.85f else 0f
                    val yDipB = if (s + 1 == acrossSegs) -0.85f else 0f
                    val jit0 = if (f0 < 0.5f) j0L else j1L
                    val jit1 = if (f0 < 0.5f) j0R else j1R
                    val jitB0 = if (f1 < 0.5f) j0L else j1L
                    val jitB1 = if (f1 < 0.5f) j0R else j1R

                    pushRoadVert(v, x, za0, yOff + yDipA, f0, x, 0f, jit0, nTmp)
                    pushRoadVert(v, x, zb0, yOff + yDipB, f1, x, 0f, jitB0, nTmp)
                    pushRoadVert(v, nx, za1, yOff + yDipA, f0, nx, 0f, jit1, nTmp)
                    pushRoadVert(v, x, zb0, yOff + yDipB, f1, x, 0f, jitB0, nTmp)
                    pushRoadVert(v, nx, zb1, yOff + yDipB, f1, nx, 0f, jitB1, nTmp)
                    pushRoadVert(v, nx, za1, yOff + yDipA, f0, nx, 0f, jit1, nTmp)
                }
                x = nx
            }
        }

        fun addWornStripZ(xc: Float, halfW: Float, z0: Float, z1: Float, step: Float, acrossSegs: Int) {
            var z = z0
            while (z < z1) {
                val nz = min(z + step, z1)
                for (s in 0 until acrossSegs) {
                    val f0 = s.toFloat() / acrossSegs
                    val f1 = (s + 1).toFloat() / acrossSegs
                    val j0L = PerlinNoise.fbm(xc * 0.004f, z * 0.009f + 2.1f, octaves = 2)
                    val j0R = PerlinNoise.fbm(xc * 0.004f, nz * 0.009f + 2.1f, octaves = 2)
                    val j1L = PerlinNoise.fbm(xc * 0.004f + 5.2f, z * 0.009f + 9.3f, octaves = 2)
                    val j1R = PerlinNoise.fbm(xc * 0.004f + 5.2f, nz * 0.009f + 9.3f, octaves = 2)
                    val edgeA0 = if (s == 0) j0L * 11.5f else 0f
                    val edgeA1 = if (s == 0) j0R * 11.5f else 0f
                    val edgeB0 = if (s + 1 == acrossSegs) j1L * 11.5f else 0f
                    val edgeB1 = if (s + 1 == acrossSegs) j1R * 11.5f else 0f
                    val xa0 = xc - halfW + f0 * halfW * 2f + edgeA0
                    val xa1 = xc - halfW + f0 * halfW * 2f + edgeA1
                    val xb0 = xc - halfW + f1 * halfW * 2f + edgeB0
                    val xb1 = xc - halfW + f1 * halfW * 2f + edgeB1
                    val yDipA = if (s == 0) -0.85f else 0f
                    val yDipB = if (s + 1 == acrossSegs) -0.85f else 0f
                    val jit0 = if (f0 < 0.5f) j0L else j1L
                    val jit1 = if (f0 < 0.5f) j0R else j1R
                    val jitB0 = if (f1 < 0.5f) j0L else j1L
                    val jitB1 = if (f1 < 0.5f) j0R else j1R

                    pushRoadVert(v, xa0, z, yOff + 0.07f + yDipA, f0, z, 0f, jit0, nTmp)
                    pushRoadVert(v, xa1, nz, yOff + 0.07f + yDipA, f0, nz, 0f, jit1, nTmp)
                    pushRoadVert(v, xb0, z, yOff + 0.07f + yDipB, f1, z, 0f, jitB0, nTmp)
                    pushRoadVert(v, xa1, nz, yOff + 0.07f + yDipA, f0, nz, 0f, jit1, nTmp)
                    pushRoadVert(v, xb1, nz, yOff + 0.07f + yDipB, f1, nz, 0f, jitB1, nTmp)
                    pushRoadVert(v, xb0, z, yOff + 0.07f + yDipB, f1, z, 0f, jitB0, nTmp)
                }
                z = nz
            }
        }

        fun addWornDisc(cx: Float, cz: Float, radius: Float, discYOff: Float, rings: Int, segs: Int) {
            for (ri in 0 until rings) {
                val t0 = ri.toFloat() / rings
                val t1 = (ri + 1).toFloat() / rings
                val r0 = radius * t0
                val r1 = radius * t1
                for (si in 0 until segs) {
                    val a0 = si.toFloat() / segs * 6.2831855f
                    val a1 = (si + 1).toFloat() / segs * 6.2831855f
                    val c0 = cos(a0); val s0 = sin(a0)
                    val c1 = cos(a1); val s1 = sin(a1)
                    val j0 = PerlinNoise.fbm(cx * 0.004f + c0 * 1.8f, cz * 0.004f + s0 * 1.8f, octaves = 2)
                    val j1 = PerlinNoise.fbm(cx * 0.004f + c1 * 1.8f, cz * 0.004f + s1 * 1.8f, octaves = 2)
                    val er0 = if (ri + 1 == rings) r1 + j0 * 11f else r1
                    val er1 = if (ri + 1 == rings) r1 + j1 * 11f else r1
                    val yOuter = if (ri + 1 == rings) discYOff - 0.7f else discYOff
                    val p0x = cx + c0 * r0; val p0z = cz + s0 * r0
                    val p1x = cx + c1 * r0; val p1z = cz + s1 * r0
                    val p2x = cx + c1 * er1; val p2z = cz + s1 * er1
                    val p3x = cx + c0 * er0; val p3z = cz + s0 * er0
                    val ac0 = 0.5f + t0 * 0.5f
                    val ac1 = 0.5f + t1 * 0.5f
                    if (ri == 0) {
                        pushRoadVert(v, cx, cz, discYOff, 0.5f, cx, 1f, 0f, nTmp)
                        pushRoadVert(v, p2x, p2z, yOuter, ac1, p2x, 1f, j1, nTmp)
                        pushRoadVert(v, p3x, p3z, yOuter, ac1, p3x, 1f, j0, nTmp)
                    } else {
                        pushRoadVert(v, p0x, p0z, discYOff, ac0, p0x, 1f, j0, nTmp)
                        pushRoadVert(v, p1x, p1z, discYOff, ac0, p1x, 1f, j1, nTmp)
                        pushRoadVert(v, p2x, p2z, yOuter, ac1, p2x, 1f, j1, nTmp)
                        pushRoadVert(v, p0x, p0z, discYOff, ac0, p0x, 1f, j0, nTmp)
                        pushRoadVert(v, p2x, p2z, yOuter, ac1, p2x, 1f, j1, nTmp)
                        pushRoadVert(v, p3x, p3z, yOuter, ac1, p3x, 1f, j0, nTmp)
                    }
                }
            }
        }

        addWornStripX(roadY, 74f, 220f, map - 220f, 80f, 6)
        addWornStripZ(bikX, 74f, 220f, map - 220f, 80f, 6)
        addWornStripZ(gorX, 60f, 220f, map - 220f, 80f, 6)
        addWornDisc(bikX, roadY, 168f, yOff + 0.14f, 4, 24)
        addWornDisc(gorX, roadY, 126f, yOff + 0.12f, 4, 20)
        return uploadColoredMesh(v)
    }

    private fun makeRoadLinesMesh(): GpuMesh {
        val v = FloatBuf(7000 * 8)
        val nTmp = FloatArray(3)
        val map = GameConst.MAP
        val roadY = GameConst.ROAD_EW_Y
        val bikX = GameConst.ROAD_BIKRAMGANJ_X
        val gorX = GameConst.ROAD_GORARI_X
        val yOff = 2.5f
        val uv = 0.02f
        var d = 260f
        while (d < map - 260f) {
            if (abs(d - bikX) > 165f && abs(d - gorX) > 125f) {
                addRoadStripX(v, roadY, 2.5f, yOff, d - 22f, d + 22f, 44f, uv, 1, nTmp)
            }
            if (abs(d - roadY) > 165f) {
                addRoadStripZ(v, bikX, 2.5f, yOff, d - 22f, d + 22f, 44f, uv, 1, nTmp)
            }
            if (abs(d - roadY) > 125f) {
                addRoadStripZ(v, gorX, 2.0f, yOff, d - 19f, d + 19f, 38f, uv, 1, nTmp)
            }
            d += 128f
        }
        addTerrainDisc(v, bikX, roadY, 52f, yOff + 0.08f, 2, 16, uv, nTmp)
        addTerrainDisc(v, gorX, roadY, 34f, yOff + 0.08f, 2, 14, uv, nTmp)
        return uploadMesh(v)
    }

    private fun grassHash(seed: Int): Int {
        var h = seed
        h = (h xor (h ushr 16)) * 0x45d9f3b
        h = (h xor (h ushr 16)) * 0x45d9f3b
        return h xor (h ushr 16)
    }

    private fun grassRand01(seed: Int): Float = (grassHash(seed) and 0x7FFFFF).toFloat() / 8388607f

    /**
     * Generates 10x10 dense chunked 3D grass tufts (base + close-range detail pass) and
     * small meadow wildflowers with per-vertex root-to-tip shading and color variety.
     */
    private fun makeGrassChunks() {
        val map = GameConst.MAP
        val roadY = GameConst.ROAD_EW_Y
        val bikX = GameConst.ROAD_BIKRAMGANJ_X
        val gorX = GameConst.ROAD_GORARI_X
        val houses = engine.houses
        val huts = engine.huts
        val nTmp = FloatArray(3)
        val baseTuftsPerChunk = 560
        val closeTuftsPerChunk = 460
        val flowerClustersPerChunk = 72

        fun isGrassBlocked(gx: Float, gz: Float): Boolean {
            val edgeDist = min(min(gx, map - gx), min(gz, map - gz))
            if (edgeDist < 260f) return true
            if (abs(gz - roadY) < 86f || abs(gx - bikX) < 86f || abs(gx - gorX) < 72f) return true
            if (hypot(gx - bikX, gz - roadY) < 176f || hypot(gx - gorX, gz - roadY) < 132f) return true
            for (hi in houses.indices) {
                val h = houses[hi]
                if (gx > h.x - 10f && gx < h.x + h.w + 10f && gz > h.y - 10f && gz < h.y + h.h + 10f) return true
            }
            for (hi in huts.indices) {
                val hut = huts[hi]
                if (gx > hut.x - 8f && gx < hut.x + hut.w + 8f && gz > hut.y - 8f && gz < hut.y + hut.h + 8f) return true
            }
            return false
        }

        fun emitGrassTuft(out: FloatBuf, gx: Float, gz: Float, gy: Float, seed: Int, isClose: Boolean, heightBoost: Float = 1f) {
            terrainNormal(gx, gz, 36f, nTmp)
            val baseAng = grassRand01(seed + 3) * 6.2831855f
            val hRand = grassRand01(seed + 5)
            // Soft natural grass with occasional taller meadow reeds near cover, always keeping sightlines clear
            val rawH = when {
                isClose -> 4.2f + hRand * 4.2f
                hRand > 0.84f -> 6.8f + grassRand01(seed + 11) * 3.0f
                else -> 4.2f + hRand * 3.8f
            }
            val bladeH = rawH * heightBoost
            val halfW = (if (isClose) 1.65f else 2.0f) + grassRand01(seed + 4) * 1.15f
            val lean = 1.4f + grassRand01(seed + 6) * 2.4f

            val dryVal = sampleCtrlChannel(gx, gz, 0)
            val shade = 0.84f + grassRand01(seed + 8) * 0.26f
            val patchNoise = PerlinNoise.fbm(gx * 0.0028f + 11f, gz * 0.0028f - 7f, octaves = 2) * 0.5f + 0.5f
            val lushNoise = PerlinNoise.fbm(gx * 0.0046f - 5f, gz * 0.0046f + 9f, octaves = 2) * 0.5f + 0.5f
            val dryBias = (dryVal / 255f) * 0.72f + patchNoise * 0.42f
            val isDry = dryBias > 0.62f && grassRand01(seed + 9) < 0.78f
            val isGolden = !isDry && (dryBias > 0.50f && (grassHash(seed + 10) and 3) == 0)
            val isLush = !isDry && !isGolden && lushNoise > 0.56f

            val rRoot: Float; val gRoot: Float; val bRoot: Float
            val rTip: Float; val gTip: Float; val bTip: Float
            when {
                isDry -> {
                    rRoot = 0.26f * shade; gRoot = 0.24f * shade; bRoot = 0.11f * shade
                    rTip = 0.74f * shade; gTip = 0.64f * shade; bTip = 0.30f * shade
                }
                isGolden -> {
                    rRoot = 0.20f * shade; gRoot = 0.30f * shade; bRoot = 0.11f * shade
                    rTip = 0.56f * shade; gTip = 0.66f * shade; bTip = 0.25f * shade
                }
                isLush -> {
                    rRoot = 0.11f * shade; gRoot = 0.25f * shade; bRoot = 0.09f * shade
                    rTip = 0.30f * shade; gTip = 0.60f * shade; bTip = 0.21f * shade
                }
                else -> {
                    rRoot = 0.14f * shade; gRoot = 0.27f * shade; bRoot = 0.10f * shade
                    rTip = 0.36f * shade; gTip = 0.58f * shade; bTip = 0.23f * shade
                }
            }

            // 4-blade fanned organic clump for close grass (12 verts) / 3-blade star for distant grass (9 verts)
            val blades = if (isClose) 4 else 3
            val angStep = 6.2831855f / (blades * 2f)
            val yBase = gy - 1.0f
            for (bi in 0 until blades) {
                val ang = baseAng + bi * angStep + (grassRand01(seed + bi * 29) - 0.5f) * 0.26f
                val tx = cos(ang); val tz = sin(ang)
                val flip = if ((bi and 1) == 1) -1f else 1f
                val lx = -tz * flip; val lz = tx * flip
                val bH = bladeH * (0.78f + ((grassHash(seed + bi * 19) and 0xFF) / 255f) * 0.34f)
                val offR = (grassRand01(seed + bi * 37) - 0.5f) * (if (isClose) 2.2f else 1.4f)
                val bx = gx + lx * offR
                val bz = gz + lz * offR
                var nx = nTmp[0] * 0.42f + lx * 0.18f
                var ny = 0.94f
                var nz = nTmp[2] * 0.42f + lz * 0.18f
                val nl = sqrt(nx * nx + ny * ny + nz * nz).let { if (it < 0.0001f) 1f else it }
                nx /= nl; ny /= nl; nz /= nl

                out.add12(bx - tx * halfW, yBase, bz - tz * halfW, nx, ny, nz, 0f, 0f, rRoot, gRoot, bRoot, 1f)
                out.add12(bx + tx * halfW, yBase, bz + tz * halfW, nx, ny, nz, 1f, 0f, rRoot, gRoot, bRoot, 1f)
                out.add12(bx + lx * lean, gy + bH, bz + lz * lean, nx, ny, nz, 0.5f, 1f, rTip, gTip, bTip, 1f)
            }
        }

        fun emitFlower(out: FloatBuf, fx: Float, fz: Float, fy: Float, seed: Int) {
            val h = 5.2f + grassRand01(seed + 1) * 3.8f
            val ang = grassRand01(seed + 2) * 6.2831855f
            val ca = cos(ang); val sa = sin(ang)
            val rx = -sa; val rz = ca
            val lean = (grassRand01(seed + 3) - 0.5f) * 1.9f
            val tx = fx + ca * lean; val tz = fz + sa * lean
            val ty = fy + h
            val yBase = fy - 0.8f

            // Slim green stem blade (sways and bends via uv.y)
            out.add12(fx - rx * 0.65f, yBase, fz - rz * 0.65f, 0f, 0.97f, 0.15f, 0f, 0f, 0.16f, 0.34f, 0.12f, 0.8f)
            out.add12(fx + rx * 0.65f, yBase, fz + rz * 0.65f, 0f, 0.97f, 0.15f, 1f, 0f, 0.16f, 0.34f, 0.12f, 0.8f)
            out.add12(tx, ty, tz, 0f, 1f, 0f, 0.5f, 0.95f, 0.28f, 0.52f, 0.18f, 0.6f)

            // Crossed petal crown (daisy white, buttercup yellow, lavender, wild poppy coral, or cornflower blue)
            val pr: Float; val pg: Float; val pb: Float
            when (grassHash(seed + 7) % 5) {
                0 -> { pr = 0.96f; pg = 0.95f; pb = 0.89f } // Daisy white
                1 -> { pr = 0.96f; pg = 0.81f; pb = 0.24f } // Buttercup yellow
                2 -> { pr = 0.78f; pg = 0.63f; pb = 0.93f } // Soft lavender
                3 -> { pr = 0.92f; pg = 0.44f; pb = 0.34f } // Wild poppy coral
                else -> { pr = 0.52f; pg = 0.69f; pb = 0.95f } // Sky cornflower
            }
            val pRad = 1.75f + grassRand01(seed + 4) * 1.2f
            val pDip = 0.55f
            for (pi in 0 until 2) {
                val pAng = ang + pi * 1.5707964f
                val px = cos(pAng) * pRad; val pz = sin(pAng) * pRad
                val qx = -sin(pAng) * pRad * 0.68f; val qz = cos(pAng) * pRad * 0.68f
                out.add12(tx - px, ty + pDip, tz - pz, 0f, 1f, 0f, 0f, 1f, pr, pg, pb, 0.15f)
                out.add12(tx + px, ty + pDip, tz + pz, 0f, 1f, 0f, 1f, 1f, pr, pg, pb, 0.15f)
                out.add12(tx + qx, ty - 0.32f, tz + qz, 0f, 1f, 0f, 0.5f, 1f, pr * 0.90f, pg * 0.88f, pb * 0.84f, 0.15f)
            }
        }

        // Pre-build chunk buffers so we can also scatter lush grass rings around trees, bushes, and rocks
        val mainBufs = Array(grassGrid * grassGrid) { FloatBuf(baseTuftsPerChunk * 9 * 12) }
        val closeBufs = Array(grassGrid * grassGrid) { FloatBuf(closeTuftsPerChunk * 12 * 12) }
        val flowerBufs = Array(grassGrid * grassGrid) { FloatBuf(flowerClustersPerChunk * 3 * 9 * 12) }

        for (czIdx in 0 until grassGrid) {
            val zMin = czIdx * grassChunkSpan
            for (cxIdx in 0 until grassGrid) {
                val xMin = cxIdx * grassChunkSpan
                val ci = czIdx * grassGrid + cxIdx
                val mainBuf = mainBufs[ci]
                val closeBuf = closeBufs[ci]
                val flowerBuf = flowerBufs[ci]

                for (i in 0 until baseTuftsPerChunk) {
                    val seed = (czIdx * 997 + cxIdx * 131) * 8192 + i * 17
                    val gx = xMin + grassRand01(seed + 1) * grassChunkSpan
                    val gz = zMin + grassRand01(seed + 2) * grassChunkSpan
                    if (isGrassBlocked(gx, gz)) continue
                    val gy = terrainHeight(gx, gz)
                    if (gy < 12f) continue
                    val gravelVal = sampleCtrlChannel(gx, gz, 2)
                    val puddleVal = sampleCtrlChannel(gx, gz, 3)
                    if (puddleVal > 128 || gravelVal > 175) continue
                    val dirtVal = sampleCtrlChannel(gx, gz, 1)
                    if (dirtVal > 205 && grassRand01(seed + 13) > 0.35f) continue
                    // Organic meadow clumping via Perlin patch noise
                    val clump = PerlinNoise.fbm(gx * 0.0055f + 3f, gz * 0.0055f - 11f, octaves = 2) * 0.5f + 0.5f
                    if (clump < 0.34f && grassRand01(seed + 15) > 0.45f) continue
                    val hBoost = 0.88f + clump * 0.32f
                    emitGrassTuft(mainBuf, gx, gz, gy, seed, isClose = false, heightBoost = hBoost)
                }

                for (i in 0 until closeTuftsPerChunk) {
                    val seed = (czIdx * 641 + cxIdx * 277) * 8192 + i * 23 + 400000
                    val gx = xMin + grassRand01(seed + 1) * grassChunkSpan
                    val gz = zMin + grassRand01(seed + 2) * grassChunkSpan
                    if (isGrassBlocked(gx, gz)) continue
                    val gy = terrainHeight(gx, gz)
                    if (gy < 12f) continue
                    val gravelVal = sampleCtrlChannel(gx, gz, 2)
                    val puddleVal = sampleCtrlChannel(gx, gz, 3)
                    if (puddleVal > 120 || gravelVal > 155) continue
                    val dirtVal = sampleCtrlChannel(gx, gz, 1)
                    if (dirtVal > 185 && grassRand01(seed + 13) > 0.30f) continue
                    emitGrassTuft(closeBuf, gx, gz, gy, seed, isClose = true)
                }

                for (i in 0 until flowerClustersPerChunk) {
                    val seed = (czIdx * 523 + cxIdx * 349) * 4096 + i * 31 + 900000
                    val cx = xMin + grassRand01(seed + 1) * grassChunkSpan
                    val cz = zMin + grassRand01(seed + 2) * grassChunkSpan
                    if (isGrassBlocked(cx, cz)) continue
                    val baseY = terrainHeight(cx, cz)
                    if (baseY < 16f || baseY > 220f) continue
                    val gravelVal = sampleCtrlChannel(cx, cz, 2)
                    val puddleVal = sampleCtrlChannel(cx, cz, 3)
                    val dirtVal = sampleCtrlChannel(cx, cz, 1)
                    if (puddleVal > 100 || gravelVal > 130 || dirtVal > 165) continue
                    val count = 2 + (grassHash(seed + 5) and 1)
                    for (fi in 0 until count) {
                        val fs = seed + fi * 13
                        val fx = cx + (grassRand01(fs + 6) - 0.5f) * 38f
                        val fz = cz + (grassRand01(fs + 7) - 0.5f) * 38f
                        emitFlower(flowerBuf, fx, fz, terrainHeight(fx, fz), fs)
                    }
                }
            }
        }

        // Ground trees, bushes, and rocks naturally into meadows with taller collar grass tufts
        for (ti in engine.trees.indices) {
            val tr = engine.trees[ti]
            val tufts = 4
            for (k in 0 until tufts) {
                val seed = 1500000 + ti * 37 + k * 13
                val ang = grassRand01(seed + 1) * 6.2831855f
                val rad = tr.r * (0.48f + grassRand01(seed + 2) * 0.58f)
                val gx = (tr.x + cos(ang) * rad).coerceIn(20f, map - 20f)
                val gz = (tr.y + sin(ang) * rad).coerceIn(20f, map - 20f)
                if (isGrassBlocked(gx, gz)) continue
                val cxIdx = (gx / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
                val czIdx = (gz / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
                emitGrassTuft(closeBufs[czIdx * grassGrid + cxIdx], gx, gz, terrainHeight(gx, gz), seed, isClose = true, heightBoost = 1.24f)
            }
        }
        for (bi in engine.bushes.indices) {
            val bsh = engine.bushes[bi]
            for (k in 0 until 3) {
                val seed = 2100000 + bi * 29 + k * 11
                val ang = grassRand01(seed + 1) * 6.2831855f
                val rad = bsh.r * (0.95f + grassRand01(seed + 2) * 0.72f)
                val gx = (bsh.x + cos(ang) * rad).coerceIn(20f, map - 20f)
                val gz = (bsh.y + sin(ang) * rad).coerceIn(20f, map - 20f)
                if (isGrassBlocked(gx, gz)) continue
                val cxIdx = (gx / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
                val czIdx = (gz / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
                emitGrassTuft(closeBufs[czIdx * grassGrid + cxIdx], gx, gz, terrainHeight(gx, gz), seed, isClose = true, heightBoost = 1.18f)
            }
        }
        for (ri in engine.rocks.indices) {
            val r = engine.rocks[ri]
            for (k in 0 until 4) {
                val seed = 2800000 + ri * 41 + k * 17
                val ang = grassRand01(seed + 1) * 6.2831855f
                val rad = r.r * (0.96f + grassRand01(seed + 2) * 0.36f)
                val gx = (r.x + cos(ang) * rad).coerceIn(20f, map - 20f)
                val gz = (r.y + sin(ang) * rad).coerceIn(20f, map - 20f)
                if (isGrassBlocked(gx, gz)) continue
                val cxIdx = (gx / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
                val czIdx = (gz / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
                emitGrassTuft(mainBufs[czIdx * grassGrid + cxIdx], gx, gz, terrainHeight(gx, gz), seed, isClose = false, heightBoost = 1.22f)
            }
        }

        for (ci in 0 until grassGrid * grassGrid) {
            grassChunks[ci] = if (mainBufs[ci].isNotEmpty()) uploadColoredMesh(mainBufs[ci]) else null
            grassCloseChunks[ci] = if (closeBufs[ci].isNotEmpty()) uploadColoredMesh(closeBufs[ci]) else null
            flowerChunks[ci] = if (flowerBufs[ci].isNotEmpty()) uploadColoredMesh(flowerBufs[ci]) else null
        }
    }

    private fun makeCyl(seg: Int, rb: Float, rt: Float, caps: Boolean, uRep: Float, centered: Boolean = false): GpuMesh {
        val v = FloatBuf(seg * 12 * 8)
        val ny = rb - rt
        val nl = hypot(1f, ny)
        val y0 = if (centered) -0.5f else 0f
        val y1 = if (centered) 0.5f else 1f
        fun push(x: Float, y: Float, z: Float, nx: Float, ny2: Float, nz: Float, u: Float, w: Float) {
            v.add8(x, y, z, nx, ny2, nz, u, w)
        }
        for (i in 0 until seg) {
            val a0 = i.toFloat() / seg * 6.2832f
            val a1 = (i + 1).toFloat() / seg * 6.2832f
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val u0 = i.toFloat() / seg * uRep
            val u1 = (i + 1).toFloat() / seg * uRep
            push(c1 * rb, y0, s1 * rb, c1 / nl, ny / nl, s1 / nl, u1, 0f)
            push(c0 * rb, y0, s0 * rb, c0 / nl, ny / nl, s0 / nl, u0, 0f)
            push(c0 * rt, y1, s0 * rt, c0 / nl, ny / nl, s0 / nl, u0, 1f)
            push(c1 * rb, y0, s1 * rb, c1 / nl, ny / nl, s1 / nl, u1, 0f)
            push(c0 * rt, y1, s0 * rt, c0 / nl, ny / nl, s0 / nl, u0, 1f)
            push(c1 * rt, y1, s1 * rt, c1 / nl, ny / nl, s1 / nl, u1, 1f)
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
        return uploadMesh(v)
    }

    /**
     * Builds a reusable horizontal cylinder mesh centered at the origin along the local Z axis
     * so vehicle tires, alloy rims, and round lamps render genuinely rounded without axis pre-rotation.
     */
    private fun makeWheelMesh(seg: Int, radius: Float, width: Float, uRep: Float = 1f): GpuMesh {
        val v = FloatBuf(seg * 12 * 8)
        val hz = width * 0.5f
        fun push(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, w: Float) {
            v.add8(x, y, z, nx, ny, nz, u, w)
        }
        for (i in 0 until seg) {
            val a0 = i.toFloat() / seg * 6.2831855f
            val a1 = (i + 1).toFloat() / seg * 6.2831855f
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val u0 = i.toFloat() / seg * uRep
            val u1 = (i + 1).toFloat() / seg * uRep
            val x0 = c0 * radius; val y0 = s0 * radius
            val x1 = c1 * radius; val y1 = s1 * radius
            // Curved tire tread band (outward winding around local Z)
            push(x0, y0, hz, c0, s0, 0f, u0, 1f)
            push(x0, y0, -hz, c0, s0, 0f, u0, 0f)
            push(x1, y1, -hz, c1, s1, 0f, u1, 0f)
            push(x0, y0, hz, c0, s0, 0f, u0, 1f)
            push(x1, y1, -hz, c1, s1, 0f, u1, 0f)
            push(x1, y1, hz, c1, s1, 0f, u1, 1f)
            // +Z sidewall cap
            push(0f, 0f, hz, 0f, 0f, 1f, 0.5f, 0.5f)
            push(x0, y0, hz, 0f, 0f, 1f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f)
            push(x1, y1, hz, 0f, 0f, 1f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f)
            // -Z sidewall cap
            push(0f, 0f, -hz, 0f, 0f, -1f, 0.5f, 0.5f)
            push(x1, y1, -hz, 0f, 0f, -1f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f)
            push(x0, y0, -hz, 0f, 0f, -1f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f)
        }
        return uploadMesh(v)
    }

    private fun pushVert(
        out: FloatBuf,
        px: Float, py: Float, pz: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
    ) {
        out.add8(px, py, pz, nx, ny, nz, u, v)
    }

    /**
     * Generates a procedurally beveled cuboid spanning [-0.5, 0.5]^3 with mitered bevel normals
     * so specular highlights catch every edge cleanly instead of hard 90-degree box seams.
     */
    private fun makeChamferBoxMesh(bevel: Float = 0.16f): GpuMesh {
        val v = FloatBuf(6 * 9 * 6 * 8)
        val d = (1f - bevel).coerceIn(0.4f, 0.96f)
        val stops = floatArrayOf(-1f, -d, d, 1f)

        fun evalPoint(x: Float, y: Float, z: Float, pOut: FloatArray, nOut: FloatArray, fx: Float, fy: Float, fz: Float) {
            val ix = x.coerceIn(-d, d)
            val iy = y.coerceIn(-d, d)
            val iz = z.coerceIn(-d, d)
            val dx = x - ix
            val dy = y - iy
            val dz = z - iz
            val len = sqrt(dx * dx + dy * dy + dz * dz)
            if (len > 0.0001f) {
                val nx = dx / len; val ny = dy / len; val nz = dz / len
                pOut[0] = (ix + nx * bevel) * 0.5f
                pOut[1] = (iy + ny * bevel) * 0.5f
                pOut[2] = (iz + nz * bevel) * 0.5f
                nOut[0] = nx; nOut[1] = ny; nOut[2] = nz
            } else {
                pOut[0] = x * 0.5f; pOut[1] = y * 0.5f; pOut[2] = z * 0.5f
                nOut[0] = fx; nOut[1] = fy; nOut[2] = fz
            }
        }

        val p00 = FloatArray(3); val n00 = FloatArray(3)
        val p10 = FloatArray(3); val n10 = FloatArray(3)
        val p01 = FloatArray(3); val n01 = FloatArray(3)
        val p11 = FloatArray(3); val n11 = FloatArray(3)

        fun emitFace(
            fx: Float, fy: Float, fz: Float,
            mapPt: (Float, Float, FloatArray, FloatArray) -> Unit,
        ) {
            for (iu in 0 until 3) {
                val u0 = stops[iu]; val u1 = stops[iu + 1]
                val tu0 = (u0 + 1f) * 0.5f; val tu1 = (u1 + 1f) * 0.5f
                for (iv in 0 until 3) {
                    val v0 = stops[iv]; val v1 = stops[iv + 1]
                    val tv0 = (v0 + 1f) * 0.5f; val tv1 = (v1 + 1f) * 0.5f
                    mapPt(u0, v0, p00, n00)
                    mapPt(u1, v0, p10, n10)
                    mapPt(u0, v1, p01, n01)
                    mapPt(u1, v1, p11, n11)
                    // CCW outward winding
                    pushVert(v, p00[0], p00[1], p00[2], n00[0], n00[1], n00[2], tu0, tv0)
                    pushVert(v, p10[0], p10[1], p10[2], n10[0], n10[1], n10[2], tu1, tv0)
                    pushVert(v, p11[0], p11[1], p11[2], n11[0], n11[1], n11[2], tu1, tv1)
                    pushVert(v, p00[0], p00[1], p00[2], n00[0], n00[1], n00[2], tu0, tv0)
                    pushVert(v, p11[0], p11[1], p11[2], n11[0], n11[1], n11[2], tu1, tv1)
                    pushVert(v, p01[0], p01[1], p01[2], n01[0], n01[1], n01[2], tu0, tv1)
                }
            }
        }

        emitFace(0f, 0f, 1f) { u, w, p, n -> evalPoint(u, w, 1f, p, n, 0f, 0f, 1f) }
        emitFace(0f, 0f, -1f) { u, w, p, n -> evalPoint(-u, w, -1f, p, n, 0f, 0f, -1f) }
        emitFace(1f, 0f, 0f) { u, w, p, n -> evalPoint(1f, w, -u, p, n, 1f, 0f, 0f) }
        emitFace(-1f, 0f, 0f) { u, w, p, n -> evalPoint(-1f, w, u, p, n, -1f, 0f, 0f) }
        emitFace(0f, 1f, 0f) { u, w, p, n -> evalPoint(u, 1f, -w, p, n, 0f, 1f, 0f) }
        emitFace(0f, -1f, 0f) { u, w, p, n -> evalPoint(u, -1f, w, p, n, 0f, -1f, 0f) }
        return uploadMesh(v)
    }

    /**
     * Subdivided UV sphere centered at origin with radius 0.5 (fits [-0.5, 0.5]^3).
     */
    private fun makeSphereMesh(rings: Int, slices: Int): GpuMesh {
        val v = FloatBuf(rings * slices * 6 * 8)
        for (ri in 0 until rings) {
            val phi0 = -1.5707964f + (ri.toFloat() / rings) * 3.1415927f
            val phi1 = -1.5707964f + ((ri + 1).toFloat() / rings) * 3.1415927f
            val cp0 = cos(phi0); val sp0 = sin(phi0)
            val cp1 = cos(phi1); val sp1 = sin(phi1)
            val v0 = ri.toFloat() / rings
            val v1 = (ri + 1).toFloat() / rings
            for (si in 0 until slices) {
                val t0 = (si.toFloat() / slices) * 6.2831855f
                val t1 = ((si + 1).toFloat() / slices) * 6.2831855f
                val u0 = si.toFloat() / slices
                val u1 = (si + 1).toFloat() / slices
                val ct0 = cos(t0); val st0 = sin(t0)
                val ct1 = cos(t1); val st1 = sin(t1)

                val nx00 = cp0 * ct0; val ny00 = sp0; val nz00 = cp0 * st0
                val nx01 = cp0 * ct1; val ny01 = sp0; val nz01 = cp0 * st1
                val nx10 = cp1 * ct0; val ny10 = sp1; val nz10 = cp1 * st0
                val nx11 = cp1 * ct1; val ny11 = sp1; val nz11 = cp1 * st1

                pushVert(v, nx00 * 0.5f, ny00 * 0.5f, nz00 * 0.5f, nx00, ny00, nz00, u0, v0)
                pushVert(v, nx10 * 0.5f, ny10 * 0.5f, nz10 * 0.5f, nx10, ny10, nz10, u0, v1)
                pushVert(v, nx11 * 0.5f, ny11 * 0.5f, nz11 * 0.5f, nx11, ny11, nz11, u1, v1)
                pushVert(v, nx00 * 0.5f, ny00 * 0.5f, nz00 * 0.5f, nx00, ny00, nz00, u0, v0)
                pushVert(v, nx11 * 0.5f, ny11 * 0.5f, nz11 * 0.5f, nx11, ny11, nz11, u1, v1)
                pushVert(v, nx01 * 0.5f, ny01 * 0.5f, nz01 * 0.5f, nx01, ny01, nz01, u1, v0)
            }
        }
        return uploadMesh(v)
    }

    /**
     * Smooth contoured tactical dome spanning [-0.5, 0.5] in X/Z/Y with capped underside,
     * ideal for ballistic helmets, knee shells, and shoulder armor.
     */
    private fun makeDomeMesh(rings: Int, slices: Int): GpuMesh {
        val v = FloatBuf((rings + 1) * slices * 6 * 8)
        for (ri in 0 until rings) {
            val phi0 = (ri.toFloat() / rings) * 1.5707964f
            val phi1 = ((ri + 1).toFloat() / rings) * 1.5707964f
            val cp0 = cos(phi0); val sp0 = sin(phi0)
            val cp1 = cos(phi1); val sp1 = sin(phi1)
            val y0 = -0.5f + sp0
            val y1 = -0.5f + sp1
            val v0 = ri.toFloat() / rings
            val v1 = (ri + 1).toFloat() / rings
            for (si in 0 until slices) {
                val t0 = (si.toFloat() / slices) * 6.2831855f
                val t1 = ((si + 1).toFloat() / slices) * 6.2831855f
                val u0 = si.toFloat() / slices
                val u1 = (si + 1).toFloat() / slices
                val ct0 = cos(t0); val st0 = sin(t0)
                val ct1 = cos(t1); val st1 = sin(t1)

                val nx00 = cp0 * ct0; val ny00 = sp0; val nz00 = cp0 * st0
                val nx01 = cp0 * ct1; val ny01 = sp0; val nz01 = cp0 * st1
                val nx10 = cp1 * ct0; val ny10 = sp1; val nz10 = cp1 * st0
                val nx11 = cp1 * ct1; val ny11 = sp1; val nz11 = cp1 * st1

                pushVert(v, nx00 * 0.5f, y0, nz00 * 0.5f, nx00, ny00, nz00, u0, v0)
                pushVert(v, nx10 * 0.5f, y1, nz10 * 0.5f, nx10, ny10, nz10, u0, v1)
                pushVert(v, nx11 * 0.5f, y1, nz11 * 0.5f, nx11, ny11, nz11, u1, v1)
                pushVert(v, nx00 * 0.5f, y0, nz00 * 0.5f, nx00, ny00, nz00, u0, v0)
                pushVert(v, nx11 * 0.5f, y1, nz11 * 0.5f, nx11, ny11, nz11, u1, v1)
                pushVert(v, nx01 * 0.5f, y0, nz01 * 0.5f, nx01, ny01, nz01, u1, v0)

                if (ri == 0) {
                    pushVert(v, 0f, -0.5f, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
                    pushVert(v, ct0 * 0.5f, -0.5f, st0 * 0.5f, 0f, -1f, 0f, 0.5f + ct0 * 0.5f, 0.5f + st0 * 0.5f)
                    pushVert(v, ct1 * 0.5f, -0.5f, st1 * 0.5f, 0f, -1f, 0f, 0.5f + ct1 * 0.5f, 0.5f + st1 * 0.5f)
                }
            }
        }
        return uploadMesh(v)
    }

    /**
     * Vertical capsule fitting [-0.5, 0.5] in X/Z/Y for phalanges, barrels, grenades, bedrolls, and tracers.
     */
    private fun makeCapsuleMesh(hemiRings: Int, slices: Int): GpuMesh {
        val v = FloatBuf((hemiRings * 2 + 1) * slices * 6 * 8)
        val totalRings = hemiRings * 2 + 1
        val ringY = FloatArray(totalRings + 1)
        val ringR = FloatArray(totalRings + 1)
        val ringNy = FloatArray(totalRings + 1)
        val ringNr = FloatArray(totalRings + 1)

        for (i in 0..hemiRings) {
            val phi = -1.5707964f + (i.toFloat() / hemiRings) * 1.5707964f
            val cp = cos(phi); val sp = sin(phi)
            ringY[i] = -0.25f + 0.25f * sp
            ringR[i] = 0.5f * cp
            ringNy[i] = sp
            ringNr[i] = cp
        }
        for (i in 0..hemiRings) {
            val phi = (i.toFloat() / hemiRings) * 1.5707964f
            val cp = cos(phi); val sp = sin(phi)
            val idx = hemiRings + 1 + i
            ringY[idx] = 0.25f + 0.25f * sp
            ringR[idx] = 0.5f * cp
            ringNy[idx] = sp
            ringNr[idx] = cp
        }

        for (ri in 0 until totalRings) {
            val y0 = ringY[ri]; val y1 = ringY[ri + 1]
            val r0 = ringR[ri]; val r1 = ringR[ri + 1]
            val ny0 = ringNy[ri]; val ny1 = ringNy[ri + 1]
            val nr0 = ringNr[ri]; val nr1 = ringNr[ri + 1]
            val v0 = ri.toFloat() / totalRings
            val v1 = (ri + 1).toFloat() / totalRings
            for (si in 0 until slices) {
                val t0 = (si.toFloat() / slices) * 6.2831855f
                val t1 = ((si + 1).toFloat() / slices) * 6.2831855f
                val u0 = si.toFloat() / slices
                val u1 = (si + 1).toFloat() / slices
                val ct0 = cos(t0); val st0 = sin(t0)
                val ct1 = cos(t1); val st1 = sin(t1)

                pushVert(v, ct0 * r0, y0, st0 * r0, ct0 * nr0, ny0, st0 * nr0, u0, v0)
                pushVert(v, ct0 * r1, y1, st0 * r1, ct0 * nr1, ny1, st0 * nr1, u0, v1)
                pushVert(v, ct1 * r1, y1, st1 * r1, ct1 * nr1, ny1, st1 * nr1, u1, v1)
                pushVert(v, ct0 * r0, y0, st0 * r0, ct0 * nr0, ny0, st0 * nr0, u0, v0)
                pushVert(v, ct1 * r1, y1, st1 * r1, ct1 * nr1, ny1, st1 * nr1, u1, v1)
                pushVert(v, ct1 * r0, y0, st1 * r0, ct1 * nr0, ny0, st1 * nr0, u1, v0)
            }
        }
        return uploadMesh(v)
    }

    /**
     * Generates a subdivided unit icosphere triangle vertex list (9 floats per tri = 3 vec3 points),
     * guaranteed outward CCW winding.
     */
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
        // Guarantee strict outward CCW winding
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

    /**
     * Multi-puff cumulus cloud cluster fitting roughly [-0.5, 0.5]^3.
     */
    private fun makeCloudMesh(): GpuMesh {
        val tris = buildIcosphereTris(subdiv = 1)
        val puffs = arrayOf(
            floatArrayOf(0.00f, 0.10f, 0.00f, 0.34f, 0.38f, 0.34f),
            floatArrayOf(-0.24f, -0.04f, 0.08f, 0.28f, 0.26f, 0.28f),
            floatArrayOf(0.25f, -0.02f, -0.06f, 0.27f, 0.28f, 0.27f),
            floatArrayOf(0.06f, -0.05f, 0.22f, 0.24f, 0.24f, 0.25f),
            floatArrayOf(-0.10f, 0.00f, -0.22f, 0.23f, 0.24f, 0.24f),
        )
        val v = FloatBuf(puffs.size * tris.size * 3 * 8)
        for (pf in puffs) {
            val ox = pf[0]; val oy = pf[1]; val oz = pf[2]
            val rx = pf[3]; val ry = pf[4]; val rz = pf[5]
            for (tri in tris) {
                for (vi in 0 until 3) {
                    val dx = tri[vi * 3]; val dy = tri[vi * 3 + 1]; val dz = tri[vi * 3 + 2]
                    val flatY = if (dy < 0f) dy * 0.45f else dy
                    val px = ox + dx * rx
                    val py = oy + flatY * ry
                    val pz = oz + dz * rz
                    pushVert(v, px, py, pz, dx, (dy + 0.25f).coerceAtLeast(0.05f), dz, dx * 0.5f + 0.5f, dz * 0.5f + 0.5f)
                }
            }
        }
        return uploadMesh(v)
    }

    /**
     * Ribbed hemispherical supply-drop parachute canopy dome with scalloped gores & rigging cords
     * spanning y in [0, 1], radius 1.0 (anchor point at crate top y=0).
     */
    private fun makeParachuteMesh(): GpuMesh {
        val rings = 6
        val slices = 16
        val v = FloatBuf(rings * slices * 6 * 8 + 8 * 3 * 8)
        for (ri in 0 until rings) {
            val phi0 = (ri.toFloat() / rings) * 1.5707964f
            val phi1 = ((ri + 1).toFloat() / rings) * 1.5707964f
            val cp0 = cos(phi0); val sp0 = sin(phi0)
            val cp1 = cos(phi1); val sp1 = sin(phi1)
            val y0 = 0.56f + sp0 * 0.44f
            val y1 = 0.56f + sp1 * 0.44f
            val v0 = ri.toFloat() / rings
            val v1 = (ri + 1).toFloat() / rings
            for (si in 0 until slices) {
                val t0 = (si.toFloat() / slices) * 6.2831855f
                val t1 = ((si + 1).toFloat() / slices) * 6.2831855f
                val gore0 = 0.94f + 0.08f * abs(sin(t0 * 4f))
                val gore1 = 0.94f + 0.08f * abs(sin(t1 * 4f))
                val u0 = si.toFloat() / slices
                val u1 = (si + 1).toFloat() / slices
                val ct0 = cos(t0); val st0 = sin(t0)
                val ct1 = cos(t1); val st1 = sin(t1)

                pushVert(v, cp0 * gore0 * ct0, y0, cp0 * gore0 * st0, cp0 * ct0, sp0, cp0 * st0, u0, v0)
                pushVert(v, cp1 * gore0 * ct0, y1, cp1 * gore0 * st0, cp1 * ct0, sp1, cp1 * st0, u0, v1)
                pushVert(v, cp1 * gore1 * ct1, y1, cp1 * gore1 * st1, cp1 * ct1, sp1, cp1 * st1, u1, v1)
                pushVert(v, cp0 * gore0 * ct0, y0, cp0 * gore0 * st0, cp0 * ct0, sp0, cp0 * st0, u0, v0)
                pushVert(v, cp1 * gore1 * ct1, y1, cp1 * gore1 * st1, cp1 * ct1, sp1, cp1 * st1, u1, v1)
                pushVert(v, cp0 * gore1 * ct1, y0, cp0 * gore1 * st1, cp0 * ct1, sp0, cp0 * st1, u1, v0)
            }
        }
        // 8 rigging suspension cords from canopy rim down to crate top (0, 0, 0)
        for (i in 0 until 8) {
            val ang = (i.toFloat() / 8f) * 6.2831855f
            val ca = cos(ang); val sa = sin(ang)
            val rx = -sa * 0.025f; val rz = ca * 0.025f
            pushVert(v, ca * 0.96f - rx, 0.56f, sa * 0.96f - rz, ca, 0.3f, sa, 0f, 1f)
            pushVert(v, ca * 0.96f + rx, 0.56f, sa * 0.96f + rz, ca, 0.3f, sa, 1f, 1f)
            pushVert(v, ca * 0.24f, 0.0f, sa * 0.24f, ca, 0.3f, sa, 0.5f, 0f)
        }
        return uploadMesh(v)
    }

    /**
     * Subdivided nonlinear ocean mesh centered around the island so shoreline waves
     * have high vertex density for Gerstner swells while extending cleanly to the horizon.
     */
    private fun makeOceanMesh(seg: Int): GpuMesh {
        val mid = GameConst.HALF_MAP
        val halfSpan = 20000f
        fun stretch(t: Float): Float {
            val u = t * 2f - 1f
            val sign = if (u < 0f) -1f else 1f
            return mid + sign * (abs(u) * 0.42f + u * u * 0.58f) * halfSpan
        }
        val coords = FloatArray(seg + 1) { stretch(it.toFloat() / seg) }
        val data = FloatArray(seg * seg * 6 * 8)
        var ptr = 0
        fun put(ix: Int, iz: Int) {
            val wx = coords[ix]
            val wz = coords[iz]
            data[ptr++] = wx
            data[ptr++] = 0f
            data[ptr++] = wz
            data[ptr++] = 0f
            data[ptr++] = 1f
            data[ptr++] = 0f
            data[ptr++] = wx * 0.002f
            data[ptr++] = wz * 0.002f
        }
        for (iz in 0 until seg) {
            for (ix in 0 until seg) {
                put(ix, iz)
                put(ix, iz + 1)
                put(ix + 1, iz)
                put(ix, iz + 1)
                put(ix + 1, iz + 1)
                put(ix + 1, iz)
            }
        }
        return uploadMesh(data)
    }

    private fun makeSky(): GpuMesh {
        val v = FloatBuf(10 * 20 * 6 * 8)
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
                    v.add8(pt[0], pt[1], pt[2], 0f, 1f, 0f, 0f, 0f)
                }
            }
        }
        return uploadMesh(v)
    }

    /**
     * Computes a compact 256x256 RGBA Global Illumination texture encoding:
     *   R = soft terrain + mountain directional sun visibility
     *   G = soft ground-level structure (houses/huts/towers/containers) & tree canopy sun visibility
     *   B = horizon-based Sky View Factor / Ambient Occlusion (valleys & tight alleys darken smoothly)
     *   A = normalized terrain height (for per-pixel contact AO & grass/earth ground-bounce GI)
     * Runs once on GL init or when a match rebuilds the world; zero per-frame CPU/GC cost.
     */
    private fun sampleCtrlChannel(wx: Float, wz: Float, ch: Int): Int {
        val bytes = terrainCtrlBytes ?: return 0
        val res = terrainCtrlRes
        val ix = ((wx / GameConst.MAP) * res).toInt().coerceIn(0, res - 1)
        val iz = ((wz / GameConst.MAP) * res).toInt().coerceIn(0, res - 1)
        return bytes[(iz * res + ix) * 4 + ch].toInt() and 0xFF
    }

    private fun drawTerrain(tex: ProceduralTextures, eye: FloatArray, worldT: Float, quality: GraphicsQuality) {
        GLES20.glUseProgram(terrainProg)
        if (tAP >= 0) GLES20.glEnableVertexAttribArray(tAP)
        if (tAN >= 0) GLES20.glEnableVertexAttribArray(tAN)
        GLES20.glUniformMatrix4fv(tUVp, 1, false, vpMat, 0)
        GLES20.glUniform3f(tUVsEye, eye[0], eye[1], eye[2])
        GLES20.glUniform1f(tUMapSize, GameConst.MAP)
        GLES20.glUniform3f(tUSun, sunX, sunY, sunZ)
        GLES20.glUniform1f(tUTime, worldT)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex.terrainGrass)
        GLES20.glUniform1i(tUTexGrass, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, giTexId)
        GLES20.glUniform1i(tUGiTex, 1)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex.terrainDirt)
        GLES20.glUniform1i(tUTexDirt, 2)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex.terrainRock)
        GLES20.glUniform1i(tUTexRock, 3)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex.terrainNormRough)
        GLES20.glUniform1i(tUTexNormRough, 4)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE5)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, terrainCtrlTexId)
        GLES20.glUniform1i(tUTexCtrl, 5)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE6)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadows.activeNearTex())
        if (tUShadowNear >= 0) GLES20.glUniform1i(tUShadowNear, 6)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE7)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadows.activeFarTex())
        if (tUShadowFar >= 0) GLES20.glUniform1i(tUShadowFar, 7)
        if (tUNearVp >= 0) GLES20.glUniformMatrix4fv(tUNearVp, 1, false, shadows.nearVp, 0)
        if (tUFarVp >= 0) GLES20.glUniformMatrix4fv(tUFarVp, 1, false, shadows.farVp, 0)
        if (tUShadowActive >= 0) GLES20.glUniform2f(tUShadowActive, shadows.nearActive, shadows.farActive)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)

        val ex = eye[0]; val ez = eye[2]
        val lod0Dist2 = when (quality) {
            GraphicsQuality.LOW -> 2600f * 2600f
            GraphicsQuality.MEDIUM -> 4600f * 4600f
            GraphicsQuality.HIGH -> 7800f * 7800f
        }
        var boundIbo = -1
        for (chunk in chunkedTerrain.chunks) {
            val dx = chunk.cx - ex
            val dz = chunk.cz - ez
            val pad = chunk.halfSpan * 1.48f + 220f
            val d2 = dx * dx + dz * dz
            if (d2 > pad * pad && dx * lastCamFx + dz * lastCamFz < -pad) continue

            val ibo = if (d2 <= lod0Dist2) chunkedTerrain.iboLod0 else chunkedTerrain.iboLod1
            val idxCount = if (d2 <= lod0Dist2) chunkedTerrain.indexCountLod0 else chunkedTerrain.indexCountLod1
            if (boundIbo != ibo) {
                boundIbo = ibo
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
            }
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, chunk.vbo)
            if (tAP >= 0) GLES20.glVertexAttribPointer(tAP, 3, GLES20.GL_FLOAT, false, 32, 0)
            if (tAN >= 0) GLES20.glVertexAttribPointer(tAN, 3, GLES20.GL_FLOAT, false, 32, 12)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, idxCount, GLES20.GL_UNSIGNED_SHORT, 0)
        }
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        if (tAP >= 0 && tAP != aP) GLES20.glDisableVertexAttribArray(tAP)
        if (tAN >= 0 && tAN != aN) GLES20.glDisableVertexAttribArray(tAN)
    }

    private fun drawTerrainFallback(tex: ProceduralTextures, eye: FloatArray) {
        GLES20.glUniformMatrix4fv(uM, 1, false, identityMat4, 0)
        GLES20.glUniformMatrix3fv(uNMat, 1, false, identityMat3, 0)
        GLES20.glUniform3f(uCol, cGrass[0], cGrass[1], cGrass[2])
        GLES20.glUniform1f(uAlpha, 1f)
        GLES20.glUniform1f(uTexMix, 0.88f)
        GLES20.glUniform1f(uSpec, 0.14f)
        GLES20.glUniform1f(uMetal, 0f)
        GLES20.glUniform1f(uRough, 0.86f)
        GLES20.glUniform1f(uCoat, 0f)
        GLES20.glUniform3f(uMatFx, 0f, 0f, 0f)
        if (lastTex != tex.terrainGrass) {
            lastTex = tex.terrainGrass
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex.terrainGrass)
        }
        if (lastHasVCol != 0 && aVCol >= 0) {
            lastHasVCol = 0
            GLES20.glDisableVertexAttribArray(aVCol)
            GLES20.glVertexAttrib4f(aVCol, 1f, 1f, 1f, 1f)
        }
        val ex = eye[0]; val ez = eye[2]
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, chunkedTerrain.iboLod1)
        for (chunk in chunkedTerrain.chunks) {
            val dx = chunk.cx - ex; val dz = chunk.cz - ez
            val pad = chunk.halfSpan * 1.48f + 220f
            if (dx * dx + dz * dz > pad * pad && dx * lastCamFx + dz * lastCamFz < -pad) continue
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, chunk.vbo)
            if (aP >= 0) GLES20.glVertexAttribPointer(aP, 3, GLES20.GL_FLOAT, false, 32, 0)
            if (aN >= 0) GLES20.glVertexAttribPointer(aN, 3, GLES20.GL_FLOAT, false, 32, 12)
            if (aUV >= 0) GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, 32, 24)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, chunkedTerrain.indexCountLod1, GLES20.GL_UNSIGNED_SHORT, 0)
        }
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        lastVbo = -1
    }

    private fun drawRoad(tex: ProceduralTextures, eye: FloatArray) {
        GLES20.glUseProgram(roadProg)
        if (rAP >= 0) GLES20.glEnableVertexAttribArray(rAP)
        if (rAN >= 0) GLES20.glEnableVertexAttribArray(rAN)
        if (rAUV >= 0) GLES20.glEnableVertexAttribArray(rAUV)
        if (rAVCol >= 0) GLES20.glEnableVertexAttribArray(rAVCol)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, meshRoadAsphalt.vbo)
        if (rAP >= 0) GLES20.glVertexAttribPointer(rAP, 3, GLES20.GL_FLOAT, false, 48, 0)
        if (rAN >= 0) GLES20.glVertexAttribPointer(rAN, 3, GLES20.GL_FLOAT, false, 48, 12)
        if (rAUV >= 0) GLES20.glVertexAttribPointer(rAUV, 2, GLES20.GL_FLOAT, false, 48, 24)
        if (rAVCol >= 0) GLES20.glVertexAttribPointer(rAVCol, 4, GLES20.GL_FLOAT, false, 48, 32)

        GLES20.glUniformMatrix4fv(rUVp, 1, false, vpMat, 0)
        GLES20.glUniform3f(rUVsEye, eye[0], eye[1], eye[2])
        GLES20.glUniform1f(rUMapSize, GameConst.MAP)
        GLES20.glUniform3f(rUSun, sunX, sunY, sunZ)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex.asphalt)
        GLES20.glUniform1i(rUAsphalt, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex.roadNormRough)
        GLES20.glUniform1i(rUNorm, 1)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex.terrainDirt)
        GLES20.glUniform1i(rUDirt, 2)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, giTexId)
        GLES20.glUniform1i(rUGiTex, 3)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadows.activeNearTex())
        if (rUShadowNear >= 0) GLES20.glUniform1i(rUShadowNear, 4)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE5)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadows.activeFarTex())
        if (rUShadowFar >= 0) GLES20.glUniform1i(rUShadowFar, 5)
        if (rUNearVp >= 0) GLES20.glUniformMatrix4fv(rUNearVp, 1, false, shadows.nearVp, 0)
        if (rUFarVp >= 0) GLES20.glUniformMatrix4fv(rUFarVp, 1, false, shadows.farVp, 0)
        if (rUShadowActive >= 0) GLES20.glUniform2f(rUShadowActive, shadows.nearActive, shadows.farActive)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, meshRoadAsphalt.vertexCount)
        if (rAP >= 0 && rAP != aP) GLES20.glDisableVertexAttribArray(rAP)
        if (rAN >= 0 && rAN != aN) GLES20.glDisableVertexAttribArray(rAN)
        if (rAUV >= 0 && rAUV != aUV) GLES20.glDisableVertexAttribArray(rAUV)
        if (rAVCol >= 0 && rAVCol != aVCol) GLES20.glDisableVertexAttribArray(rAVCol)
    }

    /**
     * Scatters close-range chunked 3D pebbles/small stones and curled dry fallen leaves
     * driven by terrainHeight(x, z), tree positions, and the biome control map.
     */
    private fun makeGroundDetailChunks() {
        val map = GameConst.MAP
        val roadY = GameConst.ROAD_EW_Y
        val bikX = GameConst.ROAD_BIKRAMGANJ_X
        val gorX = GameConst.ROAD_GORARI_X
        val houses = engine.houses
        val huts = engine.huts
        val trees = engine.trees
        val nTmp = FloatArray(3)
        val pebBufs = Array(grassGrid * grassGrid) { FloatBuf(320 * 8) }
        val leafBufs = Array(grassGrid * grassGrid) { FloatBuf(240 * 8) }

        fun isBlocked(x: Float, z: Float): Boolean {
            val edgeDist = min(min(x, map - x), min(z, map - z))
            if (edgeDist < 260f) return true
            if (abs(z - roadY) < 76f || abs(x - bikX) < 76f || abs(x - gorX) < 62f) return true
            if (hypot(x - bikX, z - roadY) < 164f || hypot(x - gorX, z - roadY) < 122f) return true
            for (hi in houses.indices) {
                val h = houses[hi]
                if (x > h.x - 8f && x < h.x + h.w + 8f && z > h.y - 8f && z < h.y + h.h + 8f) return true
            }
            for (hi in huts.indices) {
                val hut = huts[hi]
                if (x > hut.x - 6f && x < hut.x + hut.w + 6f && z > hut.y - 6f && z < hut.y + hut.h + 6f) return true
            }
            return false
        }

        fun emitPebble(buf: FloatBuf, px: Float, pz: Float, py: Float, rad: Float, h: Float, yaw: Float) {
            val c0 = cos(yaw); val s0 = sin(yaw)
            val c1 = cos(yaw + 2.0944f); val s1 = sin(yaw + 2.0944f)
            val c2 = cos(yaw + 4.1888f); val s2 = sin(yaw + 4.1888f)
            val r0 = rad * 1.10f; val r1 = rad * 0.92f; val r2 = rad * 1.05f
            val yBot = py - 0.9f
            val yTop = py + h
            val x0 = px + c0 * r0; val z0 = pz + s0 * r0
            val x1 = px + c1 * r1; val z1 = pz + s1 * r1
            val x2 = px + c2 * r2; val z2 = pz + s2 * r2
            // 3-sided faceted rounded stone chip (outward CCW normals)
            buf.add8(x0, yBot, z0, c0 * 0.8f, 0.58f, s0 * 0.8f, 0f, 0f)
            buf.add8(x2, yBot, z2, c2 * 0.8f, 0.58f, s2 * 0.8f, 1f, 0f)
            buf.add8(px, yTop, pz, 0f, 1f, 0f, 0.5f, 1f)

            buf.add8(x1, yBot, z1, c1 * 0.8f, 0.58f, s1 * 0.8f, 0f, 0f)
            buf.add8(x0, yBot, z0, c0 * 0.8f, 0.58f, s0 * 0.8f, 1f, 0f)
            buf.add8(px, yTop, pz, 0f, 1f, 0f, 0.5f, 1f)

            buf.add8(x2, yBot, z2, c2 * 0.8f, 0.58f, s2 * 0.8f, 0f, 0f)
            buf.add8(x1, yBot, z1, c1 * 0.8f, 0.58f, s1 * 0.8f, 1f, 0f)
            buf.add8(px, yTop, pz, 0f, 1f, 0f, 0.5f, 1f)
        }

        fun emitLeaf(buf: FloatBuf, lx: Float, lz: Float, ly: Float, len: Float, wid: Float, yaw: Float, n: FloatArray) {
            val ca = cos(yaw); val sa = sin(yaw)
            val rx = -sa; val rz = ca
            val lift = ly + 0.9f
            val tipLift = ly + 1.55f
            val ax = lx - ca * len; val az = lz - sa * len
            val bx = lx + ca * len; val bz = lz + sa * len
            val cx = lx + rx * wid; val cz = lz + rz * wid
            val dx = lx - rx * wid; val dz = lz - rz * wid
            buf.add8(ax, tipLift, az, n[0], n[1], n[2], 0f, 0.5f)
            buf.add8(cx, lift, cz, n[0], n[1], n[2], 0.5f, 0f)
            buf.add8(bx, tipLift, bz, n[0], n[1], n[2], 1f, 0.5f)

            buf.add8(ax, tipLift, az, n[0], n[1], n[2], 0f, 0.5f)
            buf.add8(bx, tipLift, bz, n[0], n[1], n[2], 1f, 0.5f)
            buf.add8(dx, lift, dz, n[0], n[1], n[2], 0.5f, 1f)
        }

        // Biome-driven pebble and dry leaf scatter per chunk
        for (czIdx in 0 until grassGrid) {
            val zMin = czIdx * grassChunkSpan
            for (cxIdx in 0 until grassGrid) {
                val xMin = cxIdx * grassChunkSpan
                val ci = czIdx * grassGrid + cxIdx
                val pBuf = pebBufs[ci]
                val lBuf = leafBufs[ci]

                for (i in 0 until 42) {
                    val seed = (czIdx * 811 + cxIdx * 193) * 1024 + i * 29
                    val px = xMin + grassRand01(seed + 1) * grassChunkSpan
                    val pz = zMin + grassRand01(seed + 2) * grassChunkSpan
                    if (isBlocked(px, pz)) continue
                    val gy = terrainHeight(px, pz)
                    if (gy < 10f) continue
                    val gravel = sampleCtrlChannel(px, pz, 2)
                    val dirt = sampleCtrlChannel(px, pz, 1)
                    if (gravel < 75 && dirt < 110 && grassRand01(seed + 5) > 0.25f) continue
                    val rad = 3.2f + grassRand01(seed + 3) * 5.2f
                    val h = 1.6f + grassRand01(seed + 4) * 3.0f
                    emitPebble(pBuf, px, pz, gy, rad, h, grassRand01(seed + 6) * 6.2832f)
                }

                for (i in 0 until 26) {
                    val seed = (czIdx * 613 + cxIdx * 241) * 1024 + i * 31
                    val lx = xMin + grassRand01(seed + 1) * grassChunkSpan
                    val lz = zMin + grassRand01(seed + 2) * grassChunkSpan
                    if (isBlocked(lx, lz)) continue
                    val gy = terrainHeight(lx, lz)
                    if (gy < 14f) continue
                    val dry = sampleCtrlChannel(lx, lz, 0)
                    val puddle = sampleCtrlChannel(lx, lz, 3)
                    if (puddle > 110 || (dry < 85 && grassRand01(seed + 7) > 0.3f)) continue
                    terrainNormal(lx, lz, 36f, nTmp)
                    emitLeaf(lBuf, lx, lz, gy, 4.2f + grassRand01(seed + 3) * 3.0f, 2.4f + grassRand01(seed + 4) * 1.6f, grassRand01(seed + 5) * 6.2832f, nTmp)
                }
            }
        }

        // Extra fallen dry leaves clustered naturally beneath every tree canopy
        for (ti in trees.indices) {
            val tr = trees[ti]
            for (li in 0 until 5) {
                val seed = ti * 97 + li * 17
                val ang = grassRand01(seed + 1) * 6.2832f
                val dist = tr.r * (0.45f + grassRand01(seed + 2) * 1.85f)
                val lx = tr.x + cos(ang) * dist
                val lz = tr.y + sin(ang) * dist
                if (isBlocked(lx, lz)) continue
                val gy = terrainHeight(lx, lz)
                if (gy < 14f) continue
                val cxIdx = (lx / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
                val czIdx = (lz / grassChunkSpan).toInt().coerceIn(0, grassGrid - 1)
                terrainNormal(lx, lz, 36f, nTmp)
                emitLeaf(
                    leafBufs[czIdx * grassGrid + cxIdx],
                    lx, lz, gy,
                    3.8f + grassRand01(seed + 3) * 2.8f,
                    2.2f + grassRand01(seed + 4) * 1.6f,
                    grassRand01(seed + 5) * 6.2832f,
                    nTmp,
                )
            }
        }

        for (ci in 0 until grassGrid * grassGrid) {
            pebbleChunks[ci] = if (pebBufs[ci].isNotEmpty()) uploadMesh(pebBufs[ci]) else null
            leafChunks[ci] = if (leafBufs[ci].isNotEmpty()) uploadMesh(leafBufs[ci]) else null
        }
    }

    private fun computeGiSig(): Long {
        val t0 = engine.trees.firstOrNull()?.x?.toInt() ?: 0
        val t1 = engine.trees.lastOrNull()?.y?.toInt() ?: 0
        return (engine.houses.size.toLong() shl 48) xor
            (engine.huts.size.toLong() shl 36) xor
            (engine.containers.size.toLong() shl 24) xor
            ((t0 and 0xFFF).toLong() shl 12) xor
            (t1 and 0xFFF).toLong()
    }

    private fun rebuildGiTextureIfNeeded() {
        if (giTexId == 0) return
        val sig = computeGiSig()
        if (sig == lastGiSig) return
        lastGiSig = sig

        val res = 256
        val n = res * res
        val map = GameConst.MAP
        val invRes = map / res
        val hField = FloatArray(n)
        val shadowH = FloatArray(n)
        val occTop = FloatArray(n)
        val occAlpha = FloatArray(n)

        // 1. Sample base terrain elevation field
        for (iz in 0 until res) {
            val wz = (iz + 0.5f) * invRes
            val row = iz * res
            for (ix in 0 until res) {
                val wx = (ix + 0.5f) * invRes
                val h = terrainHeight(wx, wz)
                hField[row + ix] = h
                shadowH[row + ix] = h
            }
        }

        // 2. Include mountain cones in terrain shadow heightfield so outer hills get ridge shadows
        for (m in engine.mountains) {
            val x0 = ((m.x - m.rad) / invRes).toInt().coerceIn(0, res - 1)
            val x1 = ((m.x + m.rad) / invRes).toInt().coerceIn(0, res - 1)
            val z0 = ((m.y - m.rad) / invRes).toInt().coerceIn(0, res - 1)
            val z1 = ((m.y + m.rad) / invRes).toInt().coerceIn(0, res - 1)
            val invR = 1f / max(m.rad, 1f)
            for (iz in z0..z1) {
                val dz = (iz + 0.5f) * invRes - m.y
                val row = iz * res
                for (ix in x0..x1) {
                    val dx = (ix + 0.5f) * invRes - m.x
                    val d = hypot(dx, dz) * invR
                    if (d < 1f) {
                        val mh = -6f + (1f - d) * m.h
                        val idx = row + ix
                        if (mh > shadowH[idx]) shadowH[idx] = mh
                    }
                }
            }
        }

        fun stampRect(rx0: Float, rz0: Float, rx1: Float, rz1: Float, topY: Float, alpha: Float) {
            val x0 = (rx0 / invRes).toInt().coerceIn(0, res - 1)
            val x1 = (rx1 / invRes).toInt().coerceIn(0, res - 1)
            val z0 = (rz0 / invRes).toInt().coerceIn(0, res - 1)
            val z1 = (rz1 / invRes).toInt().coerceIn(0, res - 1)
            for (iz in z0..z1) {
                val row = iz * res
                for (ix in x0..x1) {
                    val idx = row + ix
                    if (topY > occTop[idx]) {
                        occTop[idx] = topY
                        occAlpha[idx] = alpha
                    }
                }
            }
        }

        // 3. Rasterize buildings, huts, watchtowers, containers & tree canopies into occluder grid
        val roofTopOff = GameConst.ROOF_HEIGHT + 16f
        for (h in engine.houses) {
            stampRect(h.x, h.y, h.x + h.w, h.y + h.h, h.baseY + roofTopOff, 1.0f)
        }
        for (hut in engine.huts) {
            stampRect(hut.x, hut.y, hut.x + hut.w, hut.y + hut.h, hut.baseY + hut.height + 10f, 1.0f)
        }
        for (t in engine.towers) {
            stampRect(t.x, t.y, t.x + t.w, t.y + t.h, t.baseY + t.height + 12f, 1.0f)
        }
        for (ct in engine.containers) {
            stampRect(ct.x - ct.w * 0.5f, ct.y - ct.h * 0.5f, ct.x + ct.w * 0.5f, ct.y + ct.h * 0.5f, ct.baseY + ct.height, 1.0f)
        }
        for (tr in engine.trees) {
            val rad = tr.r * (if (tr.pine) 1.05f else 1.15f)
            val topY = terrainHeight(tr.x, tr.y) + tr.r * (if (tr.pine) 3.7f else 2.6f)
            val x0 = ((tr.x - rad) / invRes).toInt().coerceIn(0, res - 1)
            val x1 = ((tr.x + rad) / invRes).toInt().coerceIn(0, res - 1)
            val z0 = ((tr.y - rad) / invRes).toInt().coerceIn(0, res - 1)
            val z1 = ((tr.y + rad) / invRes).toInt().coerceIn(0, res - 1)
            val r2 = rad * rad
            for (iz in z0..z1) {
                val dz = (iz + 0.5f) * invRes - tr.y
                val row = iz * res
                for (ix in x0..x1) {
                    val dx = (ix + 0.5f) * invRes - tr.x
                    if (dx * dx + dz * dz <= r2) {
                        val idx = row + ix
                        if (topY > occTop[idx]) {
                            occTop[idx] = topY
                            occAlpha[idx] = 0.58f
                        }
                    }
                }
            }
        }

        val sunLenXZ = hypot(sunX, sunZ).coerceAtLeast(0.001f)
        val sdX = sunX / sunLenXZ
        val sdZ = sunZ / sunLenXZ
        val sunSlope = sunY / sunLenXZ

        val terrSteps = floatArrayOf(
            70f, 140f, 220f, 310f, 415f, 535f, 675f, 835f,
            1020f, 1240f, 1500f, 1800f, 2150f, 2550f,
        )
        val occSteps = floatArrayOf(36f, 74f, 116f, 162f, 214f, 272f, 336f, 408f, 488f)
        val svfSteps = floatArrayOf(56f, 120f, 220f, 380f)
        val dirCos = FloatArray(8) { cos(it * 0.7853982f) }
        val dirSin = FloatArray(8) { sin(it * 0.7853982f) }

        val rRaw = FloatArray(n)
        val gRaw = FloatArray(n)
        val bRaw = FloatArray(n)
        val scaleToIdx = res / map

        for (iz in 0 until res) {
            val wz = (iz + 0.5f) * invRes
            val row = iz * res
            for (ix in 0 until res) {
                val idx = row + ix
                val baseH = hField[idx]
                if (baseH < 2f) {
                    rRaw[idx] = 1f
                    gRaw[idx] = 1f
                    bRaw[idx] = 1f
                    continue
                }
                val wx = (ix + 0.5f) * invRes

                // R: Soft terrain & mountain raymarched directional sun shadow
                var terrOcc = 0f
                for (si in terrSteps.indices) {
                    val dist = terrSteps[si]
                    val sx = ((wx + sdX * dist) * scaleToIdx).toInt()
                    val sz = ((wz + sdZ * dist) * scaleToIdx).toInt()
                    if (sx < 0 || sx >= res || sz < 0 || sz >= res) break
                    val rayY = baseH + 4f + dist * sunSlope
                    val diff = shadowH[sz * res + sx] - rayY
                    if (diff > 0f) {
                        val pen = (diff / (34f + dist * 0.030f)).coerceIn(0f, 1f)
                        if (pen > terrOcc) {
                            terrOcc = pen
                            if (terrOcc > 0.99f) break
                        }
                    }
                }
                // Keep baked ridge shadows soft & airy so distant fields never turn into dark pools
                rRaw[idx] = (1f - terrOcc * 0.62f).coerceIn(0.38f, 1f)

                // G: Soft ground-level building/hut/tower/container & dappled tree canopy shadow
                var structOcc = 0f
                for (si in occSteps.indices) {
                    val dist = occSteps[si]
                    val sx = ((wx + sdX * dist) * scaleToIdx).toInt()
                    val sz = ((wz + sdZ * dist) * scaleToIdx).toInt()
                    if (sx < 0 || sx >= res || sz < 0 || sz >= res) break
                    val sIdx = sz * res + sx
                    val top = occTop[sIdx]
                    if (top > 0f) {
                        val rayY = baseH + 22f + dist * sunSlope
                        val diff = top - rayY
                        if (diff > 0f) {
                            val pen = (diff / (22f + dist * 0.042f)).coerceIn(0f, 1f) * occAlpha[sIdx]
                            if (pen > structOcc) {
                                structOcc = pen
                                if (structOcc > 0.98f) break
                            }
                        }
                    }
                }
                gRaw[idx] = 1f - structOcc

                // B: 8-direction analytical Sky View Factor / Horizon Ambient Occlusion
                var svfSum = 0f
                for (di in 0 until 8) {
                    val dx = dirCos[di]
                    val dz = dirSin[di]
                    var maxSlope = 0f
                    for (si in svfSteps.indices) {
                        val dist = svfSteps[si]
                        val sx = ((wx + dx * dist) * scaleToIdx).toInt()
                        val sz = ((wz + dz * dist) * scaleToIdx).toInt()
                        if (sx < 0 || sx >= res || sz < 0 || sz >= res) break
                        val sIdx = sz * res + sx
                        val topY = max(shadowH[sIdx], occTop[sIdx])
                        val dh = topY - (baseH + 14f)
                        if (dh > 0f) {
                            val sl = dh / (dist + 24f)
                            if (sl > maxSlope) maxSlope = sl
                        }
                    }
                    svfSum += 1f / sqrt(1f + maxSlope * maxSlope)
                }
                bRaw[idx] = (svfSum * 0.125f).coerceIn(0.48f, 1f)
            }
        }

        // 4. Gentle 3x3 smoothing pass to soften alley/penumbra edges before bilinear GPU upload
        val pixels = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder())
        for (iz in 0 until res) {
            val zm = max(0, iz - 1) * res
            val z0 = iz * res
            val zp = min(res - 1, iz + 1) * res
            for (ix in 0 until res) {
                val xm = max(0, ix - 1)
                val xp = min(res - 1, ix + 1)
                val i00 = zm + xm; val i10 = zm + ix; val i20 = zm + xp
                val i01 = z0 + xm; val i11 = z0 + ix; val i21 = z0 + xp
                val i02 = zp + xm; val i12 = zp + ix; val i22 = zp + xp

                val rBlur = (rRaw[i11] * 4f + (rRaw[i10] + rRaw[i01] + rRaw[i21] + rRaw[i12]) * 2f +
                    rRaw[i00] + rRaw[i20] + rRaw[i02] + rRaw[i22]) * 0.0625f
                val gBlur = (gRaw[i11] * 4f + (gRaw[i10] + gRaw[i01] + gRaw[i21] + gRaw[i12]) * 2f +
                    gRaw[i00] + gRaw[i20] + gRaw[i02] + gRaw[i22]) * 0.0625f
                val bBlur = (bRaw[i11] * 4f + (bRaw[i10] + bRaw[i01] + bRaw[i21] + bRaw[i12]) * 2f +
                    bRaw[i00] + bRaw[i20] + bRaw[i02] + bRaw[i22]) * 0.0625f
                val hNorm = (hField[i11] / 500f).coerceIn(0f, 1f)

                pixels.put((rBlur.coerceIn(0f, 1f) * 255f).toInt().toByte())
                pixels.put((gBlur.coerceIn(0f, 1f) * 255f).toInt().toByte())
                pixels.put((bBlur.coerceIn(0f, 1f) * 255f).toInt().toByte())
                pixels.put((hNorm * 255f).toInt().toByte())
            }
        }
        pixels.position(0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, giTexId)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, res, res, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels,
        )

        // 5. Build island-wide biome control map (R=dry grass, G=dirt/mud, B=gravel/rock, A=puddles)
        if (terrainCtrlTexId != 0) {
            val ctrlBytes = ByteArray(n * 4)
            val ctrlBuf = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder())
            val roadY = GameConst.ROAD_EW_Y
            val bikX = GameConst.ROAD_BIKRAMGANJ_X
            val gorX = GameConst.ROAD_GORARI_X
            val twoEps = invRes * 2f
            fun smooth(e0: Float, e1: Float, v: Float): Float {
                val t = ((v - e0) / (e1 - e0)).coerceIn(0f, 1f)
                return t * t * (3f - 2f * t)
            }
            for (iz in 0 until res) {
                val wz = (iz + 0.5f) * invRes
                val zm = max(0, iz - 1) * res
                val z0 = iz * res
                val zp = min(res - 1, iz + 1) * res
                for (ix in 0 until res) {
                    val wx = (ix + 0.5f) * invRes
                    val xm = max(0, ix - 1)
                    val xp = min(res - 1, ix + 1)
                    val idx = z0 + ix
                    val h = hField[idx]

                    val dhx = (hField[z0 + xp] - hField[z0 + xm]) / twoEps
                    val dhz = (hField[zp + ix] - hField[zm + ix]) / twoEps
                    val slope = sqrt(dhx * dhx + dhz * dhz)

                    val dryN = PerlinNoise.fbm(wx * 0.00052f + 2.1f, wz * 0.00052f - 1.3f, octaves = 3)
                    val dirtN = PerlinNoise.fbm(wx * 0.00078f + 7.4f, wz * 0.00078f + 3.9f, octaves = 3)
                    val gravN = PerlinNoise.fbm(wx * 0.00095f - 4.2f, wz * 0.00095f + 8.6f, octaves = 3)
                    val pudN = PerlinNoise.fbm(wx * 0.00145f + 12.7f, wz * 0.00145f - 6.1f, octaves = 2)

                    val roadDist = min(min(abs(wz - roadY), abs(wx - bikX)), abs(wx - gorX))
                    val roadShoulder = 1f - smooth(68f, 158f, roadDist)

                    // Near-town & hut worn dirt yards (compact check from occTop already stamped above)
                    val nearStruct = if (occTop[idx] > 0f) 0.55f else 0f

                    val dryGrass = (smooth(-0.08f, 0.34f, dryN) * 0.85f + smooth(160f, 250f, h) * 0.32f)
                        .coerceIn(0f, 1f)
                    val dirt = (smooth(0.10f, 0.42f, dirtN) * 0.80f + roadShoulder * 0.78f + nearStruct * 0.45f)
                        .coerceIn(0f, 1f)
                    val gravel = (smooth(0.18f, 0.48f, gravN) * 0.72f + smooth(0.16f, 0.38f, slope) * 0.95f + roadShoulder * 0.34f)
                        .coerceIn(0f, 1f)

                    // Small puddles only in low, flat hollows near worn dirt (never sprawling across open fields)
                    val flatMask = 1f - smooth(0.045f, 0.105f, slope)
                    val valleyMask = 1f - smooth(95f, 185f, h)
                    val aboveSea = smooth(16f, 36f, h)
                    val puddle = (smooth(0.28f, 0.48f, pudN) * flatMask * aboveSea * valleyMask * smooth(0.25f, 0.65f, dirt))
                        .coerceIn(0f, 1f)

                    val rB = (dryGrass * 255f).toInt().toByte()
                    val gB = (dirt * 255f).toInt().toByte()
                    val bB = (gravel * 255f).toInt().toByte()
                    val aB = (puddle * 255f).toInt().toByte()
                    val bi = idx * 4
                    ctrlBytes[bi] = rB
                    ctrlBytes[bi + 1] = gB
                    ctrlBytes[bi + 2] = bB
                    ctrlBytes[bi + 3] = aB
                }
            }
            terrainCtrlRes = res
            terrainCtrlBytes = ctrlBytes
            ctrlBuf.put(ctrlBytes)
            ctrlBuf.position(0)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE5)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, terrainCtrlTexId)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, res, res, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, ctrlBuf,
            )
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    companion object {
        private const val TAG = "BattleGroundRenderer"

        private const val SKY_VS =
            "attribute vec3 p;uniform mat4 vp;varying vec3 vDir;" +
            "void main(){vDir=p;vec4 c=vp*vec4(p*100.,1.);gl_Position=c.xyww;}"

        private const val SKY_SIMPLE_VS =
            "attribute vec3 p;uniform mat4 vp;varying vec3 vDir;" +
            "void main(){vDir=p;vec4 c=vp*vec4(p*100.,1.);gl_Position=c.xyww;}"

        private const val SKY_SIMPLE_FS =
            "precision mediump float;varying vec3 vDir;uniform vec3 sun;" +
            "void main(){vec3 d=normalize(vDir);float h=clamp(d.y,0.0,1.0);" +
            "vec3 col=mix(vec3(0.72,0.85,0.96),vec3(0.16,0.46,0.88),smoothstep(0.0,0.62,h));" +
            "gl_FragColor=vec4(col,1.0);}"

        private const val SHADOW_GLSL =
            "uniform mat4 uNearVp,uFarVp;uniform vec2 uShadowActive;uniform sampler2D uShadowNear,uShadowFar;" +
            "float unpackD(vec4 c){return c.r+c.g*0.00392157;}" +
            "float sampleCsm(sampler2D s,vec3 wp,mat4 vp,float bias,float texel){" +
            "vec4 p=vp*vec4(wp,1.0);vec3 q=(p.xyz/max(p.w,0.0001))*0.5+0.5;" +
            "if(q.x<0.02||q.x>0.98||q.y<0.02||q.y>0.98||q.z<0.0||q.z>1.0)return -1.0;" +
            // Soft 9-tap tent-weighted PCF filter eliminates hard blocky shadow edges and acne
            "float t=texel*1.35;float rz=q.z-bias;float lit=0.0;" +
            "lit+=step(rz,unpackD(texture2D(s,q.xy)))*4.0;" +
            "lit+=step(rz,unpackD(texture2D(s,q.xy+vec2( t, 0.0))))*2.0;" +
            "lit+=step(rz,unpackD(texture2D(s,q.xy+vec2(-t, 0.0))))*2.0;" +
            "lit+=step(rz,unpackD(texture2D(s,q.xy+vec2( 0.0, t))))*2.0;" +
            "lit+=step(rz,unpackD(texture2D(s,q.xy+vec2( 0.0,-t))))*2.0;" +
            "lit+=step(rz,unpackD(texture2D(s,q.xy+vec2( t, t))));" +
            "lit+=step(rz,unpackD(texture2D(s,q.xy+vec2(-t, t))));" +
            "lit+=step(rz,unpackD(texture2D(s,q.xy+vec2( t,-t))));" +
            "lit+=step(rz,unpackD(texture2D(s,q.xy+vec2(-t,-t))));" +
            "float edge=smoothstep(0.03,0.20,min(min(q.x,1.0-q.x),min(q.y,1.0-q.y)));" +
            "return mix(1.0,lit*0.0625,edge);}" +
            "float calcCsmShadow(vec3 wp,vec3 wn,float ndl,float camDist){" +
            "float fadeMax=uShadowActive.y>0.5?1180.0:680.0;" +
            "float fadeStart=uShadowActive.y>0.5?820.0:420.0;" +
            "float distFade=1.0-smoothstep(fadeStart,fadeMax,camDist);" +
            "if(distFade<=0.005)return 1.0;" +
            "float cNdl=clamp(ndl,0.0,1.0);" +
            "float nBias=mix(9.5,2.4,cNdl);" +
            "float dBias=mix(0.0115,0.0042,cNdl);" +
            "vec3 bwp=wp+wn*nBias;" +
            "float sh=1.0;bool got=false;" +
            "if(uShadowActive.x>0.5){float ns=sampleCsm(uShadowNear,bwp,uNearVp,dBias,0.00195);if(ns>=0.0){sh=ns;got=true;}}" +
            "if(!got&&uShadowActive.y>0.5){vec3 fwp=wp+wn*(nBias*1.6);float fs=sampleCsm(uShadowFar,fwp,uFarVp,dBias*1.55,0.00195);if(fs>=0.0){sh=fs;}}" +
            "return mix(1.0,sh,distFade);}"

        private const val GRADE_GLSL =
            "vec3 cineGrade(vec3 c){" +
            "vec3 x=clamp(c,0.0,12.0);" +
            "x=(x*(2.51*x+0.03))/(x*(2.43*x+0.59)+0.14);" +
            "float lum=dot(x,vec3(0.299,0.587,0.114));" +
            // Neutral, slightly warm dark shadow tone (never blue) + warm sunlit highlights
            "vec3 graded=mix(x*vec3(1.02,1.00,0.96),x*vec3(1.04,1.01,0.95),smoothstep(0.18,0.78,lum));" +
            "graded=mix(vec3(lum),graded,1.06);" +
            "return clamp(graded,0.0,1.0);}"

        internal const val SKY_FS =
            "precision mediump float;varying vec3 vDir;uniform vec3 sun;uniform float uTime;" +
            GRADE_GLSL +
            "float sh21(vec2 p){p=fract(p*vec2(127.1,311.7));p+=dot(p,p+34.23);return fract(p.x*p.y);}" +
            "float sNoise(vec2 p){vec2 i=floor(p);vec2 f=fract(p);f=f*f*(3.0-2.0*f);" +
            "float a=sh21(i),b=sh21(i+vec2(1.0,0.0)),c=sh21(i+vec2(0.0,1.0)),d=sh21(i+vec2(1.0,1.0));" +
            "return mix(mix(a,b,f.x),mix(c,d,f.x),f.y);}" +
            "float cFbm(vec2 p){float v=0.0;float a=0.52;" +
            "v+=sNoise(p)*a;p=p*2.07+vec2(1.7,3.1);a*=0.5;" +
            "v+=sNoise(p)*a;p=p*2.13+vec2(4.2,1.9);a*=0.5;" +
            "v+=sNoise(p)*a;return v;}" +
            "vec3 atmosScatter(vec3 d,vec3 L){" +
            "float h=clamp(d.y,0.0,1.0);float mu=clamp(dot(d,L),-0.99,0.99);" +
            "float pR=0.75*(1.0+mu*mu);float g=0.76;float g2=g*g;" +
            "float denom=max(1.0+g2-2.0*g*mu,0.03);" +
            "float pM=(1.0-g2)/(12.566*denom*sqrt(denom));" +
            "float optHor=exp(-h*3.6);" +
            "vec3 rayleigh=vec3(0.24,0.56,0.96)*pR*(0.30*optHor+0.16);" +
            "float sunCone=smoothstep(0.20,0.95,mu*0.5+0.5);" +
            "vec3 mie=vec3(1.00,0.96,0.86)*(pM*0.20*(0.28+0.72*optHor)*sunCone);" +
            "vec3 hor=mix(vec3(0.76,0.87,0.95),vec3(0.92,0.93,0.88),sunCone*sunCone*0.34*optHor);" +
            "vec3 midSky=vec3(0.38,0.68,0.95);" +
            "vec3 zen=vec3(0.14,0.42,0.84);" +
            "vec3 grad=mix(hor,midSky,smoothstep(0.0,0.28,h));" +
            "grad=mix(grad,zen,smoothstep(0.22,0.82,h));" +
            "return grad+rayleigh*(0.38+0.25*h)+mie;}" +
            "void main(){vec3 d=normalize(vDir);vec3 L=normalize(sun);" +
            "vec3 sky=atmosScatter(d,L);" +
            // Soft warm sun disc & atmospheric corona strictly above horizon (never on ground)
            "float sunDot=max(dot(d,L),0.0);" +
            "float upperSky=smoothstep(0.03,0.14,d.y);" +
            "float sunDisc=smoothstep(0.9984,0.9995,sunDot)*upperSky;" +
            "float sunHalo=pow(sunDot,12.0)*0.36*upperSky;" +
            "float sunCorona=pow(sunDot,96.0)*0.60*upperSky;" +
            "sky+=vec3(1.0,0.95,0.82)*(sunDisc*2.4+sunCorona+sunHalo);" +
            // High wispy cirrus + moving lower cumulus cloud deck fading smoothly above horizon haze
            "float cloudHorizonFade=smoothstep(0.045,0.22,d.y);" +
            "if(cloudHorizonFade>0.005){" +
            "vec2 cuv=d.xz/(max(d.y,0.02)+0.16);" +
            "float cirrus=smoothstep(0.56,0.86,cFbm(cuv*vec2(1.9,0.72)+vec2(uTime*0.004,uTime*0.002)));" +
            "sky=mix(sky,mix(vec3(0.88,0.93,0.98),vec3(1.0,0.96,0.88),sunDot*0.55),cirrus*0.28*cloudHorizonFade);" +
            "float c1=cFbm(cuv*1.25+vec2(uTime*0.012,uTime*0.006));" +
            "float c2=cFbm(cuv*2.65+vec2(-uTime*0.009,uTime*0.011));" +
            "float dens=smoothstep(0.47,0.78,c1*0.72+c2*0.28)*cloudHorizonFade;" +
            "float litC=clamp((cFbm(cuv*1.25+L.xz*0.18+vec2(uTime*0.012,uTime*0.006))-c1)*2.6+0.55,0.0,1.0);" +
            "vec3 cloudDark=vec3(0.68,0.75,0.84);" +
            "vec3 cloudBright=mix(vec3(0.98,0.97,0.94),vec3(1.0,0.91,0.76),smoothstep(0.2,0.9,sunDot));" +
            "vec3 cloudCol=mix(cloudDark,cloudBright,litC);" +
            "sky=mix(sky,cloudCol,dens*0.76);}" +
            "gl_FragColor=vec4(cineGrade(sky),1.0);}"

        internal const val WORLD_SIMPLE_VS =
            "attribute vec3 p,n;attribute vec2 uv;uniform mat4 vp,m;uniform mat3 nMat;" +
            "varying vec3 vn;varying vec2 vuv;" +
            "void main(){vn=nMat*n;vuv=uv;gl_Position=vp*(m*vec4(p,1.0));}"

        internal const val WORLD_SIMPLE_FS =
            "precision mediump float;varying vec3 vn;varying vec2 vuv;" +
            "uniform vec3 col,sun;uniform float alpha,texMix;uniform sampler2D tex;" +
            "void main(){vec3 N=normalize(vn+vec3(0.0001));vec3 L=normalize(sun);" +
            "float d=max(dot(N,L),0.0)*0.72+0.28;" +
            "vec3 tc=texture2D(tex,vuv).rgb;" +
            "vec3 c=mix(col,col*(tc*1.25),texMix)*d;" +
            "gl_FragColor=vec4(c,alpha);}"

        internal const val WORLD_VS =
            "attribute vec3 p,n;attribute vec2 uv,aBone,aWeight;attribute vec4 aVCol;uniform mat4 vp,m;uniform mat3 nMat;" +
            "uniform vec3 uVsEye,uVsPlayerPos;uniform float uMapSize,uVsTime,uVsWaveMode,uVsSkinMode;uniform vec4 uDqR[14],uDqD[14];" +
            "varying vec3 vn,vToEye;varying vec4 vUvGi,vRippleWorld,vVCol;" +
            "void main(){" +
            "vec3 lp=p;vec3 ln=n;" +
            "if(uVsSkinMode>0.5){" +
            "vec4 r0=vec4(0.0),d0=vec4(0.0),r1=vec4(0.0),d1=vec4(0.0);" +
            "for(int i=0;i<14;i++){float fi=float(i);" +
            "float m0=step(abs(aBone.x-fi),0.45);float m1=step(abs(aBone.y-fi),0.45);" +
            "r0+=uDqR[i]*m0;d0+=uDqD[i]*m0;r1+=uDqR[i]*m1;d1+=uDqD[i]*m1;}" +
            "float sg=dot(r0,r1)<0.0?-1.0:1.0;" +
            "vec4 br=r0*aWeight.x+r1*(aWeight.y*sg);vec4 bd=d0*aWeight.x+d1*(aWeight.y*sg);" +
            "float invL=1.0/max(length(br),0.0001);br*=invL;bd*=invL;bd-=br*dot(br,bd);" +
            "lp=lp+2.0*cross(br.xyz,cross(br.xyz,lp)+br.w*lp)+2.0*(br.w*bd.xyz-bd.w*br.xyz+cross(br.xyz,bd.xyz));" +
            "ln=ln+2.0*cross(br.xyz,cross(br.xyz,ln)+br.w*ln);}" +
            "vec4 w=m*vec4(lp,1.0);vec3 wn=nMat*ln;" +
            "if(uVsWaveMode>0.5&&uVsWaveMode<1.5){" +
            "vec2 xz=w.xz;float dy=0.0,dx=0.0,dz=0.0,dhx=0.0,dhz=0.0;" +
            "vec2 d1=vec2(0.86,0.51);float ph1=dot(xz,d1)*0.0052+uVsTime*1.35;float c1=cos(ph1),s1=sin(ph1);" +
            "dy+=s1*6.8;dx+=d1.x*c1*2.8;dz+=d1.y*c1*2.8;dhx+=d1.x*c1*0.035;dhz+=d1.y*c1*0.035;" +
            "vec2 d2=vec2(-0.42,0.91);float ph2=dot(xz,d2)*0.0088+uVsTime*1.85;float c2=cos(ph2),s2=sin(ph2);" +
            "dy+=s2*4.0;dx+=d2.x*c2*1.7;dz+=d2.y*c2*1.7;dhx+=d2.x*c2*0.035;dhz+=d2.y*c2*0.035;" +
            "vec2 d3=vec2(0.28,-0.96);float ph3=dot(xz,d3)*0.0155+uVsTime*2.40;float c3=cos(ph3),s3=sin(ph3);" +
            "dy+=s3*2.2;dhx+=d3.x*c3*0.034;dhz+=d3.y*c3*0.034;" +
            "vec2 d4=vec2(-0.94,-0.34);float ph4=dot(xz,d4)*0.0260+uVsTime*3.10;float c4=cos(ph4);" +
            "dy+=sin(ph4)*1.1;dhx+=d4.x*c4*0.029;dhz+=d4.y*c4*0.029;" +
            "w.x+=dx;w.y+=dy;w.z+=dz;wn=normalize(vec3(-dhx,1.0,-dhz));" +
            "}else if(uVsWaveMode>1.5&&uVsWaveMode<2.5){" +
            "float tip=clamp(uv.y,0.0,1.0);float bend=tip*tip;" +
            "float slowWave=sin(w.x*0.0024+w.z*0.0016+uVsTime*1.40);" +
            "float crossGust=cos(w.x*0.0072-w.z*0.0048+uVsTime*2.55)*0.48;" +
            "float flutter=sin(w.x*0.036+w.z*0.032+uVsTime*4.00)*0.22;" +
            "float gust=slowWave+crossGust+flutter;" +
            "w.x+=gust*5.2*bend;w.z+=gust*2.9*bend;w.y-=abs(gust)*0.95*bend;" +
            // Smooth camera-distance sink so far grass fades organically into terrain instead of popping
            "float camDistG=length(w.xz-uVsEye.xz);" +
            "float distShrink=smoothstep(1050.0,1680.0,camDistG);" +
            "w.y-=distShrink*5.2*tip;" +
            "vec2 pd=w.xz-uVsPlayerPos.xz;float pd2=dot(pd,pd);" +
            "if(pd2<2000.0&&pd2>0.01){" +
            "float pDist=sqrt(pd2);float push=(1.0-pDist/44.7);push=push*push*bend;" +
            "float yClose=1.0-smoothstep(4.0,26.0,abs(w.y-uVsPlayerPos.y));" +
            "vec2 dir=pd/pDist;" +
            "w.x+=dir.x*push*12.0*yClose;w.z+=dir.y*push*12.0*yClose;w.y-=push*4.5*yClose;}" +
            "}else if(uVsWaveMode>2.5){" +
            // Organic differential leaf shimmer + gentle height-modulated canopy sway (no rigid slab sliding)
            "float sw1=sin(w.x*0.014+w.z*0.011+uVsTime*1.28);" +
            "float sw2=cos(w.x*0.052-w.y*0.038+w.z*0.044+uVsTime*2.65)*0.52;" +
            "float flut=sin(w.x*0.16+w.y*0.09+w.z*0.14+uVsTime*4.4)*0.26;" +
            "float crownAmp=clamp(0.45+0.55*uv.y,0.35,1.0);" +
            "float lf=(sw1+sw2+flut)*2.35*crownAmp;" +
            "w.x+=lf;w.z+=lf*0.64;w.y+=(sw2*0.65+flut)*0.95*crownAmp;}" +
            "vec3 ev=uVsEye-w.xyz;vToEye=ev*0.004;" +
            "vn=wn;vVCol=aVCol;" +
            "vUvGi=vec4(uv,clamp(w.xz/uMapSize,0.002,0.998));" +
            "vRippleWorld=vec4((w.xz-uMapSize*0.5)*0.005,w.y*0.002,clamp(length(ev)/14000.0,0.0,1.0));" +
            "gl_Position=vp*w;}"

        internal const val WORLD_FS =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n" +
            "varying vec3 vn,vToEye;varying vec4 vUvGi,vRippleWorld,vVCol;" +
            "uniform vec3 col,sun,uMatFx;uniform float alpha,texMix,spec,uMetal,uRough,uCoat,zoneFx,uTime,uWaveMode,uMapSize;" +
            "uniform sampler2D tex,giTex,uRoughTex;" +
            SHADOW_GLSL + GRADE_GLSL +
            "vec3 atmosScatter(vec3 d,vec3 L){" +
            "float h=clamp(d.y,0.0,1.0);float mu=clamp(dot(d,L),-0.99,0.99);" +
            "float pR=0.75*(1.0+mu*mu);float g=0.76;float g2=g*g;" +
            "float denom=max(1.0+g2-2.0*g*mu,0.03);" +
            "float pM=(1.0-g2)/(12.566*denom*sqrt(denom));" +
            "float optHor=exp(-h*3.6);" +
            "vec3 rayleigh=vec3(0.24,0.56,0.96)*pR*(0.30*optHor+0.16);" +
            "float sunCone=smoothstep(0.20,0.95,mu*0.5+0.5);" +
            "vec3 mie=vec3(1.00,0.96,0.86)*(pM*0.20*(0.28+0.72*optHor)*sunCone);" +
            "vec3 hor=mix(vec3(0.76,0.87,0.95),vec3(0.92,0.93,0.88),sunCone*sunCone*0.34*optHor);" +
            "vec3 midSky=vec3(0.38,0.68,0.95);" +
            "vec3 zen=vec3(0.14,0.42,0.84);" +
            "vec3 grad=mix(hor,midSky,smoothstep(0.0,0.28,h));" +
            "grad=mix(grad,zen,smoothstep(0.22,0.82,h));" +
            "return grad+rayleigh*(0.38+0.25*h)+mie;}" +
            "vec3 envSky(vec3 R,vec3 L,float r){" +
            "float h=clamp(R.y,0.0,1.0);" +
            "vec3 sky=mix(vec3(0.76,0.87,0.95),vec3(0.16,0.44,0.86),smoothstep(0.0,0.62,h));" +
            "if(r<0.52){float sd=max(dot(R,L),0.001);" +
            "sky+=vec3(1.0,0.98,0.92)*pow(sd,mix(18.0,5.0,r))*mix(0.42,0.08,r);}" +
            "vec3 gnd=mix(vec3(0.28,0.40,0.20),sky*0.58,smoothstep(-0.35,0.05,R.y));" +
            "vec3 env=mix(gnd,sky,smoothstep(-0.08,0.10,R.y));" +
            "return mix(env,vec3(0.62,0.68,0.72),r*0.52);}" +
            "float h21(vec2 p){return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453);}" +
            "float vn2(vec2 p){vec2 i=floor(p);vec2 f=fract(p);vec2 u=f*f*(3.0-2.0*f);" +
            "return mix(mix(h21(i),h21(i+vec2(1.0,0.0)),u.x),mix(h21(i+vec2(0.0,1.0)),h21(i+vec2(1.0,1.0)),u.x),u.y);}" +
            "void main(){" +
            "vec2 vuv=vUvGi.xy;vec2 vGiUv=vUvGi.zw;vec2 vRippleUv=vRippleWorld.xy;" +
            "float vWorldY=vRippleWorld.z*500.0;float vDist=vRippleWorld.w*14000.0;" +
            "if(zoneFx>0.5){" +
            // Clean tactical storm barrier: distinct electric ribs, soft top fade & distance fade so it never stains the horizon purple
            "float sw1=sin(vuv.x*32.0+vWorldY*0.036+uTime*2.0)*0.5+0.5;" +
            "float sw2=cos(vuv.x*54.0-vWorldY*0.052-uTime*3.1)*0.5+0.5;" +
            "float rib=smoothstep(0.62,0.94,sw1*0.6+sw2*0.4);" +
            "float topFade=smoothstep(0.95,0.25,vuv.y);" +
            "float baseRim=exp(-max(vuv.y,0.0)*7.5);" +
            "float distFade=1.0-smoothstep(1400.0,3200.0,vDist);" +
            "if(distFade<=0.01)discard;" +
            "float shrinkMix=smoothstep(0.55,0.90,col.r);" +
            "vec3 wallBase=mix(vec3(0.10,0.44,0.82),vec3(0.76,0.18,0.24),shrinkMix);" +
            "vec3 wallHot=mix(vec3(0.42,0.84,1.00),vec3(1.00,0.52,0.38),shrinkMix);" +
            "vec3 z=mix(wallBase,wallHot,clamp(rib*0.65+baseRim*0.75,0.0,1.0));" +
            "float a=clamp((0.18+0.16*rib+baseRim*0.42)*topFade*distFade,0.0,0.68);" +
            "if(a<0.01)discard;" +
            "gl_FragColor=vec4(z,a);return;}" +
            "vec4 gi=texture2D(giTex,vGiUv);" +
            "float terrainH=gi.a*500.0;float hAbove=max(vWorldY-terrainH,0.0);" +
            "float nLen=max(length(vn),0.0001);vec3 N=vn/nLen;" +
            "vec3 L=normalize(sun);float vLen=max(length(vToEye),0.0001);vec3 V=vToEye/vLen;" +
            "vec3 albedo=col*vVCol.rgb;vec3 tc=texture2D(tex,vuv).rgb;albedo=mix(albedo,albedo*(tc*1.38),texMix*vVCol.a);" +
            "float isOcean=step(0.5,uWaveMode)*step(uWaveMode,1.5);" +
            "float r=clamp(uRough,0.10,0.98);" +
            "if(isOcean>0.5){" +
            "float rp1=sin(vRippleUv.x*8.4+vRippleUv.y*6.2+uTime*3.2)*0.085;" +
            "float rp2=cos(vRippleUv.x*11.6-vRippleUv.y*9.4+uTime*2.6)*0.075;" +
            "N=normalize(N+vec3(rp1+rp2*0.6,0.0,rp2-rp1*0.5));" +
            "float shore=smoothstep(0.0,22.0,terrainH);" +
            "vec3 waterBase=mix(vec3(0.04,0.22,0.42),vec3(0.08,0.56,0.62),shore);" +
            "float foamWave=sin(terrainH*0.55-uTime*3.0+sin(vRippleUv.x*3.0)*1.4)*0.5+0.5;" +
            "float shoreFoam=smoothstep(0.08,0.82,shore)*(0.42+0.58*foamWave);" +
            "float crestFoam=smoothstep(0.06,0.26,1.0-N.y)*0.30;" +
            "albedo=mix(waterBase,vec3(0.90,0.95,0.98),clamp(shoreFoam*0.74+crestFoam,0.0,0.85));" +
            "r=mix(0.11,0.44,clamp(shoreFoam,0.0,1.0));" +
            "}else{" +
            "vec4 rm=texture2D(uRoughTex,vuv);" +
            "float procN=vn2(vRippleUv*3.8+vec2(vWorldY*0.035))*0.65+vn2(vRippleUv*11.2)*0.35;" +
            "float roughSel=mix(rm.g,rm.r,step(0.76,uRough));" +
            "roughSel=mix(roughSel,rm.b,uMetal);" +
            "roughSel=clamp(mix(roughSel,procN,0.30),0.0,1.0);" +
            "r=clamp(uRough*(0.68+0.64*roughSel),0.08,0.98);" +
            "albedo*=mix(0.84,1.05,rm.a*(0.88+0.24*procN));}" +
            "vec3 H=normalize(L+V+vec3(0.0001));" +
            "float rawNdotL=dot(N,L);float NdotL=max(rawNdotL,0.0);" +
            "float NdotV=max(dot(N,V),0.001);float NdotH=max(dot(N,H),0.0);float VdotH=max(dot(V,H),0.0);" +
            "float isIsland=smoothstep(3.0,22.0,terrainH)*(1.0-isOcean);" +
            "float terrVis=mix(1.0,gi.r,isIsland*(1.0-smoothstep(260.0,560.0,hAbove)));" +
            "float structVis=mix(1.0,gi.g,isIsland*(1.0-smoothstep(62.0,128.0,hAbove)));" +
            "vec3 wp=vec3(vRippleUv.x*200.0+uMapSize*0.5,vWorldY,vRippleUv.y*200.0+uMapSize*0.5);" +
            "float csmVis=mix(1.0,calcCsmShadow(wp,N,rawNdotL,vDist),isIsland);" +
            "float sunVis=min(min(terrVis,structVis),csmVis);" +
            "float aoSky=mix(1.0,gi.b,isIsland*(1.0-smoothstep(140.0,320.0,hAbove)));" +
            "float contactAo=mix(0.68,1.0,smoothstep(0.0,30.0,hAbove));" +
            "float ao=mix(1.0,aoSky*contactAo,isIsland);" +
            "float a=r*r;float a2=a*a;" +
            "float denom=NdotH*NdotH*(a2-1.0)+1.0;" +
            "float D=a2/(3.14159*denom*denom+0.0001);" +
            "float k=(r+1.0)*(r+1.0)*0.125;" +
            "float G=(NdotV/(NdotV*(1.0-k)+k))*(NdotL/(NdotL*(1.0-k)+k));" +
            "vec3 F0=mix(vec3(0.04),albedo,uMetal);" +
            "float f1=max(1.0-VdotH,0.0);float f2=f1*f1;float fresPow=f2*f2*f1;" +
            "vec3 F=F0+(1.0-F0)*fresPow;" +
            "vec3 specBrdf=(D*G*F)/(4.0*NdotV*NdotL+0.001);" +
            "vec3 kD=(vec3(1.0)-F)*(1.0-uMetal);" +
            "vec3 sunCol=vec3(1.58,1.54,1.46);" +
            "float wrapDiff=mix(NdotL,max((rawNdotL+0.30)/1.30,0.0),smoothstep(0.62,0.96,r)*0.36);" +
            "vec3 directDiff=sunCol*wrapDiff*mix(0.36,1.0,sunVis);" +
            "float sunAz=clamp(dot(N.xz,L.xz)*0.5+0.5,0.0,1.0);" +
            "vec3 skyBounce=mix(vec3(0.74,0.77,0.76),vec3(0.88,0.88,0.85),sunAz*0.35);" +
            "float nearGnd=max(1.0-hAbove*0.018,0.0);nearGnd=nearGnd*nearGnd*isIsland;" +
            "float gndSun=mix(0.36,1.0,terrVis*0.78+structVis*0.22);" +
            "vec3 gndBounce=mix(vec3(0.30,0.44,0.20),vec3(0.62,0.54,0.36),0.36)*gndSun*(0.58+0.54*nearGnd);" +
            "float bounceMask=(1.0-sunVis*0.65)*clamp(1.0-abs(N.y)*0.55,0.35,1.0)*isIsland;" +
            "vec3 wallBounce=vec3(0.88,0.85,0.78)*bounceMask*(0.16*gi.b);" +
            "float hemi=N.y*0.5+0.5;" +
            "vec3 giIrr=mix(gndBounce,skyBounce*0.92,hemi)*ao+wallBounce;" +
            "vec3 R=reflect(-V,N);" +
            "float nv1=max(1.0-NdotV,0.0);float nv2=nv1*nv1;float nvPow=nv2*nv2*nv1;" +
            "vec3 envF=F0+(max(vec3(1.0-r),F0)-F0)*nvPow;" +
            "vec3 iblBase=envSky(R,L,r);" +
            "vec3 ibl=iblBase*envF*(1.0-r*0.35)*mix(0.50,1.0,ao);" +
            "float specVis=mix(0.18,1.0,sunVis);" +
            "vec3 lit=kD*albedo*(giIrr+directDiff*0.95)+specBrdf*sunCol*NdotL*specVis*0.96+ibl;" +
            "if(uMatFx.x>0.01){" +
            "float sssWrap=max((rawNdotL+0.55)/1.55,0.0);" +
            "float bl=clamp(dot(V,-L)*0.5+0.5,0.0,1.0);float backLight=bl*bl*bl*0.45;" +
            "float scatterMask=clamp(1.0-abs(rawNdotL),0.0,1.0);" +
            "vec3 sssTint=mix(vec3(0.96,0.34,0.22),vec3(1.0,0.68,0.44),NdotL);" +
            "lit+=albedo*sssTint*(sssWrap*0.28*scatterMask+backLight)*(uMatFx.x*(0.35+0.65*sunVis));}" +
            "if(uMatFx.y>0.01){" +
            "vec3 upRef=abs(N.y)<0.92?vec3(0.0,1.0,0.0):vec3(1.0,0.0,0.0);" +
            "vec3 T=normalize(cross(upRef,N));vec3 B=cross(N,T);" +
            "float td=dot(T,H);float bd=dot(B,H);" +
            "float anisoLobe=exp(-clamp((td*td)*55.0+(bd*bd)*8.0,0.0,32.0));" +
            "float velvet=nv2*sqrt(nv1)*(0.35+0.65*NdotL);" +
            "lit+=(albedo*0.55+vec3(0.45))*sunCol*(anisoLobe*0.20*NdotL*specVis+velvet*0.26*(0.40+0.60*sunVis))*uMatFx.y;}" +
            "if(uMatFx.z>0.01){" +
            "float rimF=nv2*nv1;" +
            "float rimSun=clamp(dot(V,-L)*0.35+0.65,0.25,1.0);" +
            "vec3 rimCol=mix(vec3(0.62,0.82,1.0),vec3(1.0,0.97,0.90),clamp(rawNdotL*0.5+0.5,0.0,1.0));" +
            "lit+=rimCol*rimF*rimSun*uMatFx.z*(0.42+0.58*ao);}" +
            "if(uWaveMode>1.5){" +
            // Rich sunlit foliage subsurface scattering (warm translucent glow at grass tips & sunlit canopy edges)
            "float gS=max(dot(-V,L)*0.75+0.25,0.0);float tipW=clamp(vuv.y*0.85+0.15,0.0,1.0);" +
            "float sss=(gS*gS*gS*0.36+0.06)*tipW;" +
            "lit+=albedo*vec3(1.12,1.08,0.68)*sss*(0.38+0.62*sunVis);}" +
            "if(uCoat>0.01){" +
            "float ca=0.0049;float cDen=NdotH*NdotH*(ca-1.0)+1.0;" +
            "float cD=ca/(3.14159*cDen*cDen+0.0001);" +
            "float cF=0.04+0.96*nvPow;" +
            "vec3 coatSpec=vec3(cD*0.32*cF)*sunCol*NdotL*specVis+iblBase*cF*0.85*mix(0.45,1.0,ao);" +
            "lit=mix(lit,lit*0.94,uCoat*0.35)+coatSpec*uCoat;}" +
            "if(vDist>1650.0){" +
            "vec3 viewD=normalize(vec3(-V.x,max(-V.y,0.012),-V.z));" +
            "vec3 skyHaze=atmosScatter(viewD,L);" +
            "float altFade=exp(-clamp(vWorldY,0.0,1200.0)*0.00045);" +
            "float fogAmt=clamp((1.0-exp(-max(vDist-1650.0,0.0)*(0.000155*altFade)))*smoothstep(1650.0,2600.0,vDist),0.0,0.96);" +
            "if(isOcean>0.5){fogAmt=max(fogAmt,smoothstep(4200.0,13200.0,vDist));}" +
            "lit=mix(lit,skyHaze,fogAmt);}" +
            "gl_FragColor=vec4(cineGrade(lit),alpha);}"

        internal const val TERRAIN_VS =
            "attribute vec3 p,n;uniform mat4 vp;uniform vec3 uVsEye;uniform float uMapSize;" +
            "varying vec3 vn,vToEye;varying vec4 vWorldDist;varying vec2 vGiUv;" +
            "void main(){" +
            "vec3 ev=uVsEye-p;vToEye=ev*0.004;vn=n;" +
            "vWorldDist=vec4(p.x*0.001,p.y*0.002,p.z*0.001,clamp(length(ev)/14000.0,0.0,1.0));" +
            "vGiUv=clamp(p.xz/uMapSize,0.002,0.998);" +
            "gl_Position=vp*vec4(p,1.0);}"

        internal const val TERRAIN_FS =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n" +
            "varying vec3 vn,vToEye;varying vec4 vWorldDist;varying vec2 vGiUv;" +
            "uniform vec3 sun;uniform float uTime;" +
            "uniform sampler2D uTexGrass,uGiTex,uTexDirt,uTexRock,uTexNormRough,uTexCtrl;" +
            SHADOW_GLSL + GRADE_GLSL +
            "vec3 atmosScatter(vec3 d,vec3 L){" +
            "float h=clamp(d.y,0.0,1.0);float mu=clamp(dot(d,L),-0.99,0.99);" +
            "float pR=0.75*(1.0+mu*mu);float g=0.76;float g2=g*g;" +
            "float denom=max(1.0+g2-2.0*g*mu,0.03);" +
            "float pM=(1.0-g2)/(12.566*denom*sqrt(denom));" +
            "float optHor=exp(-h*3.6);" +
            "vec3 rayleigh=vec3(0.24,0.56,0.96)*pR*(0.30*optHor+0.16);" +
            "float sunCone=smoothstep(0.20,0.95,mu*0.5+0.5);" +
            "vec3 mie=vec3(1.00,0.96,0.86)*(pM*0.20*(0.28+0.72*optHor)*sunCone);" +
            "vec3 hor=mix(vec3(0.76,0.87,0.95),vec3(0.92,0.93,0.88),sunCone*sunCone*0.34*optHor);" +
            "vec3 midSky=vec3(0.38,0.68,0.95);" +
            "vec3 zen=vec3(0.14,0.42,0.84);" +
            "vec3 grad=mix(hor,midSky,smoothstep(0.0,0.28,h));" +
            "grad=mix(grad,zen,smoothstep(0.22,0.82,h));" +
            "return grad+rayleigh*(0.38+0.25*h)+mie;}" +
            "vec3 envSky(vec3 R,vec3 L,float r){" +
            "float h=clamp(R.y,0.0,1.0);" +
            "vec3 sky=mix(vec3(0.76,0.87,0.95),vec3(0.16,0.44,0.86),smoothstep(0.0,0.62,h));" +
            "if(r<0.52){float sd=max(dot(R,L),0.001);" +
            "sky+=vec3(1.0,0.98,0.92)*pow(sd,mix(18.0,5.0,r))*mix(0.42,0.08,r);}" +
            "vec3 gnd=mix(vec3(0.28,0.40,0.20),sky*0.58,smoothstep(-0.35,0.05,R.y));" +
            "vec3 env=mix(gnd,sky,smoothstep(-0.08,0.10,R.y));" +
            "return mix(env,vec3(0.62,0.68,0.72),r*0.52);}" +
            "float h21(vec2 p){return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453);}" +
            "float vn2(vec2 p){vec2 i=floor(p);vec2 f=fract(p);vec2 u=f*f*(3.0-2.0*f);" +
            "return mix(mix(h21(i),h21(i+vec2(1.0,0.0)),u.x),mix(h21(i+vec2(0.0,1.0)),h21(i+vec2(1.0,1.0)),u.x),u.y);}" +
            "void main(){" +
            "vec2 wxz=vWorldDist.xz*1000.0;float vDist=vWorldDist.w*14000.0;" +
            "vec3 vN=normalize(vn+vec3(0.0001));" +
            "vec3 L=normalize(sun);vec3 V=normalize(vToEye+vec3(0.0001));" +
            "vec4 gi=texture2D(uGiTex,vGiUv);vec4 ctrl=texture2D(uTexCtrl,vGiUv);" +
            "float terrainH=gi.a*500.0;" +
            "vec2 uv1=wxz*0.0085;" +
            "vec2 uv2=mat2(0.7986,-0.6018,0.6018,0.7986)*(wxz*0.0049)+vec2(0.37,0.61);" +
            "float randMix=vn2(wxz*0.0022)*0.62+vn2(wxz*0.0061+vec2(7.3,3.1))*0.38;" +
            "float gMacro=vn2(wxz*0.0011+vec2(2.4,9.1))*0.56+vn2(wxz*0.0038+vec2(11.7,5.2))*0.28+vn2(wxz*0.0115+vec2(1.9,6.4))*0.16;" +
            "vec2 gUv1=wxz*0.025;" +
            "vec2 gUv2=mat2(0.6157,-0.7880,0.7880,0.6157)*(wxz*0.0183)+vec2(0.41,0.73);" +
            "vec2 gUv3=mat2(-0.8387,-0.5446,0.5446,-0.8387)*(wxz*0.036)+vec2(0.19,0.57);" +
            "float gBlend=clamp(vn2(wxz*0.0095+vec2(3.7,8.2)),0.0,1.0);" +
            "float gFade=smoothstep(600.0,3200.0,vDist);" +
            "vec4 nr1=texture2D(uTexNormRough,gUv1);vec4 nr2=texture2D(uTexNormRough,uv2);" +
            "vec4 nr=mix(nr1,nr2,randMix*0.48+0.14);" +
            "vec3 grassNear=mix(texture2D(uTexGrass,gUv1).rgb,texture2D(uTexGrass,gUv2).rgb,gBlend);" +
            "grassNear=mix(grassNear,texture2D(uTexGrass,gUv3).rgb,0.22*(1.0-gFade));" +
            "vec3 grassAvg=vec3(0.35,0.48,0.22);" +
            "vec3 grassT=mix(grassNear,grassAvg,gFade*0.42);" +
            "vec3 dirtT=mix(texture2D(uTexDirt,uv1).rgb,texture2D(uTexDirt,uv2).rgb,randMix*0.52+0.16);" +
            "vec3 rockT=mix(texture2D(uTexRock,uv1).rgb,texture2D(uTexRock,uv2).rgb,randMix*0.54+0.18);" +
            "vec3 gTone=mix(vec3(0.84,0.95,0.74),vec3(1.06,1.05,0.79),gMacro);" +
            "float gFineVar=vn2(wxz*0.031+vec2(5.1,1.3));" +
            "vec3 lushGrass=grassT*gTone*mix(0.92,1.08,gFineVar);" +
            "vec3 dryGrass=grassT*vec3(1.24,1.08,0.66)*mix(0.92,1.08,gMacro);" +
            "vec3 dirtCol=dirtT*vec3(0.98,0.88,0.76);" +
            "vec3 rockCol=rockT*vec3(0.98,0.96,0.92);" +
            "float slope=clamp(1.0-vN.y,0.0,1.0);" +
            "vec3 albedo=mix(lushGrass,dryGrass,smoothstep(0.24,0.76,ctrl.r));" +
            "float dirtBlend=clamp(smoothstep(0.18,0.68,ctrl.g+(0.52-nr.a)*0.34),0.0,1.0);" +
            "albedo=mix(albedo,dirtCol,dirtBlend);" +
            "float gravelBlend=clamp(smoothstep(0.28,0.76,ctrl.b+(nr.a-0.46)*0.38+smoothstep(0.08,0.24,slope)*0.45),0.0,1.0);" +
            "albedo=mix(albedo,rockCol,gravelBlend);" +
            "float cliffBlend=smoothstep(0.16,0.38,slope);" +
            "float strataBand=0.84+0.16*sin(vWorldDist.y*38.0+sin(wxz.x*0.008+wxz.y*0.006)*2.4);" +
            "float strataCrev=smoothstep(-0.3,0.4,sin(vWorldDist.y*16.0+wxz.x*0.003));" +
            "vec3 cliffCol=rockT*mix(vec3(0.60,0.58,0.56),vec3(0.84,0.80,0.74),strataCrev)*strataBand;" +
            "albedo=mix(albedo,cliffCol,cliffBlend);" +
            "float shoreBand=1.0-smoothstep(10.0,32.0,terrainH);" +
            "albedo=mix(albedo,mix(vec3(0.46,0.40,0.29),vec3(0.70,0.62,0.46),smoothstep(4.0,18.0,terrainH))*mix(0.84,1.12,nr.a),shoreBand*0.86);" +
            "float crestSnow=smoothstep(265.0,340.0,terrainH)*(1.0-smoothstep(0.28,0.52,slope));" +
            "albedo=mix(albedo,vec3(0.68,0.70,0.68)*mix(0.88,1.08,nr.a),crestSnow*0.42);" +
            "albedo*=mix(0.82,1.04,mix(nr.a,0.65,gFade*0.65*(1.0-dirtBlend)));" +
            "float rough=clamp(mix(0.94,0.68,gravelBlend)*(0.80+0.34*nr.b),0.36,0.98);" +
            "float microR=fract(sin(dot(floor(wxz*0.24),vec2(127.1,311.7)))*43758.5453);" +
            "rough=clamp(rough+(microR-0.5)*0.08,0.34,0.98);" +
            "rough=mix(rough,0.90,smoothstep(0.22,0.74,ctrl.r)*(1.0-dirtBlend));" +
            "rough=mix(rough,0.78,cliffBlend);" +
            "vec3 T=normalize(cross(vec3(0.0,0.0,1.0),vN)+vec3(0.0001,0.0,0.0));" +
            "vec3 B=cross(vN,T);" +
            "float nFade=mix(1.0,0.18,smoothstep(280.0,1900.0,vDist));" +
            "vec2 nxy=(nr.rg*2.0-1.0)*(1.22*nFade);" +
            "vec3 N=normalize(vN+T*nxy.x+B*nxy.y);" +
            "float flatOk=smoothstep(0.93,0.985,vN.y);" +
            "float islandOk=smoothstep(14.0,30.0,terrainH);" +
            "float puddleNear=1.0-smoothstep(420.0,880.0,vDist);" +
            "float pField=ctrl.a*flatOk*islandOk*dirtBlend*puddleNear-nr.a*0.22;" +
            "float wetMask=smoothstep(0.22,0.40,pField)*puddleNear;" +
            "float puddleMask=smoothstep(0.42,0.58,pField)*puddleNear;" +
            "albedo=mix(albedo,albedo*vec3(0.68,0.65,0.60),wetMask*0.52);" +
            "rough=mix(rough,0.32,wetMask*0.65);" +
            "if(puddleMask>0.01){" +
            "float pr1=sin(wxz.x*0.085+wxz.y*0.062+uTime*2.6)*0.020;" +
            "float pr2=cos(wxz.x*0.118-wxz.y*0.094+uTime*2.1)*0.016;" +
            "vec3 pN=normalize(vec3(pr1,1.0,pr2));" +
            "N=normalize(mix(N,pN,puddleMask));" +
            "albedo=mix(albedo,vec3(0.32,0.31,0.28),puddleMask*0.38);" +
            "rough=mix(rough,0.12,puddleMask);}" +
            "vec3 H=normalize(L+V+vec3(0.0001));" +
            "float rawNdotL=dot(N,L);float NdotL=max(rawNdotL,0.0);" +
            "float NdotV=max(dot(N,V),0.001);float NdotH=max(dot(N,H),0.0);float VdotH=max(dot(V,H),0.0);" +
            "float isIsland=smoothstep(3.0,22.0,terrainH);" +
            "vec3 wp=vec3(wxz.x,vWorldDist.y*500.0,wxz.y);" +
            "float csmVis=mix(1.0,calcCsmShadow(wp,vN,rawNdotL,vDist),isIsland);" +
            "float sunVis=mix(1.0,min(min(gi.r,gi.g),csmVis),isIsland);" +
            "float ao=mix(1.0,gi.b*mix(0.86,1.0,nr.a),isIsland);" +
            "float a=rough*rough;float a2=a*a;" +
            "float denom=NdotH*NdotH*(a2-1.0)+1.0;" +
            "float D=a2/(3.14159*denom*denom+0.0001);" +
            "float k=(rough+1.0)*(rough+1.0)*0.125;" +
            "float G=(NdotV/(NdotV*(1.0-k)+k))*(NdotL/(NdotL*(1.0-k)+k));" +
            "float f1=max(1.0-VdotH,0.0);float f2=f1*f1;float fresPow=f2*f2*f1;" +
            "vec3 F0=vec3(0.04);" +
            "vec3 F=F0+(vec3(1.0)-F0)*fresPow;" +
            "vec3 specBrdf=(D*G*F)/(4.0*NdotV*NdotL+0.001);" +
            "vec3 sunCol=vec3(1.58,1.54,1.46);" +
            "vec3 directDiff=sunCol*NdotL*mix(0.38,1.0,sunVis);" +
            "vec3 skyBounce=mix(vec3(0.78,0.77,0.73),vec3(0.76,0.76,0.74),clamp(dirtBlend+cliffBlend,0.0,1.0));" +
            "vec3 gndBounce=vec3(0.36,0.40,0.26)*mix(0.55,1.0,gi.r);" +
            "vec3 giIrr=mix(gndBounce,skyBounce*0.92,N.y*0.5+0.5)*ao;" +
            "vec3 R=reflect(-V,N);" +
            "float nv1=max(1.0-NdotV,0.0);float nv2=nv1*nv1;float nvPow=nv2*nv2*nv1;" +
            "vec3 envF=F0+(max(vec3(1.0-rough),F0)-F0)*nvPow;" +
            "vec3 ibl=envSky(R,L,rough)*envF*mix(0.45,1.0,ao)*mix(0.35,0.80,puddleNear);" +
            "vec3 lit=(vec3(1.0)-F)*albedo*(giIrr+directDiff*0.95)+specBrdf*sunCol*NdotL*mix(0.28,1.0,sunVis)*0.86+ibl;" +
            "if(vDist>1650.0){" +
            "vec3 viewD=normalize(vec3(-V.x,max(-V.y,0.012),-V.z));" +
            "vec3 skyHaze=atmosScatter(viewD,L);" +
            "float altFade=exp(-clamp(wp.y,0.0,800.0)*0.00045);" +
            "float fogAmt=clamp((1.0-exp(-max(vDist-1650.0,0.0)*(0.000155*altFade)))*smoothstep(1650.0,2600.0,vDist),0.0,0.94);" +
            "lit=mix(lit,skyHaze,fogAmt);}" +
            "gl_FragColor=vec4(cineGrade(lit),1.0);}"

        internal const val ROAD_VS =
            "attribute vec3 p,n;attribute vec2 uv;attribute vec4 aVCol;" +
            "uniform mat4 vp;uniform vec3 uVsEye;uniform float uMapSize;" +
            "varying vec3 vn,vToEye;varying vec4 vWorldDist,vRoadData;varying vec2 vGiUv;" +
            "void main(){" +
            "vec3 ev=uVsEye-p;vToEye=ev*0.004;vn=n;" +
            "vWorldDist=vec4(p.x*0.001,p.y*0.002,p.z*0.001,clamp(length(ev)/14000.0,0.0,1.0));" +
            "vRoadData=vec4(uv.x,uv.y,aVCol.x,aVCol.y);" +
            "vGiUv=clamp(p.xz/uMapSize,0.002,0.998);" +
            "gl_Position=vp*vec4(p,1.0);}"

        internal const val ROAD_FS =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n" +
            "varying vec3 vn,vToEye;varying vec4 vWorldDist,vRoadData;varying vec2 vGiUv;" +
            "uniform vec3 sun;uniform sampler2D uAsphaltTex,uRoadNorm,uDirtTex,uGiTex;" +
            SHADOW_GLSL + GRADE_GLSL +
            "float h21(vec2 p){p=fract(p*vec2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}" +
            "vec3 atmosScatter(vec3 d,vec3 L){" +
            "float h=clamp(d.y,0.0,1.0);float mu=clamp(dot(d,L),-0.99,0.99);" +
            "float pR=0.75*(1.0+mu*mu);float g=0.76;float g2=g*g;" +
            "float denom=max(1.0+g2-2.0*g*mu,0.03);" +
            "float pM=(1.0-g2)/(12.566*denom*sqrt(denom));" +
            "float optHor=exp(-h*3.6);" +
            "vec3 rayleigh=vec3(0.24,0.56,0.96)*pR*(0.30*optHor+0.16);" +
            "float sunCone=smoothstep(0.20,0.95,mu*0.5+0.5);" +
            "vec3 mie=vec3(1.00,0.96,0.86)*(pM*0.20*(0.28+0.72*optHor)*sunCone);" +
            "vec3 hor=mix(vec3(0.76,0.87,0.95),vec3(0.92,0.93,0.88),sunCone*sunCone*0.34*optHor);" +
            "vec3 midSky=vec3(0.38,0.68,0.95);" +
            "vec3 zen=vec3(0.14,0.42,0.84);" +
            "vec3 grad=mix(hor,midSky,smoothstep(0.0,0.28,h));" +
            "grad=mix(grad,zen,smoothstep(0.22,0.82,h));" +
            "return grad+rayleigh*(0.38+0.25*h)+mie;}" +
            "vec3 envSky(vec3 R,vec3 L,float r){" +
            "float h=clamp(R.y,0.0,1.0);" +
            "vec3 sky=mix(vec3(0.76,0.87,0.95),vec3(0.16,0.44,0.86),smoothstep(0.0,0.62,h));" +
            "if(r<0.52){float sd=max(dot(R,L),0.001);" +
            "sky+=vec3(1.0,0.98,0.92)*pow(sd,mix(18.0,5.0,r))*mix(0.42,0.08,r);}" +
            "vec3 gnd=mix(vec3(0.28,0.40,0.20),sky*0.58,smoothstep(-0.35,0.05,R.y));" +
            "vec3 env=mix(gnd,sky,smoothstep(-0.08,0.10,R.y));" +
            "return mix(env,vec3(0.58,0.66,0.72),r*0.52);}" +
            "void main(){" +
            "vec2 wxz=vWorldDist.xz*1000.0;float vDist=vWorldDist.w*14000.0;" +
            "float across=vRoadData.x;float along=vRoadData.y*250.0;float isRound=vRoadData.z;float edgeJit=vRoadData.w;" +
            "vec3 vN=normalize(vn+vec3(0.0001));" +
            "vec3 L=normalize(sun);vec3 V=normalize(vToEye+vec3(0.0001));" +
            "vec4 gi=texture2D(uGiTex,vGiUv);" +
            // Dual-scale rotated anti-tiling asphalt PBR sampling
            "vec2 uv1=wxz*0.0115;" +
            "vec2 uv2=mat2(0.80,-0.60,0.60,0.80)*(wxz*0.0038)+vec2(0.41,0.73);" +
            "float mWave=clamp(sin(wxz.x*0.0032+wxz.y*0.0024)*0.5+0.5,0.0,1.0);" +
            "vec3 asp1=texture2D(uAsphaltTex,uv1).rgb;vec3 asp2=texture2D(uAsphaltTex,uv2).rgb;" +
            "vec3 asp=mix(asp1,asp2,0.34+mWave*0.26);" +
            // Strictly neutral dark grey asphalt base (removes any blue tint)
            "float aspLum=dot(asp,vec3(0.30,0.59,0.11))*0.82;" +
            "vec4 nr=mix(texture2D(uRoadNorm,uv1),texture2D(uRoadNorm,uv2),0.36);" +
            "vec3 dirtCol=texture2D(uDirtTex,wxz*0.0062).rgb*vec3(0.92,0.86,0.78);" +
            "vec3 albedo=vec3(aspLum)*mix(0.84,1.06,nr.a);" +
            // Rectangular tar-repaired cold asphalt patches (matte dry)
            "vec2 pCell=floor(wxz*0.0085);vec2 pF=fract(wxz*0.0085);" +
            "float pRnd=h21(pCell);" +
            "float patchMask=step(0.76,pRnd)*smoothstep(0.08,0.14,pF.x)*smoothstep(0.92,0.86,pF.x)*smoothstep(0.14,0.22,pF.y)*smoothstep(0.86,0.78,pF.y)*(1.0-isRound*0.5);" +
            "albedo=mix(albedo,albedo*0.66,patchMask*0.72);" +
            // Dual longitudinal dry rubber tire marks
            "float laneDist=abs(across-0.5);" +
            "float tLd=(abs(across-0.30)-0.055)/0.032;" +
            "float tRd=(abs(across-0.70)-0.055)/0.032;" +
            "float tireL=exp(-(tLd*tLd));" +
            "float tireR=exp(-(tRd*tRd));" +
            "float tireWear=clamp((tireL+tireR)*(1.0-isRound)*(0.55+0.45*sin(along*0.011+mWave*3.0)),0.0,1.0);" +
            "albedo*=mix(1.0,0.74,tireWear*0.62);" +
            // Deterministic dry potholes (dark dusty gravel cavity, zero shine)
            "vec2 hCell=floor(wxz*0.0068);vec2 hF=fract(wxz*0.0068);" +
            "float hRnd=h21(hCell+vec2(17.3,9.1));" +
            "vec2 hCtr=vec2(0.28+0.44*h21(hCell+vec2(3.1,5.7)),0.28+0.44*h21(hCell+vec2(8.2,1.9)));" +
            "float hDist=length(hF-hCtr);" +
            "float potActive=step(0.79,hRnd)*(1.0-isRound)*smoothstep(0.14,0.22,across)*smoothstep(0.86,0.78,across);" +
            "float potHole=(1.0-smoothstep(0.07,0.13,hDist))*potActive;" +
            "float potRim=smoothstep(0.06,0.11,hDist)*(1.0-smoothstep(0.11,0.17,hDist))*potActive;" +
            "albedo=mix(albedo,vec3(0.36,0.35,0.33)*nr.a,potRim*0.72);" +
            "albedo=mix(albedo,vec3(0.09,0.09,0.09),potHole*0.84);" +
            "float chipNoise=clamp(nr.a*1.15-0.18+mWave*0.22,0.0,1.0);" +
            // Worn faded matte dashed yellow centerline & dusty white edge lines
            "float dash=step(0.30,fract(along*0.0115));" +
            "float centerLine=(1.0-smoothstep(0.012,0.022,laneDist))*dash*(1.0-isRound);" +
            "float edgeWhite=(1.0-smoothstep(0.010,0.020,abs(laneDist-0.37)))*(1.0-isRound);" +
            "float paintWear=smoothstep(0.28,0.68,chipNoise)*(1.0-patchMask*0.85)*(1.0-potHole);" +
            "albedo=mix(albedo,vec3(0.78,0.64,0.22),centerLine*paintWear*0.80);" +
            "albedo=mix(albedo,vec3(0.70,0.69,0.66),edgeWhite*paintWear*0.54);" +
            // Dirt, dust & gravel encroaching along uneven road edges
            "float edgeDist=isRound>0.5?across:max(across,1.0-across);" +
            "float edgeWave=edgeJit*0.045+(nr.a-0.5)*0.08;" +
            "float dirtMix=smoothstep(0.78,0.95,edgeDist+edgeWave);" +
            "albedo=mix(albedo,dirtCol,dirtMix);" +
            "float alpha=1.0-smoothstep(0.92,1.01,edgeDist+edgeWave*0.6);" +
            "if(alpha<0.02)discard;" +
            // Subtle tangent-space normal perturbation from aggregate/cracks
            "vec3 T=normalize(cross(vec3(0.0,0.0,1.0),vN)+vec3(0.0001,0.0,0.0));" +
            "vec3 B=cross(vN,T);" +
            "float nFade=mix(1.0,0.22,smoothstep(240.0,1600.0,vDist));" +
            "vec2 nxy=(nr.rg*2.0-1.0)*(0.95*nFade);" +
            "vec3 N=normalize(vN+T*nxy.x+B*nxy.y);" +
            "if(potHole>0.05){N=normalize(mix(N,vec3(0.0,1.0,0.0),potHole*0.82));}" +
            "float NdotL=max(dot(N,L),0.0);" +
            "vec3 wp=vec3(wxz.x,vWorldDist.y*500.0,wxz.y);" +
            "float sunVis=min(min(gi.r,gi.g),calcCsmShadow(wp,vN,dot(N,L),vDist));float ao=gi.b*mix(0.82,1.0,nr.a);" +
            // Purely dry matte Lambert diffuse with neutral daylight fill (zero specular sheen, zero blue bounce)
            "vec3 sunCol=vec3(1.18,1.16,1.12);" +
            "vec3 giIrr=vec3(0.56,0.56,0.55)*ao;" +
            "vec3 lit=albedo*(giIrr+sunCol*NdotL*mix(0.32,1.0,sunVis)*0.72);" +
            "if(vDist>1800.0){" +
            "vec3 viewD=normalize(vec3(-V.x,max(-V.y,0.012),-V.z));" +
            "vec3 skyHaze=atmosScatter(viewD,L);" +
            "float fogAmt=clamp((1.0-exp(-max(vDist-1800.0,0.0)*0.000155))*smoothstep(1800.0,2750.0,vDist),0.0,0.94);" +
            "lit=mix(lit,skyHaze,fogAmt);}" +
            "gl_FragColor=vec4(cineGrade(lit),clamp(alpha,0.0,1.0));}"
    }
}
