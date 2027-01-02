package com.example.game

import androidx.annotation.StringRes
import com.example.R

data class TownDef(
    val name: String,
    val centerX: Float,
    val centerY: Float,
    val halfW: Float,
    val halfH: Float,
    val major: Boolean,
)

object GameConst {
    const val MAP = 12800f
    const val HALF_MAP = MAP * 0.5f
    const val ROAD_EW_Y = HALF_MAP
    const val ROAD_GORARI_X = 3500f
    const val ROAD_BIKRAMGANJ_X = 8200f
    // Scale reference: skinned standing player mesh measures 45.0 units = 1.8 m (25 units/m)
    const val PLAYER_HEIGHT_M = 1.8f
    const val PLAYER_HEIGHT_U = 45.0f
    const val UNITS_PER_METER = PLAYER_HEIGHT_U / PLAYER_HEIGHT_M
    const val FLOOR_HEIGHT_M = 3.2f
    const val FLOOR_HEIGHT = FLOOR_HEIGHT_M * UNITS_PER_METER // 80f (3.2 m)
    const val ROOF_HEIGHT = FLOOR_HEIGHT * 2f // 160f (6.4 m)
    const val DOOR_HEIGHT_M = 2.2f
    const val DOOR_WIDTH_M = 1.2f
    const val DOOR_HEIGHT = DOOR_HEIGHT_M * UNITS_PER_METER // 55f (2.2 m)
    const val DOOR_WIDTH = DOOR_WIDTH_M * UNITS_PER_METER // 30f (1.2 m)
    const val WINDOW_SILL_M = 1.0f
    const val WINDOW_SILL = WINDOW_SILL_M * UNITS_PER_METER // 25f (1.0 m)
    const val WINDOW_HEIGHT = 1.2f * UNITS_PER_METER // 30f (1.2 m)
    const val JUMP_HEIGHT_M = 0.6f
    const val GRAVITY = 620f
    val JUMP_VELOCITY = kotlin.math.sqrt(2f * GRAVITY * JUMP_HEIGHT_M * UNITS_PER_METER)
    const val NUM_PLAYERS = 20
    const val ZONE_HOLD = 28f
    const val ZONE_SHRINK = 24f
    val ZONE_RADII = floatArrayOf(6800f, 4400f, 2600f, 1450f, 700f, 220f)
    val TOWN_GORARI = TownDef("GORARI", ROAD_GORARI_X, ROAD_EW_Y, 1480f, 1460f, major = false)
    val TOWN_BIKRAMGANJ = TownDef("BIKRAMGANJ", ROAD_BIKRAMGANJ_X, ROAD_EW_Y, 2640f, 2500f, major = true)
    val TOWNS = listOf(TOWN_GORARI, TOWN_BIKRAMGANJ)
    val BOT_NAMES = arrayOf(
        "Viper", "Arjun", "Riya", "Kabir", "Sable", "Meera", "Vikram", "Isha",
        "Kestrel", "Rohan", "Anaya", "Dev", "Nova", "Tara", "Nikhil", "Raven",
        "Aryan", "Diya", "Sidd",
    )
}

enum class GamePhase { LOBBY, PLAY, PAUSE, WIN, LOSE }

enum class Difficulty(
    val key: String,
    @StringRes val labelRes: Int,
    val aimErr: Float,
    val rateMult: Float,
    val hpMult: Float,
) {
    EASY("easy", R.string.diff_easy, 0.30f, 1.55f, 0.85f),
    NORMAL("normal", R.string.diff_normal, 0.17f, 1.15f, 1.00f),
    HARD("hard", R.string.diff_hard, 0.085f, 0.88f, 1.18f);

    companion object {
        fun fromKey(key: String?): Difficulty = entries.firstOrNull { it.key == key } ?: NORMAL
    }
}

enum class GraphicsQuality(
    val key: String,
    @StringRes val labelRes: Int,
) {
    LOW("low", R.string.gfx_low),
    MEDIUM("medium", R.string.gfx_medium),
    HIGH("high", R.string.gfx_high);

    companion object {
        fun fromKey(key: String?): GraphicsQuality = entries.firstOrNull { it.key == key } ?: MEDIUM
    }
}

