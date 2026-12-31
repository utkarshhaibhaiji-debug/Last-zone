package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.game.Difficulty
import com.example.game.GameConfig
import com.example.game.GameEngine
import com.example.game.GameHudSnapshot
import com.example.game.GamePreferences
import com.example.game.HudLayout
import com.example.game.LifetimeStats
import com.example.game.LoadingState
import com.example.game.SoundEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = GamePreferences(application)
    private val soundEngine = SoundEngine(application)
    val engine = GameEngine(preferences, soundEngine)

    private val _hud = MutableStateFlow(engine.snapshot())
    val hud: StateFlow<GameHudSnapshot> = _hud.asStateFlow()

    private val _config = MutableStateFlow(engine.config)
    val config: StateFlow<GameConfig> = _config.asStateFlow()

    private val _stats = MutableStateFlow(engine.stats)
    val stats: StateFlow<LifetimeStats> = _stats.asStateFlow()

    private val _bagOpen = MutableStateFlow(false)
    val bagOpen: StateFlow<Boolean> = _bagOpen.asStateFlow()

    private val _settingsOpen = MutableStateFlow(false)
    val settingsOpen: StateFlow<Boolean> = _settingsOpen.asStateFlow()

    private val _devMapOpen = MutableStateFlow(false)
    val devMapOpen: StateFlow<Boolean> = _devMapOpen.asStateFlow()

    private val _hudEditorOpen = MutableStateFlow(false)
    val hudEditorOpen: StateFlow<Boolean> = _hudEditorOpen.asStateFlow()

    private val _loading = MutableStateFlow(engine.loadingState)
    val loading: StateFlow<LoadingState> = _loading.asStateFlow()

    init {
        engine.onConfigChanged = { _config.value = it }
        engine.onStatsChanged = { _stats.value = it }

        viewModelScope.launch {
            while (isActive) {
                val load = engine.loadingState
                if (_loading.value != load) _loading.value = load
                val snap = engine.snapshot()
                _hud.value = snap
                _bagOpen.value = engine.bagOpen
                _settingsOpen.value = engine.settingsOpen
                _devMapOpen.value = engine.devMapOpen
                val active = !load.isReady || snap.joystickActive || snap.hitMarkerAlpha > 0.01f ||
                    snap.hurtAlpha > 0.01f || snap.damageNumbers.isNotEmpty()
                delay(if (!load.isReady) 35L else if (active) 45L else 80L)
            }
        }
    }

    fun startMatch() {
        engine.startMatch()
        engine.setHudEditorOpen(false)
        _bagOpen.value = false
        _settingsOpen.value = false
        _devMapOpen.value = false
        _hudEditorOpen.value = false
        _hud.value = engine.snapshot()
    }

    fun goLobby() {
        engine.goLobby()
        engine.setHudEditorOpen(false)
        _bagOpen.value = false
        _settingsOpen.value = false
        _devMapOpen.value = false
        _hudEditorOpen.value = false
        _hud.value = engine.snapshot()
    }

    fun pauseMatch() {
        engine.pauseMatch()
        _hud.value = engine.snapshot()
    }

    fun resumeMatch() {
        engine.resumeMatch()
        _hud.value = engine.snapshot()
    }

    fun setDifficulty(diff: Difficulty) {
        engine.setDifficulty(diff)
    }

    fun toggleFpp() {
        engine.toggleFpp()
    }

    fun openSettings() {
        engine.setSettingsOpen(true)
        _settingsOpen.value = true
    }

    fun closeSettings() {
        engine.setSettingsOpen(false)
        _settingsOpen.value = false
    }

    fun saveSettings(cfg: GameConfig) {
        engine.applyConfig(cfg)
        _settingsOpen.value = false
    }

    fun openHudEditor() {
        engine.setSettingsOpen(false)
        engine.setHudEditorOpen(true)
        _settingsOpen.value = false
        _hudEditorOpen.value = true
    }

    fun closeHudEditor() {
        engine.setHudEditorOpen(false)
        _hudEditorOpen.value = false
    }

    fun saveHudLayout(layout: HudLayout, hudScale: Float) {
        engine.applyConfig(
            engine.config.copy(
                hudScale = hudScale.coerceIn(0.85f, 1.2f),
                hudLayout = layout.clamped(),
            )
        )
        engine.setHudEditorOpen(false)
        _hudEditorOpen.value = false
    }

    fun openBag() {
        engine.setBagOpen(true)
        _bagOpen.value = true
        _hud.value = engine.snapshot()
    }

    fun closeBag() {
        engine.setBagOpen(false)
        _bagOpen.value = false
    }

    fun useMedkit() {
        engine.useMedkit()
        _hud.value = engine.snapshot()
    }

    fun throwFrag() {
        engine.throwFrag()
        _hud.value = engine.snapshot()
    }

    fun toggleVehicle() {
        engine.toggleVehicle()
        _hud.value = engine.snapshot()
    }

    fun jump() = engine.doJump()
    fun setDiving(active: Boolean) = engine.setDivingState(active)
    fun reload() = engine.triggerReload()
    fun toggleScope() {
        engine.toggleScope()
        _hud.value = engine.snapshot()
    }

    fun toggleCrouch() {
        engine.toggleCrouch()
        _hud.value = engine.snapshot()
    }

    fun emote() {
        engine.triggerEmote()
        _hud.value = engine.snapshot()
    }

    fun selectSlot(slot: Int) {
        engine.selectSlot(slot)
        _hud.value = engine.snapshot()
    }

    fun setFiring(active: Boolean) = engine.setFiringState(active)

    fun addLookDelta(dx: Float, dy: Float) = engine.addLookDelta(dx, dy)

    fun unlockAudio() = engine.unlockAudio()

    fun dismissTutorial() {
        engine.dismissTutorial()
        _hud.value = engine.snapshot()
    }

    fun toggleFreeCam() {
        engine.toggleFreeCam()
        _hud.value = engine.snapshot()
    }

    fun cycleFreeCamSpeed() {
        engine.cycleFreeCamSpeed()
        _hud.value = engine.snapshot()
    }

    fun setFreeCamAltitudeInput(dir: Float) {
        engine.setFreeCamAltitudeInput(dir)
    }

    fun openDevMap() {
        engine.setDevMapOpen(true)
        _devMapOpen.value = true
        _hud.value = engine.snapshot()
    }

    fun closeDevMap() {
        engine.setDevMapOpen(false)
        _devMapOpen.value = false
    }

    fun teleportTo(x: Float, z: Float, alt: Float?, movePlayer: Boolean, flyCamHere: Boolean) {
        engine.teleportTo(x = x, z = z, alt = alt, movePlayer = movePlayer, flyCamHere = flyCamHere)
        _devMapOpen.value = false
        _hud.value = engine.snapshot()
    }

    fun dropPlayerAtCam() {
        engine.dropPlayerAtCam()
        _hud.value = engine.snapshot()
    }

    override fun onCleared() {
        soundEngine.release()
        super.onCleared()
    }
}
