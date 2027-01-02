package com.example.render

import com.example.game.GameConst
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal class GlbNode(
    val index: Int,
    val name: String,
    val children: IntArray,
    val parent: Int,
    val baseT: FloatArray, // tx, ty, tz
    val baseR: FloatArray, // qx, qy, qz, qw
    val baseS: FloatArray, // sx, sy, sz
    val meshIndex: Int,
    val skinIndex: Int,
)

internal class GlbSkin(
    val joints: IntArray,
    val inverseBindMatrices: FloatArray, // joints.size * 16 column-major
    val skeletonRootNode: Int,
)

internal class GlbMaterial(
    val name: String,
    val baseColor: FloatArray, // r, g, b, a
    val metallic: Float,
    val roughness: Float,
    val textureIndex: Int, // -1 if none
)

internal class GlbPrimitive(
    val meshNodeIndex: Int,
    val skinIndex: Int,
    val materialIndex: Int,
    val vertexCount: Int,
    val positions: FloatArray, // vertexCount * 3
    val normals: FloatArray,   // vertexCount * 3
    val uvs: FloatArray,       // vertexCount * 2
    val joints: IntArray?,     // vertexCount * 4 (indices into skin.joints)
    val weights: FloatArray?,  // vertexCount * 4 (normalized)
    val indices: IntArray,     // triangle list (size = triangleCount * 3)
    val hasNormals: Boolean,
)

internal enum class GlbAnimPath { TRANSLATION, ROTATION, SCALE }
internal enum class GlbInterp { STEP, LINEAR, CUBICSPLINE }

internal class GlbAnimSampler(
    val times: FloatArray,
    val values: FloatArray,
    val components: Int, // 3 for T/S, 4 for R
    val interpolation: GlbInterp,
)

internal class GlbAnimChannel(
    val targetNode: Int,
    val path: GlbAnimPath,
    val sampler: GlbAnimSampler,
)

internal class GlbAnimation(
    val name: String,
    val duration: Float,
    val channels: List<GlbAnimChannel>,
)

internal class GlbModel(
    val nodes: List<GlbNode>,
    val rootNodes: IntArray,
    val skins: List<GlbSkin>,
    val materials: List<GlbMaterial>,
    val textures: List<ByteArray>, // encoded PNG/JPEG bytes per glTF texture index
    val primitives: List<GlbPrimitive>,
    val animations: List<GlbAnimation>,
    val rightHandNodeIndex: Int,
    val hipsNodeIndex: Int,
    val spineNodeIndex: Int = -1,
    val spine1NodeIndex: Int = -1,
    val spine2NodeIndex: Int = -1,
    val neckNodeIndex: Int = -1,
    val headNodeIndex: Int = -1,
    val leftShoulderNodeIndex: Int = -1,
    val leftArmNodeIndex: Int = -1,
    val leftForeArmNodeIndex: Int = -1,
    val leftHandNodeIndex: Int = -1,
    val rightShoulderNodeIndex: Int = -1,
    val rightArmNodeIndex: Int = -1,
    val rightForeArmNodeIndex: Int = -1,
    val leftUpLegNodeIndex: Int = -1,
    val leftLegNodeIndex: Int = -1,
    val leftFootNodeIndex: Int = -1,
    val rightUpLegNodeIndex: Int = -1,
    val rightLegNodeIndex: Int = -1,
    val rightFootNodeIndex: Int = -1,
    val startWalkingAnimIndex: Int,
    val idleAnimIndex: Int,
    val walkAnimIndex: Int,
    val runAnimIndex: Int,
    val bindMinY: Float,
    val bindHeight: Float,
    val scaleToGame: Float,
)

internal enum class GlbPoseMode {
    ON_FOOT,
    VEHICLE,
    SKYDIVING,
    PARACHUTE,
    DEAD,
}

/**
 * Target pose and limb IK goals in GLB model space (origin at seated hips,
 * +X = character left, +Y = up, +Z = character forward, meters).
 */
internal class GlbVehiclePoseSpec {
    var handLX: Float = 0f; var handLY: Float = 0f; var handLZ: Float = 0f
    var handRX: Float = 0f; var handRY: Float = 0f; var handRZ: Float = 0f
    var footLX: Float = 0f; var footLY: Float = 0f; var footLZ: Float = 0f
    var footRX: Float = 0f; var footRY: Float = 0f; var footRZ: Float = 0f
    var torsoPitch: Float = 0f // +forward lean (around +X)
    var torsoRoll: Float = 0f  // +lean right (around +Z)
    var torsoYaw: Float = 0f   // +turn left (around +Y)
    var headYaw: Float = 0f    // +turn left (around +Y)
    var clavicleReach: Float = 0.0f // subtle forward shoulder reach (0..1)
}

/**
 * Pure Kotlin binary glTF 2.0 (.glb) parser supporting skeletal rigs, inverse bind matrices,
 * embedded textures, and TRS keyframe animations (STEP / LINEAR / CUBICSPLINE).
 * Keeps zero Android GL dependencies so it can be unit-tested on the JVM with Robolectric.
 */
internal object GlbParser {
    private const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val GLB_VERSION = 2
    private const val CHUNK_JSON = 0x4E4F534A // "JSON"
    private const val CHUNK_BIN = 0x004E4942  // "BIN\0"

    private const val COMP_BYTE = 5120
    private const val COMP_UBYTE = 5121
    private const val COMP_SHORT = 5122
    private const val COMP_USHORT = 5123
    private const val COMP_UINT = 5125
    private const val COMP_FLOAT = 5126

    fun parse(bytes: ByteArray): GlbModel? {
        if (bytes.size < 20) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.int
        val version = buf.int
        val totalLen = buf.int
        if (magic != GLB_MAGIC || version != GLB_VERSION || totalLen > bytes.size) return null

        var jsonStr: String? = null
        var binBytes: ByteArray? = null
        while (buf.remaining() >= 8) {
            val chunkLen = buf.int
            val chunkType = buf.int
            if (chunkLen < 0 || chunkLen > buf.remaining()) return null
            val pos = buf.position()
            when (chunkType) {
                CHUNK_JSON -> jsonStr = String(bytes, pos, chunkLen, Charsets.UTF_8)
                CHUNK_BIN -> binBytes = bytes.copyOfRange(pos, pos + chunkLen)
            }
            buf.position(pos + chunkLen)
        }
        val json = jsonStr ?: return null
        val root = JSONObject(json)
        val bin = binBytes ?: ByteArray(0)
        val binBuf = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)

        val bufferViews = root.optJSONArray("bufferViews")
        val accessors = root.optJSONArray("accessors")
        if (bufferViews == null || accessors == null) return null

        fun bvInfo(bvIdx: Int): Triple<Int, Int, Int> {
            val bv = bufferViews.getJSONObject(bvIdx)
            return Triple(bv.optInt("byteOffset", 0), bv.optInt("byteLength", 0), bv.optInt("byteStride", 0))
        }

        fun compSize(ct: Int): Int = when (ct) {
            COMP_BYTE, COMP_UBYTE -> 1
            COMP_SHORT, COMP_USHORT -> 2
            COMP_UINT, COMP_FLOAT -> 4
            else -> 4
        }

        fun typeCount(t: String): Int = when (t) {
            "SCALAR" -> 1
            "VEC2" -> 2
            "VEC3" -> 3
            "VEC4", "MAT2" -> 4
            "MAT3" -> 9
            "MAT4" -> 16
            else -> 1
        }

        fun readFloats(accIdx: Int): FloatArray {
            val acc = accessors.getJSONObject(accIdx)
            val bvIdx = acc.optInt("bufferView", -1)
            val count = acc.optInt("count", 0)
            val comps = typeCount(acc.optString("type", "SCALAR"))
            val out = FloatArray(count * comps)
            if (bvIdx < 0 || count == 0) return out
            val (bvOff, _, bvStride) = bvInfo(bvIdx)
            val accOff = acc.optInt("byteOffset", 0)
            val ct = acc.getInt("componentType")
            val norm = acc.optBoolean("normalized", false)
            val cSize = compSize(ct)
            val stride = if (bvStride > 0) bvStride else cSize * comps
            val base = bvOff + accOff
            for (i in 0 until count) {
                val elemBase = base + i * stride
                for (c in 0 until comps) {
                    val p = elemBase + c * cSize
                    if (p + cSize > bin.size) continue
                    out[i * comps + c] = when (ct) {
                        COMP_FLOAT -> binBuf.getFloat(p)
                        COMP_UBYTE -> {
                            val v = binBuf.get(p).toInt() and 0xFF
                            if (norm) v / 255f else v.toFloat()
                        }
                        COMP_BYTE -> {
                            val v = binBuf.get(p).toInt()
                            if (norm) max(-1f, v / 127f) else v.toFloat()
                        }
                        COMP_USHORT -> {
                            val v = binBuf.getShort(p).toInt() and 0xFFFF
                            if (norm) v / 65535f else v.toFloat()
                        }
                        COMP_SHORT -> {
                            val v = binBuf.getShort(p).toInt()
                            if (norm) max(-1f, v / 32767f) else v.toFloat()
                        }
                        COMP_UINT -> (binBuf.getInt(p).toLong() and 0xFFFFFFFFL).toFloat()
                        else -> 0f
                    }
                }
            }
            return out
        }

        fun readInts(accIdx: Int): IntArray {
            val acc = accessors.getJSONObject(accIdx)
            val bvIdx = acc.optInt("bufferView", -1)
            val count = acc.optInt("count", 0)
            val comps = typeCount(acc.optString("type", "SCALAR"))
            val out = IntArray(count * comps)
            if (bvIdx < 0 || count == 0) return out
            val (bvOff, _, bvStride) = bvInfo(bvIdx)
            val accOff = acc.optInt("byteOffset", 0)
            val ct = acc.getInt("componentType")
            val cSize = compSize(ct)
            val stride = if (bvStride > 0) bvStride else cSize * comps
            val base = bvOff + accOff
            for (i in 0 until count) {
                val elemBase = base + i * stride
                for (c in 0 until comps) {
                    val p = elemBase + c * cSize
                    if (p + cSize > bin.size) continue
                    out[i * comps + c] = when (ct) {
                        COMP_UBYTE -> binBuf.get(p).toInt() and 0xFF
                        COMP_USHORT -> binBuf.getShort(p).toInt() and 0xFFFF
                        COMP_UINT -> binBuf.getInt(p)
                        COMP_BYTE -> binBuf.get(p).toInt()
                        COMP_SHORT -> binBuf.getShort(p).toInt()
                        else -> 0
                    }
                }
            }
            return out
        }

        // Parse embedded textures (glTF textures[] -> images[] -> bufferView)
        val imagesArr = root.optJSONArray("images")
        val texturesArr = root.optJSONArray("textures")
        val textureBytes = mutableListOf<ByteArray>()
        if (texturesArr != null && imagesArr != null) {
            for (i in 0 until texturesArr.length()) {
                val texObj = texturesArr.getJSONObject(i)
                val imgIdx = texObj.optInt("source", -1)
                val bytesOut = if (imgIdx in 0 until imagesArr.length()) {
                    val imgObj = imagesArr.getJSONObject(imgIdx)
                    val bvIdx = imgObj.optInt("bufferView", -1)
                    if (bvIdx >= 0) {
                        val (off, len, _) = bvInfo(bvIdx)
                        if (off >= 0 && len > 0 && off + len <= bin.size) {
                            bin.copyOfRange(off, off + len)
                        } else ByteArray(0)
                    } else ByteArray(0)
                } else ByteArray(0)
                textureBytes.add(bytesOut)
            }
        }

        // Parse materials
        val matsArr = root.optJSONArray("materials")
        val materials = mutableListOf<GlbMaterial>()
        if (matsArr != null) {
            for (i in 0 until matsArr.length()) {
                val mObj = matsArr.getJSONObject(i)
                val pbr = mObj.optJSONObject("pbrMetallicRoughness")
                val bc = FloatArray(4) { 1f }
                val bcArr = pbr?.optJSONArray("baseColorFactor")
                if (bcArr != null) {
                    for (c in 0 until min(4, bcArr.length())) bc[c] = bcArr.getDouble(c).toFloat()
                }
                val texIdx = pbr?.optJSONObject("baseColorTexture")?.optInt("index", -1) ?: -1
                materials.add(
                    GlbMaterial(
                        name = mObj.optString("name", "mat_$i"),
                        baseColor = bc,
                        metallic = pbr?.optDouble("metallicFactor", 0.0)?.toFloat() ?: 0f,
                        roughness = pbr?.optDouble("roughnessFactor", 0.72)?.toFloat() ?: 0.72f,
                        textureIndex = texIdx,
                    ),
                )
            }
        }

