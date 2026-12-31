package com.example

import android.os.Bundle
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.GamePhase
import com.example.render.GameSurfaceView
import com.example.ui.GameViewModel
import com.example.ui.components.VignetteAndDangerOverlay
import com.example.ui.screens.BagModal
import com.example.ui.screens.DevTeleportModal
import com.example.ui.screens.HudEditorOverlay
import com.example.ui.screens.HudOverlay
import com.example.ui.screens.LoadingScreen
import com.example.ui.screens.LobbyOverlay
import com.example.ui.screens.PauseModal
import com.example.ui.screens.ResultModal
import com.example.ui.screens.SettingsModal
import com.example.ui.theme.BattleGroundTheme

class MainActivity : ComponentActivity() {
    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            BattleGroundTheme {
                BattleGroundApp(viewModel = viewModel)
            }
        }
        window.decorView.post { hideSystemBars() }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            viewModel.unlockAudio()
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.decorView.post { hideSystemBars() }
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
private fun BattleGroundApp(viewModel: GameViewModel) {
    val hud by viewModel.hud.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val bagOpen by viewModel.bagOpen.collectAsStateWithLifecycle()
    val settingsOpen by viewModel.settingsOpen.collectAsStateWithLifecycle()
    val devMapOpen by viewModel.devMapOpen.collectAsStateWithLifecycle()
    val hudEditorOpen by viewModel.hudEditorOpen.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    val surfaceHolder = remember { arrayOfNulls<GameSurfaceView>(1) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> surfaceHolder[0]?.onResume()
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.setFiring(false)
                    viewModel.setDiving(false)
                    viewModel.setFreeCamAltitudeInput(0f)
                    surfaceHolder[0]?.onPause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = hud.phase == GamePhase.PLAY && !bagOpen && !settingsOpen && !devMapOpen && !hudEditorOpen) {
        viewModel.pauseMatch()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Live 3D OpenGL ES Battlefield
        AndroidView(
            factory = { ctx ->
                GameSurfaceView(ctx, viewModel.engine).also { view ->
                    surfaceHolder[0] = view
                    view.requestFocus()
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Subtle atmospheric vignette + storm/hit danger flash
        VignetteAndDangerOverlay(
            dangerAlpha = if (hud.phase == GamePhase.PLAY) hud.dangerAlpha else 0f,
        )

        // Primary overlays by phase
        when (hud.phase) {
            GamePhase.LOBBY -> {
                LobbyOverlay(
                    config = config,
                    stats = stats,
                    onToggleFpp = viewModel::toggleFpp,
                    onOpenSettings = viewModel::openSettings,
                    onSelectDifficulty = viewModel::setDifficulty,
                    onDeploy = viewModel::startMatch,
                )
            }

            GamePhase.PLAY, GamePhase.PAUSE -> {
                HudOverlay(
                    hud = hud,
                    config = config,
                    onOpenSettings = viewModel::openSettings,
                    onPause = viewModel::pauseMatch,
                    onOpenBag = viewModel::openBag,
                    onUseMed = viewModel::useMedkit,
                    onThrowFrag = viewModel::throwFrag,
                    onToggleVehicle = viewModel::toggleVehicle,
                    onSelectSlot = viewModel::selectSlot,
                    onJump = viewModel::jump,
                    onSetDiving = viewModel::setDiving,
                    onReload = viewModel::reload,
                    onToggleScope = viewModel::toggleScope,
                    onToggleCrouch = viewModel::toggleCrouch,
                    onEmote = viewModel::emote,
                    onSetFiring = viewModel::setFiring,
                    onLookDelta = viewModel::addLookDelta,
                    onDismissTutorial = viewModel::dismissTutorial,
                    onToggleFreeCam = viewModel::toggleFreeCam,
                    onCycleFreeCamSpeed = viewModel::cycleFreeCamSpeed,
                    onSetFreeCamAlt = viewModel::setFreeCamAltitudeInput,
                    onOpenDevMap = viewModel::openDevMap,
                    onDropPlayerAtCam = viewModel::dropPlayerAtCam,
                )
            }

            GamePhase.WIN, GamePhase.LOSE -> {
                hud.result?.let { res ->
                    ResultModal(
                        result = res,
                        onLobby = viewModel::goLobby,
                        onPlayAgain = viewModel::startMatch,
                    )
                }
            }
        }

        // Secondary modals
        if (BuildConfig.DEBUG && devMapOpen && hud.phase == GamePhase.PLAY) {
            DevTeleportModal(
                hud = hud,
                onTeleport = viewModel::teleportTo,
                onClose = viewModel::closeDevMap,
            )
        }
        if (bagOpen && hud.phase == GamePhase.PLAY) {
            BagModal(
                hud = hud,
                onSelectSlot = viewModel::selectSlot,
                onUseMedkit = viewModel::useMedkit,
                onClose = viewModel::closeBag,
            )
        }
        if (hud.phase == GamePhase.PAUSE && !settingsOpen && !hudEditorOpen) {
            PauseModal(
                onResume = viewModel::resumeMatch,
                onRestart = viewModel::startMatch,
                onLobby = viewModel::goLobby,
            )
        }
        if (settingsOpen) {
            SettingsModal(
                config = config,
                onCancel = viewModel::closeSettings,
                onSave = viewModel::saveSettings,
                onEditHud = viewModel::openHudEditor,
            )
        }
        if (hudEditorOpen) {
            HudEditorOverlay(
                config = config,
                onCancel = viewModel::closeHudEditor,
                onSave = viewModel::saveHudLayout,
            )
        }
        LoadingScreen(loading = loading)
    }
}
