package com.example

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.game.GameEngine
import com.example.render.BattleGroundRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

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
        assertTrue("autoChuteAltMeters should be in 100..150m (got ${planeSnap.autoChuteAltMeters})", planeSnap.autoChuteAltMeters in 100..150)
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
        assertTrue("Free-fall speed should ease smoothly (vy=$glideVy)", kotlin.math.abs(glideVy) < 90f)
        assertTrue("Descent speed telemetry should be positive (got ${fallSnap.descentSpeedMps})", fallSnap.descentSpeedMps > 0)
        assertTrue("Landing target should remain finite", p.landTargetX.isFinite() && p.landTargetY.isFinite())

        // Looking steep down and pushing forward dives faster than level glide
        p.pitch = -1.08f
        engine.keyW = true
        repeat(20) { engine.step(0.05f) }
        engine.keyW = false
        val diveVy = p.vy
        assertTrue("Diving should descend faster than level glide (dive=$diveVy glide=$glideVy)", kotlin.math.abs(diveVy) > kotlin.math.abs(glideVy))

        // Open parachute -> blooms smoothly and slows descent
        engine.doJump()
        assertTrue("Second jump tap opens chute", p.parachuteOpen)
        repeat(20) { engine.step(0.05f) }
        assertTrue("Canopy deploy blend should animate open (${p.chuteOpenBlend})", p.chuteOpenBlend > 0.75f)
        assertTrue("Open chute should descend slower than free-fall", kotlin.math.abs(p.vy) < kotlin.math.abs(glideVy))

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
}
