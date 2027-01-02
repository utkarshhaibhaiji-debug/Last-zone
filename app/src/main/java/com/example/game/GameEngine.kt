package com.example.game

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class GameEngine(
    private val preferences: GamePreferences,
    private val soundEngine: SoundEngine,
) {
    val lock = Any()

    var config: GameConfig = preferences.loadConfig().also {
        soundEngine.applyVolumes(it.snd, it.masterVol, it.sfxVol, it.ambientVol)
    }
        private set
    var stats: LifetimeStats = preferences.loadStats()
        private set

    var phase: GamePhase = GamePhase.LOBBY
        private set
    var worldT: Float = 0f
    var matchT: Float = 0f
    var distTraveled: Float = 0f
    var alive: Int = GameConst.NUM_PLAYERS
    var airdropCd: Float = 24f
    var zoneTick: Float = 0f

    val houses = ArrayList<House>()
    val huts = ArrayList<Hut>()
    val towers = ArrayList<Tower>()
    val containers = ArrayList<ShippingContainer>()
    val trees = ArrayList<Tree>()
    val bushes = ArrayList<Bush>()
    val rocks = ArrayList<Rock>()
    val fences = ArrayList<Fence>()
    val mountains = ArrayList<Mountain>()
    val propColliders = ArrayList<SolidPropCircle>()
    val utilityPoles = ArrayList<UtilityPole>()
    val vehicles = ArrayList<Vehicle>()
    val pickups = ArrayList<Pickup>()
    val players = ArrayList<Combatant>()
    val bullets = ArrayList<Bullet>()
    val shells = ArrayList<ShellCasing>()
    val grenades = ArrayList<Grenade>()
    val particles = ArrayList<Particle>()
    val drops = ArrayList<SupplyDrop>()
    val feed = ArrayList<FeedEntry>()
    val damageNumbers = ArrayList<DamageNumber>()
    val plane = CargoPlane()
    val zone = ZoneState()
    var player: Combatant? = null

    var shake: Float = 0f
    var fovPunch: Float = 0f
    var spread: Float = 0f
    var hitT: Float = 0f
    var hitMax: Float = 0.18f
    var hitKind: HitMarkerKind = HitMarkerKind.NONE
    var hurtT: Float = 0f
    var hurtAng: Float = 0f
    var toastText: String? = null
    var toastT: Float = 0f
    var bannerText: String? = null
    var bannerT: Float = 0f
    var scoped: Boolean = false
    var crouch: Boolean = false
    var sprinting: Boolean = false
    var firing: Boolean = false
    var bagOpen: Boolean = false
        private set
    var settingsOpen: Boolean = false
        private set
    @Volatile
    var devToolsEnabled: Boolean = com.example.BuildConfig.DEBUG
    @Volatile
    var devMapOpen: Boolean = false
        private set
    @Volatile
    var freeCamEnabled: Boolean = false
        private set
    var freeCamX: Float = GameConst.HALF_MAP
    var freeCamY: Float = 220f
    var freeCamZ: Float = GameConst.HALF_MAP
    var freeCamAng: Float = 0f
    var freeCamPitch: Float = -0.18f
    var freeCamSpeedIdx: Int = 1
        private set
    private var freeCamVx: Float = 0f
    private var freeCamVy: Float = 0f
    private var freeCamVz: Float = 0f
    private var freeCamAltInput: Float = 0f
    @Volatile
    private var diveHeld: Boolean = false
    @Volatile
    var loadingState: LoadingState = LoadingState(progress = 0.04f, stage = "Loading audio & world...")
        private set

    fun updateLoadingProgress(progress: Float, stage: String, ready: Boolean = false) {
        val clamped = progress.coerceIn(0f, 1f)
        val prev = loadingState
        loadingState = LoadingState(
            progress = max(prev.progress, clamped),
            stage = stage,
            isReady = ready,
        )
    }

    var showTutorial: Boolean = !preferences.isTutorialSeen()
        private set
    var lastResult: MatchResult? = null
    private var recoilPending: Float = 0f
    private var vehicleBumpCd: Float = 0f
    private var botStepCd: Float = 0f

    // Smoothed camera state updated by renderer
    val lastVp = FloatArray(16)

    // Input state
    var moveX: Float = 0f
    var moveY: Float = 0f
    var joyActive: Boolean = false
    var joyOriginX: Float = 0f
    var joyOriginY: Float = 0f
    var joyKnobX: Float = 0f
    var joyKnobY: Float = 0f
    var keyW = false
    var keyS = false
    var keyA = false
    var keyD = false
    var keySpace = false
    var keyLeft = false
    var keyRight = false
    var keyUp = false
    var keyDown = false

    // Callbacks to notify ViewModel on immediate config/stats updates
    var onConfigChanged: ((GameConfig) -> Unit)? = null
    var onStatsChanged: ((LifetimeStats) -> Unit)? = null

    private var cachedMinimapHouses: List<MinimapHouse> = emptyList()
    private var cachedMinimapVehicles: List<MinimapDot> = emptyList()
    private var cachedMinimapDrops: List<MinimapDot> = emptyList()
    private var minimapRefreshTimer: Float = 0f

    init {
        buildWorld()
        spawnPlayers()
    }

    private fun rnd(a: Float, b: Float): Float = a + Random.nextFloat() * (b - a)
    private fun hypot3(a: Float, b: Float, c: Float): Float = sqrt(a * a + b * b + c * c)

    private fun computeMinCornerHeight(x0: Float, z0: Float, x1: Float, z1: Float): Float {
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
        m = min(m, terrainHeight(mx, mz))
        return m
    }

    private fun isRoad(x: Float, y: Float, pad: Float = 0f): Boolean {
        val hMain = 76f + pad
        val hSub = 62f + pad
        return abs(y - GameConst.ROAD_EW_Y) < hMain ||
            abs(x - GameConst.ROAD_BIKRAMGANJ_X) < hMain ||
            abs(x - GameConst.ROAD_GORARI_X) < hSub
    }

    fun surfaceAt(x: Float, y: Float, py: Float): SurfaceType {
        for (h in houses) {
            if (x > h.x + 2f && x < h.x + h.w - 2f &&
                y > h.y + 2f && y < h.y + h.h - 2f &&
                py < h.baseY + GameConst.ROOF_HEIGHT - 8f
            ) return SurfaceType.INDOORS
        }
        for (hut in huts) {
            if (x > hut.x + 2f && x < hut.x + hut.w - 2f &&
                y > hut.y + 2f && y < hut.y + hut.h - 2f &&
                py < hut.baseY + hut.height - 6f
            ) return SurfaceType.INDOORS
        }
        return if (isRoad(x, y, 2f)) SurfaceType.ROAD else SurfaceType.GRASS
    }

    private var stormWarnPlayed: Boolean = false

    fun unlockAudio() = soundEngine.unlock()

    private fun blocked(x: Float, y: Float, pad: Float): Boolean {
        for (o in houses) {
            if (x > o.x - pad && x < o.x + o.w + pad && y > o.y - pad && y < o.y + o.h + pad) return true
        }
        for (o in huts) {
            if (x > o.x - pad && x < o.x + o.w + pad && y > o.y - pad && y < o.y + o.h + pad) return true
        }
        for (o in towers) {
            if (x > o.x - pad && x < o.x + o.w + pad && y > o.y - pad && y < o.y + o.h + pad) return true
        }
        for (o in containers) {
            if (x > o.x - o.w * 0.6f - pad && x < o.x + o.w * 0.6f + pad &&
                y > o.y - o.h * 0.6f - pad && y < o.y + o.h * 0.6f + pad
            ) return true
        }
        return false
    }

    private fun rollLoot(highTier: Boolean): String {
        val r = Random.nextFloat()
        return if (highTier) {
            when {
                r < 0.22f -> "w3"
                r < 0.34f -> "w4"
                r < 0.48f -> "v3"
                r < 0.62f -> "h3"
                r < 0.76f -> "med"
                r < 0.88f -> "fr"
                else -> "am"
            }
        } else {
            when {
                r < 0.16f -> "am"
                r < 0.32f -> "med"
                r < 0.44f -> "w1"
                r < 0.54f -> "w2"
                r < 0.64f -> "w3"
                r < 0.74f -> "v1"
                r < 0.82f -> "v2"
                r < 0.90f -> "h2"
                else -> "fr"
            }
        }
    }

    private fun buildWorld() {
        houses.clear(); huts.clear(); towers.clear(); containers.clear(); trees.clear()
        bushes.clear(); rocks.clear(); fences.clear(); mountains.clear()
        vehicles.clear(); pickups.clear()
        val c = GameConst.HALF_MAP
        val map = GameConst.MAP

        for (i in 0 until 84) {
            val a = i / 84f * 6.2832f
            val r = map * 0.56f + rnd(-220f, 520f)
            val sh = rnd(0.25f, 0.37f)
            mountains.add(
                Mountain(
                    x = c + cos(a) * r,
                    y = c + sin(a) * r,
                    rad = rnd(520f, 920f),
                    h = rnd(480f, 960f),
                    color = floatArrayOf(sh * 0.96f, sh * 1.02f, sh * 1.15f),
                )
            )
        }

        val wallPal = arrayOf(
            floatArrayOf(0.76f, 0.70f, 0.60f),
            floatArrayOf(0.68f, 0.66f, 0.62f),
            floatArrayOf(0.72f, 0.58f, 0.48f),
            floatArrayOf(0.62f, 0.68f, 0.64f),
        )
        val roofPal = arrayOf(
            floatArrayOf(0.46f, 0.30f, 0.24f),
            floatArrayOf(0.32f, 0.36f, 0.40f),
            floatArrayOf(0.42f, 0.40f, 0.35f),
            floatArrayOf(0.28f, 0.34f, 0.36f),
        )
        // Expanded compound-block towns separated by wide open highway along y = 6400:
        // - Exact 44f tight flank alleys between paired houses (players fit, SUVs/Buggies cannot)
        // - Wide 195-260f main streets & cross-streets for comfortable SUV/Buggy driving
        // - Clear vehicle pull-off yards and courtyards near each town center
        // Format: [x, y, w, h, paletteIdx]
        val hSp = arrayOf(
            // === GORARI (16 houses, x: 2220..4700, y: 5350..7460) ===
            // NW block (tight 44f flank alleys + open plaza toward N-S road)
            intArrayOf(2220, 5880, 360, 330, 0), intArrayOf(2624, 5880, 360, 330, 2),
            intArrayOf(2220, 5350, 380, 330, 1), intArrayOf(2644, 5350, 340, 330, 3),
            // NE block
            intArrayOf(3760, 5880, 360, 330, 3), intArrayOf(4164, 5880, 360, 330, 0),
            intArrayOf(3760, 5350, 370, 330, 1), intArrayOf(4340, 5350, 360, 330, 2),
            // SW block
            intArrayOf(2220, 6590, 360, 330, 2), intArrayOf(2624, 6590, 360, 330, 1),
            intArrayOf(2220, 7130, 360, 330, 3), intArrayOf(2800, 7130, 380, 330, 0),
            // SE block
            intArrayOf(3760, 6590, 360, 330, 0), intArrayOf(4164, 6590, 360, 330, 2),
            intArrayOf(3760, 7130, 380, 330, 1), intArrayOf(4184, 7130, 360, 330, 3),

            // === BIKRAMGANJ (32 houses, x: 5820..10408, y: 4620..8160) ===
            // NW quadrant (9 houses)
            intArrayOf(5820, 5880, 380, 330, 1), intArrayOf(6244, 5880, 360, 330, 0),
            intArrayOf(6840, 5880, 380, 330, 3), intArrayOf(7264, 5880, 360, 330, 2),
            intArrayOf(5820, 5280, 360, 340, 2), intArrayOf(6400, 5280, 360, 340, 1),
            intArrayOf(6804, 5280, 360, 340, 0), intArrayOf(7400, 5280, 380, 340, 3),
            intArrayOf(6804, 4620, 370, 340, 1),
            // NE quadrant (8 houses)
            intArrayOf(8600, 5880, 360, 330, 2), intArrayOf(9004, 5880, 380, 330, 1),
            intArrayOf(9624, 5880, 360, 330, 0), intArrayOf(10028, 5880, 380, 330, 3),
            intArrayOf(8600, 5280, 370, 340, 3), intArrayOf(9200, 5280, 360, 340, 2),
            intArrayOf(9604, 5280, 360, 340, 1), intArrayOf(8600, 4620, 380, 340, 0),
            // SW quadrant (8 houses)
            intArrayOf(5820, 6590, 370, 330, 3), intArrayOf(6234, 6590, 360, 330, 2),
            intArrayOf(6840, 6590, 380, 330, 1), intArrayOf(7264, 6590, 360, 330, 0),
            intArrayOf(6040, 7180, 370, 340, 0), intArrayOf(6454, 7180, 360, 340, 3),
            intArrayOf(7220, 7180, 380, 340, 2), intArrayOf(7220, 7820, 380, 340, 1),
            // SE quadrant (7 houses)
            intArrayOf(8600, 6590, 370, 330, 0), intArrayOf(9014, 6590, 370, 330, 3),
            intArrayOf(9624, 6590, 380, 330, 2), intArrayOf(10048, 6590, 360, 330, 1),
            intArrayOf(8600, 7180, 360, 340, 1), intArrayOf(9004, 7180, 360, 340, 0),
            intArrayOf(8600, 7820, 380, 340, 3),
        )
        for ((i, s) in hSp.withIndex()) {
            val hx = s[0].toFloat()
            val hy = s[1].toFloat()
            val hw = s[2].toFloat()
            val hh = s[3].toFloat()
            val pal = s[4]
            val baseY = terrainHeight(hx + hw * 0.5f, hy)
            val minGroundY = computeMinCornerHeight(hx, hy, hx + hw, hy + hh)
            val stepGroundY = terrainHeight(hx + hw * 0.5f, hy - 22f)
            houses.add(
                House(
                    x = hx, y = hy, w = hw, h = hh, wallT = 16f, doorW = GameConst.DOOR_WIDTH,
                    stairX = hx + hw - 44f, stairY1 = hy + 56f, stairY2 = hy + hh - 56f, landingLen = 46f,
                    pillars = listOf(
                        Pillar(hx + hw * 0.24f, hy + hh * 0.34f, 28f, 28f),
                        Pillar(hx + hw * 0.50f, hy + hh * 0.64f, 30f, 26f),
                    ),
                    wallColor = wallPal[pal], roofColor = roofPal[pal],
                    baseY = baseY,
                    minGroundY = minGroundY,
                    stepGroundY = stepGroundY,
                )
            )
            pickups.add(Pickup(hx + hw * 0.34f, hy + hh * 0.42f, baseY + 4f, rollLoot(false), false))
            pickups.add(Pickup(hx + hw * 0.38f, hy + hh * 0.50f, baseY + GameConst.FLOOR_HEIGHT + 4f, rollLoot(true), true))
            pickups.add(
                Pickup(
                    hx + hw * 0.46f, hy + hh * 0.46f, baseY + GameConst.ROOF_HEIGHT + 4f,
                    if (i % 3 == 0) "w4" else rollLoot(true), true,
                )
            )
        }

        // 12 small weathered rural huts scattered on hillsides, outer dirt edges & meadows outside towns
        // Format: [x, y, w, h, style]
        val hutSp = arrayOf(
            intArrayOf(1520, 5120, 146, 130, 0), // Far NW coastal hillside
            intArrayOf(2420, 3860, 152, 136, 1), // North of Gorari meadow
            intArrayOf(4420, 3680, 142, 128, 2), // NE ridge above Gorari
            intArrayOf(5280, 4420, 156, 138, 1), // Mid-map valley pass
            intArrayOf(6480, 2720, 148, 132, 0), // High northern hills
            intArrayOf(9320, 2840, 158, 140, 2), // NE hillside camp
            intArrayOf(11280, 4960, 144, 128, 1), // Far eastern ridge
            intArrayOf(11420, 7680, 152, 136, 0), // SE meadow
            intArrayOf(9240, 9620, 148, 134, 2), // South ridge below Bikramganj
            intArrayOf(6180, 9480, 156, 138, 1), // SW outer valley
            intArrayOf(4620, 8680, 146, 132, 0), // Mid-south hillside overlooking Gorari
            intArrayOf(1880, 8140, 154, 136, 2), // Far SW outer edge
        )
        for ((hi, hs) in hutSp.withIndex()) {
            val hx = hs[0].toFloat()
            val hy = hs[1].toFloat()
            val hw = hs[2].toFloat()
            val hh = hs[3].toFloat()
            val baseY = terrainHeight(hx + hw * 0.5f, hy)
            val minGroundY = computeMinCornerHeight(hx, hy, hx + hw, hy + hh)
            val stepGroundY = terrainHeight(hx + hw * 0.5f, hy - 11f)
            huts.add(
                Hut(
                    x = hx, y = hy, w = hw, h = hh,
                    wallT = 10f, doorW = GameConst.DOOR_WIDTH, height = GameConst.FLOOR_HEIGHT,
                    baseY = baseY, style = hs[4],
                    minGroundY = minGroundY,
                    stepGroundY = stepGroundY,
                )
            )
            val insideLoot = rollLoot(hi % 4 == 0)
            pickups.add(
                Pickup(
                    hx + hw * 0.5f, hy + hh * 0.56f, baseY + 6f, insideLoot,
                    insideLoot == "w3" || insideLoot == "w4" || insideLoot == "v3" || insideLoot == "h3",
                )
            )
            if (hi % 3 != 2) {
                val ox = hx + hw * 0.5f + rnd(-22f, 22f)
                val oy = hy - 38f
                val extLoot = if (hi % 2 == 0) "am" else "med"
                pickups.add(Pickup(ox, oy, terrainHeight(ox, oy) + 4f, extLoot, false))
            }
        }

        cachedMinimapHouses = houses.map { MinimapHouse(it.x, it.y, it.w, it.h) } +
            huts.map { MinimapHouse(it.x, it.y, it.w, it.h) }

        val tSp = arrayOf(
            // Gorari lookout towers
            intArrayOf(3160, 5020), intArrayOf(4680, 7080),
            // Bikramganj city watchtowers (placed cleanly in open courtyards/corners)
            intArrayOf(7860, 5600), intArrayOf(8340, 6960), intArrayOf(5640, 4760),
            intArrayOf(10260, 4780), intArrayOf(6680, 8180), intArrayOf(9660, 7820),
            // Outer countryside towers
            intArrayOf(1650, 6220), intArrayOf(11340, 6220),
        )
        for (s in tSp) {
            val sh = rnd(0.34f, 0.46f)
            val tw = rnd(110f, 145f)
            val th = rnd(110f, 145f)
            val tx = s[0].toFloat()
            val ty = s[1].toFloat()
            towers.add(
                Tower(
                    x = tx, y = ty,
                    w = tw, h = th, height = rnd(185f, 300f),
                    color = floatArrayOf(sh * 0.94f, sh, sh * 1.08f),
                    baseY = terrainHeight(tx + tw * 0.5f, ty + th * 0.5f),
                    minGroundY = computeMinCornerHeight(tx, ty, tx + tw, ty + th),
                )
            )
        }

        val cCols = arrayOf(
            floatArrayOf(0.76f, 0.22f, 0.20f),
            floatArrayOf(0.18f, 0.42f, 0.68f),
            floatArrayOf(0.28f, 0.44f, 0.28f),
            floatArrayOf(0.86f, 0.58f, 0.14f),
        )
        for (i in 0 until 64) {
            val cx = rnd(700f, map - 700f)
            val cy = rnd(700f, map - 700f)
            if (isRoad(cx, cy, 95f) || blocked(cx, cy, 70f)) continue
            val horiz = Random.nextFloat() < 0.5f
            val cw = if (horiz) 128f else 52f
            val ch = if (horiz) 52f else 128f
            containers.add(
                ShippingContainer(
                    cx, cy, cw, ch,
                    if (i % 5 == 0) 84f else 46f,
                    cCols[i % 4],
                    baseY = terrainHeight(cx, cy),
                    minGroundY = computeMinCornerHeight(cx - cw * 0.5f, cy - ch * 0.5f, cx + cw * 0.5f, cy + ch * 0.5f),
                )
            )
        }

        for (i in 0 until 92) {
            val fx = rnd(600f, map - 600f)
            val fy = rnd(600f, map - 600f)
            if (isRoad(fx, fy, 70f) || blocked(fx, fy, 50f)) continue
            val fw = if (i % 2 == 1) 16f else 150f
            val fh = if (i % 2 == 1) 150f else 16f
            fences.add(Fence(fx, fy, fw, fh, 30f, terrainHeight(fx + fw * 0.5f, fy + fh * 0.5f)))
        }

        val koraColors = arrayOf(
            floatArrayOf(0.92f, 0.93f, 0.94f), // Superior White
            floatArrayOf(0.70f, 0.74f, 0.78f), // Silky Silver
            floatArrayOf(0.84f, 0.16f, 0.18f), // Solid Fire Red
            floatArrayOf(0.14f, 0.42f, 0.72f), // Cerulean Blue
            floatArrayOf(0.92f, 0.76f, 0.14f), // Classic Yellow
        )
        val muleColors = arrayOf(
            floatArrayOf(0.16f, 0.44f, 0.24f), // Heavy Duty Green
            floatArrayOf(0.46f, 0.12f, 0.18f), // Mineral Maroon
            floatArrayOf(0.86f, 0.18f, 0.16f), // Bright Red
            floatArrayOf(0.16f, 0.34f, 0.56f), // Coral Blue
            floatArrayOf(0.16f, 0.17f, 0.19f), // Steel Black
        )
        val buggyColors = arrayOf(
            floatArrayOf(0.95f, 0.62f, 0.14f), // Desert Amber
            floatArrayOf(0.90f, 0.78f, 0.18f), // Rally Yellow
            floatArrayOf(0.38f, 0.44f, 0.28f), // Tactical Olive
            floatArrayOf(0.76f, 0.66f, 0.46f), // Sand Tan
        )
        fun addV(x: Float, y: Float, kind: VehicleKind) {
            val palette = when (kind) {
                VehicleKind.KORA -> koraColors
                VehicleKind.MULE -> muleColors
                VehicleKind.BUGGY -> buggyColors
            }
            val col = palette[vehicles.size % palette.size]
            vehicles.add(Vehicle(kind, x, y, rnd(0f, 6.2832f), col))
        }
        // Showcase vehicles right along the highway between Gorari & Bikramganj
        addV(5320f, 6340f, VehicleKind.KORA)
        addV(5080f, 6460f, VehicleKind.MULE)
        addV(5440f, 6470f, VehicleKind.BUGGY)
        // Gorari vehicles (roundabout & central pull-off courtyards)
        addV(3480f, 6280f, VehicleKind.MULE)
        addV(3620f, 6500f, VehicleKind.KORA)
        addV(3180f, 5800f, VehicleKind.BUGGY)
        addV(4260f, 5740f, VehicleKind.KORA)
        // Bikramganj vehicles (highway, central pull-off yards & wide avenues)
        addV(7940f, 6350f, VehicleKind.KORA)
        addV(8420f, 6450f, VehicleKind.MULE)
        addV(7840f, 6000f, VehicleKind.BUGGY)
        addV(8440f, 5940f, VehicleKind.KORA)
        addV(9490f, 6350f, VehicleKind.MULE)
        addV(6710f, 6460f, VehicleKind.BUGGY)
        addV(7800f, 7250f, VehicleKind.KORA)
        addV(9580f, 7260f, VehicleKind.BUGGY)
        val kinds = VehicleKind.entries
        for (i in 0 until 44) {
            val vx = rnd(800f, map - 800f)
            val vy = rnd(800f, map - 800f)
            if (!blocked(vx, vy, 75f)) addV(vx, vy, kinds[i % kinds.size])
        }

        for (i in 0 until 540) {
            val tx = rnd(320f, map - 320f)
            val ty = rnd(320f, map - 320f)
            if (!isRoad(tx, ty, 38f) && !blocked(tx, ty, 52f)) {
                val roll = Random.nextFloat()
                val kind = when {
                    roll < 0.44f -> 1 // tall pine
                    roll < 0.76f -> 0 // broadleaf oak
                    roll < 0.90f -> 3 // warm olive/birch tree
                    else -> 2 // dead weathered tree
                }
                val baseR = when (kind) {
                    1 -> rnd(16f, 29f)
                    2 -> rnd(17f, 27f)
                    else -> rnd(19f, 36f)
                }
                val hScale = when (kind) {
                    1 -> rnd(1.05f, 1.48f)
                    2 -> rnd(0.92f, 1.25f)
                    else -> rnd(0.88f, 1.22f)
                }
                trees.add(
                    Tree(
                        x = tx,
                        y = ty,
                        r = baseR,
                        pine = kind == 1,
                        baseY = terrainHeight(tx, ty),
                        kind = kind,
                        lean = rnd(0.05f, 0.22f),
                        leanAng = rnd(0f, 6.2832f),
                        heightScale = hScale,
                    )
                )
            }
        }
        for (i in 0 until 125) {
            val rx = rnd(400f, map - 400f)
            val ry = rnd(400f, map - 400f)
            if (!isRoad(rx, ry, 55f) && !blocked(rx, ry, 50f)) {
                rocks.add(Rock(rx, ry, rnd(20f, 44f), rnd(18f, 46f), terrainHeight(rx, ry)))
            }
        }
        for (i in 0 until 420) {
            val bx = rnd(260f, map - 260f)
            val by = rnd(260f, map - 260f)
            if (!isRoad(bx, by, 24f) && !blocked(bx, by, 26f)) {
                bushes.add(Bush(bx, by, rnd(10f, 22f), terrainHeight(bx, by)))
            }
        }
        for (i in 0 until 280) {
            val lx = rnd(520f, map - 520f)
            val ly = rnd(520f, map - 520f)
            if (!blocked(lx, ly, 16f)) {
                val lt = rollLoot(false)
                pickups.add(
                    Pickup(
                        lx, ly, terrainHeight(lx, ly) + 4f, lt,
                        lt == "w3" || lt == "w4" || lt == "v2" || lt == "v3",
                    )
                )
            }
        }
        pickups.add(Pickup(5240f, 6290f, terrainHeight(5240f, 6290f) + 4f, "w3", true))
        pickups.add(Pickup(5180f, 6460f, terrainHeight(5180f, 6460f) + 4f, "v2", true))
        pickups.add(Pickup(5290f, 6440f, terrainHeight(5290f, 6440f) + 4f, "med", false))
    }

    private fun spawnPlayers() {
        players.clear()
        val diff = config.diff
        val botOutfits = arrayOf(
            // body, helmet, pants, vest, pack, accent, hair
            arrayOf(floatArrayOf(0.58f, 0.24f, 0.20f), floatArrayOf(0.28f, 0.14f, 0.12f), floatArrayOf(0.18f, 0.17f, 0.17f), floatArrayOf(0.22f, 0.18f, 0.16f), floatArrayOf(0.32f, 0.22f, 0.16f), floatArrayOf(0.86f, 0.30f, 0.18f), floatArrayOf(0.14f, 0.10f, 0.08f)),
            arrayOf(floatArrayOf(0.26f, 0.36f, 0.48f), floatArrayOf(0.18f, 0.26f, 0.38f), floatArrayOf(0.16f, 0.20f, 0.26f), floatArrayOf(0.20f, 0.24f, 0.30f), floatArrayOf(0.24f, 0.28f, 0.34f), floatArrayOf(0.34f, 0.72f, 0.90f), floatArrayOf(0.22f, 0.16f, 0.10f)),
            arrayOf(floatArrayOf(0.38f, 0.44f, 0.28f), floatArrayOf(0.28f, 0.34f, 0.20f), floatArrayOf(0.22f, 0.24f, 0.18f), floatArrayOf(0.26f, 0.29f, 0.20f), floatArrayOf(0.30f, 0.28f, 0.19f), floatArrayOf(0.76f, 0.68f, 0.26f), floatArrayOf(0.10f, 0.09f, 0.08f)),
            arrayOf(floatArrayOf(0.62f, 0.48f, 0.32f), floatArrayOf(0.46f, 0.36f, 0.24f), floatArrayOf(0.34f, 0.28f, 0.20f), floatArrayOf(0.42f, 0.34f, 0.22f), floatArrayOf(0.36f, 0.28f, 0.18f), floatArrayOf(0.88f, 0.52f, 0.18f), floatArrayOf(0.28f, 0.19f, 0.11f)),
            arrayOf(floatArrayOf(0.38f, 0.26f, 0.48f), floatArrayOf(0.26f, 0.18f, 0.34f), floatArrayOf(0.17f, 0.16f, 0.22f), floatArrayOf(0.22f, 0.18f, 0.26f), floatArrayOf(0.26f, 0.22f, 0.30f), floatArrayOf(0.78f, 0.42f, 0.88f), floatArrayOf(0.15f, 0.12f, 0.11f)),
            arrayOf(floatArrayOf(0.20f, 0.44f, 0.38f), floatArrayOf(0.14f, 0.30f, 0.26f), floatArrayOf(0.15f, 0.22f, 0.20f), floatArrayOf(0.18f, 0.27f, 0.24f), floatArrayOf(0.22f, 0.28f, 0.24f), floatArrayOf(0.28f, 0.86f, 0.64f), floatArrayOf(0.18f, 0.14f, 0.10f)),
            arrayOf(floatArrayOf(0.46f, 0.48f, 0.50f), floatArrayOf(0.64f, 0.66f, 0.68f), floatArrayOf(0.22f, 0.24f, 0.26f), floatArrayOf(0.28f, 0.30f, 0.32f), floatArrayOf(0.30f, 0.32f, 0.34f), floatArrayOf(0.92f, 0.78f, 0.24f), floatArrayOf(0.32f, 0.26f, 0.18f)),
            arrayOf(floatArrayOf(0.54f, 0.30f, 0.16f), floatArrayOf(0.34f, 0.20f, 0.12f), floatArrayOf(0.24f, 0.19f, 0.14f), floatArrayOf(0.28f, 0.22f, 0.16f), floatArrayOf(0.34f, 0.24f, 0.16f), floatArrayOf(0.94f, 0.44f, 0.20f), floatArrayOf(0.12f, 0.08f, 0.06f)),
            arrayOf(floatArrayOf(0.24f, 0.26f, 0.30f), floatArrayOf(0.52f, 0.20f, 0.22f), floatArrayOf(0.14f, 0.15f, 0.18f), floatArrayOf(0.18f, 0.19f, 0.22f), floatArrayOf(0.22f, 0.20f, 0.20f), floatArrayOf(0.88f, 0.26f, 0.30f), floatArrayOf(0.16f, 0.13f, 0.11f)),
            arrayOf(floatArrayOf(0.48f, 0.50f, 0.36f), floatArrayOf(0.30f, 0.34f, 0.22f), floatArrayOf(0.26f, 0.26f, 0.19f), floatArrayOf(0.30f, 0.32f, 0.22f), floatArrayOf(0.38f, 0.34f, 0.24f), floatArrayOf(0.48f, 0.80f, 0.34f), floatArrayOf(0.25f, 0.18f, 0.11f)),
        )
        for (i in 0 until GameConst.NUM_PLAYERS) {
            val isP = i == 0
            val town = when {
                isP -> null
                i % 3 == 0 -> GameConst.TOWN_GORARI
                else -> GameConst.TOWN_BIKRAMGANJ
            }
            val px = if (isP) 5200f else (town!!.centerX + rnd(-town.halfW * 0.85f, town.halfW * 0.85f))
            val py = if (isP) 6380f else (town!!.centerY + rnd(-town.halfH * 0.85f, town.halfH * 0.85f))
            val hp = if (isP) 100f else (100f * diff.hpMult).roundToInt().toFloat()
            val o = botOutfits[i % botOutfits.size]
            val pl = Combatant(
                id = i,
                isPlayer = isP,
                name = if (isP) config.name.ifBlank { "GHOST_01" } else GameConst.BOT_NAMES[(i - 1) % GameConst.BOT_NAMES.size],
                x = px,
                y = py,
                ang = if (isP) 0f else rnd(0f, 6.2832f),
                maxHp = hp,
                bodyColor = if (isP) floatArrayOf(0.20f, 0.46f, 0.62f) else o[0],
                helmetColor = if (isP) floatArrayOf(0.95f, 0.72f, 0.16f) else o[1],
                pantsColor = if (isP) floatArrayOf(0.18f, 0.21f, 0.24f) else o[2],
                vestColor = if (isP) floatArrayOf(0.28f, 0.34f, 0.22f) else o[3],
                packColor = if (isP) floatArrayOf(0.56f, 0.42f, 0.24f) else o[4],
                accentColor = if (isP) floatArrayOf(0.92f, 0.38f, 0.12f) else o[5],
                hairColor = if (isP) floatArrayOf(0.16f, 0.11f, 0.08f) else o[6],
                outfitStyle = if (isP) 0 else (i % 4),
            )
            if (isP) {
                pl.armor = 25f
                pl.vestTier = 1
            }
            pl.py = terrainHeight(pl.x, pl.y)
            resolve(pl)
            pl.py = floorAt(pl.x, pl.y, terrainHeight(pl.x, pl.y) + 8f)
            players.add(pl)
        }
        player = players.firstOrNull()
        alive = GameConst.NUM_PLAYERS
    }

    private fun launchPlane8Way(isDropPlane: Boolean) {
        val dirIdx = Random.nextInt(8)
        val ang = dirIdx * 0.7853982f // Exact 8 compass directions (45° steps)
        val ca = cos(ang)
        val sa = sin(ang)
        val cx: Float
        val cy: Float
        val halfDist: Float
        if (isDropPlane) {
            cx = GameConst.HALF_MAP
            cy = GameConst.HALF_MAP
            halfDist = GameConst.HALF_MAP * 0.92f
            plane.z = 1680f
            plane.dropX = cx
            plane.dropY = cy
            plane.dropped = true
        } else {
            cx = (zone.x + rnd(-0.35f, 0.35f) * zone.r).coerceIn(450f, GameConst.MAP - 450f)
            cy = (zone.y + rnd(-0.35f, 0.35f) * zone.r).coerceIn(450f, GameConst.MAP - 450f)
            halfDist = 3400f
            plane.z = 480f
            plane.dropX = cx
            plane.dropY = cy
            plane.dropped = false
        }
        plane.isDropPlane = isDropPlane
        plane.dirIndex = dirIdx
        plane.ang = ang
        val pad = if (isDropPlane) 680f else 120f
        plane.startX = (cx - ca * halfDist).coerceIn(pad, GameConst.MAP - pad)
        plane.startY = (cy - sa * halfDist).coerceIn(pad, GameConst.MAP - pad)
        plane.endX = (cx + ca * halfDist).coerceIn(pad, GameConst.MAP - pad)
        plane.endY = (cy + sa * halfDist).coerceIn(pad, GameConst.MAP - pad)
        plane.x = plane.startX
        plane.y = plane.startY
        plane.flightDist = max(1f, hypot(plane.endX - plane.startX, plane.endY - plane.startY))
        plane.flightTraveled = 0f
        plane.active = true
    }

    private fun ejectCombatantFromPlane(q: Combatant) {
        if (!q.inPlane || q.dead) return
        q.inPlane = false
        q.parachuting = true
        q.parachuteOpen = false
        q.diving = false
        q.diveBlend = 0f
        q.chuteOpenBlend = 0f
        q.landingRollT = 0f
        q.x = (plane.x + rnd(-10f, 10f)).coerceIn(480f, GameConst.MAP - 480f)
        q.y = (plane.y + rnd(-10f, 10f)).coerceIn(480f, GameConst.MAP - 480f)
        q.py = plane.z - 26f
        q.vy = -28f
        q.glideVx = cos(plane.ang) * 140f
        q.glideVz = sin(plane.ang) * 140f
        q.landTargetX = q.x
        q.landTargetY = q.y
        q.crouch = false
        q.emoteTimer = 0f
        if (q.isPlayer) {
            crouch = false
            scoped = false
            firing = false
            diveHeld = false
            soundEngine.playTone(260f, 140f, 0.14f, 0.10f)
            showToast("SKYDIVE · STEER OR HOLD DIVE")
        }
    }

    fun ejectFromPlane() = synchronized(lock) {
        player?.let { ejectCombatantFromPlane(it) }
    }

    fun startMatch() = synchronized(lock) {
        soundEngine.ensurePreloaded()
        buildWorld()
        spawnPlayers()
        bullets.clear(); shells.clear(); grenades.clear(); particles.clear(); drops.clear()
        feed.clear(); damageNumbers.clear()
        scoped = false; crouch = false; sprinting = false; firing = false
        bagOpen = false; settingsOpen = false; devMapOpen = false
        freeCamEnabled = false; freeCamAltInput = 0f; diveHeld = false
        freeCamVx = 0f; freeCamVy = 0f; freeCamVz = 0f
        moveX = 0f; moveY = 0f; joyActive = false
        lastResult = null
        zone.x = GameConst.HALF_MAP
        zone.y = GameConst.HALF_MAP
        zone.r = GameConst.ZONE_RADII[0]
        zone.fromR = GameConst.ZONE_RADII[0]
        zone.fromX = zone.x
        zone.fromY = zone.y
        // Bias first safe circle toward either Bikramganj or Gorari
        val targetTown = if (Random.nextFloat() < 0.65f) GameConst.TOWN_BIKRAMGANJ else GameConst.TOWN_GORARI
        zone.nextX = targetTown.centerX + rnd(-750f, 750f)
        zone.nextY = targetTown.centerY + rnd(-750f, 750f)
        zone.nextR = GameConst.ZONE_RADII[1]
        zone.phaseIndex = 0
        zone.timer = 0f
        zone.shrinking = false
        zoneTick = 0f; airdropCd = 42f; matchT = 0f; distTraveled = 0f
        shake = 0f; fovPunch = 0f; recoilPending = 0f; vehicleBumpCd = 0f; botStepCd = 0f
        spread = 0f; hitT = 0f; hurtT = 0f
        hitKind = HitMarkerKind.NONE

        launchPlane8Way(isDropPlane = true)
        for (i in players.indices) {
            val q = players[i]
            q.inPlane = true
            q.parachuting = false
            q.parachuteOpen = false
            q.diving = false
            q.diveBlend = 0f
            q.x = plane.x
            q.y = plane.y
            q.py = plane.z - 22f
            q.vy = 0f
            if (q.isPlayer) {
                q.ang = plane.ang
                q.pitch = -0.44f
            } else {
                val town = if (i % 3 == 0) GameConst.TOWN_GORARI else GameConst.TOWN_BIKRAMGANJ
                q.dropJumpProgress = rnd(0.14f, 0.84f)
                q.dropTargetX = (town.centerX + rnd(-town.halfW * 1.15f, town.halfW * 1.15f)).coerceIn(320f, GameConst.MAP - 320f)
                q.dropTargetY = (town.centerY + rnd(-town.halfH * 1.15f, town.halfH * 1.15f)).coerceIn(320f, GameConst.MAP - 320f)
            }
        }
        phase = GamePhase.PLAY
        showBanner("TAP JUMP TO LAND")
    }

    fun goLobby() = synchronized(lock) {
        phase = GamePhase.LOBBY
        firing = false; scoped = false; bagOpen = false; settingsOpen = false
        devMapOpen = false; freeCamEnabled = false; freeCamAltInput = 0f; diveHeld = false
        freeCamVx = 0f; freeCamVy = 0f; freeCamVz = 0f
        moveX = 0f; moveY = 0f; joyActive = false
        damageNumbers.clear()
        bannerText = null; toastText = null
    }

    fun pauseMatch() = synchronized(lock) {
        if (phase == GamePhase.PLAY) {
            phase = GamePhase.PAUSE
            firing = false
            diveHeld = false
            moveX = 0f; moveY = 0f; joyActive = false
        }
    }

    fun resumeMatch() = synchronized(lock) {
        if (phase == GamePhase.PAUSE) {
            phase = GamePhase.PLAY
        }
    }

    fun setDifficulty(diff: Difficulty) {
        val next = synchronized(lock) {
            config = config.copy(diff = diff)
            preferences.saveConfig(config)
            config
        }
        onConfigChanged?.invoke(next)
    }

    fun toggleFpp() {
        val next = synchronized(lock) {
            config = config.copy(fpp = !config.fpp)
            preferences.saveConfig(config)
            if (phase == GamePhase.PLAY) showToast(if (config.fpp) "FPP" else "TPP")
            config
        }
        onConfigChanged?.invoke(next)
    }

    fun applyConfig(newCfg: GameConfig) {
        val clean = newCfg.copy(
            name = newCfg.name.trim().take(14).ifEmpty { "GHOST_01" },
            sens = newCfg.sens.coerceIn(0.5f, 1.8f),
            hudScale = newCfg.hudScale.coerceIn(0.85f, 1.2f),
            hudLayout = newCfg.hudLayout.clamped(),
        )
        synchronized(lock) {
            config = clean
            soundEngine.applyVolumes(clean.snd, clean.masterVol, clean.sfxVol, clean.ambientVol)
            preferences.saveConfig(clean)
            settingsOpen = false
        }
        onConfigChanged?.invoke(clean)
    }

    @Volatile var hudEditorOpen: Boolean = false
        private set

    fun setHudEditorOpen(open: Boolean) = synchronized(lock) {
        hudEditorOpen = open
        if (open) firing = false
    }

    fun setSettingsOpen(open: Boolean) = synchronized(lock) {
        settingsOpen = open
        if (open) firing = false
    }

    fun setBagOpen(open: Boolean) = synchronized(lock) {
        bagOpen = open
        if (open) firing = false
    }

    fun setDevMapOpen(open: Boolean) = synchronized(lock) {
        if (open && !devToolsEnabled) {
            devMapOpen = false
            return@synchronized
        }
        devMapOpen = open
        if (open) {
            firing = false
            diveHeld = false
            freeCamAltInput = 0f
            joyActive = false
            moveX = 0f
            moveY = 0f
        }
    }

    private fun freeCamSpeedMul(): Float = when (freeCamSpeedIdx) {
        0 -> 1f
        1 -> 3f
        else -> 8f
    }

    private fun freeCamSpeedLabel(): String = when (freeCamSpeedIdx) {
        0 -> "1X"
        1 -> "3X"
        else -> "8X"
    }

    fun toggleFreeCam() = synchronized(lock) {
        if (!devToolsEnabled) {
            freeCamEnabled = false
            return@synchronized
        }
        if (phase != GamePhase.PLAY && phase != GamePhase.PAUSE) return@synchronized
        freeCamEnabled = !freeCamEnabled
        firing = false
        scoped = false
        diveHeld = false
        freeCamAltInput = 0f
        freeCamVx = 0f
        freeCamVy = 0f
        freeCamVz = 0f
        if (freeCamEnabled) {
            val p = player
            if (p != null) {
                freeCamAng = p.ang
                freeCamPitch = p.pitch.coerceIn(-1.42f, 1.42f)
                freeCamX = (p.x - cos(p.ang) * 110f).coerceIn(0f, GameConst.MAP)
                freeCamZ = (p.y - sin(p.ang) * 110f).coerceIn(0f, GameConst.MAP)
                freeCamY = max(p.py + 82f, terrainHeight(freeCamX, freeCamZ) + 28f)
            }
            showToast("FREE-CAM ON · ${freeCamSpeedLabel()}")
        } else {
            showToast("FREE-CAM OFF")
        }
    }

    fun cycleFreeCamSpeed() = synchronized(lock) {
        if (!devToolsEnabled) return@synchronized
        freeCamSpeedIdx = (freeCamSpeedIdx + 1) % 3
        showToast("CAM SPEED · ${freeCamSpeedLabel()}")
    }

    fun setFreeCamAltitudeInput(dir: Float) = synchronized(lock) {
        freeCamAltInput = dir.coerceIn(-1f, 1f)
    }

    fun teleportTo(
        x: Float,
        z: Float,
        alt: Float? = null,
        movePlayer: Boolean = true,
        flyCamHere: Boolean = false,
    ) = synchronized(lock) {
        if (!devToolsEnabled) return@synchronized
        val cx = x.coerceIn(24f, GameConst.MAP - 24f)
        val cz = z.coerceIn(24f, GameConst.MAP - 24f)
        val groundY = terrainHeight(cx, cz)
        val p = player

        if (movePlayer && p != null && !p.dead) {
            val currentV = p.vehicle
            if (currentV != null) {
                currentV.driver = null
                currentV.speed = 0f; currentV.vx = 0f; currentV.vy = 0f
                p.vehicle = null
            }
            p.x = cx
            p.y = cz
            p.vy = 0f
            p.emoteTimer = 0f
            if (alt != null) {
                val targetY = max(groundY, alt.coerceIn(groundY, 3600f))
                p.py = targetY
                if (targetY <= groundY + 12f) resolve(p)
            } else {
                p.py = floorAt(cx, cz, groundY + 8f)
                resolve(p)
                p.py = floorAt(p.x, p.y, p.py + 6f)
            }
        }

        if (flyCamHere) {
            freeCamEnabled = true
            firing = false
            scoped = false
        }

        if (freeCamEnabled || flyCamHere) {
            freeCamX = cx
            freeCamZ = cz
            val camAlt = if (alt != null) {
                max(groundY + 6f, alt.coerceIn(6f, 3800f))
            } else {
                max(groundY + 115f, (p?.py ?: groundY) + 115f)
            }
            freeCamY = camAlt
            if (flyCamHere && alt == null) {
                freeCamPitch = -0.35f
            }
            freeCamVx = 0f
            freeCamVy = 0f
            freeCamVz = 0f
        }

        devMapOpen = false
        val targetTag = if (flyCamHere) "CAM" else "TP"
        showToast("$targetTag · ${cx.roundToInt()}, ${cz.roundToInt()}")
    }

    fun dropPlayerAtCam() = synchronized(lock) {
        if (!devToolsEnabled) return@synchronized
        val p = player ?: return@synchronized
        val cx = freeCamX.coerceIn(24f, GameConst.MAP - 24f)
        val cz = freeCamZ.coerceIn(24f, GameConst.MAP - 24f)
        val groundY = terrainHeight(cx, cz)
        val currentV = p.vehicle
        if (currentV != null) {
            currentV.driver = null
            currentV.speed = 0f; currentV.vx = 0f; currentV.vy = 0f
            p.vehicle = null
        }
        p.x = cx
        p.y = cz
        p.ang = freeCamAng
        p.pitch = freeCamPitch.coerceIn(-0.78f, 0.68f)
        p.vy = 0f
        p.emoteTimer = 0f
        val snapY = if (freeCamY - groundY > 180f) {
            floorAt(cx, cz, groundY + 12f)
        } else {
            max(groundY, floorAt(cx, cz, freeCamY))
        }
        p.py = snapY
        if (snapY <= groundY + 12f) {
            resolve(p)
            p.py = floorAt(p.x, p.y, p.py + 6f)
        }
        freeCamEnabled = false
        freeCamAltInput = 0f
        freeCamVx = 0f; freeCamVy = 0f; freeCamVz = 0f
        showToast("DROPPED · ${cx.roundToInt()}, ${cz.roundToInt()}")
    }

    fun dismissTutorial() = synchronized(lock) {
        showTutorial = false
        preferences.setTutorialSeen(true)
    }

    fun useMedkit() = synchronized(lock) {
        val p = player ?: return@synchronized
        if (p.dead) return@synchronized
        if (p.medkits > 0 && p.hp < p.maxHp) {
            p.medkits--
            p.hp = min(p.maxHp, p.hp + 45f)
            soundEngine.playTone(523f, 900f, 0.22f, 0.12f)
            showToast("MEDKIT +45 HP")
        } else if (p.medkits <= 0) {
            showToast("NO MEDKITS")
        } else {
            showToast("HP FULL")
        }
    }

    fun throwFrag() = synchronized(lock) {
        val p = player ?: return@synchronized
        if (p.dead || p.vehicle != null || p.inPlane || p.parachuting || p.frags <= 0) return@synchronized
        p.frags--
        val pitch = (p.pitch + 0.34f).coerceIn(0.18f, 0.85f)
        grenades.add(
            Grenade(
                x = p.x + cos(p.ang) * 18f,
                y = p.y + sin(p.ang) * 18f,
                z = p.py + 28f,
                vx = cos(p.ang) * cos(pitch) * 410f,
                vy = sin(p.ang) * cos(pitch) * 410f,
                vz = sin(pitch) * 410f,
                fuse = 2.1f,
                owner = p,
            )
        )
        p.emoteTimer = 0f
        p.equipAnim = 0.78f
        p.throwAnim = 1.0f
        showToast("FRAG OUT!")
    }

    fun toggleVehicle() = synchronized(lock) {
        val p = player ?: return@synchronized
        if (p.dead || p.inPlane || p.parachuting) return@synchronized
        val currentV = p.vehicle
        if (currentV != null) {
            currentV.driver = null
            currentV.speed = 0f; currentV.vx = 0f; currentV.vy = 0f
            p.vehicle = null
            p.x = currentV.x + cos(currentV.ang + 1.57f) * 40f
            p.y = currentV.y + sin(currentV.ang + 1.57f) * 40f
            p.py = floorAt(p.x, p.y, terrainHeight(p.x, p.y) + 6f)
            resolve(p)
            showToast("EXITED ${currentV.kind.label}")
            return@synchronized
        }
        val nv = nearestVehicle(p, 118f)
        if (nv != null && nv.driver == null) {
            nv.driver = p
            p.vehicle = nv
            p.emoteTimer = 0f
            scoped = false
            showToast("DRIVING ${nv.kind.label}")
        }
    }

    fun doJump() = synchronized(lock) {
        val p = player ?: return@synchronized
        if (p.dead || p.vehicle != null) return@synchronized
        if (p.inPlane) {
            ejectCombatantFromPlane(p)
            return@synchronized
        }
        if (p.parachuting) {
            if (!p.parachuteOpen) {
                p.parachuteOpen = true
                p.diving = false
                diveHeld = false
                soundEngine.playParachuteOpen()
                showToast("CHUTE OPENED")
            }
            return@synchronized
        }
        if (p.py <= floorAt(p.x, p.y, p.py) + 2f) {
            crouch = false
            p.crouch = false
            p.emoteTimer = 0f
            p.vy = GameConst.JUMP_VELOCITY
            soundEngine.playTone(180f, 340f, 0.06f, 0.08f)
        }
    }

    fun setDivingState(active: Boolean) = synchronized(lock) {
        val p = player
        diveHeld = active && phase == GamePhase.PLAY && p != null && !p.dead && p.parachuting && !p.parachuteOpen
    }

    fun triggerReload() = synchronized(lock) {
        val p = player ?: return@synchronized
        if (p.inPlane || p.parachuting) return@synchronized
        startReload(p)
    }

    fun toggleScope() = synchronized(lock) {
        val p = player ?: return@synchronized
        if (!p.dead && p.vehicle == null && !p.inPlane && !p.parachuting) {
            scoped = !scoped
            if (scoped) p.emoteTimer = 0f
        }
    }

    fun toggleCrouch() = synchronized(lock) {
        val p = player ?: return@synchronized
        if (p.inPlane || p.parachuting) return@synchronized
        crouch = !crouch
        p.emoteTimer = 0f
    }

    fun triggerEmote() = synchronized(lock) {
        val p = player ?: return@synchronized
        if (phase != GamePhase.PLAY || p.dead || p.vehicle != null || p.inPlane || p.parachuting) return@synchronized
        if (p.emoteTimer > 0f) {
            p.emoteKind = (p.emoteKind + 1) % 3
        } else {
            p.emoteKind = (p.emoteKind + 1) % 3
        }
        crouch = false
        p.crouch = false
        scoped = false
        p.emoteTimer = 2.8f
        val label = when (p.emoteKind) {
            0 -> "EMOTE: SALUTE"
            1 -> "EMOTE: VICTORY CHEER"
            else -> "EMOTE: WARMUP FLEX"
        }
        showToast(label)
    }

    fun selectSlot(slot: Int) = synchronized(lock) {
        val p = player ?: return@synchronized
        if (slot == 1 && p.slot1 < 0) return@synchronized
        val wasEmoting = p.emoteTimer > 0f
        p.emoteTimer = 0f
        if (p.activeSlot != slot) {
            p.activeSlot = slot
            p.reloadMsLeft = 0f
            scoped = false
            p.equipAnim = 1.0f
            soundEngine.playTone(390f, 740f, 0.045f, 0.07f)
            showToast("EQUIPPED · ${p.currentWeapon().fullName}")
        } else if (wasEmoting) {
            p.equipAnim = 1.0f
            soundEngine.playTone(390f, 740f, 0.045f, 0.07f)
            showToast("IN HAND · ${p.currentWeapon().fullName}")
        } else {
            val w = p.currentWeapon()
            if (p.reloadMsLeft <= 0f && p.mag[w.id] < w.magSize && p.reserveAmmo > 0) {
                p.equipAnim = 0.55f
                startReload(p)
            } else {
                p.equipAnim = 0.90f
                soundEngine.playTone(480f, 680f, 0.03f, 0.05f)
                showToast("IN HAND · ${w.fullName}")
            }
        }
    }

    fun setFiringState(active: Boolean) = synchronized(lock) {
        val justPressed = active && !firing
        firing = active
        if (justPressed &&
            phase == GamePhase.PLAY &&
            !settingsOpen && !bagOpen && !devMapOpen && !hudEditorOpen && !freeCamEnabled
        ) {
            val p = player
            if (p != null && !p.dead && !p.inPlane && !p.parachuting && p.vehicle == null &&
                p.fireCdMs <= 0f && p.reloadMsLeft <= 0f
            ) {
                // Play gunshot immediately on fire input before any per-frame update runs
                fireWeapon(p, p.ang, p.pitch)
                p.fireCdMs = p.currentWeapon().rateMs
            }
        }
    }

    fun addLookDelta(dx: Float, dy: Float) = synchronized(lock) {
        if (phase != GamePhase.PLAY || settingsOpen || bagOpen || devMapOpen || hudEditorOpen) return@synchronized
        if (freeCamEnabled) {
            val mult = config.sens
            freeCamAng += dx * 0.0058f * mult
            freeCamPitch = (freeCamPitch - dy * 0.0044f * mult).coerceIn(-1.45f, 1.45f)
            return@synchronized
        }
        val p = player ?: return@synchronized
        val scopeScale = if (scoped) {
            if (p.currentWeapon().id == 4) 0.28f else 0.48f
        } else 1.0f
        val mult = scopeScale * config.sens
        val pitchDelta = -dy * 0.0044f * mult
        val minPitch = if (p.inPlane || p.parachuting) -1.18f else -0.78f
        p.ang += dx * 0.0058f * mult
        p.pitch = (p.pitch + pitchDelta).coerceIn(minPitch, 0.68f)
        if (pitchDelta < 0f && recoilPending > 0f) {
            recoilPending = max(0f, recoilPending + pitchDelta)
        }
    }

    fun updateJoystick(active: Boolean, ox: Float, oy: Float, kx: Float, ky: Float, mx: Float, my: Float) =
        synchronized(lock) {
            joyActive = active
            joyOriginX = ox; joyOriginY = oy
            joyKnobX = kx; joyKnobY = ky
            moveX = mx; moveY = my
        }

    private fun showToast(msg: String) {
        toastText = msg
        toastT = 1.4f
    }

    private fun showBanner(msg: String) {
        bannerText = msg
        bannerT = 2.4f
    }

    private fun startReload(p: Combatant) {
        val w = p.currentWeapon()
        if (p.reloadMsLeft > 0f || p.mag[w.id] >= w.magSize || p.reserveAmmo <= 0) return
        p.reloadMsLeft = w.reloadMs
        if (p.isPlayer) {
            soundEngine.playReloadStart()
            showToast("RELOADING...")
        }
    }

    private fun pushRect(p: Combatant, rx: Float, ry: Float, rw: Float, rh: Float) {
        if (rw <= 0f || rh <= 0f) return
        val nx = p.x.coerceIn(rx, rx + rw)
        val ny = p.y.coerceIn(ry, ry + rh)
        val ex = p.x - nx
        val ey = p.y - ny
        val e = hypot(ex, ey)
        if (e < p.r) {
            if (e > 0.001f) {
                p.x = nx + ex / e * p.r
                p.y = ny + ey / e * p.r
            } else {
                // Center landed inside wall rect: push out along shallowest face
                val dLeft = p.x - rx
                val dRight = (rx + rw) - p.x
                val dTop = p.y - ry
                val dBot = (ry + rh) - p.y
                val minD = min(min(dLeft, dRight), min(dTop, dBot))
                when (minD) {
                    dLeft -> p.x = rx - p.r
                    dRight -> p.x = rx + rw + p.r
                    dTop -> p.y = ry - p.r
                    else -> p.y = ry + rh + p.r
                }
            }
        }
    }

    fun floorAt(x: Float, y: Float, py: Float): Float {
        for (h in houses) {
            if (x >= h.x && x <= h.x + h.w && y >= h.y && y <= h.y + h.h) {
                val base = h.baseY
                if (abs(x - h.stairX) <= 32f && y >= h.stairY1 && y <= h.stairY2 + h.landingLen) {
                    val sh = if (y > h.stairY2) GameConst.FLOOR_HEIGHT
                    else ((y - h.stairY1) / max(1f, h.stairY2 - h.stairY1)) * GameConst.FLOOR_HEIGHT
                    val target = base + if (py >= base + GameConst.FLOOR_HEIGHT - 16f) GameConst.FLOOR_HEIGHT + sh else sh
                    if (sh > 2f && py >= target - 24f) return target
                }
                if (py >= base + GameConst.ROOF_HEIGHT - 18f) return base + GameConst.ROOF_HEIGHT
                if (py >= base + GameConst.FLOOR_HEIGHT - 18f) return base + GameConst.FLOOR_HEIGHT
                return base
            }
        }
        for (hut in huts) {
            if (x >= hut.x && x <= hut.x + hut.w && y >= hut.y && y <= hut.y + hut.h) {
                if (py >= hut.baseY + hut.height - 10f) return hut.baseY + hut.height
                return hut.baseY + 2f
            }
        }
        return terrainHeight(x, y)
    }

    private fun hitsSolid(x: Float, y: Float, z: Float): Boolean {
        for (t in towers) {
            if (x > t.x && x < t.x + t.w && y > t.y && y < t.y + t.h && z >= t.baseY - 24f && z < t.baseY + t.height) return true
        }
        for (c in containers) {
            if (x > c.x - c.w * 0.5f && x < c.x + c.w * 0.5f &&
                y > c.y - c.h * 0.5f && y < c.y + c.h * 0.5f && z >= c.baseY - 8f && z < c.baseY + c.height
            ) return true
        }
        for (r in rocks) {
            val gy = r.baseY
            if (z >= gy - 8f && z < gy + r.h && abs(x - r.x) < r.r && abs(y - r.y) < r.r && hypot(x - r.x, y - r.y) < r.r * 0.85f) return true
        }
        for (h in houses) {
            if (x < h.x || x > h.x + h.w || y < h.y || y > h.y + h.h) continue
            val rz = z - h.baseY
            if (rz < -4f) continue
            if (abs(rz - GameConst.FLOOR_HEIGHT) < 4f || abs(rz - GameConst.ROOF_HEIGHT) < 4f) return true
            if (rz < GameConst.ROOF_HEIGHT) {
                val mx = h.x + h.w * 0.5f
                if (y < h.y + h.wallT && !(rz < GameConst.DOOR_HEIGHT && abs(x - mx) < h.doorW * 0.5f)) return true
                if (y > h.y + h.h - h.wallT || x < h.x + h.wallT || x > h.x + h.w - h.wallT) return true
            }
        }
        for (hut in huts) {
            if (x < hut.x || x > hut.x + hut.w || y < hut.y || y > hut.y + hut.h) continue
            val rz = z - hut.baseY
            if (rz < -10f || rz > hut.height + 12f) continue
            if (rz >= hut.height - 2f) return true
            val mx = hut.x + hut.w * 0.5f
            val my = hut.y + hut.h * 0.5f
            // Front wall (only real doorway cutout)
            if (y < hut.y + hut.wallT && !(rz < GameConst.DOOR_HEIGHT && abs(x - mx) < hut.doorW * 0.5f)) return true
            // Back & right walls
            if (y > hut.y + hut.h - hut.wallT || x > hut.x + hut.w - hut.wallT) return true
            // Left wall (1.0m sill window cutout lets bullets pass through)
            val winTop = GameConst.WINDOW_SILL + GameConst.WINDOW_HEIGHT
            if (x < hut.x + hut.wallT && !(rz in GameConst.WINDOW_SILL..winTop && abs(y - my) < 17f)) return true
        }
        return false
    }

    private fun hasLineOfSight(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float): Boolean {
        val dx = x1 - x0
        val dy = y1 - y0
        val dz = z1 - z0
        val dist = hypot3(dx, dy, dz)
        if (dist < 24f) return true
        val steps = (dist / 36f).toInt().coerceIn(2, 28)
        for (s in 1 until steps) {
            val t = s.toFloat() / steps
            if (hitsSolid(x0 + dx * t, y0 + dy * t, z0 + dz * t)) return false
        }
        return true
    }

    private fun pushVehicleRect(v: Vehicle, rx: Float, ry: Float, rw: Float, rh: Float): Boolean {
        if (rw <= 0f || rh <= 0f) return false
        val r = v.kind.radius
        if (v.x + r <= rx || v.x - r >= rx + rw || v.y + r <= ry || v.y - r >= ry + rh) return false
        val nx = v.x.coerceIn(rx, rx + rw)
        val ny = v.y.coerceIn(ry, ry + rh)
        val ex = v.x - nx
        val ey = v.y - ny
        val e = hypot(ex, ey)
        if (e < r) {
            val ox: Float
            val oy: Float
            if (e > 0.001f) {
                ox = ex / e
                oy = ey / e
                v.x = nx + ox * r
                v.y = ny + oy * r
            } else {
                val dLeft = v.x - rx
                val dRight = (rx + rw) - v.x
                val dTop = v.y - ry
                val dBot = (ry + rh) - v.y
                val minD = min(min(dLeft, dRight), min(dTop, dBot))
                when (minD) {
                    dLeft -> { ox = -1f; oy = 0f; v.x = rx - r }
                    dRight -> { ox = 1f; oy = 0f; v.x = rx + rw + r }
                    dTop -> { ox = 0f; oy = -1f; v.y = ry - r }
                    else -> { ox = 0f; oy = 1f; v.y = ry + rh + r }
                }
            }
            val vn = v.vx * ox + v.vy * oy
            if (vn < 0f) {
                v.vx -= ox * vn * 1.1f
                v.vy -= oy * vn * 1.1f
            }
            return true
        }
        return false
    }

    private fun pushVehicleCircle(v: Vehicle, cx: Float, cy: Float, cr: Float): Boolean {
        val minD = v.kind.radius + cr
        val dx = v.x - cx
        if (abs(dx) >= minD) return false
        val dy = v.y - cy
        if (abs(dy) >= minD) return false
        val d = hypot(dx, dy)
        if (d < minD && d > 0.001f) {
            val ox = dx / d
            val oy = dy / d
            v.x = cx + ox * minD
            v.y = cy + oy * minD
            val vn = v.vx * ox + v.vy * oy
            if (vn < 0f) {
                v.vx -= ox * vn * 1.1f
                v.vy -= oy * vn * 1.1f
            }
            return true
        }
        return false
    }

    private fun vehicleCircleOffset(kind: VehicleKind): Float = when (kind) {
        VehicleKind.KORA -> 19f
        VehicleKind.BUGGY -> 18f
        VehicleKind.MULE -> 18f
    }

    private fun vehicleCircleRadius(kind: VehicleKind): Float = when (kind) {
        VehicleKind.KORA -> 19f
        VehicleKind.BUGGY -> 21f
        VehicleKind.MULE -> 11f
    }

    private fun resolveVehicle(v: Vehicle) {
        val preSpeed = abs(v.speed)
        val vr = v.kind.radius
        var hit = false
        for (t in trees) {
            if (pushVehicleCircle(v, t.x, t.y, t.r * 0.48f)) hit = true
        }
        for (r in rocks) {
            if (pushVehicleCircle(v, r.x, r.y, r.r * 0.85f)) hit = true
        }
        for (c in propColliders) {
            if (pushVehicleCircle(v, c.x, c.y, c.r)) hit = true
        }
        // Solid vehicle-to-vehicle collision using dual rotated body circles
        val vOff = vehicleCircleOffset(v.kind)
        val vRad = vehicleCircleRadius(v.kind)
        val vCa = cos(v.ang); val vSa = sin(v.ang)
        for (o in vehicles) {
            if (o === v) continue
            val maxReach = v.kind.length * 0.55f + o.kind.length * 0.55f + 16f
            if (abs(v.x - o.x) > maxReach || abs(v.y - o.y) > maxReach) continue
            val oOff = vehicleCircleOffset(o.kind)
            val oRad = vehicleCircleRadius(o.kind)
            val oCa = cos(o.ang); val oSa = sin(o.ang)
            val minD = vRad + oRad
            for (sv in -1..1 step 2) {
                val vx = v.x + vCa * (vOff * sv)
                val vy = v.y + vSa * (vOff * sv)
                for (so in -1..1 step 2) {
                    val ox = o.x + oCa * (oOff * so)
                    val oy = o.y + oSa * (oOff * so)
                    val dx = vx - ox
                    val dy = vy - oy
                    if (abs(dx) >= minD || abs(dy) >= minD) continue
                    val d = hypot(dx, dy)
                    if (d < minD) {
                        val nx = if (d > 0.001f) dx / d else 1f
                        val ny = if (d > 0.001f) dy / d else 0f
                        val overlap = minD - d
                        if (o.driver == null) {
                            v.x += nx * overlap * 0.78f
                            v.y += ny * overlap * 0.78f
                            o.x = (o.x - nx * overlap * 0.22f).coerceIn(60f, GameConst.MAP - 60f)
                            o.y = (o.y - ny * overlap * 0.22f).coerceIn(60f, GameConst.MAP - 60f)
                        } else {
                            v.x += nx * overlap
                            v.y += ny * overlap
                        }
                        val vn = v.vx * nx + v.vy * ny
                        if (vn < 0f) {
                            v.vx -= nx * vn * 1.08f
                            v.vy -= ny * vn * 1.08f
                        }
                        hit = true
                    }
                }
            }
        }
        for (t in towers) {
            if (pushVehicleRect(v, t.x, t.y, t.w, t.h)) hit = true
        }
        for (ct in containers) {
            if (pushVehicleRect(v, ct.x - ct.w * 0.5f, ct.y - ct.h * 0.5f, ct.w, ct.h)) hit = true
        }
        for (h in houses) {
            if (v.x + vr <= h.x || v.x - vr >= h.x + h.w || v.y + vr <= h.y || v.y - vr >= h.y + h.h) continue
            val mx = h.x + h.w * 0.5f
            if (pushVehicleRect(v, h.x, h.y, mx - h.doorW * 0.5f - h.x, h.wallT)) hit = true
            if (pushVehicleRect(v, mx + h.doorW * 0.5f, h.y, h.x + h.w - (mx + h.doorW * 0.5f), h.wallT)) hit = true
            if (pushVehicleRect(v, h.x, h.y + h.h - h.wallT, h.w, h.wallT)) hit = true
            if (pushVehicleRect(v, h.x, h.y, h.wallT, h.h)) hit = true
            if (pushVehicleRect(v, h.x + h.w - h.wallT, h.y, h.wallT, h.h)) hit = true
            for (pil in h.pillars) {
                if (pushVehicleRect(v, pil.x, pil.y, pil.w, pil.h)) hit = true
            }
        }
        for (hut in huts) {
            if (pushVehicleRect(v, hut.x, hut.y, hut.w, hut.h)) hit = true
        }
        for (f in fences) {
            if (pushVehicleRect(v, f.x, f.y, f.w, f.h)) hit = true
        }
        if (hit) {
            v.speed *= 0.42f
            v.vx *= 0.7f
            v.vy *= 0.7f
            if (preSpeed > 90f && vehicleBumpCd <= 0f) {
                val intensity = (preSpeed / v.kind.maxSpeed).coerceIn(0.25f, 1f)
                // Crash shock compresses front springs and pitches chassis forward on springs
                v.suspPitchVel += -intensity * 1.45f
                v.suspHeaveVel += -intensity * 18f
                v.wheelVel[0] += intensity * 24f
                v.wheelVel[1] += intensity * 24f
                shake = min(7.5f, shake + 2.5f + intensity * 3.5f)
                soundEngine.playVehicleBump(intensity)
                vehicleBumpCd = 0.25f
            }
        }
        v.x = v.x.coerceIn(60f, GameConst.MAP - 60f)
        v.y = v.y.coerceIn(60f, GameConst.MAP - 60f)
    }

    private fun resolve(p: Combatant) {
        val fl = floorAt(p.x, p.y, p.py)
        if (p.py < fl) { p.py = fl; p.vy = 0f }
        val pr = p.r
        for (t in trees) {
            val m = pr + t.r * 0.48f
            val dx = p.x - t.x
            if (abs(dx) >= m) continue
            val dy = p.y - t.y
            if (abs(dy) >= m) continue
            val d = hypot(dx, dy)
            if (d < m && d > 0f) { p.x = t.x + dx / d * m; p.y = t.y + dy / d * m }
        }
        for (r in rocks) {
            val rm = pr + r.r * 0.85f
            val rx = p.x - r.x
            if (abs(rx) >= rm) continue
            val ry = p.y - r.y
            if (abs(ry) >= rm) continue
            val rd = hypot(rx, ry)
            if (rd < rm && rd > 0f) { p.x = r.x + rx / rd * rm; p.y = r.y + ry / rd * rm }
        }
        for (c in propColliders) {
            if (p.py >= c.baseY + c.h - 4f) continue
            val m = pr + c.r
            val dx = p.x - c.x
            if (abs(dx) >= m) continue
            val dy = p.y - c.y
            if (abs(dy) >= m) continue
            val d = hypot(dx, dy)
            if (d < m) {
                val nx = if (d > 0.001f) dx / d else 1f
                val ny = if (d > 0.001f) dy / d else 0f
                p.x = c.x + nx * m
                p.y = c.y + ny * m
            }
        }
        for (v in vehicles) {
            if (p.vehicle === v) continue
            val vMaxReach = v.kind.length * 0.6f + pr + 14f
            if (abs(p.x - v.x) > vMaxReach || abs(p.y - v.y) > vMaxReach) continue
            val vGroundY = if (v.cachedTerrainInit) v.cachedGroundY else terrainHeight(v.x, v.y)
            if (p.py >= vGroundY + 38f) continue
            val vOff = vehicleCircleOffset(v.kind)
            val vRad = vehicleCircleRadius(v.kind)
            val ca = cos(v.ang); val sa = sin(v.ang)
            val minD = pr + vRad
            for (sv in -1..1 step 2) {
                val cx = v.x + ca * (vOff * sv)
                val cy = v.y + sa * (vOff * sv)
                val dx = p.x - cx
                val dy = p.y - cy
                if (abs(dx) >= minD || abs(dy) >= minD) continue
                val d = hypot(dx, dy)
                if (d < minD) {
                    val nx = if (d > 0.001f) dx / d else 1f
                    val ny = if (d > 0.001f) dy / d else 0f
                    p.x = cx + nx * minD
                    p.y = cy + ny * minD
                }
            }
        }
        for (t in towers) {
            if (p.x + pr > t.x && p.x - pr < t.x + t.w && p.y + pr > t.y && p.y - pr < t.y + t.h) {
                pushRect(p, t.x, t.y, t.w, t.h)
            }
        }
        for (ct in containers) {
            val hw = ct.w * 0.5f; val hh = ct.h * 0.5f
            if (p.py < ct.baseY + ct.height - 6f &&
                p.x + pr > ct.x - hw && p.x - pr < ct.x + hw &&
                p.y + pr > ct.y - hh && p.y - pr < ct.y + hh
            ) {
                pushRect(p, ct.x - hw, ct.y - hh, ct.w, ct.h)
            }
        }
        for (h in houses) {
            if (p.py < h.baseY + GameConst.ROOF_HEIGHT - 6f &&
                p.x + pr > h.x && p.x - pr < h.x + h.w &&
                p.y + pr > h.y && p.y - pr < h.y + h.h
            ) {
                val mx = h.x + h.w * 0.5f
                val groundLevel = p.py < h.baseY + GameConst.DOOR_HEIGHT
                if (groundLevel) {
                    // Only real front doorway is open on the ground floor
                    pushRect(p, h.x, h.y, mx - h.doorW * 0.5f - h.x, h.wallT)
                    pushRect(p, mx + h.doorW * 0.5f, h.y, h.x + h.w - (mx + h.doorW * 0.5f), h.wallT)
                } else {
                    // Upper floor front wall is completely solid
                    pushRect(p, h.x, h.y, h.w, h.wallT)
                }
                // Back, west, and east (stair-side) exterior walls are completely solid on both floors
                pushRect(p, h.x, h.y + h.h - h.wallT, h.w, h.wallT)
                pushRect(p, h.x, h.y, h.wallT, h.h)
                pushRect(p, h.x + h.w - h.wallT, h.y, h.wallT, h.h)
                if (p.py < h.baseY + GameConst.FLOOR_HEIGHT - 6f) {
                    for (pil in h.pillars) pushRect(p, pil.x, pil.y, pil.w, pil.h)
                }
            }
        }
        for (hut in huts) {
            if (p.py < hut.baseY + hut.height - 8f &&
                p.x + pr > hut.x && p.x - pr < hut.x + hut.w &&
                p.y + pr > hut.y && p.y - pr < hut.y + hut.h
            ) {
                val mx = hut.x + hut.w * 0.5f
                pushRect(p, hut.x, hut.y, mx - hut.doorW * 0.5f - hut.x, hut.wallT)
                pushRect(p, mx + hut.doorW * 0.5f, hut.y, hut.x + hut.w - (mx + hut.doorW * 0.5f), hut.wallT)
                pushRect(p, hut.x, hut.y + hut.h - hut.wallT, hut.w, hut.wallT)
                pushRect(p, hut.x, hut.y, hut.wallT, hut.h)
                pushRect(p, hut.x + hut.w - hut.wallT, hut.y, hut.wallT, hut.h)
            }
        }
        for (f in fences) {
            if (p.py < f.baseY + f.tall - 6f &&
                p.x + pr > f.x && p.x - pr < f.x + f.w &&
                p.y + pr > f.y && p.y - pr < f.y + f.h
            ) {
                pushRect(p, f.x, f.y, f.w, f.h)
            }
        }
        p.x = p.x.coerceIn(36f, GameConst.MAP - 36f)
        p.y = p.y.coerceIn(36f, GameConst.MAP - 36f)
    }

    fun updateVehicleSuspension(v: Vehicle, dt: Float, steerInput: Float) {
        val safeDt = dt.coerceIn(0.001f, 0.05f)
        val wheelBaseHalf: Float
        val trackHalf: Float
        val springK: Float
        val damperC: Float
        val maxTravel: Float
        when (v.kind) {
            VehicleKind.BUGGY -> {
                wheelBaseHalf = 23.0f; trackHalf = 21.5f
                springK = 54f; damperC = 7.8f; maxTravel = 5.4f
            }
            VehicleKind.MULE -> {
                wheelBaseHalf = 20.8f; trackHalf = 0.0f
                springK = 78f; damperC = 11.2f; maxTravel = 2.6f
            }
            VehicleKind.KORA -> {
                wheelBaseHalf = 22.2f; trackHalf = 16.5f
                springK = 68f; damperC = 9.6f; maxTravel = 3.4f
            }
        }
        val ca = cos(v.ang)
        val sa = sin(v.ang)
        val centerH = terrainHeight(v.x, v.y)
        val spdAbs = abs(v.speed)
        val offRoad = !isRoad(v.x, v.y, 6f)
        val bumpAmp = if (offRoad) (1.35f + (spdAbs / v.kind.maxSpeed) * 2.15f) else (0.35f + (spdAbs / v.kind.maxSpeed) * 0.45f)

        // 4 wheel contact offsets in vehicle-local space: [FL, FR, RL, RR]
        val fOffs = floatArrayOf(wheelBaseHalf, wheelBaseHalf, -wheelBaseHalf, -wheelBaseHalf)
        val rOffs = floatArrayOf(-trackHalf, trackHalf, -trackHalf, trackHalf)
        val heights = FloatArray(4)
        for (i in 0 until 4) {
            val wx = v.x + ca * fOffs[i] - sa * rOffs[i]
            val wy = v.y + sa * fOffs[i] + ca * rOffs[i]
            val terrainDelta = (terrainHeight(wx, wy) - centerH).coerceIn(-maxTravel * 1.4f, maxTravel * 1.4f)
            val procBump = if (spdAbs > 12f) {
                PerlinNoise.noise(wx * 0.048f, wy * 0.048f) * bumpAmp
            } else 0f
            heights[i] = terrainDelta + procBump
        }

        val frontTargetH = (heights[0] + heights[1]) * 0.5f
        val rearTargetH = (heights[2] + heights[3]) * 0.5f
        val leftTargetH = (heights[0] + heights[2]) * 0.5f
        val rightTargetH = (heights[1] + heights[3]) * 0.5f

        // Per-wheel spring-damper compression tracking relative terrain bumps
        val chassisPlaneY = (frontTargetH + rearTargetH) * 0.5f
        for (i in 0 until 4) {
            val targetComp = (heights[i] - chassisPlaneY - v.suspHeave * 0.45f).coerceIn(-maxTravel, maxTravel)
            val force = (targetComp - v.wheelComp[i]) * springK - v.wheelVel[i] * damperC
            v.wheelVel[i] += force * safeDt
            v.wheelComp[i] = (v.wheelComp[i] + v.wheelVel[i] * safeDt).coerceIn(-maxTravel, maxTravel)
        }

        // Longitudinal acceleration (throttle squat / brake dive)
        val accel = ((v.speed - v.prevSpeed) / safeDt).coerceIn(-650f, 650f)
        v.prevSpeed = v.speed
        val pitchDiveTarget = (-accel / 2400f).coerceIn(-0.085f, 0.085f) +
            ((frontTargetH - rearTargetH) / (wheelBaseHalf * 4.5f)).coerceIn(-0.09f, 0.09f)

        // Lateral cornering roll (Mule moped leans INTO turns; cars/buggy lean OUTWARD)
        val spdNorm = (v.speed / v.kind.maxSpeed).coerceIn(-1f, 1f)
        val leanSign = if (v.kind == VehicleKind.MULE) 1f else -1f
        val rollTarget = (leanSign * steerInput * spdNorm * if (v.kind == VehicleKind.MULE) 0.34f else 0.13f) +
            if (trackHalf > 0.5f) ((leftTargetH - rightTargetH) / (trackHalf * 4.8f)).coerceIn(-0.09f, 0.09f) else 0f

        // Chassis vertical heave spring-damper responding to wheel average & bump energy
        val wheelAvg = (v.wheelComp[0] + v.wheelComp[1] + v.wheelComp[2] + v.wheelComp[3]) * 0.25f
        val heaveTarget = (wheelAvg * 0.85f).coerceIn(-maxTravel * 0.65f, maxTravel * 0.85f)
        val heaveForce = (heaveTarget - v.suspHeave) * (springK * 0.82f) - v.suspHeaveVel * (damperC * 0.92f)
        v.suspHeaveVel += heaveForce * safeDt
        v.suspHeave = (v.suspHeave + v.suspHeaveVel * safeDt).coerceIn(-maxTravel * 0.8f, maxTravel)

        // Dynamic pitch & roll spring-dampers
        val angK = springK * 1.15f
        val angC = damperC * 1.05f
        v.suspPitchVel += ((pitchDiveTarget - v.suspPitch) * angK - v.suspPitchVel * angC) * safeDt
        v.suspPitch = (v.suspPitch + v.suspPitchVel * safeDt).coerceIn(-0.22f, 0.22f)
        v.suspRollVel += ((rollTarget - v.suspRoll) * angK - v.suspRollVel * angC) * safeDt
        v.suspRoll = (v.suspRoll + v.suspRollVel * safeDt).coerceIn(-0.42f, 0.42f)
    }

    private fun nearestVehicle(p: Combatant, maxDist: Float): Vehicle? {
        var best: Vehicle? = null
        var bestD = maxDist
        for (v in vehicles) {
            val d = hypot(v.x - p.x, v.y - p.y)
            if (d < bestD) { bestD = d; best = v }
        }
        return best
    }

    private fun fireWeapon(p: Combatant, rawAng: Float, rawPitch: Float) {
        val w = p.currentWeapon()
        if (p.mag[w.id] <= 0) {
            if (p.reserveAmmo > 0) {
                startReload(p)
            } else if (p.isPlayer) {
                soundEngine.playEmptyMag()
            }
            return
        }
        p.mag[w.id]--
        p.muzzleFlash = when (w.id) { 4 -> 0.085f; 2 -> 0.080f; 3 -> 0.068f; else -> 0.055f }
        p.recoilAnim = 1.0f
        p.emoteTimer = 0f
        p.minimapBlip = 1.6f

        val spreadMult = if (p.isPlayer && scoped) 0.12f else if (p.crouch) 0.62f else 1f
        val baseDirX: Float
        val baseDirY: Float
        val baseDirZ: Float
        val originX: Float
        val originY: Float
        val originZ: Float
        if (p.isPlayer) {
            // Compute exact camera optical-center ray matching BattleGroundRenderer's camera
            val fx = cos(rawAng)
            val fy = sin(rawAng)
            val rx = -fy
            val ry = fx
            val hideSelf = scoped || config.fpp
            val crouchDrop = if (p.crouch) 11f else if (p.landingRollT > 0f) {
                sin((p.landingRollT / 0.42f).coerceIn(0f, 1f) * 3.1415927f) * 9f
            } else 0f
            val cb = when {
                scoped -> -8f
                config.fpp -> -6f
                else -> 134f
            }
            val cr = if (hideSelf) 0f else 28f
            val tgtSide = if (hideSelf) 0f else 21f
            val ex = p.x - fx * cb + rx * cr
            val ey = p.y - fy * cb + ry * cr
            val ez = max((if (hideSelf) 35f else 72f) + p.py - crouchDrop, terrainHeight(ex, ey) + 16f)
            val tx = p.x + fx * 200f + rx * tgtSide
            val ty = p.y + fy * 200f + ry * tgtSide
            val tz = (if (hideSelf) 33f else 28f) + p.py - crouchDrop + sin(rawPitch) * 185f
            val rdx = tx - ex; val rdy = ty - ey; val rdz = tz - ez
            val rLen = hypot3(rdx, rdy, rdz).coerceAtLeast(1e-4f)
            val ux = rdx / rLen; val uy = rdy / rLen; val uz = rdz / rLen

            val tPlayerMin = if (hideSelf) 4f else (cb + 14f)
            var aimDist = w.range + tPlayerMin

            // Check enemy hitboxes along the exact crosshair ray first
            for (i in 1 until players.size) {
                val o = players[i]
                if (o.dead || o.inPlane) continue
                val ox = o.x - ex; val oy = o.y - ey
                val hSq = ux * ux + uy * uy
                val tClosest = if (hSq > 1e-5f) (ox * ux + oy * uy) / hSq else -1f
                if (tClosest < tPlayerMin || tClosest >= aimDist) continue
                val px = ex + ux * tClosest
                val py = ey + uy * tClosest
                val hitR = o.r + 7f
                if (hypot(px - o.x, py - o.y) > hitR) continue
                val pz = ez + uz * tClosest
                val bh = if (o.crouch) 30f else 43f
                if (pz in (o.py - 6f)..(o.py + bh + 6f)) {
                    aimDist = tClosest
                }
            }
            // Ray-march solids & terrain along crosshair ray (coarse then fine step for budget speed)
            var t = tPlayerMin
            while (t < aimDist) {
                val rxP = ex + ux * t
                val ryP = ey + uy * t
                val rzP = ez + uz * t
                if (rzP <= terrainHeight(rxP, ryP) || hitsSolid(rxP, ryP, rzP)) {
                    var tf = max(tPlayerMin, t - 20f)
                    while (tf < t) {
                        val fxP = ex + ux * tf
                        val fyP = ey + uy * tf
                        val fzP = ez + uz * tf
                        if (fzP <= terrainHeight(fxP, fyP) || hitsSolid(fxP, fyP, fzP)) {
                            t = tf
                            break
                        }
                        tf += 4f
                    }
                    aimDist = t
                    break
                }
                t += 22f
            }

            val aimX = ex + ux * aimDist
            val aimY = ey + uy * aimDist
            val aimZ = ez + uz * aimDist

            if (hideSelf) {
                originX = ex + ux * 12f
                originY = ey + uy * 12f
                originZ = ez + uz * 12f
                baseDirX = ux; baseDirY = uy; baseDirZ = uz
            } else {
                // Spawn from character's right-shoulder muzzle height aimed directly at aimPt
                originX = p.x + fx * 18f + rx * 6f
                originY = p.y + fy * 18f + ry * 6f
                originZ = p.py + (if (p.crouch) 22f else 33f)
                val mx = aimX - originX; val my = aimY - originY; val mz = aimZ - originZ
                val mLen = hypot3(mx, my, mz).coerceAtLeast(1e-4f)
                baseDirX = mx / mLen; baseDirY = my / mLen; baseDirZ = mz / mLen
            }
        } else {
            val bz = p.py + if (p.crouch) 20f else 26f
            originX = p.x + cos(rawAng) * 20f
            originY = p.y + sin(rawAng) * 20f
            originZ = bz
            baseDirX = cos(rawAng) * cos(rawPitch)
            baseDirY = sin(rawAng) * cos(rawPitch)
            baseDirZ = sin(rawPitch)
        }

        // Convert base direction back to yaw/pitch for pellet spread
        val baseYaw = atan2(baseDirY, baseDirX)
        val basePitch = atan2(baseDirZ, hypot(baseDirX, baseDirY).coerceAtLeast(1e-4f))

        for (j in 0 until w.pellets) {
            val sAmt = if (p.isPlayer && j == 0 && w.pellets == 1 && scoped) 0f else w.spread * spreadMult
            val aa = baseYaw + (Random.nextFloat() - 0.5f) * sAmt
            val pp = basePitch + (Random.nextFloat() - 0.5f) * sAmt * 0.6f
            val cp = cos(pp)
            bullets.add(
                Bullet(
                    x = originX,
                    y = originY,
                    z = originZ,
                    vx = cos(aa) * cp * w.bulletSpeed,
                    vy = sin(aa) * cp * w.bulletSpeed,
                    vz = sin(pp) * w.bulletSpeed,
                    damage = w.damage,
                    headMult = w.headMult,
                    life = w.range,
                    owner = p,
                    sniper = w.id == 4,
                    weaponId = w.id,
                    prevX = originX,
                    prevY = originY,
                    prevZ = originZ,
                )
            )
        }

        // Eject spinning empty shell casing (right + slightly up/back from receiver)
        if (p.isPlayer || hypot(p.x - (player?.x ?: 0f), p.y - (player?.y ?: 0f)) < 600f) {
            spawnShellCasing(p, w.id)
        }

        if (p.isPlayer) {
            soundEngine.playShot(w.id, 0f, 1f)
            val isHeavy = w.id == 4 || w.id == 2
            spread = min(1.3f, spread + when (w.id) { 2 -> 0.85f; 4 -> 0.70f; 3 -> 0.36f; 1 -> 0.24f; else -> 0.28f })
            shake = min(7.5f, shake + w.kick * if (isHeavy) 58f else 36f)
            fovPunch = min(6.5f, fovPunch + when (w.id) { 4 -> 5.4f; 2 -> 3.8f; 3 -> 1.4f; else -> 0.85f })
            val kickAmt = w.kick * if (scoped) 0.42f else 0.65f
            val newPitch = min(0.7f, p.pitch + kickAmt)
            recoilPending = (recoilPending + (newPitch - p.pitch)).coerceAtMost(0.16f)
            p.pitch = newPitch
            if (p.mag[w.id] == 0 && p.reserveAmmo > 0) startReload(p)
        } else {
            val listener = player
            if (listener != null && !listener.dead) {
                val sp = SoundEngine.spatialize(listener.x, listener.y, listener.ang, p.x, p.y, 1450f)
                if (sp.gain > 0.04f) {
                    soundEngine.playShot(w.id, sp.pan, sp.gain * 0.72f)
                }
            }
        }
    }

    private fun spawnShellCasing(p: Combatant, weaponId: Int) {
        val cap = when (config.graphicsQuality) {
            GraphicsQuality.LOW -> 18
            GraphicsQuality.MEDIUM -> 32
            GraphicsQuality.HIGH -> 48
        }
        if (shells.size >= cap) shells.removeAt(0)
        val fx = cos(p.ang); val fy = sin(p.ang)
        val rx = -fy; val ry = fx
        val ejX = p.x + fx * 10f + rx * 7f
        val ejY = p.y + fy * 10f + ry * 7f
        val ejZ = p.py + (if (p.crouch) 24f else 34f)
        val rightSpd = rnd(68f, 108f)
        val backSpd = rnd(-28f, -4f)
        val upSpd = rnd(72f, 118f)
        val kind = when (weaponId) {
            2 -> 1 // red shotgun hull
            4 -> 2 // heavy sniper brass
            else -> 0 // brass casing
        }
        val maxLife = if (config.graphicsQuality == GraphicsQuality.LOW) 1.4f else 2.2f
        shells.add(
            ShellCasing(
                x = ejX, y = ejY, z = ejZ,
                vx = rx * rightSpd + fx * backSpd,
                vy = ry * rightSpd + fy * backSpd,
                vz = upSpd,
                rotX = rnd(0f, 6.28f),
                rotY = rnd(0f, 6.28f),
                vRotX = rnd(14f, 26f),
                vRotY = rnd(10f, 20f),
                life = maxLife,
                maxLife = maxLife,
                kind = kind,
                groundY = floorAt(ejX, ejY, ejZ),
            )
        )
    }

    private fun burst(
        x: Float, y: Float, z: Float,
        n: Int, r: Float, g: Float, b: Float,
        speed: Float,
        soft: Boolean = true,
        grow: Float = 0f,
    ) {
        val cap = when (config.graphicsQuality) {
            GraphicsQuality.LOW -> 90
            GraphicsQuality.MEDIUM -> 160
            GraphicsQuality.HIGH -> 240
        }
        val gy = terrainHeight(x, y)
        repeat(n) {
            if (particles.size >= cap) return
            val a = rnd(0f, 6.2832f)
            val s = speed * rnd(0.35f, 1.15f)
            val maxL = rnd(0.32f, 0.68f)
            particles.add(
                Particle(
                    x = x, y = y, z = z,
                    vx = cos(a) * s, vy = sin(a) * s, vz = speed * rnd(0.15f, 0.8f),
                    size = if (soft) rnd(5f, 11f) else rnd(2.2f, 4.8f),
                    life = maxL, maxLife = maxL,
                    r = r, g = g, b = b,
                    gravity = if (soft) 110f else 360f,
                    groundY = gy,
                    soft = soft,
                    grow = grow,
                )
            )
        }
    }

    private fun hurt(target: Combatant, raw: Float, by: Combatant?, head: Boolean, weaponName: String?) {
        if (target.dead) return
        var d = raw
        var armorHit = false
        if (by != null) {
            if (head && target.helmetTier > 0) {
                d *= (1f - target.helmetTier * 0.14f)
                armorHit = true
            } else if (!head && target.armor > 0f) {
                val absorbed = min(target.armor, d * (0.35f + target.vestTier * 0.1f))
                target.armor -= absorbed
                d -= absorbed
                armorHit = absorbed > 1f
            }
        }
        target.hp -= d
        target.hitFlash = 0.14f
        if (by != null) {
            target.hitDir = atan2(by.y - target.y, by.x - target.x) - target.ang
            by.damageDealt += d
        }
        val kill = target.hp <= 0f

        if (by != null && by.isPlayer && !target.isPlayer) {
            hitMax = if (kill) 0.32f else 0.18f
            hitT = hitMax
            hitKind = when {
                kill -> HitMarkerKind.KILL
                head -> HitMarkerKind.HEADSHOT
                else -> HitMarkerKind.NORMAL
            }
            soundEngine.playHit(kill, head)
            damageNumbers.add(
                DamageNumber(
                    x = target.x + rnd(-8f, 8f),
                    y = target.y + rnd(-8f, 8f),
                    z = target.py + if (head) 46f else 32f,
                    text = (if (head) "HEAD " else "") + max(1, d.roundToInt()),
                    isHeadshot = head,
                    isArmor = armorHit,
                    life = 0.85f,
                    maxLife = 0.85f,
                )
            )
        }
        if (target.isPlayer && by != null) {
            hurtT = 0.45f
            shake = min(9f, shake + 4.5f)
            hurtAng = atan2(by.y - target.y, by.x - target.x) - target.ang
            soundEngine.playHurt()
        }
        if (kill) {
            target.dead = true
            target.hp = 0f
            target.deathAnim = 0.01f
            target.deathStayT = 5.0f
            target.emoteTimer = 0f
            target.vehicle?.let { v ->
                v.driver = null
                target.vehicle = null
            }
            alive = max(0, alive - 1)
            if (by != null && by !== target) {
                by.kills++
                if (!by.isPlayer && by.vehicle == null && by.emoteTimer <= 0f) {
                    by.emoteKind = (by.id + by.kills) % 3
                    by.emoteTimer = 2.2f
                }
            }
            feed.add(
                0,
                FeedEntry(
                    killer = by?.name ?: "STORM",
                    victim = target.name,
                    weapon = weaponName ?: by?.currentWeapon()?.shortName ?: "ZONE",
                    headshot = head,
                    involvesPlayer = target.isPlayer || (by?.isPlayer == true),
                )
            )
            while (feed.size > 4) feed.removeAt(feed.lastIndex)
            pickups.add(Pickup(target.x, target.y, target.py + 4f, "med", false))
            pickups.add(Pickup(target.x + 16f, target.y, target.py + 4f, "am", false))

            val p = player
            if (target.isPlayer) {
                endMatch(false)
            } else if (alive == 1 && p != null && !p.dead) {
                endMatch(true)
            } else if (by != null && by.isPlayer) {
                showBanner(if (head) "HEADSHOT ELIMINATION!" else "ELIMINATED ${target.name.uppercase()}")
            }
        }
    }

    private fun endMatch(won: Boolean) {
        val p = player ?: return
        phase = if (won) GamePhase.WIN else GamePhase.LOSE
        firing = false; scoped = false; joyActive = false; moveX = 0f; moveY = 0f
        soundEngine.updateEngineSound(false, 0f, 0)
        soundEngine.updateAmbience(0f, 0f, 0f, 0.3f, 0f)
        stormWarnPlayed = false
        val rank = if (won) 1 else (alive + 1).coerceIn(1, GameConst.NUM_PLAYERS)
        val isNewBest = stats.bestRank == 0 || rank < stats.bestRank
        stats = LifetimeStats(
            matches = stats.matches + 1,
            wins = stats.wins + if (won) 1 else 0,
            kills = stats.kills + p.kills,
            bestRank = if (isNewBest) rank else stats.bestRank,
        )
        preferences.saveStats(stats)
        onStatsChanged?.invoke(stats)
        lastResult = MatchResult(
            won = won,
            rank = rank,
            totalPlayers = GameConst.NUM_PLAYERS,
            isNewBest = isNewBest,
            kills = p.kills,
            damage = p.damageDealt.roundToInt(),
            timeSec = matchT.roundToInt(),
            distanceMeters = (distTraveled / 6.5f).roundToInt(),
        )
        if (won) soundEngine.playTone(523f, 1046f, 0.42f, 0.16f)
    }

    fun step(rawDt: Float) = synchronized(lock) {
        val dt = rawDt.coerceIn(0.001f, 0.05f)
        worldT += dt

        if (plane.active) {
            val pSpeed = if (plane.isDropPlane) 330f else 290f
            plane.x += cos(plane.ang) * pSpeed * dt
            plane.y += sin(plane.ang) * pSpeed * dt
            plane.flightTraveled += pSpeed * dt
            val planeProg = (plane.flightTraveled / max(1f, plane.flightDist)).coerceIn(0f, 1f)
            // Soft fading white exhaust contrails from both wing-mounted engines
            if (config.graphicsQuality != GraphicsQuality.LOW && Random.nextFloat() < 0.52f) {
                val ca = cos(plane.ang); val sa = sin(plane.ang)
                val rx = -sa; val rz = ca
                val maxP = if (config.graphicsQuality == GraphicsQuality.HIGH) 240 else 160
                if (particles.size < maxP - 2) {
                    for (side in floatArrayOf(-44f, 44f)) {
                        val px = plane.x - ca * 14f + rx * side
                        val py = plane.y - sa * 14f + rz * side
                        particles.add(
                            Particle(
                                x = px, y = py, z = plane.z + 5f,
                                vx = rnd(-4f, 4f), vy = rnd(-4f, 4f), vz = rnd(-2f, 3f),
                                size = 9f, life = 1.65f, maxLife = 1.65f,
                                r = 0.94f, g = 0.96f, b = 1.00f, gravity = 0f, groundY = plane.z - 60f,
                                soft = true, grow = 26f,
                            )
                        )
                    }
                }
            }
            if (plane.isDropPlane) {
                for (q in players) {
                    if (q.dead || !q.inPlane) continue
                    q.x = plane.x
                    q.y = plane.y
                    q.py = plane.z - 22f
                    if (!q.isPlayer && planeProg >= q.dropJumpProgress) {
                        ejectCombatantFromPlane(q)
                    } else if (planeProg >= 0.96f) {
                        ejectCombatantFromPlane(q)
                    }
                }
                if (planeProg >= 1.0f) {
                    plane.active = false
                    plane.isDropPlane = false
                }
            } else {
                if (!plane.dropped && hypot(plane.x - plane.dropX, plane.y - plane.dropY) < 90f) {
                    plane.dropped = true
                    drops.add(SupplyDrop(plane.dropX, plane.dropY, plane.z - 25f))
                }
                if (hypot(plane.x - GameConst.HALF_MAP, plane.y - GameConst.HALF_MAP) > GameConst.HALF_MAP * 1.72f) {
                    plane.active = false
                }
            }
        }

        for (i in particles.lastIndex downTo 0) {
            val pt = particles[i]
            pt.life -= dt
            if (pt.life <= 0f) {
                particles.removeAt(i)
                continue
            }
            pt.vz -= pt.gravity * dt
            pt.x += pt.vx * dt
            pt.y += pt.vy * dt
            pt.z = max(pt.groundY + 1f, pt.z + pt.vz * dt)
        }

        // Empty ejected shell casings (gravity + floor bounce + spin)
        for (i in shells.lastIndex downTo 0) {
            val sh = shells[i]
            sh.life -= dt
            if (sh.life <= 0f) {
                shells.removeAt(i)
                continue
            }
            sh.vz -= 420f * dt
            sh.x += sh.vx * dt
            sh.y += sh.vy * dt
            sh.z += sh.vz * dt
            sh.rotX += sh.vRotX * dt
            sh.rotY += sh.vRotY * dt
            if (sh.z < sh.groundY + 0.8f) {
                sh.z = sh.groundY + 0.8f
                sh.vz = if (abs(sh.vz) > 25f) -sh.vz * 0.38f else 0f
                sh.vx *= 0.52f
                sh.vy *= 0.52f
            }
        }

        if (phase != GamePhase.PLAY || settingsOpen) {
            soundEngine.updateEngineSound(false, 0f, 0)
            soundEngine.updateAmbience(0f, 0f, 0f, 0.3f, 0f)
            return@synchronized
        }
        val p = player ?: return@synchronized

        matchT += dt
        shake = max(0f, shake - dt * 16f)
        fovPunch = max(0f, fovPunch - dt * 18f)
        vehicleBumpCd = max(0f, vehicleBumpCd - dt)
        botStepCd = max(0f, botStepCd - dt)
        hitT = max(0f, hitT - dt)
        hurtT = max(0f, hurtT - dt)
        spread = max(0f, spread - dt * 2.8f)
        if (recoilPending > 0f && !p.dead) {
            val recover = min(recoilPending, dt * (0.14f + recoilPending * 4.5f))
            p.pitch = (p.pitch - recover).coerceIn(-0.78f, 0.68f)
            recoilPending -= recover
        }
        if (toastT > 0f) {
            toastT -= dt
            if (toastT <= 0f) toastText = null
        }
        if (bannerT > 0f) {
            bannerT -= dt
            if (bannerT <= 0f) bannerText = null
        }

        // Storm zone progression
        zone.timer += dt
        if (!zone.shrinking && zone.timer >= GameConst.ZONE_HOLD - 10f && !stormWarnPlayed) {
            stormWarnPlayed = true
            soundEngine.playStormSiren()
        }
        if (!zone.shrinking && zone.timer >= GameConst.ZONE_HOLD) {
            zone.shrinking = true
            zone.timer = 0f
            zone.fromR = zone.r
            zone.fromX = zone.x
            zone.fromY = zone.y
            stormWarnPlayed = true
            soundEngine.playStormSiren()
            showBanner("STORM CLOSING IN!")
        } else if (zone.shrinking) {
            val zt = (zone.timer / GameConst.ZONE_SHRINK).coerceIn(0f, 1f)
            zone.r = zone.fromR + (zone.nextR - zone.fromR) * zt
            zone.x = zone.fromX + (zone.nextX - zone.fromX) * zt
            zone.y = zone.fromY + (zone.nextY - zone.fromY) * zt
            if (zone.timer >= GameConst.ZONE_SHRINK) {
                zone.shrinking = false
                stormWarnPlayed = false
                zone.timer = 0f
                zone.phaseIndex = min(zone.phaseIndex + 1, GameConst.ZONE_RADII.lastIndex)
                val nr = GameConst.ZONE_RADII[min(zone.phaseIndex + 1, GameConst.ZONE_RADII.lastIndex)]
                val om = max(0f, zone.r - nr) * 0.55f
                val a = rnd(0f, 6.2832f)
                zone.nextX = (zone.x + cos(a) * om * Random.nextFloat()).coerceIn(250f, GameConst.MAP - 250f)
                zone.nextY = (zone.y + sin(a) * om * Random.nextFloat()).coerceIn(250f, GameConst.MAP - 250f)
                zone.nextR = nr
            }
        }
        zoneTick += dt
        if (zoneTick >= 1f) {
            zoneTick -= 1f
            for (q in players) {
                if (!q.dead && !q.inPlane && hypot(q.x - zone.x, q.y - zone.y) > zone.r) {
                    hurt(q, 2.5f + zone.phaseIndex * 2.8f, null, false, "ZONE")
                }
            }
        }

        // Supply drop plane (strictly 8 straight compass headings)
        if (!plane.active) {
            airdropCd -= dt
            if (airdropCd <= 0f) {
                airdropCd = 58f
                launchPlane8Way(isDropPlane = false)
                showBanner("SUPPLY DROP INBOUND")
            }
        }
        for (sd in drops) {
            if (!sd.landed) {
                sd.z -= 48f * dt
                val sdGround = terrainHeight(sd.x, sd.y)
                if (sd.z <= sdGround) {
                    sd.z = sdGround; sd.landed = true
                    burst(sd.x, sd.y, sdGround + 12f, 14, 0.9f, 0.25f, 0.2f, 80f)
                }
            } else if (!sd.opened) {
                sd.smokeTimer -= dt
                if (sd.smokeTimer <= 0f) {
                    sd.smokeTimer = 0.14f
                    particles.add(
                        Particle(
                            x = sd.x + rnd(-4f, 4f), y = sd.y + rnd(-4f, 4f), z = sd.z + 26f,
                            vx = rnd(-7f, 7f), vy = rnd(-7f, 7f), vz = rnd(68f, 92f),
                            size = 11f, life = 2.2f, maxLife = 2.2f,
                            r = 0.98f, g = 0.22f, b = 0.18f, gravity = 0f, groundY = sd.z,
                        )
                    )
                }
                for (q0 in players) {
                    if (!q0.dead && !sd.opened && hypot(q0.x - sd.x, q0.y - sd.y) < 42f && abs(q0.py - sd.z) < 28f) {
                        sd.opened = true
                        pickups.add(Pickup(sd.x + 28f, sd.y, terrainHeight(sd.x + 28f, sd.y) + 4f, "w4", true))
                        pickups.add(Pickup(sd.x - 28f, sd.y, terrainHeight(sd.x - 28f, sd.y) + 4f, "v3", true))
                        pickups.add(Pickup(sd.x, sd.y + 28f, terrainHeight(sd.x, sd.y + 28f) + 4f, "h3", true))
                        if (q0.isPlayer) {
                            soundEngine.playTone(620f, 980f, 0.1f, 0.12f)
                            showToast("SUPPLY DROP OPENED!")
                        }
                    }
                }
            }
        }

        // Developer Free-Cam flight OR Player movement & vehicle driving
        if (freeCamEnabled) {
            firing = false
            p.moveBlend += (0f - p.moveBlend) * min(1f, 10f * dt)
            if (!bagOpen && !devMapOpen) {
                var sx = moveX
                var sy = moveY
                if (keyA) sx -= 1f
                if (keyD) sx += 1f
                if (keyW) sy -= 1f
                if (keyS) sy += 1f
                val ml = hypot(sx, sy)
                if (ml > 1f) { sx /= ml; sy /= ml }
                if (keyLeft) freeCamAng -= 2.2f * dt
                if (keyRight) freeCamAng += 2.2f * dt
                if (keyUp) freeCamPitch = (freeCamPitch + 1.4f * dt).coerceIn(-1.45f, 1.45f)
                if (keyDown) freeCamPitch = (freeCamPitch - 1.4f * dt).coerceIn(-1.45f, 1.45f)

                var altIn = freeCamAltInput
                if (keySpace) altIn += 1f
                altIn = altIn.coerceIn(-1f, 1f)

                val cosP = cos(freeCamPitch)
                val fx = cos(freeCamAng) * cosP
                val fy = sin(freeCamPitch)
                val fz = sin(freeCamAng) * cosP
                val rx = -sin(freeCamAng)
                val rz = cos(freeCamAng)

                val fwd = -sy
                val maxSpd = 260f * freeCamSpeedMul()
                val tvx = (fx * fwd + rx * sx) * maxSpd
                val tvy = (fy * fwd + altIn) * maxSpd
                val tvz = (fz * fwd + rz * sx) * maxSpd

                val accel = min(1f, 9.5f * dt)
                freeCamVx += (tvx - freeCamVx) * accel
                freeCamVy += (tvy - freeCamVy) * accel
                freeCamVz += (tvz - freeCamVz) * accel

                freeCamX = (freeCamX + freeCamVx * dt).coerceIn(-400f, GameConst.MAP + 400f)
                freeCamZ = (freeCamZ + freeCamVz * dt).coerceIn(-400f, GameConst.MAP + 400f)
                val groundBelow = terrainHeight(
                    freeCamX.coerceIn(0f, GameConst.MAP),
                    freeCamZ.coerceIn(0f, GameConst.MAP),
                )
                freeCamY = (freeCamY + freeCamVy * dt).coerceIn(groundBelow + 5f, 3800f)
            } else {
                val damp = max(0f, 1f - min(1f, 10f * dt))
                freeCamVx *= damp; freeCamVy *= damp; freeCamVz *= damp
            }
        } else if (!p.dead && !bagOpen && !devMapOpen) {
            val ox = p.x; val oy = p.y
            var sx = moveX; var sy = moveY
            if (keyA) sx -= 1f
            if (keyD) sx += 1f
            if (keyW) sy -= 1f
            if (keyS) sy += 1f
            if (keyLeft) p.ang -= 2.2f * dt
            if (keyRight) p.ang += 2.2f * dt
            if (keyUp) p.pitch = min(0.68f, p.pitch + 1.4f * dt)
            val minKeyPitch = if (p.inPlane || p.parachuting) -1.18f else -0.78f
            if (keyDown) p.pitch = max(minKeyPitch, p.pitch - 1.4f * dt)
            if (p.landingRollT > 0f) p.landingRollT = max(0f, p.landingRollT - dt)

            val v = p.vehicle
            if (p.inPlane) {
                soundEngine.updateEngineSound(false, 0f, 0)
                firing = false; sprinting = false; scoped = false
                p.moveBlend = 0f
                p.airBlend = 1f
                p.landTargetX = plane.x
                p.landTargetY = plane.y
                if (keySpace) ejectCombatantFromPlane(p)
            } else if (p.parachuting) {
                soundEngine.updateEngineSound(false, 0f, 0)
                firing = false; sprinting = false; scoped = false
                val ml = hypot(sx, sy)
                if (ml > 1f) { sx /= ml; sy /= ml }
                val groundHere = terrainHeight(p.x, p.y)
                val agl = max(0f, p.py - groundHere)
                if (!p.parachuteOpen && agl <= 240f) {
                    p.parachuteOpen = true
                    p.diving = false
                    diveHeld = false
                    soundEngine.playParachuteOpen()
                    showToast("CHUTE OPENED · FLARE ON LAND")
                }
                val targetChute = if (p.parachuteOpen) 1f else 0f
                p.chuteOpenBlend += (targetChute - p.chuteOpenBlend) * min(1f, 5.2f * dt)

                // Hold Dive button or pitch down + steer forward to dive steeply; neutral glides flatter
                val diveAmt = if (!p.parachuteOpen) {
                    if (diveHeld) {
                        1f
                    } else {
                        (((-p.pitch - 0.28f) / 0.68f).coerceIn(0f, 1f) * max(0.35f, -sy)).coerceIn(0f, 1f)
                    }
                } else {
                    diveHeld = false
                    0f
                }
                p.diving = !p.parachuteOpen && diveAmt > 0.35f
                p.diveBlend += (diveAmt - p.diveBlend) * min(1f, 7.5f * dt)

                val glideSpd = if (p.parachuteOpen) {
                    // Faster canopy glide with slight slowdown during final touchdown flare
                    if (agl < 95f) 265f else 365f
                } else {
                    310f - diveAmt * 85f
                }
                val targetFall = if (p.parachuteOpen) {
                    if (agl < 100f) {
                        val tFlare = (agl / 100f).coerceIn(0f, 1f)
                        28f + tFlare * 40f
                    } else 68f
                } else {
                    84f + diveAmt * 121f
                }
                val vyEase = min(1f, when {
                    p.parachuteOpen -> 5.2f * dt
                    diveAmt > 0.35f -> 5.0f * dt
                    else -> 3.2f * dt
                })
                p.vy += (-targetFall - p.vy) * vyEase

                val fwdIn = if (ml < 0.08f) 0.32f else -sy
                val fx2 = cos(p.ang); val fz2 = sin(p.ang)
                var tvx = (fx2 * fwdIn - fz2 * sx) * glideSpd
                var tvz = (fz2 * fwdIn + fx2 * sx) * glideSpd
                // Gently nudge back inside the island coastline so players don't accidentally land off-shore
                val borderPad = 460f
                if (p.x < borderPad) tvx += ((borderPad - p.x) / borderPad) * 180f
                else if (p.x > GameConst.MAP - borderPad) tvx -= ((p.x - (GameConst.MAP - borderPad)) / borderPad) * 180f
                if (p.y < borderPad) tvz += ((borderPad - p.y) / borderPad) * 180f
                else if (p.y > GameConst.MAP - borderPad) tvz -= ((p.y - (GameConst.MAP - borderPad)) / borderPad) * 180f

                val hEase = min(1f, if (p.parachuteOpen) 4.5f * dt else 3.4f * dt)
                p.glideVx += (tvx - p.glideVx) * hEase
                p.glideVz += (tvz - p.glideVz) * hEase
                p.x = (p.x + p.glideVx * dt).coerceIn(120f, GameConst.MAP - 120f)
                p.y = (p.y + p.glideVz * dt).coerceIn(120f, GameConst.MAP - 120f)
                p.py += p.vy * dt
                p.moveBlend = 0f
                p.airBlend = 1f

                // Predict touchdown point along current trajectory for the 3D landing marker
                val estFall = max(16f, -p.vy)
                val estTime = (agl / estFall).coerceIn(0f, 9f)
                p.landTargetX = (p.x + p.glideVx * estTime).coerceIn(140f, GameConst.MAP - 140f)
                p.landTargetY = (p.y + p.glideVz * estTime).coerceIn(140f, GameConst.MAP - 140f)

                val fl = floorAt(p.x, p.y, p.py)
                if (p.py <= fl + 2f) {
                    p.py = fl
                    p.vy = 0f
                    p.glideVx = 0f
                    p.glideVz = 0f
                    p.parachuting = false
                    p.parachuteOpen = false
                    p.diving = false
                    p.diveBlend = 0f
                    diveHeld = false
                    p.chuteOpenBlend = 0f
                    p.airBlend = 0f
                    p.pitch = p.pitch.coerceIn(-0.78f, 0.68f)
                    resolve(p)
                    val safeFl = floorAt(p.x, p.y, p.py + 6f)
                    p.py = safeFl
                    p.landingRollT = 0.42f
                    p.landImpact = 1.0f
                    shake = max(shake, 1.6f)
                    burst(p.x, p.y, safeFl + 4f, 12, 0.72f, 0.65f, 0.50f, 75f, soft = true, grow = 18f)
                    soundEngine.playFootstep(0f, 0.14f, surfaceAt(p.x, p.y, safeFl))
                    showToast("TOUCHDOWN!")
                }
            } else if (v != null) {
                val th = -sy
                val ts = when {
                    th > 0.08f -> th * v.kind.maxSpeed
                    th < -0.08f -> th * v.kind.maxSpeed * 0.45f
                    else -> 0f
                }
                v.speed += (ts - v.speed) * min(1f, 3.2f * dt)
                if (abs(v.speed) > 6f) {
                    val steer = when (v.kind) {
                        VehicleKind.MULE -> 2.75f
                        VehicleKind.BUGGY -> 2.15f
                        VehicleKind.KORA -> 1.95f
                    }
                    v.ang += sx * steer * dt * if (v.speed >= 0f) 1f else -1f
                }
                v.steerAng += ((-sx * 0.42f) - v.steerAng) * min(1f, 8f * dt)
                val fx = cos(v.ang); val fy = sin(v.ang)
                v.vx += (fx * v.speed - v.vx) * min(1f, 7.2f * dt)
                v.vy += (fy * v.speed - v.vy) * min(1f, 7.2f * dt)
                v.x = (v.x + v.vx * dt).coerceIn(60f, GameConst.MAP - 60f)
                v.y = (v.y + v.vy * dt).coerceIn(60f, GameConst.MAP - 60f)
                val wheelRad = when (v.kind) {
                    VehicleKind.BUGGY -> 10.5f
                    VehicleKind.MULE -> 8.5f
                    VehicleKind.KORA -> 8.2f
                }
                v.wheelSpin += (v.speed * dt) / wheelRad
                resolveVehicle(v)
                updateVehicleSuspension(v, dt, sx)
                val engineKindIdx = when (v.kind) {
                    VehicleKind.KORA -> 0
                    VehicleKind.BUGGY -> 1
                    VehicleKind.MULE -> 2
                }
                val spdRatio = (abs(v.speed) / v.kind.maxSpeed).coerceIn(0f, 1.2f)
                soundEngine.updateEngineSound(true, spdRatio, engineKindIdx)
                if (abs(v.speed) > 130f && ((v.speed > 0f && th < -0.25f) || (v.speed < 0f && th > 0.25f))) {
                    soundEngine.playVehicleBrake(spdRatio)
                }
                val dustChance = if (config.graphicsQuality == GraphicsQuality.LOW) 0.22f else 0.52f
                if (abs(v.speed) > 55f && Random.nextFloat() < dustChance) {
                    val rx = -fy; val rz = fx
                    val wheelOffsets = if (v.kind == VehicleKind.MULE) floatArrayOf(0f) else floatArrayOf(-17f, 17f)
                    val maxP = when (config.graphicsQuality) {
                        GraphicsQuality.LOW -> 90
                        GraphicsQuality.MEDIUM -> 160
                        GraphicsQuality.HIGH -> 240
                    }
                    for (wo in wheelOffsets) {
                        if (particles.size >= maxP) break
                        val dx = v.x - fx * 30f + rx * wo
                        val dy = v.y - fy * 30f + rz * wo
                        val dustZ = terrainHeight(dx, dy) + 3f
                        particles.add(
                            Particle(
                                x = dx, y = dy, z = dustZ,
                                vx = -fx * 18f + rnd(-16f, 16f), vy = -fy * 18f + rnd(-16f, 16f),
                                vz = rnd(14f, 34f) + spdRatio * 18f,
                                size = 8f + spdRatio * 5f, life = 0.72f, maxLife = 0.72f,
                                r = 0.74f, g = 0.65f, b = 0.50f, gravity = 8f, groundY = dustZ - 3f,
                                soft = true, grow = 16f,
                            )
                        )
                    }
                }
                if (abs(v.speed) > 140f) {
                    for (j in 1 until players.size) {
                        val e = players[j]
                        if (!e.dead && hypot(e.x - v.x, e.y - v.y) < v.kind.radius + e.r + 8f) {
                            hurt(e, 75f, p, false, v.kind.label)
                            e.x += fx * 40f; e.y += fy * 40f
                            shake = 5.5f
                        }
                    }
                }
                p.x = v.x; p.y = v.y; p.py = terrainHeight(v.x, v.y) + 10f; p.ang = v.ang
            } else {
                soundEngine.updateEngineSound(false, 0f, 0)
                val ml = hypot(sx, sy)
                if (ml > 1f) { sx /= ml; sy /= ml }
                sprinting = sy < -0.82f && !crouch && !scoped
                val speed = when {
                    crouch -> 78f
                    scoped -> 86f
                    sprinting -> 182f
                    else -> 128f
                }
                val fx2 = cos(p.ang); val fz2 = sin(p.ang)
                val mx = fx2 * -sy - fz2 * sx
                val my = fz2 * -sy + fx2 * sx
                p.x += mx * speed * dt
                p.y += my * speed * dt
                resolve(p)
                val fl = floorAt(p.x, p.y, p.py)
                if (p.vy == 0f && p.py > fl && p.py - fl < 18f) {
                    p.py = fl
                } else if (p.py > fl || p.vy != 0f) {
                    val prevVy = p.vy
                    p.vy -= GameConst.GRAVITY * dt
                    p.py += p.vy * dt
                    if (p.py <= fl) {
                        if (prevVy < -140f) {
                            val imp = ((-prevVy - 100f) / 260f).coerceIn(0.35f, 1.0f)
                            p.landImpact = imp
                            shake = max(shake, imp * 1.1f)
                            if (config.graphicsQuality != GraphicsQuality.LOW && particles.size < 160) {
                                burst(p.x, p.y, fl + 3f, if (imp > 0.7f) 8 else 5, 0.72f, 0.66f, 0.54f, 48f * imp, soft = true, grow = 15f)
                            }
                            soundEngine.playFootstep(0f, 0.08f + imp * 0.06f, surfaceAt(p.x, p.y, fl))
                        }
                        p.py = fl
                        p.vy = 0f
                    }
                }
                p.crouch = crouch
                val moveLen = hypot(mx, my)
                val targetMove = when {
                    moveLen < 0.08f -> 0f
                    sprinting -> 1.0f
                    crouch -> 0.45f
                    else -> min(1f, moveLen) * 0.72f
                }
                p.moveBlend += (targetMove - p.moveBlend) * min(1f, 10f * dt)
                val targetSprint = if (sprinting && moveLen > 0.25f) 1f else 0f
                p.sprintBlend += (targetSprint - p.sprintBlend) * min(1f, 9f * dt)
                p.swimming = terrainHeight(p.x, p.y) <= 16f && p.py <= 20f && !p.parachuting && !p.inPlane
                val targetAir = if (!p.swimming && p.py > fl + 3f) 1f else 0f
                p.airBlend += (targetAir - p.airBlend) * min(1f, 12f * dt)
                p.fireCdMs -= dt * 1000f
                if ((firing || keySpace) && p.currentWeapon().automatic && p.fireCdMs <= 0f && p.reloadMsLeft <= 0f) {
                    fireWeapon(p, p.ang, p.pitch)
                    p.fireCdMs = p.currentWeapon().rateMs
                }
                p.stepPhase += moveLen * (speed / 118f) * dt * 8.5f
                val stepCycle = (p.stepPhase / 3.14159f).toInt()
                if (moveLen > 0.15f && p.py <= fl + 2f && stepCycle != p.lastStepCycle) {
                    p.lastStepCycle = stepCycle
                    val stepVol = when { crouch -> 0.03f; sprinting -> 0.085f; else -> 0.055f }
                    soundEngine.playFootstep(0f, stepVol, surfaceAt(p.x, p.y, fl))
                    if (!crouch && config.graphicsQuality != GraphicsQuality.LOW && particles.size < 160) {
                        val side = if (stepCycle % 2 == 0) 4.5f else -4.5f
                        val px = p.x - sin(p.ang) * side
                        val py = p.y + cos(p.ang) * side
                        particles.add(
                            Particle(
                                x = px, y = py, z = fl + 3f,
                                vx = rnd(-18f, 18f), vy = rnd(-18f, 18f), vz = rnd(14f, 30f),
                                size = if (sprinting) rnd(8f, 13f) else rnd(5f, 9f),
                                life = 0.42f, maxLife = 0.42f,
                                r = 0.72f, g = 0.66f, b = 0.54f,
                                gravity = -10f, groundY = fl, soft = true, grow = 18f,
                            )
                        )
                    }
                }
            }
            distTraveled += hypot(p.x - ox, p.y - oy)
        }

        // Continuous stereo ambience (airplane flyover/cabin, free-fall wind, storm wall wind)
        run {
            val plnGain: Float
            val plnPan: Float
            if (p.inPlane) {
                plnGain = 0.85f
                plnPan = 0f
            } else if (plane.active) {
                val sp = SoundEngine.spatialize(p.x, p.y, p.ang, plane.x, plane.y, 3800f)
                plnGain = sp.gain * 0.78f
                plnPan = sp.pan
            } else {
                plnGain = 0f
                plnPan = 0f
            }
            val windGain: Float
            val windBright: Float
            if (p.parachuting) {
                val fallSpd = abs(p.vy)
                if (p.parachuteOpen) {
                    windGain = (0.20f + (fallSpd / 130f) * 0.24f).coerceIn(0.18f, 0.46f)
                    windBright = 0.36f
                } else {
                    val norm = ((fallSpd - 30f) / 175f).coerceIn(0f, 1f)
                    windGain = 0.28f + norm * 0.68f
                    windBright = 0.45f + norm * 0.55f
                }
            } else {
                windGain = 0f
                windBright = 0.3f
            }
            val distFromZone = hypot(p.x - zone.x, p.y - zone.y) - zone.r
            val stormGain = when {
                p.inPlane -> 0f
                distFromZone > 0f -> (0.58f + (distFromZone / 900f) * 0.42f).coerceIn(0.58f, 1.0f)
                distFromZone > -420f -> ((distFromZone + 420f) / 420f) * 0.34f
                else -> 0f
            }
            soundEngine.updateAmbience(plnGain, plnPan, windGain, windBright, stormGain)
        }

        // Bot AI
        val diff = config.diff
        for (i in 1 until players.size) {
            val b = players[i]
            if (b.dead || b.inPlane) continue
            if (b.parachuting) {
                val gHere = terrainHeight(b.x, b.y)
                val bAgl = max(0f, b.py - gHere)
                if (!b.parachuteOpen && bAgl <= 240f) b.parachuteOpen = true
                b.chuteOpenBlend += ((if (b.parachuteOpen) 1f else 0f) - b.chuteOpenBlend) * min(1f, 5.2f * dt)
                val dxT = b.dropTargetX - b.x
                val dyT = b.dropTargetY - b.y
                val dT = hypot(dxT, dyT)
                val glide = if (b.parachuteOpen) (if (bAgl < 90f) 255f else 355f) else 310f
                val targetFall = if (b.parachuteOpen) {
                    if (bAgl < 95f) 28f + (bAgl / 95f) * 40f else 68f
                } else 96f
                b.vy += (-targetFall - b.vy) * min(1f, if (b.parachuteOpen) 5.0f * dt else 3.8f * dt)
                if (dT > 24f) {
                    val nx = dxT / dT; val ny = dyT / dT
                    b.glideVx += (nx * glide - b.glideVx) * min(1f, 3.2f * dt)
                    b.glideVz += (ny * glide - b.glideVz) * min(1f, 3.2f * dt)
                    b.x = (b.x + b.glideVx * dt).coerceIn(120f, GameConst.MAP - 120f)
                    b.y = (b.y + b.glideVz * dt).coerceIn(120f, GameConst.MAP - 120f)
                    b.ang = atan2(ny, nx)
                }
                b.py += b.vy * dt
                b.airBlend = 1f
                b.moveBlend = 0f
                val bfl = floorAt(b.x, b.y, b.py)
                if (b.py <= bfl + 2f) {
                    b.py = bfl
                    b.vy = 0f
                    b.glideVx = 0f
                    b.glideVz = 0f
                    b.parachuting = false
                    b.parachuteOpen = false
                    b.chuteOpenBlend = 0f
                    b.airBlend = 0f
                    resolve(b)
                    b.py = floorAt(b.x, b.y, b.py + 6f)
                }
                continue
            }
            b.fireCdMs -= dt * 1000f
            var best: Combatant? = null
            var bestD = 460f
            for (o in players) {
                if (o === b || o.dead || o.inPlane || o.parachuting) continue
                val ox = o.x - b.x
                if (abs(ox) >= bestD) continue
                val oy = o.y - b.y
                if (abs(oy) >= bestD) continue
                val d = hypot(ox, oy)
                if (d < bestD) { bestD = d; best = o }
            }
            val inZ = hypot(b.x - zone.x, b.y - zone.y) < zone.r - 90f
            var bmx = 0f; var bmy = 0f
            if (best != null) {
                val ba = atan2(best.y - b.y, best.x - b.x)
                b.ang = ba
                b.pitch = atan2(best.py + 22f - (b.py + 24f), max(16f, bestD)).coerceIn(-0.6f, 0.6f)
                when {
                    bestD > 250f -> { bmx = cos(ba); bmy = sin(ba) }
                    bestD < 115f -> { bmx = -cos(ba); bmy = -sin(ba) }
                    else -> {
                        if (Random.nextFloat() < 0.015f) b.strafeDir = -b.strafeDir
                        bmx = -sin(ba) * b.strafeDir
                        bmy = cos(ba) * b.strafeDir
                    }
                }
                if (!inZ) {
                    val za = atan2(zone.y - b.y, zone.x - b.x)
                    bmx = bmx * 0.35f + cos(za) * 0.85f
                    bmy = bmy * 0.35f + sin(za) * 0.85f
                }
                val bw = b.currentWeapon()
                if (b.fireCdMs <= 0f && b.reloadMsLeft <= 0f && bestD < bw.range * 0.92f &&
                    hasLineOfSight(b.x, b.y, b.py + 24f, best.x, best.y, best.py + 22f)
                ) {
                    fireWeapon(b, ba + rnd(-diff.aimErr, diff.aimErr), b.pitch + rnd(-0.08f, 0.08f))
                    b.fireCdMs = bw.rateMs * diff.rateMult * rnd(1.2f, 1.7f)
                }
            } else {
                b.wanderTimer -= dt
                if (!inZ) {
                    b.wanderX = zone.nextX; b.wanderY = zone.nextY
                } else if (b.wanderTimer <= 0f) {
                    b.wanderTimer = 4f
                    val ra = rnd(0f, 6.2832f); val rr = rnd(0f, zone.r * 0.7f)
                    b.wanderX = zone.x + cos(ra) * rr
                    b.wanderY = zone.y + sin(ra) * rr
                }
                val dd = hypot(b.wanderX - b.x, b.wanderY - b.y)
                if (dd > 16f) {
                    bmx = (b.wanderX - b.x) / dd
                    bmy = (b.wanderY - b.y) / dd
                    b.ang = atan2(bmy, bmx)
                }
            }
            b.x += bmx * 102f * dt
            b.y += bmy * 102f * dt
            val bMove = hypot(bmx, bmy)
            b.moveBlend += (min(1f, bMove) * 0.72f - b.moveBlend) * min(1f, 8f * dt)
            val bSprint = if (best != null && bestD > 250f && bMove > 0.4f) 0.7f else 0f
            b.sprintBlend += (bSprint - b.sprintBlend) * min(1f, 7f * dt)
            b.swimming = terrainHeight(b.x, b.y) <= 16f && b.py <= 20f && !b.parachuting && !b.inPlane
            b.airBlend += (0f - b.airBlend) * min(1f, 10f * dt)
            b.stepPhase += bMove * dt * 8.2f
            resolve(b)
            val bfl = floorAt(b.x, b.y, b.py)
            if (b.py <= bfl + 14f) b.py = bfl else b.py = max(bfl, b.py - 320f * dt)
            if (bMove > 0.2f && !p.dead && botStepCd <= 0f) {
                val bStep = (b.stepPhase / 3.14159f).toInt()
                val dp = hypot(b.x - p.x, b.y - p.y)
                if (bStep != b.lastStepCycle && dp < 420f) {
                    b.lastStepCycle = bStep
                    val sp = SoundEngine.spatialize(p.x, p.y, p.ang, b.x, b.y, 420f)
                    soundEngine.playFootstep(sp.pan, sp.gain * 0.14f, surfaceAt(b.x, b.y, b.py))
                    botStepCd = 0.24f
                }
            }
        }

        // Reloads, animation timers, & pickups
        for (q in players) {
            if (q.dead) {
                if (q.deathAnim < 1f) q.deathAnim = min(1f, q.deathAnim + dt * 1.45f)
                if (q.deathStayT > 0f) q.deathStayT = max(0f, q.deathStayT - dt)
                continue
            }
            // Smooth angular turn rate for lean-into-turn animation
            var dAng = q.ang - q.prevAng
            while (dAng > 3.1415927f) dAng -= 6.2831855f
            while (dAng < -3.1415927f) dAng += 6.2831855f
            q.prevAng = q.ang
            val instTurn = (dAng / max(0.004f, dt)).coerceIn(-6f, 6f)
            q.turnRate += (instTurn - q.turnRate) * min(1f, 10f * dt)

            q.hitFlash = max(0f, q.hitFlash - dt)
            q.muzzleFlash = max(0f, q.muzzleFlash - dt)
            q.recoilAnim = max(0f, q.recoilAnim - dt * 6.8f)
            q.equipAnim = max(0f, q.equipAnim - dt * 3.1f)
            if (q.throwAnim > 0f) q.throwAnim = max(0f, q.throwAnim - dt * 1.85f)
            if (q.landImpact > 0f) q.landImpact = max(0f, q.landImpact - dt * 2.4f)
            if (q.emoteTimer > 0f) {
                q.emoteTimer = if (q.moveBlend > 0.45f || q.airBlend > 0.25f) 0f else max(0f, q.emoteTimer - dt)
            }
            q.minimapBlip = max(0f, q.minimapBlip - dt)
            if (q.reloadMsLeft > 0f) {
                q.reloadMsLeft -= dt * 1000f
                if (q.reloadMsLeft <= 0f) {
                    val w = q.currentWeapon()
                    val take = min(w.magSize - q.mag[w.id], q.reserveAmmo)
                    q.mag[w.id] += take
                    q.reserveAmmo -= take
                    q.reloadMsLeft = 0f
                    if (q.isPlayer && take > 0) soundEngine.playReloadDone()
                }
            }
            if (q.inPlane || q.parachuting) continue
            for (k in pickups.lastIndex downTo 0) {
                val it = pickups[k]
                if (abs(q.x - it.x) > 38f || abs(q.y - it.y) > 38f || abs(q.py - it.z) > 30f || hypot(q.x - it.x, q.y - it.y) > q.r + 20f) continue
                var took = false
                when {
                    it.type == "med" && q.medkits < 6 -> { q.medkits++; took = true }
                    it.type == "am" && q.reserveAmmo < 300 -> { q.reserveAmmo = min(300, q.reserveAmmo + it.amount); took = true }
                    it.type == "fr" && q.frags < 5 -> { q.frags++; took = true }
                    it.type == "v1" && q.armor < 35f -> { q.vestTier = 1; q.armor = 40f; took = true }
                    it.type == "v2" && q.armor < 65f -> { q.vestTier = 2; q.armor = 70f; took = true }
                    it.type == "v3" && q.armor < 95f -> { q.vestTier = 3; q.armor = 100f; took = true }
                    it.type == "h2" && q.helmetTier < 2 -> { q.helmetTier = 2; took = true }
                    it.type == "h3" && q.helmetTier < 3 -> { q.helmetTier = 3; took = true }
                    it.type.startsWith("w") -> {
                        val wi = it.type.substring(1).toInt()
                        if (q.slot0 != wi && q.slot1 != wi) {
                            if (q.slot1 < 0) {
                                q.slot1 = wi; q.activeSlot = 1; q.equipAnim = 1.0f; took = true
                            } else if (q.isPlayer && wi > q.currentWeapon().id) {
                                if (q.activeSlot == 0) q.slot0 = wi else q.slot1 = wi
                                q.equipAnim = 1.0f
                                took = true
                            }
                        } else {
                            q.reserveAmmo = min(300, q.reserveAmmo + WEAPONS[wi].magSize)
                            took = true
                        }
                    }
                }
                if (took) {
                    pickups.removeAt(k)
                    if (q.isPlayer) {
                        soundEngine.playTone(620f, 980f, 0.06f, 0.09f)
                        val label = when {
                            it.type.startsWith("w") -> WEAPONS[it.type.substring(1).toInt()].fullName
                            it.type == "am" -> "${it.amount} AMMO"
                            else -> it.type.uppercase()
                        }
                        showToast("+ $label")
                    }
                }
            }
        }

        // Bullets
        for (i in bullets.lastIndex downTo 0) {
            val bu = bullets[i]
            bu.prevX = bu.x; bu.prevY = bu.y; bu.prevZ = bu.z
            val dx = bu.vx * dt; val dy = bu.vy * dt; val dz = bu.vz * dt
            bu.x += dx; bu.y += dy; bu.z += dz
            bu.life -= hypot3(dx, dy, dz)
            var gone = bu.life <= 0f || bu.x < 0f || bu.y < 0f || bu.x > GameConst.MAP || bu.y > GameConst.MAP
            if (!gone) {
                val sparkCount = if (config.graphicsQuality == GraphicsQuality.LOW) 2 else 5
                val groundZ = terrainHeight(bu.x, bu.y)
                if (bu.z < groundZ) {
                    burst(bu.x, bu.y, groundZ + 2f, 2, 0.68f, 0.60f, 0.46f, 65f, soft = true, grow = 16f)
                    burst(bu.x, bu.y, groundZ + 3f, sparkCount, 1.0f, 0.84f, 0.36f, 165f, soft = false)
                    val sp = SoundEngine.spatialize(p.x, p.y, p.ang, bu.x, bu.y, 520f)
                    if (sp.gain > 0.08f) soundEngine.playBulletImpact(sp.pan, sp.gain * 0.52f)
                    gone = true
                } else if (hitsSolid(bu.x, bu.y, bu.z)) {
                    // Bullet impact sparks + soft concrete/dust smoke puff
                    burst(bu.x - dx * 0.4f, bu.y - dy * 0.4f, bu.z - dz * 0.4f, sparkCount + 1, 1.0f, 0.82f, 0.28f, 185f, soft = false)
                    burst(bu.x - dx * 0.5f, bu.y - dy * 0.5f, bu.z - dz * 0.5f, 2, 0.76f, 0.74f, 0.70f, 44f, soft = true, grow = 20f)
                    val sp = SoundEngine.spatialize(p.x, p.y, p.ang, bu.x, bu.y, 520f)
                    if (sp.gain > 0.08f) soundEngine.playBulletImpact(sp.pan, sp.gain * 0.68f)
                    gone = true
                }
            }
            if (!gone) {
                for (t in players) {
                    if (t.dead || t.inPlane || t === bu.owner) continue
                    val hitR = t.r + 7f
                    val segX = bu.x - bu.prevX
                    val segY = bu.y - bu.prevY
                    val segLenSq = segX * segX + segY * segY
                    val u = if (segLenSq > 1e-4f) {
                        (((t.x - bu.prevX) * segX + (t.y - bu.prevY) * segY) / segLenSq).coerceIn(0f, 1f)
                    } else 1f
                    val cx = bu.prevX + segX * u
                    val cy = bu.prevY + segY * u
                    val tx = cx - t.x
                    if (abs(tx) >= hitR) continue
                    val ty = cy - t.y
                    if (abs(ty) >= hitR) continue
                    val cz = bu.prevZ + (bu.z - bu.prevZ) * u
                    val bh = if (t.crouch) 30f else 43f
                    if (cz >= t.py - 6f && cz <= t.py + bh + 6f && hypot(tx, ty) < hitR) {
                        val hs = cz >= t.py + if (t.crouch) 22f else 31f
                        hurt(t, if (hs) bu.damage * bu.headMult else bu.damage, bu.owner, hs, WEAPONS[bu.weaponId.coerceIn(0, WEAPONS.lastIndex)].shortName)
                        burst(cx, cy, cz, if (hs) 9 else 5, if (hs) 1f else 0.92f, if (hs) 0.78f else 0.18f, 0.18f, 115f)
                        gone = true
                        break
                    }
                }
            }
            if (gone) bullets.removeAt(i)
        }

        // Grenades
        for (i in grenades.lastIndex downTo 0) {
            val gr = grenades[i]
            gr.fuse -= dt
            gr.vz -= 540f * dt
            gr.x += gr.vx * dt
            gr.y += gr.vy * dt
            gr.z += gr.vz * dt
            val gfl = floorAt(gr.x, gr.y, gr.z)
            if (gr.z < gfl + 4f) {
                gr.z = gfl + 4f
                gr.vz = -gr.vz * 0.42f
                gr.vx *= 0.65f
                gr.vy *= 0.65f
            }
            if (gr.fuse <= 0f) {
                val sp = SoundEngine.spatialize(p.x, p.y, p.ang, gr.x, gr.y, 1100f)
                soundEngine.playBoom(sp.pan, max(0.18f, sp.gain))
                burst(gr.x, gr.y, gr.z + 8f, 26, 1f, 0.56f, 0.14f, 220f)
                burst(gr.x, gr.y, gr.z + 14f, 16, 0.35f, 0.32f, 0.30f, 120f)
                for (gq in players) {
                    val gd = hypot(gq.x - gr.x, gq.y - gr.y)
                    if (!gq.dead && !gq.inPlane && gd < 215f) {
                        hurt(gq, 115f * (1f - gd / 215f), gr.owner, false, "FRAG")
                    }
                }
                shake = 9f
                grenades.removeAt(i)
            }
        }

        // Feed & floating damage numbers
        for (i in feed.lastIndex downTo 0) {
            val f = feed[i]
            f.ttl -= dt
            if (f.ttl <= 0f) feed.removeAt(i)
        }
        for (i in damageNumbers.lastIndex downTo 0) {
            val dn = damageNumbers[i]
            dn.life -= dt
            dn.z += 38f * dt
            if (dn.life <= 0f) damageNumbers.removeAt(i)
        }
    }

    fun snapshot(): GameHudSnapshot = synchronized(lock) {
        val p = player ?: return@synchronized GameHudSnapshot(phase = phase)
        val w0 = WEAPONS[p.slot0]
        val w1 = if (p.slot1 >= 0) WEAPONS[p.slot1] else null
        val curW = p.currentWeapon()
        val reloadProg = if (p.reloadMsLeft > 0f) (1f - p.reloadMsLeft / curW.reloadMs).coerceIn(0f, 1f) else -1f
        val left = max(0, kotlin.math.ceil((if (zone.shrinking) GameConst.ZONE_SHRINK else GameConst.ZONE_HOLD) - zone.timer).toInt())
        val outZ = !p.dead && hypot(p.x - zone.x, p.y - zone.y) > zone.r
        val nv = if (p.vehicle == null) nearestVehicle(p, 118f) else null
        val activeAng = if (freeCamEnabled) freeCamAng else p.ang
        val activeX = if (freeCamEnabled) freeCamX else p.x
        val activeY = if (freeCamEnabled) freeCamZ else p.y
        val heading = ((activeAng * 57.2958f) + 360f) % 360f
        val safeBearing = ((atan2(zone.nextY - activeY, zone.nextX - activeX) * 57.2958f) + 360f) % 360f

        val projectedDmg = if (phase == GamePhase.PLAY) {
            val m = lastVp
            damageNumbers.mapNotNull { dn ->
                val cx = m[0] * dn.x + m[4] * dn.z + m[8] * dn.y + m[12]
                val cy = m[1] * dn.x + m[5] * dn.z + m[9] * dn.y + m[13]
                val cw = m[3] * dn.x + m[7] * dn.z + m[11] * dn.y + m[15]
                if (cw <= 0.1f) null
                else ScreenDamageNumber(
                    xFrac = cx / cw * 0.5f + 0.5f,
                    yFrac = -cy / cw * 0.5f + 0.5f,
                    text = dn.text,
                    isHeadshot = dn.isHeadshot,
                    isArmor = dn.isArmor,
                    alpha = (dn.life / dn.maxLife).coerceIn(0f, 1f),
                )
            }
        } else emptyList()

        val projectedPickups = if (phase == GamePhase.PLAY && !p.dead && !p.inPlane && !p.parachuting && p.vehicle == null && !freeCamEnabled) {
            val m = lastVp
            val candidates = ArrayList<Pair<Float, ScreenPickupLabel>>(8)
            for (pk in pickups) {
                val dx = pk.x - p.x
                if (abs(dx) > 220f) continue
                val dy = pk.y - p.y
                if (abs(dy) > 220f || abs(pk.z - p.py) > 95f) continue
                val d = hypot(dx, dy)
                if (d > 220f) continue
                val pz = pk.z + 17f
                val cx = m[0] * pk.x + m[4] * pz + m[8] * pk.y + m[12]
                val cy = m[1] * pk.x + m[5] * pz + m[9] * pk.y + m[13]
                val cw = m[3] * pk.x + m[7] * pz + m[11] * pk.y + m[15]
                if (cw <= 0.1f) continue
                val xf = cx / cw * 0.5f + 0.5f
                val yf = -cy / cw * 0.5f + 0.5f
                if (xf !in 0.08f..0.92f || yf !in 0.12f..0.82f) continue
                val (title, countTxt) = when {
                    pk.type == "am" -> "AMMO" to "x${pk.amount}"
                    pk.type == "med" -> "MEDKIT" to "x${pk.amount}"
                    pk.type == "fr" -> "FRAG" to "x${pk.amount}"
                    pk.type.startsWith("w") -> {
                        val w = WEAPONS[pk.type.substring(1).toInt()]
                        w.shortName to "${pk.amount} RND"
                    }
                    pk.type.startsWith("v") -> "VEST L${pk.type.substring(1)}" to "ARMOR"
                    pk.type.startsWith("h") -> "HELM L${pk.type.substring(1)}" to "GEAR"
                    else -> pk.type.uppercase() to "x${pk.amount}"
                }
                val distM = (d / GameConst.UNITS_PER_METER).roundToInt().coerceAtLeast(1)
                candidates.add(d to ScreenPickupLabel(xf, yf, title, countTxt, pk.type == "am", distM))
            }
            candidates.sortedBy { it.first }.take(6).map { it.second }
        } else emptyList()

        val enemyDots = if (phase == GamePhase.PLAY) {
            players.mapNotNull { q ->
                if (q.dead || q.isPlayer) null
                else if (q.minimapBlip > 0f || hypot(q.x - p.x, q.y - p.y) < 340f) {
                    MinimapDot(q.x, q.y, q.minimapBlip > 0f)
                } else null
            }
        } else emptyList()

        minimapRefreshTimer -= 0.045f
        if (minimapRefreshTimer <= 0f || cachedMinimapVehicles.size != vehicles.size) {
            minimapRefreshTimer = 0.24f
            cachedMinimapVehicles = vehicles.map { MinimapDot(it.x, it.y) }
            cachedMinimapDrops = drops.filter { !it.opened }.map { MinimapDot(it.x, it.y) }
        }

        GameHudSnapshot(
            phase = phase,
            alive = alive,
            kills = p.kills,
            hp = max(0, p.hp.roundToInt()),
            maxHp = p.maxHp.roundToInt(),
            armor = p.armor.coerceIn(0f, 100f),
            vestTier = p.vestTier,
            helmetTier = p.helmetTier,
            medkits = p.medkits,
            frags = p.frags,
            reserveAmmo = p.reserveAmmo,
            slot0Name = w0.shortName,
            slot0Ammo = p.mag[w0.id],
            slot1Name = w1?.shortName,
            slot1Ammo = if (w1 != null) p.mag[w1.id] else 0,
            activeSlot = p.activeSlot,
            reloadProgress = reloadProg,
            zonePhase = zone.phaseIndex + 1,
            zoneSecondsLeft = left,
            zoneShrinking = zone.shrinking,
            outOfZone = outZ,
            headingDeg = heading,
            safeZoneBearingDeg = safeBearing,
            inVehicle = p.vehicle != null,
            canEnterVehicle = nv != null,
            vehicleLabel = p.vehicle?.kind?.label ?: nv?.kind?.label ?: "",
            vehicleSpeedKmh = p.vehicle?.let { (abs(it.speed) * 0.28f).roundToInt() } ?: 0,
            scoped = scoped,
            scopeLabel = curW.scopeLabel,
            crouch = crouch,
            emoting = p.emoteTimer > 0f,
            spread = spread,
            hitMarker = hitKind,
            hitMarkerAlpha = if (hitT > 0f) (hitT / hitMax).coerceIn(0f, 1f) else 0f,
            hurtAlpha = (hurtT * 2f).coerceIn(0f, 1f),
            hurtAngleDeg = hurtAng * 57.2958f,
            dangerAlpha = if (outZ) 0.85f else (hurtT * 1.1f).coerceIn(0f, 0.8f),
            banner = bannerText,
            toast = toastText,
            feed = feed.toList(),
            damageNumbers = projectedDmg,
            pickupLabels = projectedPickups,
            playerX = p.x,
            playerY = p.y,
            playerAng = p.ang,
            zoneX = zone.x,
            zoneY = zone.y,
            zoneR = zone.r,
            nextZoneX = zone.nextX,
            nextZoneY = zone.nextY,
            nextZoneR = zone.nextR,
            minimapHouses = cachedMinimapHouses,
            minimapVehicles = cachedMinimapVehicles,
            minimapDrops = cachedMinimapDrops,
            minimapEnemies = enemyDots,
            joystickActive = joyActive,
            joystickOriginX = joyOriginX,
            joystickOriginY = joyOriginY,
            joystickKnobX = joyKnobX,
            joystickKnobY = joyKnobY,
            freeCamEnabled = freeCamEnabled,
            freeCamX = freeCamX,
            freeCamY = freeCamY,
            freeCamZ = freeCamZ,
            freeCamAng = freeCamAng,
            freeCamSpeedIdx = freeCamSpeedIdx,
            result = lastResult,
            showTutorial = showTutorial,
            inPlane = p.inPlane,
            parachuting = p.parachuting,
            parachuteOpen = p.parachuteOpen,
            isDiving = p.parachuting && !p.parachuteOpen && p.diving,
            altitudeMeters = max(0, ((p.py - terrainHeight(p.x, p.y)) / 3.2f).roundToInt()),
            descentSpeedMps = max(0, (-p.vy / 3.2f).roundToInt()),
            autoChuteAltMeters = (240f / 3.2f).roundToInt(),
            dropMaxAltMeters = ((1680f - 120f) / 3.2f).roundToInt(),
            planeActive = plane.active,
            planeIsDrop = plane.isDropPlane,
            planeStartX = plane.startX,
            planeStartY = plane.startY,
            planeEndX = plane.endX,
            planeEndY = plane.endY,
            planeX = plane.x,
            planeY = plane.y,
            planeAng = plane.ang,
        )
    }
}
