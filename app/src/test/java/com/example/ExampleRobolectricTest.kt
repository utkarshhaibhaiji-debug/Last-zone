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
}