        // Parse nodes + parent links
        val nodesArr = root.optJSONArray("nodes") ?: return null
        val nodeCount = nodesArr.length()
        val parents = IntArray(nodeCount) { -1 }
        val childLists = Array(nodeCount) { IntArray(0) }
        for (i in 0 until nodeCount) {
            val nObj = nodesArr.getJSONObject(i)
            val ch = nObj.optJSONArray("children")
            if (ch != null) {
                val arr = IntArray(ch.length())
                for (k in 0 until ch.length()) {
                    val ci = ch.getInt(k)
                    arr[k] = ci
                    if (ci in 0 until nodeCount) parents[ci] = i
                }
                childLists[i] = arr
            }
        }
        val nodes = ArrayList<GlbNode>(nodeCount)
        for (i in 0 until nodeCount) {
            val nObj = nodesArr.getJSONObject(i)
            val t = floatArrayOf(0f, 0f, 0f)
            val r = floatArrayOf(0f, 0f, 0f, 1f)
            val s = floatArrayOf(1f, 1f, 1f)
            val matArr = nObj.optJSONArray("matrix")
            if (matArr != null && matArr.length() == 16) {
                val m = FloatArray(16) { matArr.getDouble(it).toFloat() }
                GlbMath.decomposeMatrix(m, t, r, s)
            } else {
                nObj.optJSONArray("translation")?.let { a ->
                    t[0] = a.getDouble(0).toFloat(); t[1] = a.getDouble(1).toFloat(); t[2] = a.getDouble(2).toFloat()
                }
                nObj.optJSONArray("rotation")?.let { a ->
                    r[0] = a.getDouble(0).toFloat(); r[1] = a.getDouble(1).toFloat()
                    r[2] = a.getDouble(2).toFloat(); r[3] = a.getDouble(3).toFloat()
                    GlbMath.normalizeQuat(r, 0)
                }
                nObj.optJSONArray("scale")?.let { a ->
                    s[0] = a.getDouble(0).toFloat(); s[1] = a.getDouble(1).toFloat(); s[2] = a.getDouble(2).toFloat()
                }
            }
            nodes.add(
                GlbNode(
                    index = i,
                    name = nObj.optString("name", ""),
                    children = childLists[i],
                    parent = parents[i],
                    baseT = t,
                    baseR = r,
                    baseS = s,
                    meshIndex = nObj.optInt("mesh", -1),
                    skinIndex = nObj.optInt("skin", -1),
                ),
            )
        }

        // Scene roots
        val sceneIdx = root.optInt("scene", 0)
        val scenesArr = root.optJSONArray("scenes")
        val rootNodes = if (scenesArr != null && sceneIdx in 0 until scenesArr.length()) {
            val rn = scenesArr.getJSONObject(sceneIdx).optJSONArray("nodes")
            if (rn != null) IntArray(rn.length()) { rn.getInt(it) } else IntArray(0)
        } else {
            nodes.filter { it.parent < 0 }.map { it.index }.toIntArray()
        }

        // Parse skins
        val skinsArr = root.optJSONArray("skins")
        val skins = mutableListOf<GlbSkin>()
        if (skinsArr != null) {
            for (i in 0 until skinsArr.length()) {
                val sObj = skinsArr.getJSONObject(i)
                val jArr = sObj.getJSONArray("joints")
                val joints = IntArray(jArr.length()) { jArr.getInt(it) }
                val ibmIdx = sObj.optInt("inverseBindMatrices", -1)
                val ibm = if (ibmIdx >= 0) readFloats(ibmIdx) else FloatArray(joints.size * 16).also { arr ->
                    for (j in joints.indices) GlbMath.setIdentity(arr, j * 16)
                }
                val skelRoot = sObj.optInt("skeleton", if (joints.isNotEmpty()) joints[0] else -1)
                skins.add(GlbSkin(joints, ibm, skelRoot))
            }
        }

        // Parse mesh primitives linked to scene nodes
        val meshesArr = root.optJSONArray("meshes")
        val primitives = mutableListOf<GlbPrimitive>()
        if (meshesArr != null) {
            for (n in nodes) {
                if (n.meshIndex !in 0 until meshesArr.length()) continue
                val meshObj = meshesArr.getJSONObject(n.meshIndex)
                val primsArr = meshObj.optJSONArray("primitives") ?: continue
                for (pi in 0 until primsArr.length()) {
                    val pObj = primsArr.getJSONObject(pi)
                    val mode = pObj.optInt("mode", 4)
                    if (mode != 4) continue // TRIANGLES only
                    val attrs = pObj.optJSONObject("attributes") ?: continue
                    val posIdx = attrs.optInt("POSITION", -1)
                    if (posIdx < 0) continue
                    val positions = readFloats(posIdx)
                    val vCount = positions.size / 3
                    if (vCount == 0) continue

                    val normIdx = attrs.optInt("NORMAL", -1)
                    val hasNormals = normIdx >= 0
                    val normals = if (hasNormals) readFloats(normIdx) else FloatArray(vCount * 3)
                    val uvIdx = attrs.optInt("TEXCOORD_0", -1)
                    val uvs = if (uvIdx >= 0) readFloats(uvIdx) else FloatArray(vCount * 2)

                    val jIdx = attrs.optInt("JOINTS_0", -1)
                    val wIdx = attrs.optInt("WEIGHTS_0", -1)
                    val joints = if (jIdx >= 0 && n.skinIndex >= 0) readInts(jIdx) else null
                    val weights = if (wIdx >= 0 && n.skinIndex >= 0) {
                        val wf = readFloats(wIdx)
                        // Ensure weights per vertex sum cleanly to 1.0
                        for (v in 0 until vCount) {
                            val o = v * 4
                            val sum = wf[o] + wf[o + 1] + wf[o + 2] + wf[o + 3]
                            if (sum > 1e-5f) {
                                val inv = 1f / sum
                                wf[o] *= inv; wf[o + 1] *= inv; wf[o + 2] *= inv; wf[o + 3] *= inv
                            } else {
                                wf[o] = 1f; wf[o + 1] = 0f; wf[o + 2] = 0f; wf[o + 3] = 0f
                            }
                        }
                        wf
                    } else null

                    val idxAcc = pObj.optInt("indices", -1)
                    val indices = if (idxAcc >= 0) readInts(idxAcc) else IntArray(vCount) { it }
                    val usableIdx = if (indices.size % 3 == 0) indices else indices.copyOf(indices.size - (indices.size % 3))
                    if (usableIdx.isEmpty()) continue

                    if (!hasNormals) {
                        computeFlatNormals(positions, usableIdx, normals)
                    }

                    primitives.add(
                        GlbPrimitive(
                            meshNodeIndex = n.index,
                            skinIndex = n.skinIndex,
                            materialIndex = pObj.optInt("material", -1),
                            vertexCount = vCount,
                            positions = positions,
                            normals = normals,
                            uvs = uvs,
                            joints = joints,
                            weights = weights,
                            indices = usableIdx,
                            hasNormals = hasNormals,
                        ),
                    )
                }
            }
        }
        if (primitives.isEmpty()) return null

        // Parse animations
        val animsArr = root.optJSONArray("animations")
        val animations = mutableListOf<GlbAnimation>()
        if (animsArr != null) {
            for (ai in 0 until animsArr.length()) {
                val aObj = animsArr.getJSONObject(ai)
                val name = aObj.optString("name", "anim_$ai")
                val sArr = aObj.optJSONArray("samplers") ?: continue
                val cArr = aObj.optJSONArray("channels") ?: continue
                val samplers = ArrayList<GlbAnimSampler>(sArr.length())
                var maxT = 0f
                for (si in 0 until sArr.length()) {
                    val smp = sArr.getJSONObject(si)
                    val times = readFloats(smp.getInt("input"))
                    val outAccIdx = smp.getInt("output")
                    val outType = accessors.getJSONObject(outAccIdx).optString("type", "VEC3")
                    val comps = typeCount(outType)
                    val values = readFloats(outAccIdx)
                    val interp = when (smp.optString("interpolation", "LINEAR")) {
                        "STEP" -> GlbInterp.STEP
                        "CUBICSPLINE" -> GlbInterp.CUBICSPLINE
                        else -> GlbInterp.LINEAR
                    }
                    if (times.isNotEmpty()) maxT = max(maxT, times.last())
                    samplers.add(GlbAnimSampler(times, values, comps, interp))
                }
                val channels = mutableListOf<GlbAnimChannel>()
                for (ci in 0 until cArr.length()) {
                    val ch = cArr.getJSONObject(ci)
                    val target = ch.optJSONObject("target") ?: continue
                    val targetNode = target.optInt("node", -1)
                    if (targetNode !in 0 until nodeCount) continue
                    val path = when (target.optString("path", "")) {
                        "translation" -> GlbAnimPath.TRANSLATION
                        "rotation" -> GlbAnimPath.ROTATION
                        "scale" -> GlbAnimPath.SCALE
                        else -> continue
                    }
                    val smpIdx = ch.optInt("sampler", -1)
                    if (smpIdx !in samplers.indices) continue
                    channels.add(GlbAnimChannel(targetNode, path, samplers[smpIdx]))
                }
                animations.add(GlbAnimation(name, maxT.coerceAtLeast(0.001f), channels))
            }
        }

        // Resolve Mixamo rig bones for animation blending, weapon attachment, and limb IK
        val rightHandIdx = findNodeIndex(nodes, listOf("mixamorig_RightHand", "mixamorig:RightHand"), containsFallback = "righthand")
        val hipsIdx = findNodeIndex(nodes, listOf("mixamorig_Hips", "mixamorig:Hips"), containsFallback = "hips")
            .let { if (it >= 0) it else skins.firstOrNull()?.joints?.firstOrNull() ?: -1 }
        val spineIdx = findNodeIndex(nodes, listOf("mixamorig_Spine", "mixamorig:Spine"), containsFallback = "spine")
        val spine1Idx = findNodeIndex(nodes, listOf("mixamorig_Spine1", "mixamorig:Spine1"), containsFallback = "spine1")
        val spine2Idx = findNodeIndex(nodes, listOf("mixamorig_Spine2", "mixamorig:Spine2"), containsFallback = "spine2")
        val neckIdx = findNodeIndex(nodes, listOf("mixamorig_Neck", "mixamorig:Neck"), containsFallback = "neck")
        val headIdx = findNodeIndex(nodes, listOf("mixamorig_Head", "mixamorig:Head"), containsFallback = "head")
        val lShoulderIdx = findNodeIndex(nodes, listOf("mixamorig_LeftShoulder", "mixamorig:LeftShoulder"), containsFallback = "leftshoulder")
        val lArmIdx = findNodeIndex(nodes, listOf("mixamorig_LeftArm", "mixamorig:LeftArm"), containsFallback = "leftarm")
        val lForeArmIdx = findNodeIndex(nodes, listOf("mixamorig_LeftForeArm", "mixamorig:LeftForeArm"), containsFallback = "leftforearm")
        val lHandIdx = findNodeIndex(nodes, listOf("mixamorig_LeftHand", "mixamorig:LeftHand"), containsFallback = "lefthand")
        val rShoulderIdx = findNodeIndex(nodes, listOf("mixamorig_RightShoulder", "mixamorig:RightShoulder"), containsFallback = "rightshoulder")
        val rArmIdx = findNodeIndex(nodes, listOf("mixamorig_RightArm", "mixamorig:RightArm"), containsFallback = "rightarm")
        val rForeArmIdx = findNodeIndex(nodes, listOf("mixamorig_RightForeArm", "mixamorig:RightForeArm"), containsFallback = "rightforearm")
        val lUpLegIdx = findNodeIndex(nodes, listOf("mixamorig_LeftUpLeg", "mixamorig:LeftUpLeg"), containsFallback = "leftupleg")
        val lLegIdx = findNodeIndex(nodes, listOf("mixamorig_LeftLeg", "mixamorig:LeftLeg"), containsFallback = "leftleg")
        val lFootIdx = findNodeIndex(nodes, listOf("mixamorig_LeftFoot", "mixamorig:LeftFoot"), containsFallback = "leftfoot")
        val rUpLegIdx = findNodeIndex(nodes, listOf("mixamorig_RightUpLeg", "mixamorig:RightUpLeg"), containsFallback = "rightupleg")
        val rLegIdx = findNodeIndex(nodes, listOf("mixamorig_RightLeg", "mixamorig:RightLeg"), containsFallback = "rightleg")
        val rFootIdx = findNodeIndex(nodes, listOf("mixamorig_RightFoot", "mixamorig:RightFoot"), containsFallback = "rightfoot")

