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

        // Plane flies in a strictly straight line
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

        // Player can jump out and open parachute
        engine.doJump()
        assertTrue("Player should leave plane on jump", !engine.player!!.inPlane)
        assertTrue("Player should be parachuting", engine.player!!.parachuting)
        assertTrue("Chute starts closed before low altitude", !engine.player!!.parachuteOpen)
        engine.doJump()
        assertTrue("Second jump tap opens chute", engine.player!!.parachuteOpen)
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
}
