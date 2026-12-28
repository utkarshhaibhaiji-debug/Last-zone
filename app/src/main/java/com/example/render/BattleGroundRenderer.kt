package com.example.render

import android.opengl.GLES20
import android.util.Log
import com.example.game.Combatant
import com.example.game.GameConst
import com.example.game.GameEngine
import com.example.game.GamePhase
import com.example.game.Hut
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
    private var uDqR = 0
    private var uDqD = 0
    private var uMapSize = 0
    private var giTexId = 0
    private var lastGiSig = -1L
    private var lastDt = 0.016f

    private val sunX = 0.38f
    private val sunY = 0.84f
    private val sunZ = 0.39f

    private var tex: ProceduralTextures? = null
    private lateinit var meshBox: GpuMesh
    private lateinit var meshChamfer: GpuMesh
    private lateinit var meshSphere: GpuMesh
    private lateinit var meshDome: GpuMesh
    private lateinit var meshCapsule: GpuMesh
    private lateinit var meshBoulder: GpuMesh
    private lateinit var meshCanopy: GpuMesh
    private lateinit var meshPineCrown: GpuMesh
    private lateinit var meshTrunk: GpuMesh
    private lateinit var meshCloud: GpuMesh
    private lateinit var meshParachute: GpuMesh
    private lateinit var charProps: CharacterPropMeshes
    private lateinit var meshGnd: GpuMesh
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

    private val grassGrid = 10
    private val grassChunkSpan = GameConst.MAP / grassGrid
    private val grassLushChunks = Array<GpuMesh?>(grassGrid * grassGrid) { null }
    private val grassDryChunks = Array<GpuMesh?>(grassGrid * grassGrid) { null }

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
    private val cGrass = floatArrayOf(0.36f, 0.48f, 0.24f)
    private val cGrassLush = floatArrayOf(0.34f, 0.62f, 0.22f)
    private val cGrassDry = floatArrayOf(0.58f, 0.64f, 0.25f)
    private val cConcrete = floatArrayOf(0.58f, 0.56f, 0.52f)
    private val cAsphalt = floatArrayOf(0.24f, 0.26f, 0.29f)
    private val cYellow = floatArrayOf(0.95f, 0.78f, 0.24f)
    private val cCloud = floatArrayOf(0.99f, 0.99f, 1.00f)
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

    // Pre-allocated Erangel / Pochinki 2-story squad house palette (zero GC churn per frame)
    private val cErangelCream = floatArrayOf(0.76f, 0.70f, 0.58f)
    private val cErangelOlive = floatArrayOf(0.46f, 0.49f, 0.37f)
    private val cErangelTerracotta = floatArrayOf(0.64f, 0.44f, 0.34f)
    private val cErangelWalls = arrayOf(cErangelCream, cErangelOlive, cErangelTerracotta)
    private val cErangelRoof = floatArrayOf(0.39f, 0.38f, 0.36f)
    private val cErangelRoofDark = floatArrayOf(0.28f, 0.28f, 0.27f)
    private val cErangelWeather = floatArrayOf(0.32f, 0.31f, 0.27f)
    private val cErangelTrim = floatArrayOf(0.55f, 0.52f, 0.47f)
    private val cErangelRust = floatArrayOf(0.46f, 0.27f, 0.18f)
    private val cErangelGlass = floatArrayOf(0.11f, 0.17f, 0.22f)
    private val cErangelIron = floatArrayOf(0.15f, 0.15f, 0.16f)
    private val cErangelTank = floatArrayOf(0.24f, 0.40f, 0.54f)
    private val cErangelTankCap = floatArrayOf(0.17f, 0.26f, 0.36f)
    private val erangelSides = floatArrayOf(-1f, 1f)

    // Pre-allocated rural hut palette (zero GC churn per frame)
    private val cHutStucco = floatArrayOf(0.68f, 0.62f, 0.51f)
    private val cHutWood = floatArrayOf(0.45f, 0.33f, 0.22f)
    private val cHutCream = floatArrayOf(0.73f, 0.67f, 0.56f)
    private val cHutWalls = arrayOf(cHutStucco, cHutWood, cHutCream)
    private val cHutRoofTin = floatArrayOf(0.40f, 0.41f, 0.39f)
    private val cHutPad = floatArrayOf(0.38f, 0.35f, 0.29f)
    private val matHutRoof = PbrMat(metal = 0.58f, rough = 0.52f, coat = 0.0f, texMix = 0.82f)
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
    private lateinit var characterLods: SkinnedCharacterMeshes.LodSet
    private var activeSkinPlayer: Combatant? = null
    private val skinModelMat = FloatArray(16)
    private val skinNormalMat = FloatArray(9)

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
        bindAndDraw(mesh, textureId)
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
            GLES20.glUniform4fv(uDqR, SkeletonBones.COUNT, skel.skinReal, 0)
            GLES20.glUniform4fv(uDqD, SkeletonBones.COUNT, skel.skinDual, 0)
            GLES20.glEnableVertexAttribArray(aBone)
            GLES20.glEnableVertexAttribArray(aWeight)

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
                GLES20.glVertexAttribPointer(aP, 3, GLES20.GL_FLOAT, false, 48, 0)
                GLES20.glVertexAttribPointer(aN, 3, GLES20.GL_FLOAT, false, 48, 12)
                GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, 48, 24)
                GLES20.glVertexAttribPointer(aBone, 2, GLES20.GL_FLOAT, false, 48, 32)
                GLES20.glVertexAttribPointer(aWeight, 2, GLES20.GL_FLOAT, false, 48, 40)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, sMesh.vertexCount)
            }

            drawPartSkinned(lod.torsoJacket, colBody, textures.camo, matBody)
            drawPartSkinned(lod.pantsAndBoots, colPants, textures.camo, matPants)
            drawPartSkinned(lod.skinParts, colSkin, textures.stucco, matSkin)

            GLES20.glDisableVertexAttribArray(aBone)
            GLES20.glDisableVertexAttribArray(aWeight)
            GLES20.glVertexAttrib2f(aBone, 0f, 0f)
            GLES20.glVertexAttrib2f(aWeight, 1f, 0f)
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
            GLES20.glClearColor(0.48f, 0.72f, 0.94f, 1f)
            skyProg = linkProgram(SKY_VS, SKY_FS)
            worldProg = linkProgram(WORLD_VS, WORLD_FS)

            skyAP = GLES20.glGetAttribLocation(skyProg, "p")
            skyUVp = GLES20.glGetUniformLocation(skyProg, "vp")
            skyUSun = GLES20.glGetUniformLocation(skyProg, "sun")

            aP = GLES20.glGetAttribLocation(worldProg, "p")
            aN = GLES20.glGetAttribLocation(worldProg, "n")
            aUV = GLES20.glGetAttribLocation(worldProg, "uv")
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
            uDqR = GLES20.glGetUniformLocation(worldProg, "uDqR[0]")
            uDqD = GLES20.glGetUniformLocation(worldProg, "uDqD[0]")
            uMapSize = GLES20.glGetUniformLocation(worldProg, "uMapSize")

            val giIds = IntArray(1)
            GLES20.glGenTextures(1, giIds, 0)
            giTexId = giIds[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, giTexId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            lastGiSig = -1L

            tex = ProceduralTextures()
            meshBox = makeBox(1f)
            meshChamfer = makeChamferBoxMesh(bevel = 0.16f)
            meshSphere = makeSphereMesh(rings = 10, slices = 16)
            meshDome = makeDomeMesh(rings = 8, slices = 16)
            meshCapsule = makeCapsuleMesh(hemiRings = 4, slices = 14)
            meshBoulder = makeBoulderMesh()
            meshCanopy = makeCanopyMesh()
            meshPineCrown = makePineCrownMesh()
            meshTrunk = makeTrunkMesh(seg = 10)
            meshCloud = makeCloudMesh()
            meshParachute = makeParachuteMesh()
            charProps = CharacterPropMeshes(
                chamferBox = meshChamfer,
                sphere = meshSphere,
                dome = meshDome,
                capsule = meshCapsule,
            )
            meshGnd = makeTerrainMesh(seg = 104)
            meshOcean = makeOceanMesh(seg = 68)
            meshCyl = makeCyl(12, 1f, 1f, true, 1f, centered = false)
            meshCylC = makeCyl(20, 0.5f, 0.5f, true, 2f, centered = true)
            meshWheel = makeWheelMesh(seg = 20, radius = 0.5f, width = 1f, uRep = 2f)
            meshCone = makeCyl(10, 1f, 0f, true, 1f, centered = false)
            meshWall = makeCyl(48, 1f, 1f, false, 6f, centered = false)
            meshSky = makeSky()
            meshRoadConcrete = makeRoadConcreteMesh()
            meshRoadAsphalt = makeRoadAsphaltMesh()
            meshRoadLines = makeRoadLinesMesh()
            characterLods = SkinnedCharacterMeshes.createAll()
            synchronized(engine.lock) {
                makeGrassChunks()
                rebuildGiTextureIfNeeded()
            }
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
        lastDt = dt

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
        val freeCam = !isLob && engine.freeCamEnabled
        val hideSelf = !isLob && !freeCam && (engine.scoped || engine.config.fpp || p.vehicle != null)
        val baseFov = when {
            isLob -> 54f
            freeCam -> 64f
            engine.scoped -> p.currentWeapon().scopeFov
            engine.sprinting -> 66f
            p.vehicle != null -> 64f
            else -> 58f
        }
        val tFov = (baseFov + if (isLob || freeCam) 0f else engine.fovPunch).coerceIn(14f, 76f)
        curFov += (tFov - curFov) * 0.22f
        val farPlane = if (freeCam) 12500f else 9600f
        setPerspective(projMat, curFov * 0.017453f, viewW.toFloat() / max(1, viewH), 2f, farPlane)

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
            val eyeGround = terrainHeight(rawEye[0], p.y - fz * cb + rz * cr + sh)
            rawEye[1] = max(cy, eyeGround + 16f)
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
        GLES20.glUniform3f(skyUSun, sunX, sunY, sunZ)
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
        GLES20.glDisableVertexAttribArray(aBone)
        GLES20.glDisableVertexAttribArray(aWeight)
        GLES20.glVertexAttrib2f(aBone, 0f, 0f)
        GLES20.glVertexAttrib2f(aWeight, 1f, 0f)
        rebuildGiTextureIfNeeded()
        GLES20.glUniformMatrix4fv(uVp, 1, false, vpMat, 0)
        GLES20.glUniform3f(uVsEye, eye[0], eye[1], eye[2])
        GLES20.glUniform3f(uSun, sunX, sunY, sunZ)
        GLES20.glUniform1f(uTime, worldT)
        GLES20.glUniform1f(uVsTime, worldT)
        GLES20.glUniform1f(uZoneFx, 0f)
        GLES20.glUniform1f(uVsSkinMode, 0f)
        GLES20.glUniform3f(uMatFx, 0f, 0f, 0f)
        GLES20.glUniform1f(uMapSize, GameConst.MAP)
        setWaveMode(0f)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, giTexId)
        GLES20.glUniform1i(uGiTex, 1)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex.roughMap)
        GLES20.glUniform1i(uRoughTex, 2)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(uTex, 0)
        lastVbo = -1
        lastTex = -1

        val mid = GameConst.HALF_MAP
        val map = GameConst.MAP
        val roadY = GameConst.ROAD_EW_Y
        val gorX = GameConst.ROAD_GORARI_X
        val bikX = GameConst.ROAD_BIKRAMGANJ_X

        // Animated Gerstner-wave ocean shader, subdivided Perlin terrain & terrain-hugging highways
        setWaveMode(1f)
        draw(meshOcean, 0f, -8f, 0f, 1f, 1f, 1f, 0f, cOcean, 1f, tex.asphalt, 0.04f, 0.90f)
        setWaveMode(0f)
        draw(meshGnd, 0f, 0f, 0f, 1f, 1f, 1f, 0f, cGrass, 1f, tex.grass, 0.85f, 0.12f)
        draw(meshRoadConcrete, 0f, 0f, 0f, 1f, 1f, 1f, 0f, cConcrete, 1f, tex.stucco, 0.30f, 0.08f)
        draw(meshRoadAsphalt, 0f, 0f, 0f, 1f, 1f, 1f, 0f, cAsphalt, 1f, tex.asphalt, 0.72f, 0.24f)
        draw(meshRoadLines, 0f, 0f, 0f, 1f, 1f, 1f, 0f, cYellow, 0.90f, tex.stucco, 0.05f, 0.05f)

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



        // Drifting procedural cumulus clouds
        val cd = (worldT * 14f) % map
        for (i in 0 until 28) {
            val cx = ((i * 787f + cd) % (map + 1800f)) - 900f
            val cy = 620f + (i % 3) * 76f
            val cz = (i * 1213f) % map
            if (visible(cx, cz, 6500f, 520f)) {
                draw(meshCloud, cx, cy, cz, 440f, 92f, 235f, (i % 7) * 0.45f, cCloud, 0.82f, tex.stucco, 0f, 0f)
            }
        }

        for (m in engine.mountains) {
            if (visible(m.x, m.y, 8800f, 920f)) {
                draw(meshCone, m.x, -6f, m.y, m.rad, m.h, m.rad, 0f, m.color, 1f, tex.stucco, 0.35f, 0f)
                draw(meshCone, m.x, m.h * 0.7f - 2f, m.y, m.rad * 0.31f, m.h * 0.3f, m.rad * 0.31f, 0f, cSnow, 1f, tex.stucco, 0.12f, 0.12f)
            }
        }
        for (t in engine.towers) {
            val cx = t.x + t.w * 0.5f; val cz = t.y + t.h * 0.5f
            if (visible(cx, cz, 4200f, 280f)) {
                val minGround = minCornerHeight(t.x, t.y, t.x + t.w, t.y + t.h)
                val sink = max(28f, t.baseY - minGround + 24f)
                val totalH = t.height + sink
                draw(meshBox, cx, t.baseY - sink + totalH * 0.5f, cz, t.w, totalH, t.h, 0f, t.color, 1f, tex.stucco, 0.45f, 0.08f)
                draw(meshBox, cx, t.baseY + t.height + 6f, cz, t.w + 18f, 12f, t.h + 18f, 0f, cWood, 1f, tex.stucco, 0.25f, 0f)
                draw(meshBox, cx, t.baseY + t.height + 16f, cz, t.w + 6f, 8f, t.h + 6f, 0f, cGoldTrim, 1f, tex.container, 0.2f, 0.2f)
            }
        }
        for (ct in engine.containers) {
            if (visible(ct.x, ct.y, 2200f, 180f)) {
                val hw = ct.w * 0.5f; val hh = ct.h * 0.5f
                val minGround = minCornerHeight(ct.x - hw, ct.y - hh, ct.x + hw, ct.y + hh)
                val sink = max(16f, ct.baseY - minGround + 20f)
                val totalH = ct.height + sink
                draw(meshBox, ct.x, ct.baseY - sink + totalH * 0.5f, ct.y, ct.w, totalH, ct.h, 0f, ct.color, 1f, tex.container, 0.72f, 0.28f)
            }
        }

        val fh = GameConst.FLOOR_HEIGHT
        val rh = GameConst.ROOF_HEIGHT
        for (hi in engine.houses.indices) {
            val h = engine.houses[hi]
            val mx = h.x + h.w * 0.5f; val my = h.y + h.h * 0.5f
            if (!visible(mx, my, 3000f, 420f)) continue
            val camCheckX = if (freeCam) eye[0] else p.x
            val camCheckZ = if (freeCam) eye[2] else p.y
            val camCheckY = if (freeCam) eye[1] else p.py
            val inside = !isLob && camCheckX >= h.x && camCheckX <= h.x + h.w && camCheckZ >= h.y && camCheckZ <= h.y + h.h
            val hideUp = inside && camCheckY < h.baseY + fh - 8f
            val hDx = mx - ex; val hDz = my - ez
            val highDetail = inside || (hDx * hDx + hDz * hDz) < 950f * 950f
            drawErangelHouse(h, hi, mx, my, fh, rh, hideUp, highDetail = highDetail, textures = tex)
        }
        for (hi in engine.huts.indices) {
            val hut = engine.huts[hi]
            val mx = hut.x + hut.w * 0.5f; val my = hut.y + hut.h * 0.5f
            if (visible(mx, my, 2600f, 220f)) {
                drawRuralHut(hut, hi, mx, my, tex)
            }
        }

        for (r in engine.rocks) {
            if (visible(r.x, r.y, 1300f, 90f)) {
                val gy = r.baseY
                draw(meshCyl, r.x, gy + 0.2f, r.y, r.r * 1.15f, 0.7f, r.r * 1.15f, 0f, cShadow, 0.36f, tex.stucco, 0f, 0f)
                draw(meshBoulder, r.x, gy - 6f, r.y, r.r * 1.05f, r.h + 8f, r.r * 0.94f, r.x * 0.03f, cRock, 1f, tex.stucco, 0.62f, 0.10f)
            }
        }
        for (f in engine.fences) {
            val fcx = f.x + f.w * 0.5f; val fcz = f.y + f.h * 0.5f
            if (visible(fcx, fcz, 1150f, 140f)) {
                val gy = f.baseY
                draw(meshBox, fcx, gy + f.tall * 0.42f, fcz, f.w, 5f, f.h, 0f, cStair, 1f, tex.bark, 0.55f, 0f)
                draw(meshBox, fcx, gy + f.tall * 0.85f, fcz, f.w, 5f, f.h, 0f, cStair, 1f, tex.bark, 0.55f, 0f)
                if (f.w > f.h) {
                    draw(meshBox, f.x + 8f, gy + f.tall * 0.35f, fcz, 7f, f.tall + 12f, 7f, 0f, cWood, 1f, tex.bark, 0.55f, 0f)
                    draw(meshBox, f.x + f.w - 8f, gy + f.tall * 0.35f, fcz, 7f, f.tall + 12f, 7f, 0f, cWood, 1f, tex.bark, 0.55f, 0f)
                } else {
                    draw(meshBox, fcx, gy + f.tall * 0.35f, f.y + 8f, 7f, f.tall + 12f, 7f, 0f, cWood, 1f, tex.bark, 0.55f, 0f)
                    draw(meshBox, fcx, gy + f.tall * 0.35f, f.y + f.h - 8f, 7f, f.tall + 12f, 7f, 0f, cWood, 1f, tex.bark, 0.55f, 0f)
                }
            }
        }
        for (v in engine.vehicles) {
            if (!visible(v.x, v.y, 1600f, 120f)) continue
            val ca = cos(v.ang); val sa = sin(v.ang)
            vehicleGroundY = terrainHeight(v.x, v.y)
            val hf = terrainHeight(v.x + ca * 26f, v.y + sa * 26f)
            val hb = terrainHeight(v.x - ca * 26f, v.y - sa * 26f)
            val hr = terrainHeight(v.x - sa * 16f, v.y + ca * 16f)
            val hl = terrainHeight(v.x + sa * 16f, v.y - ca * 16f)
            val slopePitch = atan2(hf - hb, 52f).coerceIn(-0.52f, 0.52f)
            val slopeRoll = atan2(hl - hr, 32f).coerceIn(-0.52f, 0.52f)
            val spdNorm = (v.speed / 360f).coerceIn(-1f, 1f)
            val suspBounce = abs(sin(v.wheelSpin * 0.65f)) * abs(spdNorm) * 1.6f
            val cornerRoll = if (v.kind == VehicleKind.XL100) {
                v.steerAng * spdNorm * 0.36f // bikes lean into turns
            } else {
                -v.steerAng * spdNorm * 0.14f // cars lean outward slightly
            }
            vehicleRig.resetRoot(v.x, vehicleGroundY + suspBounce, v.y, v.ang)
            vehicleRig.rotateX(slopeRoll + cornerRoll)
            vehicleRig.rotateZ(slopePitch)
            when (v.kind) {
                VehicleKind.MARUTI -> VehicleDrawers.drawMarutiSuzuki(vehicleOps, meshBox, meshCylC, meshWheel, tex, v)
                VehicleKind.XL100 -> VehicleDrawers.drawTvsXl100Cargo(vehicleOps, meshBox, meshCylC, meshWheel, tex, v)
                VehicleKind.BUGGY -> VehicleDrawers.drawBuggy(vehicleOps, meshBox, meshCylC, meshWheel, tex, v)
            }
        }
        for (tr in engine.trees) {
            if (!visible(tr.x, tr.y, 1400f, 100f)) continue
            val gy = tr.baseY
            draw(meshCyl, tr.x, gy + 0.35f, tr.y, tr.r * 1.15f, 0.6f, tr.r * 1.15f, 0f, cShadow, 0.30f, tex.stucco, 0f, 0f)
            draw(meshTrunk, tr.x, gy - 8f, tr.y, tr.r * 0.32f, tr.r * 1.55f + 8f, tr.r * 0.32f, tr.x * 0.02f, cTrunk, 1f, tex.bark, 0.70f, 0f)
            if (tr.pine) {
                draw(meshPineCrown, tr.x, gy + tr.r * 0.95f, tr.y, tr.r * 1.36f, tr.r * 3.1f, tr.r * 1.36f, tr.x * 0.02f, cPine1, 1f, tex.foliage, 0.58f, 0f)
                draw(meshPineCrown, tr.x, gy + tr.r * 2.15f, tr.y, tr.r * 0.94f, tr.r * 2.1f, tr.r * 0.94f, tr.x * 0.02f + 0.52f, cPine2, 1f, tex.foliage, 0.58f, 0f)
            } else {
                draw(meshCanopy, tr.x, gy + tr.r * 2.05f, tr.y, tr.r * 2.35f, tr.r * 1.65f, tr.r * 2.35f, tr.x * 0.03f, cOak, 1f, tex.foliage, 0.64f, 0.04f)
            }
        }
        for (bsh in engine.bushes) {
            if (visible(bsh.x, bsh.y, 780f, 60f)) {
                val gy = bsh.baseY
                draw(meshCanopy, bsh.x, gy + bsh.r * 0.42f, bsh.y, bsh.r * 2.4f, bsh.r * 1.35f, bsh.r * 2.4f, bsh.x * 0.05f, cPine1, 1f, tex.foliage, 0.60f, 0.02f)
            }
        }
        // Chunked lush & golden-olive 3D grass tufts driven by GPU wind-wave vertex shader
        setWaveMode(2f)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        val halfChunk = grassChunkSpan * 0.5f
        for (czIdx in 0 until grassGrid) {
            val chunkCz = (czIdx + 0.5f) * grassChunkSpan
            for (cxIdx in 0 until grassGrid) {
                val chunkCx = (cxIdx + 0.5f) * grassChunkSpan
                if (!visible(chunkCx, chunkCz, 1450f, halfChunk + 240f)) continue
                val ci = czIdx * grassGrid + cxIdx
                val lushMesh = grassLushChunks[ci]
                if (lushMesh != null) {
                    draw(lushMesh, 0f, 0f, 0f, 1f, 1f, 1f, 0f, cGrassLush, 1f, tex.foliage, 0.48f, 0.08f)
                }
                val dryMesh = grassDryChunks[ci]
                if (dryMesh != null) {
                    draw(dryMesh, 0f, 0f, 0f, 1f, 1f, 1f, 0f, cGrassDry, 1f, tex.foliage, 0.48f, 0.08f)
                }
            }
        }
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        setWaveMode(0f)
        for (it in engine.pickups) {
            if (!visible(it.x, it.y, 980f, 60f)) continue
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
                    meshBox = meshChamfer,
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
                    meshChamfer, it.x, it.y, worldT * 1.6f, 0f, 0f, by,
                    14f, 9f, 12f,
                    col, 1f, tex.container, 0.14f, 0.5f,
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
            drawLocal(meshCapsule, plane.x, plane.y, plane.ang, 0f, 0f, plane.z, 130f, 22f, 24f, cPlane, 1f, tex.container, 0.3f, 0.45f)
            drawLocal(meshChamfer, plane.x, plane.y, plane.ang, 8f, 0f, plane.z + 2f, 32f, 5f, 190f, cPlane, 1f, tex.container, 0.2f, 0.4f)
        }
        for (sd in engine.drops) {
            drawLocal(meshChamfer, sd.x, sd.y, 0f, 0f, 0f, sd.z + 14f, 28f, 28f, 28f, cDropRed, 1f, tex.container, 0.5f, 0.3f)
            drawLocal(meshChamfer, sd.x, sd.y, 0f, 0f, 0f, sd.z + 28f, 30f, 6f, 30f, cDropBlue, 1f, tex.container, 0.4f, 0.3f)
            if (!sd.landed) {
                GLES20.glDisable(GLES20.GL_CULL_FACE)
                draw(meshParachute, sd.x, sd.z + 28f, sd.y, 42f, 38f, 42f, 0f, cWhite, 0.94f, tex.camo, 0.12f, 0f)
                GLES20.glEnable(GLES20.GL_CULL_FACE)
            } else if (!sd.opened) {
                GLES20.glDepthMask(false)
                draw(meshCyl, sd.x, sd.z, sd.y, 8f, 260f, 8f, 0f, cDropRed, 0.18f, tex.stucco, 0f, 0f)
                GLES20.glDepthMask(true)
            }
        }
        for (q in engine.players) {
            if (q.dead || (q.isPlayer && hideSelf) || !visible(q.x, q.y, 1950f, 80f)) continue
            val dxP = q.x - ex
            val dzP = q.y - ez
            val distSq = dxP * dxP + dzP * dzP
            val lodLevel = when {
                distSq < 540f * 540f -> 0
                distSq < 1150f * 1150f -> 1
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
            if (distSq < 900f * 900f && abs(q.py - terrainHeight(q.x, q.y)) < 14f) {
                val ca = cos(q.ang); val sa = sin(q.ang)
                val rx = -sa; val rz = ca
                val hf = terrainHeight(q.x + ca * 10f, q.y + sa * 10f)
                val hb = terrainHeight(q.x - ca * 10f, q.y - sa * 10f)
                val hl = terrainHeight(q.x - rx * 7f, q.y - rz * 7f)
                val hr = terrainHeight(q.x + rx * 7f, q.y + rz * 7f)
                groundPitch = atan2(hf - hb, 20f).coerceIn(-0.48f, 0.48f)
                groundRoll = atan2(hl - hr, 14f).coerceIn(-0.36f, 0.36f)
                if (lodLevel == 0) {
                    val strideL = sin(q.stepPhase) * 8.4f * q.moveBlend
                    val strideR = sin(q.stepPhase + 3.1415927f) * 8.4f * q.moveBlend
                    val flX = q.x + ca * strideL - rx * 4.0f
                    val flZ = q.y + sa * strideL - rz * 4.0f
                    val frX = q.x + ca * strideR + rx * 4.0f
                    val frZ = q.y + sa * strideR + rz * 4.0f
                    footDyL = terrainHeight(flX, flZ) - q.py
                    footDyR = terrainHeight(frX, frZ) - q.py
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
            )
        }
        activeSkinPlayer = null
        GLES20.glUniform3f(uMatFx, 0f, 0f, 0f)
        for (bu in engine.bullets) {
            draw(
                meshCapsule, bu.x, bu.z, bu.y,
                if (bu.sniper) 42f else 22f, 2.4f, 2.4f, -atan2(bu.vy, bu.vx),
                if (bu.sniper) cTracerSniper else cTracer, 0.95f, tex.stucco, 0f, 0.5f,
            )
        }
        for (gr in engine.grenades) {
            draw(meshCapsule, gr.x, gr.z - 2f, gr.y, 5.2f, 8.0f, 5.2f, 0f, cVest, 1f, tex.camo, 0.2f, 0.2f)
        }
        for (pt in engine.particles) {
            cTempParticle[0] = pt.r; cTempParticle[1] = pt.g; cTempParticle[2] = pt.b
            draw(meshSphere, pt.x, pt.z, pt.y, pt.size, pt.size, pt.size, worldT * 2f, cTempParticle, (pt.life / pt.maxLife) * 0.85f, tex.stucco, 0f, 0f)
        }

        // Electric storm zone wall (starts below sea level and rises above tallest hills)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glUniform1f(uZoneFx, 1f)
        val z = engine.zone
        draw(meshWall, z.x, -16f, z.y, z.r, 480f, z.r, 0f, if (z.shrinking) cZoneRed else cZoneBlue, 0.34f, tex.stucco, 0f, 0f)
        GLES20.glUniform1f(uZoneFx, 0f)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(true)

        // First-person weapon viewmodel drawn after depth clear so it never clips into walls
        if (!isLob && engine.config.fpp && !engine.scoped && p.vehicle == null && !p.dead) {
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

    /**
     * Renders a classic BGMI / Erangel (Pochinki) 2-story squad house using the exact
     * existing footprint, doorway openings, pillars, and stair positions from GameEngine.
     */
    private fun drawErangelHouse(
        h: com.example.game.House,
        houseIndex: Int,
        mx: Float,
        my: Float,
        fh: Float,
        rh: Float,
        hideUp: Boolean,
        highDetail: Boolean,
        textures: ProceduralTextures,
    ) {
        val by = h.baseY
        val wallCol = cErangelWalls[houseIndex % cErangelWalls.size]
        val wt = h.wallT
        val lw = mx - h.doorW * 0.5f - h.x
        val rw = h.x + h.w - (mx + h.doorW * 0.5f)
        val gm = my - h.doorW * 0.45f
        val gx = my + h.doorW * 0.45f
        val rgFrontLen = gm - h.y
        val rgBackLen = h.y + h.h - gx
        val roofW = h.w - 72f
        val roofCx = h.x + (h.w - 78f) * 0.5f

        // 1. Deep retaining concrete foundation plinth conforming to sloped town terrain
        val minGround = minCornerHeight(h.x, h.y, h.x + h.w, h.y + h.h)
        val retTop = by + 1.2f
        val retBot = min(by - 24f, minGround - 24f)
        val retH = retTop - retBot
        draw(meshBox, mx, (retTop + retBot) * 0.5f, my, h.w + 10f, retH, h.h + 10f, 0f, cErangelRoofDark, 1f, textures.stucco, 0.58f, 0f)
        if (highDetail) {
            // Raised exterior foundation plinth rims matching wall segments (leaves doorways clear)
            draw(meshBox, h.x + lw * 0.5f, by + 2.6f, h.y + wt * 0.5f - 2.2f, lw + 4f, 5.2f, wt + 4.4f, 0f, cErangelRoofDark, 1f, textures.stucco, 0.56f, 0f)
            draw(meshBox, mx + h.doorW * 0.5f + rw * 0.5f, by + 2.6f, h.y + wt * 0.5f - 2.2f, rw + 4f, 5.2f, wt + 4.4f, 0f, cErangelRoofDark, 1f, textures.stucco, 0.56f, 0f)
            draw(meshBox, mx, by + 2.6f, h.y + h.h - wt * 0.5f + 2.2f, h.w + 8f, 5.2f, wt + 4.4f, 0f, cErangelRoofDark, 1f, textures.stucco, 0.56f, 0f)
            draw(meshBox, h.x + wt * 0.5f - 2.2f, by + 2.6f, my, wt + 4.4f, 5.2f, h.h + 8f, 0f, cErangelRoofDark, 1f, textures.stucco, 0.56f, 0f)
            draw(meshBox, h.x + h.w - wt * 0.5f + 2.2f, by + 2.6f, h.y + rgFrontLen * 0.5f, wt + 4.4f, 5.2f, rgFrontLen + 4f, 0f, cErangelRoofDark, 1f, textures.stucco, 0.56f, 0f)
            draw(meshBox, h.x + h.w - wt * 0.5f + 2.2f, by + 2.6f, gx + rgBackLen * 0.5f, wt + 4.4f, 5.2f, rgBackLen + 4f, 0f, cErangelRoofDark, 1f, textures.stucco, 0.56f, 0f)

            // Projecting front concrete doorstep & lower lip step grounded into sloped street
            val stepBot = min(by - 12f, terrainHeight(mx, h.y - 22f) - 10f)
            val step1H = (by + 4.4f) - stepBot
            val step2H = (by + 2.0f) - stepBot
            draw(meshBox, mx, stepBot + step1H * 0.5f, h.y - 10f, h.doorW + 18f, step1H, 20f, 0f, cErangelRoofDark, 1f, textures.stucco, 0.52f, 0f)
            draw(meshBox, mx, stepBot + step2H * 0.5f, h.y - 22f, h.doorW + 24f, step2H, 8f, 0f, cErangelTrim, 1f, textures.stucco, 0.45f, 0f)
        }

        // 2. Ground floor weathered stucco walls (exact footprint & doorway cutouts)
        draw(meshBox, h.x + lw * 0.5f, by + fh * 0.5f, h.y + wt * 0.5f, lw, fh, wt, 0f, wallCol, 1f, textures.stucco, 0.56f, 0f)
        draw(meshBox, mx + h.doorW * 0.5f + rw * 0.5f, by + fh * 0.5f, h.y + wt * 0.5f, rw, fh, wt, 0f, wallCol, 1f, textures.stucco, 0.56f, 0f)
        draw(meshBox, mx, by + fh * 0.5f, h.y + h.h - wt * 0.5f, h.w, fh, wt, 0f, wallCol, 1f, textures.stucco, 0.56f, 0f)
        draw(meshBox, h.x + wt * 0.5f, by + fh * 0.5f, my, wt, fh, h.h, 0f, wallCol, 1f, textures.stucco, 0.56f, 0f)
        draw(meshBox, h.x + h.w - wt * 0.5f, by + fh * 0.5f, h.y + rgFrontLen * 0.5f, wt, fh, rgFrontLen, 0f, wallCol, 1f, textures.stucco, 0.56f, 0f)
        draw(meshBox, h.x + h.w - wt * 0.5f, by + fh * 0.5f, gx + rgBackLen * 0.5f, wt, fh, rgBackLen, 0f, wallCol, 1f, textures.stucco, 0.56f, 0f)

        val doorH = fh * 0.88f
        draw(meshBox, mx, by + fh * 0.94f + 2f, h.y + wt * 0.5f, h.doorW, fh - doorH - 4f, wt, 0f, wallCol, 1f, textures.stucco, 0.56f, 0f)
        if (highDetail) {
            // Lower-wall damp weathering skirts around ground floor exterior
            draw(meshBox, h.x + lw * 0.5f, by + 9.5f, h.y - 0.7f, lw, 9f, 1.4f, 0f, cErangelWeather, 1f, textures.stucco, 0.62f, 0f)
            draw(meshBox, mx + h.doorW * 0.5f + rw * 0.5f, by + 9.5f, h.y - 0.7f, rw, 9f, 1.4f, 0f, cErangelWeather, 1f, textures.stucco, 0.62f, 0f)
            draw(meshBox, mx, by + 9.5f, h.y + h.h + 0.7f, h.w, 9f, 1.4f, 0f, cErangelWeather, 1f, textures.stucco, 0.62f, 0f)
            draw(meshBox, h.x - 0.7f, by + 9.5f, my, 1.4f, 9f, h.h, 0f, cErangelWeather, 1f, textures.stucco, 0.62f, 0f)
            draw(meshBox, h.x + h.w + 0.7f, by + 9.5f, h.y + rgFrontLen * 0.5f, 1.4f, 9f, rgFrontLen, 0f, cErangelWeather, 1f, textures.stucco, 0.62f, 0f)
            draw(meshBox, h.x + h.w + 0.7f, by + 9.5f, gx + rgBackLen * 0.5f, 1.4f, 9f, rgBackLen, 0f, cErangelWeather, 1f, textures.stucco, 0.62f, 0f)

            // 3. Full dark wooden front & side door frames
            draw(meshBox, mx - h.doorW * 0.5f - 2.2f, by + doorH * 0.5f, h.y + wt * 0.5f, 4.4f, doorH, wt + 6f, 0f, cWood, 1f, textures.bark, 0.35f, 0.04f)
            draw(meshBox, mx + h.doorW * 0.5f + 2.2f, by + doorH * 0.5f, h.y + wt * 0.5f, 4.4f, doorH, wt + 6f, 0f, cWood, 1f, textures.bark, 0.35f, 0.04f)
            draw(meshBox, mx, by + doorH + 3.0f, h.y + wt * 0.5f, h.doorW + 12f, 6.0f, wt + 8f, 0f, cWood, 1f, textures.bark, 0.35f, 0.04f)
            val sideDoorW = h.doorW * 0.9f
            draw(meshBox, h.x + h.w - wt * 0.5f, by + doorH * 0.5f, gm - 2.2f, wt + 6f, doorH, 4.4f, 0f, cWood, 1f, textures.bark, 0.35f, 0.04f)
            draw(meshBox, h.x + h.w - wt * 0.5f, by + doorH * 0.5f, gx + 2.2f, wt + 6f, doorH, 4.4f, 0f, cWood, 1f, textures.bark, 0.35f, 0.04f)
            draw(meshBox, h.x + h.w - wt * 0.5f, by + doorH + 3.0f, my, wt + 8f, 6.0f, sideDoorW + 10f, 0f, cWood, 1f, textures.bark, 0.35f, 0.04f)

            // Stepped corrugated rusted metal awning over front entrance + iron support brackets
            val awnW = h.doorW + 30f
            draw(meshBox, mx, by + fh * 0.96f, h.y - 7f, awnW, 2.2f, 15f, 0f, cErangelRust, 1f, textures.container, 0.80f, 0.28f)
            draw(meshBox, mx, by + fh * 0.92f, h.y - 20f, awnW, 2.2f, 15f, 0f, cErangelRust, 1f, textures.container, 0.80f, 0.28f)
            draw(meshBox, mx, by + fh * 0.895f, h.y - 27.5f, awnW + 2f, 3.0f, 2.2f, 0f, cErangelIron, 1f, textures.container, 0.4f, 0.32f)
            for (side in erangelSides) {
                val brX = mx + side * (h.doorW * 0.5f + 10f)
                draw(meshBox, brX, by + fh * 0.86f, h.y - 12f, 2.4f, 2.4f, 24f, 0f, cErangelIron, 1f, textures.stucco, 0.2f, 0.35f)
                draw(meshBox, brX, by + fh * 0.80f, h.y - 4f, 2.4f, 11f, 2.4f, 0f, cErangelIron, 1f, textures.stucco, 0.2f, 0.35f)
            }
        } else {
            // Simple distant awning silhouette
            draw(meshBox, mx, by + fh * 0.94f, h.y - 13f, h.doorW + 30f, 3.2f, 26f, 0f, cErangelRust, 1f, textures.container, 0.80f, 0.28f)
        }

        // 4. BGMI barred windows on ground floor (front, back, left & right walls)
        val gfWinY = by + fh * 0.54f
        if (lw > 56f) drawErangelWindow(h.x + lw * 0.5f, gfWinY, h.y - 0.5f, 32f, 24f, alongX = true, outDir = -1f, highDetail = highDetail, textures = textures)
        if (rw > 56f) drawErangelWindow(mx + h.doorW * 0.5f + rw * 0.5f, gfWinY, h.y - 0.5f, 32f, 24f, alongX = true, outDir = -1f, highDetail = highDetail, textures = textures)
        drawErangelWindow(mx - h.w * 0.24f, gfWinY, h.y + h.h + 0.5f, 36f, 24f, alongX = true, outDir = 1f, highDetail = highDetail, textures = textures)
        drawErangelWindow(mx + h.w * 0.24f, gfWinY, h.y + h.h + 0.5f, 36f, 24f, alongX = true, outDir = 1f, highDetail = highDetail, textures = textures)
        drawErangelWindow(h.x - 0.5f, gfWinY, my - h.h * 0.23f, 34f, 24f, alongX = false, outDir = -1f, highDetail = highDetail, textures = textures)
        drawErangelWindow(h.x - 0.5f, gfWinY, my + h.h * 0.23f, 34f, 24f, alongX = false, outDir = -1f, highDetail = highDetail, textures = textures)
        if (rgFrontLen > 52f) drawErangelWindow(h.x + h.w + 0.5f, gfWinY, h.y + rgFrontLen * 0.5f, 30f, 24f, alongX = false, outDir = 1f, highDetail = highDetail, textures = textures)
        if (rgBackLen > 52f) drawErangelWindow(h.x + h.w + 0.5f, gfWinY, gx + rgBackLen * 0.5f, 30f, 24f, alongX = false, outDir = 1f, highDetail = highDetail, textures = textures)

        // Interior pillars & stairs (skipped at distant LOD where interiors aren't visible)
        if (highDetail) {
            for (pl in h.pillars) {
                draw(meshBox, pl.x + pl.w * 0.5f, by + fh * 0.47f, pl.y + pl.h * 0.5f, pl.w, fh * 0.94f, pl.h, 0f, cErangelTrim, 1f, textures.stucco, 0.48f, 0f)
            }
            val stepLen = (h.stairY2 - h.stairY1) / 11f
            for (s in 0 until 11) {
                val sy = h.stairY1 + (s + 0.5f) * stepLen
                val sh = (s + 1) / 11f * fh
                draw(meshBox, h.stairX, by + sh * 0.5f, sy, 52f, sh, stepLen + 1f, 0f, cStair, 1f, textures.bark, 0.48f, 0f)
            }
            draw(meshBox, h.stairX, by + fh - 1.5f, h.stairY2 + h.landingLen * 0.5f, 58f, 4f, h.landingLen, 0f, cErangelRoof, 1f, textures.stucco, 0.4f, 0f)
        }

        // 5. Full-height vertical corner pilasters across all 4 corners
        val pilasterH = if (hideUp) fh else rh
        draw(meshBox, h.x + 2f, by + pilasterH * 0.5f, h.y + 2f, 14f, pilasterH, 14f, 0f, cErangelTrim, 1f, textures.stucco, 0.48f, 0f)
        draw(meshBox, h.x + h.w - 2f, by + pilasterH * 0.5f, h.y + 2f, 14f, pilasterH, 14f, 0f, cErangelTrim, 1f, textures.stucco, 0.48f, 0f)
        draw(meshBox, h.x + 2f, by + pilasterH * 0.5f, h.y + h.h - 2f, 14f, pilasterH, 14f, 0f, cErangelTrim, 1f, textures.stucco, 0.48f, 0f)
        draw(meshBox, h.x + h.w - 2f, by + pilasterH * 0.5f, h.y + h.h - 2f, 14f, pilasterH, 14f, 0f, cErangelTrim, 1f, textures.stucco, 0.48f, 0f)

        if (!hideUp) {
            // Projecting mid-floor concrete cornice band separating floor 1 & floor 2
            draw(meshBox, mx, by + fh - 0.2f, my, h.w + 11f, 5.6f, h.h + 11f, 0f, cErangelTrim, 1f, textures.stucco, 0.44f, 0.04f)
            if (highDetail) {
                draw(meshBox, mx, by + fh - 1.5f, my, h.w + 4f, 3.5f, h.h + 4f, 0f, cErangelRoof, 1f, textures.stucco, 0.45f, 0f)
            }

            // Upper floor stucco walls
            draw(meshBox, mx, by + fh + fh * 0.5f, h.y + h.h - wt * 0.5f, h.w, fh, wt, 0f, wallCol, 1f, textures.stucco, 0.56f, 0f)
            draw(meshBox, h.x + wt * 0.5f, by + fh + fh * 0.5f, my, wt, fh, h.h, 0f, wallCol, 1f, textures.stucco, 0.56f, 0f)

            // Upper floor BGMI barred windows (back & left exterior walls)
            val ufWinY = by + fh + fh * 0.54f
            drawErangelWindow(mx - h.w * 0.24f, ufWinY, h.y + h.h + 0.5f, 36f, 24f, alongX = true, outDir = 1f, highDetail = highDetail, textures = textures)
            drawErangelWindow(mx + h.w * 0.24f, ufWinY, h.y + h.h + 0.5f, 36f, 24f, alongX = true, outDir = 1f, highDetail = highDetail, textures = textures)
            drawErangelWindow(h.x - 0.5f, ufWinY, my - h.h * 0.23f, 34f, 24f, alongX = false, outDir = -1f, highDetail = highDetail, textures = textures)
            drawErangelWindow(h.x - 0.5f, ufWinY, my + h.h * 0.23f, 34f, 24f, alongX = false, outDir = -1f, highDetail = highDetail, textures = textures)

            // 6. Darker concrete roof slab & solid stucco parapet walls with coping caps
            draw(meshBox, roofCx, by + rh - 1.5f, my, roofW, 4.8f, h.h + 10f, 0f, cErangelRoof, 1f, textures.stucco, 0.55f, 0.04f)
            val parH = 17f
            val parY = by + rh + parH * 0.5f
            val capY = by + rh + parH + 1.6f
            // North, South, West parapets
            draw(meshBox, roofCx, parY, h.y - 1f, roofW + 4f, parH, 7.5f, 0f, wallCol, 1f, textures.stucco, 0.56f, 0f)
            draw(meshBox, roofCx, parY, h.y + h.h + 1f, roofW + 4f, parH, 7.5f, 0f, wallCol, 1f, textures.stucco, 0.56f, 0f)
            draw(meshBox, h.x - 1f, parY, my, 7.5f, parH, h.h + 6f, 0f, wallCol, 1f, textures.stucco, 0.56f, 0f)
            if (highDetail) {
                draw(meshBox, roofCx, capY, h.y - 1f, roofW + 8f, 3.2f, 10.5f, 0f, cErangelRoofDark, 1f, textures.stucco, 0.52f, 0.05f)
                draw(meshBox, roofCx, capY, h.y + h.h + 1f, roofW + 8f, 3.2f, 10.5f, 0f, cErangelRoofDark, 1f, textures.stucco, 0.52f, 0.05f)
                draw(meshBox, h.x - 1f, capY, my, 10.5f, 3.2f, h.h + 10f, 0f, cErangelRoofDark, 1f, textures.stucco, 0.52f, 0.05f)
            }

            // 7. Rooftop water tank on raised concrete platform + stair bulkhead hood
            val tkX = h.x + 42f
            val tkZ = h.y + h.h - 42f
            draw(meshCyl, tkX, by + rh + 10f, tkZ, 14.5f, 28f, 14.5f, 0f, cErangelTank, 1f, textures.container, 0.24f, 0.36f)
            if (highDetail) {
                draw(meshBox, tkX, by + rh + 5f, tkZ, 36f, 10f, 36f, 0f, cErangelRoofDark, 1f, textures.stucco, 0.52f, 0f)
                draw(meshCyl, tkX, by + rh + 24f, tkZ, 15.2f, 2.2f, 15.2f, 0f, cErangelIron, 1f, textures.stucco, 0.2f, 0.4f)
                draw(meshCyl, tkX, by + rh + 38f, tkZ, 6.2f, 3.6f, 6.2f, 0f, cErangelTankCap, 1f, textures.stucco, 0.25f, 0.3f)
            }

            // Small stair bulkhead hood with corrugated rusted metal roof framing the back of the stair shaft
            val bhX = h.x + h.w - 42f
            val bhZ = h.y + h.h - 32f
            val bhH = 34f
            draw(meshBox, bhX, by + rh + bhH * 0.5f, h.y + h.h - 4f, 64f, bhH, 8f, 0f, wallCol, 1f, textures.stucco, 0.55f, 0f)
            draw(meshBox, h.x + h.w - 4f, by + rh + bhH * 0.5f, bhZ, 8f, bhH, 60f, 0f, wallCol, 1f, textures.stucco, 0.55f, 0f)
            draw(meshBox, h.x + h.w - 72f, by + rh + bhH * 0.5f, bhZ, 8f, bhH, 60f, 0f, wallCol, 1f, textures.stucco, 0.55f, 0f)
            draw(meshBox, bhX, by + rh + bhH + 2.2f, bhZ - 4f, 76f, 3.4f, 70f, 0f, cErangelRust, 1f, textures.container, 0.80f, 0.26f)
            if (highDetail) {
                draw(meshBox, bhX, by + rh + bhH + 4.4f, bhZ - 2f, 70f, 2.0f, 62f, 0f, cErangelRoofDark, 1f, textures.stucco, 0.50f, 0.08f)
            }
        }
    }

    /**
     * Draws a weathered single-room rural shelter hut grounded into rolling hillsides
     * with a deep retaining base pad, corner posts, open doorway, open side window,
     * and an overhanging dual-pitch sloped corrugated metal roof.
     */
    private fun drawRuralHut(
        hut: Hut,
        hutIndex: Int,
        mx: Float,
        my: Float,
        textures: ProceduralTextures,
    ) {
        val by = hut.baseY
        val wt = hut.wallT
        val hh = hut.height
        val isWood = hut.style == 1
        val wallCol = cHutWalls[hut.style % cHutWalls.size]
        val wallTex = if (isWood) textures.bark else textures.stucco
        val wallTexMix = if (isWood) 0.72f else 0.58f
        val roofCol = if (hutIndex % 2 == 0) cErangelRust else cHutRoofTin

        // Hillside-retaining concrete/dirt base pad (extends deep past lowest corner so huts never float on slopes)
        val minGround = minCornerHeight(hut.x, hut.y, hut.x + hut.w, hut.y + hut.h)
        val padBot = min(by - 28f, minGround - 24f)
        val padTop = by + 2.0f
        val padH = padTop - padBot
        draw(meshBox, mx, (padTop + padBot) * 0.5f, my, hut.w + 22f, padH, hut.h + 22f, 0f, cHutPad, 1f, textures.stucco, 0.62f, 0f)
        draw(meshBox, mx, by + 1.1f, my, hut.w + 10f, 2.2f, hut.h + 10f, 0f, cErangelRoofDark, 1f, textures.stucco, 0.56f, 0f)
        // Small front entrance step stone grounded into the slope
        val stepBot = min(by - 10f, terrainHeight(mx, hut.y - 11f) - 10f)
        val stepH = (by + 3.2f) - stepBot
        draw(meshBox, mx, stepBot + stepH * 0.5f, hut.y - 11f, hut.doorW + 14f, stepH, 12f, 0f, cErangelTrim, 1f, textures.stucco, 0.50f, 0f)

        // Front wall (split for open doorway + upper transom)
        val lw = mx - hut.doorW * 0.5f - hut.x
        val rw = hut.x + hut.w - (mx + hut.doorW * 0.5f)
        val doorH = hh * 0.78f
        draw(meshBox, hut.x + lw * 0.5f, by + hh * 0.5f, hut.y + wt * 0.5f, lw, hh, wt, 0f, wallCol, 1f, wallTex, wallTexMix, 0f)
        draw(meshBox, mx + hut.doorW * 0.5f + rw * 0.5f, by + hh * 0.5f, hut.y + wt * 0.5f, rw, hh, wt, 0f, wallCol, 1f, wallTex, wallTexMix, 0f)
        draw(meshBox, mx, by + doorH + (hh - doorH) * 0.5f, hut.y + wt * 0.5f, hut.doorW, hh - doorH, wt, 0f, wallCol, 1f, wallTex, wallTexMix, 0f)
        // Wooden doorway jambs & lintel
        draw(meshBox, mx - hut.doorW * 0.5f - 1.5f, by + doorH * 0.5f, hut.y + wt * 0.5f, 3.2f, doorH, wt + 4f, 0f, cWood, 1f, textures.bark, 0.45f, 0f)
        draw(meshBox, mx + hut.doorW * 0.5f + 1.5f, by + doorH * 0.5f, hut.y + wt * 0.5f, 3.2f, doorH, wt + 4f, 0f, cWood, 1f, textures.bark, 0.45f, 0f)
        draw(meshBox, mx, by + doorH + 1.8f, hut.y + wt * 0.5f, hut.doorW + 7f, 3.6f, wt + 5f, 0f, cWood, 1f, textures.bark, 0.45f, 0f)

        // Solid back & right walls
        draw(meshBox, mx, by + hh * 0.5f, hut.y + hut.h - wt * 0.5f, hut.w, hh, wt, 0f, wallCol, 1f, wallTex, wallTexMix, 0f)
        draw(meshBox, hut.x + hut.w - wt * 0.5f, by + hh * 0.5f, my, wt, hh, hut.h, 0f, wallCol, 1f, wallTex, wallTexMix, 0f)

        // Left wall with genuine open window cutout (matches GameEngine.hitsSolid cutout!)
        val winW = 36f
        val winBot = 18f
        val winTop = 40f
        val frontSeg = (my - winW * 0.5f) - hut.y
        val backSeg = (hut.y + hut.h) - (my + winW * 0.5f)
        draw(meshBox, hut.x + wt * 0.5f, by + hh * 0.5f, hut.y + frontSeg * 0.5f, wt, hh, frontSeg, 0f, wallCol, 1f, wallTex, wallTexMix, 0f)
        draw(meshBox, hut.x + wt * 0.5f, by + hh * 0.5f, my + winW * 0.5f + backSeg * 0.5f, wt, hh, backSeg, 0f, wallCol, 1f, wallTex, wallTexMix, 0f)
        draw(meshBox, hut.x + wt * 0.5f, by + winBot * 0.5f, my, wt, winBot, winW, 0f, wallCol, 1f, wallTex, wallTexMix, 0f)
        draw(meshBox, hut.x + wt * 0.5f, by + winTop + (hh - winTop) * 0.5f, my, wt, hh - winTop, winW, 0f, wallCol, 1f, wallTex, wallTexMix, 0f)
        // Window wood sill, header & single vertical iron bar
        draw(meshBox, hut.x + wt * 0.5f - 1.5f, by + winBot - 0.8f, my, wt + 6f, 2.4f, winW + 6f, 0f, cWood, 1f, textures.bark, 0.45f, 0f)
        draw(meshBox, hut.x + wt * 0.5f - 1.0f, by + winTop + 1.2f, my, wt + 4f, 2.6f, winW + 5f, 0f, cWood, 1f, textures.bark, 0.45f, 0f)
        draw(meshBox, hut.x + wt * 0.5f, by + (winBot + winTop) * 0.5f, my, 1.8f, winTop - winBot, 1.8f, 0f, cErangelIron, 1f, textures.stucco, 0.2f, 0.25f)

        // Lower damp weathering skirt along exterior sides
        draw(meshBox, mx, by + 6f, hut.y + hut.h + 0.6f, hut.w, 8f, 1.2f, 0f, cErangelWeather, 1f, textures.stucco, 0.6f, 0f)
        draw(meshBox, hut.x + hut.w + 0.6f, by + 6f, my, 1.2f, 8f, hut.h, 0f, cErangelWeather, 1f, textures.stucco, 0.6f, 0f)

        // 4 sturdy dark timber corner posts spanning full height up into roof eaves
        val postH = hh + 3f
        for (sx in erangelSides) {
            for (sz in erangelSides) {
                val px = mx + sx * (hut.w * 0.5f - 2f)
                val pz = my + sz * (hut.h * 0.5f - 2f)
                draw(meshBox, px, by + postH * 0.5f, pz, 8.5f, postH, 8.5f, 0f, cWood, 1f, textures.bark, 0.52f, 0f)
            }
        }

        // Overhanging dual-pitch sloped corrugated metal roof (ridge runs front-to-back along Z)
        val slope = 0.26f
        val cosS = cos(slope)
        val sinS = sin(slope)
        val eaveY = by + hh - 1f
        val overhangX = 18f
        val overhangZ = 18f
        val halfRunX = hut.w * 0.5f + overhangX
        val panelLen = halfRunX / cosS + 2f
        val panelOffsetX = halfRunX * 0.5f
        val panelOffsetY = eaveY + (halfRunX * 0.5f) * (sinS / cosS)
        val ridgeY = eaveY + halfRunX * (sinS / cosS)

        // Solid ceiling gable filler strips above front & back walls
        draw(meshBox, mx, by + hh + 5.5f, hut.y + wt * 0.5f, hut.w * 0.65f, 11f, wt, 0f, wallCol, 1f, wallTex, wallTexMix, 0f)
        draw(meshBox, mx, by + hh + 5.5f, hut.y + hut.h - wt * 0.5f, hut.w * 0.65f, 11f, wt, 0f, wallCol, 1f, wallTex, wallTexMix, 0f)

        // Left & right angled corrugated sheet metal panels
        drawPbrLocal(
            meshBox, mx, my, 0f, -panelOffsetX, 0f, panelOffsetY,
            panelLen, 3.0f, hut.h + overhangZ * 2f,
            roofCol, 1f, textures.container, matHutRoof.texMix,
            matHutRoof.metal, matHutRoof.rough, matHutRoof.coat,
            pitchZ = slope, rollX = 0f, yawY = 0f, spinY = 0f,
        )
        drawPbrLocal(
            meshBox, mx, my, 0f, panelOffsetX, 0f, panelOffsetY,
            panelLen, 3.0f, hut.h + overhangZ * 2f,
            roofCol, 1f, textures.container, matHutRoof.texMix,
            matHutRoof.metal, matHutRoof.rough, matHutRoof.coat,
            pitchZ = -slope, rollX = 0f, yawY = 0f, spinY = 0f,
        )
        // Wooden ridge cap beam sealing the roof peak
        draw(meshBox, mx, ridgeY + 1.5f, my, 8.5f, 4.2f, hut.h + overhangZ * 2f + 2f, 0f, cWood, 1f, textures.bark, 0.5f, 0f)
    }

    /**
     * Draws a recessed dark glossy BGMI barred window with projecting concrete sill,
     * brow lintel, outer iron frame, and crisp cross-bar mullions.
     */
    private fun drawErangelWindow(
        cx: Float,
        cy: Float,
        cz: Float,
        width: Float,
        height: Float,
        alongX: Boolean,
        outDir: Float,
        highDetail: Boolean,
        textures: ProceduralTextures,
    ) {
        if (alongX) {
            // Glossy dark glass pane
            draw(meshBox, cx, cy, cz + outDir * 0.8f, width, height, 1.4f, 0f, cErangelGlass, 1f, textures.stucco, 0f, 0.88f)
            if (!highDetail) return
            // Outer iron/wood perimeter frame
            draw(meshBox, cx, cy + height * 0.5f, cz + outDir * 1.4f, width + 3.4f, 2.2f, 2.2f, 0f, cErangelIron, 1f, textures.bark, 0.25f, 0.18f)
            draw(meshBox, cx, cy - height * 0.5f, cz + outDir * 1.4f, width + 3.4f, 2.2f, 2.2f, 0f, cErangelIron, 1f, textures.bark, 0.25f, 0.18f)
            draw(meshBox, cx - width * 0.5f, cy, cz + outDir * 1.4f, 2.2f, height + 2.2f, 2.2f, 0f, cErangelIron, 1f, textures.bark, 0.25f, 0.18f)
            draw(meshBox, cx + width * 0.5f, cy, cz + outDir * 1.4f, 2.2f, height + 2.2f, 2.2f, 0f, cErangelIron, 1f, textures.bark, 0.25f, 0.18f)
            // Cross-bar security mullions (vertical center + horizontal bar)
            draw(meshBox, cx, cy, cz + outDir * 1.7f, 1.6f, height, 1.4f, 0f, cErangelIron, 1f, textures.stucco, 0.1f, 0.22f)
            draw(meshBox, cx, cy, cz + outDir * 1.7f, width, 1.5f, 1.4f, 0f, cErangelIron, 1f, textures.stucco, 0.1f, 0.22f)
            // Projecting concrete window sill & brow lintel
            draw(meshBox, cx, cy - height * 0.5f - 2.0f, cz + outDir * 3.0f, width + 7f, 3.0f, 5.4f, 0f, cErangelTrim, 1f, textures.stucco, 0.45f, 0f)
            draw(meshBox, cx, cy + height * 0.5f + 1.9f, cz + outDir * 2.2f, width + 6f, 2.4f, 3.6f, 0f, cErangelTrim, 1f, textures.stucco, 0.45f, 0f)
        } else {
            // Glossy dark glass pane
            draw(meshBox, cx + outDir * 0.8f, cy, cz, 1.4f, height, width, 0f, cErangelGlass, 1f, textures.stucco, 0f, 0.88f)
            if (!highDetail) return
            // Outer iron/wood perimeter frame
            draw(meshBox, cx + outDir * 1.4f, cy + height * 0.5f, cz, 2.2f, 2.2f, width + 3.4f, 0f, cErangelIron, 1f, textures.bark, 0.25f, 0.18f)
            draw(meshBox, cx + outDir * 1.4f, cy - height * 0.5f, cz, 2.2f, 2.2f, width + 3.4f, 0f, cErangelIron, 1f, textures.bark, 0.25f, 0.18f)
            draw(meshBox, cx + outDir * 1.4f, cy, cz - width * 0.5f, 2.2f, height + 2.2f, 2.2f, 0f, cErangelIron, 1f, textures.bark, 0.25f, 0.18f)
            draw(meshBox, cx + outDir * 1.4f, cy, cz + width * 0.5f, 2.2f, height + 2.2f, 2.2f, 0f, cErangelIron, 1f, textures.bark, 0.25f, 0.18f)
            // Cross-bar security mullions
            draw(meshBox, cx + outDir * 1.7f, cy, cz, 1.4f, height, 1.6f, 0f, cErangelIron, 1f, textures.stucco, 0.1f, 0.22f)
            draw(meshBox, cx + outDir * 1.7f, cy, cz, 1.4f, 1.5f, width, 0f, cErangelIron, 1f, textures.stucco, 0.1f, 0.22f)
            // Projecting concrete window sill & brow lintel
            draw(meshBox, cx + outDir * 3.0f, cy - height * 0.5f - 2.0f, cz, 5.4f, 3.0f, width + 7f, 0f, cErangelTrim, 1f, textures.stucco, 0.45f, 0f)
            draw(meshBox, cx + outDir * 2.2f, cy + height * 0.5f + 1.9f, cz, 3.6f, 2.4f, width + 6f, 0f, cErangelTrim, 1f, textures.stucco, 0.45f, 0f)
        }
    }

    private fun setWaveMode(mode: Float) {
        GLES20.glUniform1f(uWaveMode, mode)
        GLES20.glUniform1f(uVsWaveMode, mode)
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
        GLES20.glUniform3f(uMatFx, 0f, 0f, 0f)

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
        GLES20.glUniform3f(uMatFx, 0f, 0f, 0f)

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

    private fun minCornerHeight(x0: Float, z0: Float, x1: Float, z1: Float): Float {
        val mx = (x0 + x1) * 0.5f
        val mz = (z0 + z1) * 0.5f
        var m = terrainHeight(x0, z0)
        m = min(m, terrainHeight(x1, z0))
        m = min(m, terrainHeight(x0, z1))
        m = min(m, terrainHeight(x1, z1))
        m = min(m, terrainHeight(mx, z0))
        m = min(m, terrainHeight(mx, z1))
        m = min(m, terrainHeight(x0, mz))
        m = min(m, terrainHeight(x1, mz))
        return min(m, terrainHeight(mx, mz))
    }

    private fun terrainNormal(x: Float, z: Float, eps: Float = 36f, out: FloatArray) {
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

    private fun pushTerrainVert(v: ArrayList<Float>, x: Float, z: Float, yOff: Float, u: Float, w: Float, nTmp: FloatArray) {
        terrainNormal(x, z, 36f, nTmp)
        v.add(x); v.add(terrainHeight(x, z) + yOff); v.add(z)
        v.add(nTmp[0]); v.add(nTmp[1]); v.add(nTmp[2])
        v.add(u); v.add(w)
    }

    private fun addRoadStripX(
        v: ArrayList<Float>,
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
        v: ArrayList<Float>,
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
        v: ArrayList<Float>,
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
        val v = ArrayList<Float>(16000 * 8)
        val nTmp = FloatArray(3)
        val map = GameConst.MAP
        val roadY = GameConst.ROAD_EW_Y
        val bikX = GameConst.ROAD_BIKRAMGANJ_X
        val gorX = GameConst.ROAD_GORARI_X
        val yOff = 1.3f
        val uv = 0.008f
        addRoadStripX(v, roadY, 77f, yOff, 220f, map - 220f, 56f, uv, 2, nTmp)
        addRoadStripZ(v, bikX, 77f, yOff, 220f, map - 220f, 56f, uv, 2, nTmp)
        addRoadStripZ(v, gorX, 63f, yOff, 220f, map - 220f, 56f, uv, 2, nTmp)
        return uploadMesh(v.toFloatArray())
    }

    private fun makeRoadAsphaltMesh(): GpuMesh {
        val v = ArrayList<Float>(22000 * 8)
        val nTmp = FloatArray(3)
        val map = GameConst.MAP
        val roadY = GameConst.ROAD_EW_Y
        val bikX = GameConst.ROAD_BIKRAMGANJ_X
        val gorX = GameConst.ROAD_GORARI_X
        val yOff = 1.9f
        val uv = 0.014f
        addRoadStripX(v, roadY, 65f, yOff, 220f, map - 220f, 56f, uv, 2, nTmp)
        addRoadStripZ(v, bikX, 65f, yOff, 220f, map - 220f, 56f, uv, 2, nTmp)
        addRoadStripZ(v, gorX, 52f, yOff, 220f, map - 220f, 56f, uv, 2, nTmp)
        addTerrainDisc(v, bikX, roadY, 160f, yOff + 0.12f, 4, 28, uv, nTmp)
        addTerrainDisc(v, gorX, roadY, 118f, yOff + 0.10f, 3, 24, uv, nTmp)
        return uploadMesh(v.toFloatArray())
    }

    private fun makeRoadLinesMesh(): GpuMesh {
        val v = ArrayList<Float>(10000 * 8)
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
                addRoadStripX(v, roadY, 2.5f, yOff, d - 22f, d + 22f, 22f, uv, 1, nTmp)
            }
            if (abs(d - roadY) > 165f) {
                addRoadStripZ(v, bikX, 2.5f, yOff, d - 22f, d + 22f, 22f, uv, 1, nTmp)
            }
            if (abs(d - roadY) > 125f) {
                addRoadStripZ(v, gorX, 2.0f, yOff, d - 19f, d + 19f, 19f, uv, 1, nTmp)
            }
            d += 115f
        }
        addTerrainDisc(v, bikX, roadY, 52f, yOff + 0.08f, 2, 20, uv, nTmp)
        addTerrainDisc(v, gorX, roadY, 34f, yOff + 0.08f, 2, 16, uv, nTmp)
        return uploadMesh(v.toFloatArray())
    }

    private fun grassHash(seed: Int): Int {
        var h = seed
        h = (h xor (h ushr 16)) * 0x45d9f3b
        h = (h xor (h ushr 16)) * 0x45d9f3b
        return h xor (h ushr 16)
    }

    private fun grassRand01(seed: Int): Float = (grassHash(seed) and 0x7FFFFF).toFloat() / 8388607f

    /**
     * Generates 8x8 static chunks of lush emerald and warm olive-gold 3D grass tufts
     * draped across hills, meadows, and town yards/alleys while avoiding roads and interiors.
     */
    private fun makeGrassChunks() {
        val map = GameConst.MAP
        val roadY = GameConst.ROAD_EW_Y
        val bikX = GameConst.ROAD_BIKRAMGANJ_X
        val gorX = GameConst.ROAD_GORARI_X
        val houses = engine.houses
        val huts = engine.huts
        val nTmp = FloatArray(3)
        val tuftsPerChunk = 175

        for (czIdx in 0 until grassGrid) {
            val zMin = czIdx * grassChunkSpan
            for (cxIdx in 0 until grassGrid) {
                val xMin = cxIdx * grassChunkSpan
                val lush = ArrayList<Float>(tuftsPerChunk * 9 * 8)
                val dry = ArrayList<Float>(tuftsPerChunk * 4 * 8)

                for (i in 0 until tuftsPerChunk) {
                    val baseSeed = (czIdx * 997 + cxIdx * 131) * 4096 + i * 17
                    val gx = xMin + grassRand01(baseSeed + 1) * grassChunkSpan
                    val gz = zMin + grassRand01(baseSeed + 2) * grassChunkSpan

                    val edgeDist = min(min(gx, map - gx), min(gz, map - gz))
                    if (edgeDist < 260f) continue
                    val gy = terrainHeight(gx, gz)
                    if (gy < 12f) continue

                    // Skip asphalt highways & roundabouts
                    if (abs(gz - roadY) < 86f || abs(gx - bikX) < 86f || abs(gx - gorX) < 72f) continue
                    if (hypot(gx - bikX, gz - roadY) < 176f || hypot(gx - gorX, gz - roadY) < 132f) continue

                    // Skip building interiors and foundation aprons
                    var blocked = false
                    for (hi in houses.indices) {
                        val h = houses[hi]
                        if (gx > h.x - 10f && gx < h.x + h.w + 10f && gz > h.y - 10f && gz < h.y + h.h + 10f) {
                            blocked = true; break
                        }
                    }
                    if (blocked) continue
                    for (hi in huts.indices) {
                        val hut = huts[hi]
                        if (gx > hut.x - 8f && gx < hut.x + hut.w + 8f && gz > hut.y - 8f && gz < hut.y + hut.h + 8f) {
                            blocked = true; break
                        }
                    }
                    if (blocked) continue

                    val target = if ((grassHash(baseSeed + 7) and 3) != 0) lush else dry
                    terrainNormal(gx, gz, 36f, nTmp)
                    val baseAng = grassRand01(baseSeed + 3) * 6.2831855f
                    val halfW = 5.0f + grassRand01(baseSeed + 4) * 3.0f
                    val bladeH = 15.0f + grassRand01(baseSeed + 5) * 15.0f
                    val lean = 2.5f + grassRand01(baseSeed + 6) * 3.5f

                    for (bi in 0 until 3) {
                        val ang = baseAng + bi * 1.0471976f
                        val tx = cos(ang); val tz = sin(ang)
                        val flip = if (bi == 1) -1f else 1f
                        val lx = -tz * flip; val lz = tx * flip
                        var nx = nTmp[0] * 0.35f + lx * 0.22f
                        var ny = 0.90f
                        var nz = nTmp[2] * 0.35f + lz * 0.22f
                        val nl = sqrt(nx * nx + ny * ny + nz * nz).let { if (it < 0.0001f) 1f else it }
                        nx /= nl; ny /= nl; nz /= nl

                        // Slight sink below ground so blades never float on curved slopes
                        val yBase = gy - 1.5f
                        target.add(gx - tx * halfW); target.add(yBase); target.add(gz - tz * halfW)
                        target.add(nx); target.add(ny); target.add(nz); target.add(0f); target.add(0f)

                        target.add(gx + tx * halfW); target.add(yBase); target.add(gz + tz * halfW)
                        target.add(nx); target.add(ny); target.add(nz); target.add(1f); target.add(0f)

                        target.add(gx + lx * lean); target.add(gy + bladeH); target.add(gz + lz * lean)
                        target.add(nx); target.add(ny); target.add(nz); target.add(0.5f); target.add(1f)
                    }
                }

                val ci = czIdx * grassGrid + cxIdx
                grassLushChunks[ci] = if (lush.isNotEmpty()) uploadMesh(lush.toFloatArray()) else null
                grassDryChunks[ci] = if (dry.isNotEmpty()) uploadMesh(dry.toFloatArray()) else null
            }
        }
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

    /**
     * Builds a reusable horizontal cylinder mesh centered at the origin along the local Z axis
     * so vehicle tires, alloy rims, and round lamps render genuinely rounded without axis pre-rotation.
     */
    private fun makeWheelMesh(seg: Int, radius: Float, width: Float, uRep: Float = 1f): GpuMesh {
        val v = ArrayList<Float>(seg * 12 * 8)
        val hz = width * 0.5f
        fun push(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, w: Float) {
            v.add(x); v.add(y); v.add(z); v.add(nx); v.add(ny); v.add(nz); v.add(u); v.add(w)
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
        return uploadMesh(v.toFloatArray())
    }

    private fun pushVert(
        out: ArrayList<Float>,
        px: Float, py: Float, pz: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
    ) {
        out.add(px); out.add(py); out.add(pz)
        out.add(nx); out.add(ny); out.add(nz)
        out.add(u); out.add(v)
    }

    /**
     * Generates a procedurally beveled cuboid spanning [-0.5, 0.5]^3 with mitered bevel normals
     * so specular highlights catch every edge cleanly instead of hard 90-degree box seams.
     */
    private fun makeChamferBoxMesh(bevel: Float = 0.16f): GpuMesh {
        val v = ArrayList<Float>(6 * 9 * 6 * 8)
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
        return uploadMesh(v.toFloatArray())
    }

    /**
     * Subdivided UV sphere centered at origin with radius 0.5 (fits [-0.5, 0.5]^3).
     */
    private fun makeSphereMesh(rings: Int, slices: Int): GpuMesh {
        val v = ArrayList<Float>(rings * slices * 6 * 8)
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
        return uploadMesh(v.toFloatArray())
    }

    /**
     * Smooth contoured tactical dome spanning [-0.5, 0.5] in X/Z/Y with capped underside,
     * ideal for ballistic helmets, knee shells, and shoulder armor.
     */
    private fun makeDomeMesh(rings: Int, slices: Int): GpuMesh {
        val v = ArrayList<Float>((rings + 1) * slices * 6 * 8)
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
        return uploadMesh(v.toFloatArray())
    }

    /**
     * Vertical capsule fitting [-0.5, 0.5] in X/Z/Y for phalanges, barrels, grenades, bedrolls, and tracers.
     */
    private fun makeCapsuleMesh(hemiRings: Int, slices: Int): GpuMesh {
        val v = ArrayList<Float>((hemiRings * 2 + 1) * slices * 6 * 8)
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
        return uploadMesh(v.toFloatArray())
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
     * Procedurally displaced faceted boulder mesh resting on y=0..1, radius ~1.0.
     */
    private fun makeBoulderMesh(): GpuMesh {
        val tris = buildIcosphereTris(subdiv = 2)
        val v = ArrayList<Float>(tris.size * 3 * 8)
        fun warp(dx: Float, dy: Float, dz: Float): FloatArray {
            val n1 = sin(dx * 3.5f + dy * 2.3f) * cos(dz * 3.1f - dx * 1.7f)
            val n2 = sin(dz * 6.8f - dy * 5.1f) * sin(dx * 6.1f + dz * 4.4f)
            val rad = 0.86f + 0.24f * abs(n1) + 0.10f * n2
            val px = dx * rad
            val pyRaw = (dy * rad).coerceAtLeast(-0.28f)
            val py = (pyRaw + 0.28f) / 1.38f
            val pz = dz * rad
            return floatArrayOf(px, py.coerceIn(0f, 1.05f), pz)
        }
        for (tri in tris) {
            val p0 = warp(tri[0], tri[1], tri[2])
            val p1 = warp(tri[3], tri[4], tri[5])
            val p2 = warp(tri[6], tri[7], tri[8])
            val ux = p1[0] - p0[0]; val uy = p1[1] - p0[1]; val uz = p1[2] - p0[2]
            val vx = p2[0] - p0[0]; val vy = p2[1] - p0[1]; val vz = p2[2] - p0[2]
            val fnx = uy * vz - uz * vy
            val fny = uz * vx - ux * vz
            val fnz = ux * vy - uy * vx
            val fl = sqrt(fnx * fnx + fny * fny + fnz * fnz).coerceAtLeast(0.0001f)
            val nx = fnx / fl; val ny = fny / fl; val nz = fnz / fl
            pushVert(v, p0[0], p0[1], p0[2], nx, ny, nz, p0[0] * 0.5f + 0.5f, p0[2] * 0.5f + 0.5f)
            pushVert(v, p1[0], p1[1], p1[2], nx, ny, nz, p1[0] * 0.5f + 0.5f, p1[2] * 0.5f + 0.5f)
            pushVert(v, p2[0], p2[1], p2[2], nx, ny, nz, p2[0] * 0.5f + 0.5f, p2[2] * 0.5f + 0.5f)
        }
        return uploadMesh(v.toFloatArray())
    }

    /**
     * Multi-lobed organic foliage cluster mesh (~400 tris) replacing cube canopies & cone bushes.
     */
    private fun makeCanopyMesh(): GpuMesh {
        val tris = buildIcosphereTris(subdiv = 1)
        val lobes = arrayOf(
            floatArrayOf(0.00f, 0.08f, 0.00f, 0.42f),
            floatArrayOf(-0.22f, -0.02f, 0.16f, 0.34f),
            floatArrayOf(0.24f, 0.00f, 0.14f, 0.33f),
            floatArrayOf(0.08f, -0.04f, -0.24f, 0.34f),
            floatArrayOf(-0.14f, 0.14f, -0.14f, 0.31f),
        )
        val v = ArrayList<Float>(lobes.size * tris.size * 3 * 8)
        for (lobe in lobes) {
            val ox = lobe[0]; val oy = lobe[1]; val oz = lobe[2]; val rad = lobe[3]
            for (tri in tris) {
                for (vi in 0 until 3) {
                    val dx = tri[vi * 3]; val dy = tri[vi * 3 + 1]; val dz = tri[vi * 3 + 2]
                    val bump = 1f + 0.12f * sin(dx * 5.2f + dz * 4.1f) * cos(dy * 4.7f)
                    val px = ox + dx * rad * bump
                    val py = oy + dy * rad * 0.88f * bump
                    val pz = oz + dz * rad * bump
                    var nx = dx; var ny = dy + 0.32f; var nz = dz
                    val nl = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
                    nx /= nl; ny /= nl; nz /= nl
                    pushVert(v, px, py, pz, nx, ny, nz, dx * 0.5f + 0.5f, dz * 0.5f + 0.5f)
                }
            }
        }
        return uploadMesh(v.toFloatArray())
    }

    /**
     * Scalloped 3-tier pine crown mesh (y in [0, 1], base radius ~1.0) with layered evergreen boughs.
     */
    private fun makePineCrownMesh(): GpuMesh {
        val seg = 12
        val tiers = arrayOf(
            floatArrayOf(0.00f, 0.44f, 1.00f, 0.24f),
            floatArrayOf(0.28f, 0.72f, 0.78f, 0.18f),
            floatArrayOf(0.54f, 1.00f, 0.54f, 0.00f),
        )
        val v = ArrayList<Float>(tiers.size * seg * 9 * 8)
        for (tier in tiers) {
            val y0 = tier[0]; val y1 = tier[1]; val rb = tier[2]; val rt = tier[3]
            val h = (y1 - y0).coerceAtLeast(0.01f)
            val nySlope = (rb - rt) / h
            for (i in 0 until seg) {
                val a0 = i.toFloat() / seg * 6.2831855f
                val a1 = (i + 1).toFloat() / seg * 6.2831855f
                val bough0 = if (i % 2 == 0) 1.08f else 0.80f
                val bough1 = if ((i + 1) % 2 == 0) 1.08f else 0.80f
                val r0 = rb * bough0; val r1 = rb * bough1
                val rt0 = rt * bough0; val rt1 = rt * bough1
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val nl0 = sqrt(c0 * c0 + nySlope * nySlope + s0 * s0).coerceAtLeast(0.001f)
                val nl1 = sqrt(c1 * c1 + nySlope * nySlope + s1 * s1).coerceAtLeast(0.001f)
                val u0 = i.toFloat() / seg; val u1 = (i + 1).toFloat() / seg

                pushVert(v, c1 * r1, y0, s1 * r1, c1 / nl1, nySlope / nl1, s1 / nl1, u1, 0f)
                pushVert(v, c0 * r0, y0, s0 * r0, c0 / nl0, nySlope / nl0, s0 / nl0, u0, 0f)
                pushVert(v, c0 * rt0, y1, s0 * rt0, c0 / nl0, nySlope / nl0, s0 / nl0, u0, 1f)
                pushVert(v, c1 * r1, y0, s1 * r1, c1 / nl1, nySlope / nl1, s1 / nl1, u1, 0f)
                pushVert(v, c0 * rt0, y1, s0 * rt0, c0 / nl0, nySlope / nl0, s0 / nl0, u0, 1f)
                pushVert(v, c1 * rt1, y1, s1 * rt1, c1 / nl1, nySlope / nl1, s1 / nl1, u1, 1f)

                // Underside bough skirt cap
                pushVert(v, 0f, y0 + 0.03f, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
                pushVert(v, c0 * r0, y0, s0 * r0, 0f, -1f, 0f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f)
                pushVert(v, c1 * r1, y0, s1 * r1, 0f, -1f, 0f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f)
            }
        }
        return uploadMesh(v.toFloatArray())
    }

    /**
     * Tapered procedural tree trunk with flared root buttresses at base (y in [0, 1]).
     */
    private fun makeTrunkMesh(seg: Int): GpuMesh {
        val v = ArrayList<Float>(seg * 12 * 8)
        val rings = arrayOf(
            floatArrayOf(0.00f, 1.50f, 0.22f),
            floatArrayOf(0.28f, 1.00f, 0.06f),
            floatArrayOf(1.00f, 0.72f, 0.03f),
        )
        for (ri in 0 until rings.lastIndex) {
            val y0 = rings[ri][0]; val r0b = rings[ri][1]; val f0 = rings[ri][2]
            val y1 = rings[ri + 1][0]; val r1b = rings[ri + 1][1]; val f1 = rings[ri + 1][2]
            for (i in 0 until seg) {
                val a0 = i.toFloat() / seg * 6.2831855f
                val a1 = (i + 1).toFloat() / seg * 6.2831855f
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val rad0a = r0b * (1f + f0 * cos(a0 * 5f))
                val rad0b = r0b * (1f + f0 * cos(a1 * 5f))
                val rad1a = r1b * (1f + f1 * cos(a0 * 5f))
                val rad1b = r1b * (1f + f1 * cos(a1 * 5f))
                val ny = (r0b - r1b) * 0.35f
                val nl = hypot(1f, ny)
                val u0 = i.toFloat() / seg; val u1 = (i + 1).toFloat() / seg

                pushVert(v, c1 * rad0b, y0, s1 * rad0b, c1 / nl, ny / nl, s1 / nl, u1, y0)
                pushVert(v, c0 * rad0a, y0, s0 * rad0a, c0 / nl, ny / nl, s0 / nl, u0, y0)
                pushVert(v, c0 * rad1a, y1, s0 * rad1a, c0 / nl, ny / nl, s0 / nl, u0, y1)
                pushVert(v, c1 * rad0b, y0, s1 * rad0b, c1 / nl, ny / nl, s1 / nl, u1, y0)
                pushVert(v, c0 * rad1a, y1, s0 * rad1a, c0 / nl, ny / nl, s0 / nl, u0, y1)
                pushVert(v, c1 * rad1b, y1, s1 * rad1b, c1 / nl, ny / nl, s1 / nl, u1, y1)
            }
        }
        return uploadMesh(v.toFloatArray())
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
        val v = ArrayList<Float>(puffs.size * tris.size * 3 * 8)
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
        return uploadMesh(v.toFloatArray())
    }

    /**
     * Ribbed hemispherical supply-drop parachute canopy dome with scalloped gores & rigging cords
     * spanning y in [0, 1], radius 1.0 (anchor point at crate top y=0).
     */
    private fun makeParachuteMesh(): GpuMesh {
        val rings = 6
        val slices = 16
        val v = ArrayList<Float>(rings * slices * 6 * 8 + 8 * 3 * 8)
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
        return uploadMesh(v.toFloatArray())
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

    /**
     * Computes a compact 256x256 RGBA Global Illumination texture encoding:
     *   R = soft terrain + mountain directional sun visibility
     *   G = soft ground-level structure (houses/huts/towers/containers) & tree canopy sun visibility
     *   B = horizon-based Sky View Factor / Ambient Occlusion (valleys & tight alleys darken smoothly)
     *   A = normalized terrain height (for per-pixel contact AO & grass/earth ground-bounce GI)
     * Runs once on GL init or when a match rebuilds the world; zero per-frame CPU/GC cost.
     */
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
                rRaw[idx] = 1f - terrOcc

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
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    companion object {
        private const val TAG = "BattleGroundRenderer"

        private const val SKY_VS =
            "attribute vec3 p;uniform mat4 vp;varying vec3 vDir;" +
            "void main(){vDir=p;gl_Position=vp*vec4(p*100.,1.);}"

        private const val SKY_FS =
            "precision mediump float;varying vec3 vDir;uniform vec3 sun;" +
            "vec3 atmosScatter(vec3 d,vec3 L){" +
            "float h=clamp(d.y,0.0,1.0);float mu=clamp(dot(d,L),-0.99,0.99);" +
            "float pR=0.75*(1.0+mu*mu);float g=0.72;float g2=g*g;" +
            "float denom=max(1.0+g2-2.0*g*mu,0.02);" +
            "float pM=(1.0-g2)/(12.566*denom*sqrt(denom));" +
            "float optHor=exp(-h*3.2);" +
            "vec3 betaR=vec3(0.22,0.50,0.98);" +
            "vec3 rayleigh=betaR*pR*mix(0.66,1.38,optHor);" +
            "vec3 mie=vec3(1.00,0.98,0.92)*(pM*0.28*(0.35+0.65*optHor));" +
            "vec3 hor=mix(vec3(0.66,0.85,0.98),vec3(0.95,0.97,1.00),pow(max(mu*0.5+0.5,0.001),3.0)*0.36);" +
            "vec3 zen=vec3(0.16,0.48,0.92);" +
            "return mix(hor,zen,smoothstep(0.0,0.60,h))*0.78+rayleigh*0.36+mie;}" +
            "void main(){vec3 d=normalize(vDir);vec3 L=normalize(sun);" +
            "vec3 sky=atmosScatter(d,L);" +
            "float sd=max(dot(d,L),0.001);" +
            "sky+=vec3(1.0,0.99,0.94)*smoothstep(0.9962,0.9986,sd)*2.0;" +
            "vec3 x=clamp(sky,0.0,12.0);sky=(x*(2.51*x+0.03))/(x*(2.43*x+0.59)+0.14);" +
            "gl_FragColor=vec4(sky,1.0);}"

        private const val WORLD_VS =
            "attribute vec3 p,n;attribute vec2 uv,aBone,aWeight;uniform mat4 vp,m;uniform mat3 nMat;" +
            "uniform vec3 uVsEye;uniform float uMapSize,uVsTime,uVsWaveMode,uVsSkinMode;uniform vec4 uDqR[14],uDqD[14];" +
            "varying vec3 vn,vToEye;varying vec2 vuv,vGiUv,vRippleUv;varying float vWorldY,vDist;" +
            "void main(){" +
            "vec3 lp=p;vec3 ln=n;" +
            "if(uVsSkinMode>0.5){" +
            "int b0=int(clamp(aBone.x,0.0,13.0)+0.5);int b1=int(clamp(aBone.y,0.0,13.0)+0.5);" +
            "vec4 r0=uDqR[b0];vec4 d0=uDqD[b0];vec4 r1=uDqR[b1];vec4 d1=uDqD[b1];" +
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
            "}else if(uVsWaveMode>1.5){" +
            "float tip=clamp(uv.y,0.0,1.0);float bend=tip*tip;" +
            "float gust=sin(w.x*0.0042+w.z*0.0028+uVsTime*2.05)+cos(w.x*0.0095-w.z*0.0052+uVsTime*3.15)*0.45;" +
            "w.x+=gust*8.5*bend;w.z+=gust*4.6*bend;w.y-=abs(gust)*1.8*bend;}" +
            "vec3 ev=uVsEye-w.xyz;vToEye=ev*0.004;vDist=clamp(length(ev),0.0,14000.0);" +
            "vWorldY=w.y;vn=wn;vuv=uv;vRippleUv=(w.xz-uMapSize*0.5)*0.005;" +
            "vGiUv=clamp(w.xz/uMapSize,0.002,0.998);gl_Position=vp*w;}"

        private const val WORLD_FS =
            "precision mediump float;varying vec3 vn,vToEye;varying vec2 vuv,vGiUv,vRippleUv;varying float vWorldY,vDist;" +
            "uniform vec3 col,sun,uMatFx;uniform float alpha,texMix,spec,uMetal,uRough,uCoat,zoneFx,uTime,uWaveMode;" +
            "uniform sampler2D tex,giTex,uRoughTex;" +
            "vec3 atmosScatter(vec3 d,vec3 L){" +
            "float h=clamp(d.y,0.0,1.0);float mu=clamp(dot(d,L),-0.99,0.99);" +
            "float pR=0.75*(1.0+mu*mu);float g=0.72;float g2=g*g;" +
            "float denom=max(1.0+g2-2.0*g*mu,0.02);" +
            "float pM=(1.0-g2)/(12.566*denom*sqrt(denom));" +
            "float optHor=exp(-h*3.2);" +
            "vec3 betaR=vec3(0.22,0.50,0.98);" +
            "vec3 rayleigh=betaR*pR*mix(0.66,1.38,optHor);" +
            "vec3 mie=vec3(1.00,0.98,0.92)*(pM*0.28*(0.35+0.65*optHor));" +
            "vec3 hor=mix(vec3(0.66,0.85,0.98),vec3(0.95,0.97,1.00),pow(max(mu*0.5+0.5,0.001),3.0)*0.36);" +
            "vec3 zen=vec3(0.16,0.48,0.92);" +
            "return mix(hor,zen,smoothstep(0.0,0.60,h))*0.78+rayleigh*0.36+mie;}" +
            "vec3 envSky(vec3 R,vec3 L,float r){" +
            "float h=clamp(R.y,0.0,1.0);" +
            "vec3 sky=mix(vec3(0.68,0.86,0.98),vec3(0.18,0.50,0.94),smoothstep(0.0,0.62,h));" +
            "float sd=max(dot(R,L),0.001);" +
            "sky+=vec3(1.0,0.98,0.92)*pow(sd,mix(42.0,4.5,r))*mix(1.30,0.20,r);" +
            "vec3 gnd=mix(vec3(0.28,0.40,0.20),sky*0.58,smoothstep(-0.35,0.05,R.y));" +
            "vec3 env=mix(gnd,sky,smoothstep(-0.08,0.10,R.y));" +
            "return mix(env,vec3(0.58,0.66,0.72),r*0.52);}" +
            "void main(){" +
            "if(zoneFx>0.5){" +
            "float w=sin(vuv.x*28.0+uTime*2.2)*0.5+0.5;" +
            "float s=sin(vWorldY*0.14-uTime*4.5)*0.5+0.5;" +
            "float bg=pow(clamp(1.0-vuv.y,0.0,1.0)+0.001,3.0)*0.55;" +
            "float a=clamp(alpha*(0.45+0.35*s+0.25*w)+bg,0.10,0.88);" +
            "vec3 z=mix(col,vec3(0.95,0.98,1.0),bg*0.65+w*0.18);" +
            "gl_FragColor=vec4(z,a);return;}" +
            "vec4 gi=texture2D(giTex,vGiUv);" +
            "float terrainH=gi.a*500.0;float hAbove=max(vWorldY-terrainH,0.0);" +
            "float nLen=max(length(vn),0.0001);vec3 N=vn/nLen;" +
            "vec3 L=normalize(sun);float vLen=max(length(vToEye),0.0001);vec3 V=vToEye/vLen;" +
            "vec4 rm=texture2D(uRoughTex,vuv);" +
            "vec3 albedo=col;vec3 tc=texture2D(tex,vuv).rgb;albedo=mix(albedo,albedo*(tc*1.38),texMix);" +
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
            "float roughSel=mix(rm.g,rm.r,step(0.76,uRough));" +
            "roughSel=mix(roughSel,rm.b,uMetal);" +
            "r=clamp(uRough*(0.72+0.56*roughSel),0.10,0.98);" +
            "albedo*=mix(0.86,1.04,rm.a);}" +
            "vec3 H=normalize(L+V+vec3(0.0001));" +
            "float rawNdotL=dot(N,L);float NdotL=max(rawNdotL,0.0);" +
            "float NdotV=max(dot(N,V),0.001);float NdotH=max(dot(N,H),0.0);float VdotH=max(dot(V,H),0.0);" +
            "float isIsland=smoothstep(3.0,22.0,terrainH)*(1.0-isOcean);" +
            "float terrVis=mix(1.0,gi.r,isIsland*(1.0-smoothstep(260.0,560.0,hAbove)));" +
            "float structVis=mix(1.0,gi.g,isIsland*(1.0-smoothstep(62.0,128.0,hAbove)));" +
            "float sunVis=min(terrVis,structVis);" +
            "float aoSky=mix(1.0,gi.b,isIsland*(1.0-smoothstep(140.0,320.0,hAbove)));" +
            "float contactAo=mix(0.74,1.0,smoothstep(0.0,26.0,hAbove));" +
            "float ao=mix(1.0,aoSky*contactAo,isIsland);" +
            "float a=r*r;float a2=a*a;" +
            "float denom=NdotH*NdotH*(a2-1.0)+1.0;" +
            "float D=a2/(3.14159*denom*denom+0.0001);" +
            "float k=(r+1.0)*(r+1.0)*0.125;" +
            "float G=(NdotV/(NdotV*(1.0-k)+k))*(NdotL/(NdotL*(1.0-k)+k));" +
            "vec3 F0=mix(vec3(0.04),albedo,uMetal);" +
            "float fresPow=pow(max(1.0-VdotH,0.001),5.0);" +
            "vec3 F=F0+(1.0-F0)*fresPow;" +
            "vec3 specBrdf=(D*G*F)/(4.0*NdotV*NdotL+0.001);" +
            "vec3 kD=(vec3(1.0)-F)*(1.0-uMetal);" +
            "vec3 sunCol=vec3(1.58,1.54,1.46);" +
            "float wrapDiff=mix(NdotL,max((rawNdotL+0.30)/1.30,0.0),smoothstep(0.62,0.96,r)*0.36);" +
            "vec3 directDiff=sunCol*wrapDiff*mix(0.26,1.0,sunVis);" +
            "vec2 nXZ=N.xz;float nXZl=max(length(nXZ),0.0001);" +
            "vec2 lXZ=L.xz;float lXZl=max(length(lXZ),0.0001);" +
            "float sunAz=clamp(dot(nXZ/nXZl,lXZ/lXZl)*0.5+0.5,0.0,1.0);" +
            "vec3 skyBounce=mix(vec3(0.48,0.72,0.98),vec3(0.86,0.93,1.00),sunAz*0.35);" +
            "float nearGnd=exp(-hAbove*0.018)*isIsland;" +
            "float gndSun=mix(0.36,1.0,terrVis*0.78+structVis*0.22);" +
            "vec3 gndBounce=mix(vec3(0.30,0.44,0.20),vec3(0.62,0.54,0.36),0.36)*gndSun*(0.58+0.54*nearGnd);" +
            "float bounceMask=(1.0-sunVis*0.65)*clamp(1.0-abs(N.y)*0.55,0.35,1.0)*isIsland;" +
            "vec3 wallBounce=vec3(0.88,0.85,0.78)*bounceMask*(0.16*gi.b);" +
            "float hemi=N.y*0.5+0.5;" +
            "vec3 giIrr=mix(gndBounce,skyBounce*0.92,hemi)*ao+wallBounce;" +
            "vec3 R=reflect(-V,N);" +
            "float nvPow=pow(max(1.0-NdotV,0.001),5.0);" +
            "vec3 envF=F0+(max(vec3(1.0-r),F0)-F0)*nvPow;" +
            "vec3 iblBase=envSky(R,L,r);" +
            "vec3 ibl=iblBase*envF*(1.0-r*0.35)*mix(0.50,1.0,ao);" +
            "float specVis=mix(0.18,1.0,sunVis);" +
            "vec3 lit=kD*albedo*(giIrr+directDiff*0.95)+specBrdf*sunCol*NdotL*specVis*0.96+ibl;" +
            "if(uMatFx.x>0.01){" +
            "float sssWrap=max((rawNdotL+0.55)/1.55,0.0);" +
            "float backLight=pow(clamp(dot(V,-L)*0.5+0.5,0.001,1.0),3.0)*0.45;" +
            "float scatterMask=clamp(1.0-abs(rawNdotL),0.0,1.0);" +
            "vec3 sssTint=mix(vec3(0.96,0.34,0.22),vec3(1.0,0.68,0.44),NdotL);" +
            "lit+=albedo*sssTint*(sssWrap*0.28*scatterMask+backLight)*(uMatFx.x*(0.35+0.65*sunVis));}" +
            "if(uMatFx.y>0.01){" +
            "vec3 upRef=abs(N.y)<0.92?vec3(0.0,1.0,0.0):vec3(1.0,0.0,0.0);" +
            "vec3 T=normalize(cross(upRef,N));vec3 B=cross(N,T);" +
            "float td=dot(T,H);float bd=dot(B,H);" +
            "float anisoLobe=exp(-clamp((td*td)*55.0+(bd*bd)*8.0,0.0,32.0));" +
            "float velvet=pow(max(1.0-NdotV,0.001),2.4)*(0.35+0.65*NdotL);" +
            "lit+=(albedo*0.55+vec3(0.45))*sunCol*(anisoLobe*0.20*NdotL*specVis+velvet*0.26*(0.40+0.60*sunVis))*uMatFx.y;}" +
            "if(uMatFx.z>0.01){" +
            "float rimF=pow(max(1.0-NdotV,0.001),3.2);" +
            "float rimSun=clamp(dot(V,-L)*0.35+0.65,0.25,1.0);" +
            "vec3 rimCol=mix(vec3(0.62,0.82,1.0),vec3(1.0,0.97,0.90),clamp(rawNdotL*0.5+0.5,0.0,1.0));" +
            "lit+=rimCol*rimF*rimSun*uMatFx.z*(0.42+0.58*ao);}" +
            "if(uWaveMode>1.5){" +
            "float sss=pow(max(dot(-V,L),0.001),3.0)*clamp(vuv.y,0.0,1.0)*0.45;" +
            "lit+=albedo*vec3(1.18,1.08,0.62)*sss*(0.40+0.60*sunVis);}" +
            "if(uCoat>0.01){" +
            "float ca=0.0049;float cDen=NdotH*NdotH*(ca-1.0)+1.0;" +
            "float cD=ca/(3.14159*cDen*cDen+0.0001);" +
            "float cF=0.04+0.96*nvPow;" +
            "vec3 coatSpec=vec3(cD*0.32*cF)*sunCol*NdotL*specVis+iblBase*cF*0.85*mix(0.45,1.0,ao);" +
            "lit=mix(lit,lit*0.94,uCoat*0.35)+coatSpec*uCoat;}" +
            "if(vDist>1100.0){" +
            "vec3 scatter=atmosScatter(-V,L);" +
            "float dist=clamp(vDist-1100.0,0.0,12000.0);" +
            "vec3 trans=exp(-dist/vec3(6800.0,5400.0,4200.0));" +
            "lit=lit*trans+scatter*(vec3(1.0)-trans);}" +
            "vec3 x=clamp(lit,0.0,12.0);lit=(x*(2.51*x+0.03))/(x*(2.43*x+0.59)+0.14);" +
            "gl_FragColor=vec4(lit,alpha);}"
    }
}