enum class VehicleKind(
    val label: String,
    val width: Float,
    val length: Float,
    val radius: Float,
    val maxSpeed: Float,
    val color: FloatArray,
) {
    KORA("KORA HATCH", 36f, 74f, 28f, 415f, floatArrayOf(0.92f, 0.93f, 0.94f)),
    BUGGY("SAND VIPER", 42f, 72f, 30f, 470f, floatArrayOf(0.95f, 0.62f, 0.14f)),
    MULE("MULE CARGO", 18f, 64f, 19f, 385f, floatArrayOf(0.16f, 0.44f, 0.24f)),
}

data class WeaponDef(
    val id: Int,
    val shortName: String,
    val fullName: String,
    val damage: Float,
    val headMult: Float,
    val rateMs: Float,
    val bulletSpeed: Float,
    val range: Float,
    val pellets: Int,
    val spread: Float,
    val magSize: Int,
    val reloadMs: Float,
    val kick: Float,
    val scopeFov: Float,
    val scopeLabel: String,
    val color: FloatArray,
    val automatic: Boolean = false,
)

val WEAPONS: List<WeaponDef> = listOf(
    WeaponDef(0, "P18C", "P18C Pistol", 18f, 1.85f, 240f, 760f, 520f, 1, 0.020f, 15, 1100f, 0.011f, 42f, "2X", floatArrayOf(0.82f, 0.86f, 0.90f), automatic = false),
    WeaponDef(1, "MP5", "MP5 SMG", 14f, 1.70f, 82f, 780f, 460f, 1, 0.048f, 30, 1380f, 0.008f, 36f, "2X", floatArrayOf(0.28f, 0.78f, 1.00f), automatic = true),
    WeaponDef(2, "M870", "M870 Shotgun", 16f, 1.50f, 720f, 680f, 300f, 7, 0.145f, 6, 1820f, 0.042f, 46f, "2X", floatArrayOf(1.00f, 0.62f, 0.24f), automatic = false),
    WeaponDef(3, "AK-M", "AK-M Rifle", 27f, 2.00f, 118f, 1020f, 980f, 1, 0.024f, 30, 1650f, 0.019f, 28f, "4X", floatArrayOf(0.98f, 0.42f, 0.48f), automatic = true),
    WeaponDef(4, "AWM", "AWM Sniper", 92f, 2.50f, 1250f, 1620f, 1750f, 1, 0.002f, 5, 2150f, 0.058f, 17f, "8X", floatArrayOf(1.00f, 0.85f, 0.20f), automatic = false),
)

data class HudLayout(
    val combatX: Float = 0f,
    val combatY: Float = 0f,
    val utilityX: Float = 0f,
    val utilityY: Float = 0f,
    val weaponsX: Float = 0f,
    val weaponsY: Float = 0f,
    val fireX: Float = 0f,
    val fireY: Float = 0f,
    val fireScale: Float = 1.0f,
) {
    fun clamped(): HudLayout = HudLayout(
        combatX = combatX.coerceIn(-220f, 40f),
        combatY = combatY.coerceIn(-200f, 40f),
        utilityX = utilityX.coerceIn(-30f, 240f),
        utilityY = utilityY.coerceIn(-220f, 40f),
        weaponsX = weaponsX.coerceIn(-180f, 180f),
        weaponsY = weaponsY.coerceIn(-180f, 30f),
        fireX = fireX.coerceIn(-140f, 30f),
        fireY = fireY.coerceIn(-140f, 30f),
        fireScale = fireScale.coerceIn(0.8f, 1.35f),
    )
}

enum class SurfaceType { GRASS, ROAD, INDOORS }

data class GameConfig(
    val name: String = "GHOST_01",
    val diff: Difficulty = Difficulty.NORMAL,
    val fpp: Boolean = false,
    val sens: Float = 1.0f,
    val hudScale: Float = 1.0f,
    val snd: Boolean = true,
    val masterVol: Float = 1.0f,
    val sfxVol: Float = 1.0f,
    val ambientVol: Float = 0.75f,
    val aimAssist: Boolean = true,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.MEDIUM,
    val hudLayout: HudLayout = HudLayout(),
)

data class LifetimeStats(
    val matches: Int = 0,
    val wins: Int = 0,
    val kills: Int = 0,
    val bestRank: Int = 0,
)

class Pillar(val x: Float, val y: Float, val w: Float, val h: Float)

class House(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val wallT: Float,
    val doorW: Float,
    val stairX: Float,
    val stairY1: Float,
    val stairY2: Float,
    val landingLen: Float,
    val pillars: List<Pillar>,
    val wallColor: FloatArray,
    val roofColor: FloatArray,
    val baseY: Float = 0f,
    val minGroundY: Float = baseY,
    val stepGroundY: Float = baseY,
)