        // Resolve key animation clips ("StartWalking" exact priority)
        val startWalkingIdx = findAnimIndex(animations, listOf("StartWalking"), containsFallback = "startwalk")
        val idleIdx = findAnimIndex(animations, listOf("Idle", "BreathingIdle", "StandingIdle"), containsFallback = "idle")
        val walkIdx = findAnimIndex(animations, listOf("Walk", "Walking"), containsFallback = "walking", excludeIdx = startWalkingIdx)
        val runIdx = findAnimIndex(animations, listOf("Run", "Running", "Sprint"), containsFallback = "run", excludeIdx = startWalkingIdx)

        // Compute exact bind-pose vertical bounds using full skinning matrices
        // (essential for Mixamo GLBs where a parent Root node scales cm bones to meters!)
        val bindGlobals = Array(nodeCount) { FloatArray(16) }
        val localT = Array(nodeCount) { nodes[it].baseT }
        val localR = Array(nodeCount) { nodes[it].baseR }
        val localS = Array(nodeCount) { nodes[it].baseS }
        GlbMath.evalHierarchy(nodes, rootNodes, localT, localR, localS, bindGlobals)

        val bindSkinMats = Array(skins.size) { sIdx ->
            val sk = skins[sIdx]
            FloatArray(sk.joints.size * 16).also { arr ->
                for (j in sk.joints.indices) {
                    val jNode = sk.joints[j]
                    if (jNode in 0 until nodeCount) {
                        GlbMath.mulMat4(bindGlobals[jNode], 0, sk.inverseBindMatrices, j * 16, arr, j * 16)
                    } else {
                        GlbMath.setIdentity(arr, j * 16)
                    }
                }
            }
        }

        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        val tmpV = FloatArray(3)
        for (p in primitives) {
            val skinned = p.skinIndex in bindSkinMats.indices && p.joints != null && p.weights != null
            if (skinned) {
                val skinM = bindSkinMats[p.skinIndex]
                val jts = p.joints!!
                val wts = p.weights!!
                for (v in 0 until p.vertexCount) {
                    val p3 = v * 3
                    val px = p.positions[p3]; val py = p.positions[p3 + 1]; val pz = p.positions[p3 + 2]
                    val j4 = v * 4
                    var oy = 0f
                    for (k in 0 until 4) {
                        val w = wts[j4 + k]
                        if (w <= 0f) continue
                        val mo = jts[j4 + k] * 16
                        if (mo < 0 || mo + 15 >= skinM.size) continue
                        oy += w * (skinM[mo + 1] * px + skinM[mo + 5] * py + skinM[mo + 9] * pz + skinM[mo + 13])
                    }
                    if (oy < minY) minY = oy
                    if (oy > maxY) maxY = oy
                }
            } else {
                val mat = bindGlobals[p.meshNodeIndex]
                for (v in 0 until p.vertexCount) {
                    val p3 = v * 3
                    GlbMath.transformPoint(mat, p.positions[p3], p.positions[p3 + 1], p.positions[p3 + 2], tmpV)
                    if (tmpV[1] < minY) minY = tmpV[1]
                    if (tmpV[1] > maxY) maxY = tmpV[1]
                }
            }
        }
        if (!minY.isFinite() || !maxY.isFinite() || maxY - minY < 1e-4f) {
            minY = 0f
            maxY = 1.8f
        }
        val bindHeight = maxY - minY
        val scaleToGame = GameConst.PLAYER_HEIGHT_U / bindHeight

        return GlbModel(
            nodes = nodes,
            rootNodes = rootNodes,
            skins = skins,
            materials = materials,
            textures = textureBytes,
            primitives = primitives,
            animations = animations,
            rightHandNodeIndex = rightHandIdx,
            hipsNodeIndex = hipsIdx,
            spineNodeIndex = spineIdx,
            spine1NodeIndex = spine1Idx,
            spine2NodeIndex = spine2Idx,
            neckNodeIndex = neckIdx,
            headNodeIndex = headIdx,
            leftShoulderNodeIndex = lShoulderIdx,
            leftArmNodeIndex = lArmIdx,
            leftForeArmNodeIndex = lForeArmIdx,
            leftHandNodeIndex = lHandIdx,
            rightShoulderNodeIndex = rShoulderIdx,
            rightArmNodeIndex = rArmIdx,
            rightForeArmNodeIndex = rForeArmIdx,
            leftUpLegNodeIndex = lUpLegIdx,
            leftLegNodeIndex = lLegIdx,
            leftFootNodeIndex = lFootIdx,
            rightUpLegNodeIndex = rUpLegIdx,
            rightLegNodeIndex = rLegIdx,
            rightFootNodeIndex = rFootIdx,
            startWalkingAnimIndex = startWalkingIdx,
            idleAnimIndex = idleIdx,
            walkAnimIndex = walkIdx,
            runAnimIndex = runIdx,
            bindMinY = minY,
            bindHeight = bindHeight,
            scaleToGame = scaleToGame,
        )
    }

    private fun normName(s: String): String =
        s.lowercase().replace(":", "").replace("_", "").replace("-", "").replace(" ", "")

    private fun findNodeIndex(nodes: List<GlbNode>, exactPrefs: List<String>, containsFallback: String): Int {
        for (pref in exactPrefs) {
            val idx = nodes.indexOfFirst { it.name.equals(pref, ignoreCase = true) }
            if (idx >= 0) return idx
        }
        val normPrefs = exactPrefs.map(::normName)
        for (np in normPrefs) {
            val idx = nodes.indexOfFirst { normName(it.name) == np }
            if (idx >= 0) return idx
        }
        return nodes.indexOfFirst { normName(it.name).contains(containsFallback) }
    }

    private fun findAnimIndex(
        anims: List<GlbAnimation>,
        exactPrefs: List<String>,
        containsFallback: String,
        excludeIdx: Int = -1,
    ): Int {
        for (pref in exactPrefs) {
            val idx = anims.indexOfFirst { it.name.equals(pref, ignoreCase = true) }
            if (idx >= 0 && idx != excludeIdx) return idx
        }
        val normPrefs = exactPrefs.map(::normName)
        for (np in normPrefs) {
            val idx = anims.indexOfFirst { it.name.isNotEmpty() && normName(it.name) == np }
            if (idx >= 0 && idx != excludeIdx) return idx
        }
        return anims.indexOfFirst { it.name.isNotEmpty() && normName(it.name).contains(containsFallback) && anims.indexOf(it) != excludeIdx }
    }

    private fun computeFlatNormals(pos: FloatArray, idx: IntArray, outNorm: FloatArray) {
        var i = 0
        while (i + 2 < idx.size) {
            val a = idx[i] * 3
            val b = idx[i + 1] * 3
            val c = idx[i + 2] * 3
            val ux = pos[b] - pos[a]; val uy = pos[b + 1] - pos[a + 1]; val uz = pos[b + 2] - pos[a + 2]
            val vx = pos[c] - pos[a]; val vy = pos[c + 1] - pos[a + 1]; val vz = pos[c + 2] - pos[a + 2]
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            for (k in intArrayOf(a, b, c)) {
                outNorm[k] += nx; outNorm[k + 1] += ny; outNorm[k + 2] += nz
            }
            i += 3
        }
        var v = 0
        while (v + 2 < outNorm.size) {
            val l = sqrt(outNorm[v] * outNorm[v] + outNorm[v + 1] * outNorm[v + 1] + outNorm[v + 2] * outNorm[v + 2])
            if (l > 1e-6f) {
                outNorm[v] /= l; outNorm[v + 1] /= l; outNorm[v + 2] /= l
            } else {
                outNorm[v] = 0f; outNorm[v + 1] = 1f; outNorm[v + 2] = 0f
            }
            v += 3
        }
    }
}

/**
 * Evaluates GLB skeletal animations, suppresses horizontal XZ root motion so the game engine
 * remains the single authority on player position, performs CPU linear blend skinning, and
 * extracts the orthonormal world-space matrix of `mixamorig_RightHand` for weapon attachment.
 */
internal class GlbAnimator(val model: GlbModel) {
    private val nodeCount = model.nodes.size
    private val localT = Array(nodeCount) { model.nodes[it].baseT.copyOf() }
    private val localR = Array(nodeCount) { model.nodes[it].baseR.copyOf() }
    private val localS = Array(nodeCount) { model.nodes[it].baseS.copyOf() }
    val globalMats = Array(nodeCount) { FloatArray(16) }
    private val skinMats = Array(model.skins.size) { sIdx ->
        FloatArray(model.skins[sIdx].joints.size * 16)
    }

    private val tmpSampleT = FloatArray(3)
    private val tmpSampleR = FloatArray(4)
    private val tmpSampleS = FloatArray(3)

    private var wasMoving = false
    var activeAnimIndex = when {
        model.idleAnimIndex >= 0 -> model.idleAnimIndex
        model.startWalkingAnimIndex >= 0 -> model.startWalkingAnimIndex
        model.animations.isNotEmpty() -> 0
        else -> -1
    }
        private set
    var activeAnimTime = 0f
        private set
    var isPlayingStartWalking = false
        private set

    private var prevAnimIndex = -1
    private var prevAnimTime = 0f
    private var blendWeight = 1f // 1.0 = fully activeAnimIndex

    // Procedural animation phase & smooth state weights (fills in missing clips when GLB only has StartWalking)
    var animTime = 0f
        private set
    var stridePhase = 0f
        private set
    var idleWeight = 1f
        private set
    var walkWeight = 0f
        private set
    var runWeight = 0f
        private set
    var startWalkWeight = 0f
        private set
    var sitWeight = 0f
        private set
    var currentPoseMode: GlbPoseMode = GlbPoseMode.ON_FOOT
        private set
    private var curCrouchBlend = 0f
    private var curDiveBlend = 0f
    private var curRecoil = 0f
    private var curAimPitch = 0f
    private var curReloading = false
    private var curReloadProgress = 0f
    private var curWeaponId = 0
    private var curDeathAnim = 0f
    private var startWalkDone = false
    private var activeVehicleSpec: GlbVehiclePoseSpec? = null

    // Hips bind XZ so root motion is strictly suppressed on horizontal plane
    private val hipsBindX = if (model.hipsNodeIndex >= 0) model.nodes[model.hipsNodeIndex].baseT[0] else 0f
    private val hipsBindY = if (model.hipsNodeIndex >= 0) model.nodes[model.hipsNodeIndex].baseT[1] else 0f
    private val hipsBindZ = if (model.hipsNodeIndex >= 0) model.nodes[model.hipsNodeIndex].baseT[2] else 0f

    // Reusable scratch arrays for zero-allocation model-space IK & rotation layering
    private val tmpQDelta = FloatArray(4)
    private val tmpQWorld = FloatArray(4)
    private val tmpQParent = FloatArray(4)
    private val tmpQInvParent = FloatArray(4)
    private val tmpQNewLocal = FloatArray(4)
    private val tmpLocalMat = FloatArray(16)
    private val tmpVecA = FloatArray(3)
    private val tmpVecB = FloatArray(3)
    private val tmpVecC = FloatArray(3)
    private val tmpJoint = FloatArray(3)

    private val hasFullProceduralRig =
        model.spineNodeIndex >= 0 &&
            model.leftArmNodeIndex >= 0 && model.leftForeArmNodeIndex >= 0 && model.leftHandNodeIndex >= 0 &&
            model.rightArmNodeIndex >= 0 && model.rightForeArmNodeIndex >= 0 && model.rightHandNodeIndex >= 0 &&
            model.leftUpLegNodeIndex >= 0 && model.leftLegNodeIndex >= 0 && model.leftFootNodeIndex >= 0 &&
            model.rightUpLegNodeIndex >= 0 && model.rightLegNodeIndex >= 0 && model.rightFootNodeIndex >= 0

    init {
        evaluatePose()
    }

    private fun switchClip(newIdx: Int, restart: Boolean, blendDuration: Float = 0.16f) {
        if (newIdx == activeAnimIndex && !restart) return
        if (activeAnimIndex >= 0 && blendDuration > 0f) {
            prevAnimIndex = activeAnimIndex
            prevAnimTime = activeAnimTime
            blendWeight = 0f
        } else {
            prevAnimIndex = -1
            blendWeight = 1f
        }
        activeAnimIndex = newIdx
        activeAnimTime = 0f
        isPlayingStartWalking = (newIdx >= 0 && newIdx == model.startWalkingAnimIndex)
    }

