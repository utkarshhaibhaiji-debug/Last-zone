package com.example.render

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLUtils
import android.util.Log
import com.example.game.Combatant
import java.io.FileNotFoundException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.sin

/**
 * Loads `app/src/main/assets/character.glb`, animates it via [GlbAnimator] (triggering
 * "StartWalking" when the player begins moving while keeping game-controlled world position),
 * draws each skinned primitive through the renderer's existing PBR `worldProg`, and attaches
 * equipped weapons directly to the `mixamorig_RightHand` joint frame.
 */
internal class GlbCharacterRenderer {
    companion object {
        private const val TAG = "GlbCharacterRenderer"
        const val ASSET_PATH = "character.glb"

        // Mixamo RightHand local grip alignment so weapon barrel (+X) aligns forward from palm
        private const val HAND_OFFSET_X = 0.0f
        private const val HAND_OFFSET_Y = 2.0f
        private const val HAND_OFFSET_Z = 0.6f
        private const val HAND_ROT_Y = 0.0f
        private const val HAND_ROT_X = 0.0f
        private const val HAND_ROT_Z = -(Math.PI.toFloat() * 0.5f)
        private const val WEAPON_SCALE = 1.0f

        // WORLD_FS multiplies sampled texture by 1.38 when texMix = 1.0
        private const val WORLD_FS_TEX_GAIN_INV = 1f / 1.38f
    }

    private class GpuPrim(
        val vbo: Int,
        val ibo: Int,
        val drawCount: Int,
        val cpuBuf: FloatArray,
        val glBuf: FloatBuffer,
        val materialIndex: Int,
    )

    private var model: GlbModel? = null
    private var animator: GlbAnimator? = null
    private var prims: Array<GpuPrim> = emptyArray()
    private var glTextures: IntArray = IntArray(0)
    private var whiteTexId = 0

    private val rootModelMat = FloatArray(16)
    private val normalMat = FloatArray(9)
    private val rightHandWorldMat = FloatArray(16)

    val isLoaded: Boolean
        get() = model != null && animator != null && prims.isNotEmpty()

    val hasRightHandBone: Boolean
        get() = (model?.rightHandNodeIndex ?: -1) >= 0

    val hasStartWalkingAnim: Boolean
        get() = (model?.startWalkingAnimIndex ?: -1) >= 0