class Hut(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val wallT: Float,
    val doorW: Float,
    val height: Float,
    val baseY: Float,
    val style: Int,
    val minGroundY: Float = baseY,
    val stepGroundY: Float = baseY,
)

class Tower(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val height: Float,
    val color: FloatArray,
    val baseY: Float = 0f,
    val minGroundY: Float = baseY,
)

class ShippingContainer(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val height: Float,
    val color: FloatArray,
    val baseY: Float = 0f,
    val minGroundY: Float = baseY,
)

class Tree(
    val x: Float,
    val y: Float,
    val r: Float,
    val pine: Boolean,
    val baseY: Float = 0f,
    val kind: Int = if (pine) 1 else 0,
    val lean: Float = 0f,
    val leanAng: Float = 0f,
    val heightScale: Float = 1f,
)
class Rock(val x: Float, val y: Float, val r: Float, val h: Float, val baseY: Float = 0f)
class Bush(val x: Float, val y: Float, val r: Float, val baseY: Float = 0f)
class Fence(val x: Float, val y: Float, val w: Float, val h: Float, val tall: Float, val baseY: Float = 0f)
class Mountain(val x: Float, val y: Float, val rad: Float, val h: Float, val color: FloatArray)

/**
 * Shared deterministic island elevation used by both GameEngine physics and
 * BattleGroundRenderer terrain mesh generation so hills, roads, town pads,
 * players, vehicles, huts, trees, loot, and projectiles all stay grounded.
 */