    fun update(isMoving: Boolean, isRunning: Boolean, dt: Float) {
        val approxSpeed = when {
            !isMoving -> 0f
            isRunning -> 182f
            else -> 128f
        }
        updatePose(
            isMoving = isMoving,
            isRunning = isRunning,
            moveSpeedUnitsPerSec = approxSpeed,
            crouch = false,
            recoil = 0f,
            poseMode = GlbPoseMode.ON_FOOT,
            diveBlend = 0f,
            deathAnim = 0f,
            vehicleSpec = null,
            dt = dt,
        )
    }

    fun updatePose(
        isMoving: Boolean,
        isRunning: Boolean,
        moveSpeedUnitsPerSec: Float,
        crouch: Boolean,
        recoil: Float,
        poseMode: GlbPoseMode,
        diveBlend: Float,
        deathAnim: Float,
        vehicleSpec: GlbVehiclePoseSpec?,
        dt: Float,
        aimPitch: Float = 0f,
        isReloading: Boolean = false,
        reloadProgress: Float = 0f,
        weaponId: Int = 0,
    ) {
        val safeDt = dt.coerceIn(0f, 0.1f)
        animTime += safeDt
        currentPoseMode = poseMode
        activeVehicleSpec = vehicleSpec
        curDiveBlend = diveBlend.coerceIn(0f, 1f)
        curRecoil = recoil.coerceIn(0f, 1f)
        curAimPitch = aimPitch.coerceIn(-0.85f, 0.85f)
        curReloading = isReloading
        curReloadProgress = reloadProgress.coerceIn(0f, 1f)
        curWeaponId = weaponId
        curDeathAnim = deathAnim.coerceIn(0f, 1f)
        val onFoot = poseMode == GlbPoseMode.ON_FOOT
        val effectiveMoving = onFoot && isMoving
        val targetCrouch = if (onFoot && crouch) 1f else 0f
        curCrouchBlend += (targetCrouch - curCrouchBlend) * min(1f, 10f * safeDt)

        // Smooth blend weights for Idle / Walk / Run / Sit
        val targetSit = if (poseMode == GlbPoseMode.VEHICLE) 1f else 0f
        sitWeight += (targetSit - sitWeight) * min(1f, 14f * safeDt)

        // Stride-matched phase advance (prevents foot sliding at crouch, walk, and sprint speeds)
        val spd = moveSpeedUnitsPerSec.coerceAtLeast(0f)
        val speedRunBlend = when {
            !effectiveMoving -> 0f
            isRunning -> 1f
            else -> ((spd - 135f) / 45f).coerceIn(0f, 1f)
        }
        val targetIdle = if (onFoot && !effectiveMoving) 1f else 0f
        val targetRun = if (effectiveMoving) speedRunBlend else 0f
        val targetWalk = if (effectiveMoving) 1f - speedRunBlend else 0f

        idleWeight += (targetIdle - idleWeight) * min(1f, 9f * safeDt)
        walkWeight += (targetWalk - walkWeight) * min(1f, 9f * safeDt)
        runWeight += (targetRun - runWeight) * min(1f, 9f * safeDt)

        if (effectiveMoving) {
            // Effective 2-step cycle distances in game units (25 u = 1 m) matched to character.glb leg length
            val crouchFactor = 1f - 0.22f * curCrouchBlend
            val cycleDistUnits = (56f + (66f - 56f) * speedRunBlend) * crouchFactor
            val speedForCycle = if (spd > 6f) spd else (if (isRunning) 182f else 128f)
            stridePhase = (stridePhase + (speedForCycle / cycleDistUnits) * (Math.PI.toFloat() * 2f) * safeDt) %
                (Math.PI.toFloat() * 200f)
        }

        if (model.animations.isNotEmpty()) {
            // Play "StartWalking" ONCE when beginning to move from standstill (never loop StartWalking!)
            if (effectiveMoving && !wasMoving) {
                startWalkDone = false
                val startIdx = when {
                    model.startWalkingAnimIndex >= 0 -> model.startWalkingAnimIndex
                    model.walkAnimIndex >= 0 -> model.walkAnimIndex
                    model.runAnimIndex >= 0 -> model.runAnimIndex
                    else -> 0
                }
                switchClip(startIdx, restart = true, blendDuration = 0.14f)
            } else if (!effectiveMoving && wasMoving) {
                startWalkDone = true
                if (model.idleAnimIndex >= 0) {
                    switchClip(model.idleAnimIndex, restart = true, blendDuration = 0.20f)
                } else {
                    isPlayingStartWalking = false
                    prevAnimIndex = -1
                    blendWeight = 1f
                }
            }
            wasMoving = effectiveMoving

            if (activeAnimIndex >= 0) {
                val anim = model.animations[activeAnimIndex]
                if (effectiveMoving) {
                    if (activeAnimIndex == model.startWalkingAnimIndex) {
                        if (!startWalkDone) {
                            // Scale StartWalking playback rate to match actual ground speed
                            val rate = if (spd > 10f) (spd / 96f).coerceIn(0.65f, 2.5f) else 1f
                            activeAnimTime += safeDt * rate
                            // Cross-fade into steady Walk/Run before the clip hits its end — NEVER loop StartWalking
                            if (activeAnimTime >= anim.duration) {
                                activeAnimTime = anim.duration
                                startWalkDone = true
                                isPlayingStartWalking = false
                                val loopNext = when {
                                    isRunning && model.runAnimIndex >= 0 -> model.runAnimIndex
                                    model.walkAnimIndex >= 0 -> model.walkAnimIndex
                                    else -> -1
                                }
                                if (loopNext >= 0) {
                                    switchClip(loopNext, restart = true, blendDuration = 0.18f)
                                }
                            } else {
                                // Smoothly fade StartWalking out during its final 35% into procedural Walk/Run
                                val fadeOutStart = anim.duration * 0.65f
                                val outT = if (activeAnimTime > fadeOutStart) {
                                    1f - ((activeAnimTime - fadeOutStart) / (anim.duration - fadeOutStart)).coerceIn(0f, 1f)
                                } else 1f
                                // If sprinting hard, blend quickly into Run
                                val runSuppress = 1f - speedRunBlend * 0.85f
                                val targetSw = (outT * runSuppress).coerceIn(0f, 1f)
                                startWalkWeight += (targetSw - startWalkWeight) * min(1f, 10f * safeDt)
                            }
                        } else {
                            startWalkWeight += (0f - startWalkWeight) * min(1f, 10f * safeDt)
                        }
                    } else {
                        if (isRunning && model.runAnimIndex >= 0 && activeAnimIndex != model.runAnimIndex) {
                            switchClip(model.runAnimIndex, restart = true, blendDuration = 0.18f)
                        } else if (!isRunning && model.walkAnimIndex >= 0 && activeAnimIndex != model.walkAnimIndex) {
                            switchClip(model.walkAnimIndex, restart = true, blendDuration = 0.18f)
                        }
                        val rate = if (spd > 10f) (spd / (if (activeAnimIndex == model.runAnimIndex) 182f else 128f)).coerceIn(0.45f, 2.2f) else 1f
                        activeAnimTime = (activeAnimTime + safeDt * rate) % anim.duration
                        startWalkWeight += (0f - startWalkWeight) * min(1f, 10f * safeDt)
                    }
                } else {
                    startWalkWeight += (0f - startWalkWeight) * min(1f, 10f * safeDt)
                    if (activeAnimIndex == model.idleAnimIndex && onFoot) {
                        activeAnimTime = (activeAnimTime + safeDt) % anim.duration
                    } else if (activeAnimIndex == model.startWalkingAnimIndex) {
                        activeAnimTime = 0f
                        isPlayingStartWalking = false
                    }
                }
            }
        } else {
            wasMoving = effectiveMoving
            startWalkWeight = 0f
        }

        if (blendWeight < 1f) {
            blendWeight = (blendWeight + safeDt * 6.5f).coerceAtMost(1f)
            if (blendWeight >= 1f) prevAnimIndex = -1
        }
        evaluatePose()
    }

    private fun evaluatePose() {
        // Start from bind pose
        for (i in 0 until nodeCount) {
            val n = model.nodes[i]
            localT[i][0] = n.baseT[0]; localT[i][1] = n.baseT[1]; localT[i][2] = n.baseT[2]
            localR[i][0] = n.baseR[0]; localR[i][1] = n.baseR[1]; localR[i][2] = n.baseR[2]; localR[i][3] = n.baseR[3]
            localS[i][0] = n.baseS[0]; localS[i][1] = n.baseS[1]; localS[i][2] = n.baseS[2]
        }

        when (currentPoseMode) {
            GlbPoseMode.ON_FOOT -> {
                val hasNativeIdle = model.idleAnimIndex >= 0
                val hasNativeWalk = model.walkAnimIndex >= 0
                val hasNativeRun = model.runAnimIndex >= 0

                if (hasNativeIdle && hasNativeWalk && hasNativeRun) {
                    if (prevAnimIndex in model.animations.indices && blendWeight < 1f) {
                        applyAnimation(model.animations[prevAnimIndex], prevAnimTime, weight = 1f)
                    }
                    if (activeAnimIndex in model.animations.indices) {
                        val w = if (prevAnimIndex in model.animations.indices) blendWeight else 1f
                        applyAnimation(model.animations[activeAnimIndex], activeAnimTime, weight = w)
                    }
                } else {
                    // Use StartWalking frame 0 as natural standing base when present (avoids T-pose)
                    if (model.startWalkingAnimIndex in model.animations.indices) {
                        applyAnimation(model.animations[model.startWalkingAnimIndex], 0f, weight = 1f)
                    }
                    // Blend in one-shot StartWalking transition when moving starts
                    if (activeAnimIndex == model.startWalkingAnimIndex && !startWalkDone && startWalkWeight > 0.01f) {
                        applyAnimation(model.animations[activeAnimIndex], activeAnimTime, weight = startWalkWeight.coerceIn(0f, 1f))
                    } else if (hasNativeIdle && activeAnimIndex == model.idleAnimIndex) {
                        applyAnimation(model.animations[activeAnimIndex], activeAnimTime, weight = 1f)
                    }
                }
            }
            GlbPoseMode.VEHICLE, GlbPoseMode.SKYDIVING, GlbPoseMode.PARACHUTE, GlbPoseMode.DEAD -> {
                // Start cleanly from relaxed standing reference pose (frame 0 of StartWalking if available)
                if (model.startWalkingAnimIndex in model.animations.indices) {
                    applyAnimation(model.animations[model.startWalkingAnimIndex], 0f, weight = 1f)
                }
            }
        }

        // Suppress horizontal XZ root motion on the hips node so game code owns world position
        val hips = model.hipsNodeIndex
        if (hips in 0 until nodeCount) {
            localT[hips][0] = hipsBindX
            localT[hips][2] = hipsBindZ
            if (currentPoseMode == GlbPoseMode.VEHICLE) {
                // Anchor hips bone strictly at local (0, 0, 0) so the character sits at exact seat coordinates
                localT[hips][0] = 0f
                localT[hips][1] = 0f
                localT[hips][2] = 0f
            } else if (currentPoseMode == GlbPoseMode.ON_FOOT) {
                // Keep vertical bounce from StartWalking when playing, plus procedural walk/run/crouch bounce
                val s = stridePhase
                val procWeight = (1f - startWalkWeight).coerceIn(0f, 1f)
                val walkBob = (abs(sin(s)) * 2.8f - 1.4f) * walkWeight * procWeight
                val runBob = (abs(sin(s)) * 5.6f - 2.2f) * runWeight * procWeight
                val idleBob = sin(animTime * 2.1f) * 0.6f * idleWeight * procWeight
                val crouchDrop = curCrouchBlend * 18.0f
                localT[hips][1] = localT[hips][1] + (walkBob + runBob + idleBob - crouchDrop)
            }
        }

        GlbMath.evalHierarchy(model.nodes, model.rootNodes, localT, localR, localS, globalMats)

        // Apply crisp model-space procedural animation & IK layers
        if (hasFullProceduralRig) {
            when (currentPoseMode) {
                GlbPoseMode.ON_FOOT -> applyOnFootProceduralLayer()
                GlbPoseMode.VEHICLE -> applyVehicleSitLayer(activeVehicleSpec)
                GlbPoseMode.SKYDIVING -> applySkydiveLayer()
                GlbPoseMode.PARACHUTE -> applyParachuteLayer()
                GlbPoseMode.DEAD -> applyDeadLayer()
            }
        }

        // Build skin joint palette: jointMat[j] = globalMat[jointNode] * inverseBindMatrix[j]
        for (sIdx in model.skins.indices) {
            val skin = model.skins[sIdx]
            val out = skinMats[sIdx]
            for (j in skin.joints.indices) {
                val jNode = skin.joints[j]
                if (jNode in 0 until nodeCount) {
                    GlbMath.mulMat4(globalMats[jNode], 0, skin.inverseBindMatrices, j * 16, out, j * 16)
                } else {
                    GlbMath.setIdentity(out, j * 16)
                }
            }
        }
    }