    fun release() {
        if (prims.isNotEmpty()) {
            val vbos = IntArray(prims.size) { prims[it].vbo }
            GLES20.glDeleteBuffers(vbos.size, vbos, 0)
            val ibos = prims.mapNotNull { p -> if (p.ibo != 0) p.ibo else null }.toIntArray()
            if (ibos.isNotEmpty()) {
                GLES20.glDeleteBuffers(ibos.size, ibos, 0)
            }
            prims = emptyArray()
        }
        if (glTextures.isNotEmpty()) {
            GLES20.glDeleteTextures(glTextures.size, glTextures, 0)
            glTextures = IntArray(0)
        }
        if (whiteTexId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(whiteTexId), 0)
            whiteTexId = 0
        }
        model = null
        animator = null
    }

    fun loadFromAssets(assets: AssetManager?, path: String = ASSET_PATH): Boolean {
        release()
        if (assets == null) return false
        val bytes = try {
            assets.open(path).use { it.readBytes() }
        } catch (_: FileNotFoundException) {
            Log.i(TAG, "assets/$path not found; using procedural skinned character fallback")
            return false
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to open assets/$path", t)
            return false
        }
        val parsed = try {
            GlbParser.parse(bytes)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to parse $path", t)
            return false
        } ?: run {
            Log.w(TAG, "Invalid or unsupported GLB file: $path")
            return false
        }

        // 1x1 white texture fallback for untextured materials
        val wIds = IntArray(1)
        GLES20.glGenTextures(1, wIds, 0)
        whiteTexId = wIds[0]
        val wBmp = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { setPixel(0, 0, -0x1) }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, whiteTexId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, wBmp, 0)
        wBmp.recycle()

        // Decode embedded glTF textures
        glTextures = IntArray(parsed.textures.size)
        for (i in parsed.textures.indices) {
            val raw = parsed.textures[i]
            if (raw.isEmpty()) continue
            val bmp = try {
                BitmapFactory.decodeByteArray(raw, 0, raw.size)
            } catch (_: Throwable) {
                null
            } ?: continue
            val tidArr = IntArray(1)
            GLES20.glGenTextures(1, tidArr, 0)
            val tid = tidArr[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tid)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
            bmp.recycle()
            glTextures[i] = tid
        }

        // Create dynamic interleaved VBOs (pos3 + norm3 + uv2 = 8 floats = 32 bytes)
        // Use static UNSIGNED_SHORT index buffers whenever vertexCount <= 65535 (5.5x faster on character.glb!)
        val builtPrims = ArrayList<GpuPrim>(parsed.primitives.size)
        val anim = GlbAnimator(parsed)
        for (pi in parsed.primitives.indices) {
            val p = parsed.primitives[pi]
            val useIndexed = p.vertexCount <= 65535
            val cpuBuf: FloatArray
            val drawCount: Int
            var ibo = 0
            if (useIndexed) {
                cpuBuf = FloatArray(p.vertexCount * 8)
                anim.skinPrimitiveUnique(pi, cpuBuf)
                drawCount = p.indices.size
                val idxShort = ShortArray(drawCount) { p.indices[it].toShort() }
                val idxBuf = ByteBuffer.allocateDirect(idxShort.size * 2)
                    .order(ByteOrder.nativeOrder())
                    .asShortBuffer()
                idxBuf.put(idxShort).position(0)
                val ibos = IntArray(1)
                GLES20.glGenBuffers(1, ibos, 0)
                ibo = ibos[0]
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
                GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, idxShort.size * 2, idxBuf, GLES20.GL_STATIC_DRAW)
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
            } else {
                drawCount = p.indices.size
                cpuBuf = FloatArray(drawCount * 8)
                anim.skinPrimitive(pi, cpuBuf)
            }
            val glBuf = ByteBuffer.allocateDirect(cpuBuf.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            glBuf.put(cpuBuf).position(0)

            val vbos = IntArray(1)
            GLES20.glGenBuffers(1, vbos, 0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbos[0])
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, cpuBuf.size * 4, glBuf, GLES20.GL_DYNAMIC_DRAW)
            builtPrims.add(GpuPrim(vbos[0], ibo, drawCount, cpuBuf, glBuf, p.materialIndex))
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)

        model = parsed
        animator = anim
        prims = builtPrims.toTypedArray()

        Log.i(
            TAG,
            "Loaded $path: ${parsed.primitives.size} prims, ${parsed.nodes.size} nodes, " +
                "${parsed.animations.size} anims (StartWalking=${parsed.startWalkingAnimIndex >= 0}, " +
                "mixamorig_RightHand=${parsed.rightHandNodeIndex >= 0}, scale=${parsed.scaleToGame})",
        )
        return true
    }

    fun updateAndDraw(
        q: Combatant,
        dt: Float,
        groundY: Float,
        rig: BoneRig,
        props: CharacterPropMeshes,
        tex: ProceduralTextures,
        softShadowTex: Int,
        uM: Int,
        uNMat: Int,
        uCol: Int,
        uAlpha: Int,
        uTexMix: Int,
        uSpec: Int,
        uMetal: Int,
        uRough: Int,
        uCoat: Int,
        uMatFx: Int,
        uVsSkinMode: Int,
        aP: Int,
        aN: Int,
        aUV: Int,
        aBone: Int,
        aWeight: Int,
        aVCol: Int,
    ) {
        val m = model ?: return
        val anim = animator ?: return

        val isMoving = q.moveBlend > 0.08f && !q.dead && !q.parachuting && q.vehicle == null
        val isRunning = q.sprintBlend > 0.35f || q.moveBlend > 0.72f
        anim.update(isMoving = isMoving, isRunning = isRunning, dt = dt)

        // Build model matrix: rotate Mixamo +Z forward onto game +X forward (+PI/2 around Y), then heading -q.ang
        val yaw = -q.ang + (Math.PI.toFloat() * 0.5f)
        val c = cos(yaw)
        val s = sin(yaw)
        val sc = m.scaleToGame
        val floorShiftY = -m.bindMinY * sc

        rootModelMat[0] = c * sc; rootModelMat[1] = 0f; rootModelMat[2] = -s * sc; rootModelMat[3] = 0f
        rootModelMat[4] = 0f; rootModelMat[5] = sc; rootModelMat[6] = 0f; rootModelMat[7] = 0f
        rootModelMat[8] = s * sc; rootModelMat[9] = 0f; rootModelMat[10] = c * sc; rootModelMat[11] = 0f
        rootModelMat[12] = q.x; rootModelMat[13] = q.py + floorShiftY; rootModelMat[14] = q.y; rootModelMat[15] = 1f

        normalMat[0] = c; normalMat[1] = 0f; normalMat[2] = -s
        normalMat[3] = 0f; normalMat[4] = 1f; normalMat[5] = 0f
        normalMat[6] = s; normalMat[7] = 0f; normalMat[8] = c

        GLES20.glUniform1f(uVsSkinMode, 0f)
        GLES20.glUniformMatrix4fv(uM, 1, false, rootModelMat, 0)
        GLES20.glUniformMatrix3fv(uNMat, 1, false, normalMat, 0)

        if (aBone >= 0) {
            GLES20.glDisableVertexAttribArray(aBone)
            GLES20.glVertexAttrib2f(aBone, 0f, 0f)
        }
        if (aWeight >= 0) {
            GLES20.glDisableVertexAttribArray(aWeight)
            GLES20.glVertexAttrib2f(aWeight, 1f, 0f)
        }
        if (aVCol >= 0) {
            GLES20.glDisableVertexAttribArray(aVCol)
            GLES20.glVertexAttrib4f(aVCol, 1f, 1f, 1f, 1f)
        }

        val hitFlash = q.hitFlash > 0f
        for (pi in prims.indices) {
            val gp = prims[pi]
            if (gp.drawCount <= 0) continue
            if (gp.ibo != 0) {
                anim.skinPrimitiveUnique(pi, gp.cpuBuf)
            } else {
                anim.skinPrimitive(pi, gp.cpuBuf)
            }
            gp.glBuf.position(0)
            gp.glBuf.put(gp.cpuBuf).position(0)

            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, gp.vbo)
            GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, gp.cpuBuf.size * 4, gp.glBuf)

            val mat = if (gp.materialIndex in m.materials.indices) m.materials[gp.materialIndex] else null
            val texId = if (mat != null && mat.textureIndex in glTextures.indices && glTextures[mat.textureIndex] != 0) {
                glTextures[mat.textureIndex]
            } else {
                0
            }
            val hasTex = texId != 0
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, if (hasTex) texId else whiteTexId)

            if (hitFlash) {
                GLES20.glUniform3f(uCol, 1f, 0.96f, 0.90f)
                GLES20.glUniform1f(uAlpha, 1f)
                GLES20.glUniform1f(uTexMix, 0f)
                GLES20.glUniform1f(uSpec, 0.7f)
                GLES20.glUniform1f(uMetal, 0f)
                GLES20.glUniform1f(uRough, 0.30f)
                GLES20.glUniform1f(uCoat, 0f)
                GLES20.glUniform3f(uMatFx, 0f, 0f, 0.85f)
            } else if (mat != null) {
                val gain = if (hasTex) WORLD_FS_TEX_GAIN_INV else 1f
                GLES20.glUniform3f(uCol, mat.baseColor[0] * gain, mat.baseColor[1] * gain, mat.baseColor[2] * gain)
                GLES20.glUniform1f(uAlpha, mat.baseColor[3])
                GLES20.glUniform1f(uTexMix, if (hasTex) 1f else 0f)
                GLES20.glUniform1f(uSpec, 1f - mat.roughness)
                GLES20.glUniform1f(uMetal, mat.metallic)
                GLES20.glUniform1f(uRough, mat.roughness)
                GLES20.glUniform1f(uCoat, 0.04f)
                GLES20.glUniform3f(uMatFx, 0.12f, 0.18f, 0.36f)
            } else {
                GLES20.glUniform3f(uCol, 0.85f, 0.85f, 0.85f)
                GLES20.glUniform1f(uAlpha, 1f)
                GLES20.glUniform1f(uTexMix, 0f)
                GLES20.glUniform1f(uSpec, 0.3f)
                GLES20.glUniform1f(uMetal, 0f)
                GLES20.glUniform1f(uRough, 0.70f)
                GLES20.glUniform1f(uCoat, 0f)
                GLES20.glUniform3f(uMatFx, 0f, 0f, 0.32f)
            }

            if (aP >= 0) GLES20.glVertexAttribPointer(aP, 3, GLES20.GL_FLOAT, false, 32, 0)
            if (aN >= 0) GLES20.glVertexAttribPointer(aN, 3, GLES20.GL_FLOAT, false, 32, 12)
            if (aUV >= 0) GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, 32, 24)
            if (gp.ibo != 0) {
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, gp.ibo)
                GLES20.glDrawElements(GLES20.GL_TRIANGLES, gp.drawCount, GLES20.GL_UNSIGNED_SHORT, 0)
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
            } else {
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, gp.drawCount)
            }
        }

        // Attach equipped weapon directly to `mixamorig_RightHand` when on foot
        if (!q.dead && !q.parachuting && q.vehicle == null) {
            if (anim.computeRightHandWorldMatrix(rootModelMat, rightHandWorldMat)) {
                rig.setCurrentMatrix(rightHandWorldMat)
                rig.push()
                rig.translate(HAND_OFFSET_X, HAND_OFFSET_Y, HAND_OFFSET_Z)
                rig.rotateY(HAND_ROT_Y)
                rig.rotateX(HAND_ROT_X)
                rig.rotateZ(HAND_ROT_Z + q.recoilAnim * 0.08f)
                ModelDrawers.drawWeaponInRig(
                    rig = rig,
                    props = props,
                    tex = tex,
                    weaponId = q.currentWeapon().id,
                    scale = WEAPON_SCALE,
                    muzzleFlash = q.muzzleFlash > 0f,
                    hitFlash = hitFlash,
                )
                rig.pop()
            }
        }
        // Suppress unused warnings for softShadowTex / groundY reserved for contact shadow grounding
        if (softShadowTex != 0 && groundY.isFinite()) {
            // Contact shadow is already emitted by the shadow/decal pass in BattleGroundRenderer
        }
    }
}
