package com.example

import android.content.Context
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.game.GameConfig
import com.example.game.GameEngine
import com.example.game.GameHudSnapshot
import com.example.game.GamePhase
import com.example.render.BattleGroundRenderer
import com.example.ui.components.ActionIcons
import com.example.ui.screens.HudOverlay
import com.example.ui.theme.BattleGroundTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected non-blank app_name", appName.isNotBlank())
    }

    @Test
    fun `main activity launches cleanly`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertTrue("Activity should not be finishing", !activity.isFinishing)
            }
        }
    }

    @Test
    fun `game engine builds world and steps with finite state`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = GameEngine(
            com.example.game.GamePreferences(context),
            com.example.game.SoundEngine(context),
        )
        engine.startMatch()
        repeat(15) {
            engine.step(0.016f)
        }
        val snap = engine.snapshot()
        val p = engine.player
        assertTrue("Houses should be generated", engine.houses.isNotEmpty())
        assertTrue("Huts should be generated", engine.huts.isNotEmpty())
        assertTrue("Trees should be generated", engine.trees.isNotEmpty())
        assertTrue("Zone radius must be finite and positive", snap.zoneR.isFinite() && snap.zoneR > 0f)
        assertTrue("Player HP must be in valid range", snap.hp in 0..100)
        assertTrue("Player must exist", p != null)
        assertTrue("Player coordinates must be finite", p!!.x.isFinite() && p.y.isFinite() && p.py.isFinite())
    }

    @Test
    fun `world shaders stay strictly within GLES2 varying limits and avoid dynamic uniform indexing`() {
        fun parseVaryings(src: String): Pair<Int, Set<String>> {
            val regex = Regex("""varying\s+(float|vec[234])\s+([^;]+);""")
            var vectors = 0
            val names = LinkedHashSet<String>()
            for (match in regex.findAll(src)) {
                val type = match.groupValues[1]
                val declNames = match.groupValues[2].split(",").map { it.trim() }.filter { it.isNotEmpty() }
                vectors += declNames.size
                for (name in declNames) {
                    names.add("$type $name")
                }
            }
            return vectors to names
        }

        val (vsVectors, vsNames) = parseVaryings(BattleGroundRenderer.WORLD_VS)
        val (fsVectors, fsNames) = parseVaryings(BattleGroundRenderer.WORLD_FS)
        assertEquals("Vertex and fragment varyings must match", vsNames, fsNames)
        assertTrue("Expected <= 6 varying vectors for ES 2.0 safety, got $vsVectors", vsVectors <= 6)
        assertTrue(
            "Vertex shader must not dynamically index uniform arrays by non-constant b0/b1",
            !BattleGroundRenderer.WORLD_VS.contains("uDqR[b") && !BattleGroundRenderer.WORLD_VS.contains("uDqD[b"),
        )

        val (tVsVectors, tVsNames) = parseVaryings(BattleGroundRenderer.TERRAIN_VS)
        val (tFsVectors, tFsNames) = parseVaryings(BattleGroundRenderer.TERRAIN_FS)
        assertEquals("Terrain vertex and fragment varyings must match", tVsNames, tFsNames)
        assertTrue("Expected <= 6 terrain varying vectors for ES 2.0 safety, got $tVsVectors", tVsVectors <= 6)

        val (rVsVectors, rVsNames) = parseVaryings(BattleGroundRenderer.ROAD_VS)
        val (rFsVectors, rFsNames) = parseVaryings(BattleGroundRenderer.ROAD_FS)
        assertEquals("Road vertex and fragment varyings must match", rVsNames, rFsNames)
        assertTrue("Expected <= 6 road varying vectors for ES 2.0 safety, got $rVsVectors", rVsVectors <= 6)

        val (sVsVectors, sVsNames) = parseVaryings(com.example.render.ShadowCascadeSystem.SHADOW_VS)
        val (sFsVectors, sFsNames) = parseVaryings(com.example.render.ShadowCascadeSystem.SHADOW_FS)
        assertEquals("Shadow vertex and fragment varyings must match", sVsNames, sFsNames)
        assertTrue("Expected <= 6 shadow varying vectors, got $sVsVectors", sVsVectors <= 6)

        val (gVsVectors, gVsNames) = parseVaryings(com.example.render.BattleEffects.GODRAY_VS)
        val (gFsVectors, gFsNames) = parseVaryings(com.example.render.BattleEffects.GODRAY_FS)
        assertEquals("Godray vertex and fragment varyings must match", gVsNames, gFsNames)
        assertTrue("Expected <= 6 godray varying vectors, got $gVsVectors", gVsVectors <= 6)

        assertEquals(
            "Default graphics quality should be MEDIUM",
            com.example.game.GraphicsQuality.MEDIUM,
            com.example.game.GraphicsQuality.fromKey(null),
        )
    }

    @Test
    fun `match starts inside 8-way straight plane and ejects to parachute`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = GameEngine(
            com.example.game.GamePreferences(context),
            com.example.game.SoundEngine(context),
        )
        repeat(16) {
            engine.startMatch()
            assertTrue("Plane must be active drop plane", engine.plane.active && engine.plane.isDropPlane)
            assertTrue("dirIndex must be in 0..7", engine.plane.dirIndex in 0..7)
            val expectedAng = engine.plane.dirIndex * 0.7853982f
            assertEquals("Plane angle must match exact 45-degree step", expectedAng, engine.plane.ang, 0.001f)
            assertTrue("Player must start in plane", engine.player!!.inPlane)
            assertTrue("All bots must start in plane", engine.players.drop(1).all { it.inPlane })
        }

        // Plane flies in a strictly straight line at ~3x higher altitude
        assertTrue("Drop plane should fly at high altitude (z=${engine.plane.z})", engine.plane.z >= 1600f)
        val planeSnap = engine.snapshot()
        assertTrue("dropMaxAltMeters should exceed 400m (got ${planeSnap.dropMaxAltMeters})", planeSnap.dropMaxAltMeters > 400)
        assertTrue("autoChuteAltMeters should be lower in 65..85m (got ${planeSnap.autoChuteAltMeters})", planeSnap.autoChuteAltMeters in 65..85)
        val x0 = engine.plane.x
        val y0 = engine.plane.y
        val ang = engine.plane.ang
        repeat(20) { engine.step(0.05f) }
        val dx = engine.plane.x - x0
        val dy = engine.plane.y - y0
        val dist = kotlin.math.hypot(dx, dy)
        assertTrue("Plane should move forward", dist > 200f)
        val cross = kotlin.math.abs(dx * kotlin.math.sin(ang) - dy * kotlin.math.cos(ang))
        assertTrue("Plane path must remain strictly straight (cross=$cross)", cross < 0.5f)

        // Player can jump out, free-fall smoothly, dive faster, open parachute, and land cleanly
        engine.doJump()
        val p = engine.player!!
        assertTrue("Player should leave plane on jump", !p.inPlane)
        assertTrue("Player should be parachuting", p.parachuting)
        assertTrue("Chute starts closed before low altitude", !p.parachuteOpen)
        repeat(20) { engine.step(0.05f) }
        val glideVy = p.vy
        val fallSnap = engine.snapshot()
        assertTrue("Free-fall speed should be faster while easing smoothly (vy=$glideVy)", kotlin.math.abs(glideVy) in 70f..110f)
        assertTrue("Descent speed telemetry should be positive (got ${fallSnap.descentSpeedMps})", fallSnap.descentSpeedMps > 0)
        assertTrue("Landing target should remain finite", p.landTargetX.isFinite() && p.landTargetY.isFinite())

        // Looking steep down and pushing forward dives faster than level glide
        p.pitch = -1.08f
        engine.keyW = true
        repeat(20) { engine.step(0.05f) }
        engine.keyW = false
        val diveVy = p.vy
        assertTrue("Diving should descend faster than level glide (dive=$diveVy glide=$glideVy)", kotlin.math.abs(diveVy) > kotlin.math.abs(glideVy))

        // Holding live Dive button activates diving even at level pitch and descends much faster
        p.pitch = 0f
        engine.setDivingState(true)
        repeat(20) { engine.step(0.05f) }
        val btnDiveSnap = engine.snapshot()
        assertTrue("Holding dive button should report isDiving=true", btnDiveSnap.isDiving)
        assertTrue("Button dive should descend significantly faster than level glide (vy=${p.vy}, glide=$glideVy)", kotlin.math.abs(p.vy) > kotlin.math.abs(glideVy) * 1.8f)
        engine.setDivingState(false)
        engine.step(0.05f)
        assertTrue("Releasing dive button at level pitch should stop diving", !engine.snapshot().isDiving)

        // Open parachute -> blooms smoothly, glides faster horizontally, and descends slower than free-fall
        engine.doJump()
        assertTrue("Second jump tap opens chute", p.parachuteOpen)
        assertTrue("Opening chute clears isDiving", !engine.snapshot().isDiving)
        engine.keyW = true
        repeat(20) { engine.step(0.05f) }
        engine.keyW = false
        val chuteHorizSpd = kotlin.math.hypot(p.glideVx, p.glideVz)
        assertTrue("Canopy deploy blend should animate open (${p.chuteOpenBlend})", p.chuteOpenBlend > 0.75f)
        assertTrue("Open chute should descend slower than free-fall (vy=${p.vy}, glide=$glideVy)", kotlin.math.abs(p.vy) < kotlin.math.abs(glideVy))
        assertTrue("Open chute descent should be faster than old 52 u/s (vy=${p.vy})", kotlin.math.abs(p.vy) > 58f)
        assertTrue("Open chute horizontal speed should be faster than old 208 u/s (spd=$chuteHorizSpd)", chuteHorizSpd > 310f)

        // Simulate final approach to touchdown
        p.py = engine.floorAt(p.x, p.y, p.py) + 12f
        repeat(30) { engine.step(0.05f) }
        assertTrue("Player should complete touchdown cleanly", !p.parachuting && !p.parachuteOpen)
        assertTrue("Pitch should clamp back to combat range (${p.pitch})", p.pitch >= -0.781f && p.pitch <= 0.681f)
        val landedFl = engine.floorAt(p.x, p.y, p.py + 6f)
        assertEquals("Player should be firmly grounded on touchdown", landedFl, p.py, 1.5f)
    }

    @Test
    fun `poles and vehicles block players and vehicles from passing through`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = GameEngine(
            com.example.game.GamePreferences(context),
            com.example.game.SoundEngine(context),
        )
        engine.startMatch()
        engine.ejectFromPlane()
        val p = engine.player!!
        val gy = com.example.game.terrainHeight(5200f, 6400f)
        p.parachuting = false
        p.parachuteOpen = false
        p.x = 5202f
        p.y = 6401f
        p.py = gy

        // Place a solid utility rod/pole right next to player
        engine.propColliders.clear()
        engine.propColliders.add(com.example.game.SolidPropCircle(5200f, 6400f, 8.6f, 166f, gy))
        // Step engine with neutral input -> resolve() runs and pushes player out
        engine.step(0.016f)
        val pd = kotlin.math.hypot(p.x - 5200f, p.y - 6400f)
        assertTrue("Player must be pushed outside pole radius (dist=$pd)", pd >= p.r + 8.6f - 0.1f)

        // Place a vehicle overlapping the same pole and verify resolveVehicle pushes it out
        val v = engine.vehicles.first()
        v.driver = p
        p.vehicle = v
        v.x = 5204f
        v.y = 6402f
        v.speed = 120f
        engine.step(0.016f)
        val vd = kotlin.math.hypot(v.x - 5200f, v.y - 6400f)
        assertTrue("Vehicle must be pushed outside pole radius (dist=$vd)", vd >= v.kind.radius + 8.6f - 1.0f)

        // Verify player cannot pass through a parked vehicle
        p.vehicle = null
        v.driver = null
        v.x = 5600f
        v.y = 6400f
        v.ang = 0f
        v.cachedTerrainInit = false
        p.x = 5602f
        p.y = 6401f
        p.py = com.example.game.terrainHeight(5600f, 6400f)
        engine.step(0.016f)
        val pvd = kotlin.math.hypot(p.x - 5600f, p.y - 6400f)
        assertTrue("Player must be pushed outside vehicle body (dist=$pvd)", pvd > 12f)
    }

    @Test
    fun `bots have distinct outfits and anim state machine blends all states cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = GameEngine(
            com.example.game.GamePreferences(context),
            com.example.game.SoundEngine(context),
        )
        engine.startMatch()
        val bots = engine.players.drop(1)
        assertTrue("Expected at least 19 bots", bots.size >= 19)
        val distinctHelmets = bots.map { "${it.helmetColor[0]},${it.helmetColor[1]},${it.helmetColor[2]}" }.toSet()
        val distinctOutfits = bots.map { "${it.bodyColor[0]},${it.pantsColor[0]},${it.vestColor[0]},${it.outfitStyle}" }.toSet()
        assertTrue("Bots should wear varied helmet colors (found ${distinctHelmets.size})", distinctHelmets.size >= 6)
        assertTrue("Bots should wear varied outfits (found ${distinctOutfits.size})", distinctOutfits.size >= 8)

        val p = engine.player!!
        engine.ejectFromPlane()
        p.parachuting = false
        p.parachuteOpen = false
        p.py = com.example.game.terrainHeight(p.x, p.y)

        // Throw frag triggers throwAnim and decays cleanly
        engine.throwFrag()
        assertTrue("throwFrag should trigger throwAnim", p.throwAnim > 0.8f)
        repeat(10) { engine.step(0.032f) }
        assertTrue("throwAnim should decay over time (${p.throwAnim})", p.throwAnim < 0.8f)

        // Swimming detection near ocean rim
        p.x = 60f
        p.y = 60f
        p.py = com.example.game.terrainHeight(60f, 60f)
        engine.step(0.032f)
        assertTrue("Shallow outer water should enable swimming state", p.swimming)

        // Turn rate responds smoothly to yaw changes
        p.x = 5200f
        p.y = 6400f
        p.py = com.example.game.terrainHeight(5200f, 6400f)
        p.ang += 0.35f
        engine.step(0.032f)
        assertTrue("turnRate should be finite and non-zero on turn (${p.turnRate})", p.turnRate.isFinite() && kotlin.math.abs(p.turnRate) > 0.1f)

        // Evaluate AnimStateMachine across IDLE, WALK, RUN, SPRINT, CROUCH, JUMP, SWIM, THROW, DEATH
        val asm = com.example.render.AnimStateMachine()
        val pose = com.example.render.CharacterPose()
        val skel = com.example.render.DualQuatSkeleton()
        fun evalAssertFinite(label: String) {
            repeat(6) {
                asm.evaluate(p, it * 0.1f, 0.032f, 0.1f, -0.05f, 0.5f, 0.1f, 0.05f, -0.5f, -0.05f, -0.05f, pose, skel)
            }
            assertTrue("$label: pelvisY must be finite", pose.pelvisY.isFinite())
            assertTrue("$label: spinePitch must be finite", pose.spinePitch.isFinite())
            assertTrue("$label: headYaw must be finite", pose.headYaw.isFinite())
            assertTrue("$label: rShoulderPitch must be finite", pose.rShoulderPitch.isFinite())
            assertTrue("$label: lKneePitch must be finite", pose.lKneePitch.isFinite())
            assertTrue("$label: hairSway must be finite", pose.hairSway.isFinite())
        }
        p.swimming = false; p.moveBlend = 0f; p.sprintBlend = 0f; p.airBlend = 0f; p.crouch = false; p.throwAnim = 0f; p.dead = false
        evalAssertFinite("IDLE")
        p.moveBlend = 0.55f; evalAssertFinite("WALK")
        p.moveBlend = 0.85f; evalAssertFinite("RUN")
        p.moveBlend = 1.0f; p.sprintBlend = 1.0f; evalAssertFinite("SPRINT")
        p.crouch = true; p.moveBlend = 0.4f; p.sprintBlend = 0f; evalAssertFinite("CROUCH")
        p.crouch = false; p.airBlend = 1f; evalAssertFinite("JUMP")
        p.airBlend = 0f; p.swimming = true; evalAssertFinite("SWIM")
        p.swimming = false; p.throwAnim = 0.85f; evalAssertFinite("THROW")
        p.throwAnim = 0f; p.dead = true; p.deathAnim = 0.75f; evalAssertFinite("DEATH")

        // Verify upper-body aim pitch bends spine, chest, and head smoothly
        p.dead = false; p.deathAnim = 0f; p.swimming = false; p.moveBlend = 0f; p.airBlend = 0f; p.throwAnim = 0f
        p.pitch = 0.45f
        repeat(6) { asm.evaluate(p, 1.0f, 0.032f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, pose, skel) }
        val spineUp = pose.spinePitch + pose.chestPitch
        p.pitch = -0.45f
        repeat(6) { asm.evaluate(p, 1.2f, 0.032f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, pose, skel) }
        val spineDown = pose.spinePitch + pose.chestPitch
        assertTrue("Upper body spine/chest should pitch toward aim (up=$spineUp down=$spineDown)", spineUp > spineDown + 0.1f)

        // Verify per-weapon recoil scaling (AWM heavier kick than MP5)
        p.pitch = 0f; p.recoilAnim = 0.8f; p.slot0 = 1; p.activeSlot = 0
        asm.evaluate(p, 1.3f, 0.032f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, pose, skel)
        val mp5Recoil = pose.recoilBack
        p.slot0 = 4; p.activeSlot = 0
        asm.evaluate(p, 1.4f, 0.032f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, pose, skel)
        val awmRecoil = pose.recoilBack
        assertTrue("AWM recoil ($awmRecoil) should exceed MP5 recoil ($mp5Recoil)", awmRecoil > mp5Recoil)

        // Verify 3-phase reload shows detached magazine in hand mid-reload
        p.slot0 = 3; p.activeSlot = 0; p.reloadMsLeft = p.currentWeapon().reloadMs * 0.52f
        asm.evaluate(p, 1.5f, 0.032f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, pose, skel)
        assertTrue("Mid-reload should flag detached magazine in left hand", pose.reloadMagInHand)

        // Verify skydiving vs open canopy poses stay finite and hide weapon
        p.reloadMsLeft = 0f; p.parachuting = true; p.chuteOpenBlend = 0f
        asm.evaluate(p, 1.6f, 0.032f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, pose, skel)
        assertTrue("Skydiving should hide weapon and stay finite", !pose.showWeaponInRightHand && pose.chestPitch.isFinite())
        p.chuteOpenBlend = 1f
        asm.evaluate(p, 1.7f, 0.032f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, pose, skel)
        assertTrue("Open canopy should hide weapon and raise arms to risers", !pose.showWeaponInRightHand && pose.rShoulderPitch > 0.3f)
    }

    @Test
    fun `reduced player speed, hud layout persistence, and fire look delta gating work`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = com.example.game.GamePreferences(context)
        val rawLayout = com.example.game.HudLayout(
            combatX = -999f,
            combatY = 500f,
            utilityX = 88f,
            utilityY = -42f,
            weaponsX = -24f,
            weaponsY = -18f,
            fireX = -32f,
            fireY = -16f,
            fireScale = 2.5f,
        )
        val clamped = rawLayout.clamped()
        assertEquals(-220f, clamped.combatX, 0.01f)
        assertEquals(40f, clamped.combatY, 0.01f)
        assertEquals(1.35f, clamped.fireScale, 0.01f)

        prefs.saveConfig(com.example.game.GameConfig(hudScale = 1.1f, hudLayout = rawLayout))
        val loaded = prefs.loadConfig()
        assertEquals(1.1f, loaded.hudScale, 0.01f)
        assertEquals(clamped.combatX, loaded.hudLayout.combatX, 0.01f)
        assertEquals(clamped.utilityX, loaded.hudLayout.utilityX, 0.01f)
        assertEquals(clamped.utilityY, loaded.hudLayout.utilityY, 0.01f)
        assertEquals(clamped.weaponsX, loaded.hudLayout.weaponsX, 0.01f)
        assertEquals(clamped.fireX, loaded.hudLayout.fireX, 0.01f)
        assertEquals(clamped.fireScale, loaded.hudLayout.fireScale, 0.01f)

        val engine = GameEngine(prefs, com.example.game.SoundEngine(context))
        engine.startMatch()
        engine.ejectFromPlane()
        val p = engine.player!!
        p.parachuting = false
        p.parachuteOpen = false
        p.x = 5200f
        p.y = 6400f
        p.py = com.example.game.terrainHeight(p.x, p.y)
        p.ang = 0f

        // Moving forward at full sprint should stay around the reduced 182 u/s pace (well below old 252 u/s)
        val x0 = p.x
        engine.updateJoystick(true, 100f, 100f, 100f, 20f, 0f, -1f)
        repeat(10) { engine.step(0.05f) }
        val moved = p.x - x0
        assertTrue("Reduced sprint speed should move smoothly (<115u in 0.5s, got $moved)", moved in 60f..115f)
        engine.updateJoystick(false, 0f, 0f, 0f, 0f, 0f, 0f)

        // Look delta rotates camera during play (supports drag-from-fire-button aim)
        val angBefore = p.ang
        engine.addLookDelta(60f, -20f)
        assertTrue("addLookDelta should turn camera while playing", p.ang > angBefore + 0.1f)

        // Look delta must be ignored while HUD editor is open
        engine.setHudEditorOpen(true)
        val angEditing = p.ang
        engine.addLookDelta(60f, -20f)
        assertEquals("addLookDelta must be blocked while HUD editor is open", angEditing, p.ang, 0.0001f)
        engine.setHudEditorOpen(false)
    }

    @Test
    fun `3d audio spatialization, surface detection, unlock, and volume prefs work`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = com.example.game.GamePreferences(context)
        prefs.saveConfig(
            com.example.game.GameConfig(
                snd = false,
                masterVol = 1.4f,
                sfxVol = 0.65f,
                ambientVol = -0.2f,
            )
        )
        val loaded = prefs.loadConfig()
        assertEquals(false, loaded.snd)
        assertEquals(1.0f, loaded.masterVol, 0.001f)
        assertEquals(0.65f, loaded.sfxVol, 0.001f)
        assertEquals(0.0f, loaded.ambientVol, 0.001f)

        // Spatialization checks: listener at origin facing +X (ang = 0f)
        val right = com.example.game.SoundEngine.spatialize(0f, 0f, 0f, 0f, 200f, 1000f)
        val left = com.example.game.SoundEngine.spatialize(0f, 0f, 0f, 0f, -200f, 1000f)
        val far = com.example.game.SoundEngine.spatialize(0f, 0f, 0f, 1200f, 0f, 1000f)
        assertTrue("Sound to the right should pan positive (${right.pan})", right.pan > 0.9f)
        assertTrue("Sound to the left should pan negative (${left.pan})", left.pan < -0.9f)
        assertTrue("Nearby sound should have positive gain (${right.gain})", right.gain > 0.5f)
        assertEquals("Sound beyond maxDist must be silent", 0f, far.gain, 0.0001f)

        // First-tap unlock & voice cap check
        val snd = com.example.game.SoundEngine(context)
        assertTrue("Audio should wait for first tap before unlocking", !snd.unlocked)
        snd.unlock()
        assertTrue("Audio should unlock after first tap", snd.unlocked)
        assertEquals("Max concurrent SFX should stay capped for mid-range phones", 6, com.example.game.SoundEngine.MAX_CONCURRENT_SFX)

        // Surface detection: road vs grass vs indoors
        val engine = GameEngine(prefs, snd)
        val roadSurface = engine.surfaceAt(5200f, com.example.game.GameConst.ROAD_EW_Y, com.example.game.terrainHeight(5200f, com.example.game.GameConst.ROAD_EW_Y))
        assertEquals("Highway surface should be ROAD", com.example.game.SurfaceType.ROAD, roadSurface)
        val grassSurface = engine.surfaceAt(500f, 500f, com.example.game.terrainHeight(500f, 500f))
        assertEquals("Open field should be GRASS", com.example.game.SurfaceType.GRASS, grassSurface)
        val h = engine.houses.first()
        val indoorSurface = engine.surfaceAt(h.x + h.w * 0.5f, h.y + h.h * 0.5f, h.baseY + 8f)
        assertEquals("Inside house should be INDOORS", com.example.game.SurfaceType.INDOORS, indoorSurface)
        snd.release()
    }

    @Test
    fun `procedural noise functions stay bounded, tile seamlessly, and suspension reacts to braking and cornering`() {
        // Noise bounds & deterministic repeatability
        val w1 = com.example.game.PerlinNoise.warpedFbm(1.3f, 2.7f, octaves = 4)
        val w2 = com.example.game.PerlinNoise.warpedFbm(1.3f, 2.7f, octaves = 4)
        assertEquals("warpedFbm must be deterministic", w1, w2, 0.0001f)
        assertTrue("warpedFbm should stay finite and within [-1.5, 1.5], got $w1", w1.isFinite() && w1 in -1.5f..1.5f)

        for (i in 0..20) {
            val u = i / 20f
            val v = (i * 0.37f) % 1f
            val t = com.example.game.PerlinNoise.turbulence(u * 4.2f, v * 3.8f)
            val e = com.example.game.PerlinNoise.worleyF2MinusF1(u, v, period = 6)
            assertTrue("turbulence must be in [0, 1], got $t", t in 0f..1f)
            assertTrue("worleyF2MinusF1 must be in [0, 1], got $e", e in 0f..1f)
        }

        // Seamless tiling check for Worley Voronoi edge noise
        val edge0 = com.example.game.PerlinNoise.worleyF2MinusF1(0f, 0.43f, period = 6)
        val edge1 = com.example.game.PerlinNoise.worleyF2MinusF1(1f, 0.43f, period = 6)
        assertEquals("worleyF2MinusF1 must tile seamlessly along U", edge0, edge1, 0.0001f)
        val edgeV0 = com.example.game.PerlinNoise.worleyF2MinusF1(0.29f, 0f, period = 6)
        val edgeV1 = com.example.game.PerlinNoise.worleyF2MinusF1(0.29f, 1f, period = 6)
        assertEquals("worleyF2MinusF1 must tile seamlessly along V", edgeV0, edgeV1, 0.0001f)

        // Suspension physics: braking pitch & cornering roll
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = com.example.game.GamePreferences(context)
        val snd = com.example.game.SoundEngine(context)
        val engine = GameEngine(prefs, snd)

        val buggy = com.example.game.Vehicle(
            kind = com.example.game.VehicleKind.BUGGY,
            x = 5200f,
            y = com.example.game.GameConst.ROAD_EW_Y,
            ang = 0f,
        ).apply {
            speed = 260f
            prevSpeed = 300f
        }
        repeat(8) {
            buggy.prevSpeed = buggy.speed + 25f
            engine.updateVehicleSuspension(buggy, 0.03f, steerInput = 0f)
        }
        assertTrue("Braking must produce finite non-zero pitch dive (${buggy.suspPitch})", buggy.suspPitch.isFinite() && buggy.suspPitch > 0.01f)

        val koraTurn = com.example.game.Vehicle(
            kind = com.example.game.VehicleKind.KORA,
            x = 5200f,
            y = com.example.game.GameConst.ROAD_EW_Y,
            ang = 0f,
        ).apply {
            speed = 220f
            prevSpeed = 220f
        }
        val muleTurn = com.example.game.Vehicle(
            kind = com.example.game.VehicleKind.MULE,
            x = 5200f,
            y = com.example.game.GameConst.ROAD_EW_Y,
            ang = 0f,
        ).apply {
            speed = 180f
            prevSpeed = 180f
        }
        repeat(15) {
            engine.updateVehicleSuspension(koraTurn, 0.03f, steerInput = 1f)
            engine.updateVehicleSuspension(muleTurn, 0.03f, steerInput = 1f)
        }
        assertTrue("Kora Hatch should roll outward on turn (${koraTurn.suspRoll})", koraTurn.suspRoll < -0.01f)
        assertTrue("Mule Cargo should lean inward on turn (${muleTurn.suspRoll})", muleTurn.suspRoll > 0.05f)
        assertTrue(
            "All wheel compressions and heave must remain finite",
            buggy.suspHeave.isFinite() && buggy.wheelComp.all { it.isFinite() && kotlin.math.abs(it) <= 5.41f }
        )
        // Verify fictional vehicle names only
        com.example.game.VehicleKind.entries.forEach { kind ->
            val u = kind.label.uppercase()
            assertTrue("Unexpected real brand in ${kind.label}", !u.contains("MARUTI") && !u.contains("SUZUKI") && !u.contains("TVS") && !u.contains("XL100"))
        }
        snd.release()
    }

    @Test
    fun `high-poly sculpted mountains, rocks, and chunked LOD terrain indices are valid and outward-facing`() {
        // Chunked terrain indices: LOD0 (24x24) + LOD1 (12x12) with crack-hiding skirts
        val stride = com.example.render.HighPolySculpt.CHUNK_QUADS + 1
        val lod0 = com.example.render.HighPolySculpt.buildTerrainIndices(stride, stepCells = 1)
        val lod1 = com.example.render.HighPolySculpt.buildTerrainIndices(stride, stepCells = 2)
        val maxVert = stride * stride + stride * 4 - 1
        assertEquals("LOD0 should have 24x24 + 4x24 skirt quads", (24 * 24 + 24 * 4) * 6, lod0.size)
        assertEquals("LOD1 should have 12x12 + 4x12 skirt quads", (12 * 12 + 12 * 4) * 6, lod1.size)
        assertTrue("All LOD0 indices must be in range", lod0.all { (it.toInt() and 0xFFFF) in 0..maxVert })
        assertTrue("All LOD1 indices must be in range", lod1.all { (it.toInt() and 0xFFFF) in 0..maxVert })

        // Verify mountain peak faces and normals point outward (no backface-culled invisible peaks!)
        val mtn = com.example.render.HighPolySculpt.buildMountainPeakData(seed = 3.1f)
        val mtnVerts = mtn.size / 12
        assertTrue("Mountain peak should be high-poly (>= 2000 verts), got $mtnVerts", mtnVerts >= 2000)
        var outwardSum = 0f
        for (i in 0 until mtnVerts) {
            val base = i * 12
            val px = mtn[base]; val py = mtn[base + 1]; val pz = mtn[base + 2]
            val nx = mtn[base + 3]; val ny = mtn[base + 4]; val nz = mtn[base + 5]
            assertTrue("Mountain vertex data must be finite", px.isFinite() && py.isFinite() && pz.isFinite() && nx.isFinite() && ny.isFinite() && nz.isFinite())
            outwardSum += px * nx + py * ny + pz * nz
        }
        assertTrue("Mountain normals must point strongly outward (sum=$outwardSum)", outwardSum > mtnVerts * 0.25f)

        // Verify 3-tier sculpted rock LODs are progressively higher poly and finite
        val r0 = com.example.render.HighPolySculpt.buildSculptedRockData(seed = 1.9f, subdiv = 3)
        val r1 = com.example.render.HighPolySculpt.buildSculptedRockData(seed = 1.9f, subdiv = 2)
        val r2 = com.example.render.HighPolySculpt.buildSculptedRockData(seed = 1.9f, subdiv = 1)
        assertTrue("LOD0 rock should be high-poly (>= 3840 verts)", r0.size / 12 == 3840)
        assertTrue("LOD1 rock should be medium-poly (960 verts)", r1.size / 12 == 960)
        assertTrue("LOD2 rock should be low-poly (240 verts)", r2.size / 12 == 240)
        assertTrue("Rock LOD0 coordinates must be finite", r0.all { it.isFinite() })

        // Verify sculpted terrainHeight stays bounded and positive inland
        val hCenter = com.example.game.terrainHeight(5200f, 5200f)
        val hEdge = com.example.game.terrainHeight(0f, 0f)
        assertTrue("Center terrain height must stay in playable range (got $hCenter)", hCenter in 20f..480f)
        assertEquals("Outer edge must taper cleanly to sea floor", 0f, hEdge, 0.001f)
    }

    @Test
    fun `sky, terrain, road, and storm wall shaders match horizon haze and isolate storm wall`() {
        val skyScatter = BattleGroundRenderer.SKY_FS.substringAfter("vec3 atmosScatter(").substringBefore("void main()")
        val worldScatter = BattleGroundRenderer.WORLD_FS.substringAfter("vec3 atmosScatter(").substringBefore("vec3 envSky(")
        val terrainScatter = BattleGroundRenderer.TERRAIN_FS.substringAfter("vec3 atmosScatter(").substringBefore("vec3 envSky(")
        val roadScatter = BattleGroundRenderer.ROAD_FS.substringAfter("vec3 atmosScatter(").substringBefore("vec3 envSky(")
        assertEquals("WORLD_FS atmosScatter must match SKY_FS horizon haze", skyScatter, worldScatter)
        assertEquals("TERRAIN_FS atmosScatter must match SKY_FS horizon haze", skyScatter, terrainScatter)
        assertEquals("ROAD_FS atmosScatter must match SKY_FS horizon haze", skyScatter, roadScatter)
        assertTrue("SKY_FS should fade clouds cleanly above the horizon", BattleGroundRenderer.SKY_FS.contains("cloudHorizonFade"))
        assertTrue("WORLD_FS storm barrier should fade with distance and height", BattleGroundRenderer.WORLD_FS.contains("distFade") && BattleGroundRenderer.WORLD_FS.contains("topFade"))
    }

    @Test
    @Config(qualifiers = "w840dp-h400dp-land")
    fun `action buttons render inline svg icons with compact labels and trigger callbacks`() {
        val icons = listOf(
            ActionIcons.Fire,
            ActionIcons.Bullet,
            ActionIcons.Scope,
            ActionIcons.Reload,
            ActionIcons.Jump,
            ActionIcons.Crouch,
            ActionIcons.Emote,
            ActionIcons.Bag,
            ActionIcons.Med,
            ActionIcons.Frag,
            ActionIcons.Ride,
            ActionIcons.Exit,
        )
        assertEquals("Each action icon must be distinct", icons.size, icons.map { it.name }.toSet().size)
        icons.forEach { vec ->
            assertEquals("Viewport width should be 24", 24f, vec.viewportWidth, 0.01f)
            assertEquals("Viewport height should be 24", 24f, vec.viewportHeight, 0.01f)
            assertTrue("Inline SVG icon ${vec.name} must contain vector paths", vec.root.size > 0)
        }

        val clicked = mutableSetOf<String>()
        val selectedSlots = mutableListOf<Int>()
        composeRule.setContent {
            BattleGroundTheme {
                HudOverlay(
                    hud = GameHudSnapshot(
                        phase = GamePhase.PLAY,
                        inPlane = false,
                        parachuting = false,
                        inVehicle = false,
                        slot0Name = "AK-M",
                        slot0Ammo = 30,
                        slot1Name = "MP5",
                        slot1Ammo = 24,
                        reserveAmmo = 165,
                        activeSlot = 0,
                        medkits = 2,
                        frags = 3,
                    ),
                    config = GameConfig(),
                    onOpenSettings = {},
                    onPause = {},
                    onOpenBag = { clicked.add("bag") },
                    onUseMed = { clicked.add("med") },
                    onThrowFrag = { clicked.add("frag") },
                    onToggleVehicle = {},
                    onSelectSlot = { selectedSlots.add(it) },
                    onJump = { clicked.add("jump") },
                    onReload = { clicked.add("reload") },
                    onToggleScope = { clicked.add("scope") },
                    onToggleCrouch = { clicked.add("crouch") },
                    onEmote = { clicked.add("emote") },
                    onSetFiring = {},
                    onLookDelta = { _, _ -> },
                    onDismissTutorial = {},
                    onToggleFreeCam = {},
                    onCycleFreeCamSpeed = {},
                    onSetFreeCamAlt = {},
                    onOpenDevMap = {},
                    onDropPlayerAtCam = {},
                )
            }
        }

        listOf("btn_fire", "btn_scope", "btn_reload", "btn_jump", "btn_crouch", "btn_emote", "btn_bag", "btn_med", "btn_frag", "slot_0", "slot_1")
            .forEach { tag -> composeRule.onNodeWithTag(tag).assertIsDisplayed() }
        // Fire and Reload must stay icon-only with no text labels
        listOf("FIRE", "RLD", "IN HAND")
            .forEach { removed -> composeRule.onNodeWithText(removed).assertDoesNotExist() }
        // Weapon cards show owned gun names and ammo counts
        listOf("AK-M", "MP5", "30 / 165", "24 / 165")
            .forEach { shown -> composeRule.onNodeWithText(shown).assertIsDisplayed() }
        // Remaining action buttons keep their labels
        listOf("SCOPE", "JUMP", "CROUCH", "EMOTE", "BAG", "MED 2", "FRAG 3")
            .forEach { lbl -> composeRule.onNodeWithText(lbl).assertIsDisplayed() }
        // Accessibility labels stay intact on icon-only buttons and weapon chips
        composeRule.onNodeWithTag("btn_fire").assertContentDescriptionEquals("Hold to fire")
        composeRule.onNodeWithTag("btn_reload").assertContentDescriptionEquals("Reload weapon")
        composeRule.onNodeWithTag("slot_0").assertContentDescriptionEquals("AK-M selected, 30 of 165 ammo")
        composeRule.onNodeWithTag("slot_1").assertContentDescriptionEquals("MP5, 24 of 165 ammo")

        listOf("btn_scope", "btn_reload", "btn_jump", "btn_crouch", "btn_emote", "btn_bag", "btn_med", "btn_frag")
            .forEach { tag -> composeRule.onNodeWithTag(tag).performClick() }
        composeRule.onNodeWithTag("slot_1").performClick()
        assertEquals(
            setOf("scope", "reload", "jump", "crouch", "emote", "bag", "med", "frag"),
            clicked,
        )
        assertEquals(listOf(1), selectedSlots)
    }

    @Test
    @Config(qualifiers = "w840dp-h400dp-land")
    fun `hud editor renders icon-only fire and reload ghosts and saves layout`() {
        var saved = false
        composeRule.setContent {
            BattleGroundTheme {
                com.example.ui.screens.HudEditorOverlay(
                    config = GameConfig(),
                    onCancel = {},
                    onSave = { _, _ -> saved = true },
                )
            }
        }
        listOf("hud_drag_combat", "hud_drag_fire", "hud_drag_utility", "hud_drag_weapons", "hud_editor_save")
            .forEach { tag -> composeRule.onNodeWithTag(tag).assertIsDisplayed() }
        composeRule.onNodeWithText("FIRE").assertDoesNotExist()
        composeRule.onNodeWithText("RLD").assertDoesNotExist()
        composeRule.onNodeWithText("AK-M").assertIsDisplayed()
        composeRule.onNodeWithText("MP5").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_editor_save").performClick()
        assertTrue("HUD editor Save button should invoke onSave", saved)
    }

    @Test
    fun `gunshot fires immediately on input with preloaded interactive audio pool and footstep priority capping`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val snd = com.example.game.SoundEngine(context)

        // Preloaded and interactive context ready before match/unlock, while playback remains locked until first tap
        assertTrue("Sound bank should preload before match starts", snd.isPreloaded)
        assertTrue("Audio context should be initialized once", snd.audioContextReady)
        assertEquals("interactive", snd.latencyHint)
        assertTrue("Audio must remain locked until first user tap", !snd.unlocked)

        snd.unlock()
        assertTrue("Audio should unlock on first tap", snd.unlocked)

        // Low-priority footsteps must be capped at MAX_LOW_PRIORITY_VOICES so they never starve shots
        repeat(10) {
            snd.playFootstep(pan = 0f, volume = 0.08f, surface = com.example.game.SurfaceType.GRASS)
        }
        assertEquals(
            "Low-priority footsteps should be capped well below pool limit",
            com.example.game.SoundEngine.MAX_LOW_PRIORITY_VOICES,
            snd.activeLowPriorityCount(),
        )
        assertTrue(
            "Voice pool must reserve slots for higher-priority combat audio",
            snd.activeVoiceCount() < com.example.game.SoundEngine.MAX_CONCURRENT_SFX,
        )

        // Fill remaining capacity with high-priority sounds, then verify player gunshot still preempts cleanly
        repeat(10) {
            snd.playReloadStart()
        }
        assertEquals(
            "Total concurrent voices must be capped at MAX_CONCURRENT_SFX",
            com.example.game.SoundEngine.MAX_CONCURRENT_SFX,
            snd.activeVoiceCount(),
        )
        snd.playShot(weaponId = 3, pan = 0f, gain = 1f)
        assertTrue("Critical player gunshot should always claim a pooled voice", snd.hasActiveCriticalVoice())

        // Immediate firing on input: firing BEFORE step() runs must spawn projectile and trigger shot audio
        val engine = GameEngine(com.example.game.GamePreferences(context), snd)
        engine.startMatch()
        engine.ejectFromPlane()
        val p = engine.player!!
        p.parachuting = false
        p.parachuteOpen = false
        p.py = com.example.game.terrainHeight(p.x, p.y)
        val w = p.currentWeapon()
        val ammoBefore = p.mag[w.id]
        val bulletsBefore = engine.bullets.size

        engine.setFiringState(true)
        assertEquals("Magazine must decrement immediately on fire press before step()", ammoBefore - 1, p.mag[w.id])
        assertTrue("Bullet must spawn immediately on fire press before step()", engine.bullets.size > bulletsBefore)
        assertTrue("Cooldown must arm cleanly so next frame step() does not double-fire", p.fireCdMs > 0f)
        engine.setFiringState(false)
        snd.release()
    }

    @Test
    fun `metric building scale, 0_6m jump limit, solid stair-side walls, and ammo pickup labels work`() {
        // 1. Metric scale check (1.8m player = 45u -> 25u/m)
        assertEquals(1.8f, com.example.game.GameConst.PLAYER_HEIGHT_M, 0.001f)
        assertEquals(25.0f, com.example.game.GameConst.UNITS_PER_METER, 0.001f)
        assertEquals(80.0f, com.example.game.GameConst.FLOOR_HEIGHT, 0.001f)
        assertEquals(55.0f, com.example.game.GameConst.DOOR_HEIGHT, 0.001f)
        assertEquals(30.0f, com.example.game.GameConst.DOOR_WIDTH, 0.001f)
        assertEquals(25.0f, com.example.game.GameConst.WINDOW_SILL, 0.001f)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = GameEngine(
            com.example.game.GamePreferences(context),
            com.example.game.SoundEngine(context),
        )
        engine.startMatch()
        engine.ejectFromPlane()
        val p = engine.player!!
        p.parachuting = false
        p.parachuteOpen = false

        // 2. Jump peak height stays ~0.6 m (15 units), never near 1 floor (80 units)
        p.x = 5200f
        p.y = 6400f
        val groundY = com.example.game.terrainHeight(p.x, p.y)
        p.py = groundY
        p.vy = 0f
        engine.doJump()
        var peakRise = 0f
        repeat(45) {
            engine.step(0.016f)
            peakRise = kotlin.math.max(peakRise, p.py - groundY)
        }
        assertTrue("Jump height should be ~0.6m (15u), got $peakRise", peakRise in 11f..17.5f)

        // 3. Building walls solid on all sides except front doorway (no fake east stair-side doorway)
        val h = engine.houses.first()
        assertEquals("House door width should be 1.2m (30u)", com.example.game.GameConst.DOOR_WIDTH, h.doorW, 0.01f)
        val eastWallX = h.x + h.w - h.wallT * 0.5f
        val midZ = h.y + h.h * 0.5f
        // Ground floor east wall blocks & pushes player outside
        p.x = eastWallX
        p.y = midZ
        p.py = h.baseY + 2f
        p.vy = 0f
        engine.step(0.016f)
        assertTrue("East stair-side ground wall must be solid and push player out (x=${p.x}, eastWall=${h.x + h.w})", p.x >= h.x + h.w || p.x <= h.x + h.w - h.wallT)
        // Second floor east wall must ALSO be solid (previously wall checks stopped at FLOOR_HEIGHT - 8)
        p.x = eastWallX
        p.y = midZ
        p.py = h.baseY + com.example.game.GameConst.FLOOR_HEIGHT + 12f
        engine.step(0.016f)
        assertTrue("Second-floor east wall must remain solid (x=${p.x})", p.x >= h.x + h.w || p.x <= h.x + h.w - h.wallT)

        // Real front doorway (center of south/y wall) remains passable
        val doorCenterX = h.x + h.w * 0.5f
        p.x = doorCenterX
        p.y = h.y + h.wallT * 0.5f
        p.py = h.baseY + 4f
        engine.step(0.016f)
        assertTrue(
            "Real front doorway must allow player to stay centered in opening (x=${p.x}, doorX=$doorCenterX)",
            kotlin.math.abs(p.x - doorCenterX) < 1.0f && kotlin.math.abs(p.y - (h.y + h.wallT * 0.5f)) < 1.0f,
        )

        // 4. Ammo pickup adds count and projects floating name + count label
        engine.pickups.clear()
        p.x = 5200f
        p.y = 6400f
        p.py = com.example.game.terrainHeight(5200f, 6400f)
        p.ang = 0f
        p.pitch = 0f
        val amPickup = com.example.game.Pickup(
            x = 5280f,
            y = 6400f,
            z = com.example.game.terrainHeight(5280f, 6400f),
            type = "am",
            rare = false,
            amount = 45,
        )
        engine.pickups.add(amPickup)
        val vMat = FloatArray(16)
        val pMat = FloatArray(16)
        android.opengl.Matrix.setLookAtM(vMat, 0, p.x, p.py + 50f, p.y, p.x + 120f, p.py + 10f, p.y, 0f, 1f, 0f)
        android.opengl.Matrix.perspectiveM(pMat, 0, 58f, 1.8f, 2f, 5000f)
        android.opengl.Matrix.multiplyMM(engine.lastVp, 0, pMat, 0, vMat, 0)

        val labelSnap = engine.snapshot()
        assertTrue("Nearby ammo pickup should project floating label", labelSnap.pickupLabels.any { it.title == "AMMO" && it.countText == "x45" })

        val reserveBefore = p.reserveAmmo
        p.x = amPickup.x
        p.y = amPickup.y
        p.py = amPickup.z
        engine.step(0.016f)
        assertEquals("Picking up ammo should add pickup.amount to reserve", reserveBefore + 45, p.reserveAmmo)

        // 7. Dev tool gating blocks teleport/freecam when devToolsEnabled = false
        engine.devToolsEnabled = false
        engine.toggleFreeCam()
        engine.setDevMapOpen(true)
        assertTrue("Free Cam must be disabled when devToolsEnabled is false", !engine.freeCamEnabled)
        assertTrue("Dev Map must be disabled when devToolsEnabled is false", !engine.devMapOpen)
    }

    @Test
    @Config(qualifiers = "w840dp-h400dp-land")
    fun `release hud hides dev buttons and driving hides crosshair while showing pickup labels`() {
        composeRule.setContent {
            BattleGroundTheme {
                HudOverlay(
                    hud = GameHudSnapshot(
                        phase = GamePhase.PLAY,
                        inVehicle = true,
                        vehicleLabel = "KORA HATCH",
                        vehicleSpeedKmh = 64,
                        pickupLabels = listOf(
                            com.example.game.ScreenPickupLabel(0.5f, 0.5f, "AMMO", "x45", isAmmo = true, distMeters = 3),
                        ),
                    ),
                    config = GameConfig(),
                    onOpenSettings = {},
                    onPause = {},
                    onOpenBag = {},
                    onUseMed = {},
                    onThrowFrag = {},
                    onToggleVehicle = {},
                    onSelectSlot = {},
                    onJump = {},
                    onReload = {},
                    onToggleScope = {},
                    onToggleCrouch = {},
                    onEmote = {},
                    onSetFiring = {},
                    onLookDelta = { _, _ -> },
                    onDismissTutorial = {},
                    onToggleFreeCam = {},
                    onCycleFreeCamSpeed = {},
                    onSetFreeCamAlt = {},
                    onOpenDevMap = {},
                    onDropPlayerAtCam = {},
                    showDevTools = false,
                )
            }
        }
        composeRule.onNodeWithTag("btn_dev_freecam").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_dev_teleport").assertDoesNotExist()
        composeRule.onNodeWithTag("hud_crosshair").assertDoesNotExist()
        composeRule.onNodeWithTag("pickup_label_0").assertIsDisplayed()
        composeRule.onNodeWithText("AMMO").assertIsDisplayed()
        composeRule.onNodeWithText("x45").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w840dp-h400dp-land")
    fun `free-fall shows live dive button and hides it when parachute opens`() {
        val openState = androidx.compose.runtime.mutableStateOf(false)
        composeRule.setContent {
            BattleGroundTheme {
                HudOverlay(
                    hud = GameHudSnapshot(
                        phase = GamePhase.PLAY,
                        inPlane = false,
                        parachuting = true,
                        parachuteOpen = openState.value,
                        isDiving = !openState.value,
                        altitudeMeters = 280,
                        descentSpeedMps = 48,
                    ),
                    config = GameConfig(),
                    onOpenSettings = {},
                    onPause = {},
                    onOpenBag = {},
                    onUseMed = {},
                    onThrowFrag = {},
                    onToggleVehicle = {},
                    onSelectSlot = {},
                    onJump = {},
                    onReload = {},
                    onToggleScope = {},
                    onToggleCrouch = {},
                    onEmote = {},
                    onSetFiring = {},
                    onLookDelta = { _, _ -> },
                    onDismissTutorial = {},
                    onToggleFreeCam = {},
                    onCycleFreeCamSpeed = {},
                    onSetFreeCamAlt = {},
                    onOpenDevMap = {},
                    onDropPlayerAtCam = {},
                    onSetDiving = {},
                )
            }
        }
        composeRule.onNodeWithTag("btn_dive").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_open_chute").assertIsDisplayed()
        composeRule.onNodeWithText("DIVING").assertIsDisplayed()

        composeRule.runOnIdle { openState.value = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_dive").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_open_chute").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w840dp-h400dp-land")
    fun `loading screen displays real progress bar and hides when ready`() {
        val loadState = androidx.compose.runtime.mutableStateOf(
            com.example.game.LoadingState(progress = 0.46f, stage = "Generating terrain normal maps...", isReady = false),
        )
        composeRule.setContent {
            BattleGroundTheme {
                com.example.ui.screens.LoadingScreen(loading = loadState.value)
            }
        }
        composeRule.onNodeWithTag("loading_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("loading_progress_bar").assertIsDisplayed()
        composeRule.onNodeWithText("Generating terrain normal maps...").assertIsDisplayed()

        composeRule.runOnIdle {
            loadState.value = com.example.game.LoadingState(progress = 1f, stage = "Ready", isReady = true)
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("loading_screen").assertDoesNotExist()
    }

    @Test
    fun `mule cargo scooty has visible tpp rider, pivoted steering grips, clear cargo crate, and fictional name`() {
        val mule = com.example.game.VehicleKind.MULE
        assertEquals("MULE CARGO", mule.label)
        assertTrue("Expected fictional name without TVS/XL100", !mule.label.contains("TVS", true) && !mule.label.contains("XL100", true))
        assertTrue("Scooty length should cover rear cargo rack (got ${mule.length})", mule.length >= 62f)
        assertTrue("Scooty radius should cover rear frame (got ${mule.radius})", mule.radius >= 19f)

        // Cargo crate front face must sit clearly behind the rider's hips and backpack
        val crateFrontF = com.example.render.VehicleDrawers.MULE_CRATE_CENTER_F +
            com.example.render.VehicleDrawers.MULE_CRATE_LENGTH * 0.5f
        assertTrue(
            "Cargo crate front ($crateFrontF) must clear rider back/hips (${com.example.render.VehicleDrawers.MULE_HIP_F})",
            crateFrontF < com.example.render.VehicleDrawers.MULE_HIP_F - 12f,
        )

        // Rider visibility: shown in TPP for player & bots, hidden only for local player in FPP
        assertTrue(com.example.render.VehicleDrawers.shouldShowMuleRider(hasDriver = true, driverIsPlayer = true, isLobby = false, freeCam = false, fpp = false))
        assertTrue(com.example.render.VehicleDrawers.shouldShowMuleRider(hasDriver = true, driverIsPlayer = false, isLobby = false, freeCam = false, fpp = true))
        assertTrue(!com.example.render.VehicleDrawers.shouldShowMuleRider(hasDriver = true, driverIsPlayer = true, isLobby = false, freeCam = false, fpp = true))
        assertTrue(!com.example.render.VehicleDrawers.shouldShowMuleRider(hasDriver = false, driverIsPlayer = true, isLobby = false, freeCam = false, fpp = false))

        // Steering right (steer = -0.42f) pulls right grip back closer to rider and pushes left grip forward
        val leftStraight = FloatArray(3)
        val rightStraight = FloatArray(3)
        val leftTurnRight = FloatArray(3)
        val rightTurnRight = FloatArray(3)
        com.example.render.VehicleDrawers.muleSteerGripPoint(0f, -1f, leftStraight)
        com.example.render.VehicleDrawers.muleSteerGripPoint(0f, 1f, rightStraight)
        com.example.render.VehicleDrawers.muleSteerGripPoint(-0.42f, -1f, leftTurnRight)
        com.example.render.VehicleDrawers.muleSteerGripPoint(-0.42f, 1f, rightTurnRight)
        assertTrue("Right grip should move back on right turn", rightTurnRight[0] < rightStraight[0] - 2f)
        assertTrue("Left grip should move forward on right turn", leftTurnRight[0] > leftStraight[0] + 2f)

        // Both grips stay within 2-bone arm reach (l1 + l2 = 19.3f) of leaned/twisted shoulders at full steering lock
        val torsoLean = 0.30f
        val steer = -0.42f
        val torsoYaw = steer * 0.28f
        val torsoRoll = -steer * 0.14f
        val shLocalX = 11.4f * kotlin.math.sin(torsoLean)
        val shLocalY = 11.4f * kotlin.math.cos(torsoLean)
        val cy = kotlin.math.cos(torsoYaw); val sy = kotlin.math.sin(torsoYaw)
        val cx = kotlin.math.cos(torsoRoll); val sx = kotlin.math.sin(torsoRoll)
        val grip = FloatArray(3)
        val joint = FloatArray(3)
        for (side in floatArrayOf(-1f, 1f)) {
            val shLocalZ = side * 6.0f
            val ry = shLocalY * cx - shLocalZ * sx
            val rz = shLocalY * sx + shLocalZ * cx
            val sF = com.example.render.VehicleDrawers.MULE_HIP_F + shLocalX * cy + rz * sy
            val sH = com.example.render.VehicleDrawers.MULE_HIP_H + 1.6f + ry
            val sR = -shLocalX * sy + rz * cy
            com.example.render.VehicleDrawers.muleSteerGripPoint(steer, side, grip)
            val d = kotlin.math.sqrt(
                (grip[0] - sF) * (grip[0] - sF) +
                    (grip[1] - sH) * (grip[1] - sH) +
                    (grip[2] - sR) * (grip[2] - sR),
            )
            assertTrue("Grip must stay within arm reach (side=$side dist=$d)", d < 19.3f)

            com.example.render.VehicleDrawers.solveTwoBoneIk(
                sF, sH, sR, grip[0], grip[1], grip[2],
                9.5f, 9.8f, -0.35f, -0.55f, side * 0.75f, joint,
            )
            val upper = kotlin.math.sqrt(
                (joint[0] - sF) * (joint[0] - sF) +
                    (joint[1] - sH) * (joint[1] - sH) +
                    (joint[2] - sR) * (joint[2] - sR),
            )
            assertEquals(9.5f, upper, 0.1f)
        }
    }

    @Test
    fun `character two-handed weapon IK locks support hand across weapons and locomotion states`() {
        assertEquals(1.8f, com.example.game.GameConst.PLAYER_HEIGHT_M, 0.001f)
        assertEquals(45.0f, com.example.game.GameConst.PLAYER_HEIGHT_U, 0.001f)

        val asm = com.example.render.AnimStateMachine(maxSlots = 4)
        val skel = com.example.render.DualQuatSkeleton()
        val pose = com.example.render.CharacterPose()
        val mount = FloatArray(3)
        val gripLocal = FloatArray(3)
        val gripChest = FloatArray(3)
        val ikAngles = FloatArray(4)
        val elbowPos = FloatArray(3)

        val l1 = 8.2f
        val l2 = 9.0f

        for (weaponId in 0..4) {
            com.example.render.AnimStateMachine.weaponMountOffset(weaponId, mount)
            com.example.render.AnimStateMachine.weaponSupportGripLocal(weaponId, pumpSlide = 0f, reloadMagDrop = 0f, reloadRack = 0f, out = gripLocal)
            assertTrue("Mount offset must be finite for weapon $weaponId", mount.all { it.isFinite() })
            assertTrue("Support grip must be finite for weapon $weaponId", gripLocal.all { it.isFinite() })

            val states = listOf(
                Triple(0f, false, 0f),   // idle
                Triple(0.4f, false, 0f), // walk + reload
                Triple(1.0f, false, 0f), // run
                Triple(0.25f, true, 0f), // crouch
                Triple(0f, false, 1f),   // jump
            )
            for ((idx, st) in states.withIndex()) {
                val (speedNorm, crouching, air) = st
                val c = com.example.game.Combatant(
                    id = 0,
                    isPlayer = true,
                    name = "Test",
                    x = 0f,
                    y = 0f,
                    ang = 0f,
                    maxHp = 100f,
                    bodyColor = floatArrayOf(0.24f, 0.36f, 0.50f),
                    helmetColor = floatArrayOf(0.88f, 0.68f, 0.22f),
                ).apply {
                    activeSlot = 0
                    slot0 = weaponId
                    moveBlend = speedNorm
                    sprintBlend = if (speedNorm >= 1.0f) 0.5f else 0f
                    airBlend = air
                    crouch = crouching
                    reloadMsLeft = if (idx == 1) 400f else 0f
                }
                asm.evaluate(
                    q = c,
                    worldT = idx * 0.5f,
                    dt = 0.016f,
                    groundPitch = 0f,
                    groundRoll = 0f,
                    footDyL = 0f,
                    footPitchL = 0f,
                    footRollL = 0f,
                    footDyR = 0f,
                    footPitchR = 0f,
                    footRollR = 0f,
                    outPose = pose,
                    outSkel = skel,
                )
                assertTrue(pose.lShoulderYaw.isFinite() && pose.lShoulderPitch.isFinite())
                assertTrue(pose.lElbowYaw.isFinite() && pose.lElbowPitch.isFinite())
                assertEquals(mount[0], pose.weaponMountX, 0.001f)
                assertEquals(mount[1], pose.weaponMountY, 0.001f)
                assertEquals(mount[2], pose.weaponMountZ, 0.001f)

                com.example.render.AnimStateMachine.transformWeaponPointToChest(
                    rShoulderX = 0.6f - pose.recoilBack * 0.45f,
                    rShoulderY = 4.8f,
                    rShoulderZ = 7.6f,
                    rShYaw = pose.rShoulderYaw,
                    rShRoll = pose.rShoulderRoll,
                    rShPitch = pose.rShoulderPitch,
                    rElbYaw = pose.rElbowYaw,
                    rElbPitch = pose.rElbowPitch,
                    wOffX = pose.weaponMountX - pose.recoilBack * 0.55f,
                    wOffY = pose.weaponMountY + pose.weaponDropY,
                    wOffZ = pose.weaponMountZ,
                    wYaw = pose.weaponYawOffset,
                    wPitch = pose.weaponPitchOffset,
                    wRoll = pose.reloadCurve * 0.48f + pose.recoilRoll,
                    localF = gripLocal[0],
                    localY = gripLocal[1],
                    localR = gripLocal[2],
                    outChest = gripChest,
                )
                com.example.render.AnimStateMachine.solveLeftArmIk(
                    shX = 0.8f, shY = 4.8f, shZ = -7.6f,
                    tgtX = gripChest[0], tgtY = gripChest[1], tgtZ = gripChest[2],
                    l1 = l1, l2 = l2,
                    outAngles = ikAngles,
                    outElbow = elbowPos,
                )
                // Reconstruct left elbow position from IK angles and confirm exact BoneRig Y -> Z alignment
                val cy1 = kotlin.math.cos(ikAngles[0]); val sy1 = kotlin.math.sin(ikAngles[0])
                val cp1 = kotlin.math.cos(ikAngles[1]); val sp1 = kotlin.math.sin(ikAngles[1])
                val upperX = cp1 * cy1 * l1
                val upperY = sp1 * l1
                val upperZ = -cp1 * sy1 * l1
                assertEquals(elbowPos[0], 0.8f + upperX, 0.05f)
                assertEquals(elbowPos[1], 4.8f + upperY, 0.05f)
                assertEquals(elbowPos[2], -7.6f + upperZ, 0.05f)
            }
        }
    }

    @Test
    fun `glb character parses mixamorig rig plays StartWalking suppresses root motion and exposes right hand matrix`() {
        val binBuf = java.nio.ByteBuffer.allocate(1024).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        fun align4() { while (binBuf.position() % 4 != 0) binBuf.put(0) }
        fun mark(putFn: () -> Unit): Pair<Int, Int> {
            align4()
            val start = binBuf.position()
            putFn()
            val len = binBuf.position() - start
            return start to len
        }

        val posRange = mark {
            // 3 vertices forming a 1.8m-tall triangle
            listOf(0f, 0f, 0f, 0.3f, 0f, 0f, 0f, 1.8f, 0f).forEach { binBuf.putFloat(it) }
        }
        val normRange = mark {
            listOf(0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f).forEach { binBuf.putFloat(it) }
        }
        val uvRange = mark {
            listOf(0f, 0f, 1f, 0f, 0f, 1f).forEach { binBuf.putFloat(it) }
        }
        val jointsRange = mark {
            // 3 vertices * 4 unsigned byte joint indices (top vert follows RightHand=1, others Hips=0)
            byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0).forEach { binBuf.put(it) }
        }
        val weightsRange = mark {
            listOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f).forEach { binBuf.putFloat(it) }
        }
        val idxRange = mark {
            listOf(0, 1, 2).forEach { binBuf.putShort(it.toShort()) }
        }
        val ibmRange = mark {
            val id = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
            val handIbm = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, -0.4f, -1.0f, 0f, 1f)
            id.forEach { binBuf.putFloat(it) }
            handIbm.forEach { binBuf.putFloat(it) }
        }
        val timesRange = mark {
            listOf(0f, 1.0f).forEach { binBuf.putFloat(it) }
        }
        val hipsTransRange = mark {
            // Strong fake forward/sideways root motion (+5m X, +0.12m Y, +8m Z) — X and Z must be suppressed
            listOf(0f, 0f, 0f, 5.0f, 0.12f, 8.0f).forEach { binBuf.putFloat(it) }
        }
        val handRotRange = mark {
            // Rotate right hand 90 deg around Z during StartWalking
            val s = kotlin.math.sin(kotlin.math.PI.toFloat() * 0.25f)
            val c = kotlin.math.cos(kotlin.math.PI.toFloat() * 0.25f)
            listOf(0f, 0f, 0f, 1f, 0f, 0f, s, c).forEach { binBuf.putFloat(it) }
        }
        align4()
        val binData = ByteArray(binBuf.position())
        binBuf.flip()
        binBuf.get(binData)

        val json = """
        {
          "asset": { "version": "2.0" },
          "scene": 0,
          "scenes": [{ "nodes": [0, 2] }],
          "nodes": [
            { "name": "mixamorig_Hips", "children": [1], "translation": [0, 0, 0] },
            { "name": "mixamorig_RightHand", "translation": [0.4, 1.0, 0] },
            { "name": "HeroMesh", "mesh": 0, "skin": 0 }
          ],
          "skins": [{ "joints": [0, 1], "inverseBindMatrices": 6 }],
          "meshes": [{
            "primitives": [{
              "attributes": { "POSITION": 0, "NORMAL": 1, "TEXCOORD_0": 2, "JOINTS_0": 3, "WEIGHTS_0": 4 },
              "indices": 5
            }]
          }],
          "bufferViews": [
            { "buffer": 0, "byteOffset": ${posRange.first}, "byteLength": ${posRange.second} },
            { "buffer": 0, "byteOffset": ${normRange.first}, "byteLength": ${normRange.second} },
            { "buffer": 0, "byteOffset": ${uvRange.first}, "byteLength": ${uvRange.second} },
            { "buffer": 0, "byteOffset": ${jointsRange.first}, "byteLength": ${jointsRange.second} },
            { "buffer": 0, "byteOffset": ${weightsRange.first}, "byteLength": ${weightsRange.second} },
            { "buffer": 0, "byteOffset": ${idxRange.first}, "byteLength": ${idxRange.second} },
            { "buffer": 0, "byteOffset": ${ibmRange.first}, "byteLength": ${ibmRange.second} },
            { "buffer": 0, "byteOffset": ${timesRange.first}, "byteLength": ${timesRange.second} },
            { "buffer": 0, "byteOffset": ${hipsTransRange.first}, "byteLength": ${hipsTransRange.second} },
            { "buffer": 0, "byteOffset": ${handRotRange.first}, "byteLength": ${handRotRange.second} }
          ],
          "accessors": [
            { "bufferView": 0, "componentType": 5126, "count": 3, "type": "VEC3" },
            { "bufferView": 1, "componentType": 5126, "count": 3, "type": "VEC3" },
            { "bufferView": 2, "componentType": 5126, "count": 3, "type": "VEC2" },
            { "bufferView": 3, "componentType": 5121, "count": 3, "type": "VEC4" },
            { "bufferView": 4, "componentType": 5126, "count": 3, "type": "VEC4" },
            { "bufferView": 5, "componentType": 5123, "count": 3, "type": "SCALAR" },
            { "bufferView": 6, "componentType": 5126, "count": 2, "type": "MAT4" },
            { "bufferView": 7, "componentType": 5126, "count": 2, "type": "SCALAR" },
            { "bufferView": 8, "componentType": 5126, "count": 2, "type": "VEC3" },
            { "bufferView": 9, "componentType": 5126, "count": 2, "type": "VEC4" }
          ],
          "animations": [{
            "name": "StartWalking",
            "samplers": [
              { "input": 7, "output": 8, "interpolation": "LINEAR" },
              { "input": 7, "output": 9, "interpolation": "LINEAR" }
            ],
            "channels": [
              { "sampler": 0, "target": { "node": 0, "path": "translation" } },
              { "sampler": 1, "target": { "node": 1, "path": "rotation" } }
            ]
          }]
        }
        """.trimIndent()
        val rawJson = json.toByteArray(Charsets.UTF_8)
        val padJson = (4 - (rawJson.size % 4)) % 4
        val jsonLen = rawJson.size + padJson
        val totalLen = 12 + 8 + jsonLen + 8 + binData.size

        val glb = java.nio.ByteBuffer.allocate(totalLen).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        glb.putInt(0x46546C67) // magic "glTF"
        glb.putInt(2)          // version 2
        glb.putInt(totalLen)
        glb.putInt(jsonLen)
        glb.putInt(0x4E4F534A) // "JSON"
        glb.put(rawJson)
        repeat(padJson) { glb.put(' '.code.toByte()) }
        glb.putInt(binData.size)
        glb.putInt(0x004E4942) // "BIN\0"
        glb.put(binData)

        val model = com.example.render.GlbParser.parse(glb.array())
        assertTrue("GLB model should parse", model != null)
        model!!
        assertEquals(0, model.hipsNodeIndex)
        assertEquals(1, model.rightHandNodeIndex)
        assertEquals(0, model.startWalkingAnimIndex)
        assertEquals(25.0f, model.scaleToGame, 0.01f) // 45.0 / 1.8m = 25 units/m

        val animator = com.example.render.GlbAnimator(model)
        animator.update(isMoving = false, isRunning = false, dt = 0.016f)
        assertEquals(0f, animator.activeAnimTime, 0.001f)

        // Start moving -> triggers StartWalking and advances time
        animator.update(isMoving = true, isRunning = false, dt = 0.05f)
        assertTrue("StartWalking must trigger when movement begins", animator.isPlayingStartWalking)
        repeat(10) { animator.update(isMoving = true, isRunning = false, dt = 0.05f) }
        assertTrue(animator.activeAnimTime > 0.4f)

        // Horizontal XZ root motion on hips must be suppressed while vertical Y bounce stays
        val hipsGlobal = animator.globalMats[model.hipsNodeIndex]
        assertEquals("Root X motion must be suppressed", 0f, hipsGlobal[12], 0.001f)
        assertEquals("Root Z motion must be suppressed", 0f, hipsGlobal[14], 0.001f)
        assertTrue("Vertical hip bounce should remain", hipsGlobal[13] > 0.04f)

        // Skinning output must be finite with unit normals
        val outVerts = FloatArray(3 * 8)
        val count = animator.skinPrimitive(0, outVerts)
        assertEquals(3, count)
        assertTrue(outVerts.all { it.isFinite() })

        // Right-hand world matrix must be orthonormal even with scaled root model matrix
        val sc = model.scaleToGame
        val rootMat = floatArrayOf(
            sc, 0f, 0f, 0f,
            0f, sc, 0f, 0f,
            0f, 0f, sc, 0f,
            100f, 5f, 200f, 1f,
        )
        val rhWorld = FloatArray(16)
        assertTrue(animator.computeRightHandWorldMatrix(rootMat, rhWorld))
        val col0Len = kotlin.math.sqrt(rhWorld[0] * rhWorld[0] + rhWorld[1] * rhWorld[1] + rhWorld[2] * rhWorld[2])
        assertEquals("RightHand basis column must be normalized", 1f, col0Len, 0.001f)
        assertEquals(100f + 0.4f * sc, rhWorld[12], 0.01f)
    }

    @Test
    fun `real uploaded character glb loads scales to 1_8m triggers StartWalking and suppresses 177cm root motion`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val bytes = ctx.assets.open("character.glb").use { it.readBytes() }
        val model = com.example.render.GlbParser.parse(bytes)
        assertTrue("app/src/main/assets/character.glb must parse", model != null)
        model!!

        assertEquals(1, model.primitives.size)
        assertEquals(13560, model.primitives[0].vertexCount)
        assertEquals(74340, model.primitives[0].indices.size)
        assertTrue("Must locate mixamorig_RightHand", model.rightHandNodeIndex >= 0)
        assertTrue("Must locate mixamorig_Hips", model.hipsNodeIndex >= 0)
        assertTrue("Must locate StartWalking clip", model.startWalkingAnimIndex >= 0)
        assertTrue("Embedded baseColor texture must be loaded", model.textures.isNotEmpty() && model.textures[0].isNotEmpty())

        // Skinned bind height must include Root scale (0.010276) -> ~1.8m -> scaleToGame ~25.0
        assertTrue("bindHeight should be ~1.8m, was ${model.bindHeight}", model.bindHeight in 1.6f..2.0f)
        assertTrue("scaleToGame should be ~25.0, was ${model.scaleToGame}", model.scaleToGame in 22f..28f)

        val anim = com.example.render.GlbAnimator(model)
        val outUnique = FloatArray(model.primitives[0].vertexCount * 8)
        val vCount = anim.skinPrimitiveUnique(0, outUnique)
        assertEquals(13560, vCount)
        assertTrue("Skinned vertices must all be finite", outUnique.all { it.isFinite() })

        // Verify character's rendered height after scaleToGame is 45.0 units (1.8 m)
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var i = 1
        while (i < outUnique.size) {
            if (outUnique[i] < minY) minY = outUnique[i]
            if (outUnique[i] > maxY) maxY = outUnique[i]
            i += 8
        }
        assertEquals(45.0f, (maxY - minY) * model.scaleToGame, 0.25f)

        // Start moving -> triggers StartWalking and suppresses +177cm Z root motion
        anim.update(isMoving = true, isRunning = false, dt = 0.05f)
        assertTrue(anim.isPlayingStartWalking)
        repeat(40) { anim.update(isMoving = true, isRunning = false, dt = 0.05f) }
        val hipsPos = anim.globalMats[model.hipsNodeIndex]
        assertTrue("Root X must stay near 0 (was ${hipsPos[12]})", kotlin.math.abs(hipsPos[12]) < 0.05f)
        assertTrue("Root Z must stay near bind ~0.02 (was ${hipsPos[14]})", kotlin.math.abs(hipsPos[14]) < 0.08f)

        val rhWorld = FloatArray(16)
        val sc = model.scaleToGame
        val rootMat = floatArrayOf(
            sc, 0f, 0f, 0f,
            0f, sc, 0f, 0f,
            0f, 0f, sc, 0f,
            0f, 0f, 0f, 1f,
        )
        assertTrue(anim.computeRightHandWorldMatrix(rootMat, rhWorld))
        assertTrue(rhWorld.all { it.isFinite() })
        assertTrue("Right hand world Y should be torso/arm height, was ${rhWorld[13]}", rhWorld[13] in 10f..48f)
    }

    @Test
    fun `character glb loops idle and run without looping StartWalking matches speed and seats hands on vehicle controls`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val bytes = ctx.assets.open("character.glb").use { it.readBytes() }
        val model = com.example.render.GlbParser.parse(bytes)!!
        val anim = com.example.render.GlbAnimator(model)

        // 1. Idle stays alive (animTime advances and idleWeight ~1.0)
        repeat(10) {
            anim.updatePose(
                isMoving = false, isRunning = false, moveSpeedUnitsPerSec = 0f,
                crouch = false, recoil = 0f, poseMode = com.example.render.GlbPoseMode.ON_FOOT,
                diveBlend = 0f, deathAnim = 0f, vehicleSpec = null, dt = 0.05f,
            )
        }
        assertTrue("Idle weight should stay near 1.0", anim.idleWeight > 0.9f)
        assertTrue("Idle time should loop forward", anim.animTime > 0.4f)

        // 2. StartWalking triggers ONCE on move start, then finishes and NEVER loops
        anim.updatePose(
            isMoving = true, isRunning = false, moveSpeedUnitsPerSec = 128f,
            crouch = false, recoil = 0f, poseMode = com.example.render.GlbPoseMode.ON_FOOT,
            diveBlend = 0f, deathAnim = 0f, vehicleSpec = null, dt = 0.05f,
        )
        assertTrue("StartWalking triggers on start of movement", anim.isPlayingStartWalking)
        repeat(80) {
            anim.updatePose(
                isMoving = true, isRunning = false, moveSpeedUnitsPerSec = 128f,
                crouch = false, recoil = 0f, poseMode = com.example.render.GlbPoseMode.ON_FOOT,
                diveBlend = 0f, deathAnim = 0f, vehicleSpec = null, dt = 0.05f,
            )
        }
        assertTrue("StartWalking must finish and NOT loop", !anim.isPlayingStartWalking)
        assertTrue("Walk weight should dominate after StartWalking finishes", anim.walkWeight > 0.85f)

        // 3. Stride phase scales with movement speed & blends into Run when moving fast
        val phaseSlow0 = anim.stridePhase
        repeat(10) {
            anim.updatePose(
                isMoving = true, isRunning = false, moveSpeedUnitsPerSec = 78f,
                crouch = true, recoil = 0f, poseMode = com.example.render.GlbPoseMode.ON_FOOT,
                diveBlend = 0f, deathAnim = 0f, vehicleSpec = null, dt = 0.05f,
            )
        }
        val slowDelta = anim.stridePhase - phaseSlow0

        val phaseFast0 = anim.stridePhase
        repeat(10) {
            anim.updatePose(
                isMoving = true, isRunning = true, moveSpeedUnitsPerSec = 182f,
                crouch = false, recoil = 0f, poseMode = com.example.render.GlbPoseMode.ON_FOOT,
                diveBlend = 0f, deathAnim = 0f, vehicleSpec = null, dt = 0.05f,
            )
        }
        val fastDelta = anim.stridePhase - phaseFast0
        assertTrue("Faster movement must advance stride phase faster ($fastDelta vs $slowDelta)", fastDelta > slowDelta * 1.15f)
        assertTrue("Run weight should dominate when moving fast (was ${anim.runWeight})", anim.runWeight > 0.85f)

        // 4. Vehicle sitting pose anchors hips on seat (0,0,0) and places hands near Mule handlebar grips
        val spec = com.example.render.GlbVehiclePoseSpec().apply {
            handLX = 0.44f; handLY = 0.21f; handLZ = 0.66f
            handRX = -0.44f; handRY = 0.21f; handRZ = 0.66f
            footLX = 0.30f; footLY = -0.60f; footLZ = 0.39f
            footRX = -0.30f; footRY = -0.60f; footRZ = 0.39f
            torsoPitch = 0.36f
            clavicleReach = 0.72f
        }
        anim.updatePose(
            isMoving = false, isRunning = false, moveSpeedUnitsPerSec = 0f,
            crouch = false, recoil = 0f, poseMode = com.example.render.GlbPoseMode.VEHICLE,
            diveBlend = 0f, deathAnim = 0f, vehicleSpec = spec, dt = 0.05f,
        )
        val hipsM = anim.globalMats[model.hipsNodeIndex]
        assertEquals("Hips X must anchor to seat center", 0f, hipsM[12], 0.01f)
        assertEquals("Hips Y must anchor to seat height", 0f, hipsM[13], 0.01f)
        assertEquals("Hips Z must anchor to seat fore-aft", 0f, hipsM[14], 0.01f)

        val lHandM = anim.globalMats[model.leftHandNodeIndex]
        val rHandM = anim.globalMats[model.rightHandNodeIndex]
        val lErr = kotlin.math.sqrt(
            (lHandM[12] - spec.handLX) * (lHandM[12] - spec.handLX) +
                (lHandM[13] - spec.handLY) * (lHandM[13] - spec.handLY) +
                (lHandM[14] - spec.handLZ) * (lHandM[14] - spec.handLZ),
        )
        val rErr = kotlin.math.sqrt(
            (rHandM[12] - spec.handRX) * (rHandM[12] - spec.handRX) +
                (rHandM[13] - spec.handRY) * (rHandM[13] - spec.handRY) +
                (rHandM[14] - spec.handRZ) * (rHandM[14] - spec.handRZ),
        )
        assertTrue("Left hand must reach Mule grip closely (err=$lErr m)", lErr < 0.18f)
        assertTrue("Right hand must reach Mule grip closely (err=$rErr m)", rErr < 0.18f)

        // 5. Parachute pose raises hands high toward risers
        anim.updatePose(
            isMoving = false, isRunning = false, moveSpeedUnitsPerSec = 0f,
            crouch = false, recoil = 0f, poseMode = com.example.render.GlbPoseMode.PARACHUTE,
            diveBlend = 0f, deathAnim = 0f, vehicleSpec = null, dt = 0.05f,
        )
        val rArmY = anim.globalMats[model.rightArmNodeIndex][13]
        val rHandParaY = anim.globalMats[model.rightHandNodeIndex][13]
        assertTrue("Parachute pose must raise right hand above shoulder ($rHandParaY > $rArmY)", rHandParaY > rArmY + 0.15f)
    }

    @Test
    fun `firing matches crosshair, auto-fires only automatics, ejects shells, and animates two-hand aim and reload while running`() {
        // 1. Distinct weapon stats and automatic flags
        val p18c = com.example.game.WEAPONS[0]
        val mp5 = com.example.game.WEAPONS[1]
        val m870 = com.example.game.WEAPONS[2]
        val akm = com.example.game.WEAPONS[3]
        val awm = com.example.game.WEAPONS[4]
        assertTrue("P18C must be semi-auto", !p18c.automatic)
        assertTrue("M870 must be pump-action (not auto)", !m870.automatic)
        assertTrue("AWM must be bolt-action (not auto)", !awm.automatic)
        assertTrue("MP5 must be automatic", mp5.automatic)
        assertTrue("AK-M must be automatic", akm.automatic)
        assertEquals("All 5 weapons must have distinct damage values", 5, com.example.game.WEAPONS.map { it.damage }.toSet().size)
        assertEquals("All 5 weapons must have distinct fire rates", 5, com.example.game.WEAPONS.map { it.rateMs }.toSet().size)
        assertEquals("All 5 weapons must have distinct spread values", 5, com.example.game.WEAPONS.map { it.spread }.toSet().size)
        assertEquals("All 5 weapons must have distinct recoil values", 5, com.example.game.WEAPONS.map { it.kick }.toSet().size)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val snd = com.example.game.SoundEngine(context)
        val engine = GameEngine(com.example.game.GamePreferences(context), snd)
        engine.startMatch()
        engine.ejectFromPlane()
        val p = engine.player!!
        p.parachuting = false
        p.parachuteOpen = false
        p.x = 5200f
        p.y = 6400f
        p.py = com.example.game.terrainHeight(p.x, p.y)
        p.ang = 0f
        p.pitch = 0f
        p.reserveAmmo = 200

        // 2. Holding Fire auto-fires AK-M (automatic), does NOT auto-fire AWM (bolt-action)
        p.slot0 = 3 // AK-M
        p.activeSlot = 0
        p.mag[3] = 30
        p.fireCdMs = 0f
        engine.setFiringState(true)
        assertEquals("AK-M initial tap fires 1 round", 29, p.mag[3])
        repeat(20) { engine.step(0.025f) } // 500ms held -> multiple shots
        assertTrue("Holding Fire on AK-M must auto-fire multiple rounds (mag=${p.mag[3]})", p.mag[3] <= 26)
        assertTrue("Firing must eject empty shell casings", engine.shells.isNotEmpty())
        engine.setFiringState(false)

        p.slot0 = 4 // AWM
        p.activeSlot = 0
        p.mag[4] = 5
        p.fireCdMs = 0f
        engine.shells.clear()
        engine.setFiringState(true)
        assertEquals("AWM initial tap fires 1 round", 4, p.mag[4])
        assertEquals("AWM must eject a heavy sniper brass casing (kind=2)", 2, engine.shells.last().kind)
        repeat(80) { engine.step(0.025f) } // 2.0s held (> 1.25s rateMs)
        assertEquals("Holding Fire on bolt-action AWM must NOT auto-fire a second round", 4, p.mag[4])
        engine.setFiringState(false)

        // M870 ejects red shotgun hull (kind=1)
        p.slot0 = 2
        p.activeSlot = 0
        p.mag[2] = 6
        p.fireCdMs = 0f
        engine.shells.clear()
        engine.setFiringState(true)
        assertEquals("M870 must eject a red shotgun hull (kind=1)", 1, engine.shells.last().kind)
        engine.setFiringState(false)

        // 3. Exact crosshair raycast in TPP passes right through the camera optical center target
        engine.bullets.clear()
        p.slot0 = 4 // AWM (tiny spread)
        p.activeSlot = 0
        p.mag[4] = 5
        p.fireCdMs = 0f
        p.ang = 0f
        p.pitch = 0f
        // Place an enemy directly on the TPP camera optical center ray 260u ahead
        val fx = 1f; val fy = 0f; val rx = 0f; val ry = 1f
        val ex = p.x - fx * 134f + rx * 28f
        val ey = p.y - fy * 134f + ry * 28f
        val ez = kotlin.math.max(72f + p.py, com.example.game.terrainHeight(ex, ey) + 16f)
        val tx = p.x + fx * 200f + rx * 21f
        val ty = p.y + fy * 200f + ry * 21f
        val tz = 28f + p.py
        val rdx = tx - ex; val rdy = ty - ey; val rdz = tz - ez
        val rLen = kotlin.math.sqrt(rdx * rdx + rdy * rdy + rdz * rdz)
        val distT = 360f
        val enemy = engine.players[1]
        enemy.dead = false; enemy.inPlane = false
        enemy.x = ex + (rdx / rLen) * distT
        enemy.y = ey + (rdy / rLen) * distT
        enemy.py = (ez + (rdz / rLen) * distT) - 22f
        val hpBefore = enemy.hp
        engine.setFiringState(true)
        engine.setFiringState(false)
        assertTrue("Bullet spawned toward crosshair", engine.bullets.isNotEmpty())
        repeat(40) { engine.step(0.016f) }
        assertTrue("Crosshair-aimed TPP AWM shot must hit enemy directly under crosshair (hpBefore=$hpBefore, hpAfter=${enemy.hp})", enemy.hp < hpBefore)

        // 4. GLB animator: two-hand aim pitch tracking & reload motion while running
        val bytes = context.assets.open(com.example.render.GlbCharacterRenderer.ASSET_PATH).use { it.readBytes() }
        val model = com.example.render.GlbParser.parse(bytes)!!
        val anim = com.example.render.GlbAnimator(model)
        // Running + aiming level
        repeat(8) {
            anim.updatePose(
                isMoving = true, isRunning = true, moveSpeedUnitsPerSec = 185f,
                crouch = false, recoil = 0f, poseMode = com.example.render.GlbPoseMode.ON_FOOT,
                diveBlend = 0f, deathAnim = 0f, vehicleSpec = null, dt = 0.05f,
                aimPitch = 0f, isReloading = false, reloadProgress = 0f, weaponId = 3,
            )
        }
        val rHandLevelY = anim.globalMats[model.rightHandNodeIndex][13]
        val lHandForendY = anim.globalMats[model.leftHandNodeIndex][13]
        // Running + aiming UP
        anim.updatePose(
            isMoving = true, isRunning = true, moveSpeedUnitsPerSec = 185f,
            crouch = false, recoil = 0f, poseMode = com.example.render.GlbPoseMode.ON_FOOT,
            diveBlend = 0f, deathAnim = 0f, vehicleSpec = null, dt = 0.05f,
            aimPitch = 0.55f, isReloading = false, reloadProgress = 0f, weaponId = 3,
        )
        val rHandUpY = anim.globalMats[model.rightHandNodeIndex][13]
        assertTrue("Aiming up while running must raise weapon hand ($rHandUpY > $rHandLevelY)", rHandUpY > rHandLevelY + 0.08f)
        // Running + reloading (phase 1 drops left hand toward mag pouch)
        anim.updatePose(
            isMoving = true, isRunning = true, moveSpeedUnitsPerSec = 185f,
            crouch = false, recoil = 0f, poseMode = com.example.render.GlbPoseMode.ON_FOOT,
            diveBlend = 0f, deathAnim = 0f, vehicleSpec = null, dt = 0.05f,
            aimPitch = 0f, isReloading = true, reloadProgress = 0.28f, weaponId = 3,
        )
        val lHandReloadY = anim.globalMats[model.leftHandNodeIndex][13]
        assertTrue("Reload while running must drop left hand to mag pouch ($lHandReloadY < $lHandForendY)", lHandReloadY < lHandForendY - 0.08f)

        snd.release()
    }
}