private fun terrainSmooth(edge0: Float, edge1: Float, v: Float): Float {
    val t = ((v - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

fun terrainHeight(x: Float, z: Float): Float {
    val nx = x / GameConst.MAP
    val nz = z / GameConst.MAP

    // Strong organic domain warp curves valleys, saddles, and ridgelines across the island
    val warpX = PerlinNoise.noise(nx * 2.2f + 3.7f, nz * 2.2f - 1.9f) * 0.23f
    val warpZ = PerlinNoise.noise(nx * 2.2f - 5.1f, nz * 2.2f + 4.3f) * 0.23f
    val wx = nx + warpX
    val wz = nz + warpZ

    // Multi-octave Perlin fBM rolling hills + sharper 4-octave ridged crests
    val hills = PerlinNoise.fbm(wx * 3.1f + 1.4f, wz * 3.1f + 2.8f, octaves = 5, lacunarity = 2.06f, gain = 0.50f) * 238f
    val ridges = PerlinNoise.ridged(wx * 3.9f + 11.4f, wz * 3.9f + 5.2f, octaves = 4, lacunarity = 2.15f, gain = 0.48f) * 106f

    // Sculpted drainage/erosion gullies carved along flanks via domain-warped fBM
    val gully = PerlinNoise.warpedFbm(wx * 5.2f - 6.8f, wz * 5.2f + 3.1f, octaves = 3, warpAmp = 0.48f, gain = 0.50f)
    val erosion = -kotlin.math.abs(gully) * 26f

    // Layered turbulence mounds and crisp micro-relief for close-up ground silhouette
    val mounds = PerlinNoise.noise(nx * 8.6f - 2.7f, nz * 8.6f + 6.1f) * 38f
    val turb = (PerlinNoise.turbulence(wx * 7.8f + 2.1f, wz * 7.8f - 4.5f, octaves = 3) - 0.42f) * 28f
    val detail = PerlinNoise.noise(nx * 19.0f + 4.2f, nz * 19.0f - 3.8f) * 16f

    // Gentle geological strata terracing on higher ridges while leaving meadows smooth
    val baseElev = (134f + hills + ridges + erosion + mounds + turb + detail).coerceAtLeast(4f)
    val terraceMask = terrainSmooth(175f, 305f, baseElev)
    val strataWave = kotlin.math.sin(baseElev * 0.145f) * 4.2f
    val sculpted = (baseElev + strataWave * terraceMask).coerceAtLeast(4f)

    // Gentle drop right at the outer ocean rim while keeping inland valleys above sea level
    val edgeDist = kotlin.math.min(
        kotlin.math.min(x, GameConst.MAP - x),
        kotlin.math.min(z, GameConst.MAP - z),
    )
    val edgeMask = terrainSmooth(0f, 440f, edgeDist)
    return sculpted * edgeMask
}

class Vehicle(
    val kind: VehicleKind,
    var x: Float,
    var y: Float,
    var ang: Float,
    val color: FloatArray = kind.color,
) {
    var speed: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var wheelSpin: Float = 0f
    var steerAng: Float = 0f
    var driver: Combatant? = null
    var cachedTerrainInit: Boolean = false
    var cachedTerrainX: Float = 0f
    var cachedTerrainY: Float = 0f
    var cachedTerrainAng: Float = 0f
    var cachedGroundY: Float = 0f
    var cachedSlopePitch: Float = 0f
    var cachedSlopeRoll: Float = 0f
    // Real 4-wheel spring-damper suspension state [FL, FR, RL, RR]
    val wheelComp: FloatArray = FloatArray(4)
    val wheelVel: FloatArray = FloatArray(4)
    var suspHeave: Float = 0f
    var suspHeaveVel: Float = 0f
    var suspPitch: Float = 0f
    var suspPitchVel: Float = 0f
    var suspRoll: Float = 0f
    var suspRollVel: Float = 0f
    var prevSpeed: Float = 0f
}

class Pickup(
    val x: Float,
    val y: Float,
    val z: Float,
    val type: String,
    val rare: Boolean,
    val amount: Int = defaultAmountFor(type),
) {
    companion object {
        fun defaultAmountFor(type: String): Int = when {
            type == "am" -> 45
            type.startsWith("w") -> WEAPONS[type.substring(1).toInt()].magSize
            else -> 1
        }
    }
}

class UtilityPole(
    val x: Float,
    val y: Float,
    val z: Float,
    val alongX: Boolean,
    val hasTransformer: Boolean,
)

class Combatant(
    val id: Int,
    val isPlayer: Boolean,
    val name: String,
    var x: Float,
    var y: Float,
    var ang: Float,
    var maxHp: Float,
    val bodyColor: FloatArray,
    val helmetColor: FloatArray,
    val pantsColor: FloatArray = floatArrayOf(0.20f, 0.23f, 0.22f),
    val vestColor: FloatArray = floatArrayOf(0.22f, 0.25f, 0.20f),
    val packColor: FloatArray = floatArrayOf(0.32f, 0.26f, 0.18f),
    val accentColor: FloatArray = floatArrayOf(0.88f, 0.38f, 0.14f),
    val hairColor: FloatArray = floatArrayOf(0.14f, 0.11f, 0.09f),
    val outfitStyle: Int = 0,
) {
    var py: Float = 0f
    var vy: Float = 0f
    val r: Float = 11.5f
    var pitch: Float = 0f
    var hp: Float = maxHp
    var armor: Float = 0f
    var vestTier: Int = 0
    var helmetTier: Int = 0
    var slot0: Int = if (isPlayer) 3 else 0
    var slot1: Int = if (isPlayer) 0 else -1
    var activeSlot: Int = 0
    val mag: IntArray = intArrayOf(15, 30, 6, 30, 5)
    var reserveAmmo: Int = if (isPlayer) 120 else 90
    var medkits: Int = if (isPlayer) 2 else 1
    var frags: Int = if (isPlayer) 2 else 1
    var fireCdMs: Float = 0f
    var reloadMsLeft: Float = 0f
    var dead: Boolean = false
    var kills: Int = 0
    var damageDealt: Float = 0f
    var hitFlash: Float = 0f
    var hitDir: Float = 0f
    var muzzleFlash: Float = 0f
    var minimapBlip: Float = 0f
    var stepPhase: Float = 0f
    var lastStepCycle: Int = 0
    var moveBlend: Float = 0f
    var sprintBlend: Float = 0f
    var recoilAnim: Float = 0f
    var equipAnim: Float = 0f
    var throwAnim: Float = 0f
    var deathAnim: Float = 0f
    var deathStayT: Float = 0f
    var airBlend: Float = 0f
    var landImpact: Float = 0f
    var turnRate: Float = 0f
    var prevAng: Float = ang
    var swimming: Boolean = false
    var crouch: Boolean = false
    var emoteKind: Int = 0
    var emoteTimer: Float = 0f
    var vehicle: Vehicle? = null
    var wanderX: Float = GameConst.HALF_MAP
    var wanderY: Float = GameConst.HALF_MAP
    var wanderTimer: Float = 0f
    var strafeDir: Float = 1f
    var cachedSlopeInit: Boolean = false
    var cachedSlopeX: Float = 0f
    var cachedSlopeY: Float = 0f
    var cachedSlopeAng: Float = 0f
    var cachedGroundPitch: Float = 0f
    var cachedGroundRoll: Float = 0f
    var inPlane: Boolean = false
    var parachuting: Boolean = false
    var parachuteOpen: Boolean = false
    var diving: Boolean = false
    var diveBlend: Float = 0f
    var chuteOpenBlend: Float = 0f
    var glideVx: Float = 0f
    var glideVz: Float = 0f
    var landingRollT: Float = 0f
    var landTargetX: Float = GameConst.HALF_MAP
    var landTargetY: Float = GameConst.HALF_MAP
    var dropJumpProgress: Float = 0.5f
    var dropTargetX: Float = GameConst.HALF_MAP
    var dropTargetY: Float = GameConst.HALF_MAP

    fun currentWeapon(): WeaponDef =
        WEAPONS[if (activeSlot == 1 && slot1 >= 0) slot1 else slot0]
}

class Bullet(
    var x: Float,
    var y: Float,
    var z: Float,
    val vx: Float,
    val vy: Float,
    val vz: Float,
    val damage: Float,
    val headMult: Float,
    var life: Float,
    val owner: Combatant,
    val sniper: Boolean,
    val weaponId: Int = 0,
    var prevX: Float = 0f,
    var prevY: Float = 0f,
    var prevZ: Float = z,
)

class ShellCasing(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var rotX: Float,
    var rotY: Float,
    val vRotX: Float,
    val vRotY: Float,
    var life: Float,
    val maxLife: Float,
    val kind: Int, // 0=brass, 1=red shotgun hull, 2=large sniper brass
    val groundY: Float,
)

class Grenade(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var fuse: Float,
    val owner: Combatant,
)

class Particle(
    var x: Float,
    var y: Float,
    var z: Float,
    val vx: Float,
    val vy: Float,
    var vz: Float,
    val size: Float,
    var life: Float,
    val maxLife: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val gravity: Float,
    val groundY: Float = 0f,
    val soft: Boolean = true,
    val grow: Float = 0f,
)

class SupplyDrop(
    val x: Float,
    val y: Float,
    var z: Float,
) {
    var landed: Boolean = false
    var opened: Boolean = false
    var smokeTimer: Float = 0f
}

class SolidPropCircle(
    val x: Float,
    val y: Float,
    val r: Float,
    val h: Float,
    val baseY: Float,
)

class CargoPlane {
    var active: Boolean = false
    var isDropPlane: Boolean = false
    var x: Float = 0f
    var y: Float = 0f
    var z: Float = 440f
    var ang: Float = 0f
    var dirIndex: Int = 0
    var startX: Float = 0f
    var startY: Float = 0f
    var endX: Float = 0f
    var endY: Float = 0f
    var flightDist: Float = 1f
    var flightTraveled: Float = 0f
    var dropX: Float = 0f
    var dropY: Float = 0f
    var dropped: Boolean = false
}

class ZoneState {
    var x: Float = GameConst.HALF_MAP
    var y: Float = GameConst.HALF_MAP
    var r: Float = GameConst.ZONE_RADII[0]
    var fromR: Float = GameConst.ZONE_RADII[0]
    var fromX: Float = GameConst.HALF_MAP
    var fromY: Float = GameConst.HALF_MAP
    var nextX: Float = GameConst.HALF_MAP
    var nextY: Float = GameConst.HALF_MAP
    var nextR: Float = GameConst.ZONE_RADII[1]
    var phaseIndex: Int = 0
    var timer: Float = 0f
    var shrinking: Boolean = false
}

data class FeedEntry(
    val killer: String,
    val victim: String,
    val weapon: String,
    val headshot: Boolean,
    val involvesPlayer: Boolean,
    var ttl: Float = 4.5f,
)

class DamageNumber(
    val x: Float,
    val y: Float,
    var z: Float,
    val text: String,
    val isHeadshot: Boolean,
    val isArmor: Boolean,
    var life: Float,
    val maxLife: Float,
)

data class ScreenDamageNumber(
    val xFrac: Float,
    val yFrac: Float,
    val text: String,
    val isHeadshot: Boolean,
    val isArmor: Boolean,
    val alpha: Float,
)

data class ScreenPickupLabel(
    val xFrac: Float,
    val yFrac: Float,
    val title: String,
    val countText: String,
    val isAmmo: Boolean,
    val distMeters: Int,
)

data class MinimapHouse(val x: Float, val y: Float, val w: Float, val h: Float)
data class MinimapDot(val x: Float, val y: Float, val firing: Boolean = false)

data class MatchResult(
    val won: Boolean,
    val rank: Int,
    val totalPlayers: Int,
    val isNewBest: Boolean,
    val kills: Int,
    val damage: Int,
    val timeSec: Int,
    val distanceMeters: Int,
)

enum class HitMarkerKind { NONE, NORMAL, HEADSHOT, KILL }

data class GameHudSnapshot(
    val phase: GamePhase = GamePhase.LOBBY,
    val alive: Int = GameConst.NUM_PLAYERS,
    val kills: Int = 0,
    val hp: Int = 100,
    val maxHp: Int = 100,
    val armor: Float = 0f,
    val vestTier: Int = 0,
    val helmetTier: Int = 0,
    val medkits: Int = 2,
    val frags: Int = 2,
    val reserveAmmo: Int = 120,
    val slot0Name: String = "AK-M",
    val slot0Ammo: Int = 30,
    val slot1Name: String? = "P18C",
    val slot1Ammo: Int = 15,
    val activeSlot: Int = 0,
    val reloadProgress: Float = -1f,
    val zonePhase: Int = 1,
    val zoneSecondsLeft: Int = 20,
    val zoneShrinking: Boolean = false,
    val outOfZone: Boolean = false,
    val headingDeg: Float = 0f,
    val safeZoneBearingDeg: Float = 0f,
    val inVehicle: Boolean = false,
    val canEnterVehicle: Boolean = false,
    val vehicleLabel: String = "",
    val vehicleSpeedKmh: Int = 0,
    val scoped: Boolean = false,
    val scopeLabel: String = "4X",
    val crouch: Boolean = false,
    val emoting: Boolean = false,
    val spread: Float = 0f,
    val hitMarker: HitMarkerKind = HitMarkerKind.NONE,
    val hitMarkerAlpha: Float = 0f,
    val hurtAlpha: Float = 0f,
    val hurtAngleDeg: Float = 0f,
    val dangerAlpha: Float = 0f,
    val banner: String? = null,
    val toast: String? = null,
    val feed: List<FeedEntry> = emptyList(),
    val damageNumbers: List<ScreenDamageNumber> = emptyList(),
    val pickupLabels: List<ScreenPickupLabel> = emptyList(),
    val playerX: Float = GameConst.HALF_MAP,
    val playerY: Float = GameConst.HALF_MAP,
    val playerAng: Float = 0f,
    val zoneX: Float = GameConst.HALF_MAP,
    val zoneY: Float = GameConst.HALF_MAP,
    val zoneR: Float = GameConst.ZONE_RADII[0],
    val nextZoneX: Float = GameConst.HALF_MAP,
    val nextZoneY: Float = GameConst.HALF_MAP,
    val nextZoneR: Float = GameConst.ZONE_RADII[1],
    val minimapHouses: List<MinimapHouse> = emptyList(),
    val minimapVehicles: List<MinimapDot> = emptyList(),
    val minimapDrops: List<MinimapDot> = emptyList(),
    val minimapEnemies: List<MinimapDot> = emptyList(),
    val joystickActive: Boolean = false,
    val joystickOriginX: Float = 0f,
    val joystickOriginY: Float = 0f,
    val joystickKnobX: Float = 0f,
    val joystickKnobY: Float = 0f,
    val freeCamEnabled: Boolean = false,
    val freeCamX: Float = GameConst.HALF_MAP,
    val freeCamY: Float = 220f,
    val freeCamZ: Float = GameConst.HALF_MAP,
    val freeCamAng: Float = 0f,
    val freeCamSpeedIdx: Int = 1,
    val result: MatchResult? = null,
    val showTutorial: Boolean = false,
    val inPlane: Boolean = false,
    val parachuting: Boolean = false,
    val parachuteOpen: Boolean = false,
    val isDiving: Boolean = false,
    val altitudeMeters: Int = 0,
    val descentSpeedMps: Int = 0,
    val autoChuteAltMeters: Int = 75,
    val dropMaxAltMeters: Int = 485,
    val planeActive: Boolean = false,
    val planeIsDrop: Boolean = false,
    val planeStartX: Float = 0f,
    val planeStartY: Float = 0f,
    val planeEndX: Float = 0f,
    val planeEndY: Float = 0f,
    val planeX: Float = 0f,
    val planeY: Float = 0f,
    val planeAng: Float = 0f,
)

data class LoadingState(
    val progress: Float = 0f,
    val stage: String = "Preparing battlefield...",
    val isReady: Boolean = false,
)