    private fun updateSubtree(nodeIdx: Int) {
        val parent = model.nodes[nodeIdx].parent
        GlbMath.trsToMat4(localT[nodeIdx], localR[nodeIdx], localS[nodeIdx], tmpLocalMat)
        if (parent in 0 until nodeCount) {
            GlbMath.mulMat4(globalMats[parent], 0, tmpLocalMat, 0, globalMats[nodeIdx], 0)
        } else {
            System.arraycopy(tmpLocalMat, 0, globalMats[nodeIdx], 0, 16)
        }
        for (c in model.nodes[nodeIdx].children) {
            if (c in 0 until nodeCount) updateSubtree(c)
        }
    }

    /**
     * Rotates [boneIdx] by [angleRad] around a model-space axis (ax, ay, az),
     * automatically converting into the bone's local frame regardless of Mixamo rest roll.
     */
    private fun rotateBoneModelAxis(boneIdx: Int, ax: Float, ay: Float, az: Float, angleRad: Float) {
        if (boneIdx !in 0 until nodeCount || abs(angleRad) < 1e-5f) return
        val half = angleRad * 0.5f
        val sh = sin(half)
        tmpQDelta[0] = ax * sh
        tmpQDelta[1] = ay * sh
        tmpQDelta[2] = az * sh
        tmpQDelta[3] = cos(half)
        applyModelDeltaQuat(boneIdx, tmpQDelta)
    }

    private fun applyModelDeltaQuat(boneIdx: Int, qDelta: FloatArray) {
        val parent = model.nodes[boneIdx].parent
        GlbMath.mat4ToQuat(globalMats[boneIdx], tmpQWorld)
        GlbMath.mulQuat(qDelta, tmpQWorld, tmpQNewLocal) // newWorldQ
        if (parent in 0 until nodeCount) {
            GlbMath.mat4ToQuat(globalMats[parent], tmpQParent)
            GlbMath.conjQuat(tmpQParent, tmpQInvParent)
            GlbMath.mulQuat(tmpQInvParent, tmpQNewLocal, localR[boneIdx])
        } else {
            localR[boneIdx][0] = tmpQNewLocal[0]
            localR[boneIdx][1] = tmpQNewLocal[1]
            localR[boneIdx][2] = tmpQNewLocal[2]
            localR[boneIdx][3] = tmpQNewLocal[3]
        }
        GlbMath.normalizeQuat(localR[boneIdx], 0)
        updateSubtree(boneIdx)
    }

    /** Aims the segment boneIdx -> childIdx along target direction (dx, dy, dz) in model space. */
    private fun aimBoneModelDir(boneIdx: Int, childIdx: Int, dx: Float, dy: Float, dz: Float) {
        if (boneIdx !in 0 until nodeCount || childIdx !in 0 until nodeCount) return
        val m0 = globalMats[boneIdx]
        val m1 = globalMats[childIdx]
        val cx = m1[12] - m0[12]; val cy = m1[13] - m0[13]; val cz = m1[14] - m0[14]
        val cl = sqrt(cx * cx + cy * cy + cz * cz)
        val tl = sqrt(dx * dx + dy * dy + dz * dz)
        if (cl < 1e-5f || tl < 1e-5f) return
        GlbMath.quatFromTo(cx / cl, cy / cl, cz / cl, dx / tl, dy / tl, dz / tl, tmpQDelta)
        applyModelDeltaQuat(boneIdx, tmpQDelta)
    }

    /** Exact model-space 2-bone analytical IK for limbs (arm/forearm/hand or upleg/leg/foot). */
    private fun solveTwoBoneIkModel(
        rootIdx: Int,
        midIdx: Int,
        endIdx: Int,
        tgtX: Float, tgtY: Float, tgtZ: Float,
        poleX: Float, poleY: Float, poleZ: Float,
    ) {
        if (rootIdx !in 0 until nodeCount || midIdx !in 0 until nodeCount || endIdx !in 0 until nodeCount) return
        val rM = globalMats[rootIdx]
        val mM = globalMats[midIdx]
        val eM = globalMats[endIdx]
        val rx = rM[12]; val ry = rM[13]; val rz = rM[14]
        val mx = mM[12]; val my = mM[13]; val mz = mM[14]
        val ex = eM[12]; val ey = eM[13]; val ez = eM[14]

        val l1 = sqrt((mx - rx) * (mx - rx) + (my - ry) * (my - ry) + (mz - rz) * (mz - rz)).coerceAtLeast(1e-4f)
        val l2 = sqrt((ex - mx) * (ex - mx) + (ey - my) * (ey - my) + (ez - mz) * (ez - mz)).coerceAtLeast(1e-4f)

        val vx = tgtX - rx; val vy = tgtY - ry; val vz = tgtZ - rz
        val rawD = sqrt(vx * vx + vy * vy + vz * vz)
        val maxD = (l1 + l2) * 0.995f
        val minD = abs(l1 - l2) + 0.01f
        val d = rawD.coerceIn(minD, maxD)
        val invD = if (rawD > 1e-5f) 1f / rawD else 1f
        val ux = vx * invD; val uy = vy * invD; val uz = vz * invD

        val a = (l1 * l1 - l2 * l2 + d * d) / (2f * d)
        val h = sqrt((l1 * l1 - a * a).coerceAtLeast(0f))

        val dot = poleX * ux + poleY * uy + poleZ * uz
        var px = poleX - dot * ux
        var py = poleY - dot * uy
        var pz = poleZ - dot * uz
        val pLen = sqrt(px * px + py * py + pz * pz)
        if (pLen > 1e-5f) {
            px /= pLen; py /= pLen; pz /= pLen
        } else {
            px = 0f; py = 0f; pz = 1f
        }
        tmpJoint[0] = rx + ux * a + px * h
        tmpJoint[1] = ry + uy * a + py * h
        tmpJoint[2] = rz + uz * a + pz * h

        aimBoneModelDir(rootIdx, midIdx, tmpJoint[0] - rx, tmpJoint[1] - ry, tmpJoint[2] - rz)
        // Re-read mid position after rotating root
        val mAfter = globalMats[midIdx]
        aimBoneModelDir(midIdx, endIdx, tgtX - mAfter[12], tgtY - mAfter[13], tgtZ - mAfter[14])
    }

    private fun applyOnFootProceduralLayer() {
        // Blend out procedural locomotion smoothly during the one-shot StartWalking intro
        val procBlend = if (currentPoseMode == GlbPoseMode.ON_FOOT && !startWalkDone && activeAnimIndex == model.startWalkingAnimIndex) {
            (1f - startWalkWeight).coerceIn(0f, 1f)
        } else 1f
        if (procBlend <= 0.01f) return

        val s = stridePhase
        val breath = sin(animTime * 2.1f)
        val idleSway = sin(animTime * 1.15f)
        val idleW = idleWeight * procBlend
        val walkW = walkWeight * procBlend
        val runW = runWeight * procBlend
        val crouchW = curCrouchBlend

        // Spine lean, breathing, twist + aim pitch tracking & shooting kickback
        val aim = curAimPitch
        val heavyMult = if (curWeaponId == 4 || curWeaponId == 2) 1.35f else 1.0f
        val spineRecoilBack = -curRecoil * 0.085f * heavyMult
        val spineForward = (0.02f * idleW + 0.07f * walkW + 0.18f * runW + 0.24f * crouchW) +
            breath * 0.015f * idleW - aim * 0.48f + spineRecoilBack
        val spineTwist = (sin(s) * 0.07f * walkW + sin(s) * 0.12f * runW)
        val spineRoll = (idleSway * 0.014f * idleW + cos(s) * 0.020f * walkW) +
            (if (curReloading) sin(curReloadProgress * 3.1415927f) * 0.06f else 0f)
        rotateBoneModelAxis(model.spineNodeIndex, 1f, 0f, 0f, spineForward * 0.55f)
        rotateBoneModelAxis(model.spine1NodeIndex, 1f, 0f, 0f, spineForward * 0.45f)
        rotateBoneModelAxis(model.spine2NodeIndex, 0f, 1f, 0f, spineTwist)
        rotateBoneModelAxis(model.spineNodeIndex, 0f, 0f, 1f, spineRoll)
        // Track vertical aim smoothly with neck & head (counter-canceling base locomotion lean)
        val headPitchNet = -((0.02f * idleW + 0.07f * walkW + 0.18f * runW + 0.24f * crouchW) * 0.65f) - aim * 0.42f
        rotateBoneModelAxis(model.neckNodeIndex, 1f, 0f, 0f, headPitchNet)
        rotateBoneModelAxis(model.headNodeIndex, 0f, 1f, 0f, -spineTwist * 0.55f + sin(animTime * 0.72f) * 0.03f * idleW)

        // Legs: idle planted stance, walk stride, athletic run stride, crouch bend
        val walkSwing = 0.44f * walkW * (1f - crouchW * 0.22f)
        val runSwing = 0.78f * runW
        val legAmp = walkSwing + runSwing
        val sinL = sin(s)
        val sinR = -sinL
        val liftL = max(0f, cos(s))
        val liftR = max(0f, -cos(s))

        val hipPitchL = -legAmp * sinL - 0.55f * crouchW - 0.06f * runW
        val hipPitchR = -legAmp * sinR - 0.55f * crouchW - 0.06f * runW
        val kneeBendL = max(0f, -sinL) * (0.28f * walkW + 0.65f * runW) + liftL * (0.48f * walkW + 0.92f * runW) + 0.72f * crouchW + 0.04f * idleW
        val kneeBendR = max(0f, -sinR) * (0.28f * walkW + 0.65f * runW) + liftR * (0.48f * walkW + 0.92f * runW) + 0.72f * crouchW + 0.04f * idleW

        // Rotate thighs & knees in model space (+X right->left axis: negative pitches thigh forward, positive bends knee back)
        rotateBoneModelAxis(model.leftUpLegNodeIndex, 1f, 0f, 0f, hipPitchL)
        rotateBoneModelAxis(model.leftLegNodeIndex, 1f, 0f, 0f, kneeBendL)
        rotateBoneModelAxis(model.leftFootNodeIndex, 1f, 0f, 0f, -(hipPitchL + kneeBendL) * 0.70f)

        rotateBoneModelAxis(model.rightUpLegNodeIndex, 1f, 0f, 0f, hipPitchR)
        rotateBoneModelAxis(model.rightLegNodeIndex, 1f, 0f, 0f, kneeBendR)
        rotateBoneModelAxis(model.rightFootNodeIndex, 1f, 0f, 0f, -(hipPitchR + kneeBendR) * 0.70f)

        // Two-handed weapon aim stance, shooting recoil & layered reload (active even while running!)
        val cosA = cos(aim)
        val sinA = sin(aim)
        val rReach = if (curWeaponId == 0) 0.34f else 0.28f
        val rKickZ = -curRecoil * (when (curWeaponId) { 4 -> 0.085f; 2 -> 0.072f; 3 -> 0.046f; else -> 0.032f })
        val rKickY = curRecoil * (when (curWeaponId) { 4 -> 0.046f; 2 -> 0.038f; 3 -> 0.022f; else -> 0.015f })
        val runBobY = sin(s * 2f) * 0.018f * runW + sin(s * 2f) * 0.008f * walkW
        val runBobX = cos(s) * 0.014f * runW
        val reloadTilt = if (curReloading) sin(curReloadProgress * 3.1415927f) else 0f

        val rSh = globalMats[model.rightArmNodeIndex]
        val lSh = globalMats[model.leftArmNodeIndex]
        val rTgtX = rSh[12] - 0.025f + runBobX + reloadTilt * 0.05f
        val rTgtY = rSh[13] - 0.13f + sinA * rReach + rKickY + breath * 0.009f * idleW + runBobY - reloadTilt * 0.04f
        val rTgtZ = rSh[14] + cosA * rReach + rKickZ
        solveTwoBoneIkModel(
            model.rightArmNodeIndex, model.rightForeArmNodeIndex, model.rightHandNodeIndex,
            rTgtX, rTgtY, rTgtZ,
            poleX = -0.60f, poleY = -0.76f, poleZ = -0.24f,
        )
        // Point right-hand wrist vertically along aimPitch so the gun barrel tracks where the player aims
        rotateBoneModelAxis(model.rightHandNodeIndex, 1f, 0f, 0f, -aim * 0.65f - curRecoil * 0.16f * heavyMult)

        // Left hand: grips weapon forend/handguard by default, or performs full reload motion even while running
        val forendDist = when (curWeaponId) {
            0 -> 0.08f // compact two-hand pistol grip
            1 -> 0.20f // MP5 handguard
            2 -> 0.24f // M870 pump forend
            3 -> 0.25f // AK-M wood handguard
            else -> 0.27f // AWM chassis forend
        }
        val fTgtX = rTgtX + (if (curWeaponId == 0) 0.035f else 0.018f)
        val fTgtY = rTgtY + sinA * forendDist + (if (curWeaponId == 0) -0.02f else -0.01f)
        val fTgtZ = rTgtZ + cosA * forendDist

        val lTgtX: Float
        val lTgtY: Float
        val lTgtZ: Float
        if (curReloading) {
            val rp = curReloadProgress
            when {
                // Phase 1: drop left hand down to mag pouch
                rp < 0.28f -> {
                    val u = (rp / 0.28f)
                    val sU = u * u * (3f - 2f * u)
                    lTgtX = fTgtX + (lSh[12] + 0.06f - fTgtX) * sU
                    lTgtY = fTgtY + (lSh[13] - 0.36f - fTgtY) * sU
                    lTgtZ = fTgtZ + (lSh[14] + 0.10f - fTgtZ) * sU
                }
                // Phase 2: bring new magazine up into receiver well
                rp < 0.58f -> {
                    val u = ((rp - 0.28f) / 0.30f)
                    val sU = u * u * (3f - 2f * u)
                    val magX = rTgtX + 0.01f
                    val magY = rTgtY - 0.075f
                    val magZ = rTgtZ + cosA * 0.11f
                    lTgtX = (lSh[12] + 0.06f) + (magX - (lSh[12] + 0.06f)) * sU
                    lTgtY = (lSh[13] - 0.36f) + (magY - (lSh[13] - 0.36f)) * sU
                    lTgtZ = (lSh[14] + 0.10f) + (magZ - (lSh[14] + 0.10f)) * sU
                }
                // Phase 3: rack bolt / charging handle
                rp < 0.80f -> {
                    val u = ((rp - 0.58f) / 0.22f)
                    val rackPull = sin(u * 3.1415927f) * 0.09f
                    lTgtX = rTgtX + 0.01f
                    lTgtY = rTgtY + 0.045f
                    lTgtZ = rTgtZ + cosA * 0.12f - rackPull
                }
                // Phase 4: return smoothly to weapon forend
                else -> {
                    val u = ((rp - 0.80f) / 0.20f)
                    val sU = u * u * (3f - 2f * u)
                    lTgtX = (rTgtX + 0.01f) + (fTgtX - (rTgtX + 0.01f)) * sU
                    lTgtY = (rTgtY + 0.045f) + (fTgtY - (rTgtY + 0.045f)) * sU
                    lTgtZ = (rTgtZ + cosA * 0.12f) + (fTgtZ - (rTgtZ + cosA * 0.12f)) * sU
                }
            }
        } else {
            lTgtX = fTgtX
            lTgtY = fTgtY
            lTgtZ = fTgtZ
        }
        solveTwoBoneIkModel(
            model.leftArmNodeIndex, model.leftForeArmNodeIndex, model.leftHandNodeIndex,
            lTgtX, lTgtY, lTgtZ,
            poleX = 0.55f, poleY = -0.82f, poleZ = -0.22f,
        )
    }

