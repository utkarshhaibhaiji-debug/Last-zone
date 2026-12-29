package com.example.game

import android.content.Context
import android.content.SharedPreferences

class GamePreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadConfig(): GameConfig = GameConfig(
        name = (prefs.getString(KEY_NAME, "GHOST_01") ?: "GHOST_01").trim().take(14).ifEmpty { "GHOST_01" },
        diff = Difficulty.fromKey(prefs.getString(KEY_DIFF, Difficulty.NORMAL.key)),
        fpp = prefs.getBoolean(KEY_FPP, false),
        sens = prefs.getFloat(KEY_SENS, 1.0f).coerceIn(0.5f, 1.8f),
        hudScale = prefs.getFloat(KEY_HUD, 1.0f).coerceIn(0.85f, 1.2f),
        snd = prefs.getBoolean(KEY_SND, true),
        aimAssist = prefs.getBoolean(KEY_AIM, true),
        graphicsQuality = GraphicsQuality.fromKey(prefs.getString(KEY_GFX, GraphicsQuality.MEDIUM.key)),
    )

    fun saveConfig(cfg: GameConfig) {
        prefs.edit()
            .putString(KEY_NAME, cfg.name.trim().take(14).ifEmpty { "GHOST_01" })
            .putString(KEY_DIFF, cfg.diff.key)
            .putBoolean(KEY_FPP, cfg.fpp)
            .putFloat(KEY_SENS, cfg.sens.coerceIn(0.5f, 1.8f))
            .putFloat(KEY_HUD, cfg.hudScale.coerceIn(0.85f, 1.2f))
            .putBoolean(KEY_SND, cfg.snd)
            .putBoolean(KEY_AIM, cfg.aimAssist)
            .putString(KEY_GFX, cfg.graphicsQuality.key)
            .apply()
    }

    fun loadStats(): LifetimeStats = LifetimeStats(
        matches = prefs.getInt(KEY_MATCHES, 0),
        wins = prefs.getInt(KEY_WINS, 0),
        kills = prefs.getInt(KEY_KILLS, 0),
        bestRank = prefs.getInt(KEY_BEST, 0),
    )

    fun saveStats(stats: LifetimeStats) {
        prefs.edit()
            .putInt(KEY_MATCHES, stats.matches)
            .putInt(KEY_WINS, stats.wins)
            .putInt(KEY_KILLS, stats.kills)
            .putInt(KEY_BEST, stats.bestRank)
            .apply()
    }

    fun isTutorialSeen(): Boolean = prefs.getBoolean(KEY_TUTORIAL_SEEN, false)

    fun setTutorialSeen(seen: Boolean) {
        prefs.edit().putBoolean(KEY_TUTORIAL_SEEN, seen).apply()
    }

    companion object {
        private const val PREFS_NAME = "battleground_prefs"
        private const val KEY_NAME = "name"
        private const val KEY_DIFF = "diff"
        private const val KEY_FPP = "fpp"
        private const val KEY_SENS = "sens"
        private const val KEY_HUD = "hud"
        private const val KEY_SND = "snd"
        private const val KEY_AIM = "aim"
        private const val KEY_GFX = "gfx_quality"
        private const val KEY_MATCHES = "matches"
        private const val KEY_WINS = "wins"
        private const val KEY_KILLS = "kills"
        private const val KEY_BEST = "best"
        private const val KEY_TUTORIAL_SEEN = "tutorial_seen"
    }
}