    private fun applyVehicleSitLayer(spec: GlbVehiclePoseSpec?) {
        val sp = spec ?: return
        // Torso lean/recline + turning yaw + cornering lean
        rotateBoneModelAxis(model.spineNodeIndex, 1f, 0f, 0f, sp.torsoPitch * 0.55f)
        rotateBoneModelAxis(model.spine1NodeIndex, 1f, 0f, 0f, sp.torsoPitch * 0.45f)
        rotateBoneModelAxis(model.spine2NodeIndex, 0f, 1f, 0f, sp.torsoYaw)
        rotateBoneModelAxis(model.spineNodeIndex, 0f, 0f, 1f, sp.torsoRoll)

        // Subtle forward clavicle reach for comfortable handlebar/steering grip
        if (sp.clavicleReach > 0.01f) {
            rotateBoneModelAxis(model.leftShoulderNodeIndex, 0f, 1f, 0f, -0.26f * sp.clavicleReach)
            rotateBoneModelAxis(model.rightShoulderNodeIndex, 0f, 1f, 0f, 0.26f * sp.clavicleReach)
        }

        // Keep head upright looking forward and turning gently into turns
        rotateBoneModelAxis(model.neckNodeIndex, 1f, 0f, 0f, -sp.torsoPitch * 0.65f)
        rotateBoneModelAxis(model.headNodeIndex, 0f, 1f, 0f, sp.headYaw - sp.torsoYaw * 0.55f)
        rotateBoneModelAxis(model.headNodeIndex, 0f, 0f, 1f, -sp.torsoRoll * 0.5f)

        // Legs: exact 2-bone IK from hips on seat to footrest pegs / car pedals
        solveTwoBoneIkModel(
            model.leftUpLegNodeIndex, model.leftLegNodeIndex, model.leftFootNodeIndex,
            sp.footLX, sp.footLY, sp.footLZ,
            poleX = 0.25f, poleY = 0.55f, poleZ = 1.0f,
        )
        solveTwoBoneIkModel(
            model.rightUpLegNodeIndex, model.rightLegNodeIndex, model.rightFootNodeIndex,
            sp.footRX, sp.footRY, sp.footRZ,
            poleX = -0.25f, poleY = 0.55f, poleZ = 1.0f,
        )
        // Flatten feet slightly onto pegs / pedals
        aimBoneModelDir(model.leftFootNodeIndex, model.nodes[model.leftFootNodeIndex].children.firstOrNull() ?: -1, 0f, -0.15f, 1f)
        aimBoneModelDir(model.rightFootNodeIndex, model.nodes[model.rightFootNodeIndex].children.firstOrNull() ?: -1, 0f, -0.15f, 1f)

        // Arms: exact 2-bone IK from shoulders straight onto steered handlebar grips / steering wheel rim
        solveTwoBoneIkModel(
            model.leftArmNodeIndex, model.leftForeArmNodeIndex, model.leftHandNodeIndex,
            sp.handLX, sp.handLY, sp.handLZ,
            poleX = 0.65f, poleY = -0.75f, poleZ = -0.35f,
        )
        solveTwoBoneIkModel(
            model.rightArmNodeIndex, model.rightForeArmNodeIndex, model.rightHandNodeIndex,
            sp.handRX, sp.handRY, sp.handRZ,
            poleX = -0.65f, poleY = -0.75f, poleZ = -0.35f,
        )
    }

    private fun applySkydiveLayer() {
        val db = curDiveBlend
        val flutter = sin(animTime * 9.0f) * 0.04f
        // Pitch belly toward earth (steeper when diving fast)
        rotateBoneModelAxis(model.hipsNodeIndex, 1f, 0f, 0f, 1.05f + 0.35f * db)
        rotateBoneModelAxis(model.spine1NodeIndex, 1f, 0f, 0f, -0.28f)
        rotateBoneModelAxis(model.neckNodeIndex, 1f, 0f, 0f, -0.62f)
        // Legs bent back slightly in skydiving arch
        rotateBoneModelAxis(model.leftUpLegNodeIndex, 1f, 0f, 0f, 0.25f)
        rotateBoneModelAxis(model.leftLegNodeIndex, 1f, 0f, 0f, 0.65f - 0.35f * db + flutter)
        rotateBoneModelAxis(model.rightUpLegNodeIndex, 1f, 0f, 0f, 0.25f)
        rotateBoneModelAxis(model.rightLegNodeIndex, 1f, 0f, 0f, 0.65f - 0.35f * db - flutter)
        // Spread-eagle arms (tuck closer when diving)
        val lSh = globalMats[model.leftArmNodeIndex]
        val rSh = globalMats[model.rightArmNodeIndex]
        solveTwoBoneIkModel(
            model.leftArmNodeIndex, model.leftForeArmNodeIndex, model.leftHandNodeIndex,
            lSh[12] + 0.40f - 0.16f * db, lSh[13] + 0.14f + flutter * 0.25f, lSh[14] - 0.12f - 0.22f * db,
            poleX = 0.2f, poleY = 0.8f, poleZ = 0.3f,
        )
        solveTwoBoneIkModel(
            model.rightArmNodeIndex, model.rightForeArmNodeIndex, model.rightHandNodeIndex,
            rSh[12] - 0.40f + 0.16f * db, rSh[13] + 0.14f - flutter * 0.25f, rSh[14] - 0.12f - 0.22f * db,
            poleX = -0.2f, poleY = 0.8f, poleZ = 0.3f,
        )
    }

    private fun applyParachuteLayer() {
        val sway = sin(animTime * 2.4f) * 0.05f
        // Upright harness hang with slightly tucked legs
        rotateBoneModelAxis(model.hipsNodeIndex, 0f, 0f, 1f, sway)
        rotateBoneModelAxis(model.leftUpLegNodeIndex, 1f, 0f, 0f, -0.35f)
        rotateBoneModelAxis(model.leftLegNodeIndex, 1f, 0f, 0f, 0.55f)
        rotateBoneModelAxis(model.rightUpLegNodeIndex, 1f, 0f, 0f, -0.28f)
        rotateBoneModelAxis(model.rightLegNodeIndex, 1f, 0f, 0f, 0.48f)
        // Both hands raised gripping parachute canopy risers above shoulders
        val lSh = globalMats[model.leftArmNodeIndex]
        val rSh = globalMats[model.rightArmNodeIndex]
        solveTwoBoneIkModel(
            model.leftArmNodeIndex, model.leftForeArmNodeIndex, model.leftHandNodeIndex,
            lSh[12] + 0.08f, lSh[13] + 0.40f, lSh[14] + 0.08f,
            poleX = 0.8f, poleY = 0.0f, poleZ = 0.4f,
        )
        solveTwoBoneIkModel(
            model.rightArmNodeIndex, model.rightForeArmNodeIndex, model.rightHandNodeIndex,
            rSh[12] - 0.08f, rSh[13] + 0.40f, rSh[14] + 0.08f,
            poleX = -0.8f, poleY = 0.0f, poleZ = 0.4f,
        )
    }

    private fun applyDeadLayer() {
        val fall = curDeathAnim.coerceIn(0f, 1f)
        val e = fall * fall * (3f - 2f * fall)
        rotateBoneModelAxis(model.hipsNodeIndex, 1f, 0f, 0f, -1.52f * e)
        rotateBoneModelAxis(model.leftUpLegNodeIndex, 0f, 0f, 1f, 0.14f * e)
        rotateBoneModelAxis(model.rightUpLegNodeIndex, 0f, 0f, 1f, -0.18f * e)
        rotateBoneModelAxis(model.leftLegNodeIndex, 1f, 0f, 0f, 0.22f * e)
        rotateBoneModelAxis(model.rightLegNodeIndex, 1f, 0f, 0f, 0.35f * e)
        val lSh = globalMats[model.leftArmNodeIndex]
        val rSh = globalMats[model.rightArmNodeIndex]
        solveTwoBoneIkModel(
            model.leftArmNodeIndex, model.leftForeArmNodeIndex, model.leftHandNodeIndex,
            lSh[12] + 0.32f, lSh[13] - 0.10f, lSh[14] + 0.18f,
            poleX = 0.5f, poleY = 0.6f, poleZ = -0.3f,
        )
        solveTwoBoneIkModel(
            model.rightArmNodeIndex, model.rightForeArmNodeIndex, model.rightHandNodeIndex,
            rSh[12] - 0.28f, rSh[13] - 0.10f, rSh[14] + 0.24f,
            poleX = -0.5f, poleY = 0.6f, poleZ = -0.3f,
        )
    }

    private fun applyAnimation(anim: GlbAnimation, time: Float, weight: Float) {
        val tClamped = time.coerceIn(0f, anim.duration)
        for (ch in anim.channels) {
            val nIdx = ch.targetNode
            when (ch.path) {
                GlbAnimPath.TRANSLATION -> {
                    sampleVec(ch.sampler, tClamped, tmpSampleT, 3)
                    if (weight >= 0.999f) {
                        localT[nIdx][0] = tmpSampleT[0]
                        localT[nIdx][1] = tmpSampleT[1]
                        localT[nIdx][2] = tmpSampleT[2]
                    } else {
                        localT[nIdx][0] += (tmpSampleT[0] - localT[nIdx][0]) * weight
                        localT[nIdx][1] += (tmpSampleT[1] - localT[nIdx][1]) * weight
                        localT[nIdx][2] += (tmpSampleT[2] - localT[nIdx][2]) * weight
                    }
                }
                GlbAnimPath.SCALE -> {
                    sampleVec(ch.sampler, tClamped, tmpSampleS, 3)
                    if (weight >= 0.999f) {
                        localS[nIdx][0] = tmpSampleS[0]
                        localS[nIdx][1] = tmpSampleS[1]
                        localS[nIdx][2] = tmpSampleS[2]
                    } else {
                        localS[nIdx][0] += (tmpSampleS[0] - localS[nIdx][0]) * weight
                        localS[nIdx][1] += (tmpSampleS[1] - localS[nIdx][1]) * weight
                        localS[nIdx][2] += (tmpSampleS[2] - localS[nIdx][2]) * weight
                    }
                }
                GlbAnimPath.ROTATION -> {
                    sampleQuat(ch.sampler, tClamped, tmpSampleR)
                    if (weight >= 0.999f) {
                        localR[nIdx][0] = tmpSampleR[0]
                        localR[nIdx][1] = tmpSampleR[1]
                        localR[nIdx][2] = tmpSampleR[2]
                        localR[nIdx][3] = tmpSampleR[3]
                    } else {
                        GlbMath.slerp(localR[nIdx], tmpSampleR, weight, localR[nIdx])
                    }
                }
            }
        }
    }

    private fun findKeyframe(times: FloatArray, t: Float): Int {
        var lo = 0
        var hi = times.size - 2
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (times[mid + 1] <= t) lo = mid + 1 else hi = mid - 1
        }
        return lo.coerceIn(0, (times.size - 2).coerceAtLeast(0))
    }

    private fun sampleVec(s: GlbAnimSampler, t: Float, out: FloatArray, comps: Int) {
        val times = s.times
        if (times.isEmpty()) return
        if (times.size == 1 || t <= times[0]) {
            val off = if (s.interpolation == GlbInterp.CUBICSPLINE) comps else 0
            for (c in 0 until comps) out[c] = s.values[off + c]
            return
        }
        if (t >= times.last()) {
            val base = (times.size - 1) * comps * (if (s.interpolation == GlbInterp.CUBICSPLINE) 3 else 1) +
                (if (s.interpolation == GlbInterp.CUBICSPLINE) comps else 0)
            for (c in 0 until comps) out[c] = s.values[base + c]
            return
        }
        val i = findKeyframe(times, t)
        val t0 = times[i]
        val t1 = times[i + 1]
        val dt = (t1 - t0).coerceAtLeast(1e-6f)
        val u = ((t - t0) / dt).coerceIn(0f, 1f)
        when (s.interpolation) {
            GlbInterp.STEP -> {
                val base = i * comps
                for (c in 0 until comps) out[c] = s.values[base + c]
            }
            GlbInterp.LINEAR -> {
                val b0 = i * comps
                val b1 = (i + 1) * comps
                for (c in 0 until comps) out[c] = s.values[b0 + c] + (s.values[b1 + c] - s.values[b0 + c]) * u
            }
            GlbInterp.CUBICSPLINE -> {
                val stride = comps * 3
                val p0 = i * stride + comps
                val m0 = i * stride + comps * 2
                val a1 = (i + 1) * stride
                val p1 = (i + 1) * stride + comps
                val u2 = u * u
                val u3 = u2 * u
                val h00 = 2f * u3 - 3f * u2 + 1f
                val h10 = u3 - 2f * u2 + u
                val h01 = -2f * u3 + 3f * u2
                val h11 = u3 - u2
                for (c in 0 until comps) {
                    out[c] = h00 * s.values[p0 + c] + h10 * dt * s.values[m0 + c] +
                        h01 * s.values[p1 + c] + h11 * dt * s.values[a1 + c]
                }
            }
        }
    }

    private val tmpQ0 = FloatArray(4)
    private val tmpQ1 = FloatArray(4)

    private fun sampleQuat(s: GlbAnimSampler, t: Float, out: FloatArray) {
        val times = s.times
        if (times.isEmpty()) return
        if (times.size == 1 || t <= times[0]) {
            val off = if (s.interpolation == GlbInterp.CUBICSPLINE) 4 else 0
            for (c in 0 until 4) out[c] = s.values[off + c]
            GlbMath.normalizeQuat(out, 0)
            return
        }
        if (t >= times.last()) {
            val base = (times.size - 1) * 4 * (if (s.interpolation == GlbInterp.CUBICSPLINE) 3 else 1) +
                (if (s.interpolation == GlbInterp.CUBICSPLINE) 4 else 0)
            for (c in 0 until 4) out[c] = s.values[base + c]
            GlbMath.normalizeQuat(out, 0)
            return
        }
        val i = findKeyframe(times, t)
        val t0 = times[i]
        val t1 = times[i + 1]
        val u = ((t - t0) / (t1 - t0).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
        if (s.interpolation == GlbInterp.STEP) {
            for (c in 0 until 4) out[c] = s.values[i * 4 + c]
            GlbMath.normalizeQuat(out, 0)
            return
        }
        if (s.interpolation == GlbInterp.CUBICSPLINE) {
            sampleVec(s, t, out, 4)
            GlbMath.normalizeQuat(out, 0)
            return
        }
        val b0 = i * 4
        val b1 = (i + 1) * 4
        for (c in 0 until 4) {
            tmpQ0[c] = s.values[b0 + c]
            tmpQ1[c] = s.values[b1 + c]
        }
        GlbMath.slerp(tmpQ0, tmpQ1, u, out)
    }

    private val maxVerts = model.primitives.maxOfOrNull { it.vertexCount } ?: 0
    private val scratchSx = FloatArray(maxVerts)
    private val scratchSy = FloatArray(maxVerts)
    private val scratchSz = FloatArray(maxVerts)
    private val scratchNx = FloatArray(maxVerts)
    private val scratchNy = FloatArray(maxVerts)
    private val scratchNz = FloatArray(maxVerts)

    private fun computeSkinnedVerts(primIdx: Int) {
        val prim = model.primitives[primIdx]
        val vCount = prim.vertexCount
        val skinned = prim.skinIndex in model.skins.indices && prim.joints != null && prim.weights != null
        val skinM = if (skinned) skinMats[prim.skinIndex] else globalMats[prim.meshNodeIndex]
        val pos = prim.positions
        val nrm = prim.normals
        if (skinned) {
            val jts = prim.joints!!
            val wts = prim.weights!!
            for (v in 0 until vCount) {
                val p3 = v * 3
                val px = pos[p3]; val py = pos[p3 + 1]; val pz = pos[p3 + 2]
                val nnx = nrm[p3]; val nny = nrm[p3 + 1]; val nnz = nrm[p3 + 2]
                val j4 = v * 4
                var ox = 0f; var oy = 0f; var oz = 0f
                var onx = 0f; var ony = 0f; var onz = 0f
                for (k in 0 until 4) {
                    val w = wts[j4 + k]
                    if (w <= 0f) continue
                    val mo = jts[j4 + k] * 16
                    if (mo < 0 || mo + 15 >= skinM.size) continue
                    ox += w * (skinM[mo] * px + skinM[mo + 4] * py + skinM[mo + 8] * pz + skinM[mo + 12])
                    oy += w * (skinM[mo + 1] * px + skinM[mo + 5] * py + skinM[mo + 9] * pz + skinM[mo + 13])
                    oz += w * (skinM[mo + 2] * px + skinM[mo + 6] * py + skinM[mo + 10] * pz + skinM[mo + 14])
                    onx += w * (skinM[mo] * nnx + skinM[mo + 4] * nny + skinM[mo + 8] * nnz)
                    ony += w * (skinM[mo + 1] * nnx + skinM[mo + 5] * nny + skinM[mo + 9] * nnz)
                    onz += w * (skinM[mo + 2] * nnx + skinM[mo + 6] * nny + skinM[mo + 10] * nnz)
                }
                val nl = sqrt(onx * onx + ony * ony + onz * onz)
                val invNl = if (nl > 1e-6f) 1f / nl else 1f
                scratchSx[v] = ox; scratchSy[v] = oy; scratchSz[v] = oz
                scratchNx[v] = onx * invNl; scratchNy[v] = ony * invNl; scratchNz[v] = onz * invNl
            }
        } else {
            for (v in 0 until vCount) {
                val p3 = v * 3
                val px = pos[p3]; val py = pos[p3 + 1]; val pz = pos[p3 + 2]
                val nnx = nrm[p3]; val nny = nrm[p3 + 1]; val nnz = nrm[p3 + 2]
                scratchSx[v] = skinM[0] * px + skinM[4] * py + skinM[8] * pz + skinM[12]
                scratchSy[v] = skinM[1] * px + skinM[5] * py + skinM[9] * pz + skinM[13]
                scratchSz[v] = skinM[2] * px + skinM[6] * py + skinM[10] * pz + skinM[14]
                val onx = skinM[0] * nnx + skinM[4] * nny + skinM[8] * nnz
                val ony = skinM[1] * nnx + skinM[5] * nny + skinM[9] * nnz
                val onz = skinM[2] * nnx + skinM[6] * nny + skinM[10] * nnz
                val nl = sqrt(onx * onx + ony * ony + onz * onz)
                val invNl = if (nl > 1e-6f) 1f / nl else 1f
                scratchNx[v] = onx * invNl; scratchNy[v] = ony * invNl; scratchNz[v] = onz * invNl
            }
        }
    }

    /**
     * Skins unique vertices of primitive [primIdx] into interleaved `[px, py, pz, nx, ny, nz, u, v]`
     * floats (8 floats per unique vertex) for fast indexed `glDrawElements` rendering.
     */
    fun skinPrimitiveUnique(primIdx: Int, outInterleaved: FloatArray): Int {
        val prim = model.primitives[primIdx]
        computeSkinnedVerts(primIdx)
        val uvs = prim.uvs
        val vCount = prim.vertexCount
        var outOff = 0
        for (v in 0 until vCount) {
            outInterleaved[outOff] = scratchSx[v]
            outInterleaved[outOff + 1] = scratchSy[v]
            outInterleaved[outOff + 2] = scratchSz[v]
            outInterleaved[outOff + 3] = scratchNx[v]
            outInterleaved[outOff + 4] = scratchNy[v]
            outInterleaved[outOff + 5] = scratchNz[v]
            outInterleaved[outOff + 6] = uvs[v * 2]
            outInterleaved[outOff + 7] = uvs[v * 2 + 1]
            outOff += 8
        }
        return vCount
    }

    /**
     * Skins primitive [primIdx] into interleaved `[px, py, pz, nx, ny, nz, u, v]` triangle-list
     * floats (8 floats per output index vertex) in model space.
     */
    fun skinPrimitive(primIdx: Int, outInterleaved: FloatArray): Int {
        val prim = model.primitives[primIdx]
        val idxArr = prim.indices
        computeSkinnedVerts(primIdx)
        val uvs = prim.uvs
        var outOff = 0
        for (ii in idxArr.indices) {
            val v = idxArr[ii]
            outInterleaved[outOff] = scratchSx[v]
            outInterleaved[outOff + 1] = scratchSy[v]
            outInterleaved[outOff + 2] = scratchSz[v]
            outInterleaved[outOff + 3] = scratchNx[v]
            outInterleaved[outOff + 4] = scratchNy[v]
            outInterleaved[outOff + 5] = scratchNz[v]
            outInterleaved[outOff + 6] = uvs[v * 2]
            outInterleaved[outOff + 7] = uvs[v * 2 + 1]
            outOff += 8
        }
        return idxArr.size
    }

    /**
     * Computes an orthonormal world-space matrix anchored to `mixamorig_RightHand`
     * with bone scale stripped so attached weapons retain exact game-world dimensions.
     */
    fun computeRightHandWorldMatrix(rootModelMat: FloatArray, outMat: FloatArray): Boolean {
        val rh = model.rightHandNodeIndex
        if (rh !in 0 until nodeCount) return false
        GlbMath.mulMat4(rootModelMat, 0, globalMats[rh], 0, outMat, 0)
        // Strip scale from basis vectors so Mixamo cm/m rigs never shrink or blow up weapons
        for (col in 0..2) {
            val o = col * 4
            val l = sqrt(outMat[o] * outMat[o] + outMat[o + 1] * outMat[o + 1] + outMat[o + 2] * outMat[o + 2])
            if (l > 1e-6f) {
                val inv = 1f / l
                outMat[o] *= inv; outMat[o + 1] *= inv; outMat[o + 2] *= inv
            }
            outMat[o + 3] = 0f
        }
        outMat[15] = 1f
        return true
    }
}

internal object GlbMath {
    fun setIdentity(m: FloatArray, off: Int) {
        m[off] = 1f; m[off + 1] = 0f; m[off + 2] = 0f; m[off + 3] = 0f
        m[off + 4] = 0f; m[off + 5] = 1f; m[off + 6] = 0f; m[off + 7] = 0f
        m[off + 8] = 0f; m[off + 9] = 0f; m[off + 10] = 1f; m[off + 11] = 0f
        m[off + 12] = 0f; m[off + 13] = 0f; m[off + 14] = 0f; m[off + 15] = 1f
    }

    fun trsToMat4(t: FloatArray, r: FloatArray, s: FloatArray, out: FloatArray) {
        val x = r[0]; val y = r[1]; val z = r[2]; val w = r[3]
        val x2 = x + x; val y2 = y + y; val z2 = z + z
        val xx = x * x2; val xy = x * y2; val xz = x * z2
        val yy = y * y2; val yz = y * z2; val zz = z * z2
        val wx = w * x2; val wy = w * y2; val wz = w * z2
        val sx = s[0]; val sy = s[1]; val sz = s[2]
        out[0] = (1f - (yy + zz)) * sx
        out[1] = (xy + wz) * sx
        out[2] = (xz - wy) * sx
        out[3] = 0f
        out[4] = (xy - wz) * sy
        out[5] = (1f - (xx + zz)) * sy
        out[6] = (yz + wx) * sy
        out[7] = 0f
        out[8] = (xz + wy) * sz
        out[9] = (yz - wx) * sz
        out[10] = (1f - (xx + yy)) * sz
        out[11] = 0f
        out[12] = t[0]
        out[13] = t[1]
        out[14] = t[2]
        out[15] = 1f
    }

    fun mulMat4(a: FloatArray, aOff: Int, b: FloatArray, bOff: Int, out: FloatArray, oOff: Int) {
        for (col in 0..3) {
            val bc = bOff + col * 4
            val b0 = b[bc]; val b1 = b[bc + 1]; val b2 = b[bc + 2]; val b3 = b[bc + 3]
            val oc = oOff + col * 4
            out[oc] = a[aOff] * b0 + a[aOff + 4] * b1 + a[aOff + 8] * b2 + a[aOff + 12] * b3
            out[oc + 1] = a[aOff + 1] * b0 + a[aOff + 5] * b1 + a[aOff + 9] * b2 + a[aOff + 13] * b3
            out[oc + 2] = a[aOff + 2] * b0 + a[aOff + 6] * b1 + a[aOff + 10] * b2 + a[aOff + 14] * b3
            out[oc + 3] = a[aOff + 3] * b0 + a[aOff + 7] * b1 + a[aOff + 11] * b2 + a[aOff + 15] * b3
        }
    }

    fun evalHierarchy(
        nodes: List<GlbNode>,
        roots: IntArray,
        localT: Array<FloatArray>,
        localR: Array<FloatArray>,
        localS: Array<FloatArray>,
        outGlobal: Array<FloatArray>,
    ) {
        val localTmp = FloatArray(16)
        fun visit(idx: Int, parentMat: FloatArray?) {
            trsToMat4(localT[idx], localR[idx], localS[idx], localTmp)
            if (parentMat == null) {
                System.arraycopy(localTmp, 0, outGlobal[idx], 0, 16)
            } else {
                mulMat4(parentMat, 0, localTmp, 0, outGlobal[idx], 0)
            }
            val n = nodes[idx]
            for (c in n.children) {
                if (c in 0 until nodes.size) visit(c, outGlobal[idx])
            }
        }
        for (r in roots) {
            if (r in 0 until nodes.size) visit(r, null)
        }
    }

    fun transformPoint(m: FloatArray, x: Float, y: Float, z: Float, out: FloatArray) {
        out[0] = m[0] * x + m[4] * y + m[8] * z + m[12]
        out[1] = m[1] * x + m[5] * y + m[9] * z + m[13]
        out[2] = m[2] * x + m[6] * y + m[10] * z + m[14]
    }

    fun normalizeQuat(q: FloatArray, off: Int) {
        val l = sqrt(q[off] * q[off] + q[off + 1] * q[off + 1] + q[off + 2] * q[off + 2] + q[off + 3] * q[off + 3])
        if (l > 1e-6f) {
            val inv = 1f / l
            q[off] *= inv; q[off + 1] *= inv; q[off + 2] *= inv; q[off + 3] *= inv
        } else {
            q[off] = 0f; q[off + 1] = 0f; q[off + 2] = 0f; q[off + 3] = 1f
        }
    }

    fun slerp(a: FloatArray, b: FloatArray, t: Float, out: FloatArray) {
        var bx = b[0]; var by = b[1]; var bz = b[2]; var bw = b[3]
        var dot = a[0] * bx + a[1] * by + a[2] * bz + a[3] * bw
        if (dot < 0f) {
            dot = -dot; bx = -bx; by = -by; bz = -bz; bw = -bw
        }
        if (dot > 0.9995f) {
            out[0] = a[0] + (bx - a[0]) * t
            out[1] = a[1] + (by - a[1]) * t
            out[2] = a[2] + (bz - a[2]) * t
            out[3] = a[3] + (bw - a[3]) * t
            normalizeQuat(out, 0)
            return
        }
        val theta = acos(dot.coerceIn(-1f, 1f))
        val sinTheta = sin(theta).coerceAtLeast(1e-6f)
        val w0 = sin((1f - t) * theta) / sinTheta
        val w1 = sin(t * theta) / sinTheta
        out[0] = a[0] * w0 + bx * w1
        out[1] = a[1] * w0 + by * w1
        out[2] = a[2] * w0 + bz * w1
        out[3] = a[3] * w0 + bw * w1
    }

    fun decomposeMatrix(m: FloatArray, outT: FloatArray, outR: FloatArray, outS: FloatArray) {
        outT[0] = m[12]; outT[1] = m[13]; outT[2] = m[14]
        val sx = sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]).coerceAtLeast(1e-6f)
        val sy = sqrt(m[4] * m[4] + m[5] * m[5] + m[6] * m[6]).coerceAtLeast(1e-6f)
        val sz = sqrt(m[8] * m[8] + m[9] * m[9] + m[10] * m[10]).coerceAtLeast(1e-6f)
        outS[0] = sx; outS[1] = sy; outS[2] = sz
        val r00 = m[0] / sx; val r10 = m[1] / sx; val r20 = m[2] / sx
        val r01 = m[4] / sy; val r11 = m[5] / sy; val r21 = m[6] / sy
        val r02 = m[8] / sz; val r12 = m[9] / sz; val r22 = m[10] / sz
        val trace = r00 + r11 + r22
        when {
            trace > 0f -> {
                val s = 0.5f / sqrt(trace + 1f)
                outR[3] = 0.25f / s
                outR[0] = (r21 - r12) * s
                outR[1] = (r02 - r20) * s
                outR[2] = (r10 - r01) * s
            }
            r00 > r11 && r00 > r22 -> {
                val s = 2f * sqrt(max(1e-6f, 1f + r00 - r11 - r22))
                outR[3] = (r21 - r12) / s
                outR[0] = 0.25f * s
                outR[1] = (r01 + r10) / s
                outR[2] = (r02 + r20) / s
            }
            r11 > r22 -> {
                val s = 2f * sqrt(max(1e-6f, 1f + r11 - r00 - r22))
                outR[3] = (r02 - r20) / s
                outR[0] = (r01 + r10) / s
                outR[1] = 0.25f * s
                outR[2] = (r12 + r21) / s
            }
            else -> {
                val s = 2f * sqrt(max(1e-6f, 1f + r22 - r00 - r11))
                outR[3] = (r10 - r01) / s
                outR[0] = (r02 + r20) / s
                outR[1] = (r12 + r21) / s
                outR[2] = 0.25f * s
            }
        }
        normalizeQuat(outR, 0)
    }

    fun mulQuat(a: FloatArray, b: FloatArray, out: FloatArray) {
        val ax = a[0]; val ay = a[1]; val az = a[2]; val aw = a[3]
        val bx = b[0]; val by = b[1]; val bz = b[2]; val bw = b[3]
        out[0] = aw * bx + ax * bw + ay * bz - az * by
        out[1] = aw * by - ax * bz + ay * bw + az * bx
        out[2] = aw * bz + ax * by - ay * bx + az * bw
        out[3] = aw * bw - ax * bx - ay * by - az * bz
    }

    fun conjQuat(q: FloatArray, out: FloatArray) {
        out[0] = -q[0]
        out[1] = -q[1]
        out[2] = -q[2]
        out[3] = q[3]
    }

    fun mat4ToQuat(m: FloatArray, outR: FloatArray) {
        val sx = sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]).coerceAtLeast(1e-6f)
        val sy = sqrt(m[4] * m[4] + m[5] * m[5] + m[6] * m[6]).coerceAtLeast(1e-6f)
        val sz = sqrt(m[8] * m[8] + m[9] * m[9] + m[10] * m[10]).coerceAtLeast(1e-6f)
        val r00 = m[0] / sx; val r10 = m[1] / sx; val r20 = m[2] / sx
        val r01 = m[4] / sy; val r11 = m[5] / sy; val r21 = m[6] / sy
        val r02 = m[8] / sz; val r12 = m[9] / sz; val r22 = m[10] / sz
        val trace = r00 + r11 + r22
        when {
            trace > 0f -> {
                val s = 0.5f / sqrt(trace + 1f)
                outR[3] = 0.25f / s
                outR[0] = (r21 - r12) * s
                outR[1] = (r02 - r20) * s
                outR[2] = (r10 - r01) * s
            }
            r00 > r11 && r00 > r22 -> {
                val s = 2f * sqrt(max(1e-6f, 1f + r00 - r11 - r22))
                outR[3] = (r21 - r12) / s
                outR[0] = 0.25f * s
                outR[1] = (r01 + r10) / s
                outR[2] = (r02 + r20) / s
            }
            r11 > r22 -> {
                val s = 2f * sqrt(max(1e-6f, 1f + r11 - r00 - r22))
                outR[3] = (r02 - r20) / s
                outR[0] = (r01 + r10) / s
                outR[1] = 0.25f * s
                outR[2] = (r12 + r21) / s
            }
            else -> {
                val s = 2f * sqrt(max(1e-6f, 1f + r22 - r00 - r11))
                outR[3] = (r10 - r01) / s
                outR[0] = (r02 + r20) / s
                outR[1] = (r12 + r21) / s
                outR[2] = 0.25f * s
            }
        }
        normalizeQuat(outR, 0)
    }

    fun quatFromTo(
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        out: FloatArray,
    ) {
        val dot = (ax * bx + ay * by + az * bz).coerceIn(-1f, 1f)
        if (dot > 0.9999f) {
            out[0] = 0f; out[1] = 0f; out[2] = 0f; out[3] = 1f
            return
        }
        if (dot < -0.9999f) {
            var ox = 0f; var oy = -az; var oz = ay
            var ol = sqrt(ox * ox + oy * oy + oz * oz)
            if (ol < 1e-4f) {
                ox = -ay; oy = ax; oz = 0f
                ol = sqrt(ox * ox + oy * oy + oz * oz).coerceAtLeast(1e-4f)
            }
            out[0] = ox / ol; out[1] = oy / ol; out[2] = oz / ol; out[3] = 0f
            return
        }
        out[0] = ay * bz - az * by
        out[1] = az * bx - ax * bz
        out[2] = ax * by - ay * bx
        out[3] = 1f + dot
        normalizeQuat(out, 0)
    }
}
